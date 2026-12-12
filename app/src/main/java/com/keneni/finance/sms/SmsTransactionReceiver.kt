package com.keneni.finance.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.keneni.finance.FinanceApplication
import com.keneni.finance.MainActivity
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
 * Detected incoming credits are saved as PENDING records only and system notifications are posted.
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

                    val parsed = LocalSmsTransactionParser.parseMovementAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis
                    )
                    if (parsed != null) {
                        val imported = repository.importSmsMovements(
                            movements = listOf(parsed),
                            isLiveSms = true
                        )
                        if (imported > 0) {
                            postSystemNotification(context, parsed)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postSystemNotification(context: Context, movement: ParsedSmsMovement) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val channelId = "finance_sms_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Bank SMS Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for detected bank and Telebirr money movements."
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sign = if (movement.isIncoming) "+" else "-"
        val amtStr = String.format(java.util.Locale.US, "%.2f", movement.amount)
        val reasonPart = movement.reason.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("New ${movement.sender.displayName} movement added")
            .setContentText("${sign}ETB $amtStr$reasonPart · Tap to review/edit")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
