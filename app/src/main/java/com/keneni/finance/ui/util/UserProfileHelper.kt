package com.keneni.finance.ui.util

import java.util.Locale

/**
 * Pure helper functions for user profile name, greeting, and avatar initial.
 * Ensures zero fake names and safe initial extraction with Unicode support.
 */
object UserProfileHelper {

    /**
     * Derives a single uppercase initial from the user's name for the avatar circle.
     * Returns null if name is null, empty, or blank, indicating that a neutral
     * person icon should be shown instead of a fake letter.
     */
    fun deriveAvatarInitial(name: String?): String? {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val firstChar = trimmed.firstOrNull { !it.isWhitespace() } ?: return null
        return firstChar.uppercase(Locale.US)
    }

    /**
     * Formats greeting text.
     * With a valid name: "Welcome back, $name"
     * Without a name: "Welcome back" (strictly NO fake name like "Friend").
     */
    fun formatGreeting(name: String?): String = formatGreeting(name, "Welcome back")

    fun formatGreeting(name: String?, welcomeBackLabel: String): String {
        val clean = cleanName(name)
        return if (clean.isNotEmpty()) {
            "$welcomeBackLabel, $clean"
        } else {
            welcomeBackLabel
        }
    }

    /**
     * Sanitizes and trims user name.
     */
    fun cleanName(name: String?): String = name?.trim().orEmpty()
}
