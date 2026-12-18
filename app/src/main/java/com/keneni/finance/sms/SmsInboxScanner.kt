package com.keneni.finance.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat

/**
 * Scans the device's local SMS inbox to extract balances & history while probing
 * OEM subscription/slot columns (`sub_id`, `subscription_id`, `sim_slot`, `phone_id`) safely.
 * Completely offline, local-only, never transmits data over the network.
 */
object SmsInboxScanner {

    const val DEFAULT_MAX_MESSAGES_TO_INSPECT = 2000
    const val DEFAULT_INCREMENTAL_OVERLAP_MILLIS = 5L * 60_000L
    private val INBOX_URI: Uri = Telephony.Sms.Inbox.CONTENT_URI

    /**
     * Pure helper for incremental scan cutoff calculation (with a small overlap window so
     * slightly delayed SMS arriving around the boundary are never missed; duplicates are deduped).
     */
    fun computeIncrementalCutoffMillis(
        lastScanEpochMillis: Long,
        overlapMillis: Long = DEFAULT_INCREMENTAL_OVERLAP_MILLIS
    ): Long {
        if (lastScanEpochMillis <= 0L) return 0L
        return (lastScanEpochMillis - overlapMillis).coerceAtLeast(0L)
    }

    fun filterForIncrementalScan(
        messages: List<RawSmsMessage>,
        lastScanEpochMillis: Long,
        overlapMillis: Long = DEFAULT_INCREMENTAL_OVERLAP_MILLIS
    ): List<RawSmsMessage> {
        if (lastScanEpochMillis <= 0L) return messages
        val cutoff = computeIncrementalCutoffMillis(lastScanEpochMillis, overlapMillis)
        return messages.filter { it.dateEpochMillis >= cutoff }
    }

