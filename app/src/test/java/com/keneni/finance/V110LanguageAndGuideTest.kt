package com.keneni.finance

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.ui.util.ActivityDirectionFilter
import com.keneni.finance.ui.util.ActivitySortOption
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailySortMode
import com.keneni.finance.ui.util.HomeTransactionsMode
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.StartupPromptGate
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
import java.time.YearMonth

/**
 * Stage 1 v1.1.0 test suite for Language selection (en / am / om Wellega dialect),
 * How-to-Use guide gating, DataStore flags, and DashboardViewModel state propagation.
 */
class V110LanguageAndGuideTest {

    // ---------------- 1. DataStore Language & Guide Flags ----------------

    @Test
    fun preferencesDefaults_languageEnAndFlagsFalse() = runTest {
        val tempDir = Files.createTempDirectory("lang_defaults_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            val initial = repo.userPreferences.first()
            assertEquals("en", initial.languageCode)
            assertFalse(initial.hasChosenLanguage)
            assertFalse(initial.hasCompletedHowToUseGuide)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun setLanguageCode_persistsLanguageAndMarksHasChosenLanguage() = runTest {
        val tempDir = Files.createTempDirectory("lang_set_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            repo.setLanguageCode("am")
            val afterAm = repo.userPreferences.first()
            assertEquals("am", afterAm.languageCode)
            assertTrue(afterAm.hasChosenLanguage)

            repo.setLanguageCode("om")
            val afterOm = repo.userPreferences.first()
            assertEquals("om", afterOm.languageCode)
            assertTrue(afterOm.hasChosenLanguage)

            repo.setLanguageCode("en")
            val afterEn = repo.userPreferences.first()
            assertEquals("en", afterEn.languageCode)
            assertTrue(afterEn.hasChosenLanguage)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun setHowToUseGuideCompleted_persistsCompletionFlag() = runTest {
        val tempDir = Files.createTempDirectory("guide_flag_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            assertFalse(repo.userPreferences.first().hasCompletedHowToUseGuide)

            repo.setHowToUseGuideCompleted(true)
            assertTrue(repo.userPreferences.first().hasCompletedHowToUseGuide)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // ---------------- 2. First-Enter Startup Gate Order ----------------

    @Test
    fun languageGate_respectsLoadedAndChosenFlags() {
        assertFalse(
            StartupPromptGate.shouldShowLanguagePrompt(
                isPreferencesLoaded = false,
                hasChosenLanguage = false
            )
        )
        assertTrue(
            StartupPromptGate.shouldShowLanguagePrompt(
                isPreferencesLoaded = true,
                hasChosenLanguage = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowLanguagePrompt(
                isPreferencesLoaded = true,
                hasChosenLanguage = true
            )
        )
    }

    @Test
    fun firstEnterChain_followsLanguageThenNameThenGuideThenSms() {
        // Step 1: Language unset -> Name, Guide, SMS all gated OFF
        assertTrue(
            StartupPromptGate.shouldShowLanguagePrompt(
                isPreferencesLoaded = true,
                hasChosenLanguage = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasChosenLanguage = false,
                hasCompletedNamePrompt = false,
                userName = ""
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowHowToUseGuide(
                isPreferencesLoaded = true,
                hasChosenLanguage = false,
                hasCompletedNamePrompt = false,
                hasCompletedHowToUseGuide = false,
                userName = ""
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasChosenLanguage = false,
                hasCompletedNamePrompt = false,
                hasCompletedHowToUseGuide = false
            )
        )

        // Step 2: Language chosen, Name unset -> Name shows, Guide & SMS gated OFF
        assertTrue(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = false,
                userName = ""
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowHowToUseGuide(
                isPreferencesLoaded = true,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = false,
                hasCompletedHowToUseGuide = false,
                userName = ""
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = false,
                hasCompletedHowToUseGuide = false
            )
        )

        // Step 3: Language + Name done (or non-blank name on upgrade), Guide unset -> Guide shows, SMS gated OFF
        assertTrue(
            StartupPromptGate.shouldShowHowToUseGuide(
                isPreferencesLoaded = true,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = true,
                hasCompletedHowToUseGuide = false,
                userName = ""
            )
        )
        assertTrue(
            StartupPromptGate.shouldShowHowToUseGuide(
                isPreferencesLoaded = true,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = false,
                hasCompletedHowToUseGuide = false,
                userName = "Amerti"
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = true,
                hasCompletedHowToUseGuide = false
            )
        )

        // Step 4: All 3 completed -> SMS prompt eligible once
        assertFalse(
            StartupPromptGate.shouldShowHowToUseGuide(
                isPreferencesLoaded = true,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = true,
                hasCompletedHowToUseGuide = true,
                userName = "Amerti"
            )
        )
        assertTrue(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasChosenLanguage = true,
                hasCompletedNamePrompt = true,
                hasCompletedHowToUseGuide = true,
                userName = "Amerti"
            )
        )
    }

    // ---------------- 3. LocalizationProvider Content & Helpers ----------------

    @Test
    fun localizationProvider_supportsEnglishAmharicAndWellegaOromoWithCleanFallback() {
        val en = LocalizationProvider.get("en")
        val am = LocalizationProvider.get("am")
        val om = LocalizationProvider.get("om")

        assertEquals(en, LocalizationProvider.get("EN"))
        assertEquals(en, LocalizationProvider.get("fr"))
        assertEquals(en, LocalizationProvider.get(""))
        assertEquals(am, LocalizationProvider.get("AM"))
        assertEquals(om, LocalizationProvider.get("OM"))

        assertNotEquals(en.navHome, am.navHome)
        assertNotEquals(en.navHome, om.navHome)
        assertNotEquals(am.navHome, om.navHome)

        // Amharic uses Ge'ez script
        val hasGeez = am.guideTitle.any { it in '\u1200'..'\u137F' }
        assertTrue("Amharic strings should contain Ge'ez characters", hasGeez)

        // Wellega Afaan Oromoo uses respectful phrasing & clean orthography
        assertEquals("Mana", om.navHome)
        assertEquals("Afaan filadhaa", om.welcomeLangTitle)
        assertEquals("Baga nagaan dhuftan! Maqaan keessan eenyu?", om.welcomeNameTitle)
        assertEquals("Akkaataa PocketNest itti fayyadaman", om.guideTitle)

        // Ensure no corrupted earlier draft tokens remain in Wellega Afaan Oromoo strings
        val allOmFields = listOf(
            om.guideStep1Body, om.guideStep2Body, om.guideStep3Body, om.guideStep4Body, om.guideStep5Body,
            om.welcomeNameSubtitle, om.smsDialogBullets, om.settingsAboutSmsBody, om.settingsPrivacyBody
        ).joinToString(" ")
        assertFalse(allOmFields.contains("Telebirrfi"))
        assertFalse(allOmFields.contains("fayyadamtamu"))
        assertFalse(allOmFields.contains("bironsiin"))
    }

    @Test
    fun localizationProvider_helperMethodsFormatCleanlyAcrossLanguages() {
        val en = LocalizationProvider.get("en")
        val am = LocalizationProvider.get("am")
        val om = LocalizationProvider.get("om")

        assertEquals("English", en.nativeLanguageName("en"))
        assertEquals("አማርኛ", en.nativeLanguageName("am"))
        assertEquals("Afaan Oromoo", en.nativeLanguageName("om"))
        assertEquals("English", am.nativeLanguageName("unknown"))

        assertEquals(en.dailyTransactions, en.homeModeLabel(HomeTransactionsMode.DAILY))
        assertEquals(en.trendingTransactions, en.homeModeLabel(HomeTransactionsMode.TRENDING))
        assertEquals(am.periodWeekly, am.homePeriodLabel(HomeTransactionsPeriod.WEEKLY))
        assertEquals(om.periodMonthly, om.homePeriodLabel(HomeTransactionsPeriod.MONTHLY))

        assertEquals(en.allLabel, en.dailyFilterLabel(DailyFilterType.ALL))
        assertEquals(am.rankedLabel, am.dailySortLabel(DailySortMode.RANKED))
        assertEquals(om.highestAmountLabel, om.activitySortLabel(ActivitySortOption.HIGHEST_AMOUNT))
        assertEquals(en.lowestAmountLabel, en.activitySortLabel(ActivitySortOption.LOWEST_AMOUNT))
        assertEquals(am.filterInLabel, am.activityDirectionLabel(ActivityDirectionFilter.IN))
        assertEquals(om.periodThreeMonths, om.statsPeriodLabel(StatisticsPeriod.THREE_MONTHS))

        assertTrue(am.emptyReasonText(false, HomeTransactionsPeriod.DAILY, false, true, "Today").isNotBlank())
        assertTrue(om.emptyReasonText(true, HomeTransactionsPeriod.MONTHLY, false, false, "This month").isNotBlank())
    }

    // ---------------- 4. Dashboard State Propagation ----------------

    @Test
    fun dashboardViewModel_propagatesLanguageAndGuideFlags() {
        val state = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            userName = "Amerti",
            hasCompletedNamePrompt = true,
            languageCode = "om",
            hasChosenLanguage = true,
            hasCompletedHowToUseGuide = true
        )

        assertEquals("om", state.languageCode)
        assertTrue(state.hasChosenLanguage)
        assertTrue(state.hasCompletedHowToUseGuide)
        assertTrue(state.isPreferencesLoaded)
    }
}
