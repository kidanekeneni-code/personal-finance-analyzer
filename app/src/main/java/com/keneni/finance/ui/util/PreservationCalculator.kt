package com.keneni.finance.ui.util

import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.DetectedAccountBalance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.round

data class PreservationChartPoint(
    val dayOffset: Int,
    val label: String,
    val value: Double
)

data class PreservationPrediction(
    val hasValidBalance: Boolean = false,
    val hasEnoughData: Boolean = false,
    val isZeroSpend: Boolean = false,
    val dailyAverageSpend: Double = 0.0,
    val daysUntilEmpty: Int? = null,
    val predictedEmptyDate: LocalDate? = null,
    val nearestPayDateItem: PreservedMoneyEntity? = null,
    val plannedDeclinePoints: List<PreservationChartPoint> = emptyList(),
    val actualTrendPoints: List<PreservationChartPoint> = emptyList()
)

data class PreservationSummary(
    val totalBalance: Double = 0.0,
    val preservedTotal: Double = 0.0,
    val freeToSpend: Double = 0.0,
    val isShortfall: Boolean = false,
    val shortfallAmount: Double = 0.0,
    val activeItems: List<PreservedMoneyEntity> = emptyList(),
    val dueReminders: List<PreservedMoneyEntity> = emptyList(),
    val prediction: PreservationPrediction = PreservationPrediction()
)

data class PreservationSpendWarning(
    val shouldWarn: Boolean = false,
    val isAlreadyShortfall: Boolean = false,
    val touchedItems: List<PreservedMoneyEntity> = emptyList(),
    val primaryReason: String = "",
    val remainingFreeAfterSpend: Double = 0.0,
    val preservedTotal: Double = 0.0,
    val shortfallAmount: Double = 0.0
)

/**
 * Pure Kotlin calculator for PocketNest v1.2.1 Preservation maths:
 * - Total balance is never altered merely by creating a preservation.
 * - Free to spend = totalBalance - preservedTotal (clamped >= 0.0 for display; shortfall reported separately).
 * - Unassigned preservations apply to the SIM total; account-specific apply to that account AND total.
 * - Predictions use free-to-spend and report honest insufficient-data / zero-spend states.
 */
object PreservationCalculator {

    private val shortDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d", Locale.US)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatShortDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().format(shortDateFormatter)

    /**
     * Filters active preservations for a given SIM profile and optional account scope.
     * When [accountKey] is null, returns all active preservations for that SIM profile.
     * When [accountKey] is provided, returns only preservations specifically linked to that account.
     */
    fun activeForScope(
        allPreservations: List<PreservedMoneyEntity>,
        simProfileId: Long,
        accountKey: String? = null
    ): List<PreservedMoneyEntity> {
        return allPreservations
            .filter { item ->
                item.simProfileId == simProfileId &&
                    item.status == PreservedMoneyEntity.STATUS_ACTIVE &&
                    item.amount.isFinite() && item.amount > 0.0 &&
                    (accountKey == null || item.accountKey.equals(accountKey, ignoreCase = true))
            }
            .sortedWith(
                compareBy<PreservedMoneyEntity> { it.payDateEpochMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.id }
            )
    }

    /**
     * Total active preserved amount for a SIM profile (or specific account when [accountKey] is given).
     */
    fun totalPreservedAmount(
        allPreservations: List<PreservedMoneyEntity>,
        simProfileId: Long,
        accountKey: String? = null
    ): Double = activeForScope(allPreservations, simProfileId, accountKey).sumOf { it.amount }

