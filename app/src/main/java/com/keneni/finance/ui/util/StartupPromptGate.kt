package com.keneni.finance.ui.util

/**
 * Pure gating rules for startup onboarding and one-time prompts.
 * Order: Language -> Name -> Guide -> SMS permission dialog.
 */
object StartupPromptGate {

    fun shouldShowOnboarding(
        isPreferencesLoaded: Boolean,
        hasCompletedOnboarding: Boolean
    ): Boolean = isPreferencesLoaded && !hasCompletedOnboarding

    fun shouldShowLanguagePrompt(
        isPreferencesLoaded: Boolean,
        hasChosenLanguage: Boolean
    ): Boolean = isPreferencesLoaded && !hasChosenLanguage

    fun shouldShowNamePrompt(
        isPreferencesLoaded: Boolean,
        hasChosenLanguage: Boolean = true,
        hasCompletedNamePrompt: Boolean,
        userName: String
    ): Boolean = isPreferencesLoaded && hasChosenLanguage && !hasCompletedNamePrompt && userName.isBlank()

    fun shouldShowHowToUseGuide(
        isPreferencesLoaded: Boolean,
        hasChosenLanguage: Boolean = true,
        hasCompletedNamePrompt: Boolean,
        hasCompletedHowToUseGuide: Boolean,
        userName: String
    ): Boolean = isPreferencesLoaded && hasChosenLanguage && (hasCompletedNamePrompt || userName.isNotBlank()) && !hasCompletedHowToUseGuide

    fun shouldShowSmsPermissionDialog(
        isPreferencesLoaded: Boolean,
        hasSmsPermission: Boolean,
        hasPromptedSmsPermissions: Boolean,
        hasChosenLanguage: Boolean = true,
        hasCompletedNamePrompt: Boolean = true,
        hasCompletedHowToUseGuide: Boolean = true,
        userName: String = ""
    ): Boolean = isPreferencesLoaded &&
        hasChosenLanguage &&
        (hasCompletedNamePrompt || userName.isNotBlank()) &&
        hasCompletedHowToUseGuide &&
        !hasSmsPermission &&
        !hasPromptedSmsPermissions

    fun shouldShowNotificationPermissionDialog(
        isPreferencesLoaded: Boolean,
        hasNotificationPermission: Boolean,
        hasPromptedNotificationPermission: Boolean
    ): Boolean = isPreferencesLoaded && !hasNotificationPermission && !hasPromptedNotificationPermission
}
