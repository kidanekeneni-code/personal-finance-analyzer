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

    fun scanRawInboxMessages(
        context: Context,
        maxMessagesToInspect: Int = DEFAULT_MAX_MESSAGES_TO_INSPECT,
        customAccounts: List<CustomAccountMatchSpec> = emptyList(),
        sinceEpochMillis: Long? = null
    ): List<RawSmsMessage> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return emptyList()
        }

        val messages = mutableListOf<RawSmsMessage>()
        runCatching {
            openInboxCursor(context, sinceEpochMillis)?.use { cursor ->
                val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

                var count = 0
                while (cursor.moveToNext() && count < maxMessagesToInspect) {
                    count++
                    val address = if (addressIdx >= 0) cursor.getString(addressIdx) else null
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) else null
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    if (sinceEpochMillis != null && sinceEpochMillis > 0L && date < sinceEpochMillis) {
                        break
                    }
                    val subId = readSubscriptionId(cursor)
                    val simSlot = readSimSlotIndex(cursor)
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
        }
        return messages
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
