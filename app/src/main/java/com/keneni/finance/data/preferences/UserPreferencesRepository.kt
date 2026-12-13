package com.keneni.finance.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.financeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "finance_user_preferences"
)

data class UserPreferences(
    val currencyCode: String = DEFAULT_CURRENCY,
    val isDarkTheme: Boolean = true,
    val smsDetectionEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val hasPromptedSmsPermissions: Boolean = false,
    val detectedBalances: List<DetectedAccountBalance> = emptyList(),
    val userName: String = "",
    val hasCompletedNamePrompt: Boolean = false,
    val languageCode: String = "en",
    val hasChosenLanguage: Boolean = false,
    val hasCompletedHowToUseGuide: Boolean = false,
    val hideAmounts: Boolean = false
) {
    companion object {
        const val DEFAULT_CURRENCY = "ETB"
    }
}

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val label: String
)

object SupportedCurrencies {
    val options: List<CurrencyOption> = listOf(
        CurrencyOption("ETB", "ETB", "Ethiopian Birr"),
        CurrencyOption("USD", "$", "US Dollar"),
        CurrencyOption("EUR", "€", "Euro"),
        CurrencyOption("GBP", "£", "British Pound"),
        CurrencyOption("KES", "KES", "Kenyan Shilling")
    )

    fun symbolFor(code: String): String =
        options.firstOrNull { it.code == code }?.symbol ?: code
}

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.financeDataStore)

    private object Keys {
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val SMS_DETECTION_ENABLED = booleanPreferencesKey("sms_detection_enabled")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val HAS_PROMPTED_SMS_PERMISSIONS = booleanPreferencesKey("has_prompted_sms_permissions")
        val DETECTED_BALANCES = stringPreferencesKey("detected_account_balances")
        val USER_NAME = stringPreferencesKey("user_name")
        val HAS_COMPLETED_NAME_PROMPT = booleanPreferencesKey("has_completed_name_prompt")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val HAS_CHOSEN_LANGUAGE = booleanPreferencesKey("has_chosen_language")
        val HAS_COMPLETED_HOW_TO_USE = booleanPreferencesKey("has_completed_how_to_use")
        val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
    }

    val userPreferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val rawBalances = prefs[Keys.DETECTED_BALANCES]
        UserPreferences(
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: UserPreferences.DEFAULT_CURRENCY,
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            smsDetectionEnabled = prefs[Keys.SMS_DETECTION_ENABLED] ?: false,
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            hasPromptedSmsPermissions = prefs[Keys.HAS_PROMPTED_SMS_PERMISSIONS] ?: false,
            detectedBalances = deserializeBalances(rawBalances),
            userName = prefs[Keys.USER_NAME] ?: "",
            hasCompletedNamePrompt = prefs[Keys.HAS_COMPLETED_NAME_PROMPT] ?: false,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            hasChosenLanguage = prefs[Keys.HAS_CHOSEN_LANGUAGE] ?: false,
            hasCompletedHowToUseGuide = prefs[Keys.HAS_COMPLETED_HOW_TO_USE] ?: false,
            hideAmounts = prefs[Keys.HIDE_AMOUNTS] ?: false
        )
    }

    suspend fun setCurrencyCode(code: String) {
        dataStore.edit { prefs ->
            prefs[Keys.CURRENCY_CODE] = code
        }
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.IS_DARK_THEME] = isDark
        }
    }

    suspend fun setSmsDetectionEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SMS_DETECTION_ENABLED] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun setHasPromptedSmsPermissions(prompted: Boolean = true) {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_PROMPTED_SMS_PERMISSIONS] = prompted
        }
    }

    suspend fun setDetectedBalances(balances: List<DetectedAccountBalance>) {
        dataStore.edit { prefs ->
            prefs[Keys.DETECTED_BALANCES] = serializeBalances(balances)
        }
    }

    suspend fun setUserName(name: String) {
        val trimmed = name.trim()
        dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = trimmed
            prefs[Keys.HAS_COMPLETED_NAME_PROMPT] = true
        }
    }

    suspend fun skipNamePrompt() {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_NAME_PROMPT] = true
        }
    }

    suspend fun clearUserName() {
        dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = ""
            prefs[Keys.HAS_COMPLETED_NAME_PROMPT] = true
        }
    }

    suspend fun setLanguageCode(code: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = code
            prefs[Keys.HAS_CHOSEN_LANGUAGE] = true
        }
    }

    suspend fun setHowToUseGuideCompleted(completed: Boolean = true) {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_HOW_TO_USE] = completed
        }
    }

    suspend fun setHideAmounts(hide: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HIDE_AMOUNTS] = hide
        }
    }

    suspend fun restoreSettings(
        smsDetectionEnabled: Boolean,
        currencyCode: String,
        isDarkTheme: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.SMS_DETECTION_ENABLED] = smsDetectionEnabled
            prefs[Keys.CURRENCY_CODE] = currencyCode
            prefs[Keys.IS_DARK_THEME] = isDarkTheme
        }
    }

    companion object {
        fun serializeBalances(balances: List<DetectedAccountBalance>): String {
            return balances.joinToString(";;") { item ->
                val safeSnippet = item.snippet.replace(";;", " ").replace("|", " ")
                val safeReason = item.reason.replace(";;", " ").replace("|", " ")
                "${item.sender.name}|${item.balance}|${item.dateEpochMillis}|$safeSnippet|$safeReason"
            }
        }

        fun deserializeBalances(raw: String?): List<DetectedAccountBalance> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(";;").mapNotNull { entry ->
                val parts = entry.split("|")
                if (parts.size >= 3) {
                    val sender = runCatching { SmsBankSender.valueOf(parts[0]) }.getOrNull()
                    val balance = parts[1].toDoubleOrNull()
                    val date = parts[2].toLongOrNull()
                    val snippet = if (parts.size >= 4) parts[3] else ""
                    val reason = if (parts.size >= 5) parts[4] else ""
                    if (sender != null && balance != null && date != null) {
                        DetectedAccountBalance(sender, balance, date, snippet, reason)
                    } else null
                } else null
            }
        }
    }
}
