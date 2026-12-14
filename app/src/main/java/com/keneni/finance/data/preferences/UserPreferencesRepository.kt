package com.keneni.finance.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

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
    val isTotalBalanceHidden: Boolean = false,
    val hiddenAccountIds: Set<String> = emptySet(),
    val lastHandledVersionCode: Int = 0,
    val lastScanEpochMillis: Long = 0L,
    val lastScanProviderSummary: String = "",
    val reserveSavingsInRunway: Boolean = true
) {
    fun isAccountHidden(sender: SmsBankSender, simProfileId: Long = 1L): Boolean =
        accountVisibilityKey(sender, simProfileId) in hiddenAccountIds

    fun isAccountHidden(accountKey: String, simProfileId: Long = 1L): Boolean =
        accountVisibilityKey(accountKey, simProfileId) in hiddenAccountIds ||
            normalizeAccountKey(accountKey) in hiddenAccountIds

    val hasAnyHiddenBalance: Boolean
        get() = isTotalBalanceHidden || hiddenAccountIds.isNotEmpty()

    companion object {
        const val DEFAULT_CURRENCY = "ETB"

        fun accountVisibilityKey(sender: SmsBankSender, simProfileId: Long = 1L): String =
            if (simProfileId == 1L) sender.name else "SIM_${simProfileId}_${sender.name}"

        fun accountVisibilityKey(accountKey: String, simProfileId: Long = 1L): String {
            val normalized = normalizeAccountKey(accountKey)
            return if (simProfileId == 1L) normalized else "SIM_${simProfileId}_$normalized"
        }

        fun normalizeAccountKey(accountKey: String): String =
            accountKey.trim().uppercase(Locale.US)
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
        val TOTAL_BALANCE_HIDDEN = booleanPreferencesKey("total_balance_hidden")
        val HIDDEN_ACCOUNT_IDS = stringSetPreferencesKey("hidden_account_ids")
        val LEGACY_HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val LAST_HANDLED_VERSION_CODE = intPreferencesKey("last_handled_version_code")
        val LAST_SCAN_EPOCH_MILLIS = longPreferencesKey("last_scan_epoch_millis")
        val LAST_SCAN_PROVIDER_SUMMARY = stringPreferencesKey("last_scan_provider_summary")
        val RESERVE_SAVINGS_IN_RUNWAY = booleanPreferencesKey("reserve_savings_in_runway")
    }

    val userPreferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val rawBalances = prefs[Keys.DETECTED_BALANCES]
        val normalizedHiddenAccounts = (prefs[Keys.HIDDEN_ACCOUNT_IDS] ?: emptySet())
            .map { UserPreferences.normalizeAccountKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()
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
            // Legacy global hide_amounts is intentionally ignored so all cards default to shown unless explicitly toggled per card.
            isTotalBalanceHidden = prefs[Keys.TOTAL_BALANCE_HIDDEN] ?: false,
            hiddenAccountIds = normalizedHiddenAccounts,
            lastHandledVersionCode = prefs[Keys.LAST_HANDLED_VERSION_CODE] ?: 0,
            lastScanEpochMillis = prefs[Keys.LAST_SCAN_EPOCH_MILLIS] ?: 0L,
            lastScanProviderSummary = prefs[Keys.LAST_SCAN_PROVIDER_SUMMARY] ?: "",
            reserveSavingsInRunway = prefs[Keys.RESERVE_SAVINGS_IN_RUNWAY] ?: true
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

    suspend fun setTotalBalanceHidden(hidden: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.TOTAL_BALANCE_HIDDEN] = hidden
            prefs.remove(Keys.LEGACY_HIDE_AMOUNTS)
        }
    }

    suspend fun toggleTotalBalanceHidden() {
        dataStore.edit { prefs ->
            val current = prefs[Keys.TOTAL_BALANCE_HIDDEN] ?: false
            prefs[Keys.TOTAL_BALANCE_HIDDEN] = !current
            prefs.remove(Keys.LEGACY_HIDE_AMOUNTS)
        }
    }

    suspend fun setAccountBalanceHidden(sender: SmsBankSender, hidden: Boolean, simProfileId: Long = 1L) {
        setAccountBalanceHidden(UserPreferences.accountVisibilityKey(sender, simProfileId), hidden)
    }

    suspend fun setAccountBalanceHidden(accountKey: String, hidden: Boolean) {
        val normalized = UserPreferences.normalizeAccountKey(accountKey)
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val current = (prefs[Keys.HIDDEN_ACCOUNT_IDS] ?: emptySet())
                .map { UserPreferences.normalizeAccountKey(it) }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (hidden) {
                current.add(normalized)
            } else {
                current.remove(normalized)
            }
            prefs[Keys.HIDDEN_ACCOUNT_IDS] = current
            prefs.remove(Keys.LEGACY_HIDE_AMOUNTS)
        }
    }

    suspend fun toggleAccountBalanceHidden(sender: SmsBankSender, simProfileId: Long = 1L) {
        toggleAccountBalanceHidden(UserPreferences.accountVisibilityKey(sender, simProfileId))
    }

    suspend fun toggleAccountBalanceHidden(accountKey: String) {
        val normalized = UserPreferences.normalizeAccountKey(accountKey)
        if (normalized.isEmpty()) return
        dataStore.edit { prefs ->
            val current = (prefs[Keys.HIDDEN_ACCOUNT_IDS] ?: emptySet())
                .map { UserPreferences.normalizeAccountKey(it) }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (!current.add(normalized)) {
                current.remove(normalized)
            }
            prefs[Keys.HIDDEN_ACCOUNT_IDS] = current
            prefs.remove(Keys.LEGACY_HIDE_AMOUNTS)
        }
    }

    suspend fun showAllBalances() {
        dataStore.edit { prefs ->
            prefs[Keys.TOTAL_BALANCE_HIDDEN] = false
            prefs[Keys.HIDDEN_ACCOUNT_IDS] = emptySet()
            prefs.remove(Keys.LEGACY_HIDE_AMOUNTS)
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

    suspend fun setLastHandledVersionCode(versionCode: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_HANDLED_VERSION_CODE] = versionCode
        }
    }

    suspend fun setLastScanSummary(timestampMillis: Long, providerSummary: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_EPOCH_MILLIS] = timestampMillis
            prefs[Keys.LAST_SCAN_PROVIDER_SUMMARY] = providerSummary
        }
    }

    suspend fun setReserveSavingsInRunway(reserve: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.RESERVE_SAVINGS_IN_RUNWAY] = reserve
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
