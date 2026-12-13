package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.SmsBankSender
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class DailyRankBadge {
    GOLD,
    SILVER,
    BRONZE,
    NUMBER
}

enum class DailyFilterType(val label: String) {
    EXPENSES("Expenses"),
    INCOMES("Incomes"),
    ALL("All")
}

enum class DailySortMode(val label: String) {
    RANKED("Ranked"),
    NEWEST("Newest")
}

enum class HomeTransactionsMode(val label: String) {
    DAILY("Daily transactions"),
    TRENDING("Trending transactions")
}

enum class HomeTransactionsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

data class RankedDailyTransactionItem(
    val rank: Int,
    val badge: DailyRankBadge,
    val item: TransactionWithCategory,
    val reasonCategoryName: String,
    val specificReason: String,
    val repeatCountForDayAndType: Int,
    val formattedTime: String
) {
    val isIncome: Boolean
        get() = item.transaction.type == TransactionType.INCOME
}

data class RankedTrendingReasonItem(
    val rank: Int,
    val badge: DailyRankBadge,
    val reasonCategoryName: String,
    val type: TransactionType,
    val totalAmount: Double,
    val transactionCount: Int,
    val sharePercent: Int,
    val shareFraction: Float,
    val iconKey: String,
    val colorHex: Long,
    val providerSender: SmsBankSender? = null,
    val matchingTransactions: List<TransactionWithCategory> = emptyList()
) {
    val isIncome: Boolean
        get() = type == TransactionType.INCOME
}

data class HomeDailySummary(
    val todayDate: LocalDate = LocalDate.now(),
    val displayedDate: LocalDate = LocalDate.now(),
    val isShowingYesterdayFallback: Boolean = false,
    val isCompletelyEmpty: Boolean = true,
    val topExpenses: List<RankedDailyTransactionItem> = emptyList(),
    val topIncomes: List<RankedDailyTransactionItem> = emptyList(),
    val totalExpensesCount: Int = 0,
    val totalIncomesCount: Int = 0,
    val totalMoneyOut: Double = 0.0,
    val totalMoneyIn: Double = 0.0
) {
    val displayedDateLabel: String
        get() = DailyTransactionsRanker.formatDateBadge(displayedDate, todayDate)

    fun topForType(type: TransactionType): List<RankedDailyTransactionItem> =
        if (type == TransactionType.INCOME) topIncomes else topExpenses

    fun totalCountForType(type: TransactionType): Int =
        if (type == TransactionType.INCOME) totalIncomesCount else totalExpensesCount
}

data class HomeUnifiedPeriodSummary(
    val period: HomeTransactionsPeriod = HomeTransactionsPeriod.DAILY,
    val todayDate: LocalDate = LocalDate.now(),
    val anchorDate: LocalDate = LocalDate.now(),
    val periodStartDate: LocalDate = LocalDate.now(),
    val periodEndDate: LocalDate = LocalDate.now(),
    val periodTitle: String = "Today",
    val periodSubtitle: String = "",
    val isShowingYesterdayFallback: Boolean = false,
    val isPeriodCompletelyEmpty: Boolean = true,
    val topDailyExpenses: List<RankedDailyTransactionItem> = emptyList(),
    val topDailyIncomes: List<RankedDailyTransactionItem> = emptyList(),
    val totalDailyExpensesCount: Int = 0,
    val totalDailyIncomesCount: Int = 0,
    val topTrendingExpenses: List<RankedTrendingReasonItem> = emptyList(),
    val topTrendingIncomes: List<RankedTrendingReasonItem> = emptyList(),
    val allTrendingExpenses: List<RankedTrendingReasonItem> = emptyList(),
    val allTrendingIncomes: List<RankedTrendingReasonItem> = emptyList(),
    val totalMoneyOut: Double = 0.0,
    val totalMoneyIn: Double = 0.0
) {
    fun topDailyForType(type: TransactionType): List<RankedDailyTransactionItem> =
        if (type == TransactionType.INCOME) topDailyIncomes else topDailyExpenses

    fun totalDailyCountForType(type: TransactionType): Int =
        if (type == TransactionType.INCOME) totalDailyIncomesCount else totalDailyExpensesCount

    fun topTrendingForType(type: TransactionType): List<RankedTrendingReasonItem> =
        if (type == TransactionType.INCOME) topTrendingIncomes else topTrendingExpenses

    fun allTrendingForType(type: TransactionType): List<RankedTrendingReasonItem> =
        if (type == TransactionType.INCOME) allTrendingIncomes else allTrendingExpenses

    fun totalAmountForType(type: TransactionType): Double =
        if (type == TransactionType.INCOME) totalMoneyIn else totalMoneyOut
}