    private fun openInboxCursor(
        context: Context,
        sinceEpochMillis: Long? = null
    ): Cursor? {
        val sortOrder = "${Telephony.Sms.DATE} DESC"
        val selection = if (sinceEpochMillis != null && sinceEpochMillis > 0L) {
            "${Telephony.Sms.DATE} >= ?"
        } else {
            null
        }
        val selectionArgs = if (sinceEpochMillis != null && sinceEpochMillis > 0L) {
            arrayOf(sinceEpochMillis.toString())
        } else {
            null
        }
        val candidateProjections = listOf(
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.SUBSCRIPTION_ID, "sim_slot", "phone_id"),
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.SUBSCRIPTION_ID, "sim_slot"),
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.SUBSCRIPTION_ID),
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, "subscription_id"),
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, "sim_id"),
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        )
        for (projection in candidateProjections) {
            val cursor = runCatching {
                context.contentResolver.query(INBOX_URI, projection, selection, selectionArgs, sortOrder)
            }.getOrNull()
            if (cursor != null) {
                return cursor
            }
        }
        return null
    }

    private fun readSubscriptionId(cursor: Cursor): Int? {
        val subCol = listOf(
            Telephony.Sms.SUBSCRIPTION_ID,
            "subscription_id",
            "sim_id",
            "phone_id"
        ).firstNotNullOfOrNull { name ->
            val idx = cursor.getColumnIndex(name)
            if (idx >= 0) idx else null
        } ?: return null

        val value = runCatching { cursor.getInt(subCol) }.getOrNull() ?: return null
        return value.takeIf { it >= 0 }
    }

    private fun readSimSlotIndex(cursor: Cursor): Int? {
        val slotCol = listOf(
            "sim_slot",
            "slot",
            "slot_id"
        ).firstNotNullOfOrNull { name ->
            val idx = cursor.getColumnIndex(name)
            if (idx >= 0) idx else null
        } ?: return null

        val value = runCatching { cursor.getInt(slotCol) }.getOrNull() ?: return null
        return value.takeIf { it >= 0 }
    }

    data class SmsInboxReadResult(
        val permissionGranted: Boolean,
        val cursorOpened: Boolean,
        val messages: List<RawSmsMessage>,
        val errorMessage: String? = null
    )

    fun scanRawInboxMessages(
        context: Context,
        maxMessagesToInspect: Int = DEFAULT_MAX_MESSAGES_TO_INSPECT,
        customAccounts: List<CustomAccountMatchSpec> = emptyList(),
        sinceEpochMillis: Long? = null
    ): List<RawSmsMessage> = scanRawInboxMessagesDetailed(
        context = context,
        maxMessagesToInspect = maxMessagesToInspect,
        customAccounts = customAccounts,
        sinceEpochMillis = sinceEpochMillis
    ).messages

    fun scanRawInboxMessagesDetailed(
        context: Context,
        maxMessagesToInspect: Int = DEFAULT_MAX_MESSAGES_TO_INSPECT,
        customAccounts: List<CustomAccountMatchSpec> = emptyList(),
        sinceEpochMillis: Long? = null
    ): SmsInboxReadResult {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return SmsInboxReadResult(
                permissionGranted = false,
                cursorOpened = false,
                messages = emptyList(),
                errorMessage = "READ_SMS permission not granted"
            )
        }

        val messages = mutableListOf<RawSmsMessage>()
        var cursorOpened = false
        var readError: String? = null
        try {
            val cursor = openInboxCursor(context, sinceEpochMillis)
            if (cursor == null) {
                return SmsInboxReadResult(
                    permissionGranted = true,
                    cursorOpened = false,
                    messages = emptyList(),
                    errorMessage = "Unable to open Android SMS inbox cursor"
                )
            }
            cursorOpened = true
            cursor.use { c ->
                val addressIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)

                var count = 0
                while (c.moveToNext() && count < maxMessagesToInspect) {
                    count++
                    val address = if (addressIdx >= 0) runCatching { c.getString(addressIdx) }.getOrNull() else null
                    val body = if (bodyIdx >= 0) runCatching { c.getString(bodyIdx) }.getOrNull() else null
                    val date = if (dateIdx >= 0) {
                        runCatching { c.getLong(dateIdx) }.getOrDefault(System.currentTimeMillis())
                    } else {
                        System.currentTimeMillis()
                    }
                    if (sinceEpochMillis != null && sinceEpochMillis > 0L && date < sinceEpochMillis) {
                        continue
                    }
                    val subId = readSubscriptionId(c)
                    val simSlot = readSimSlotIndex(c)
                    val matched = ProviderRegistry.matchProvider(address, body)
                    val sender = matched?.spec?.builtInSender ?: LocalSmsTransactionParser.matchAllowlistedSender(address)
                    val fingerprint = when {
                        sender != null -> SimIdentityUtils.extractMaskedAccountFingerprint(sender, body)
                        matched != null || LocalSmsTransactionParser.matchRegisteredCustomSender(address, customAccounts) != null ->
                            SimIdentityUtils.extractMaskedAccountFingerprint(null, body)?.ifBlank { null }
                        else -> null
                    }
                    messages.add(
                        RawSmsMessage(
                            address = address,
                            body = body,
                            dateEpochMillis = date,
                            subscriptionId = subId,
                            simSlotIndex = simSlot,
                            simFingerprintMasked = fingerprint
                        )
                    )
                }
            }
        } catch (se: SecurityException) {
            readError = se.localizedMessage ?: "SMS permission denied by system"
        } catch (t: Throwable) {
            readError = t.localizedMessage ?: "Unable to read SMS inbox"
        }

        return SmsInboxReadResult(
            permissionGranted = true,
            cursorOpened = cursorOpened,
            messages = messages,
            errorMessage = readError
        )
    }

    /**
     * Scans the SMS inbox and extracts the latest balance per (accountKey, subscriptionId/fingerprint)
     * ordered by effective bank message timestamp so delayed SMS never overwrite newer balances.
     */
    fun scanLatestBalances(
        context: Context,
        maxMessagesToInspect: Int = DEFAULT_MAX_MESSAGES_TO_INSPECT,
        customAccounts: List<CustomAccountMatchSpec> = emptyList(),
        sinceEpochMillis: Long? = null
    ): List<DetectedAccountBalance> {
        val messages = scanRawInboxMessages(context, maxMessagesToInspect, customAccounts, sinceEpochMillis)
        if (messages.isEmpty()) return emptyList()

        val latestPerSimAndProvider = linkedMapOf<Triple<String, Int, String>, DetectedAccountBalance>()
        for (msg in messages) {
            val detected = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                rawSender = msg.address,
                body = msg.body,
                timestampMillis = msg.dateEpochMillis,
                customAccounts = customAccounts,
                subscriptionId = msg.subscriptionId,
                simSlotIndex = msg.simSlotIndex
            ) ?: continue

            val subKey = detected.subscriptionId ?: -1
            val fpKey = if (subKey >= 0) "" else detected.simFingerprintMasked.orEmpty()
            val key = Triple(detected.canonicalAccountKey, subKey, fpKey)
            val prev = latestPerSimAndProvider[key]
            if (prev == null || detected.dateEpochMillis > prev.dateEpochMillis) {
                latestPerSimAndProvider[key] = detected
            }
        }
        return latestPerSimAndProvider.values.toList()
    }

    fun scanAccountHistory(
        context: Context,
        maxMessagesToInspect: Int = DEFAULT_MAX_MESSAGES_TO_INSPECT,
        customAccounts: List<CustomAccountMatchSpec> = emptyList(),
        sinceEpochMillis: Long? = null
    ): ParsedAccountHistory {
        val messages = scanRawInboxMessages(context, maxMessagesToInspect, customAccounts, sinceEpochMillis)
        if (messages.isEmpty()) {
            return ParsedAccountHistory(emptyList(), emptyMap(), emptyMap())
        }
        return LocalSmsTransactionParser.parseAccountHistory(messages, customAccounts)
    }
}
