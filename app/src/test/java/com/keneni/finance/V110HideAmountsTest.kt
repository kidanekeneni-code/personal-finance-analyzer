package com.keneni.finance

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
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
import java.time.ZoneId

/**
 * v1.1.1 unit tests verifying per-card eye visibility independence:
 * 1) Masked format returns "•••• ETB" with zero real digits or +/- signs.
 * 2) Total card and each My accounts card toggle independently (hiding total does not hide accounts; hiding one account does not hide total or other accounts).
 * 3) All other surfaces (ranking, Activity, Statistics, reviews, details formatting) always render unmasked amounts.
 * 4) UserPreferencesRepository persists Total + per-account visibility separately across reopen, ignores legacy global hide_amounts, and resets cleanly via showAllBalances().
 * 5) Settings balance-visibility & per-card eye accessibility labels exist cleanly across EN / AM / Wellega OM.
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

        // Default formatting never masks (used by Activity, Leaderboard, Statistics, and Details)
        assertEquals("ETB 1,234.56", FinanceFormatters.formatMoney(1234.56, "ETB"))
        assertEquals("+ETB 1,500.00", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = true))
        assertEquals("-ETB 1,500.00", FinanceFormatters.formatSignedMoney(1500.0, "ETB", isPositive = false))
    }

    @Test
    fun totalCardBreakdown_masksNumericBalancesWhenTotalHidden_andShowsRealWhenShown() {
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

        val visible = AccountBalanceCalculator.formatBreakdownText(
            latestBalances = balances,
            unbackedAccounts = emptyList(),
            hasManualEntries = false,
            currencyCode = "ETB",
            hideAmounts = false
        )
        assertTrue(visible.contains("4,215.5"))
        assertTrue(visible.contains("19,800"))
    }

    @Test
    fun dashboardState_hidingTotalDoesNotHideAnyAccountCard() {
        val state = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            isTotalBalanceHidden = true,
            hiddenAccountIds = emptySet()
        )

        assertTrue(state.isTotalBalanceHidden)
        SmsBankSender.entries.forEach { sender ->
            assertFalse("Account ${sender.name} must remain visible when only Total is hidden", state.isAccountHidden(sender))
        }
    }

    @Test
    fun dashboardState_hidingOneAccountDoesNotHideTotalOrOtherAccounts() {
        val state = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            isTotalBalanceHidden = false,
            hiddenAccountIds = setOf(UserPreferences.accountVisibilityKey(SmsBankSender.TELEBIRR))
        )

        assertFalse("Total balance must stay visible when Telebirr is hidden", state.isTotalBalanceHidden)
        assertTrue(state.isAccountHidden(SmsBankSender.TELEBIRR))
        assertFalse(state.isAccountHidden(SmsBankSender.CBE))
        assertFalse(state.isAccountHidden(SmsBankSender.AWASH))
        assertFalse(state.isAccountHidden(SmsBankSender.BOA))
    }

    @Test
    fun perCardVisibility_persistsSeparatelyAcrossReopen_ignoresLegacyGlobal_andResetsViaShowAll() = runTest {
        val tempDir = Files.createTempDirectory("per_card_visibility_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val ds1 = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            // Seed legacy global hide_amounts = true from v1.1.0
            ds1.edit { prefs ->
                prefs[booleanPreferencesKey("hide_amounts")] = true
            }

            val repo1 = UserPreferencesRepository(ds1)
            val initial = repo1.userPreferences.first()
            // Legacy global key must be ignored so all cards start visible
            assertFalse(initial.isTotalBalanceHidden)
            assertTrue(initial.hiddenAccountIds.isEmpty())
            assertFalse(initial.hasAnyHiddenBalance)

            // 1) Toggle ONLY Total card hidden
            repo1.toggleTotalBalanceHidden()
            val afterTotalHide = repo1.userPreferences.first()
            assertTrue(afterTotalHide.isTotalBalanceHidden)
            assertFalse(afterTotalHide.isAccountHidden(SmsBankSender.TELEBIRR))
            assertFalse(afterTotalHide.isAccountHidden(SmsBankSender.CBE))
            assertTrue(afterTotalHide.hasAnyHiddenBalance)

            // 2) Toggle Total back visible, then hide ONLY Telebirr
            repo1.toggleTotalBalanceHidden()
            repo1.toggleAccountBalanceHidden(SmsBankSender.TELEBIRR)
            val afterTelebirrHide = repo1.userPreferences.first()
            assertFalse(afterTelebirrHide.isTotalBalanceHidden)
            assertTrue(afterTelebirrHide.isAccountHidden(SmsBankSender.TELEBIRR))
            assertFalse(afterTelebirrHide.isAccountHidden(SmsBankSender.CBE))
            assertFalse(afterTelebirrHide.isAccountHidden(SmsBankSender.AWASH))

            // 3) Hide CBE too and verify persisted state across fresh repository wrapper
            repo1.toggleAccountBalanceHidden(SmsBankSender.CBE)
            val repo2 = UserPreferencesRepository(ds1)
            val reopened = repo2.userPreferences.first()
            assertFalse(reopened.isTotalBalanceHidden)
            assertTrue(reopened.isAccountHidden(SmsBankSender.TELEBIRR))
            assertTrue(reopened.isAccountHidden(SmsBankSender.CBE))
            assertFalse(reopened.isAccountHidden(SmsBankSender.BOA))

            // 4) Toggle Telebirr back shown -> CBE stays hidden
            repo2.toggleAccountBalanceHidden(SmsBankSender.TELEBIRR)
            val afterTelebirrShow = repo2.userPreferences.first()
            assertFalse(afterTelebirrShow.isAccountHidden(SmsBankSender.TELEBIRR))
            assertTrue(afterTelebirrShow.isAccountHidden(SmsBankSender.CBE))

            // 5) Settings "Show all balances" clears Total + every account key
            repo2.toggleTotalBalanceHidden()
            assertTrue(repo2.userPreferences.first().hasAnyHiddenBalance)
            repo2.showAllBalances()
            val afterReset = repo2.userPreferences.first()
            assertFalse(afterReset.isTotalBalanceHidden)
            assertTrue(afterReset.hiddenAccountIds.isEmpty())
            assertFalse(afterReset.hasAnyHiddenBalance)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun otherSurfaces_statisticsAndReviewFormattingNeverMaskAmounts() {
        val date = LocalDate.of(2026, 12, 12)
        val millis = date.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val expenseCat = CategoryEntity(
            id = 1L,
            name = "Food",
            type = TransactionType.EXPENSE,
            iconKey = "restaurant",
            colorHex = 0xFFE53935
        )
        val txs = listOf(
            TransactionWithCategory(
                transaction = TransactionEntity(
                    id = 1L,
                    type = TransactionType.EXPENSE,
                    amount = 450.0,
                    categoryId = 1L,
                    title = "Coffee",
                    note = "Coffee",
                    dateEpochMillis = millis,
                    paymentMethod = "Telebirr",
                    source = TransactionSource.SMS,
                    isApproved = true
                ),
                category = expenseCat
            )
        )
        val stats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTransactions = txs,
            referenceDate = date
        )
        assertEquals(450.0, stats.periodExpense, 0.001)
        assertEquals("ETB 450.00", FinanceFormatters.formatMoney(stats.periodExpense, "ETB"))

        // Localized daily & weekly review summaries default to unmasked amounts across EN/AM/OM
        listOf("en", "am", "om").forEach { lang ->
            val s = LocalizationProvider.get(lang)
            val weekly = s.weeklyReviewSummaryText(
                thisWeekSpent = 3450.75,
                thisWeekReceived = 12000.0,
                currencyCode = "ETB",
                biggestReason = "Coffee",
                percentChange = null
            )
            assertTrue("Weekly review for $lang must show real amount", weekly.contains("3,450.75"))
            assertFalse(weekly.contains("••••"))

            val daily = s.dailyReviewSummaryText(
                selectedDate = date,
                isToday = true,
                daySpent = 0.0,
                dayReceived = 8900.0,
                currencyCode = "ETB",
                biggestReason = null,
                percentChange = null
            )
            assertTrue("Daily review for $lang must show real amount", daily.contains("8,900.00"))
            assertFalse(daily.contains("••••"))
        }
    }

    @Test
    fun localizedStrings_providePerCardAccessibilityAndBalanceVisibilityNoteAcrossEnAmOm() {
        listOf("en", "am", "om").forEach { lang ->
            val s = LocalizationProvider.get(lang)
            assertTrue(s.hideAmountsCd.isNotBlank())
            assertTrue(s.showAmountsCd.isNotBlank())
            assertNotEquals(s.hideAmountsCd, s.showAmountsCd)
            assertTrue(s.settingsBalanceVisibility.isNotBlank())
            assertTrue(s.settingsBalanceVisibilityDesc.isNotBlank())
            assertTrue(s.settingsShowAllBalances.isNotBlank())
            assertTrue(s.settingsAllBalancesShown.isNotBlank())
        }
    }
}