data class LeaderboardPodiumLayout<T>(
    val leftSecond: T? = null,
    val centerFirst: T? = null,
    val rightThird: T? = null,
    val belowPodium: List<T> = emptyList()
) {
    val isEmpty: Boolean get() = centerFirst == null && leftSecond == null && rightThird == null && belowPodium.isEmpty()
}

data class FullDayTransactionsSummary(
    val period: HomeTransactionsPeriod = HomeTransactionsPeriod.DAILY,
    val selectedDate: LocalDate,
    val periodStartDate: LocalDate = selectedDate,
    val periodEndDate: LocalDate = selectedDate,
    val todayDate: LocalDate,
    val dateLabel: String,
    val subtitleDate: String,
    val canGoNext: Boolean,
    val filterType: DailyFilterType,
    val sortMode: DailySortMode,
    val totalMoneyIn: Double,
    val totalMoneyOut: Double,
    val netAmount: Double,
    val totalDayCount: Int,
    val items: List<RankedDailyTransactionItem>,
    val rankedCategories: List<RankedTrendingReasonItem> = emptyList()
) {
    val hasAnyOnDay: Boolean get() = totalDayCount > 0
}

/**
 * Pure, deterministic ranker powering:
 * - Home unified Daily / Trending container across Daily, Weekly (Mon–Sun), and Monthly periods
 * - Full Daily Transactions screen (with < > period stepping, Expenses|Incomes|All, Ranked|Newest)
 * - Full Ranked Trending screen (grouped reason categories by Expenses or Incomes across periods)
 *
 * Rules:
 * - Approved transactions only, strictly bounded to the active local calendar period.
 * - Ranked individual sort: amount descending; deterministic tie-break by newest timestamp desc, then lowest stable ID.
 * - Ranked trending sort: group total descending; tie-break by transaction count desc, then label asc.
 * - Medals: rank 1 = GOLD, rank 2 = SILVER, rank 3 = BRONZE, ranks >= 4 = NUMBER.
 * - Repeat count (×N): count of approved transactions in that period with the same resolved Reason Category
 *   (case-insensitive) AND same TransactionType.
 * - Yesterday fallback: applies ONLY in DAILY period when today has 0 approved transactions AND yesterday has >= 1.
 */
object DailyTransactionsRanker {

    const val HOME_TOP_LIMIT = 5

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val shortDateTimeFormatter = DateTimeFormatter.ofPattern("MMM d • HH:mm", Locale.US)
    private val sameYearDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val weekdayDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

    private val rankedComparator = compareByDescending<TransactionWithCategory> { it.transaction.amount }
        .thenByDescending { it.transaction.dateEpochMillis }
        .thenBy { it.transaction.id }

    private val newestComparator = compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
        .thenByDescending { it.transaction.createdAt }
        .thenBy { it.transaction.id }

    fun badgeForRank(rank: Int): DailyRankBadge = when (rank) {
        1 -> DailyRankBadge.GOLD
        2 -> DailyRankBadge.SILVER
        3 -> DailyRankBadge.BRONZE
        else -> DailyRankBadge.NUMBER
    }

