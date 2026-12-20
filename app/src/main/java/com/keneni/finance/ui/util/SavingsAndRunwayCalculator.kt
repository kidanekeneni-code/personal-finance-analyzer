package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.SavingsContributionEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.ProviderRegistry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class GoalPaceStatus {
    ACHIEVED,
    AHEAD,
    ON_TRACK,
    NEEDS_ATTENTION,
    PAUSED
}

data class SavingsChartPoint(
    val label: String,
    val value: Double
)

data class RoutineCategoryInsight(
    val categoryName: String,
    val total30d: Double,
    val sharePercent: Int,
    val suggestedCutPercent: Int,
    val estimatedMonthlyGain: Double,
    val estimatedExtraRunwayDays: Int
)

data class MoneyRunwaySummary(
    val spendableBalance: Double = 0.0,
    val rawTrueBalance: Double = 0.0,
    val reservedGoalAmount: Double = 0.0,
    val hasValidBalance: Boolean = false,
    val isBalanceStale: Boolean = false,
    val hasEnoughData: Boolean = false,
    val daysOfHistory: Int = 0,
    val winsorisedDailyAvg30d: Double = 0.0,
    val dailyAvg7d: Double = 0.0,
    val predictedDaysPrimary: Int = 0,
    val predictedDaysMin: Int = 0,
    val predictedDaysMax: Int = 0,
    val safeToSpendToday: Double = 0.0,
    val spikeCappedDaysCount: Int = 0,
    val topRoutineTip: RoutineCategoryInsight? = null
)

data class SavingsGoalProgressSummary(
    val goal: SavingsGoalEntity,
    val percentComplete: Int,
    val remainingAmount: Double,
    val daysElapsed: Int,
    val totalDays: Int,
    val daysRemaining: Int,
    val expectedSavedByToday: Double,
    val paceRatio: Double,
    val status: GoalPaceStatus,
    val suggestedPerDay: Double,
    val suggestedPerWeek: Double,
    val suggestedPerMonth: Double,
    val catchUpPerDay: Double,
    val catchUpPerWeek: Double,
    val catchUpPerMonth: Double,
    val plannedLinePoints: List<SavingsChartPoint>,
    val actualLinePoints: List<SavingsChartPoint>
)

data class CategoryRoutineDelta(
    val categoryName: String,
    val prePlanDailyAvg: Double,
    val duringPlanDailyAvg: Double,
    val deltaPercent: Int,
    val totalDuringPlan: Double
)

data class DaySpendingSummary(
    val date: LocalDate,
    val totalSpent: Double
)

data class SavingsGoalResultSummary(
    val goal: SavingsGoalEntity,
    val accomplished: Boolean,
    val isEndedOrCompleted: Boolean,
    val percentReached: Int,
    val targetAmount: Double,
    val savedAmount: Double,
    val totalDays: Int,
    val elapsedDays: Int,
    val dailyRoutineDuringPlan: Double,
    val dailyRoutineBeforePlan: Double,
    val categoryDeltas: List<CategoryRoutineDelta>,
    val prePlanDailyIncome: Double,
    val duringPlanDailyIncome: Double,
    val bestSavingDays: List<LocalDate>,
    val biggestSpendingDays: List<DaySpendingSummary>,
    val topExpensesDuringPlan: List<TransactionWithCategory>,
    val missedContributionPeriods: Int,
    val plannedLinePoints: List<SavingsChartPoint>,
    val actualLinePoints: List<SavingsChartPoint>
)

data class SavingsPlanComparison(
    val planA: SavingsGoalResultSummary,
    val planB: SavingsGoalResultSummary,
    val sharedCategoryNames: List<String>
)

enum class DailyLimitStatus {
    SAFE,
    NEAR_LIMIT,
    OVER_LIMIT
}

data class DailySpendingLimitSummary(
    val dailyLimit: Double = 0.0,
    val autoCalculatedLimit: Double = 0.0,
    val isManualOverride: Boolean = false,
    val spentToday: Double = 0.0,
    val remainingToday: Double = 0.0,
    val overByToday: Double = 0.0,
    val usageRatio: Double = 0.0,
    val status: DailyLimitStatus = DailyLimitStatus.SAFE,
    val hasValidLimit: Boolean = false
)

/**
 * Pure Kotlin calculator for:
 * - Winsorised 30-day routine spending (including zero-spend calendar days, 3x non-zero median cap,
 *   cold-start denominator >= 7, internal transfer / income / failed / excluded one-off filtering)
 * - Honest whole-day money runway range ("About X-Y days") & safe-to-spend today
 * - Savings goal wizard pacing, gentle frequency-aware status ("Needs attention", never shaming),
 *   separate contribution tracking, planned-vs-actual two-line points, destination result statistics,
 *   and side-by-side plan comparison.
 */
