package com.keneni.finance

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.StatisticsAccountScope
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.StatisticsChartPeriod
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Stage 2b v1.1.0 pure-function unit tests for:
 * - Statistics Account Scope chips derivation (All + present accounts only)
 * - Account Scope filtering across ALL Statistics sections
 * - Combined Account Scope + Daily / Weekly / Monthly periods
 * - Daily Income vs Expenses aggregation (today only, excludes other days, hourly buckets)
 * - Honest empty scope / period handling and EN/AM/OM localized labels
 */
class V110StatisticsScopeAndDailyTest {

    private val zone = ZoneId.systemDefault()
    private val refDate = LocalDate.of(2026, 12, 10) // Thursday
    private val refMonth = YearMonth.of(2026, 12)

    private val coffeeCat = CategoryEntity(id = 1L, name = "Coffee", iconKey = "coffee", colorHex = 0xFF8B5CF6, type = TransactionType.EXPENSE)
    private val internetCat = CategoryEntity(id = 2L, name = "Internet", iconKey = "wifi", colorHex = 0xFF2563EB, type = TransactionType.EXPENSE)
    private val salaryCat = CategoryEntity(id = 3L, name = "Salary", iconKey = "salary", colorHex = 0xFF10B981, type = TransactionType.INCOME)

    private fun txAt(
        id: Long,
        date: LocalDate,
        hour: Int,
        minute: Int = 0,
        amount: Double,
        type: TransactionType,
        paymentMethod: String,
        source: TransactionSource = TransactionSource.SMS,
        category: CategoryEntity = if (type == TransactionType.EXPENSE) coffeeCat else salaryCat,
        note: String = category.name
    ): TransactionWithCategory {
        val millis = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
        return TransactionWithCategory(
            transaction = TransactionEntity(
                id = id,
                title = category.name,
                amount = amount,
                type = type,
                categoryId = category.id,
                dateEpochMillis = millis,
                note = note,
                paymentMethod = paymentMethod,
                source = source,
                isApproved = true
            ),
            category = category
        )
    }

    @Test
    fun availableAccountScopes_includesAllFirstAndOnlyPresentAccounts() {
        // Empty user data -> only AllAccounts
        assertEquals(
            listOf(StatisticsAccountScope.AllAccounts),
            StatisticsAnalyticsCalculator.availableAccountScopes(emptyList())
        )

        // Only Telebirr present -> All + Telebirr
        val oneAccountTxs = listOf(
            txAt(1, refDate, 9, 0, 120.0, TransactionType.EXPENSE, "Telebirr")
        )
        assertEquals(
            listOf(
                StatisticsAccountScope.AllAccounts,
                StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR)
            ),
            StatisticsAnalyticsCalculator.availableAccountScopes(oneAccountTxs)
        )

