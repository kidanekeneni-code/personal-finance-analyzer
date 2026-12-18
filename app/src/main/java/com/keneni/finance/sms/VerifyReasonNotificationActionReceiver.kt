package com.keneni.finance.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.keneni.finance.FinanceApplication
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.repository.FinanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles inline quick-reply and "Later" actions directly from Verify Reason heads-up notifications.
 */
class VerifyReasonNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val txId = intent.getLongExtra(VerifyReasonNotificationHelper.EXTRA_VERIFY_TX_ID, -1L)
        val queueId = intent.getLongExtra(VerifyReasonNotificationHelper.EXTRA_QUEUE_ID, -1L)
        if (txId <= 0L && queueId <= 0L) return

        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        val handler = CoroutineExceptionHandler { _, _ -> }
        CoroutineScope(SupervisorJob() + Dispatchers.IO + handler).launch {
            try {
                val app = appContext as? FinanceApplication
                val repository = app?.container?.financeRepository
                    ?: FinanceRepository(FinanceDatabase.getInstance(appContext))

                when (action) {
                    VerifyReasonNotificationHelper.ACTION_INLINE_REPLY -> {
                        val results = RemoteInput.getResultsFromIntent(intent)
                        val replyText = results
                            ?.getCharSequence(VerifyReasonNotificationHelper.KEY_INLINE_REASON_REPLY)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (replyText.isNotBlank() && txId > 0L) {
                            repository.confirmVerifyReasonItem(
                                transactionId = txId,
                                userReason = replyText,
                                applyAlways = false
                            )
                        }
                    }
                    VerifyReasonNotificationHelper.ACTION_LATER -> {
                        if (queueId > 0L) {
                            repository.markVerifyReasonLater(queueId)
                        } else if (txId > 0L) {
                            repository.markVerifyReasonLaterByTransactionId(txId)
                        }
                    }
                }
                if (txId > 0L) {
                    VerifyReasonNotificationHelper.cancelVerifyNotification(appContext, txId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep notification action receiver crash-safe
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