object SavingsAndRunwayCalculator {

    private const val STALE_BALANCE_DAYS = 7L

    fun isInternalTransferForRunway(
        tx: TransactionEntity,
        allApprovedForSim: List<TransactionWithCategory>,
        ownedAccountShortLabels: Set<String>
    ): Boolean {
        if (tx.excludeFromRunway) return true
        val bank = tx.counterpartyBank?.trim()
        val hasMatchingCounterpartIncome = allApprovedForSim.any { candidate ->
            val c = candidate.transaction
            c.id != tx.id &&
                c.type == TransactionType.INCOME &&
                c.simProfileId == tx.simProfileId &&
                abs(c.dateEpochMillis - tx.dateEpochMillis) <= 15L * 60L * 1000L &&
                abs(c.amount - tx.amount) <= max(15.0, tx.amount * 0.025) &&
                !c.paymentMethod.equals(tx.paymentMethod, ignoreCase = true)
        }
        if (hasMatchingCounterpartIncome) return true

        // Pure own-bank transfer without a person name (e.g., CBE -> Telebirr when both belong to this SIM)
        if (!bank.isNullOrBlank() &&
            ownedAccountShortLabels.any { it.equals(bank, ignoreCase = true) } &&
            tx.reasonSource != TransactionEntity.REASON_SOURCE_USER_EDITED
        ) {
            val inferredTitleSpec = ProviderRegistry.resolveBankShortLabel(tx.title)
            val inferredNoteSpec = ProviderRegistry.resolveBankShortLabel(tx.note)
            if (inferredTitleSpec != null || inferredNoteSpec != null) {
                return true
            }
        }
        return false
    }

