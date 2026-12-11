package com.keneni.finance

import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.navigation.FinanceTab
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.TransactionValidator
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import com.keneni.finance.ui.viewmodel.TransactionsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceUnitTest {
    @Test
    fun builtInCategoriesMatchPhaseFourSpecification() {
        val expectedIncome = listOf("Salary", "Business", "Gift", "Other income")
        val expectedExpense = listOf("Food", "Transport", "Shopping", "Bills", "Other")
        assertEquals(expectedIncome, DefaultCategories.incomeDefaults.map { it.name })
        assertEquals(expectedExpense, DefaultCategories.expenseDefaults.map { it.name })

        val seeded = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        assertEquals(
            expectedIncome,
            DefaultCategories.builtInForType(seeded, TransactionType.INCOME).map { it.name }
        )
        assertEquals(
            expectedExpense,
            DefaultCategories.builtInForType(seeded, TransactionType.EXPENSE).map { it.name }
        )
    }

    @Test
    fun transactionValidationRejectsInvalidInputsAndAcceptsValidEntry() {
        val foodCategory = DefaultCategories.expenseDefaults.first().copy(id = 1L)
        val todayMillis = FinanceFormatters.localDateToEpochMillis(LocalDate.now())

        val blankAmount = TransactionValidator.validate("", foodCategory, todayMillis)
        assertFalse(blankAmount.isValid)
        assertNotNull(blankAmount.amountError)

        val nonNumeric = TransactionValidator.validate("abc", foodCategory, todayMillis)
        assertFalse(nonNumeric.isValid)
        assertNotNull(nonNumeric.amountError)

        val zeroAmount = TransactionValidator.validate("0", foodCategory, todayMillis)
        assertFalse(zeroAmount.isValid)
        assertNotNull(zeroAmount.amountError)

        val negativeAmount = TransactionValidator.validate("-45", foodCategory, todayMillis)
        assertFalse(negativeAmount.isValid)
        assertNotNull(negativeAmount.amountError)

        val missingCategory = TransactionValidator.validate("250", null, todayMillis)
        assertFalse(missingCategory.isValid)
        assertNotNull(missingCategory.categoryError)

        val missingDate = TransactionValidator.validate("250", foodCategory, null)
        assertFalse(missingDate.isValid)
        assertNotNull(missingDate.dateError)

        val valid = TransactionValidator.validate("250.50", foodCategory, todayMillis)
        assertTrue(valid.isValid)
        assertEquals(250.50, valid.amount!!, 0.001)
        assertNull(valid.amountError)
        assertNull(valid.categoryError)
        assertNull(valid.dateError)
    }

    @Test
    fun activityFiltersOutPendingSmsAndSortsNewestFirst() {
        val foodCat = DefaultCategories.expenseDefaults.first().copy(id = 1L)
        val salaryCat = DefaultCategories.incomeDefaults.first().copy(id = 2L)

        val olderApprovedManual = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 1L,
                title = "Food",
                amount = 150.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 1_000L,
                source = TransactionSource.MANUAL,
                isApproved = true,
                createdAt = 10L
            ),
            category = foodCat
        )
        val pendingSms = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 2L,
                title = "Bills",
                amount = 500.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 3_000L,
                source = TransactionSource.SMS,
                isApproved = false,
                createdAt = 30L
            ),
            category = foodCat
        )
        val newerApprovedSms = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 3L,
                title = "Salary",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = 2L,
                dateEpochMillis = 2_000L,
                source = TransactionSource.SMS,
                isApproved = true,
                createdAt = 20L
            ),
            category = salaryCat
        )

        val result = TransactionsViewModel.filterApprovedChronological(
            listOf(olderApprovedManual, pendingSms, newerApprovedSms)
        )

        assertEquals(listOf(3L, 1L), result.map { it.transaction.id })
        assertEquals("SMS", result[0].transaction.source.label)
        assertEquals("Manual", result[1].transaction.source.label)
    }

    @Test
    fun statisticsComputesPeriodFilteringAndExcludesPendingSmsAndIncomeFromDonut() {
        val refMonth = YearMonth.of(2026, 12)
        val foodCat = DefaultCategories.expenseDefaults[0].copy(id = 1L)
        val transportCat = DefaultCategories.expenseDefaults[1].copy(id = 2L)
        val salaryCat = DefaultCategories.incomeDefaults[0].copy(id = 3L)

        fun tx(
            id: Long,
            ym: YearMonth,
            type: TransactionType,
            catId: Long,
            cat: com.keneni.finance.data.local.entity.CategoryEntity,
            amount: Double,
            approved: Boolean = true
        ) = TransactionWithCategory(
            transaction = TransactionEntity(
                id = id,
                title = cat.name,
                amount = amount,
                type = type,
                categoryId = catId,
                dateEpochMillis = FinanceFormatters.localDateToEpochMillis(ym.atDay(10)),
                source = if (approved) TransactionSource.MANUAL else TransactionSource.SMS,
                isApproved = approved,
                createdAt = id
            ),
            category = cat
        )

        val dataset = listOf(
            tx(1L, refMonth, TransactionType.INCOME, 3L, salaryCat, 5000.0, approved = true),
            tx(2L, refMonth, TransactionType.EXPENSE, 1L, foodCat, 800.0, approved = true),
            tx(3L, refMonth, TransactionType.EXPENSE, 2L, transportCat, 200.0, approved = true),
            // Pending SMS in refMonth must never count
            tx(4L, refMonth, TransactionType.EXPENSE, 1L, foodCat, 9999.0, approved = false),
            // 2 months ago (inside 3 months & Year, outside Month)
            tx(5L, refMonth.minusMonths(2), TransactionType.INCOME, 3L, salaryCat, 4000.0, approved = true),
            tx(6L, refMonth.minusMonths(2), TransactionType.EXPENSE, 2L, transportCat, 1000.0, approved = true),
            // 6 months ago (inside Year only)
            tx(7L, refMonth.minusMonths(6), TransactionType.EXPENSE, 1L, foodCat, 1500.0, approved = true),
            // 13 months ago (outside Year)
            tx(8L, refMonth.minusMonths(13), TransactionType.EXPENSE, 1L, foodCat, 3000.0, approved = true)
        )

        val monthStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(1, monthStats.barPoints.size)
        assertEquals(5000.0, monthStats.periodIncome, 0.001)
        assertEquals(1000.0, monthStats.periodExpense, 0.001)
        assertEquals(listOf("Food", "Transport"), monthStats.expenseCategorySlices.map { it.name })
        assertEquals(80f, monthStats.expenseCategorySlices[0].percentage, 0.1f)
        assertEquals(20f, monthStats.expenseCategorySlices[1].percentage, 0.1f)

        val threeMonthStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.THREE_MONTHS,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(3, threeMonthStats.barPoints.size)
        assertEquals(9000.0, threeMonthStats.periodIncome, 0.001)
        assertEquals(2000.0, threeMonthStats.periodExpense, 0.001)
        assertEquals(1200.0, threeMonthStats.expenseCategorySlices.first { it.name == "Transport" }.amount, 0.001)

        val yearStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.YEAR,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(12, yearStats.barPoints.size)
        assertEquals(9000.0, yearStats.periodIncome, 0.001)
        assertEquals(3500.0, yearStats.periodExpense, 0.001)
        assertTrue(yearStats.expenseCategorySlices.none { it.name == "Salary" })
    }

    @Test
    fun statisticsEmptyAndPendingOnlyPeriodsReturnHonestZeros() {
        val defaultState = com.keneni.finance.ui.viewmodel.AnalyticsUiState()
        assertEquals(StatisticsPeriod.MONTH, defaultState.selectedPeriod)
        assertEquals(listOf("Month", "3 months", "Year"), StatisticsPeriod.entries.map { it.label })

        val refMonth = YearMonth.of(2026, 12)
        val foodCat = DefaultCategories.expenseDefaults[0].copy(id = 1L)
        val pendingOnly = listOf(
            TransactionWithCategory(
                transaction = TransactionEntity(
                    id = 99L,
                    title = "Food",
                    amount = 1200.0,
                    type = TransactionType.EXPENSE,
                    categoryId = 1L,
                    dateEpochMillis = FinanceFormatters.localDateToEpochMillis(refMonth.atDay(5)),
                    source = TransactionSource.SMS,
                    isApproved = false
                ),
                category = foodCat
            )
        )

        val stats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.THREE_MONTHS,
            referenceMonth = refMonth,
            rawAllTransactions = pendingOnly
        )
        assertEquals(3, stats.barPoints.size)
        assertTrue(stats.barPoints.all { it.income == 0.0 && it.expense == 0.0 })
        assertEquals(0.0, stats.periodIncome, 0.0)
        assertEquals(0.0, stats.periodExpense, 0.0)
        assertTrue(stats.expenseCategorySlices.isEmpty())
        assertTrue(stats.periodExpenseTransactions.isEmpty())
    }

    @Test
    fun etbCurrencyFormattingWorksCorrectly() {
        assertEquals("ETB 1,250.00", FinanceFormatters.formatMoney(1250.0, "ETB"))
        assertEquals("ETB 0.00", FinanceFormatters.formatMoney(0.0, "ETB"))
        assertEquals("+ETB 6,500.00", FinanceFormatters.formatMoney(6500.0, "ETB", showSign = true))
        assertEquals("-ETB 420.50", FinanceFormatters.formatMoney(-420.5, "ETB", showSign = true))
    }

    @Test
    fun percentageDeltaHandlesZeroBaselineSafely() {
        assertNull(FinanceFormatters.calculatePercentDelta(500.0, 0.0))
        assertEquals(50.0, FinanceFormatters.calculatePercentDelta(150.0, 100.0)!!, 0.01)
        assertEquals(-25.0, FinanceFormatters.calculatePercentDelta(75.0, 100.0)!!, 0.01)
    }

    @Test
    fun simplifiedNavigationHasThreeExpectedTabs() {
        assertEquals(listOf("Home", "Activity", "Statistics"), FinanceTab.entries.map { it.label })
        assertEquals(FinanceTab.HOME, FinanceTab.entries.first())
    }

    @Test
    fun emptyHomeStateShowsZeroEtbAndNoPendingSms() {
        val emptyState = DashboardUiState()
        assertEquals("ETB", emptyState.currencyCode)
        assertEquals(0.0, emptyState.totalBalance, 0.0)
        assertEquals(0.0, emptyState.incomeThisMonth, 0.0)
        assertEquals(0.0, emptyState.expensesThisMonth, 0.0)
        assertTrue(emptyState.recentTransactions.isEmpty())
        assertEquals(0, emptyState.pendingSmsCount)
    }
}
