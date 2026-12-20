package com.keneni.finance.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Schedules and cancels permission-free inexact pay-date reminders via AlarmManager
 * (no SCHEDULE_EXACT_ALARM or RECEIVE_BOOT_COMPLETED permission required).
 * App startup and Home entry also re-check due reminders and re-arm active future alarms.
 */
object PreservationReminderScheduler {
    const val EXTRA_PRESERVATION_ID = "extra_preservation_id"
    const val EXTRA_PRESERVATION_REASON = "extra_preservation_reason"
    const val EXTRA_PRESERVATION_AMOUNT = "extra_preservation_amount"
    private const val REMINDER_HOUR = 9
    private const val REMINDER_MINUTE = 0
    private const val REQUEST_CODE_OFFSET = 710_000

    /**
     * Computes the trigger epoch millis for an optional pay date at 9:00 AM local time.
     * Returns null when [payDateEpochMillis] is null or the scheduled moment is already in the past
     * (in which case startup/Home due check handles it immediately without scheduling a stale alarm).
     */
    fun computeTriggerMillis(
        payDateEpochMillis: Long?,
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (payDateEpochMillis == null) return null
        val payDate: LocalDate = Instant.ofEpochMilli(payDateEpochMillis).atZone(zoneId).toLocalDate()
        val triggerAt = payDate
            .atTime(LocalTime.of(REMINDER_HOUR, REMINDER_MINUTE))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        return if (triggerAt > nowEpochMillis) triggerAt else null
    }

    /**
     * Returns true if a preservation item's pay date is eligible to have a future alarm scheduled.
     */
    fun shouldScheduleAlarm(
        item: PreservedMoneyEntity,
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (item.id <= 0L) return false
        if (item.status != PreservedMoneyEntity.STATUS_ACTIVE) return false
        if (item.reminderNotifiedAt != null) return false
        return computeTriggerMillis(item.payDateEpochMillis, nowEpochMillis, zoneId) != null
    }

    fun requestCodeFor(preservationId: Long): Int =
        REQUEST_CODE_OFFSET + (preservationId.toInt() and 0x0FFF_FFFF)

    fun buildAlarmIntent(
        context: Context,
        preservationId: Long,
        reason: String = "",
        amount: Double = 0.0
    ): Intent = Intent(context, PreservationReminderReceiver::class.java).apply {
        action = "com.keneni.finance.ACTION_PRESERVATION_REMINDER_$preservationId"
        putExtra(EXTRA_PRESERVATION_ID, preservationId)
        putExtra(EXTRA_PRESERVATION_REASON, reason)
        putExtra(EXTRA_PRESERVATION_AMOUNT, amount)
    }

    fun scheduleReminder(
        context: Context,
        preservationId: Long,
        reason: String,
        amount: Double,
        payDateEpochMillis: Long?,
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        cancelReminder(context, preservationId)
        val triggerAt = computeTriggerMillis(payDateEpochMillis, nowEpochMillis, zoneId) ?: return false
        val alarmManager = runCatching {
            context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        }.getOrNull() ?: return false
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(preservationId),
            buildAlarmIntent(context, preservationId, reason, amount),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }.isSuccess
    }

    fun cancelReminder(context: Context, preservationId: Long) {
        if (preservationId <= 0L) return
        val alarmManager = runCatching {
            context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        }.getOrNull() ?: return
        val existing = PendingIntent.getBroadcast(
            context,
            requestCodeFor(preservationId),
            buildAlarmIntent(context, preservationId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(existing) }
        runCatching { existing.cancel() }
    }

    fun rescheduleAllActive(
        context: Context,
        items: List<PreservedMoneyEntity>,
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        var scheduledCount = 0
        for (item in items) {
            if (shouldScheduleAlarm(item, nowEpochMillis, zoneId)) {
                val ok = scheduleReminder(
                    context = context,
                    preservationId = item.id,
                    reason = item.reason,
                    amount = item.amount,
                    payDateEpochMillis = item.payDateEpochMillis,
                    nowEpochMillis = nowEpochMillis,
                    zoneId = zoneId
                )
                if (ok) scheduledCount++
            } else {
                cancelReminder(context, item.id)
            }
        }
        return scheduledCount
    }
}
