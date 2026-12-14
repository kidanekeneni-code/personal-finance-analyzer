package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.RegisteredAccountEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class StatisticsChartPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

sealed class StatisticsAccountScope {
    data object AllAccounts : StatisticsAccountScope()
    data class Provider(val sender: SmsBankSender) : StatisticsAccountScope()
    data class CustomAccount(
        val accountKey: String,
        val displayName: String,
        val iconKey: String = "bank",
        val colorHex: Long = 0xFF0EA5E9L
    ) : StatisticsAccountScope()

    fun displayLabel(allAccountsLabel: String): String = when (this) {
        AllAccounts -> allAccountsLabel
        is Provider -> when (sender) {
            SmsBankSender.BOA -> "Abyssinia"
            else -> sender.accountDisplayName()
        }
        is CustomAccount -> displayName
    }
}

data class CashflowBucketBar(
    val label: String,
    val detailLabel: String,
    val income: Double,
    val expense: Double,
    val isToday: Boolean = false
)

data class ScopedCashflowChartSummary(
    val period: StatisticsChartPeriod,
    val bars: List<CashflowBucketBar> = emptyList(),
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0
) {
    val hasData: Boolean
        get() = totalIncome > 0.0 || totalExpense > 0.0 || bars.any { it.income > 0.0 || it.expense > 0.0 }
}

data class SpendingReasonSlice(
    val label: String,
    val amount: Double,
    val percentage: Float,
    val transactionCount: Int,
    val categoryId: Long?,
    val categoryIconKey: String?,
    val categoryColorHex: Long = 0xFF64748B,
    val providerSender: SmsBankSender?,
    val transactions: List<TransactionWithCategory> = emptyList()
)

data class IncomeSourceSlice(
    val id: Long,
    val label: String,
    val amount: Double,
    val percentage: Float,
    val transactionCount: Int,
    val colorHex: Long,
    val providerSender: SmsBankSender?,
    val transactions: List<TransactionWithCategory>
)

data class ExpenseExtremesSummary(
    val biggestSingleExpense: TransactionWithCategory? = null,
    val smallestSingleExpense: TransactionWithCategory? = null,
    val biggestReasonTotal: SpendingReasonSlice? = null
) {
    val hasData: Boolean get() = biggestSingleExpense != null

    /**
     * True when the biggest grouped reason total represents multiple transactions
     * or differs meaningfully from the single largest expense entry.
     */
    val showReasonTotalSeparately: Boolean
        get() {
            val single = biggestSingleExpense ?: return false
            val reason = biggestReasonTotal ?: return false
            return reason.transactionCount > 1 || abs(reason.amount - single.transaction.amount) > 0.01
        }
}

data class DailySpendingPoint(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val amount: Double,
    val isToday: Boolean
)

data class WeeklyReviewSummary(
    val weekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val weekEnd: LocalDate = LocalDate.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)),
    val thisWeekSpent: Double = 0.0,
    val thisWeekReceived: Double = 0.0,
    val thisWeekNet: Double = 0.0,
    val thisWeekTransactionCount: Int = 0,
    val lastWeekSpent: Double = 0.0,
    val hasLastWeekSpending: Boolean = false,
    val percentChangeVsLastWeek: Int? = null,
    val biggestReasonThisWeek: String? = null,
    val dailySpending: List<DailySpendingPoint> = emptyList(),
    val thisWeekTransactions: List<TransactionWithCategory> = emptyList(),
    val summarySentence: String = "No spending recorded this week yet."
) {
    val hasThisWeekActivity: Boolean
        get() = thisWeekTransactionCount > 0 || thisWeekSpent > 0.0 || thisWeekReceived > 0.0
}

data class HourlySpendingBucket(
    val label: String,
    val startHour: Int,
    val amount: Double
)

data class DailyReviewSummary(
    val selectedDate: LocalDate = LocalDate.now(),
    val isToday: Boolean = true,
    val canGoNext: Boolean = false,
    val daySpent: Double = 0.0,
    val dayReceived: Double = 0.0,
    val dayNet: Double = 0.0,
    val dayTransactionCount: Int = 0,
    val previousDaySpent: Double = 0.0,
    val hasPreviousDaySpending: Boolean = false,
    val percentChangeVsPreviousDay: Int? = null,
    val biggestReason: String? = null,
    val hourlyBuckets: List<HourlySpendingBucket> = emptyList(),
    val dayTransactions: List<TransactionWithCategory> = emptyList(),
    val summarySentence: String = "No transactions recorded today yet."
) {
    val hasActivity: Boolean
        get() = dayTransactionCount > 0 || daySpent > 0.0 || dayReceived > 0.0
}

