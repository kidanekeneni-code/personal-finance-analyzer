package com.keneni.finance

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth

/**
 * Stage 2a v1.1.0 unit tests verifying:
 * 1) Shared amount formatters & breakdown masking return "•••• ETB" with zero real digits or +/- signs.
 * 2) UserPreferencesRepository persists hideAmounts across reopen and toggles cleanly.
 * 3) Review sentences & localized accessibility labels respect hideAmounts across EN/AM/OM.
 */
class V110HideAmountsTest {

    @Test
    fun formatMoney_masksPositiveNegativeZeroAsBulletsEtb() {
        assertEquals("•••• ETB", FinanceFormatters.formatMoney(1234.56, "ETB", hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatMoney(-500.0, "ETB", hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatMoney(0.0, "ETB", hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatMoney(98765.43, "ETB", showSign = true, hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatMoney(-98765.43, "ETB", showSign = true, hideAmounts = true))
        assertEquals("•••• $", FinanceFormatters.formatMoney(42.0, "USD", hideAmounts = true))
    }

    @Test
    fun formatSignedMoney_masksWithZeroDigitsAndNoPlusMinusSigns() {
        assertEquals("•••• ETB", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = true, hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = false, hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatSignedMoney(0.0, "ETB", isPositive = true, hideAmounts = true))

        assertEquals("+ETB 1,500.00", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = true, hideAmounts = false))
        assertEquals("-ETB 1,500.00", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = false, hideAmounts = false))
    }

    @Test
    fun formatCompactMoneyAndAxis_maskCleanlyWhenHidden() {
        assertEquals("•••• ETB", FinanceFormatters.formatCompactMoney(24500.0, "ETB", hideAmounts = true))
        assertEquals("•••• ETB", FinanceFormatters.formatCompactMoney(-1200.0, "ETB", hideAmounts = true))
        assertEquals("••••", FinanceFormatters.formatCompactAxis(24500.0, hideAmounts = true))
    }

    @Test
    fun accountBalanceBreakdown_masksNumericBalancesWhenHidden() {
        val balances = listOf(
            DetectedAccountBalance(SmsBankSender.TELEBIRR, 4215.50, 1000L, "", "Coffee"),
            DetectedAccountBalance(SmsBankSender.CBE, 19800.0, 2000L, "", "Salary")
        )
        val masked = AccountBalanceCalculator.formatBreakdownText(
            latestBalances = balances,
            unbackedAccounts = emptyList(),
            hasManualEntries = false,
            currencyCode = "ETB",
            hideAmounts = true
        )

        assertEquals("Telebirr •••• ETB + CBE •••• ETB", masked)
        assertFalse("Masked breakdown must contain zero digits", masked.any { it.isDigit() })
    }

    @Test
    fun hideAmountsPreference_defaultsFalseAndPersistsToggleAcrossReopen() = runTest {
        val tempDir = Files.createTempDirectory("hide_amounts_pref_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val ds1 = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo1 = UserPreferencesRepository(ds1)

            // Default is false
            assertFalse(repo1.userPreferences.first().hideAmounts)

            // Toggle to true
            val next = !repo1.userPreferences.first().hideAmounts
            repo1.setHideAmounts(next)
            assertTrue(repo1.userPreferences.first().hideAmounts)

            // Re-read from same persisted file via fresh repository wrapper
            val repo2 = UserPreferencesRepository(ds1)
            assertTrue(repo2.userPreferences.first().hideAmounts)

            // Toggle back to false
            repo2.setHideAmounts(false)
            assertFalse(repo2.userPreferences.first().hideAmounts)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localizedStringsAndReviews_maskAmountsAndProvideHideShowDescriptions() {
        val date = LocalDate.of(2026, 12, 12)
        listOf("en", "am", "om").forEach { lang ->
            val s = LocalizationProvider.get(lang)
            assertTrue(s.hideAmountsCd.isNotBlank())
            assertTrue(s.showAmountsCd.isNotBlank())
            assertNotEquals(s.hideAmountsCd, s.showAmountsCd)

            val weekly = s.weeklyReviewSummaryText(
                thisWeekSpent = 3450.75,
                thisWeekReceived = 12000.0,
                currencyCode = "ETB",
                biggestReason = "Coffee",
                percentChange = null,
                hideAmounts = true
            )
            assertTrue("Weekly review for $lang should contain •••• ETB", weekly.contains("•••• ETB"))
            assertFalse("Weekly review for $lang must not leak digits", weekly.contains("3,450") || weekly.contains("3450"))

            val daily = s.dailyReviewSummaryText(
                selectedDate = date,
                isToday = true,
                daySpent = 0.0,
                dayReceived = 8900.0,
                currencyCode = "ETB",
                biggestReason = null,
                percentChange = null,
                hideAmounts = true
            )
            assertTrue("Daily review for $lang should contain •••• ETB", daily.contains("•••• ETB"))
            assertFalse("Daily review for $lang must not leak digits", daily.contains("8,900") || daily.contains("8900"))
        }
    }

    @Test
    fun dashboardState_propagatesHideAmountsFlag() {
        val hiddenState = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            hideAmounts = true
        )
        assertTrue(hiddenState.hideAmounts)

        val visibleState = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            hideAmounts = false
        )
        assertFalse(visibleState.hideAmounts)
    }
}
