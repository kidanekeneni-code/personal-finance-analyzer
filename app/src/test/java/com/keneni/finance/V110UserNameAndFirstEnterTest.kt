package com.keneni.finance

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.UserProfileHelper
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.SettingsUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.YearMonth

/**
 * Comprehensive v1.1.0 test suite:
 * 1. Saving a name persists it in DataStore.
 * 2. Editing / changing the name updates it immediately.
 * 3. Skip records completion with no name and does not re-ask.
 * 4. First-enter decision logic (show when no saved name & not skipped; never show when saved or skipped; never flash while loading).
 * 5. Avatar initial derivation (normal name, lowercase, leading whitespace, empty/blank/null fallback).
 * 6. Greeting text with and without a name (strictly NO fake name like "Friend").
 * 7. Clean SMS permission dialog gating: prevented from showing before/behind name screen.
 */
class V110UserNameAndFirstEnterTest {

    // ---------------- 1. DataStore Persistence & Editing ----------------

    @Test
    fun savingNamePersistsInDataStore() = runTest {
        val tempDir = Files.createTempDirectory("name_save_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            val initial = repo.userPreferences.first()
            assertEquals("", initial.userName)
            assertFalse(initial.hasCompletedNamePrompt)

            // Save name "Amerti"
            repo.setUserName("Amerti")

            val updated = repo.userPreferences.first()
            assertEquals("Amerti", updated.userName)
            assertTrue(updated.hasCompletedNamePrompt)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun editingOrChangingNameUpdatesItImmediately() = runTest {
        val tempDir = Files.createTempDirectory("name_edit_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            // Step 1: Initial save
            repo.setUserName("Amerti")
            assertEquals("Amerti", repo.userPreferences.first().userName)

            // Step 2: Edit/change to "Kenenisa"
            repo.setUserName("Kenenisa")
            val edited = repo.userPreferences.first()
            assertEquals("Kenenisa", edited.userName)
            assertTrue(edited.hasCompletedNamePrompt)

            // Step 3: Trim check ("  Abebe  " -> "Abebe")
            repo.setUserName("  Abebe  ")
            assertEquals("Abebe", repo.userPreferences.first().userName)

            // Step 4: Clear name back to empty (e.g. from Settings clear button)
            repo.clearUserName()
            val cleared = repo.userPreferences.first()
            assertEquals("", cleared.userName)
            assertTrue(cleared.hasCompletedNamePrompt)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun skipRecordsCompletionWithNoNameAndDoesNotReAsk() = runTest {
        val tempDir = Files.createTempDirectory("name_skip_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            val initial = repo.userPreferences.first()
            assertFalse(initial.hasCompletedNamePrompt)
            assertEquals("", initial.userName)

            // User taps Skip
            repo.skipNamePrompt()

            val afterSkip = repo.userPreferences.first()
            assertEquals("", afterSkip.userName)
            assertTrue(afterSkip.hasCompletedNamePrompt)

            // Gate logic confirms it will not be asked again
            assertFalse(
                StartupPromptGate.shouldShowNamePrompt(
                    isPreferencesLoaded = true,
                    hasCompletedNamePrompt = afterSkip.hasCompletedNamePrompt,
                    userName = afterSkip.userName
                )
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // ---------------- 2. First-Enter Decision Logic ----------------

    @Test
    fun firstEnterDecisionLogic_showWhenNoSavedNameAndNotCompleted() {
        // Fresh install / first launch: prefs loaded, no name, not completed -> MUST SHOW
        assertTrue(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasCompletedNamePrompt = false,
                userName = ""
            )
        )
        // Blank whitespace name also shows
        assertTrue(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasCompletedNamePrompt = false,
                userName = "   "
            )
        )
    }

    @Test
    fun firstEnterDecisionLogic_doNotShowWhenNameSavedOrSkipped() {
        // Name saved -> DO NOT SHOW
        assertFalse(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasCompletedNamePrompt = true,
                userName = "Amerti"
            )
        )

        // Skipped with empty name -> DO NOT SHOW
        assertFalse(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasCompletedNamePrompt = true,
                userName = ""
            )
        )

        // Name present even if completion flag was somehow false -> DO NOT SHOW
        assertFalse(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = true,
                hasCompletedNamePrompt = false,
                userName = "Amerti"
            )
        )
    }

    @Test
    fun firstEnterDecisionLogic_neverFlashesWhileLoading() {
        // While DataStore is loading, NEVER flash name prompt
        assertFalse(
            StartupPromptGate.shouldShowNamePrompt(
                isPreferencesLoaded = false,
                hasCompletedNamePrompt = false,
                userName = ""
            )
        )
    }

    @Test
    fun smsPermissionDialogGatedBehindNamePromptCompletion() {
        // While name prompt has NOT been completed/skipped, SMS dialog must NOT show
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasCompletedNamePrompt = false
            )
        )

        // Once name prompt is completed/skipped, fresh SMS dialog is allowed to show
        assertTrue(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false,
                hasCompletedNamePrompt = true
            )
        )
    }

    // ---------------- 3. Avatar Initial Derivation ----------------

    @Test
    fun avatarInitialDerivation_normalName_returnsUppercaseFirstChar() {
        assertEquals("A", UserProfileHelper.deriveAvatarInitial("Amerti"))
        assertEquals("K", UserProfileHelper.deriveAvatarInitial("Keneni"))
        assertEquals("S", UserProfileHelper.deriveAvatarInitial("Sara"))
    }

    @Test
    fun avatarInitialDerivation_lowercaseName_returnsUppercase() {
        assertEquals("A", UserProfileHelper.deriveAvatarInitial("amerti"))
        assertEquals("K", UserProfileHelper.deriveAvatarInitial("kebede"))
        assertEquals("B", UserProfileHelper.deriveAvatarInitial("biruk"))
    }

    @Test
    fun avatarInitialDerivation_leadingSpaces_handlesSafely() {
        assertEquals("A", UserProfileHelper.deriveAvatarInitial("  Amerti"))
        assertEquals("S", UserProfileHelper.deriveAvatarInitial("   sara  "))
        assertEquals("T", UserProfileHelper.deriveAvatarInitial("\t\nTadesse"))
    }

    @Test
    fun avatarInitialDerivation_emptyAndNullFallback_returnsNullForNeutralIcon() {
        assertNull(UserProfileHelper.deriveAvatarInitial(null))
        assertNull(UserProfileHelper.deriveAvatarInitial(""))
        assertNull(UserProfileHelper.deriveAvatarInitial("   "))
        assertNull(UserProfileHelper.deriveAvatarInitial("\t\n"))
    }

    // ---------------- 4. Greeting Text Logic ----------------

    @Test
    fun greetingText_withValidName_includesNameWithoutFakeTokens() {
        val greeting = UserProfileHelper.formatGreeting("Amerti")
        assertEquals("Welcome back, Amerti", greeting)

        val trimmedGreeting = UserProfileHelper.formatGreeting("  Sara  ")
        assertEquals("Welcome back, Sara", trimmedGreeting)
    }

    @Test
    fun greetingText_withoutName_showsWelcomeBackWithZeroFakeName() {
        val nullGreeting = UserProfileHelper.formatGreeting(null)
        assertEquals("Welcome back", nullGreeting)
        assertFalse(nullGreeting.contains("Friend"))
        assertFalse(nullGreeting.contains("Keneni"))
        assertFalse(nullGreeting.contains("User"))

        val emptyGreeting = UserProfileHelper.formatGreeting("")
        assertEquals("Welcome back", emptyGreeting)
        assertFalse(emptyGreeting.contains("Friend"))

        val blankGreeting = UserProfileHelper.formatGreeting("   ")
        assertEquals("Welcome back", blankGreeting)
        assertFalse(blankGreeting.contains("Friend"))
    }

    // ---------------- 5. Dashboard State Integration ----------------

    @Test
    fun dashboardViewModel_propagatesUserNameAndNamePromptFlag() {
        val stateWithUser = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            userName = "Amerti",
            hasCompletedNamePrompt = true
        )
        assertEquals("Amerti", stateWithUser.userName)
        assertTrue(stateWithUser.hasCompletedNamePrompt)
        assertTrue(stateWithUser.isPreferencesLoaded)

        val stateWithoutUser = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            userName = "",
            hasCompletedNamePrompt = true
        )
        assertEquals("", stateWithoutUser.userName)
        assertTrue(stateWithoutUser.hasCompletedNamePrompt)
    }
}