data class CategoryTimePoint(
    val label: String,
    val amount: Double
)

data class CategoryOrReasonDetailSummary(
    val title: String,
    val isReasonFilter: Boolean,
    val categoryId: Long?,
    val iconKey: String?,
    val colorHex: Long,
    val providerSender: SmsBankSender?,
    val totalAmount: Double,
    val sharePercent: Float,
    val transactionCount: Int,
    val averageAmount: Double,
    val mostExpensive: TransactionWithCategory?,
    val leastExpensive: TransactionWithCategory?,
    val timelinePoints: List<CategoryTimePoint>,
    val transactions: List<TransactionWithCategory>
)

data class TransactionDetailContext(
    val reasonLabel: String,
    val categoryName: String,
    val categoryMonthTotal: Double,
    val categorySharePercent: Float?,
    val monthTypeTotal: Double,
    val monthTypeSharePercent: Float?,
    val sameReasonCount: Int,
    val sameReasonTotal: Double
)

/**
 * Pure analytics computations for Statistics, Category/Reason Detail, Daily & Weekly Review,
 * and individual Transaction Detail context.
 */
object StatisticsAnalyticsCalculator {

    private val incomePalette = listOf(
        0xFF10B981,
        0xFF2563EB,
        0xFF0D9488,
        0xFF8B5CF6,
        0xFFF59E0B,
        0xFFEC4899
    )