    fun weekStartMonday(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun weekEndSunday(date: LocalDate): LocalDate =
        weekStartMonday(date).plusDays(6)

    fun formatDateBadge(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> if (date.year == today.year) {
            date.format(sameYearDateFormatter)
        } else {
            date.format(fullDateFormatter)
        }
    }

    fun formatFullDateSubtitle(date: LocalDate, today: LocalDate): String =
        if (date.year == today.year) {
            date.format(weekdayDateFormatter)
        } else {
            date.format(fullDateFormatter)
        }

    fun formatWeekRange(startMonday: LocalDate, endSunday: LocalDate, today: LocalDate): String {
        val sameYear = startMonday.year == today.year && endSunday.year == today.year
        return if (sameYear) {
            if (startMonday.month == endSunday.month) {
                "${startMonday.format(sameYearDateFormatter)} – ${endSunday.dayOfMonth}"
            } else {
                "${startMonday.format(sameYearDateFormatter)} – ${endSunday.format(sameYearDateFormatter)}"
            }
        } else {
            "${startMonday.format(sameYearDateFormatter)} – ${endSunday.format(fullDateFormatter)}"
        }
    }

    fun computeHomeDailySummary(
        allTransactions: List<TransactionWithCategory>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HomeDailySummary {
        val unified = computeHomePeriodSummary(
            allTransactions = allTransactions,
            period = HomeTransactionsPeriod.DAILY,
            today = today,
            zoneId = zoneId
        )
        return HomeDailySummary(
            todayDate = unified.todayDate,
            displayedDate = unified.anchorDate,
            isShowingYesterdayFallback = unified.isShowingYesterdayFallback,
            isCompletelyEmpty = unified.isPeriodCompletelyEmpty,
            topExpenses = unified.topDailyExpenses,
            topIncomes = unified.topDailyIncomes,
            totalExpensesCount = unified.totalDailyExpensesCount,
            totalIncomesCount = unified.totalDailyIncomesCount,
            totalMoneyOut = unified.totalMoneyOut,
            totalMoneyIn = unified.totalMoneyIn
        )
    }

    fun computeHomePeriodSummary(
        allTransactions: List<TransactionWithCategory>,
        period: HomeTransactionsPeriod,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HomeUnifiedPeriodSummary {
        val approved = allTransactions.filter { it.transaction.isApproved }

        return when (period) {
            HomeTransactionsPeriod.DAILY -> {
                val todayTxs = filterByDateRange(approved, today, today, zoneId)
                if (todayTxs.isNotEmpty()) {
                    buildUnifiedSummary(
                        period = HomeTransactionsPeriod.DAILY,
                        periodTransactions = todayTxs,
                        todayDate = today,
                        anchorDate = today,
                        startDate = today,
                        endDate = today,
                        periodTitle = "Today",
                        periodSubtitle = today.format(sameYearDateFormatter),
                        isShowingYesterdayFallback = false,
                        includeDateInRowTime = false,
                        zoneId = zoneId
                    )
                } else {
                    val yesterday = today.minusDays(1)
                    val yesterdayTxs = filterByDateRange(approved, yesterday, yesterday, zoneId)
                    if (yesterdayTxs.isNotEmpty()) {
                        buildUnifiedSummary(
                            period = HomeTransactionsPeriod.DAILY,
                            periodTransactions = yesterdayTxs,
                            todayDate = today,
                            anchorDate = yesterday,
                            startDate = yesterday,
                            endDate = yesterday,
                            periodTitle = "Yesterday",
                            periodSubtitle = yesterday.format(sameYearDateFormatter),
                            isShowingYesterdayFallback = true,
                            includeDateInRowTime = false,
                            zoneId = zoneId
                        )
                    } else {
                        HomeUnifiedPeriodSummary(
                            period = HomeTransactionsPeriod.DAILY,
                            todayDate = today,
                            anchorDate = today,
                            periodStartDate = today,
                            periodEndDate = today,
                            periodTitle = "Today",
                            periodSubtitle = today.format(sameYearDateFormatter),
                            isShowingYesterdayFallback = false,
                            isPeriodCompletelyEmpty = true
                        )
                    }
                }
            }

            HomeTransactionsPeriod.WEEKLY -> {
                val start = weekStartMonday(today)
                val end = weekEndSunday(today)
                val weekTxs = filterByDateRange(approved, start, end, zoneId)
                buildUnifiedSummary(
                    period = HomeTransactionsPeriod.WEEKLY,
                    periodTransactions = weekTxs,
                    todayDate = today,
                    anchorDate = today,
                    startDate = start,
                    endDate = end,
                    periodTitle = "This week",
                    periodSubtitle = formatWeekRange(start, end, today),
                    isShowingYesterdayFallback = false,
                    includeDateInRowTime = true,
                    zoneId = zoneId
                )
            }

            HomeTransactionsPeriod.MONTHLY -> {
                val ym = YearMonth.from(today)
                val start = ym.atDay(1)
                val end = ym.atEndOfMonth()
                val monthTxs = filterByDateRange(approved, start, end, zoneId)
                buildUnifiedSummary(
                    period = HomeTransactionsPeriod.MONTHLY,
                    periodTransactions = monthTxs,
                    todayDate = today,
                    anchorDate = today,
                    startDate = start,
                    endDate = end,
                    periodTitle = "This month",
                    periodSubtitle = ym.format(monthYearFormatter),
                    isShowingYesterdayFallback = false,
                    includeDateInRowTime = true,
                    zoneId = zoneId
                )
            }
        }
    }

    fun computeFullDaySummary(
        allTransactions: List<TransactionWithCategory>,
        selectedDate: LocalDate,
        filterType: DailyFilterType = DailyFilterType.EXPENSES,
        sortMode: DailySortMode = DailySortMode.RANKED,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FullDayTransactionsSummary = computeFullPeriodSummary(
        allTransactions = allTransactions,
        period = HomeTransactionsPeriod.DAILY,
        anchorDate = selectedDate,
        filterType = filterType,
        sortMode = sortMode,
        today = today,
        zoneId = zoneId
    )

    fun computeFullPeriodSummary(
        allTransactions: List<TransactionWithCategory>,
        period: HomeTransactionsPeriod,
        anchorDate: LocalDate,
        filterType: DailyFilterType = DailyFilterType.EXPENSES,
        sortMode: DailySortMode = DailySortMode.RANKED,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FullDayTransactionsSummary {
        val approved = allTransactions.filter { it.transaction.isApproved }

        val effectiveAnchor: LocalDate
        val startDate: LocalDate
        val endDate: LocalDate
        val dateLabel: String
        val subtitleDate: String
        val canGoNext: Boolean
        val includeDateInRowTime: Boolean

        when (period) {
            HomeTransactionsPeriod.DAILY -> {
                effectiveAnchor = if (anchorDate.isAfter(today)) today else anchorDate
                startDate = effectiveAnchor
                endDate = effectiveAnchor
                dateLabel = formatDateBadge(effectiveAnchor, today)
                subtitleDate = formatFullDateSubtitle(effectiveAnchor, today)
                canGoNext = effectiveAnchor.isBefore(today)
                includeDateInRowTime = false
            }

            HomeTransactionsPeriod.WEEKLY -> {
                val currentMonday = weekStartMonday(today)
                val requestedMonday = weekStartMonday(anchorDate)
                val effectiveMonday = if (requestedMonday.isAfter(currentMonday)) currentMonday else requestedMonday
                val effectiveSunday = effectiveMonday.plusDays(6)
                effectiveAnchor = effectiveMonday
                startDate = effectiveMonday
                endDate = effectiveSunday
                dateLabel = when (effectiveMonday) {
                    currentMonday -> "This week"
                    currentMonday.minusWeeks(1) -> "Last week"
                    else -> formatWeekRange(effectiveMonday, effectiveSunday, today)
                }
                subtitleDate = formatWeekRange(effectiveMonday, effectiveSunday, today)
                canGoNext = effectiveMonday.isBefore(currentMonday)
                includeDateInRowTime = true
            }

            HomeTransactionsPeriod.MONTHLY -> {
                val currentMonth = YearMonth.from(today)
                val requestedMonth = YearMonth.from(anchorDate)
                val effectiveMonth = if (requestedMonth.isAfter(currentMonth)) currentMonth else requestedMonth
                effectiveAnchor = effectiveMonth.atDay(1)
                startDate = effectiveMonth.atDay(1)
                endDate = effectiveMonth.atEndOfMonth()
                dateLabel = when (effectiveMonth) {
                    currentMonth -> "This month"
                    currentMonth.minusMonths(1) -> "Last month"
                    else -> effectiveMonth.format(monthYearFormatter)
                }
                subtitleDate = effectiveMonth.format(monthYearFormatter)
                canGoNext = effectiveMonth.isBefore(currentMonth)
                includeDateInRowTime = true
            }
        }

        val periodTxs = filterByDateRange(approved, startDate, endDate, zoneId)

        val totalIn = periodTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val totalOut = periodTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }
        val net = totalIn - totalOut

        val repeatCounts = computePeriodTypeCategoryCounts(periodTxs)

        val filtered = when (filterType) {
            DailyFilterType.EXPENSES -> periodTxs.filter { it.transaction.type == TransactionType.EXPENSE }
            DailyFilterType.INCOMES -> periodTxs.filter { it.transaction.type == TransactionType.INCOME }
            DailyFilterType.ALL -> periodTxs
        }

        val ordered = when (sortMode) {
            DailySortMode.RANKED -> filtered.sortedWith(rankedComparator)
            DailySortMode.NEWEST -> filtered.sortedWith(newestComparator)
        }

        val items = ordered.mapIndexed { index, tx ->
            toRankedItem(
                rank = index + 1,
                item = tx,
                repeatCounts = repeatCounts,
                includeDateInRowTime = includeDateInRowTime,
                zoneId = zoneId
            )
        }

        val rankedCategories = when (filterType) {
            DailyFilterType.EXPENSES -> buildRankedTrendingForType(periodTxs, TransactionType.EXPENSE)
            DailyFilterType.INCOMES -> buildRankedTrendingForType(periodTxs, TransactionType.INCOME)
            DailyFilterType.ALL -> buildRankedTrendingCombined(periodTxs)
        }

        return FullDayTransactionsSummary(
            period = period,
            selectedDate = effectiveAnchor,
            periodStartDate = startDate,
            periodEndDate = endDate,
            todayDate = today,
            dateLabel = dateLabel,
            subtitleDate = subtitleDate,
            canGoNext = canGoNext,
            filterType = filterType,
            sortMode = sortMode,
            totalMoneyIn = totalIn,
            totalMoneyOut = totalOut,
            netAmount = net,
            totalDayCount = periodTxs.size,
            items = items,
            rankedCategories = rankedCategories
        )
    }

    /**
     * Maps an already-ranked list (1st, 2nd, 3rd, 4th, 5th, ...) into the podium layout:
     * - #1 in the CENTRE (Gold)
     * - #2 on the LEFT (Silver)
     * - #3 on the RIGHT (Bronze)
     * - #4, #5, #6+ below the podium as wide pill rows.
     * Adapts gracefully when fewer than 3 items exist with no empty placeholder slots.
     */
    fun <T> arrangeLeaderboardPodium(rankedItems: List<T>): LeaderboardPodiumLayout<T> =
        when (rankedItems.size) {
            0 -> LeaderboardPodiumLayout()
            1 -> LeaderboardPodiumLayout(centerFirst = rankedItems[0])
            2 -> LeaderboardPodiumLayout(
                leftSecond = rankedItems[1],
                centerFirst = rankedItems[0]
            )
            else -> LeaderboardPodiumLayout(
                leftSecond = rankedItems[1],
                centerFirst = rankedItems[0],
                rightThird = rankedItems[2],
                belowPodium = rankedItems.drop(3)
            )
        }

    private fun buildUnifiedSummary(
        period: HomeTransactionsPeriod,
        periodTransactions: List<TransactionWithCategory>,
        todayDate: LocalDate,
        anchorDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        periodTitle: String,
        periodSubtitle: String,
        isShowingYesterdayFallback: Boolean,
        includeDateInRowTime: Boolean,
        zoneId: ZoneId
    ): HomeUnifiedPeriodSummary {
        if (periodTransactions.isEmpty()) {
            return HomeUnifiedPeriodSummary(
                period = period,
                todayDate = todayDate,
                anchorDate = anchorDate,
                periodStartDate = startDate,
                periodEndDate = endDate,
                periodTitle = periodTitle,
                periodSubtitle = periodSubtitle,
                isShowingYesterdayFallback = false,
                isPeriodCompletelyEmpty = true
            )
        }

        val repeatCounts = computePeriodTypeCategoryCounts(periodTransactions)

        val allExpenses = periodTransactions
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sortedWith(rankedComparator)
        val allIncomes = periodTransactions
            .filter { it.transaction.type == TransactionType.INCOME }
            .sortedWith(rankedComparator)

        val topDailyExpenses = allExpenses
            .take(HOME_TOP_LIMIT)
            .mapIndexed { idx, tx ->
                toRankedItem(idx + 1, tx, repeatCounts, includeDateInRowTime, zoneId)
            }
        val topDailyIncomes = allIncomes
            .take(HOME_TOP_LIMIT)
            .mapIndexed { idx, tx ->
                toRankedItem(idx + 1, tx, repeatCounts, includeDateInRowTime, zoneId)
            }

        val allTrendingExpenses = buildRankedTrendingForType(
            transactions = allExpenses,
            type = TransactionType.EXPENSE
        )
        val allTrendingIncomes = buildRankedTrendingForType(
            transactions = allIncomes,
            type = TransactionType.INCOME
        )

        return HomeUnifiedPeriodSummary(
            period = period,
            todayDate = todayDate,
            anchorDate = anchorDate,
            periodStartDate = startDate,
            periodEndDate = endDate,
            periodTitle = periodTitle,
            periodSubtitle = periodSubtitle,
            isShowingYesterdayFallback = isShowingYesterdayFallback,
            isPeriodCompletelyEmpty = false,
            topDailyExpenses = topDailyExpenses,
            topDailyIncomes = topDailyIncomes,
            totalDailyExpensesCount = allExpenses.size,
            totalDailyIncomesCount = allIncomes.size,
            topTrendingExpenses = allTrendingExpenses.take(HOME_TOP_LIMIT),
            topTrendingIncomes = allTrendingIncomes.take(HOME_TOP_LIMIT),
            allTrendingExpenses = allTrendingExpenses,
            allTrendingIncomes = allTrendingIncomes,
            totalMoneyOut = allExpenses.sumOf { it.transaction.amount },
            totalMoneyIn = allIncomes.sumOf { it.transaction.amount }
        )
    }

    private fun buildRankedTrendingForType(
        transactions: List<TransactionWithCategory>,
        type: TransactionType
    ): List<RankedTrendingReasonItem> {
        val positive = transactions.filter { it.transaction.type == type && it.transaction.amount > 0.0 }
        val grandTotal = positive.sumOf { it.transaction.amount }
        if (positive.isEmpty() || grandTotal <= 0.0) return emptyList()

        data class GroupedBucket(
            val displayName: String,
            val iconKey: String,
            val colorHex: Long,
            val txs: MutableList<TransactionWithCategory>
        )

        val buckets = LinkedHashMap<String, GroupedBucket>()
        for (tx in positive) {
            val resolved = ReasonCategoryClassifier.resolveForTransaction(tx)
            val key = resolved.name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)
            val bucket = buckets.getOrPut(key) {
                GroupedBucket(
                    displayName = resolved.name,
                    iconKey = resolved.iconKey,
                    colorHex = resolved.colorHex,
                    txs = mutableListOf()
                )
            }
            bucket.txs.add(tx)
        }

        val sortedBuckets = buckets.values
            .map { bucket ->
                val sum = bucket.txs.sumOf { it.transaction.amount }
                val sortedTxs = bucket.txs.sortedWith(newestComparator)
                Triple(bucket, sum, sortedTxs)
            }
            .sortedWith(
                compareByDescending<Triple<GroupedBucket, Double, List<TransactionWithCategory>>> { it.second }
                    .thenByDescending { it.third.size }
                    .thenBy { it.first.displayName.lowercase(Locale.US) }
            )

        return sortedBuckets.mapIndexed { index, (bucket, sum, sortedTxs) ->
            val rank = index + 1
            val shareFraction = (sum / grandTotal).toFloat().coerceIn(0f, 1f)
            val sharePercent = ((sum / grandTotal) * 100.0).roundToInt().coerceIn(0, 100)
            val dominantSender = sortedTxs
                .mapNotNull { tx ->
                    StatisticsAnalyticsCalculator.inferSender(tx.transaction.paymentMethod, tx.transaction.source)
                }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key

            RankedTrendingReasonItem(
                rank = rank,
                badge = badgeForRank(rank),
                reasonCategoryName = bucket.displayName,
                type = type,
                totalAmount = sum,
                transactionCount = sortedTxs.size,
                sharePercent = sharePercent,
                shareFraction = shareFraction,
                iconKey = bucket.iconKey,
                colorHex = bucket.colorHex,
                providerSender = dominantSender,
                matchingTransactions = sortedTxs
            )
        }
    }

    private fun buildRankedTrendingCombined(
        transactions: List<TransactionWithCategory>
    ): List<RankedTrendingReasonItem> {
        val expenses = buildRankedTrendingForType(transactions, TransactionType.EXPENSE)
        val incomes = buildRankedTrendingForType(transactions, TransactionType.INCOME)
        val combined = (expenses + incomes).sortedWith(
            compareByDescending<RankedTrendingReasonItem> { it.totalAmount }
                .thenByDescending { it.transactionCount }
                .thenBy { it.reasonCategoryName.lowercase(Locale.US) }
        )
        return combined.mapIndexed { idx, item ->
            val newRank = idx + 1
            item.copy(
                rank = newRank,
                badge = badgeForRank(newRank)
            )
        }
    }

    private fun filterByDateRange(
        transactions: List<TransactionWithCategory>,
        startDate: LocalDate,
        endDate: LocalDate,
        zoneId: ZoneId
    ): List<TransactionWithCategory> = transactions.filter { tx ->
        val localDate = Instant.ofEpochMilli(tx.transaction.dateEpochMillis)
            .atZone(zoneId)
            .toLocalDate()
        !localDate.isBefore(startDate) && !localDate.isAfter(endDate)
    }

    private fun computePeriodTypeCategoryCounts(
        periodTransactions: List<TransactionWithCategory>
    ): Map<Pair<TransactionType, String>, Int> {
        val counts = HashMap<Pair<TransactionType, String>, Int>()
        for (tx in periodTransactions) {
            val catName = ReasonCategoryClassifier.resolveForTransaction(tx).name
            val key = tx.transaction.type to catName.lowercase(Locale.US)
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    private fun toRankedItem(
        rank: Int,
        item: TransactionWithCategory,
        repeatCounts: Map<Pair<TransactionType, String>, Int>,
        includeDateInRowTime: Boolean,
        zoneId: ZoneId
    ): RankedDailyTransactionItem {
        val resolved = ReasonCategoryClassifier.resolveForTransaction(item)
        val reasonKey = item.transaction.type to resolved.name.lowercase(Locale.US)
        val repeatCount = repeatCounts[reasonKey] ?: 1

        val trimmedNote = ReasonCategoryClassifier.sanitizeReasonInput(item.transaction.note)
        val specificReason = if (
            trimmedNote.isNotBlank() &&
            !trimmedNote.equals(resolved.name, ignoreCase = true)
        ) {
            trimmedNote
        } else {
            ""
        }

        val zoned = Instant.ofEpochMilli(item.transaction.dateEpochMillis).atZone(zoneId)
        val timeText = if (includeDateInRowTime) {
            zoned.format(shortDateTimeFormatter)
        } else {
            zoned.toLocalTime().format(timeFormatter)
        }

        return RankedDailyTransactionItem(
            rank = rank,
            badge = badgeForRank(rank),
            item = item,
            reasonCategoryName = resolved.name,
            specificReason = specificReason,
            repeatCountForDayAndType = repeatCount,
            formattedTime = timeText
        )
    }
}
