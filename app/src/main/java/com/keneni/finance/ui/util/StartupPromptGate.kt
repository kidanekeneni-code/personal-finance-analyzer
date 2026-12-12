package com.keneni.finance.ui.util

/**
 * Pure gating rules for startup onboarding and one-time permission prompts.
 *
 * Guarantees that neither onboarding nor permission dialogs ever flash while
 * DataStore preferences are still loading, and that already-granted or
 * previously-prompted permissions are never auto-shown again on relaunch.
 */
object StartupPromptGate {

    fun shouldShowOnboarding(
        isPreferencesLoaded: Boolean,
        hasCompletedOnboarding: Boolean
    ): Boolean = isPreferencesLoaded && !hasCompletedOnboarding

    fun shouldShowSmsPermissionDialog(
        isPreferencesLoaded: Boolean,
        hasSmsPermission: Boolean,
        hasPromptedSmsPermissions: Boolean
    ): Boolean = isPreferencesLoaded && !hasSmsPermission && !hasPromptedSmsPermissions

    fun shouldShowNotificationPermissionDialog(
        isPreferencesLoaded: Boolean,
        hasNotificationPermission: Boolean,
        hasPromptedNotificationPermission: Boolean
    ): Boolean = isPreferencesLoaded && !hasNotificationPermission && !hasPromptedNotificationPermission
}