    fun computeMoneyRunway(
        simTransactions: List<TransactionWithCategory>,
        simBalances: List<DetectedAccountBalance>,
        activeGoals: List<SavingsGoalEntity>,
        reserveSavingsInRunway: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        preservedAmount: Double = 0.0
    ): MoneyRunwaySummary {
        val approved = simTransactions.filter { it.transaction.isApproved }
        val ownedLabels = simBalances
            .map { ProviderRegistry.findByKey(it.canonicalAccountKey)?.shortLabel ?: it.accountDisplayName }
            .toSet()

        val eligibleExpenses = approved.filter { item ->
            val tx = item.transaction
            tx.type == TransactionType.EXPENSE &&
                !tx.excludeFromRunway &&
                !isInternalTransferForRunway(tx, approved, ownedLabels)
        }

        val validBalances = simBalances.filter { it.balance.isFinite() && it.balance >= 0.0 }
        val rawTrueBalance = validBalances.sumOf { it.balance }
        val latestBalanceDate = validBalances.maxOfOrNull {
            Instant.ofEpochMilli(it.dateEpochMillis).atZone(zoneId).toLocalDate()
        }
        val isBalanceStale = latestBalanceDate != null &&
            ChronoUnit.DAYS.between(latestBalanceDate, referenceDate) > STALE_BALANCE_DAYS
        val hasValidBalance = validBalances.isNotEmpty()

        val reservedGoalAmount = if (reserveSavingsInRunway) {
            activeGoals.filter { !it.isPaused && it.completedAt == null }
                .sumOf { it.currentSavedAmount.coerceAtLeast(0.0) }
        } else {
            0.0
        }
        val safePreserved = preservedAmount.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val spendableBalance = if (hasValidBalance) {
            (rawTrueBalance - reservedGoalAmount - safePreserved).coerceAtLeast(0.0)
        } else {
            0.0
        }

        if (eligibleExpenses.isEmpty()) {
            return MoneyRunwaySummary(
                spendableBalance = spendableBalance,
                rawTrueBalance = rawTrueBalance,
                reservedGoalAmount = reservedGoalAmount,
                hasValidBalance = hasValidBalance,
                isBalanceStale = isBalanceStale,
                hasEnoughData = false,
                daysOfHistory = 0,
                safeToSpendToday = 0.0
            )
        }

        val windowStart30 = referenceDate.minusDays(29)
        val windowStart7 = referenceDate.minusDays(6)

        val expenses30d = eligibleExpenses.filter {
            val d = Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
            !d.isBefore(windowStart30) && !d.isAfter(referenceDate)
        }
        if (expenses30d.isEmpty()) {
            return MoneyRunwaySummary(
                spendableBalance = spendableBalance,
                rawTrueBalance = rawTrueBalance,
                reservedGoalAmount = reservedGoalAmount,
                hasValidBalance = hasValidBalance,
                isBalanceStale = isBalanceStale,
                hasEnoughData = false,
                daysOfHistory = 0,
                safeToSpendToday = 0.0
            )
        }

        val earliestDate = expenses30d.minOf {
            Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
        }
        val spanDays = (ChronoUnit.DAYS.between(earliestDate, referenceDate).toInt() + 1).coerceIn(1, 30)
        val effectiveDenominator30 = max(7, spanDays)
        val calStart30 = referenceDate.minusDays((effectiveDenominator30 - 1).toLong())

        val spendByDay = expenses30d.groupBy {
            Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
        }.mapValues { (_, list) -> list.sumOf { it.transaction.amount } }

        val dailyTotals30 = (0 until effectiveDenominator30).map { offset ->
            val d = calStart30.plusDays(offset.toLong())
            spendByDay[d] ?: 0.0
        }

        val nonZeroDays = dailyTotals30.filter { it > 0.0 }.sorted()
        val typicalNonZero = if (nonZeroDays.isEmpty()) {
            0.0
        } else if (nonZeroDays.size % 2 == 1) {
            nonZeroDays[nonZeroDays.size / 2]
        } else {
            (nonZeroDays[nonZeroDays.size / 2 - 1] + nonZeroDays[nonZeroDays.size / 2]) / 2.0
        }
        val spikeCap = if (nonZeroDays.size >= 3 && typicalNonZero > 0.0) typicalNonZero * 3.0 else Double.MAX_VALUE

        var spikeCappedCount = 0
        val cappedDaily30 = dailyTotals30.map { amount ->
            if (amount > spikeCap) {
                spikeCappedCount++
                spikeCap
            } else {
                amount
            }
        }
        val avg30d = cappedDaily30.sum() / effectiveDenominator30.toDouble()

        val dailyTotals7 = (0 until 7).map { offset ->
            val d = windowStart7.plusDays(offset.toLong())
            val raw = spendByDay[d] ?: 0.0
            if (raw > spikeCap) spikeCap else raw
        }
        val avg7d = dailyTotals7.sum() / 7.0

        val hasEnoughData = expenses30d.size >= 3 && spanDays >= 3 && avg30d > 0.0

        val primaryDays = if (hasValidBalance && avg30d > 0.0) {
            (spendableBalance / avg30d).roundToInt().coerceAtLeast(0)
        } else {
            0
        }

        val (minDays, maxDays) = if (!hasValidBalance || avg30d <= 0.0 || spendableBalance <= 0.0) {
            0 to 0
        } else {
            val d30 = spendableBalance / avg30d
            val d7 = if (avg7d > avg30d * 0.2) spendableBalance / avg7d else d30
            var lo = floor(min(d30, d7)).toInt().coerceAtLeast(0)
            var hi = ceil(max(d30, d7)).toInt().coerceAtLeast(lo)
            if (hi - lo < 2 && primaryDays >= 4) {
                lo = floor(primaryDays * 0.88).toInt().coerceAtLeast(0)
                hi = ceil(primaryDays * 1.12).toInt().coerceAtLeast(lo)
            }
            lo to hi
        }

        // Safe-to-spend today must NEVER be positive when balance is missing, zero, or stale
        val safeToday = if (!hasValidBalance || isBalanceStale || spendableBalance <= 0.0 || avg30d <= 0.0) {
            0.0
        } else if (primaryDays < 7) {
            (spendableBalance / 7.0).coerceAtMost(spendableBalance)
        } else {
            avg30d.coerceAtMost(spendableBalance)
        }

        val topTip = computeTopRoutineTip(
            expenses30d = expenses30d,
            avg30d = avg30d,
            spendableBalance = spendableBalance,
            primaryDays = primaryDays
        )

        return MoneyRunwaySummary(
            spendableBalance = spendableBalance,
            rawTrueBalance = rawTrueBalance,
            reservedGoalAmount = reservedGoalAmount,
            hasValidBalance = hasValidBalance,
            isBalanceStale = isBalanceStale,
            hasEnoughData = hasEnoughData,
            daysOfHistory = spanDays,
            winsorisedDailyAvg30d = avg30d,
            dailyAvg7d = avg7d,
            predictedDaysPrimary = primaryDays,
            predictedDaysMin = minDays,
            predictedDaysMax = maxDays,
            safeToSpendToday = safeToday,
            spikeCappedDaysCount = spikeCappedCount,
            topRoutineTip = topTip
        )
    }

