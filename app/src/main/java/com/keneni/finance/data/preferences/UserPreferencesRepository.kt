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
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.PopupTemplate
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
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
    val lastScanScannedCount: Int = 0,
    val lastScanImportedCount: Int = 0,
    val lastScanStatus: String = "",
    val hasCompletedFullInboxScan: Boolean = false,
    val reserveSavingsInRunway: Boolean = true,
    // v1.1.7 App Security (strictly OFF by default for existing & new users)
    val securityMethod: SecurityMethod = SecurityMethod.OFF,
    val securityHashBase64: String = "",
    val securitySaltBase64: String = "",
    val securityTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    val biometricsEnabled: Boolean = false,
    val failedUnlockAttempts: Int = 0,
    val lockoutUntilEpochMillis: Long = 0L,
    val hasDismissedSecurityNote: Boolean = false,
    // v1.1.7 / v1.2.0 New Message Verify Reason Popup (ON by default)
    val verifyPopupEnabled: Boolean = true,
    val verifyPopupMode: VerifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
    val verifyPopupOverlayEnabled: Boolean = true,
    val verifyPopupTemplate: PopupTemplate = PopupTemplate.DEFAULT,
    val hasMigratedPopupDefaultsV120: Boolean = false,
    // v1.2.0 Live SMS Popup Diagnostics
    val lastLiveSmsEpochMillis: Long = 0L,
    val lastLiveSmsSender: String = "",
    val lastLiveSmsClassification: String = "",
    val lastLiveSmsPopupShown: Boolean = false,
    val lastLiveSmsPopupReason: String = ""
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
        val LAST_SCAN_SCANNED_COUNT = intPreferencesKey("last_scan_scanned_count")
        val LAST_SCAN_IMPORTED_COUNT = intPreferencesKey("last_scan_imported_count")
        val LAST_SCAN_STATUS = stringPreferencesKey("last_scan_status")
        val HAS_COMPLETED_FULL_INBOX_SCAN = booleanPreferencesKey("has_completed_full_inbox_scan")
        val RESERVE_SAVINGS_IN_RUNWAY = booleanPreferencesKey("reserve_savings_in_runway")
        val SECURITY_METHOD = stringPreferencesKey("security_method")
        val SECURITY_HASH = stringPreferencesKey("security_hash")
        val SECURITY_SALT = stringPreferencesKey("security_salt")
        val SECURITY_TIMEOUT = stringPreferencesKey("security_timeout")
        val BIOMETRICS_ENABLED = booleanPreferencesKey("biometrics_enabled")
        val FAILED_UNLOCK_ATTEMPTS = intPreferencesKey("failed_unlock_attempts")
        val LOCKOUT_UNTIL_MILLIS = longPreferencesKey("lockout_until_millis")
        val DISMISSED_SECURITY_NOTE = booleanPreferencesKey("dismissed_security_note")
        val VERIFY_POPUP_ENABLED = booleanPreferencesKey("verify_popup_enabled")
        val VERIFY_POPUP_MODE = stringPreferencesKey("verify_popup_mode")
        val VERIFY_POPUP_OVERLAY_ENABLED = booleanPreferencesKey("verify_popup_overlay_enabled")
        val VERIFY_POPUP_TEMPLATE = stringPreferencesKey("verify_popup_template")
        val HAS_MIGRATED_POPUP_DEFAULTS_V120 = booleanPreferencesKey("has_migrated_popup_defaults_v120")
        val LAST_LIVE_SMS_EPOCH_MILLIS = longPreferencesKey("last_live_sms_epoch_millis")
        val LAST_LIVE_SMS_SENDER = stringPreferencesKey("last_live_sms_sender")
        val LAST_LIVE_SMS_CLASSIFICATION = stringPreferencesKey("last_live_sms_classification")
        val LAST_LIVE_SMS_POPUP_SHOWN = booleanPreferencesKey("last_live_sms_popup_shown")
        val LAST_LIVE_SMS_POPUP_REASON = stringPreferencesKey("last_live_sms_popup_reason")
    }

    val userPreferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val rawBalances = prefs[Keys.DETECTED_BALANCES]
        val normalizedHiddenAccounts = (prefs[Keys.HIDDEN_ACCOUNT_IDS] ?: emptySet())
            .map { UserPreferences.normalizeAccountKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        val parsedMethod = prefs[Keys.SECURITY_METHOD]
            ?.let { raw -> SecurityMethod.entries.firstOrNull { it.name == raw } }
            ?: SecurityMethod.OFF
        val parsedHash = prefs[Keys.SECURITY_HASH] ?: ""
        val parsedSalt = prefs[Keys.SECURITY_SALT] ?: ""
        val effectiveMethod = if (parsedMethod != SecurityMethod.OFF && (parsedHash.isBlank() || parsedSalt.isBlank())) {
            SecurityMethod.OFF
        } else {
            parsedMethod
        }
        val parsedTimeout = prefs[Keys.SECURITY_TIMEOUT]
            ?.let { raw -> LockTimeout.entries.firstOrNull { it.name == raw } }
            ?: LockTimeout.IMMEDIATELY
        val parsedPopupMode = prefs[Keys.VERIFY_POPUP_MODE]
            ?.let { raw -> VerifyPopupMode.entries.firstOrNull { it.name == raw } }
            ?: VerifyPopupMode.EVERY_TRANSACTION
        val parsedPopupTemplate = PopupTemplate.fromStorageKey(prefs[Keys.VERIFY_POPUP_TEMPLATE])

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
            lastScanScannedCount = prefs[Keys.LAST_SCAN_SCANNED_COUNT] ?: 0,
            lastScanImportedCount = prefs[Keys.LAST_SCAN_IMPORTED_COUNT] ?: 0,
            lastScanStatus = prefs[Keys.LAST_SCAN_STATUS] ?: "",
            hasCompletedFullInboxScan = prefs[Keys.HAS_COMPLETED_FULL_INBOX_SCAN] ?: false,
            reserveSavingsInRunway = prefs[Keys.RESERVE_SAVINGS_IN_RUNWAY] ?: true,
            securityMethod = effectiveMethod,
            securityHashBase64 = parsedHash,
            securitySaltBase64 = parsedSalt,
            securityTimeout = parsedTimeout,
            biometricsEnabled = (prefs[Keys.BIOMETRICS_ENABLED] ?: false) && effectiveMethod != SecurityMethod.OFF,
            failedUnlockAttempts = prefs[Keys.FAILED_UNLOCK_ATTEMPTS] ?: 0,
            lockoutUntilEpochMillis = prefs[Keys.LOCKOUT_UNTIL_MILLIS] ?: 0L,
            hasDismissedSecurityNote = prefs[Keys.DISMISSED_SECURITY_NOTE] ?: false,
            verifyPopupEnabled = prefs[Keys.VERIFY_POPUP_ENABLED] ?: true,
            verifyPopupMode = parsedPopupMode,
            verifyPopupOverlayEnabled = prefs[Keys.VERIFY_POPUP_OVERLAY_ENABLED] ?: true,
            verifyPopupTemplate = parsedPopupTemplate,
            hasMigratedPopupDefaultsV120 = prefs[Keys.HAS_MIGRATED_POPUP_DEFAULTS_V120] ?: false,
            lastLiveSmsEpochMillis = prefs[Keys.LAST_LIVE_SMS_EPOCH_MILLIS] ?: 0L,
            lastLiveSmsSender = prefs[Keys.LAST_LIVE_SMS_SENDER] ?: "",
            lastLiveSmsClassification = prefs[Keys.LAST_LIVE_SMS_CLASSIFICATION] ?: "",
            lastLiveSmsPopupShown = prefs[Keys.LAST_LIVE_SMS_POPUP_SHOWN] ?: false,
            lastLiveSmsPopupReason = prefs[Keys.LAST_LIVE_SMS_POPUP_REASON] ?: ""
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

    suspend fun setLastScanSummary(
        timestampMillis: Long,
        providerSummary: String,
        scannedCount: Int = 0,
        importedCount: Int = 0,
        status: String = "",
        markFullScanCompleted: Boolean = false
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_EPOCH_MILLIS] = timestampMillis
            prefs[Keys.LAST_SCAN_PROVIDER_SUMMARY] = providerSummary
            prefs[Keys.LAST_SCAN_SCANNED_COUNT] = scannedCount
            prefs[Keys.LAST_SCAN_IMPORTED_COUNT] = importedCount
            if (status.isNotBlank()) {
                prefs[Keys.LAST_SCAN_STATUS] = status
            }
            if (markFullScanCompleted) {
                prefs[Keys.HAS_COMPLETED_FULL_INBOX_SCAN] = true
            }
        }
    }

    suspend fun recordLastScanDiagnosticsOnly(
        scannedCount: Int,
        importedCount: Int,
        status: String
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_SCANNED_COUNT] = scannedCount
            prefs[Keys.LAST_SCAN_IMPORTED_COUNT] = importedCount
            prefs[Keys.LAST_SCAN_STATUS] = status
        }
    }

    suspend fun clearFullInboxScanFlag() {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_FULL_INBOX_SCAN] = false
        }
    }

    suspend fun setReserveSavingsInRunway(reserve: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.RESERVE_SAVINGS_IN_RUNWAY] = reserve
        }
    }

    suspend fun saveAppLockSecret(
        method: SecurityMethod,
        hashBase64: String,
        saltBase64: String,
        biometricsEnabled: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.SECURITY_METHOD] = method.name
            prefs[Keys.SECURITY_HASH] = hashBase64
            prefs[Keys.SECURITY_SALT] = saltBase64
            prefs[Keys.BIOMETRICS_ENABLED] = biometricsEnabled && method != SecurityMethod.OFF
            prefs[Keys.FAILED_UNLOCK_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MILLIS] = 0L
            prefs[Keys.DISMISSED_SECURITY_NOTE] = true
        }
    }

    suspend fun clearAppLockSecurity() {
        dataStore.edit { prefs ->
            prefs[Keys.SECURITY_METHOD] = SecurityMethod.OFF.name
            prefs.remove(Keys.SECURITY_HASH)
            prefs.remove(Keys.SECURITY_SALT)
            prefs[Keys.BIOMETRICS_ENABLED] = false
            prefs[Keys.FAILED_UNLOCK_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MILLIS] = 0L
        }
    }

    suspend fun setSecurityTimeout(timeout: LockTimeout) {
        dataStore.edit { prefs ->
            prefs[Keys.SECURITY_TIMEOUT] = timeout.name
        }
    }

    suspend fun setBiometricsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BIOMETRICS_ENABLED] = enabled
        }
    }

    suspend fun recordUnlockFailure(attempts: Int, lockoutUntilMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.FAILED_UNLOCK_ATTEMPTS] = attempts
            prefs[Keys.LOCKOUT_UNTIL_MILLIS] = lockoutUntilMillis
        }
    }

    suspend fun resetUnlockFailures() {
        dataStore.edit { prefs ->
            prefs[Keys.FAILED_UNLOCK_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MILLIS] = 0L
        }
    }

    suspend fun dismissSecurityNote() {
        dataStore.edit { prefs ->
            prefs[Keys.DISMISSED_SECURITY_NOTE] = true
        }
    }

    suspend fun setVerifyPopupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.VERIFY_POPUP_ENABLED] = enabled
        }
    }

    suspend fun setVerifyPopupMode(mode: VerifyPopupMode) {
        dataStore.edit { prefs ->
            prefs[Keys.VERIFY_POPUP_MODE] = mode.name
        }
    }

    suspend fun setVerifyPopupOverlayEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.VERIFY_POPUP_OVERLAY_ENABLED] = enabled
        }
    }

    suspend fun setVerifyPopupTemplate(template: PopupTemplate) {
        dataStore.edit { prefs ->
            prefs[Keys.VERIFY_POPUP_TEMPLATE] = template.storageKey
        }
    }

    /**
     * One-time v1.2.0 migration so existing installs upgraded from older UNSURE_ONLY /
     * overlayEnabled=false defaults switch to immediate every-transaction popups.
     * Users can still turn it off afterwards and the migration will not run again.
     */
    suspend fun ensureV120PopupDefaults() {
        dataStore.edit { prefs ->
            if (prefs[Keys.HAS_MIGRATED_POPUP_DEFAULTS_V120] == true) return@edit
            prefs[Keys.VERIFY_POPUP_ENABLED] = true
            prefs[Keys.VERIFY_POPUP_MODE] = VerifyPopupMode.EVERY_TRANSACTION.name
            prefs[Keys.VERIFY_POPUP_OVERLAY_ENABLED] = true
            prefs[Keys.HAS_MIGRATED_POPUP_DEFAULTS_V120] = true
        }
    }

    suspend fun recordLiveSmsDiagnostic(
        timestampMillis: Long,
        sender: String,
        classification: String,
        popupShown: Boolean,
        reason: String
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_LIVE_SMS_EPOCH_MILLIS] = timestampMillis
            prefs[Keys.LAST_LIVE_SMS_SENDER] = sender.trim().take(64)
            prefs[Keys.LAST_LIVE_SMS_CLASSIFICATION] = classification.take(64)
            prefs[Keys.LAST_LIVE_SMS_POPUP_SHOWN] = popupShown
            prefs[Keys.LAST_LIVE_SMS_POPUP_REASON] = reason.take(160)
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