    fun computeSpendingByReason(
        periodExpenses: List<TransactionWithCategory>
    ): List<SpendingReasonSlice> {
        val total = periodExpenses.sumOf { it.transaction.amount }
        if (periodExpenses.isEmpty() || total <= 0.0) return emptyList()

        return periodExpenses
            .groupBy { normalizeKey(spendingReasonLabel(it)) }
            .values
            .map { group ->
                val sum = group.sumOf { it.transaction.amount }
                val sortedGroup = group.sortedWith(
                    compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.createdAt }
                )
                val rep = group.maxByOrNull { it.transaction.amount } ?: sortedGroup.first()
                val resolved = ReasonCategoryClassifier.resolveForTransaction(rep)
                val label = resolved.name
                val dominantProvider = group
                    .mapNotNull { inferSender(it.transaction.paymentMethod, it.transaction.source) }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                SpendingReasonSlice(
                    label = label,
                    amount = sum,
                    percentage = ((sum / total) * 100.0).toFloat(),
                    transactionCount = group.size,
                    categoryId = rep.category?.id ?: rep.transaction.categoryId.takeIf { it > 0L },
                    categoryIconKey = resolved.iconKey,
                    categoryColorHex = resolved.colorHex,
                    providerSender = dominantProvider,
                    transactions = sortedGroup
                )
            }
            .sortedWith(
                compareByDescending<SpendingReasonSlice> { it.amount }
                    .thenBy { it.label.lowercase(Locale.US) }
            )
    }

    fun computeIncomeSources(
        periodIncomes: List<TransactionWithCategory>
    ): List<IncomeSourceSlice> {
        val total = periodIncomes.sumOf { it.transaction.amount }
        if (periodIncomes.isEmpty() || total <= 0.0) return emptyList()

        return periodIncomes
            .groupBy { normalizeKey(incomeSourceLabel(it)) }
            .values
            .map { group ->
                val sum = group.sumOf { it.transaction.amount }
                val rep = group.maxByOrNull { it.transaction.amount } ?: group.first()
                val label = incomeSourceLabel(rep)
                val provider = group
                    .mapNotNull { inferSender(it.transaction.paymentMethod, it.transaction.source) }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                val sortedTxs = group.sortedWith(
                    compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.createdAt }
                )
                val resolvedRep = sortedTxs.firstOrNull()?.let { ReasonCategoryClassifier.resolveForTransaction(it) }
                val hasCustomColor = rep.category?.let { cat ->
                    val defaultColor = com.keneni.finance.data.local.DefaultCategories.incomeDefaults
                        .firstOrNull { it.name.equals(cat.name, ignoreCase = true) }
                        ?.colorHex
                    !cat.isDefault || rep.transaction.isCategoryPinned || (defaultColor != null && cat.colorHex != defaultColor)
                } == true
                val chosenColor = if (hasCustomColor && resolvedRep != null) {
                    resolvedRep.colorHex
                } else {
                    null
                }
                Triple(label, sum, Triple(provider, sortedTxs, chosenColor))
            }
            .sortedWith(
                compareByDescending<Triple<String, Double, Triple<SmsBankSender?, List<TransactionWithCategory>, Long?>>> { it.second }
                    .thenBy { it.first.lowercase(Locale.US) }
            )
            .mapIndexed { idx, (label, sum, meta) ->
                val (provider, sortedTxs, customColorHex) = meta
                IncomeSourceSlice(
                    id = (idx + 1).toLong(),
                    label = label,
                    amount = sum,
                    percentage = ((sum / total) * 100.0).toFloat(),
                    transactionCount = sortedTxs.size,
                    colorHex = customColorHex ?: incomePalette[idx % incomePalette.size],
                    providerSender = provider,
                    transactions = sortedTxs
                )
            }
    }

    fun computeExpenseExtremes(
        periodExpenses: List<TransactionWithCategory>
    ): ExpenseExtremesSummary {
        if (periodExpenses.isEmpty()) return ExpenseExtremesSummary()

        val biggestSingle = periodExpenses.maxWithOrNull(
            compareBy<TransactionWithCategory> { it.transaction.amount }
                .thenBy { it.transaction.dateEpochMillis }
        )
        val smallestSingle = periodExpenses.minWithOrNull(
            compareBy<TransactionWithCategory> { it.transaction.amount }
                .thenByDescending { it.transaction.dateEpochMillis }
        )
        val biggestReason = computeSpendingByReason(periodExpenses).firstOrNull()

        return ExpenseExtremesSummary(
            biggestSingleExpense = biggestSingle,
            smallestSingleExpense = smallestSingle,
            biggestReasonTotal = biggestReason
        )
    }

    fun computeCategoryOrReasonDetail(
        title: String,
        isReasonFilter: Boolean,
        matchingTransactions: List<TransactionWithCategory>,
        totalPeriodExpenses: Double,
        categoryId: Long? = null,
        iconKey: String? = null,
        colorHex: Long = 0xFF64748B,
        providerSender: SmsBankSender? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): CategoryOrReasonDetailSummary {
        val sorted = matchingTransactions.sortedWith(
            compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                .thenByDescending { it.transaction.createdAt }
        )
        val total = sorted.sumOf { it.transaction.amount }
        val count = sorted.size
        val average = if (count > 0) total / count else 0.0
        val share = if (totalPeriodExpenses > 0.0) {
            ((total / totalPeriodExpenses) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            0f
        }
        val mostExpensive = sorted.maxWithOrNull(
            compareBy<TransactionWithCategory> { it.transaction.amount }
                .thenBy { it.transaction.dateEpochMillis }
        )
        val leastExpensive = sorted.minWithOrNull(
            compareBy<TransactionWithCategory> { it.transaction.amount }
                .thenByDescending { it.transaction.dateEpochMillis }
        )

        val dayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val monthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
        val distinctDays = sorted
            .map { Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate() }
            .distinct()
            .sorted()

        val timelinePoints: List<CategoryTimePoint> = if (distinctDays.size <= 10) {
            distinctDays.map { day ->
                val daySum = sorted
                    .filter {
                        Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate() == day
                    }
                    .sumOf { it.transaction.amount }
                CategoryTimePoint(
                    label = day.format(dayFormatter),
                    amount = daySum
                )
            }
        } else {
            sorted
                .groupBy { YearMonth.from(Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()) }
                .toSortedMap()
                .map { (ym, list) ->
                    CategoryTimePoint(
                        label = ym.format(monthFormatter),
                        amount = list.sumOf { it.transaction.amount }
                    )
                }
        }

        val resolvedProvider = providerSender ?: sorted
            .mapNotNull { inferSender(it.transaction.paymentMethod, it.transaction.source) }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        return CategoryOrReasonDetailSummary(
            title = title,
            isReasonFilter = isReasonFilter,
            categoryId = categoryId ?: sorted.firstOrNull()?.category?.id,
            iconKey = iconKey ?: sorted.firstOrNull()?.category?.iconKey,
            colorHex = sorted.firstOrNull()?.category?.colorHex ?: colorHex,
            providerSender = resolvedProvider,
            totalAmount = total,
            sharePercent = share,
            transactionCount = count,
            averageAmount = average,
            mostExpensive = mostExpensive,
            leastExpensive = leastExpensive,
            timelinePoints = timelinePoints,
            transactions = sorted
        )
    }

    fun computeWeeklyReview(
        approvedTransactions: List<TransactionWithCategory>,
        currencyCode: String = "ETB",
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyReviewSummary {
        val thisWeekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisWeekEnd = thisWeekStart.plusDays(6)
        val lastWeekStart = thisWeekStart.minusWeeks(1)
        val lastWeekEnd = thisWeekStart.minusDays(1)

        fun localDateOf(item: TransactionWithCategory): LocalDate =
            Instant.ofEpochMilli(item.transaction.dateEpochMillis).atZone(zoneId).toLocalDate()

        val thisWeekTxs = approvedTransactions
            .filter { item ->
                val d = localDateOf(item)
                !d.isBefore(thisWeekStart) && !d.isAfter(thisWeekEnd)
            }
            .sortedWith(
                compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                    .thenByDescending { it.transaction.createdAt }
            )
        val lastWeekTxs = approvedTransactions.filter { item ->
            val d = localDateOf(item)
            !d.isBefore(lastWeekStart) && !d.isAfter(lastWeekEnd)
        }

        val thisWeekExpenses = thisWeekTxs.filter { it.transaction.type == TransactionType.EXPENSE }
        val thisWeekSpent = thisWeekExpenses.sumOf { it.transaction.amount }
        val thisWeekReceived = thisWeekTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val thisWeekNet = thisWeekReceived - thisWeekSpent

        val lastWeekSpent = lastWeekTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }

        val hasLastWeekSpending = lastWeekSpent > 0.0
        val percentChange: Int? = if (hasLastWeekSpending) {
            (((thisWeekSpent - lastWeekSpent) / lastWeekSpent) * 100.0).roundToInt()
        } else {
            null
        }

        val biggestReasonThisWeek = computeSpendingByReason(thisWeekExpenses).firstOrNull()?.label

        val dayLabels = listOf(
            DayOfWeek.MONDAY to "Mon",
            DayOfWeek.TUESDAY to "Tue",
            DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu",
            DayOfWeek.FRIDAY to "Fri",
            DayOfWeek.SATURDAY to "Sat",
            DayOfWeek.SUNDAY to "Sun"
        )
        val spendingByDay = thisWeekExpenses.groupBy { localDateOf(it).dayOfWeek }
        val dailyBars = dayLabels.map { (dow, short) ->
            val dayAmount = spendingByDay[dow].orEmpty().sumOf { it.transaction.amount }
            val barDate = thisWeekStart.plusDays((dow.value - 1).toLong())
            DailySpendingPoint(
                dayOfWeek = dow,
                shortLabel = short,
                amount = dayAmount,
                isToday = barDate == referenceDate
            )
        }

        val summarySentence = buildWeeklySummarySentence(
            thisWeekSpent = thisWeekSpent,
            thisWeekReceived = thisWeekReceived,
            currencyCode = currencyCode,
            biggestReason = biggestReasonThisWeek,
            percentChange = percentChange
        )

        return WeeklyReviewSummary(
            weekStart = thisWeekStart,
            weekEnd = thisWeekEnd,
            thisWeekSpent = thisWeekSpent,
            thisWeekReceived = thisWeekReceived,
            thisWeekNet = thisWeekNet,
            thisWeekTransactionCount = thisWeekTxs.size,
            lastWeekSpent = lastWeekSpent,
            hasLastWeekSpending = hasLastWeekSpending,
            percentChangeVsLastWeek = percentChange,
            biggestReasonThisWeek = biggestReasonThisWeek,
            dailySpending = dailyBars,
            thisWeekTransactions = thisWeekTxs,
            summarySentence = summarySentence
        )
    }

    fun computeDailyReview(
        approvedTransactions: List<TransactionWithCategory>,
        selectedDate: LocalDate = LocalDate.now(),
        today: LocalDate = LocalDate.now(),
        currencyCode: String = "ETB",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyReviewSummary {
        val effectiveDate = if (selectedDate.isAfter(today)) today else selectedDate
        val previousDate = effectiveDate.minusDays(1)
        val isToday = effectiveDate == today

        fun localDateTimeOf(item: TransactionWithCategory) =
            Instant.ofEpochMilli(item.transaction.dateEpochMillis).atZone(zoneId).toLocalDateTime()

        val dayTxs = approvedTransactions
            .filter { localDateTimeOf(it).toLocalDate() == effectiveDate }
            .sortedWith(
                compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                    .thenByDescending { it.transaction.createdAt }
            )
        val prevDayTxs = approvedTransactions.filter {
            localDateTimeOf(it).toLocalDate() == previousDate
        }

        val dayExpenses = dayTxs.filter { it.transaction.type == TransactionType.EXPENSE }
        val daySpent = dayExpenses.sumOf { it.transaction.amount }
        val dayReceived = dayTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val dayNet = dayReceived - daySpent

        val prevDaySpent = prevDayTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }
        val hasPrevDaySpending = prevDaySpent > 0.0
        val percentChange: Int? = if (hasPrevDaySpending) {
            (((daySpent - prevDaySpent) / prevDaySpent) * 100.0).roundToInt()
        } else {
            null
        }

        val biggestReason = computeSpendingByReason(dayExpenses).firstOrNull()?.label

        // 6 clean 4-hour buckets (00h, 04h, 08h, 12h, 16h, 20h) when day has expenses
        val bucketStarts = listOf(0, 4, 8, 12, 16, 20)
        val hourlyBuckets = if (dayExpenses.isNotEmpty()) {
            bucketStarts.map { start ->
                val sum = dayExpenses
                    .filter { localDateTimeOf(it).hour in start..(start + 3) }
                    .sumOf { it.transaction.amount }
                HourlySpendingBucket(
                    label = String.format(Locale.US, "%02dh", start),
                    startHour = start,
                    amount = sum
                )
            }
        } else {
            emptyList()
        }

        val summarySentence = buildDailySummarySentence(
            selectedDate = effectiveDate,
            isToday = isToday,
            daySpent = daySpent,
            dayReceived = dayReceived,
            currencyCode = currencyCode,
            biggestReason = biggestReason,
            percentChange = percentChange
        )

        return DailyReviewSummary(
            selectedDate = effectiveDate,
            isToday = isToday,
            canGoNext = effectiveDate.isBefore(today),
            daySpent = daySpent,
            dayReceived = dayReceived,
            dayNet = dayNet,
            dayTransactionCount = dayTxs.size,
            previousDaySpent = prevDaySpent,
            hasPreviousDaySpending = hasPrevDaySpending,
            percentChangeVsPreviousDay = percentChange,
            biggestReason = biggestReason,
            hourlyBuckets = hourlyBuckets,
            dayTransactions = dayTxs,
            summarySentence = summarySentence
        )
    }

    fun computeTransactionDetailContext(
        target: TransactionWithCategory,
        allApprovedTransactions: List<TransactionWithCategory>
    ): TransactionDetailContext {
        val tx = target.transaction
        val approved = allApprovedTransactions.filter { it.transaction.isApproved }
        val txMonth = FinanceFormatters.toYearMonth(tx.dateEpochMillis)
        val sameTypeAll = approved.filter { it.transaction.type == tx.type }
        val sameTypeMonth = sameTypeAll.filter {
            FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == txMonth
        }

        val monthTypeTotal = sameTypeMonth.sumOf { it.transaction.amount }
        val monthTypeShare = if (monthTypeTotal > 0.0) {
            ((tx.amount / monthTypeTotal) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            null
        }

        val categoryMonthTotal = sameTypeMonth
            .filter { it.transaction.categoryId == tx.categoryId }
            .sumOf { it.transaction.amount }
        val categoryShare = if (categoryMonthTotal > 0.0) {
            ((tx.amount / categoryMonthTotal) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            null
        }

        val reasonLabel = if (tx.type == TransactionType.EXPENSE) {
            spendingReasonLabel(target)
        } else {
            incomeSourceLabel(target)
        }
        val targetKey = normalizeKey(reasonLabel)
        val sameReasonItems = sameTypeAll.filter { candidate ->
            val candidateLabel = if (candidate.transaction.type == TransactionType.EXPENSE) {
                spendingReasonLabel(candidate)
            } else {
                incomeSourceLabel(candidate)
            }
            normalizeKey(candidateLabel) == targetKey
        }
        val sameReasonCount = sameReasonItems.size.coerceAtLeast(1)
        val sameReasonTotal = if (sameReasonItems.isNotEmpty()) {
            sameReasonItems.sumOf { it.transaction.amount }
        } else {
            tx.amount
        }

        return TransactionDetailContext(
            reasonLabel = reasonLabel,
            categoryName = target.category?.name ?: tx.title.ifBlank { "Other" },
            categoryMonthTotal = categoryMonthTotal,
            categorySharePercent = categoryShare,
            monthTypeTotal = monthTypeTotal,
            monthTypeSharePercent = monthTypeShare,
            sameReasonCount = sameReasonCount,
            sameReasonTotal = sameReasonTotal
        )
    }

    fun latestTransactionMonth(
        approvedTransactions: List<TransactionWithCategory>
    ): YearMonth? = approvedTransactions
        .maxByOrNull { it.transaction.dateEpochMillis }
        ?.let { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) }

    fun spendingReasonLabel(item: TransactionWithCategory): String =
        ReasonCategoryClassifier.resolveForTransaction(item).name

    fun incomeSourceLabel(item: TransactionWithCategory): String =
        ReasonCategoryClassifier.resolveForTransaction(item).name

    fun inferSender(paymentMethod: String, source: TransactionSource): SmsBankSender? {
        if (source != TransactionSource.SMS && paymentMethod.equals("Cash", ignoreCase = true)) {
            return null
        }
        return ProviderRegistry.inferByPaymentMethod(paymentMethod)?.builtInSender
    }

    private fun buildWeeklySummarySentence(
        thisWeekSpent: Double,
        thisWeekReceived: Double,
        currencyCode: String,
        biggestReason: String?,
        percentChange: Int?
    ): String {
        if (thisWeekSpent <= 0.0 && thisWeekReceived <= 0.0) {
            return "No spending recorded this week yet."
        }
        if (thisWeekSpent <= 0.0) {
            return "No spending this week yet. You received ${FinanceFormatters.formatMoney(thisWeekReceived, currencyCode)}."
        }
        val spentStr = FinanceFormatters.formatMoney(thisWeekSpent, currencyCode)
        val base = if (!biggestReason.isNullOrBlank()) {
            "You spent $spentStr this week, mostly on $biggestReason."
        } else {
            "You spent $spentStr this week."
        }
        return when {
            percentChange == null -> base
            percentChange > 0 -> "$base That is ${percentChange}% more than last week."
            percentChange < 0 -> "$base That is ${abs(percentChange)}% less than last week."
            else -> "$base That is the same as last week."
        }
    }

    private fun buildDailySummarySentence(
        selectedDate: LocalDate,
        isToday: Boolean,
        daySpent: Double,
        dayReceived: Double,
        currencyCode: String,
        biggestReason: String?,
        percentChange: Int?
    ): String {
        val dayPhrase = if (isToday) {
            "today"
        } else {
            "on ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
        }
        val prevPhrase = if (isToday) "yesterday" else "the day before"

        if (daySpent <= 0.0 && dayReceived <= 0.0) {
            return if (isToday) "No transactions recorded today yet."
            else "No transactions recorded $dayPhrase."
        }
        if (daySpent <= 0.0) {
            return "No spending $dayPhrase. You received ${FinanceFormatters.formatMoney(dayReceived, currencyCode)}."
        }
        val spentStr = FinanceFormatters.formatMoney(daySpent, currencyCode)
        val base = if (!biggestReason.isNullOrBlank()) {
            "You spent $spentStr $dayPhrase, mostly on $biggestReason."
        } else {
            "You spent $spentStr $dayPhrase."
        }
        return when {
            percentChange == null -> base
            percentChange > 0 -> "$base That is ${percentChange}% more than $prevPhrase."
            percentChange < 0 -> "$base That is ${abs(percentChange)}% less than $prevPhrase."
            else -> "$base That is the same as $prevPhrase."
        }
    }

    fun availableAccountScopes(
        transactions: List<TransactionWithCategory>,
        detectedBalances: List<DetectedAccountBalance> = emptyList(),
        registeredAccounts: List<RegisteredAccountEntity> = emptyList()
    ): List<StatisticsAccountScope> {
        val presentSenders = linkedSetOf<SmsBankSender>()
        val customScopesByKey = linkedMapOf<String, StatisticsAccountScope.CustomAccount>()

        detectedBalances.forEach { bal ->
            if (bal.isCustomAccount && bal.customAccountKey != null) {
                customScopesByKey.putIfAbsent(
                    bal.customAccountKey,
                    StatisticsAccountScope.CustomAccount(
                        accountKey = bal.customAccountKey,
                        displayName = bal.accountDisplayName,
                        iconKey = bal.customIconKey ?: "bank",
                        colorHex = bal.customColorHex ?: 0xFF0EA5E9L
                    )
                )
            } else {
                presentSenders.add(bal.sender)
            }
        }

        val registeredByName = registeredAccounts.associateBy { it.displayName.lowercase(Locale.US) }
        val registeredByKey = registeredAccounts.associateBy { it.accountKey }

        transactions
            .filter { it.transaction.isApproved }
            .forEach { item ->
                val pm = item.transaction.paymentMethod.trim()
                val customMatch = registeredByKey[pm] ?: registeredByName[pm.lowercase(Locale.US)]
                if (customMatch != null) {
                    customScopesByKey.putIfAbsent(
                        customMatch.accountKey,
                        StatisticsAccountScope.CustomAccount(
                            accountKey = customMatch.accountKey,
                            displayName = customMatch.displayName,
                            iconKey = customMatch.iconKey,
                            colorHex = customMatch.colorHex
                        )
                    )
                } else {
                    val regSpec = ProviderRegistry.inferByPaymentMethod(pm)
                    if (regSpec?.builtInSender != null) {
                        presentSenders.add(regSpec.builtInSender)
                    } else if (regSpec != null) {
                        customScopesByKey.putIfAbsent(
                            regSpec.key,
                            StatisticsAccountScope.CustomAccount(
                                accountKey = regSpec.key,
                                displayName = regSpec.shortLabel,
                                iconKey = regSpec.iconKey,
                                colorHex = regSpec.colorHex
                            )
                        )
                    }
                }
            }

        val orderedSenders = listOf(
            SmsBankSender.TELEBIRR,
            SmsBankSender.CBE,
            SmsBankSender.AWASH,
            SmsBankSender.BOA
        ).filter { it in presentSenders }

        val customScopes = customScopesByKey.values.sortedBy { it.displayName.lowercase(Locale.US) }

        return listOf(StatisticsAccountScope.AllAccounts) +
            orderedSenders.map { StatisticsAccountScope.Provider(it) } +
            customScopes
    }

    fun filterTransactionsByAccountScope(
        transactions: List<TransactionWithCategory>,
        scope: StatisticsAccountScope
    ): List<TransactionWithCategory> {
        val approved = transactions.filter { it.transaction.isApproved }
        return when (scope) {
            StatisticsAccountScope.AllAccounts -> approved
            is StatisticsAccountScope.Provider -> approved.filter {
                inferSender(it.transaction.paymentMethod, it.transaction.source) == scope.sender
            }
            is StatisticsAccountScope.CustomAccount -> approved.filter {
                val pm = it.transaction.paymentMethod.trim()
                val inferred = ProviderRegistry.inferByPaymentMethod(pm)
                pm.equals(scope.displayName, ignoreCase = true) ||
                    pm.equals(scope.accountKey, ignoreCase = true) ||
                    (inferred != null && (inferred.key.equals(scope.accountKey, ignoreCase = true) ||
                        inferred.shortLabel.equals(scope.displayName, ignoreCase = true)))
            }
        }
    }

    fun computeCashflowForChartPeriod(
        scopedApprovedTransactions: List<TransactionWithCategory>,
        period: StatisticsChartPeriod,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ScopedCashflowChartSummary {
        fun localDateTimeOf(item: TransactionWithCategory) =
            Instant.ofEpochMilli(item.transaction.dateEpochMillis).atZone(zoneId).toLocalDateTime()

        return when (period) {
            StatisticsChartPeriod.DAILY -> {
                val todayTxs = scopedApprovedTransactions.filter {
                    localDateTimeOf(it).toLocalDate() == referenceDate
                }
                val totalIn = todayTxs
                    .filter { it.transaction.type == TransactionType.INCOME }
                    .sumOf { it.transaction.amount }
                val totalOut = todayTxs
                    .filter { it.transaction.type == TransactionType.EXPENSE }
                    .sumOf { it.transaction.amount }

                val hasMeaningfulHours = todayTxs.any {
                    val dt = localDateTimeOf(it)
                    dt.hour != 0 || dt.minute != 0
                }
                val bars = if (todayTxs.isEmpty()) {
                    emptyList()
                } else if (hasMeaningfulHours) {
                    val bucketStarts = listOf(0, 4, 8, 12, 16, 20)
                    bucketStarts.map { start ->
                        val bucketTxs = todayTxs.filter { localDateTimeOf(it).hour in start..(start + 3) }
                        val endHour = start + 3
                        CashflowBucketBar(
                            label = String.format(Locale.US, "%02dh", start),
                            detailLabel = String.format(Locale.US, "%02d:00–%02d:59", start, endHour),
                            income = bucketTxs
                                .filter { it.transaction.type == TransactionType.INCOME }
                                .sumOf { it.transaction.amount },
                            expense = bucketTxs
                                .filter { it.transaction.type == TransactionType.EXPENSE }
                                .sumOf { it.transaction.amount },
                            isToday = true
                        )
                    }
                } else {
                    val shortDate = referenceDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
                    listOf(
                        CashflowBucketBar(
                            label = shortDate,
                            detailLabel = shortDate,
                            income = totalIn,
                            expense = totalOut,
                            isToday = true
                        )
                    )
                }

                ScopedCashflowChartSummary(
                    period = StatisticsChartPeriod.DAILY,
                    bars = bars,
                    totalIncome = totalIn,
                    totalExpense = totalOut
                )
            }

            StatisticsChartPeriod.WEEKLY -> {
                val weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val weekEnd = weekStart.plusDays(6)
                val weekTxs = scopedApprovedTransactions.filter {
                    val d = localDateTimeOf(it).toLocalDate()
                    !d.isBefore(weekStart) && !d.isAfter(weekEnd)
                }
                val totalIn = weekTxs
                    .filter { it.transaction.type == TransactionType.INCOME }
                    .sumOf { it.transaction.amount }
                val totalOut = weekTxs
                    .filter { it.transaction.type == TransactionType.EXPENSE }
                    .sumOf { it.transaction.amount }

                val dayLabels = listOf(
                    DayOfWeek.MONDAY to "Mon",
                    DayOfWeek.TUESDAY to "Tue",
                    DayOfWeek.WEDNESDAY to "Wed",
                    DayOfWeek.THURSDAY to "Thu",
                    DayOfWeek.FRIDAY to "Fri",
                    DayOfWeek.SATURDAY to "Sat",
                    DayOfWeek.SUNDAY to "Sun"
                )
                val detailFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
                val txByDay = weekTxs.groupBy { localDateTimeOf(it).toLocalDate() }
                val bars = dayLabels.map { (dow, short) ->
                    val date = weekStart.plusDays((dow.value - 1).toLong())
                    val dayTxs = txByDay[date].orEmpty()
                    CashflowBucketBar(
                        label = short,
                        detailLabel = date.format(detailFormatter),
                        income = dayTxs
                            .filter { it.transaction.type == TransactionType.INCOME }
                            .sumOf { it.transaction.amount },
                        expense = dayTxs
                            .filter { it.transaction.type == TransactionType.EXPENSE }
                            .sumOf { it.transaction.amount },
                        isToday = date == referenceDate
                    )
                }

                ScopedCashflowChartSummary(
                    period = StatisticsChartPeriod.WEEKLY,
                    bars = bars,
                    totalIncome = totalIn,
                    totalExpense = totalOut
                )
            }

            StatisticsChartPeriod.MONTHLY -> {
                val totalIn = scopedApprovedTransactions
                    .filter { it.transaction.type == TransactionType.INCOME }
                    .sumOf { it.transaction.amount }
                val totalOut = scopedApprovedTransactions
                    .filter { it.transaction.type == TransactionType.EXPENSE }
                    .sumOf { it.transaction.amount }
                ScopedCashflowChartSummary(
                    period = StatisticsChartPeriod.MONTHLY,
                    bars = emptyList(),
                    totalIncome = totalIn,
                    totalExpense = totalOut
                )
            }
        }
    }

    fun filterTransactionsForChartPeriod(
        transactions: List<TransactionWithCategory>,
        type: TransactionType,
        period: StatisticsChartPeriod,
        referenceDate: LocalDate = LocalDate.now(),
        referenceMonth: YearMonth = YearMonth.now()
    ): List<TransactionWithCategory> {
        val zone = ZoneId.systemDefault()
        val matchingType = transactions.filter { it.transaction.type == type && it.transaction.isApproved }
        return when (period) {
            StatisticsChartPeriod.DAILY -> {
                matchingType.filter {
                    Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zone).toLocalDate() == referenceDate
                }
            }
            StatisticsChartPeriod.WEEKLY -> {
                val weekStart = referenceDate.with(DayOfWeek.MONDAY)
                val weekEnd = referenceDate.with(DayOfWeek.SUNDAY)
                matchingType.filter {
                    val d = Instant.ofEpochMilli(it.transaction.dateEpochMillis).atZone(zone).toLocalDate()
                    !d.isBefore(weekStart) && !d.isAfter(weekEnd)
                }
            }
            StatisticsChartPeriod.MONTHLY -> {
                matchingType.filter {
                    FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == referenceMonth
                }
            }
        }.sortedWith(
            compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                .thenByDescending { it.transaction.createdAt }
        )
    }

    private fun normalizeKey(label: String): String =
        label.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)
}