        // Telebirr in txs + BOA in detected balances; CBE & Awash absent -> only Telebirr + BOA
        val mixedBalances = listOf(
            DetectedAccountBalance(SmsBankSender.BOA, 5000.0, 1000L, "", "")
        )
        assertEquals(
            listOf(
                StatisticsAccountScope.AllAccounts,
                StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR),
                StatisticsAccountScope.Provider(SmsBankSender.BOA)
            ),
            StatisticsAnalyticsCalculator.availableAccountScopes(oneAccountTxs, mixedBalances)
        )
    }

    @Test
    fun scopeFiltering_isolatesEveryStatisticsSectionToChosenAccount() {
        val txs = listOf(
            txAt(1, refDate, 8, 30, 150.0, TransactionType.EXPENSE, "Telebirr", category = coffeeCat, note = "Coffee"),
            txAt(2, refDate, 10, 15, 2000.0, TransactionType.INCOME, "Telebirr", category = salaryCat, note = "Salary"),
            txAt(3, refDate, 12, 0, 800.0, TransactionType.EXPENSE, "CBE", category = internetCat, note = "Internet"),
            txAt(4, refDate.minusDays(1), 14, 0, 5000.0, TransactionType.INCOME, "CBE", category = salaryCat, note = "Salary")
        )

        val allStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = txs,
            referenceDate = refDate,
            accountScope = StatisticsAccountScope.AllAccounts
        )
        assertEquals(7000.0, allStats.periodIncome, 0.01)
        assertEquals(950.0, allStats.periodExpense, 0.01)
        assertEquals(2, allStats.spendingReasonSlices.size)

        val telebirrStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = txs,
            referenceDate = refDate,
            accountScope = StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR)
        )
        assertEquals(2000.0, telebirrStats.periodIncome, 0.01)
        assertEquals(150.0, telebirrStats.periodExpense, 0.01)
        assertEquals(1, telebirrStats.spendingReasonSlices.size)
        assertEquals("Coffee", telebirrStats.spendingReasonSlices.first().label)
        assertEquals(1, telebirrStats.incomeSourceSlices.size)
        assertEquals(150.0, telebirrStats.expenseExtremes.biggestSingleExpense?.transaction?.amount ?: 0.0, 0.01)
        assertEquals(150.0, telebirrStats.dailyReview.daySpent, 0.01)
        assertEquals(2000.0, telebirrStats.dailyReview.dayReceived, 0.01)
        assertEquals(150.0, telebirrStats.weeklyReview.thisWeekSpent, 0.01)
        assertEquals(2000.0, telebirrStats.weeklyReview.thisWeekReceived, 0.01)
        assertEquals(2, telebirrStats.scopedApprovedTransactions.size)

        val cbeStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = txs,
            referenceDate = refDate,
            accountScope = StatisticsAccountScope.Provider(SmsBankSender.CBE)
        )
        assertEquals(5000.0, cbeStats.periodIncome, 0.01)
        assertEquals(800.0, cbeStats.periodExpense, 0.01)
        assertEquals("Internet", cbeStats.spendingReasonSlices.first().label)
        assertEquals(800.0, cbeStats.dailyReview.daySpent, 0.01)
        assertEquals(0.0, cbeStats.dailyReview.dayReceived, 0.01)
    }

    @Test
    fun dailyCashflowAggregation_sumsTodayInAndOutOnlyAndBuildsHourlyBuckets() {
        val yesterday = refDate.minusDays(1)
        val lastMonth = refDate.minusMonths(1)
        val txs = listOf(
            // Today Telebirr
            txAt(1, refDate, 8, 15, 300.0, TransactionType.EXPENSE, "Telebirr"),
            txAt(2, refDate, 9, 45, 1200.0, TransactionType.INCOME, "Telebirr"),
            txAt(3, refDate, 17, 20, 450.0, TransactionType.EXPENSE, "Telebirr"),
            // Today CBE (excluded when Telebirr scope chosen)
            txAt(4, refDate, 13, 0, 900.0, TransactionType.EXPENSE, "CBE"),
            // Yesterday & last month Telebirr (excluded in Daily)
            txAt(5, yesterday, 11, 0, 2500.0, TransactionType.EXPENSE, "Telebirr"),
            txAt(6, lastMonth, 15, 0, 10000.0, TransactionType.INCOME, "Telebirr")
        )

        val allToday = StatisticsAnalyticsCalculator.computeCashflowForChartPeriod(
            scopedApprovedTransactions = StatisticsAnalyticsCalculator.filterTransactionsByAccountScope(
                txs,
                StatisticsAccountScope.AllAccounts
            ),
            period = StatisticsChartPeriod.DAILY,
            referenceDate = refDate,
            zoneId = zone
        )
        assertEquals(1200.0, allToday.totalIncome, 0.01)
        assertEquals(1650.0, allToday.totalExpense, 0.01)
        assertEquals(6, allToday.bars.size) // 00h, 04h, 08h, 12h, 16h, 20h
        val bucket08 = allToday.bars.first { it.label == "08h" }
        assertEquals(1200.0, bucket08.income, 0.01)
        assertEquals(300.0, bucket08.expense, 0.01)

        val telebirrToday = StatisticsAnalyticsCalculator.computeCashflowForChartPeriod(
            scopedApprovedTransactions = StatisticsAnalyticsCalculator.filterTransactionsByAccountScope(
                txs,
                StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR)
            ),
            period = StatisticsChartPeriod.DAILY,
            referenceDate = refDate,
            zoneId = zone
        )
        assertEquals(1200.0, telebirrToday.totalIncome, 0.01)
        assertEquals(750.0, telebirrToday.totalExpense, 0.01)
        assertTrue(telebirrToday.hasData)
    }

    @Test
    fun dailyCashflow_withDateOnlyTimestamps_usesSingleTodayComparisonBar() {
        val dateOnlyTxs = listOf(
            txAt(1, refDate, 0, 0, 400.0, TransactionType.EXPENSE, "Awash"),
            txAt(2, refDate, 0, 0, 1000.0, TransactionType.INCOME, "Awash")
        )
        val summary = StatisticsAnalyticsCalculator.computeCashflowForChartPeriod(
            scopedApprovedTransactions = dateOnlyTxs,
            period = StatisticsChartPeriod.DAILY,
            referenceDate = refDate,
            zoneId = zone
        )
        assertEquals(1, summary.bars.size)
        assertEquals(1000.0, summary.bars.first().income, 0.01)
        assertEquals(400.0, summary.bars.first().expense, 0.01)
    }

    @Test
    fun scopePlusPeriodCombined_dailyWeeklyMonthlyWithinSingleAccount() {
        val earlierThisWeek = LocalDate.of(2026, 12, 8) // Tuesday same week as Dec 10 (Thu)
        val earlierThisMonth = LocalDate.of(2026, 12, 1) // Outside Dec 7-13 week, inside Dec 2026
        val txs = listOf(
            txAt(1, refDate, 9, 0, 100.0, TransactionType.EXPENSE, "Telebirr"),
            txAt(2, earlierThisWeek, 10, 0, 200.0, TransactionType.EXPENSE, "Telebirr"),
            txAt(3, earlierThisMonth, 11, 0, 500.0, TransactionType.EXPENSE, "Telebirr"),
            txAt(4, refDate, 12, 0, 999.0, TransactionType.EXPENSE, "CBE")
        )

        val telebirrScoped = StatisticsAnalyticsCalculator.filterTransactionsByAccountScope(
            txs,
            StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR)
        )

        val dailyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            telebirrScoped, TransactionType.EXPENSE, StatisticsChartPeriod.DAILY, refDate, refMonth
        )
        assertEquals(100.0, dailyExpenses.sumOf { it.transaction.amount }, 0.01)

        val weeklyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            telebirrScoped, TransactionType.EXPENSE, StatisticsChartPeriod.WEEKLY, refDate, refMonth
        )
        assertEquals(300.0, weeklyExpenses.sumOf { it.transaction.amount }, 0.01)

        val monthlyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            telebirrScoped, TransactionType.EXPENSE, StatisticsChartPeriod.MONTHLY, refDate, refMonth
        )
        assertEquals(800.0, monthlyExpenses.sumOf { it.transaction.amount }, 0.01)
    }

    @Test
    fun emptyScopeOrPeriod_returnsEmptyAndZeroWithoutCrash() {
        val cbeOnlyTxs = listOf(
            txAt(1, refDate.minusDays(10), 10, 0, 600.0, TransactionType.EXPENSE, "CBE")
        )

        val emptyScopeStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = cbeOnlyTxs,
            referenceDate = refDate,
            accountScope = StatisticsAccountScope.Provider(SmsBankSender.AWASH)
        )
        assertEquals(0.0, emptyScopeStats.periodIncome, 0.01)
        assertEquals(0.0, emptyScopeStats.periodExpense, 0.01)
        assertTrue(emptyScopeStats.expenseCategorySlices.isEmpty())
        assertTrue(emptyScopeStats.incomeSourceSlices.isEmpty())
        assertFalse(emptyScopeStats.expenseExtremes.hasData)
        assertFalse(emptyScopeStats.dailyReview.hasActivity)
        assertFalse(emptyScopeStats.weeklyReview.hasThisWeekActivity)

        val emptyDailyCashflow = StatisticsAnalyticsCalculator.computeCashflowForChartPeriod(
            scopedApprovedTransactions = emptyScopeStats.scopedApprovedTransactions,
            period = StatisticsChartPeriod.DAILY,
            referenceDate = refDate,
            zoneId = zone
        )
        assertFalse(emptyDailyCashflow.hasData)
        assertTrue(emptyDailyCashflow.bars.isEmpty())
        assertEquals(0.0, emptyDailyCashflow.totalIncome, 0.01)
        assertEquals(0.0, emptyDailyCashflow.totalExpense, 0.01)
    }

    @Test
    fun accountScopeLabelsAndEmptyMessages_respectLocalizationAndKeepAccountNamesUntranslated() {
        listOf("en", "am", "om").forEach { lang ->
            val s = LocalizationProvider.get(lang)
            assertTrue(s.statsAccountScope.isNotBlank())
            assertTrue(s.allAccounts.isNotBlank())
            assertTrue(s.statsNoCashflowToday.isNotBlank())
            assertTrue(s.statsNoCashflowThisWeek.isNotBlank())
            assertTrue(s.statsNoCashflowForScopeText("Telebirr", s.periodDaily).contains("Telebirr"))

            assertEquals(s.allAccounts, StatisticsAccountScope.AllAccounts.displayLabel(s.allAccounts))
            assertEquals("Telebirr", StatisticsAccountScope.Provider(SmsBankSender.TELEBIRR).displayLabel(s.allAccounts))
            assertEquals("CBE", StatisticsAccountScope.Provider(SmsBankSender.CBE).displayLabel(s.allAccounts))
            assertEquals("Awash", StatisticsAccountScope.Provider(SmsBankSender.AWASH).displayLabel(s.allAccounts))
            assertEquals("Abyssinia", StatisticsAccountScope.Provider(SmsBankSender.BOA).displayLabel(s.allAccounts))
        }
    }
}