    /**
     * Computes complete Preservation summary including free-to-spend, shortfall, due reminders,
     * and free-money runway prediction + chart points.
     */
    fun summarize(
        totalBalance: Double,
        hasValidBalance: Boolean,
        allPreservations: List<PreservedMoneyEntity>,
        simProfileId: Long,
        simApprovedTransactions: List<TransactionWithCategory> = emptyList(),
        simBalances: List<DetectedAccountBalance> = emptyList(),
        accountKey: String? = null,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PreservationSummary {
        val safeTotal = if (hasValidBalance && totalBalance.isFinite()) totalBalance.coerceAtLeast(0.0) else 0.0
        val activeItems = activeForScope(allPreservations, simProfileId, accountKey)
        val preservedTotal = activeItems.sumOf { it.amount }
        val diff = safeTotal - preservedTotal
        val isShortfall = hasValidBalance && preservedTotal > 0.0 && diff < -0.005
        val shortfallAmount = if (isShortfall) (-diff) else 0.0
        val freeToSpend = if (diff > 0.0) diff else 0.0

        val dueReminders = activeItems.filter { item ->
            val payMillis = item.payDateEpochMillis ?: return@filter false
            val payDate = Instant.ofEpochMilli(payMillis).atZone(zoneId).toLocalDate()
            !payDate.isAfter(referenceDate)
        }

        val prediction = computePrediction(
            freeToSpend = freeToSpend,
            totalBalance = safeTotal,
            hasValidBalance = hasValidBalance,
            preservedTotal = preservedTotal,
            activeItems = activeItems,
            simApprovedTransactions = simApprovedTransactions,
            simBalances = simBalances,
            referenceDate = referenceDate,
            zoneId = zoneId
        )

        return PreservationSummary(
            totalBalance = safeTotal,
            preservedTotal = preservedTotal,
            freeToSpend = freeToSpend,
            isShortfall = isShortfall,
            shortfallAmount = shortfallAmount,
            activeItems = activeItems,
            dueReminders = dueReminders,
            prediction = prediction
        )
    }

    /**
     * Evaluates whether an expense of [expenseAmount] would dip into preserved money.
     * Never blocks saving a real transaction; strictly produces warning metadata.
     */
    fun evaluateSpendWarning(
        expenseAmount: Double,
        currentBalance: Double?,
        allPreservations: List<PreservedMoneyEntity>,
        simProfileId: Long,
        accountKey: String? = null
    ): PreservationSpendWarning {
        if (!expenseAmount.isFinite() || expenseAmount <= 0.0) return PreservationSpendWarning()
        if (currentBalance == null || !currentBalance.isFinite()) return PreservationSpendWarning()

        val activeItems = activeForScope(allPreservations, simProfileId, accountKey = null)
        if (activeItems.isEmpty()) return PreservationSpendWarning()

        val scopedItems = if (!accountKey.isNullOrBlank()) {
            val linked = activeItems.filter { it.accountKey.equals(accountKey, ignoreCase = true) }
            val unassigned = activeItems.filter { it.accountKey.isNullOrBlank() }
            if (linked.isNotEmpty()) linked + unassigned else activeItems
        } else {
            activeItems
        }
        val preservedTotal = scopedItems.sumOf { it.amount }
        if (preservedTotal <= 0.0) return PreservationSpendWarning()

        val freeBefore = currentBalance - preservedTotal
        val freeAfter = currentBalance - expenseAmount - preservedTotal
        val isAlreadyShortfall = freeBefore < -0.005
        val wouldTouchPreserved = freeAfter < -0.005

        if (!wouldTouchPreserved && !isAlreadyShortfall) {
            return PreservationSpendWarning(
                shouldWarn = false,
                remainingFreeAfterSpend = freeAfter.coerceAtLeast(0.0),
                preservedTotal = preservedTotal
            )
        }

        val nearest = scopedItems.firstOrNull()
        val shortfall = (-freeAfter).coerceAtLeast(0.0)
        return PreservationSpendWarning(
            shouldWarn = true,
            isAlreadyShortfall = isAlreadyShortfall,
            touchedItems = scopedItems,
            primaryReason = nearest?.reason.orEmpty(),
            remainingFreeAfterSpend = freeAfter.coerceAtLeast(0.0),
            preservedTotal = preservedTotal,
            shortfallAmount = shortfall
        )
    }

    /**
     * Predicts how many days free-to-spend money may last at the user's usual daily spending.
     * Uses recent 30-day approved non-internal expenses (reusing SavingsAndRunwayCalculator helpers)
     * and builds two clean series for the Canvas chart: planned free-money decline vs actual recent trend.
     */
    fun computePrediction(
        freeToSpend: Double,
        totalBalance: Double,
        hasValidBalance: Boolean,
        preservedTotal: Double,
        activeItems: List<PreservedMoneyEntity>,
        simApprovedTransactions: List<TransactionWithCategory>,
        simBalances: List<DetectedAccountBalance> = emptyList(),
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PreservationPrediction {
        val nearestPayItem = activeItems
            .filter { it.payDateEpochMillis != null }
            .minByOrNull { it.payDateEpochMillis!! }

        if (!hasValidBalance) {
            return PreservationPrediction(
                hasValidBalance = false,
                hasEnoughData = false,
                nearestPayDateItem = nearestPayItem
            )
        }

        val approved = simApprovedTransactions.filter { it.transaction.isApproved }
        val ownedLabels = simBalances
            .mapNotNull { ProviderRegistryLabel(it) }
            .toSet()

        val windowStart = referenceDate.minusDays(29)
        val recentExpenses = approved.filter { item ->
            val tx = item.transaction
            if (tx.type != TransactionType.EXPENSE || tx.excludeFromRunway) return@filter false
            val d = Instant.ofEpochMilli(tx.dateEpochMillis).atZone(zoneId).toLocalDate()
            !d.isBefore(windowStart) && !d.isAfter(referenceDate) &&
                !SavingsAndRunwayCalculator.isInternalTransferForRunway(tx, approved, ownedLabels)
        }

        if (recentExpenses.isEmpty()) {
            return PreservationPrediction(
                hasValidBalance = true,
                hasEnoughData = false,
                isZeroSpend = false,
                nearestPayDateItem = nearestPayItem
            )
        }

        // Group spending by day within the 30-day window
        val expenseByDay = recentExpenses.groupBy {
            Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
        }.mapValues { (_, list) -> list.sumOf { it.transaction.amount } }

        val oldestDay = expenseByDay.keys.minOrNull() ?: referenceDate
        val spanDays = max(1L, java.time.temporal.ChronoUnit.DAYS.between(oldestDay, referenceDate) + 1L)
            .toInt()
            .coerceIn(1, 30)
        val activeSpendDays = expenseByDay.size
        val totalRecentExpense = expenseByDay.values.sum()

        if (totalRecentExpense <= 0.005) {
            return PreservationPrediction(
                hasValidBalance = true,
                hasEnoughData = true,
                isZeroSpend = true,
                dailyAverageSpend = 0.0,
                daysUntilEmpty = null,
                predictedEmptyDate = null,
                nearestPayDateItem = nearestPayItem
            )
        }

        // Require at least 2 active spending days or 3 days of span to avoid wild single-purchase estimates
        val hasEnoughData = activeSpendDays >= 2 || spanDays >= 3
        val dailyAvg = round((totalRecentExpense / spanDays.toDouble()) * 100.0) / 100.0

        val actualTrendPoints = buildActualTrendPoints(
            referenceDate = referenceDate,
            currentFree = freeToSpend,
            expenseByDay = expenseByDay,
            incomeByDay = approved.filter { item ->
                val tx = item.transaction
                if (tx.type != TransactionType.INCOME || tx.excludeFromRunway) return@filter false
                val d = Instant.ofEpochMilli(tx.dateEpochMillis).atZone(zoneId).toLocalDate()
                !d.isBefore(referenceDate.minusDays(6)) && !d.isAfter(referenceDate) &&
                    !SavingsAndRunwayCalculator.isInternalTransferForRunway(tx, approved, ownedLabels)
            }.groupBy {
                Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
            }.mapValues { (_, list) -> list.sumOf { it.transaction.amount } }
        )

        if (!hasEnoughData || dailyAvg <= 0.005) {
            return PreservationPrediction(
                hasValidBalance = true,
                hasEnoughData = false,
                isZeroSpend = dailyAvg <= 0.005 && activeSpendDays > 0,
                dailyAverageSpend = dailyAvg,
                nearestPayDateItem = nearestPayItem,
                actualTrendPoints = actualTrendPoints
            )
        }

        val daysUntilEmpty = if (freeToSpend <= 0.0) {
            0
        } else {
            ceil(freeToSpend / dailyAvg).toInt().coerceIn(0, 3650)
        }
        val predictedDate = referenceDate.plusDays(daysUntilEmpty.toLong())

        val horizonDays = when {
            daysUntilEmpty <= 0 -> 7
            daysUntilEmpty <= 14 -> daysUntilEmpty.coerceAtLeast(5)
            else -> minOf(daysUntilEmpty, 30)
        }
        val plannedDeclinePoints = (0..horizonDays).map { day ->
            val value = (freeToSpend - dailyAvg * day).coerceAtLeast(0.0)
            val label = when (day) {
                0 -> "Now"
                horizonDays -> formatShortDate(referenceDate.plusDays(day.toLong()))
                else -> "+${day}d"
            }
            PreservationChartPoint(
                dayOffset = day,
                label = label,
                value = value
            )
        }

        return PreservationPrediction(
            hasValidBalance = true,
            hasEnoughData = true,
            isZeroSpend = false,
            dailyAverageSpend = dailyAvg,
            daysUntilEmpty = daysUntilEmpty,
            predictedEmptyDate = predictedDate,
            nearestPayDateItem = nearestPayItem,
            plannedDeclinePoints = plannedDeclinePoints,
            actualTrendPoints = actualTrendPoints
        )
    }

    private fun buildActualTrendPoints(
        referenceDate: LocalDate,
        currentFree: Double,
        expenseByDay: Map<LocalDate, Double>,
        incomeByDay: Map<LocalDate, Double>
    ): List<PreservationChartPoint> {
        // Reconstruct last 7 days of free-to-spend balance working backward from today
        val daysBack = 6
        val series = DoubleArray(daysBack + 1)
        series[daysBack] = currentFree.coerceAtLeast(0.0)
        for (idx in daysBack - 1 downTo 0) {
            val nextDay = referenceDate.minusDays((daysBack - 1 - idx).toLong())
            val spentNext = expenseByDay[nextDay] ?: 0.0
            val earnedNext = incomeByDay[nextDay] ?: 0.0
            series[idx] = (series[idx + 1] + spentNext - earnedNext).coerceAtLeast(0.0)
        }
        return (0..daysBack).map { i ->
            val date = referenceDate.minusDays((daysBack - i).toLong())
            val label = if (i == daysBack) "Today" else formatShortDate(date)
            PreservationChartPoint(
                dayOffset = i - daysBack,
                label = label,
                value = series[i]
            )
        }
    }

    private fun ProviderRegistryLabel(balance: DetectedAccountBalance): String? =
        com.keneni.finance.sms.ProviderRegistry.findByKey(balance.canonicalAccountKey)?.shortLabel
            ?: balance.accountDisplayName.takeIf { it.isNotBlank() }
}