    private fun computeTopRoutineTip(
        expenses30d: List<TransactionWithCategory>,
        avg30d: Double,
        spendableBalance: Double,
        primaryDays: Int
    ): RoutineCategoryInsight? {
        if (expenses30d.size < 3 || avg30d <= 0.0) return null
        val total30d = expenses30d.sumOf { it.transaction.amount }
        if (total30d <= 0.0) return null

        val discretionary = expenses30d
            .groupBy { ReasonCategoryClassifier.resolveForTransaction(it).name }
            .filter { (cat, list) ->
                !cat.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) &&
                    !cat.equals("Rent", ignoreCase = true) &&
                    !cat.equals("Health", ignoreCase = true) &&
                    !cat.equals("Education", ignoreCase = true) &&
                    list.size >= 3
            }
            .mapNotNull { (cat, list) ->
                val sum = list.sumOf { it.transaction.amount }
                val share = ((sum / total30d) * 100.0).roundToInt()
                if (share < 15) return@mapNotNull null
                val cutPercent = 20
                val monthlyGain = sum * (cutPercent / 100.0)
                val dailySaving = monthlyGain / 30.0
                val newDailyAvg = (avg30d - dailySaving).coerceAtLeast(1.0)
                val extraDays = if (spendableBalance > 0.0) {
                    ((spendableBalance / newDailyAvg).roundToInt() - primaryDays).coerceAtLeast(1)
                } else {
                    1
                }
                RoutineCategoryInsight(
                    categoryName = cat,
                    total30d = sum,
                    sharePercent = share,
                    suggestedCutPercent = cutPercent,
                    estimatedMonthlyGain = monthlyGain,
                    estimatedExtraRunwayDays = extraDays
                )
            }
            .maxByOrNull { it.total30d }

