package com.keneni.finance.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.financeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "finance_user_preferences"
)

data class UserPreferences(
    val currencyCode: String = DEFAULT_CURRENCY,
    val isDarkTheme: Boolean = true,
    val smsDetectionEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false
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
    }

    val userPreferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: UserPreferences.DEFAULT_CURRENCY,
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            smsDetectionEnabled = prefs[Keys.SMS_DETECTION_ENABLED] ?: false,
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false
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
}
