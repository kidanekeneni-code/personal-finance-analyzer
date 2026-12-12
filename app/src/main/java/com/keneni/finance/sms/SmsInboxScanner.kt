package com.keneni.finance.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat

/**
 * Scans the device's local SMS inbox to extract the latest account balance per allowlisted bank provider.
 * Completely offline, local-only, never transmits data over the network.
 * Does not create transactions; strictly for display in the "My accounts" section.
 */
object SmsInboxScanner {

    private val INBOX_URI: Uri = Telephony.Sms.Inbox.CONTENT_URI

    fun scanLatestBalances(
        context: Context,
        maxMessagesToInspect: Int = 500
    ): List<DetectedAccountBalance> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return emptyList()
        }

        val latestPerProvider = linkedMapOf<SmsBankSender, DetectedAccountBalance>()

        runCatching {
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )

            val sortOrder = "${Telephony.Sms.DATE} DESC"

            context.contentResolver.query(
                INBOX_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

                var count = 0
                while (cursor.moveToNext() && count < maxMessagesToInspect) {
                    count++
                    val address = if (addressIdx >= 0) cursor.getString(addressIdx) else null
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) else null
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()

                    val detected = LocalSmsTransactionParser.parseBalanceAlert(
                        rawSender = address,
                        body = body,
                        timestampMillis = date
                    )

                    if (detected != null) {
                        // Because messages are traversed newest-first, the first match per provider is the latest
                        if (!latestPerProvider.containsKey(detected.sender)) {
                            latestPerProvider[detected.sender] = detected
                        }
                    }

                    // If all 4 allowlisted banks are detected, no need to inspect further
                    if (latestPerProvider.size >= SmsBankSender.entries.size) {
                        break
                    }
                }
            }
        }

        return latestPerProvider.values.toList()
    }

    fun scanAccountHistory(
        context: Context,
        maxMessagesToInspect: Int = 500
    ): ParsedAccountHistory {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return ParsedAccountHistory(emptyList(), emptyMap(), emptyMap())
        }

        val messages = mutableListOf<RawSmsMessage>()
        runCatching {
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            val sortOrder = "${Telephony.Sms.DATE} DESC"

            context.contentResolver.query(
                INBOX_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

                var count = 0
                while (cursor.moveToNext() && count < maxMessagesToInspect) {
                    count++
                    val address = if (addressIdx >= 0) cursor.getString(addressIdx) else null
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) else null
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    messages.add(RawSmsMessage(address, body, date))
                }
            }
        }

        return LocalSmsTransactionParser.parseAccountHistory(messages)
    }
}