        return discretionary
    }

    fun computeGoalProgress(
        goal: SavingsGoalEntity,
        contributions: List<SavingsContributionEntity> = emptyList(),
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SavingsGoalProgressSummary {
        val startDate = Instant.ofEpochMilli(goal.createdAt).atZone(zoneId).toLocalDate()
        val targetDate = Instant.ofEpochMilli(goal.targetDateEpochMillis).atZone(zoneId).toLocalDate()
        val totalDays = ChronoUnit.DAYS.between(startDate, targetDate).toInt().coerceAtLeast(1)
        val rawElapsed = ChronoUnit.DAYS.between(startDate, referenceDate).toInt().coerceAtLeast(0)
        val daysElapsed = if (goal.isOpenEnded) rawElapsed else rawElapsed.coerceAtMost(totalDays)
        val daysRemaining = if (goal.isOpenEnded) 0 else (totalDays - rawElapsed).coerceAtLeast(0)

        val target = goal.targetAmount.coerceAtLeast(1.0)
        val starting = goal.startingAmount.coerceAtLeast(0.0)
        val saved = goal.currentSavedAmount.coerceAtLeast(0.0)
        val remaining = (target - saved).coerceAtLeast(0.0)
        val percent = ((saved / target) * 100.0).roundToInt().coerceIn(0, 100)

        val expectedByToday = if (goal.isOpenEnded) {
            saved
        } else {
            starting + (target - starting).coerceAtLeast(0.0) * (daysElapsed.toDouble() / totalDays.toDouble())
        }
        val paceRatio = if (expectedByToday > 0.0) saved / expectedByToday else 1.0

        val status = when {
            saved >= target || goal.completedAt != null -> GoalPaceStatus.ACHIEVED
            goal.isPaused -> GoalPaceStatus.PAUSED
            goal.isOpenEnded -> GoalPaceStatus.ON_TRACK
            goal.frequency == SavingsGoalEntity.FREQUENCY_WEEKLY && rawElapsed < 7 -> GoalPaceStatus.ON_TRACK
            goal.frequency == SavingsGoalEntity.FREQUENCY_MONTHLY && rawElapsed < 30 -> GoalPaceStatus.ON_TRACK
            paceRatio >= 1.10 -> GoalPaceStatus.AHEAD
            paceRatio >= 0.95 -> GoalPaceStatus.ON_TRACK
            else -> GoalPaceStatus.NEEDS_ATTENTION
        }

        val initialToSave = (target - starting).coerceAtLeast(0.0)
        val suggestedPerDay = initialToSave / totalDays.toDouble()
        val suggestedPerWeek = initialToSave / max(1.0, totalDays / 7.0)
        val suggestedPerMonth = initialToSave / max(1.0, totalDays / 30.0)

        val activeRemDays = max(1, daysRemaining)
        val catchUpPerDay = remaining / activeRemDays.toDouble()
        val catchUpPerWeek = remaining / max(1.0, activeRemDays / 7.0)
        val catchUpPerMonth = remaining / max(1.0, activeRemDays / 30.0)

        val (plannedSeries, actualSeries) = buildPlannedVsActualSeries(
            goal = goal,
            contributions = contributions,
            startDate = startDate,
            endDate = if (goal.isOpenEnded) referenceDate.plusDays(1) else targetDate,
            referenceDate = referenceDate,
            zoneId = zoneId
        )

        return SavingsGoalProgressSummary(
            goal = goal,
            percentComplete = percent,
            remainingAmount = remaining,
            daysElapsed = daysElapsed,
            totalDays = totalDays,
            daysRemaining = daysRemaining,
            expectedSavedByToday = expectedByToday,
            paceRatio = paceRatio,
            status = status,
            suggestedPerDay = suggestedPerDay,
            suggestedPerWeek = suggestedPerWeek,
            suggestedPerMonth = suggestedPerMonth,
            catchUpPerDay = catchUpPerDay,
            catchUpPerWeek = catchUpPerWeek,
            catchUpPerMonth = catchUpPerMonth,
            plannedLinePoints = plannedSeries,
            actualLinePoints = actualSeries
        )
    }

    private fun buildPlannedVsActualSeries(
        goal: SavingsGoalEntity,
        contributions: List<SavingsContributionEntity>,
        startDate: LocalDate,
        endDate: LocalDate,
        referenceDate: LocalDate,
        zoneId: ZoneId
    ): Pair<List<SavingsChartPoint>, List<SavingsChartPoint>> {
        val span = ChronoUnit.DAYS.between(startDate, endDate).toInt().coerceAtLeast(1)
        val steps = 6
        val goalContribs = contributions.filter { it.goalId == goal.id }

        val planned = (0..steps).map { idx ->
            val frac = idx.toDouble() / steps.toDouble()
            val d = startDate.plusDays((span * frac).roundToInt().toLong())
            val plannedVal = goal.startingAmount + (goal.targetAmount - goal.startingAmount).coerceAtLeast(0.0) * frac
            SavingsChartPoint(
                label = "${d.monthValue}/${d.dayOfMonth}",
                value = plannedVal.coerceAtLeast(0.0)
            )
        }

        val actual = (0..steps).mapNotNull { idx ->
            val frac = idx.toDouble() / steps.toDouble()
            val d = startDate.plusDays((span * frac).roundToInt().toLong())
            if (d.isAfter(referenceDate) && idx > 0) {
                return@mapNotNull null
            }
            val valueAtDate = if (goalContribs.isNotEmpty()) {
                val addedByDate = goalContribs
                    .filter {
                        val cd = Instant.ofEpochMilli(it.dateEpochMillis).atZone(zoneId).toLocalDate()
                        !cd.isAfter(d)
                    }
                    .sumOf { it.amount }
                max(goal.startingAmount, min(goal.currentSavedAmount, goal.startingAmount + addedByDate))
            } else {
                if (!d.isAfter(startDate)) goal.startingAmount
                else goal.startingAmount + (goal.currentSavedAmount - goal.startingAmount) * frac
            }
            SavingsChartPoint(
                label = "${d.monthValue}/${d.dayOfMonth}",
                value = valueAtDate.coerceAtLeast(0.0)
            )
        }.ifEmpty {
            listOf(
                SavingsChartPoint("${startDate.monthValue}/${startDate.dayOfMonth}", goal.startingAmount),
                SavingsChartPoint("${referenceDate.monthValue}/${referenceDate.dayOfMonth}", goal.currentSavedAmount)
            )
        }

        return planned to actual
    }

    fun computeGoalResultSummary(
        goal: SavingsGoalEntity,
        contributions: List<SavingsContributionEntity>,
        simTransactions: List<TransactionWithCategory>,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SavingsGoalResultSummary {
        val startDate = Instant.ofEpochMilli(goal.createdAt).atZone(zoneId).toLocalDate()
        val targetDate = Instant.ofEpochMilli(goal.targetDateEpochMillis).atZone(zoneId).toLocalDate()
        val completionDate = goal.completedAt?.let {
            Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
        }
        val endEvalDate = when {
            completionDate != null -> completionDate
            !goal.isOpenEnded && referenceDate.isAfter(targetDate) -> targetDate
            else -> referenceDate
        }

        val totalDays = ChronoUnit.DAYS.between(startDate, targetDate).toInt().coerceAtLeast(1)
        val elapsedDays = ChronoUnit.DAYS.between(startDate, endEvalDate).toInt().coerceAtLeast(1)
        val accomplished = goal.currentSavedAmount >= goal.targetAmount || goal.completedAt != null
        val isEndedOrCompleted = accomplished || (!goal.isOpenEnded && !referenceDate.isBefore(targetDate))
        val percent = ((goal.currentSavedAmount / goal.targetAmount.coerceAtLeast(1.0)) * 100.0)
            .roundToInt()
            .coerceIn(0, 999)

        val approvedForSim = simTransactions.filter {
            it.transaction.isApproved && it.transaction.simProfileId == goal.simProfileId
        }

        val prePlanStart = startDate.minusDays(30)
        val prePlanEnd = startDate.minusDays(1)
        val prePlanTxs = approvedForSim.filter {
            val d = Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
            !d.isBefore(prePlanStart) && !d.isAfter(prePlanEnd)
        }
        val duringPlanTxs = approvedForSim.filter {
            val d = Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()
            !d.isBefore(startDate) && !d.isAfter(endEvalDate)
        }

        val prePlanDays = 30.0
        val prePlanExpenses = prePlanTxs.filter { it.transaction.type == TransactionType.EXPENSE && !it.transaction.excludeFromRunway }
        val duringPlanExpenses = duringPlanTxs.filter { it.transaction.type == TransactionType.EXPENSE && !it.transaction.excludeFromRunway }

        val dailyRoutineBefore = prePlanExpenses.sumOf { it.transaction.amount } / prePlanDays
        val dailyRoutineDuring = duringPlanExpenses.sumOf { it.transaction.amount } / elapsedDays.toDouble()

        val preDailyIncome = prePlanTxs.filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount } / prePlanDays
        val duringDailyIncome = duringPlanTxs.filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount } / elapsedDays.toDouble()

        // Category deltas vs pre-plan routine
        val preByCat = prePlanExpenses.groupBy { ReasonCategoryClassifier.resolveForTransaction(it).name }
        val duringByCat = duringPlanExpenses.groupBy { ReasonCategoryClassifier.resolveForTransaction(it).name }
        val allCatNames = (preByCat.keys + duringByCat.keys)
            .filter { !it.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) }

        val categoryDeltas = allCatNames.mapNotNull { catName ->
            val preList = preByCat[catName].orEmpty()
            val duringList = duringByCat[catName].orEmpty()
            val preTotal = preList.sumOf { it.transaction.amount }
            val duringTotal = duringList.sumOf { it.transaction.amount }
            val preDaily = preTotal / prePlanDays
            val duringDaily = duringTotal / elapsedDays.toDouble()
            if (preDaily <= 0.0 && duringTotal <= 0.0) return@mapNotNull null
            if (preList.isEmpty() && duringList.isEmpty()) return@mapNotNull null
            val deltaPct = if (preDaily > 0.0) {
                (((duringDaily - preDaily) / preDaily) * 100.0).roundToInt()
            } else {
                100
            }
            CategoryRoutineDelta(
                categoryName = catName,
                prePlanDailyAvg = preDaily,
                duringPlanDailyAvg = duringDaily,
                deltaPercent = deltaPct,
                totalDuringPlan = duringTotal
            )
        }.sortedByDescending { abs(it.deltaPercent) }

        val goalContribs = contributions.filter { it.goalId == goal.id }
        val bestSavingDays = goalContribs
            .groupBy { Instant.ofEpochMilli(it.dateEpochMillis).atZone(zoneId).toLocalDate() }
            .entries
            .sortedByDescending { it.value.sumOf { c -> c.amount } }
            .take(3)
            .map { it.key }

        val spendByDay = duringPlanExpenses
            .groupBy { Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate() }
            .map { (d, list) -> DaySpendingSummary(d, list.sumOf { it.transaction.amount }) }
        val biggestSpendingDays = spendByDay.sortedByDescending { it.totalSpent }.take(3)
        val topExpenses = duringPlanExpenses.sortedByDescending { it.transaction.amount }.take(3)

        val intervalDays = when (goal.frequency) {
            SavingsGoalEntity.FREQUENCY_DAILY -> 1
            SavingsGoalEntity.FREQUENCY_MONTHLY -> 30
            else -> 7
        }
        val expectedPeriods = (elapsedDays / intervalDays).coerceAtLeast(if (elapsedDays >= intervalDays) 1 else 0)
        val actualContributionPeriods = goalContribs
            .filter { it.amount > 0.0 }
            .map {
                val cd = Instant.ofEpochMilli(it.dateEpochMillis).atZone(zoneId).toLocalDate()
                ChronoUnit.DAYS.between(startDate, cd).toInt().coerceAtLeast(0) / intervalDays
            }
            .distinct()
            .count()
        val missedPeriods = (expectedPeriods - actualContributionPeriods).coerceAtLeast(0)

        val (plannedSeries, actualSeries) = buildPlannedVsActualSeries(
            goal = goal,
            contributions = contributions,
            startDate = startDate,
            endDate = if (goal.isOpenEnded) endEvalDate.plusDays(1) else targetDate,
            referenceDate = endEvalDate,
            zoneId = zoneId
        )

        return SavingsGoalResultSummary(
            goal = goal,
            accomplished = accomplished,
            isEndedOrCompleted = isEndedOrCompleted,
            percentReached = percent,
            targetAmount = goal.targetAmount,
            savedAmount = goal.currentSavedAmount,
            totalDays = totalDays,
            elapsedDays = elapsedDays,
            dailyRoutineDuringPlan = dailyRoutineDuring,
            dailyRoutineBeforePlan = dailyRoutineBefore,
            categoryDeltas = categoryDeltas,
            prePlanDailyIncome = preDailyIncome,
            duringPlanDailyIncome = duringDailyIncome,
            bestSavingDays = bestSavingDays,
            biggestSpendingDays = biggestSpendingDays,
            topExpensesDuringPlan = topExpenses,
            missedContributionPeriods = missedPeriods,
            plannedLinePoints = plannedSeries,
            actualLinePoints = actualSeries
        )
    }

    fun compareTwoPlans(
        goalA: SavingsGoalEntity,
        goalB: SavingsGoalEntity,
        contributions: List<SavingsContributionEntity>,
        simTransactions: List<TransactionWithCategory>,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SavingsPlanComparison {
        val summaryA = computeGoalResultSummary(goalA, contributions, simTransactions, referenceDate, zoneId)
        val summaryB = computeGoalResultSummary(goalB, contributions, simTransactions, referenceDate, zoneId)
        val sharedCats = (summaryA.categoryDeltas.map { it.categoryName } + summaryB.categoryDeltas.map { it.categoryName })
            .distinct()
            .take(6)
        return SavingsPlanComparison(
            planA = summaryA,
            planB = summaryB,
            sharedCategoryNames = sharedCats
        )
    }

    const val MIN_INCOME_SAVINGS_PROMPT_AMOUNT: Double = 10.0

    /**
     * Computes today's recommended daily spending limit from available balance,
     * goal reserve, remaining days to target, and spending routine — respecting
     * an optional user manual override on the active goal.
     */
    fun computeDailySpendingLimit(
        simTransactions: List<TransactionWithCategory>,
        simBalances: List<DetectedAccountBalance>,
        activeGoal: SavingsGoalEntity?,
        allSimGoals: List<SavingsGoalEntity> = listOfNotNull(activeGoal),
        reserveSavingsInRunway: Boolean = true,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        preservedAmount: Double = 0.0
    ): DailySpendingLimitSummary {
        val runway = computeMoneyRunway(
            simTransactions = simTransactions,
            simBalances = simBalances,
            activeGoals = allSimGoals,
            reserveSavingsInRunway = reserveSavingsInRunway,
            referenceDate = referenceDate,
            zoneId = zoneId,
            preservedAmount = preservedAmount
        )

        val approved = simTransactions.filter { it.transaction.isApproved }
        val ownedLabels = simBalances
            .map { ProviderRegistry.findByKey(it.canonicalAccountKey)?.shortLabel ?: it.accountDisplayName }
            .toSet()

        val spentToday = approved
            .filter { item ->
                val tx = item.transaction
                if (tx.type != TransactionType.EXPENSE || tx.excludeFromRunway) return@filter false
                val txDate = Instant.ofEpochMilli(tx.dateEpochMillis).atZone(zoneId).toLocalDate()
                txDate == referenceDate && !isInternalTransferForRunway(tx, approved, ownedLabels)
            }
            .sumOf { it.transaction.amount }

        val spendable = runway.spendableBalance
        val autoLimitRaw = if (!runway.hasValidBalance || spendable <= 0.0) {
            0.0
        } else {
            val goal = activeGoal?.takeIf { !it.isPaused && it.completedAt == null }
            val daysLeft = if (goal != null && !goal.isOpenEnded) {
                val targetDate = Instant.ofEpochMilli(goal.targetDateEpochMillis).atZone(zoneId).toLocalDate()
                ChronoUnit.DAYS.between(referenceDate, targetDate).toInt().coerceAtLeast(1)
            } else {
                runway.predictedDaysPrimary.takeIf { it > 0 }?.coerceIn(7, 30) ?: 14
            }
            val goalRemaining = if (goal != null && !goal.isOpenEnded) {
                (goal.targetAmount - goal.currentSavedAmount).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val balanceAfterFutureGoal = (spendable - goalRemaining).coerceAtLeast(0.0)
            val planBudgetPerDay = if (goal != null && !goal.isOpenEnded && balanceAfterFutureGoal > 0.0) {
                balanceAfterFutureGoal / daysLeft.toDouble()
            } else {
                val perDayBalance = spendable / max(1, daysLeft).toDouble()
                val dailyGoalSave = if (goal != null && !goal.isOpenEnded) goalRemaining / max(1, daysLeft).toDouble() else 0.0
                (perDayBalance - dailyGoalSave).coerceAtLeast(spendable / max(7, daysLeft).toDouble() * 0.5)
            }
            val routine = runway.winsorisedDailyAvg30d
            val blended = when {
                routine > 0.0 && planBudgetPerDay > 0.0 -> {
                    // Respect goal budget while anchoring sensibly to usual daily routine
                    min(planBudgetPerDay, max(routine * 1.15, planBudgetPerDay * 0.85))
                }
                planBudgetPerDay > 0.0 -> planBudgetPerDay
                routine > 0.0 -> min(routine, spendable)
                else -> spendable / 14.0
            }
            (kotlin.math.round(blended.coerceIn(0.0, spendable) * 100.0) / 100.0)
        }

        val manualOverride = activeGoal?.manualDailyLimit?.takeIf { it.isFinite() && it > 0.0 }
        val isManual = manualOverride != null
        val effectiveLimit = manualOverride ?: autoLimitRaw
        val hasValidLimit = effectiveLimit > 0.0

        val remainingToday = if (hasValidLimit) (effectiveLimit - spentToday).coerceAtLeast(0.0) else 0.0
        val overByToday = if (hasValidLimit) (spentToday - effectiveLimit).coerceAtLeast(0.0) else 0.0
        val usageRatio = if (hasValidLimit) spentToday / effectiveLimit else 0.0
        val status = when {
            !hasValidLimit -> DailyLimitStatus.SAFE
            spentToday > effectiveLimit + 0.005 -> DailyLimitStatus.OVER_LIMIT
            usageRatio >= 0.80 -> DailyLimitStatus.NEAR_LIMIT
            else -> DailyLimitStatus.SAFE
        }

        return DailySpendingLimitSummary(
            dailyLimit = effectiveLimit,
            autoCalculatedLimit = autoLimitRaw,
            isManualOverride = isManual,
            spentToday = spentToday,
            remainingToday = remainingToday,
            overByToday = overByToday,
            usageRatio = usageRatio,
            status = status,
            hasValidLimit = hasValidLimit
        )
    }

    /**
     * Checks whether an incoming transaction should trigger the respectful
     * "Money came in X ETB. Add some to your saving plan?" prompt/notification.
     * Excludes own-account transfers, friend/hidden/removed SIMs, tiny/interest/fee credits,
     * already-handled/dismissed incomes, and transactions older than the active plan.
     */
    fun isEligibleIncomeForSavingsPrompt(
        tx: TransactionEntity,
        allApprovedForSim: List<TransactionWithCategory>,
        ownedAccountShortLabels: Set<String>,
        activeGoal: SavingsGoalEntity?,
        simProfile: SimProfileEntity?
    ): Boolean {
        if (activeGoal == null || activeGoal.isPaused || activeGoal.completedAt != null) return false
        if (simProfile == null || simProfile.isHidden || simProfile.isRemovedFromDevice || simProfile.isUnknownBucket) return false
        if (!tx.isApproved || tx.type != TransactionType.INCOME) return false
        if (tx.simProfileId != activeGoal.simProfileId) return false
        if (tx.savingsPromptStatus.isNotBlank()) return false
        if (tx.amount < MIN_INCOME_SAVINGS_PROMPT_AMOUNT) return false
        // Only prompt for income arriving on or after the active plan was created (1 min grace for clock skew)
        if (tx.dateEpochMillis < activeGoal.createdAt - 60_000L) return false

        val normalizedTitle = tx.title.trim().lowercase(java.util.Locale.US)
        val normalizedNote = tx.note.trim().lowercase(java.util.Locale.US)
        if (normalizedTitle == "interest" ||
            normalizedTitle.contains("interest credit") ||
            normalizedTitle.contains("service charge") ||
            normalizedTitle.contains("bank fee") ||
            normalizedTitle == "fee" ||
            normalizedNote.contains("interest credited")
        ) {
            return false
        }

        // Exclude own-account transfer (matching opposite EXPENSE on another account of same SIM within 15 min)
        val hasMatchingOutflow = allApprovedForSim.any { candidate ->
            val c = candidate.transaction
            c.id != tx.id &&
                c.type == TransactionType.EXPENSE &&
                c.simProfileId == tx.simProfileId &&
                abs(c.dateEpochMillis - tx.dateEpochMillis) <= 15L * 60L * 1000L &&
                abs(c.amount - tx.amount) <= max(15.0, tx.amount * 0.025) &&
                !c.paymentMethod.equals(tx.paymentMethod, ignoreCase = true)
        }
        if (hasMatchingOutflow) return false

        // Exclude pure own-bank transfer where counterpartyBank is one of the user's own accounts and no person name
        val bank = tx.counterpartyBank?.trim()
        if (!bank.isNullOrBlank() &&
            ownedAccountShortLabels.any { it.equals(bank, ignoreCase = true) } &&
            tx.reasonSource != TransactionEntity.REASON_SOURCE_USER_EDITED
        ) {
            val titleBank = ProviderRegistry.resolveBankShortLabel(tx.title)
            if (titleBank != null) return false
        }

        return true
    }
}
