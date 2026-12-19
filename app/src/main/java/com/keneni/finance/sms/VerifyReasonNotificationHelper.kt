package com.keneni.finance.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.keneni.finance.MainActivity
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.ui.util.V117Localization
import java.util.Locale

/**
 * Builds and dispatches heads-up verify-reason notifications with inline quick-reply (`RemoteInput`)
 * and strict redaction whenever App Lock is active/locked.
 */
object VerifyReasonNotificationHelper {
    const val CHANNEL_ID_VERIFY_REASON = "finance_verify_reason_channel"
    const val EXTRA_OPEN_VERIFY_REASON_QUEUE = "extra_open_verify_reason_queue"
    const val EXTRA_VERIFY_TX_ID = "extra_verify_tx_id"
    const val EXTRA_QUEUE_ID = "extra_queue_id"
    const val ACTION_INLINE_REPLY = "com.keneni.finance.action.VERIFY_REASON_INLINE_REPLY"
    const val ACTION_LATER = "com.keneni.finance.action.VERIFY_REASON_LATER"
    const val KEY_INLINE_REASON_REPLY = "key_inline_reason_reply"

    fun notificationIdForTransaction(transactionId: Long): Int =
        ("verify_tx_$transactionId").hashCode()

    fun ensureChannel(context: Context): NotificationManager {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_VERIFY_REASON,
                "Verify Transaction Reasons",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Immediate heads-up prompts to confirm reasons for newly arrived bank or Telebirr transactions."
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
        return manager
    }

    fun buildVerifyNotification(
        context: Context,
        item: VerifyReasonQueueEntity,
        currencyCode: String,
        languageCode: String,
        redactDetails: Boolean,
        canUseFullScreenIntent: Boolean = false,
        accountBalance: Double? = null
    ): Notification {
        val v117 = V117Localization.get(languageCode)
        val popupIntent = VerifyReasonPopupActivity.createIntent(
            context = context,
            balance = if (redactDetails) null else accountBalance
        ).apply {
            putExtra(EXTRA_OPEN_VERIFY_REASON_QUEUE, true)
            putExtra(EXTRA_VERIFY_TX_ID, item.transactionId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationIdForTransaction(item.transactionId),
            popupIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val fullScreenPendingIntent = if (canUseFullScreenIntent) {
            PendingIntent.getActivity(
                context,
                ("fsi_${item.transactionId}").hashCode(),
                popupIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else null

        if (redactDetails) {
            val builder = NotificationCompat.Builder(context, CHANNEL_ID_VERIFY_REASON)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(v117.verifyNotificationLockedTitle)
                .setContentText(v117.verifyNotificationLockedBody)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
            if (fullScreenPendingIntent != null) {
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
            }
            return builder.build()
        }

        val sign = if (item.isIncoming) "+" else "-"
        val amtText = "$sign$currencyCode ${String.format(Locale.US, "%,.2f", item.amount)}"
        val reasonText = item.detectedReason.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        val balText = accountBalance?.takeIf { it.isFinite() }?.let {
            " · Bal $currencyCode ${String.format(Locale.US, "%,.2f", it)}"
        }.orEmpty()
        val simLabel = if (item.isFriendOrSecondarySim) {
            v117.verifyPopupFriendSimWarning(item.simName)
        } else {
            item.simName
        }

        val replyIntent = Intent(context, VerifyReasonNotificationActionReceiver::class.java).apply {
            action = ACTION_INLINE_REPLY
            putExtra(EXTRA_VERIFY_TX_ID, item.transactionId)
            putExtra(EXTRA_QUEUE_ID, item.id)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            ("reply_${item.transactionId}").hashCode(),
            replyIntent,
            replyFlags
        )
        val remoteInput = RemoteInput.Builder(KEY_INLINE_REASON_REPLY)
            .setLabel(v117.verifyPopupReasonLabel)
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_edit,
            v117.verifyNotificationReplyAction,
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
            .build()

        val laterIntent = Intent(context, VerifyReasonNotificationActionReceiver::class.java).apply {
            action = ACTION_LATER
            putExtra(EXTRA_VERIFY_TX_ID, item.transactionId)
            putExtra(EXTRA_QUEUE_ID, item.id)
        }
        val laterPendingIntent = PendingIntent.getBroadcast(
            context,
            ("later_${item.transactionId}").hashCode(),
            laterIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val laterAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            v117.verifyNotificationLaterAction,
            laterPendingIntent
        ).build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_VERIFY_REASON)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(v117.verifyNotificationTitle(item.bankDisplayName, simLabel))
            .setContentText("$amtText$reasonText$balText")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(if (fullScreenPendingIntent != null) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(replyAction)
            .addAction(laterAction)
        if (fullScreenPendingIntent != null) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }
        return builder.build()
    }

    fun postVerifyNotification(
        context: Context,
        item: VerifyReasonQueueEntity,
        currencyCode: String,
        languageCode: String,
        redactDetails: Boolean,
        canUseFullScreenIntent: Boolean = SmsPermissionHelper.canUseFullScreenIntent(context),
        accountBalance: Double? = null
    ) {
        if (!SmsPermissionHelper.hasNotificationPermission(context)) {
            return
        }
        runCatching {
            val manager = ensureChannel(context)
            val notification = buildVerifyNotification(
                context = context,
                item = item,
                currencyCode = currencyCode,
                languageCode = languageCode,
                redactDetails = redactDetails,
                canUseFullScreenIntent = canUseFullScreenIntent,
                accountBalance = accountBalance
            )
            manager.notify(notificationIdForTransaction(item.transactionId), notification)
        }
    }

    fun cancelVerifyNotification(context: Context, transactionId: Long) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(notificationIdForTransaction(transactionId))
        }
    }
}
