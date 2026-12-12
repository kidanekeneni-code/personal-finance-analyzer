package com.keneni.finance

import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.SettingsUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class StartupPromptGateTest {

    @Test
    fun smsPermissionDialog_whenGranted_neverShows() {
        // Already granted -> never show, even if persisted flag was somehow still false
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = true,
                hasPromptedSmsPermissions = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = true,
                hasPromptedSmsPermissions = true
            )
        )
    }

    @Test
    fun smsPermissionDialog_whenAskedAndDenied_neverAutoShows() {
        // User previously tapped Not now or denied -> never auto-show on relaunch
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = true
            )
        )
    }

    @Test
    fun smsPermissionDialog_whenFreshInstallNotAskedNotGranted_showsOnce() {
        // Fresh install, prefs loaded, permission not granted, not yet prompted -> show once
        assertTrue(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false
            )
        )
    }

    @Test
    fun loadingState_neverShowsSmsDialogOrOnboardingOrNotificationDialog() {
        // While DataStore is loading, NEVER flash any dialog or onboarding regardless of flags
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = false,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowOnboarding(
                isPreferencesLoaded = false,
                hasCompletedOnboarding = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowNotificationPermissionDialog(
                isPreferencesLoaded = false,
                hasNotificationPermission = false,
                hasPromptedNotificationPermission = false
            )
        )
    }

    @Test
    fun onboardingGate_respectsLoadedAndCompletedFlags() {
        assertTrue(
            StartupPromptGate.shouldShowOnboarding(
                isPreferencesLoaded = true,
                hasCompletedOnboarding = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowOnboarding(
                isPreferencesLoaded = true,
                hasCompletedOnboarding = true
            )
        )
    }

    @Test
    fun notificationPermissionGate_respectsGrantedAskedAndFreshStates() {
        assertFalse(
            StartupPromptGate.shouldShowNotificationPermissionDialog(
                isPreferencesLoaded = true,
                hasNotificationPermission = true,
                hasPromptedNotificationPermission = false
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowNotificationPermissionDialog(
                isPreferencesLoaded = true,
                hasNotificationPermission = false,
                hasPromptedNotificationPermission = true
            )
        )
        assertTrue(
            StartupPromptGate.shouldShowNotificationPermissionDialog(
                isPreferencesLoaded = true,
                hasNotificationPermission = false,
                hasPromptedNotificationPermission = false
            )
        )
    }

    @Test
    fun defaultUiStates_startUnloadedAndPreventPrematureFlash() {
        val defaultSettings = SettingsUiState()
        val defaultDashboard = DashboardUiState()

        assertFalse(defaultSettings.isPreferencesLoaded)
        assertFalse(defaultDashboard.isPreferencesLoaded)

        assertFalse(
            StartupPromptGate.shouldShowOnboarding(
                isPreferencesLoaded = defaultSettings.isPreferencesLoaded,
                hasCompletedOnboarding = defaultSettings.hasCompletedOnboarding
            )
        )
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = defaultDashboard.isPreferencesLoaded,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = defaultDashboard.hasPromptedSmsPermissions
            )
        )

        val computed = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = emptyList(),
            pendingCount = 0,
            hasPromptedSmsPermissions = true
        )
        assertTrue(computed.isPreferencesLoaded)
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = computed.isPreferencesLoaded,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = computed.hasPromptedSmsPermissions
            )
        )
    }
}
