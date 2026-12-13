package com.keneni.finance

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.AccountCardFormatter
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailyRankBadge
import com.keneni.finance.ui.util.DailySortMode
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class V109DailyTransactionsRankerTest {

    private val zone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
    private val today: LocalDate = LocalDate.of(2026, 12, 12) // Saturday

    private fun epochOn(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun makeTx(
        id: Long,
        amount: Double,
        type: TransactionType,
        date: LocalDate,
        hour: Int = 10,
        minute: Int = 0,
        note: String,
        isApproved: Boolean = true,
        paymentMethod: String = "Telebirr",
        source: TransactionSource = TransactionSource.MANUAL
    ): TransactionWithCategory {
        val cat = CategoryEntity(
            id = 100L + id,
            name = "General",
            type = type,
            iconKey = "category",
            colorHex = 0xFF64748B
        )
        return TransactionWithCategory(
            transaction = TransactionEntity(
                id = id,
                title = note,
                amount = amount,
                type = type,
                categoryId = cat.id,
                paymentMethod = paymentMethod,
                note = note,
                dateEpochMillis = epochOn(date, hour, minute),
                source = source,
                isApproved = isApproved,
                createdAt = epochOn(date, hour, minute)
            ),
            category = cat
        )
    }

    @Test
    fun podiumOrderMapping_placesRank1CentreGold_Rank2LeftSilver_Rank3RightBronze_and4And5InPillRows() {
        val txs = listOf(
            makeTx(1, 500.0, TransactionType.EXPENSE, today, 9, 0, "Rent payment"),
            makeTx(2, 320.0, TransactionType.EXPENSE, today, 10, 0, "Internet package"),
            makeTx(3, 180.0, TransactionType.EXPENSE, today, 11, 0, "Lunch food"),
            makeTx(4, 90.0, TransactionType.EXPENSE, today, 12, 0, "Taxi transport"),
            makeTx(5, 45.0, TransactionType.EXPENSE, today, 13, 0, "Coffee"),
            makeTx(6, 20.0, TransactionType.EXPENSE, today, 14, 0, "Airtime card")
        )

        val summary = DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            today = today,
            zoneId = zone
        )

        // Home caps leaderboard at Top 5 even though 6 categories exist
        assertEquals(5, summary.topTrendingExpenses.size)
        assertEquals(6, summary.allTrendingExpenses.size)

        val podium = DailyTransactionsRanker.arrangeLeaderboardPodium(summary.topTrendingExpenses)

        // #1 Centre = Gold (Rent 500)
        assertEquals("Rent", podium.centerFirst?.reasonCategoryName)
        assertEquals(1, podium.centerFirst?.rank)
        assertEquals(DailyRankBadge.GOLD, podium.centerFirst?.badge)
        assertEquals(500.0, podium.centerFirst?.totalAmount ?: 0.0, 0.001)

        // #2 Left = Silver (Internet 320)
        assertEquals("Internet", podium.leftSecond?.reasonCategoryName)
        assertEquals(2, podium.leftSecond?.rank)
        assertEquals(DailyRankBadge.SILVER, podium.leftSecond?.badge)

        // #3 Right = Bronze (Lunch 180)
        assertEquals("Lunch", podium.rightThird?.reasonCategoryName)
        assertEquals(3, podium.rightThird?.rank)
        assertEquals(DailyRankBadge.BRONZE, podium.rightThird?.badge)

        // #4 and #5 below podium as pill rows
        assertEquals(2, podium.belowPodium.size)
        assertEquals("Transport", podium.belowPodium[0].reasonCategoryName)
        assertEquals(4, podium.belowPodium[0].rank)
        assertEquals(DailyRankBadge.NUMBER, podium.belowPodium[0].badge)

        assertEquals("Coffee", podium.belowPodium[1].reasonCategoryName)
        assertEquals(5, podium.belowPodium[1].rank)
        assertEquals(DailyRankBadge.NUMBER, podium.belowPodium[1].badge)
    }

    @Test
    fun podiumGracefullyAdaptsForOneAndTwoCategories_withoutFakeSlots() {
        val oneItem = listOf(makeTx(1, 75.0, TransactionType.EXPENSE, today, 9, 0, "Coffee"))
        val oneSummary = DailyTransactionsRanker.computeHomePeriodSummary(oneItem, HomeTransactionsPeriod.DAILY, today, zone)
        val onePodium = DailyTransactionsRanker.arrangeLeaderboardPodium(oneSummary.topTrendingExpenses)

        assertEquals("Coffee", onePodium.centerFirst?.reasonCategoryName)
        assertNull(onePodium.leftSecond)
        assertNull(onePodium.rightThird)
        assertTrue(onePodium.belowPodium.isEmpty())

        val twoItems = listOf(
            makeTx(1, 75.0, TransactionType.EXPENSE, today, 9, 0, "Coffee"),
            makeTx(2, 200.0, TransactionType.EXPENSE, today, 10, 0, "Internet bundle")
        )
        val twoSummary = DailyTransactionsRanker.computeHomePeriodSummary(twoItems, HomeTransactionsPeriod.DAILY, today, zone)
        val twoPodium = DailyTransactionsRanker.arrangeLeaderboardPodium(twoSummary.topTrendingExpenses)

        assertEquals("Internet", twoPodium.centerFirst?.reasonCategoryName)
        assertEquals("Coffee", twoPodium.leftSecond?.reasonCategoryName)
        assertNull(twoPodium.rightThird)
        assertTrue(twoPodium.belowPodium.isEmpty())
    }

    @Test
    fun categoryTotalRanking_aggregatesRepeatedReasonsWithCountAndTapTargetMatchingTransactions() {
        // Coffee appears 4 times totaling 240 ETB -> beats single Internet 200 ETB!
        val txs = listOf(
            makeTx(1, 60.0, TransactionType.EXPENSE, today, 8, 0, "Morning coffee"),
            makeTx(2, 60.0, TransactionType.EXPENSE, today, 11, 0, "Coffee with friend"),
            makeTx(3, 60.0, TransactionType.EXPENSE, today, 14, 0, "Macchiato coffee"),
            makeTx(4, 60.0, TransactionType.EXPENSE, today, 17, 0, "Evening coffee"),
            makeTx(5, 200.0, TransactionType.EXPENSE, today, 12, 0, "Ethio telecom internet")
        )

        val summary = DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            today = today,
            zoneId = zone
        )

        assertEquals(2, summary.topTrendingExpenses.size)
        val first = summary.topTrendingExpenses[0]
        assertEquals("Coffee", first.reasonCategoryName)
        assertEquals(TransactionType.EXPENSE, first.type)
        assertEquals(240.0, first.totalAmount, 0.001)
        assertEquals(4, first.transactionCount)
        assertEquals(55, first.sharePercent) // 240 / 440 = 54.54% -> 55%
        // Tap-target identity carries all 4 matching transactions newest-first
        assertEquals(listOf(4L, 3L, 2L, 1L), first.matchingTransactions.map { it.transaction.id })

        val second = summary.topTrendingExpenses[1]
        assertEquals("Internet", second.reasonCategoryName)
        assertEquals(200.0, second.totalAmount, 0.001)
        assertEquals(1, second.transactionCount)
        assertEquals(listOf(5L), second.matchingTransactions.map { it.transaction.id })
    }

    @Test
    fun expensesAndIncomes_areStrictlySeparatedInBothDailyAndTrending() {
        val txs = listOf(
            makeTx(1, 5000.0, TransactionType.INCOME, today, 9, 0, "Monthly salary"),
            makeTx(2, 1200.0, TransactionType.INCOME, today, 11, 0, "Freelance business"),
            makeTx(3, 150.0, TransactionType.EXPENSE, today, 10, 0, "Coffee"),
            makeTx(4, 400.0, TransactionType.EXPENSE, today, 13, 0, "Internet")
        )

        val summary = DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            today = today,
            zoneId = zone
        )

        // Expenses list contains ONLY expenses
        assertEquals(listOf("Internet", "Coffee"), summary.topTrendingExpenses.map { it.reasonCategoryName })
        assertTrue(summary.topTrendingExpenses.all { it.type == TransactionType.EXPENSE })
        assertTrue(summary.topDailyExpenses.all { !it.isIncome })
        assertEquals(550.0, summary.totalMoneyOut, 0.001)

        // Incomes list contains ONLY incomes
        assertEquals(listOf("Salary", "Business"), summary.topTrendingIncomes.map { it.reasonCategoryName })
        assertTrue(summary.topTrendingIncomes.all { it.type == TransactionType.INCOME })
        assertTrue(summary.topDailyIncomes.all { it.isIncome })
        assertEquals(6200.0, summary.totalMoneyIn, 0.001)
    }

    @Test
    fun periodFiltering_dailyVsWeeklyMonSunVsMonthly_strictlyRespectsBoundaries() {
        // today = Saturday 2026-12-12
        // Mon–Sun current week = Mon 2026-12-07 .. Sun 2026-12-13
        val mondayThisWeek = LocalDate.of(2026, 12, 7)
        val sundayLastWeek = LocalDate.of(2026, 12, 6) // Same month (Dec), BEFORE Mon of current week
        val previousMonth = LocalDate.of(2026, 11, 30)

        val txs = listOf(
            makeTx(1, 100.0, TransactionType.EXPENSE, today, 10, 0, "Coffee"),
            makeTx(2, 300.0, TransactionType.EXPENSE, mondayThisWeek, 10, 0, "Transport"),
            makeTx(3, 800.0, TransactionType.EXPENSE, sundayLastWeek, 10, 0, "Rent"),
            makeTx(4, 2000.0, TransactionType.EXPENSE, previousMonth, 10, 0, "Shopping")
        )

        // Daily -> only today (Coffee 100)
        val daily = DailyTransactionsRanker.computeHomePeriodSummary(txs, HomeTransactionsPeriod.DAILY, today, zone)
        assertEquals("Today", daily.periodTitle)
        assertEquals(listOf("Coffee"), daily.topTrendingExpenses.map { it.reasonCategoryName })
        assertEquals(100.0, daily.totalMoneyOut, 0.001)

        // Weekly (Mon Dec 7 – Sun Dec 13) -> Transport 300 + Coffee 100 (excludes Sun Dec 6 Rent!)
        val weekly = DailyTransactionsRanker.computeHomePeriodSummary(txs, HomeTransactionsPeriod.WEEKLY, today, zone)
        assertEquals("This week", weekly.periodTitle)
        assertEquals(LocalDate.of(2026, 12, 7), weekly.periodStartDate)
        assertEquals(LocalDate.of(2026, 12, 13), weekly.periodEndDate)
        assertEquals(listOf("Transport", "Coffee"), weekly.topTrendingExpenses.map { it.reasonCategoryName })
        assertEquals(400.0, weekly.totalMoneyOut, 0.001)

        // Monthly (Dec 1 – Dec 31) -> Rent 800 + Transport 300 + Coffee 100 (excludes Nov 30 Shopping!)
        val monthly = DailyTransactionsRanker.computeHomePeriodSummary(txs, HomeTransactionsPeriod.MONTHLY, today, zone)
        assertEquals("This month", monthly.periodTitle)
        assertEquals(LocalDate.of(2026, 12, 1), monthly.periodStartDate)
        assertEquals(LocalDate.of(2026, 12, 31), monthly.periodEndDate)
        assertEquals(listOf("Rent", "Transport", "Coffee"), monthly.topTrendingExpenses.map { it.reasonCategoryName })
        assertEquals(1200.0, monthly.totalMoneyOut, 0.001)
    }

    @Test
    fun yesterdayFallback_triggersOnlyWhenTodayEmptyAndNeverLabelsYesterdayAsToday() {
        val yesterday = today.minusDays(1)
        val txs = listOf(
            makeTx(1, 250.0, TransactionType.EXPENSE, yesterday, 15, 0, "Internet")
        )

        val summary = DailyTransactionsRanker.computeHomePeriodSummary(txs, HomeTransactionsPeriod.DAILY, today, zone)
        assertTrue(summary.isShowingYesterdayFallback)
        assertFalse(summary.isPeriodCompletelyEmpty)
        assertEquals(yesterday, summary.anchorDate)
        assertEquals("Yesterday", summary.periodTitle)
        assertEquals(1, summary.topTrendingExpenses.size)
        assertEquals("Internet", summary.topTrendingExpenses.first().reasonCategoryName)

        // When both today and yesterday are empty -> honest completely empty state
        val olderOnly = listOf(makeTx(2, 250.0, TransactionType.EXPENSE, today.minusDays(3), 15, 0, "Internet"))
        val emptySummary = DailyTransactionsRanker.computeHomePeriodSummary(olderOnly, HomeTransactionsPeriod.DAILY, today, zone)
        assertFalse(emptySummary.isShowingYesterdayFallback)
        assertTrue(emptySummary.isPeriodCompletelyEmpty)
        assertEquals("Today", emptySummary.periodTitle)
        assertTrue(emptySummary.topTrendingExpenses.isEmpty())
    }

    @Test
    fun fullViewAllSummary_reconcilesTotals_handlesAllFiltersAndSortModes_andBlocksFutureDates() {
        val txs = listOf(
            makeTx(1, 50.0, TransactionType.EXPENSE, today, 9, 0, "Coffee"),
            makeTx(2, 50.0, TransactionType.EXPENSE, today, 14, 0, "Coffee"),
            makeTx(3, 300.0, TransactionType.EXPENSE, today, 11, 0, "Internet"),
            makeTx(4, 1000.0, TransactionType.INCOME, today, 12, 0, "Salary"),
            makeTx(5, 9999.0, TransactionType.EXPENSE, today, 15, 0, "Unapproved", isApproved = false),
            makeTx(6, 500.0, TransactionType.EXPENSE, today.minusDays(1), 15, 0, "Yesterday rent")
        )

        // Requesting future date clamps to today and sets canGoNext = false
        val futureClamped = DailyTransactionsRanker.computeFullPeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            anchorDate = today.plusDays(5),
            filterType = DailyFilterType.ALL,
            sortMode = DailySortMode.RANKED,
            today = today,
            zoneId = zone
        )
        assertEquals(today, futureClamped.selectedDate)
        assertFalse(futureClamped.canGoNext)
        assertEquals(1000.0, futureClamped.totalMoneyIn, 0.001)
        assertEquals(400.0, futureClamped.totalMoneyOut, 0.001)
        assertEquals(600.0, futureClamped.netAmount, 0.001)
        assertEquals(4, futureClamped.totalDayCount) // unapproved & yesterday excluded

        // ALL filter rankedCategories keeps expense & income categories ranked by total descending
        assertEquals(
            listOf("Salary", "Internet", "Coffee"),
            futureClamped.rankedCategories.map { it.reasonCategoryName }
        )

        // NEWEST sort returns chronological newest-first individual transactions
        val newest = DailyTransactionsRanker.computeFullPeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            anchorDate = today,
            filterType = DailyFilterType.EXPENSES,
            sortMode = DailySortMode.NEWEST,
            today = today,
            zoneId = zone
        )
        assertEquals(listOf(2L, 3L, 1L), newest.items.map { it.item.transaction.id })

        // Yesterday allows stepping forward (canGoNext = true)
        val yesterdaySummary = DailyTransactionsRanker.computeFullPeriodSummary(
            allTransactions = txs,
            period = HomeTransactionsPeriod.DAILY,
            anchorDate = today.minusDays(1),
            filterType = DailyFilterType.EXPENSES,
            sortMode = DailySortMode.RANKED,
            today = today,
            zoneId = zone
        )
        assertTrue(yesterdaySummary.canGoNext)
        assertEquals("Yesterday", yesterdaySummary.dateLabel)
    }

    @Test
    fun accountCardFormatter_extractsOnlyRealMaskedDigitsAndNeverInventsNumbers() {
        assertEquals(
            "•••• 4321",
            AccountCardFormatter.formatMaskedAccountNumber("Dear Customer, your A/C 1*****4321 has been credited")
        )
        assertEquals(
            "•••• 9876",
            AccountCardFormatter.formatMaskedAccountNumber("Account ending in 9876 balance is ETB 120.00")
        )
        assertEquals(
            "••••",
            AccountCardFormatter.formatMaskedAccountNumber("Your Telebirr balance is ETB 1.19")
        )
        assertEquals("12/26", AccountCardFormatter.formatCardDateMmYy(epochOn(today), zone))
        assertEquals("", AccountCardFormatter.formatCardDateMmYy(0L, zone))
    }
}
