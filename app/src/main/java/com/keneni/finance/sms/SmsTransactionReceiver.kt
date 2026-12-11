package com.keneni.finance.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.keneni.finance.FinanceApplication
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Local-only SMS BroadcastReceiver protected by BROADCAST_SMS permission.
 * Parses incoming alerts strictly when:
 * 1) RECEIVE_SMS runtime permission is granted, AND
 * 2) User has opted in via the Settings SMS detection switch.
 * Detected incoming credits are saved as PENDING records only.
 */
class SmsTransactionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        val smsMessages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (smsMessages.isNullOrEmpty()) return

        // Concatenate multi-part SMS messages per sender
        val groupedBySender = smsMessages.groupBy { it.originatingAddress.orEmpty() }
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? FinanceApplication
                val prefsRepo = app?.container?.userPreferencesRepository
                    ?: UserPreferencesRepository(context.applicationContext)
                val smsEnabled = prefsRepo.userPreferences.first().smsDetectionEnabled
                if (!smsEnabled) return@launch

                val repository = app?.container?.financeRepository
                    ?: FinanceRepository(FinanceDatabase.getInstance(context.applicationContext))

                for ((sender, parts) in groupedBySender) {
                    val fullBody = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
                    val timestampMillis = parts.firstOrNull()?.timestampMillis
                        ?.takeIf { it > 0L }
                        ?: System.currentTimeMillis()

                    val parsed = LocalSmsTransactionParser.parseIncomingAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis
                    )
                    if (parsed != null) {
                        repository.recordDetectedPendingSms(parsed)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
