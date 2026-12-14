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
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Local-only SMS BroadcastReceiver protected by BROADCAST_SMS permission.
 * Resolves the receiving SIM subscription/slot/masked fingerprint strictly so
 * secondary or borrowed SIM traffic never mixes into Main SIM.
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

        val subId = SimIdentityUtils.resolveSubscriptionIdFromIntent(intent)
        val slotIndex = SimIdentityUtils.resolveSlotIndexFromIntent(intent)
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

                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(context.applicationContext)
                if (activeSubs.isNotEmpty()) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId)
                }
                val matchedSub = subId?.let { id -> activeSubs.firstOrNull { it.subscriptionId == id } }

                for ((sender, parts) in groupedBySender) {
                    val fullBody = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
                    val timestampMillis = parts.firstOrNull()?.timestampMillis
                        ?.takeIf { it > 0L }
                        ?: System.currentTimeMillis()

                    val parsedMovement = LocalSmsTransactionParser.parseMovementAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis,
                        subscriptionId = subId,
                        simSlotIndex = slotIndex ?: matchedSub?.slotIndex
                    )
                    val parsedBalance = LocalSmsTransactionParser.parseBalanceAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis,
                        subscriptionId = subId,
                        simSlotIndex = slotIndex ?: matchedSub?.slotIndex
                    )

                    if (parsedMovement == null && parsedBalance == null) continue

                    val simProfile = repository.resolveSimProfileForSms(
                        subscriptionId = subId,
                        slotIndex = slotIndex ?: matchedSub?.slotIndex,
                        carrierName = matchedSub?.carrierName,
                        maskedNumber = matchedSub?.maskedNumber,
                        smsFingerprintMasked = parsedBalance?.simFingerprintMasked
                            ?: parsedMovement?.simFingerprintMasked
                    )

                    if (parsedBalance != null) {
                        repository.saveSimAccountBalance(
                            simProfileId = simProfile.id,
                            detected = parsedBalance.copy(simProfileId = simProfile.id)
                        )
                    }

                    if (parsedMovement != null) {
                        val imported = repository.importSmsMovements(
                            movements = listOf(parsedMovement),
                            isLiveSms = true,
                            explicitSimProfileId = simProfile.id
                        )
                        if (imported > 0 && !simProfile.isHidden) {
                            postSystemNotification(context, parsedMovement, simProfile)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postSystemNotification(
        context: Context,
        movement: ParsedSmsMovement,
        simProfile: SimProfileEntity
    ) {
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
        val simTag = SimIdentityUtils.scrubRawNumbers(simProfile.name)
        val maskedHint = SimIdentityUtils.maskDigitsOnly(simProfile.maskedNumber)
            ?.let { " ($it)" }
            .orEmpty()
        val reasonPart = movement.reason.takeIf { it.isNotBlank() }
            ?.let { " · ${SimIdentityUtils.scrubRawNumbers(it)}" }
            .orEmpty()

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("[$simTag] New ${movement.sender.displayName} movement")
            .setContentText("${sign}ETB $amtStr$reasonPart · $simTag$maskedHint")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
