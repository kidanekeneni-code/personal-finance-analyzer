package com.keneni.finance.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.keneni.finance.FinanceApplication
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.repository.FinanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives scheduled inexact pay-date reminders for preserved money.
 * Re-verifies the item is still ACTIVE and due in Room before marking notified
 * and posting the notification (safe against stale alarms after Paid/Cancel/Delete).
 */
class PreservationReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val preservationId = intent?.getLongExtra(PreservationReminderScheduler.EXTRA_PRESERVATION_ID, -1L) ?: -1L
        if (preservationId <= 0L) return

        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repository = (appContext as? FinanceApplication)?.container?.financeRepository
                    ?: FinanceRepository(FinanceDatabase.getInstance(appContext))
                val dueItems = repository.checkAndRecordDuePreservations()
                dueItems.forEach { item ->
                    SmsTransactionReceiver.postPreservationReminderNotification(
                        context = appContext,
                        preservationId = item.id,
                        reason = item.reason,
                        amount = item.amount
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep receiver crash-safe
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
