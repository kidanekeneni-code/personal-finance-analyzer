package com.keneni.finance

import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.ui.navigation.FinanceTab
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.DashboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceUnitTest {
    @Test
    fun defaultCategoriesMatchPhaseOneSpecification() {
        val expectedIncome = listOf("Salary", "Allowance", "Freelance", "Business", "Gifts", "Other")
        val expectedExpense = listOf(
            "Food", "Transport", "Education", "Accommodation",
            "Shopping", "Entertainment", "Health", "Utilities", "Other"
        )
        assertEquals(expectedIncome, DefaultCategories.incomeDefaults.map { it.name })
        assertEquals(expectedExpense, DefaultCategories.expenseDefaults.map { it.name })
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
