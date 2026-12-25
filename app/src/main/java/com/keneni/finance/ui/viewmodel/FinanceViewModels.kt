package com.keneni.finance.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.backup.ValidatedBackupData
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.IgnoredSenderEntity
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.RegisteredAccountEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.data.repository.FinanceRepository.CategoryMutationResult
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.SecurityCryptoManager
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.ParsedAccountHistory
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.ReasonPatternLearner
import com.keneni.finance.sms.SimSubscriptionHelper
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsInboxScanner
import com.keneni.finance.sms.SmsPermissionHelper
import com.keneni.finance.sms.SmsTransactionReceiver
import com.keneni.finance.sms.VerifyReasonNotificationHelper
import com.keneni.finance.ui.components.CategorySlice
import com.keneni.finance.ui.components.MonthlyChartPoint
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.ActivityDirectionFilter
import com.keneni.finance.ui.util.ActivityFilterEngine
import com.keneni.finance.ui.util.ActivityFilterResult
import com.keneni.finance.ui.util.ActivityFilterState
import com.keneni.finance.ui.util.ActivitySortOption
import com.keneni.finance.ui.util.CategoryValidationError
import com.keneni.finance.ui.util.DailyReviewSummary
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.ExpenseExtremesSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.HomeDailySummary
import com.keneni.finance.ui.util.IncomeSourceSlice
import com.keneni.finance.ui.util.SpendingReasonSlice
import com.keneni.finance.ui.util.StatisticsAccountScope
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.util.TrendingExpenditureSummary
import com.keneni.finance.ui.util.WeeklyReviewSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean

// ---------------- Shared App Settings & Privacy ----------------

data class SettingsUiState(
    val smsDetectionEnabled: Boolean = false,
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val isDarkTheme: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val isPreferencesLoaded: Boolean = false,
    val userName: String = "",
    val hasCompletedNamePrompt: Boolean = false,
    val languageCode: String = "en",
    val hasChosenLanguage: Boolean = false,
    val hasCompletedHowToUseGuide: Boolean = false,
    val isTotalBalanceHidden: Boolean = false,
    val hiddenAccountIds: Set<String> = emptySet(),
    val simProfiles: List<SimProfileEntity> = emptyList(),
    val simAccountCounts: Map<Long, Int> = emptyMap(),
    val simTransactionCounts: Map<Long, Int> = emptyMap(),
    val ignoredSenders: List<IgnoredSenderEntity> = emptyList(),
    val registeredAccounts: List<RegisteredAccountEntity> = emptyList(),
    val learnedPatterns: List<LearnedReasonPatternEntity> = emptyList(),
    val lastScanEpochMillis: Long = 0L,
    val lastScanProviderSummary: String = "",
    val lastScanScannedCount: Int = 0,
    val lastScanImportedCount: Int = 0,
    val lastScanStatus: String = "",
    val hasCompletedFullInboxScan: Boolean = false,
    val activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    // v1.1.7 App Security & Verify Popup
    val securityMethod: SecurityMethod = SecurityMethod.OFF,
    val securityTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    val biometricsEnabled: Boolean = false,
    val failedUnlockAttempts: Int = 0,
    val lockoutUntilEpochMillis: Long = 0L,
    val hasDismissedSecurityNote: Boolean = false,
    val verifyPopupEnabled: Boolean = true,
    val verifyPopupMode: VerifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
    val verifyPopupOverlayEnabled: Boolean = true,
    val verifyPopupTemplate: com.keneni.finance.security.PopupTemplate = com.keneni.finance.security.PopupTemplate.DEFAULT,
    // v1.2.0 Live SMS Popup Diagnostics
    val lastLiveSmsEpochMillis: Long = 0L,
    val lastLiveSmsSender: String = "",
    val lastLiveSmsClassification: String = "",
    val lastLiveSmsPopupShown: Boolean = false,
    val lastLiveSmsPopupReason: String = ""
) {
    val hasAnyHiddenBalance: Boolean
        get() = isTotalBalanceHidden || hiddenAccountIds.isNotEmpty()
}

class AppSettingsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.userPreferences,
        repository.allSimProfiles,
        repository.allSimAccounts,
        repository.allTransactions,
        combine(
            repository.allIgnoredSenders,
            repository.allRegisteredAccounts,
            repository.allLearnedPatterns,
            repository.activeSimProfileId
        ) { ignored, registered, patterns, activeSimId ->
            SettingsExtraInputs(ignored, registered, patterns, activeSimId)
        }
    ) { prefs, profiles, accounts, txs, extra ->
        val accCounts = accounts.groupingBy { it.simProfileId }.eachCount()
        val txCounts = txs.filter { it.transaction.isApproved }
            .groupingBy { it.transaction.simProfileId }
            .eachCount()
        SettingsUiState(
            smsDetectionEnabled = prefs.smsDetectionEnabled,
            currencyCode = prefs.currencyCode,
            isDarkTheme = prefs.isDarkTheme,
            hasCompletedOnboarding = prefs.hasCompletedOnboarding,
            isPreferencesLoaded = true,
            userName = prefs.userName,
            hasCompletedNamePrompt = prefs.hasCompletedNamePrompt,
            languageCode = prefs.languageCode,
            hasChosenLanguage = prefs.hasChosenLanguage,
            hasCompletedHowToUseGuide = prefs.hasCompletedHowToUseGuide,
            isTotalBalanceHidden = prefs.isTotalBalanceHidden,
            hiddenAccountIds = prefs.hiddenAccountIds,
            simProfiles = profiles,
            simAccountCounts = accCounts,
            simTransactionCounts = txCounts,
            ignoredSenders = extra.ignoredSenders,
            registeredAccounts = extra.registeredAccounts,
            learnedPatterns = extra.learnedPatterns,
            lastScanEpochMillis = prefs.lastScanEpochMillis,
            lastScanProviderSummary = prefs.lastScanProviderSummary,
            lastScanScannedCount = prefs.lastScanScannedCount,
            lastScanImportedCount = prefs.lastScanImportedCount,
            lastScanStatus = prefs.lastScanStatus,
            hasCompletedFullInboxScan = prefs.hasCompletedFullInboxScan,
            activeSimProfileId = extra.activeSimId,
            securityMethod = prefs.securityMethod,
            securityTimeout = prefs.securityTimeout,
            biometricsEnabled = prefs.biometricsEnabled,
            failedUnlockAttempts = prefs.failedUnlockAttempts,
            lockoutUntilEpochMillis = prefs.lockoutUntilEpochMillis,
            hasDismissedSecurityNote = prefs.hasDismissedSecurityNote,
            verifyPopupEnabled = prefs.verifyPopupEnabled,
            verifyPopupMode = prefs.verifyPopupMode,
            verifyPopupOverlayEnabled = prefs.verifyPopupOverlayEnabled,
            verifyPopupTemplate = prefs.verifyPopupTemplate,
            lastLiveSmsEpochMillis = prefs.lastLiveSmsEpochMillis,
            lastLiveSmsSender = prefs.lastLiveSmsSender,
            lastLiveSmsClassification = prefs.lastLiveSmsClassification,
            lastLiveSmsPopupShown = prefs.lastLiveSmsPopupShown,
            lastLiveSmsPopupReason = prefs.lastLiveSmsPopupReason
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(SettingsUiState(isPreferencesLoaded = true))
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SettingsUiState(isPreferencesLoaded = false)
        )

    private data class SettingsExtraInputs(
        val ignoredSenders: List<IgnoredSenderEntity>,
        val registeredAccounts: List<RegisteredAccountEntity>,
        val learnedPatterns: List<LearnedReasonPatternEntity>,
        val activeSimId: Long
    )

    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setUserName(name)
        }
    }

    fun skipNamePrompt() {
        viewModelScope.launch {
            preferencesRepository.skipNamePrompt()
        }
    }

    fun clearUserName() {
        viewModelScope.launch {
            preferencesRepository.clearUserName()
        }
    }

    fun setLanguageCode(code: String) {
        viewModelScope.launch {
            preferencesRepository.setLanguageCode(code)
        }
    }

    fun setHowToUseGuideCompleted(completed: Boolean = true) {
        viewModelScope.launch {
            preferencesRepository.setHowToUseGuideCompleted(completed)
        }
    }

    fun showAllBalances() {
        viewModelScope.launch {
            preferencesRepository.showAllBalances()
        }
    }

    fun setSmsDetectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSmsDetectionEnabled(enabled)
        }
    }

    fun setDarkTheme(isDark: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDarkTheme(isDark)
        }
    }

    fun refreshSimSubscriptions(context: Context) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep Settings resilient if OEM telephony throws
            }
        }
    }

    fun updateSimProfileConfig(profileId: Long, name: String, colorHex: Long, iconKey: String) {
        viewModelScope.launch {
            repository.updateSimProfileConfig(profileId, name, colorHex, iconKey)
        }
    }

    fun setSimProfileHidden(profileId: Long, hidden: Boolean) {
        viewModelScope.launch {
            repository.setSimProfileHidden(profileId, hidden)
        }
    }

    fun setDefaultSimProfile(profileId: Long) {
        viewModelScope.launch {
            repository.setDefaultSimProfile(profileId)
        }
    }

    fun confirmNewSimPrompt(profileId: Long, customName: String?) {
        viewModelScope.launch {
            repository.confirmNewSimPrompt(profileId, customName)
        }
    }

    fun allowIgnoredSenderAgain(senderKey: String) {
        viewModelScope.launch {
            repository.allowIgnoredSenderAgain(senderKey)
        }
    }

    suspend fun rescanInboxMessagesSafely(context: Context): Result<FinanceRepository.InboxImportResult> =
        runCatching {
            rescanInboxMessages(context)
        }

    suspend fun rescanInboxMessages(context: Context): FinanceRepository.InboxImportResult {
        val appContext = context.applicationContext ?: context
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
            }
            val customSpecs = repository.getRegisteredCustomAccountSpecs()
            val readResult = SmsInboxScanner.scanRawInboxMessagesDetailed(
                context = appContext,
                customAccounts = customSpecs,
                sinceEpochMillis = null
            )
            if (!readResult.permissionGranted) {
                preferencesRepository.recordLastScanDiagnosticsOnly(0, 0, "PERMISSION_MISSING")
                return@withContext FinanceRepository.InboxImportResult(
                    importedCount = 0,
                    historyBySim = emptyMap(),
                    scanError = readResult.errorMessage ?: "READ_SMS permission not granted"
                )
            }
            if (!readResult.cursorOpened && readResult.errorMessage != null) {
                preferencesRepository.recordLastScanDiagnosticsOnly(0, 0, "ERROR: ${readResult.errorMessage}")
                return@withContext FinanceRepository.InboxImportResult(
                    importedCount = 0,
                    historyBySim = emptyMap(),
                    scanError = readResult.errorMessage
                )
            }
            val result = repository.scanAndImportInbox(
                messages = readResult.messages,
                isUserTriggered = true,
                isAuthoritativeFullScan = true
            )
            val now = System.currentTimeMillis()
            val summaryText = SmsPermissionHelper.formatProviderCountsSummary(
                foundCountsByProvider = result.foundCountsByProvider,
                importedCountsByProvider = result.importedCountsByProvider
            )
            val status = if (readResult.messages.isEmpty()) "EMPTY_INBOX" else "OK"
            preferencesRepository.setLastScanSummary(
                timestampMillis = now,
                providerSummary = summaryText,
                scannedCount = readResult.messages.size,
                importedCount = result.importedCount,
                status = status,
                markFullScanCompleted = true
            )
            val profiles = repository.allSimProfiles.first()
            result.newlyCreatedCandidates.forEach { cand ->
                val sim = profiles.firstOrNull { it.id == cand.simProfileId }
                if (sim?.isHidden != true) {
                    runCatching {
                        SmsTransactionReceiver.postNewAccountDetectedNotification(appContext, cand, sim)
                    }
                }
            }
            result.copy(parsedMessageCount = readResult.messages.size)
        }
    }

    suspend fun loadRecentInboxMessages(context: Context, limit: Int = 60): List<RawSmsMessage> {
        val appContext = context.applicationContext ?: context
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val customSpecs = repository.getRegisteredCustomAccountSpecs()
                SmsInboxScanner.scanRawInboxMessages(
                    context = appContext,
                    maxMessagesToInspect = limit,
                    customAccounts = customSpecs
                )
            }.getOrDefault(emptyList())
        }
    }

    suspend fun previewManualSmsImport(
        rawSender: String?,
        body: String,
        timestampMillis: Long,
        chosenSimProfileId: Long
    ): FinanceRepository.ManualSmsPreviewResult =
        repository.previewManualSmsImport(
            rawSender = rawSender,
            body = body,
            timestampMillis = timestampMillis,
            chosenSimProfileId = chosenSimProfileId
        )

    suspend fun commitManualSmsImport(
        preview: FinanceRepository.ManualSmsPreviewResult,
        chosenSimProfileId: Long,
        confirmAddNewAccount: Boolean,
        userReasonHint: String? = null,
        applyPatternAlways: Boolean = false
    ): FinanceRepository.ManualSmsCommitResult =
        repository.commitManualSmsImport(
            preview = preview,
            chosenSimProfileId = chosenSimProfileId,
            confirmAddNewAccount = confirmAddNewAccount,
            userReasonHint = userReasonHint,
            applyPatternAlways = applyPatternAlways
        )

    suspend fun deleteSimProfileAndData(simProfileId: Long): Result<FinanceRepository.DeletedSimUndoSnapshot> =
        repository.deleteSimProfileAndData(simProfileId)

    suspend fun moveSimDataAndDelete(
        sourceSimProfileId: Long,
        targetSimProfileId: Long
    ): Result<FinanceRepository.DeletedSimUndoSnapshot> =
        repository.moveSimDataAndDelete(sourceSimProfileId, targetSimProfileId)

    suspend fun restoreDeletedSim(snapshot: FinanceRepository.DeletedSimUndoSnapshot): Result<Unit> =
        repository.restoreDeletedSim(snapshot)

    fun updateLearnedPattern(pattern: LearnedReasonPatternEntity) {
        viewModelScope.launch {
            repository.updateLearnedPattern(pattern)
        }
    }

    fun deleteLearnedPattern(id: Long) {
        viewModelScope.launch {
            repository.deleteLearnedPattern(id)
        }
    }

    suspend fun generateCsvExport(): String = repository.generateCsvExport()

    suspend fun generateJsonBackup(): String {
        val prefs = preferencesRepository.userPreferences.first()
        return repository.generateJsonBackup(
            BackupSettingsSnapshot(
                smsDetectionEnabled = prefs.smsDetectionEnabled,
                currencyCode = prefs.currencyCode,
                isDarkTheme = prefs.isDarkTheme
            )
        )
    }

    fun validateBackupJson(jsonContent: String): Result<ValidatedBackupData> =
        repository.validateJsonBackup(jsonContent)

    suspend fun applyValidatedRestore(validated: ValidatedBackupData): Result<Int> {
        val result = repository.applyValidatedBackup(validated)
        if (result.isSuccess) {
            preferencesRepository.restoreSettings(
                smsDetectionEnabled = validated.settings.smsDetectionEnabled,
                currencyCode = validated.settings.currencyCode,
                isDarkTheme = validated.settings.isDarkTheme
            )
        }
        return result
    }

    // ---------------- v1.1.7 App Security & Verify Popup ----------------

    fun setupAppLock(
        method: SecurityMethod,
        secret: String,
        enableBiometrics: Boolean
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            if (method == SecurityMethod.OFF) {
                preferencesRepository.clearAppLockSecurity()
                AppLockSession.markUnlocked()
                return@launch
            }
            if (SecurityCryptoManager.validateSecretFormat(method, secret) != null) return@launch
            val hashed = SecurityCryptoManager.hashSecret(secret)
            preferencesRepository.saveAppLockSecret(
                method = method,
                hashBase64 = hashed.hashBase64,
                saltBase64 = hashed.saltBase64,
                biometricsEnabled = enableBiometrics
            )
            AppLockSession.markUnlocked()
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            preferencesRepository.clearAppLockSecurity()
            AppLockSession.markUnlocked()
        }
    }

    fun setSecurityTimeout(timeout: LockTimeout) {
        viewModelScope.launch {
            preferencesRepository.setSecurityTimeout(timeout)
        }
    }

    fun setBiometricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricsEnabled(enabled)
        }
    }

    fun dismissSecurityNote() {
        viewModelScope.launch {
            preferencesRepository.dismissSecurityNote()
        }
    }

    suspend fun verifyCurrentSecret(candidate: String): Boolean =
        verifySecretAgainstStored(candidate)

    suspend fun attemptUnlock(candidate: String): Boolean {
        val ok = verifySecretAgainstStored(candidate)
        if (ok) {
            AppLockSession.markUnlocked()
        }
        return ok
    }

    fun unlockWithBiometrics() {
        viewModelScope.launch {
            preferencesRepository.resetUnlockFailures()
            AppLockSession.markUnlocked()
        }
    }

    fun resetAllDataDueToForgotLock() {
        viewModelScope.launch {
            repository.clearAllUserData()
            preferencesRepository.clearAppLockSecurity()
            AppLockSession.markUnlocked()
        }
    }

    private suspend fun verifySecretAgainstStored(
        candidate: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = kotlinx.coroutines.withContext(Dispatchers.Default) {
        val prefs = preferencesRepository.userPreferences.first()
        if (prefs.securityMethod == SecurityMethod.OFF) return@withContext true
        if (SecurityCryptoManager.remainingLockoutSeconds(prefs.lockoutUntilEpochMillis, nowMillis) > 0) {
            return@withContext false
        }
        val matched = SecurityCryptoManager.verifySecret(
            candidate = candidate,
            storedHashBase64 = prefs.securityHashBase64,
            storedSaltBase64 = prefs.securitySaltBase64
        )
        if (matched) {
            preferencesRepository.resetUnlockFailures()
            true
        } else {
            val attempts = prefs.failedUnlockAttempts + 1
            val cooldown = SecurityCryptoManager.computeLockoutDurationMillis(attempts)
            val until = if (cooldown > 0L) nowMillis + cooldown else 0L
            preferencesRepository.recordUnlockFailure(attempts, until)
            false
        }
    }

    fun setVerifyPopupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVerifyPopupEnabled(enabled)
        }
    }

    fun setVerifyPopupMode(mode: VerifyPopupMode) {
        viewModelScope.launch {
            preferencesRepository.setVerifyPopupMode(mode)
        }
    }

    fun setVerifyPopupOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVerifyPopupOverlayEnabled(enabled)
        }
    }

    fun setVerifyPopupTemplate(template: com.keneni.finance.security.PopupTemplate) {
        viewModelScope.launch {
            preferencesRepository.setVerifyPopupTemplate(template)
        }
    }
}

// ---------------- Dashboard ----------------

data class CategoryBudgetProgress(
    val budgetId: Long,
    val category: CategoryEntity,
    val limitAmount: Double,
    val spentAmount: Double
) {
    val remainingAmount: Double get() = limitAmount - spentAmount
    val progressFraction: Float
        get() = if (limitAmount <= 0.0) 0f else (spentAmount / limitAmount).toFloat().coerceIn(0f, 1f)
    val percentageInt: Int
        get() = if (limitAmount <= 0.0) 0 else ((spentAmount / limitAmount) * 100.0).toInt()
    val isOverBudget: Boolean get() = spentAmount > limitAmount
}

data class DashboardUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val totalBalance: Double = 0.0,
    val balanceBreakdownText: String = "",
    val isBalanceFromSms: Boolean = false,
    val accountsWithoutTrueBalance: List<SmsBankSender> = emptyList(),
    val incomeThisMonth: Double = 0.0,
    val expensesThisMonth: Double = 0.0,
    val recentTransactions: List<TransactionWithCategory> = emptyList(),
    val last6MonthsChart: List<MonthlyChartPoint> = emptyList(),
    val overallBudgetLimit: Double = 0.0,
    val overallBudgetSpent: Double = 0.0,
    val topCategoryBudgets: List<CategoryBudgetProgress> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val hasAnyTransactions: Boolean = false,
    val pendingSmsCount: Int = 0,
    val hasPromptedSmsPermissions: Boolean = false,
    val detectedBalances: List<DetectedAccountBalance> = emptyList(),
    val isPreferencesLoaded: Boolean = false,
    val userName: String = "",
    val hasCompletedNamePrompt: Boolean = false,
    val languageCode: String = "en",
    val hasChosenLanguage: Boolean = false,
    val hasCompletedHowToUseGuide: Boolean = false,
    val isTotalBalanceHidden: Boolean = false,
    val hiddenAccountIds: Set<String> = emptySet(),
    val trendingExpenditure: TrendingExpenditureSummary = TrendingExpenditureSummary(),
    val homeDailySummary: HomeDailySummary = HomeDailySummary(),
    val allApprovedTransactions: List<TransactionWithCategory> = emptyList(),
    val activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val activeSimProfile: SimProfileEntity? = null,
    val visibleSimProfiles: List<SimProfileEntity> = emptyList(),
    val allSimProfiles: List<SimProfileEntity> = emptyList(),
    val pendingNewSimPrompt: SimProfileEntity? = null,
    val registeredAccounts: List<RegisteredAccountEntity> = emptyList(),
    val pendingNewAccountCandidate: DetectedAccountCandidateEntity? = null,
    val pendingAccountCandidatesCount: Int = 0,
    val activeSavingsGoalProgress: com.keneni.finance.ui.util.SavingsGoalProgressSummary? = null,
    val moneyRunway: com.keneni.finance.ui.util.MoneyRunwaySummary = com.keneni.finance.ui.util.MoneyRunwaySummary(),
    val dailySpendingLimit: com.keneni.finance.ui.util.DailySpendingLimitSummary = com.keneni.finance.ui.util.DailySpendingLimitSummary(),
    val pendingIncomeSavingsPrompt: TransactionEntity? = null,
    val hasAnySavingsGoals: Boolean = false,
    val pendingSimReinsertionMerge: FinanceRepository.PendingSimReinsertionMerge? = null,
    val allPreservedMoney: List<com.keneni.finance.data.local.entity.PreservedMoneyEntity> = emptyList(),
    val preservationSummary: com.keneni.finance.ui.util.PreservationSummary = com.keneni.finance.ui.util.PreservationSummary(),
    val verifyPopupTemplate: com.keneni.finance.security.PopupTemplate = com.keneni.finance.security.PopupTemplate.DEFAULT
) {
    fun isAccountHidden(sender: SmsBankSender): Boolean =
        UserPreferences.accountVisibilityKey(sender, activeSimProfileId) in hiddenAccountIds

    fun isAccountHidden(account: DetectedAccountBalance): Boolean =
        UserPreferences.accountVisibilityKey(account.canonicalAccountKey, activeSimProfileId) in hiddenAccountIds ||
            UserPreferences.normalizeAccountKey(account.canonicalAccountKey) in hiddenAccountIds
}

class DashboardViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    data class SmsScanUiState(
        val isScanning: Boolean = false,
        val hasCompletedScan: Boolean = false,
        val scannedCount: Int = 0,
        val importedCount: Int = 0,
        val providerSummary: String = "",
        val errorMessage: String? = null,
        val wasFullScan: Boolean = false
    )

    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val _accountHistoryBySim = MutableStateFlow<Map<Long, ParsedAccountHistory>>(emptyMap())
    private val _accountHistory = MutableStateFlow<ParsedAccountHistory?>(null)
    val accountHistory: StateFlow<ParsedAccountHistory?> = _accountHistory
    private val _smsScanState = MutableStateFlow(SmsScanUiState())
    val smsScanState: StateFlow<SmsScanUiState> = _smsScanState
    val activeVerifyReasonQueue: StateFlow<List<VerifyReasonQueueEntity>> =
        repository.activeVerifyReasonQueue.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    private val isIncrementalScanInFlight = AtomicBoolean(false)
    @Volatile
    private var lastIncrementalCheckMillis: Long = 0L
    @Volatile
    private var pendingFullScanRequestContext: Context? = null
    @Volatile
    private var pendingFullScanUserTriggered: Boolean = false

    val uiState: StateFlow<DashboardUiState> = combine(
        combine(
            selectedMonthFlow,
            repository.activeSimProfileId,
            repository.allSimProfiles,
            repository.allSimAccounts,
            repository.allRegisteredAccounts
        ) { month, activeSimId, simProfiles, simAccounts, registeredAccounts ->
            SimScopedInputs(month, activeSimId, simProfiles, simAccounts, registeredAccounts)
        },
        preferencesRepository.userPreferences,
        combine(
            repository.allTransactions,
            repository.allPendingSms,
            repository.pendingAccountCandidates,
            repository.dismissedCandidateIdsInSession
        ) { txs, pendingList, candidates, dismissedIds ->
            TxAndCandidateInputs(txs, pendingList, candidates, dismissedIds)
        },
        combine(
            repository.allBudgets,
            repository.allCategories,
            repository.allSavingsGoals,
            repository.allSavingsContributions,
            combine(
                repository.pendingSimReinsertionMerge,
                repository.allPreservedMoney
            ) { merge, preserved -> merge to preserved }
        ) { budgets, cats, goals, contribs, mergeAndPreserved ->
            BudgetAndSavingsInputs(budgets, cats, goals, contribs, mergeAndPreserved.first, mergeAndPreserved.second)
        },
        _accountHistoryBySim
    ) { simInputs, prefs, txAndCandidates, budgetAndSavings, historyBySim ->
        val (month, activeSimId, simProfiles, simAccounts, registeredAccounts) = simInputs
        val (rawAllTxs, allPendingList, allCandidates, dismissedIds) = txAndCandidates
        val (allBudgets, allCats, allGoals, allContribs, reinsertionMerge, allPreservedMoney) = budgetAndSavings

        val activeSimProfile = simProfiles.firstOrNull { it.id == activeSimId }
            ?: simProfiles.firstOrNull { it.isDefault && !it.isHidden }
            ?: simProfiles.firstOrNull()
        val effectiveSimId = activeSimProfile?.id ?: activeSimId

        val visibleSims = simProfiles.filter { profile ->
            !profile.isHidden && (!profile.isUnknownBucket || hasSimData(profile.id, rawAllTxs, simAccounts, allPendingList))
        }
        val hiddenSimIds = simProfiles.filter { it.isHidden }.map { it.id }.toSet()
        val pendingPromptSim = simProfiles.firstOrNull {
            !it.isUnknownBucket && !it.isDefault && it.needsNamingPrompt
        }

        val registeredByKey = registeredAccounts.associateBy { it.accountKey.uppercase(java.util.Locale.US) }
        val simAccountsForActive = simAccounts.filter { it.simProfileId == effectiveSimId }
        val roomSimBalances = simAccountsForActive.mapNotNull { acc ->
            val effectiveBalDate = acc.explicitBalanceDateMillis.takeIf { it > 0L } ?: acc.dateEpochMillis
            val builtIn = SmsBankSender.entries.firstOrNull {
                it.name.equals(acc.senderName, ignoreCase = true)
            }
            if (builtIn != null) {
                DetectedAccountBalance(
                    sender = builtIn,
                    balance = acc.balance,
                    dateEpochMillis = acc.dateEpochMillis,
                    snippet = acc.snippetMasked,
                    reason = acc.reason,
                    simProfileId = acc.simProfileId,
                    simFingerprintMasked = acc.accountDigitsMasked.ifBlank { null },
                    balanceMessageDateMillis = effectiveBalDate,
                    postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                    postAnchorDelta = acc.postAnchorDelta
                )
            } else {
                val reg = registeredByKey[acc.senderName.uppercase(java.util.Locale.US)]
                val prov = ProviderRegistry.findByKey(acc.senderName)
                if (reg != null || prov != null || acc.senderName.startsWith("CUSTOM_", ignoreCase = true)) {
                    val display = reg?.displayName ?: prov?.shortLabel ?: acc.senderName.removePrefix("CUSTOM_").ifBlank { acc.senderName }
                    DetectedAccountBalance(
                        sender = SmsBankSender.CBE,
                        balance = acc.balance,
                        dateEpochMillis = acc.dateEpochMillis,
                        snippet = acc.snippetMasked,
                        reason = acc.reason,
                        simProfileId = acc.simProfileId,
                        simFingerprintMasked = acc.accountDigitsMasked.ifBlank { null },
                        customAccountKey = reg?.accountKey ?: prov?.accountKey ?: acc.senderName,
                        customDisplayName = display,
                        customIconKey = reg?.iconKey ?: prov?.iconKey ?: "bank",
                        customColorHex = reg?.colorHex ?: prov?.colorHex ?: 0xFF0EA5E9L,
                        balanceMessageDateMillis = effectiveBalDate,
                        postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                        postAnchorDelta = acc.postAnchorDelta
                    )
                } else {
                    null
                }
            }
        }

        val activeHistory = historyBySim[effectiveSimId]
        _accountHistory.value = activeHistory

        val legacyFallbackBalances = if (
            simAccounts.isEmpty() &&
            effectiveSimId == SimProfileEntity.MAIN_SIM_ID
        ) {
            prefs.detectedBalances
        } else {
            emptyList()
        }

        val smsMovements = activeHistory?.recentMovements?.values?.flatten().orEmpty() +
            activeHistory?.customRecentMovements?.values?.flatten().orEmpty()
        val roomKeys = roomSimBalances.map { it.canonicalAccountKey.uppercase(java.util.Locale.US) }.toSet()
        val historyLatest = activeHistory?.latestBalances.orEmpty().filter { hist ->
            hist.canonicalAccountKey.uppercase(java.util.Locale.US) !in roomKeys
        }
        val simPendingCount = allPendingList.count { it.simProfileId == effectiveSimId }

        val eligibleCandidates = allCandidates.filter { cand ->
            cand.status == DetectedAccountCandidateEntity.STATUS_PENDING &&
                cand.id !in dismissedIds &&
                cand.simProfileId !in hiddenSimIds
        }
        val activeCandidate = eligibleCandidates.firstOrNull { it.simProfileId == effectiveSimId }
            ?: eligibleCandidates.firstOrNull()

        val effectiveBalances = if (roomSimBalances.isNotEmpty()) roomSimBalances else legacyFallbackBalances
        val simGoals = allGoals.filter { it.simProfileId == effectiveSimId }
        val activeGoal = simGoals
            .sortedWith(compareBy<SavingsGoalEntity> { it.completedAt != null }.thenBy { it.isPaused }.thenByDescending { it.updatedAt })
            .firstOrNull { it.completedAt == null }
        val activeGoalProgress = activeGoal?.let { g ->
            com.keneni.finance.ui.util.SavingsAndRunwayCalculator.computeGoalProgress(
                goal = g,
                contributions = allContribs.filter { it.goalId == g.id }
            )
        }
        val simApprovedTxs = rawAllTxs.filter { it.transaction.isApproved && it.transaction.simProfileId == effectiveSimId }
        val preservedTotalForSim = com.keneni.finance.ui.util.PreservationCalculator.totalPreservedAmount(
            allPreservations = allPreservedMoney,
            simProfileId = effectiveSimId,
            accountKey = null
        )
        val effectiveTotalForPreservation = effectiveBalances
            .filter { it.balance.isFinite() && it.balance >= 0.0 }
            .sumOf { it.balance }
        val preservationSummary = com.keneni.finance.ui.util.PreservationCalculator.summarize(
            totalBalance = effectiveTotalForPreservation,
            hasValidBalance = effectiveBalances.isNotEmpty(),
            allPreservations = allPreservedMoney,
            simProfileId = effectiveSimId,
            simApprovedTransactions = simApprovedTxs,
            simBalances = effectiveBalances,
            accountKey = null
        )
        val moneyRunway = com.keneni.finance.ui.util.SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = simApprovedTxs,
            simBalances = effectiveBalances,
            activeGoals = simGoals,
            reserveSavingsInRunway = prefs.reserveSavingsInRunway,
            preservedAmount = preservedTotalForSim
        )
        val dailySpendingLimit = com.keneni.finance.ui.util.SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = simApprovedTxs,
            simBalances = effectiveBalances,
            activeGoal = activeGoal,
            allSimGoals = simGoals,
            reserveSavingsInRunway = prefs.reserveSavingsInRunway,
            preservedAmount = preservedTotalForSim
        )
        val ownedAccountLabels = effectiveBalances
            .map { ProviderRegistry.findByKey(it.canonicalAccountKey)?.shortLabel ?: it.accountDisplayName }
            .toSet()
        val pendingIncomePrompt = simApprovedTxs
            .map { it.transaction }
            .sortedByDescending { it.dateEpochMillis }
            .firstOrNull { tx ->
                com.keneni.finance.ui.util.SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(
                    tx = tx,
                    allApprovedForSim = simApprovedTxs,
                    ownedAccountShortLabels = ownedAccountLabels,
                    activeGoal = activeGoal,
                    simProfile = activeSimProfile
                )
            }

        computeDashboard(
            month = month,
            currencyCode = prefs.currencyCode,
            rawAllTxs = rawAllTxs,
            pendingCount = simPendingCount,
            allBudgets = allBudgets,
            allCats = allCats,
            hasPromptedSmsPermissions = prefs.hasPromptedSmsPermissions,
            detectedBalances = effectiveBalances,
            smsMovements = smsMovements,
            historyLatestBalances = historyLatest,
            userName = prefs.userName,
            hasCompletedNamePrompt = prefs.hasCompletedNamePrompt,
            languageCode = prefs.languageCode,
            hasChosenLanguage = prefs.hasChosenLanguage,
            hasCompletedHowToUseGuide = prefs.hasCompletedHowToUseGuide,
            isTotalBalanceHidden = prefs.isTotalBalanceHidden,
            hiddenAccountIds = prefs.hiddenAccountIds,
            activeSimProfileId = effectiveSimId,
            activeSimProfile = activeSimProfile,
            visibleSimProfiles = visibleSims,
            allSimProfiles = simProfiles,
            pendingNewSimPrompt = pendingPromptSim,
            registeredAccounts = registeredAccounts,
            pendingNewAccountCandidate = activeCandidate,
            pendingAccountCandidatesCount = eligibleCandidates.size
        ).copy(
            activeSavingsGoalProgress = activeGoalProgress,
            moneyRunway = moneyRunway,
            dailySpendingLimit = dailySpendingLimit,
            pendingIncomeSavingsPrompt = pendingIncomePrompt,
            hasAnySavingsGoals = simGoals.isNotEmpty(),
            pendingSimReinsertionMerge = reinsertionMerge,
            allPreservedMoney = allPreservedMoney,
            preservationSummary = preservationSummary,
            verifyPopupTemplate = prefs.verifyPopupTemplate
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(DashboardUiState(isPreferencesLoaded = true))
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DashboardUiState(isPreferencesLoaded = false)
        )

    private data class BudgetAndSavingsInputs(
        val budgets: List<BudgetEntity>,
        val categories: List<CategoryEntity>,
        val goals: List<SavingsGoalEntity>,
        val contributions: List<com.keneni.finance.data.local.entity.SavingsContributionEntity>,
        val reinsertionMerge: FinanceRepository.PendingSimReinsertionMerge?,
        val preservedMoney: List<com.keneni.finance.data.local.entity.PreservedMoneyEntity>
    )

    private fun hasSimData(
        simId: Long,
        txs: List<TransactionWithCategory>,
        accounts: List<SimAccountEntity>,
        pending: List<PendingSmsEntity>
    ): Boolean = accounts.any { it.simProfileId == simId } ||
        txs.any { it.transaction.simProfileId == simId } ||
        pending.any { it.simProfileId == simId }

    private data class SimScopedInputs(
        val month: YearMonth,
        val activeSimId: Long,
        val simProfiles: List<SimProfileEntity>,
        val simAccounts: List<SimAccountEntity>,
        val registeredAccounts: List<RegisteredAccountEntity>
    )

    private data class TxAndCandidateInputs(
        val txs: List<TransactionWithCategory>,
        val pending: List<PendingSmsEntity>,
        val candidates: List<DetectedAccountCandidateEntity>,
        val dismissedIds: Set<Long>
    )

    fun selectSimProfile(profileId: Long) {
        repository.setActiveSimProfile(profileId)
    }

    fun confirmNewSimPrompt(profileId: Long, customName: String?) {
        viewModelScope.launch {
            repository.confirmNewSimPrompt(profileId, customName)
        }
    }

    fun refreshSimSubscriptions(context: Context) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep Home safe if OEM subscription query throws
            }
        }
    }

    fun toggleTotalBalanceHidden() {
        viewModelScope.launch {
            runCatching { preferencesRepository.toggleTotalBalanceHidden() }
        }
    }

    fun toggleAccountBalanceHidden(sender: SmsBankSender) {
        toggleAccountBalanceHidden(sender.name)
    }

    fun toggleAccountBalanceHidden(accountKey: String) {
        val currentSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            runCatching {
                preferencesRepository.toggleAccountBalanceHidden(
                    UserPreferences.accountVisibilityKey(accountKey, currentSimId)
                )
            }
        }
    }

    fun dismissSmsPermissionPrompt() {
        viewModelScope.launch {
            runCatching { preferencesRepository.setHasPromptedSmsPermissions(true) }
        }
    }

    fun onSmsPermissionRevoked() {
        viewModelScope.launch {
            runCatching { preferencesRepository.clearFullInboxScanFlag() }
        }
    }

    fun onSmsPermissionGranted(context: Context, enableLiveDetection: Boolean = SmsPermissionHelper.hasReceiveSmsPermission(context)) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            try {
                preferencesRepository.setHasPromptedSmsPermissions(true)
                if (enableLiveDetection || SmsPermissionHelper.hasReadSmsPermission(appContext)) {
                    preferencesRepository.setSmsDetectionEnabled(true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Continue safely even if DataStore write hits a transient failure
            }
            scanInboxInternal(
                appContext = appContext,
                forceFullScan = true,
                force = true,
                isUserTriggered = true
            )
        }
    }

    fun rescanFullInboxFromHome(context: Context) {
        val appContext = context.applicationContext ?: context
        scanInboxInternal(
            appContext = appContext,
            forceFullScan = true,
            force = true,
            isUserTriggered = true
        )
    }

    /**
     * Routine inbox refresh used on Home enter/resume:
     * - If the app has not yet completed a full scan since permission was granted, automatically
     *   performs a FULL inbox scan instead of skipping pre-watermark messages.
     * - Otherwise queries incrementally (`lastScan - 5min`) and never drops a queued grant-triggered
     *   full scan if both callbacks happen in the same lifecycle transition.
     */
    fun refreshIncrementalOnEnter(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext ?: context
        scanInboxInternal(
            appContext = appContext,
            forceFullScan = false,
            force = force,
            isUserTriggered = false
        )
    }

    private fun scanInboxInternal(
        appContext: Context,
        forceFullScan: Boolean,
        force: Boolean,
        isUserTriggered: Boolean
    ) {
        if (!SmsPermissionHelper.hasReadSmsPermission(appContext)) {
            _smsScanState.update { it.copy(isScanning = false) }
            return
        }
        val now = System.currentTimeMillis()
        if (!forceFullScan && !force && (now - lastIncrementalCheckMillis) < INCREMENTAL_COOLDOWN_MILLIS) return
        if (!isIncrementalScanInFlight.compareAndSet(false, true)) {
            if (forceFullScan) {
                pendingFullScanRequestContext = appContext
                pendingFullScanUserTriggered = pendingFullScanUserTriggered || isUserTriggered
            }
            return
        }
        lastIncrementalCheckMillis = now
        if (forceFullScan || isUserTriggered) {
            _smsScanState.update { it.copy(isScanning = true, errorMessage = null) }
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prefs = preferencesRepository.userPreferences.first()
                runCatching {
                    val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                    val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                    if (activeSubs.isNotEmpty() || hasPhoneState) {
                        repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                    }
                }
                val doFullScan = forceFullScan || !prefs.hasCompletedFullInboxScan || prefs.lastScanEpochMillis <= 0L
                if (doFullScan && !_smsScanState.value.isScanning) {
                    _smsScanState.update { it.copy(isScanning = true, errorMessage = null) }
                }
                val sinceCutoff = if (doFullScan) {
                    null
                } else {
                    SmsInboxScanner.computeIncrementalCutoffMillis(prefs.lastScanEpochMillis)
                }
                val customSpecs = repository.getRegisteredCustomAccountSpecs()
                val readResult = SmsInboxScanner.scanRawInboxMessagesDetailed(
                    context = appContext,
                    customAccounts = customSpecs,
                    sinceEpochMillis = sinceCutoff
                )
                if (!readResult.permissionGranted) {
                    _smsScanState.update {
                        it.copy(
                            isScanning = false,
                            hasCompletedScan = true,
                            errorMessage = readResult.errorMessage
                        )
                    }
                    return@launch
                }
                if (!readResult.cursorOpened && readResult.errorMessage != null) {
                    runCatching {
                        preferencesRepository.recordLastScanDiagnosticsOnly(
                            scannedCount = 0,
                            importedCount = 0,
                            status = "ERROR: ${readResult.errorMessage}"
                        )
                    }
                    _smsScanState.value = SmsScanUiState(
                        isScanning = false,
                        hasCompletedScan = true,
                        scannedCount = 0,
                        importedCount = 0,
                        errorMessage = readResult.errorMessage,
                        wasFullScan = doFullScan
                    )
                    return@launch
                }

                val scanTimestamp = System.currentTimeMillis()
                lastIncrementalCheckMillis = scanTimestamp
                val rawMessages = readResult.messages

                if (rawMessages.isNotEmpty()) {
                    val result = repository.scanAndImportInbox(
                        messages = rawMessages,
                        isUserTriggered = isUserTriggered || doFullScan,
                        isAuthoritativeFullScan = doFullScan
                    )
                    if (result.historyBySim.isNotEmpty()) {
                        _accountHistoryBySim.update { existing ->
                            if (doFullScan) result.historyBySim else existing + result.historyBySim
                        }
                        val activeId = repository.activeSimProfileId.value
                        _accountHistory.value = _accountHistoryBySim.value[activeId]
                        val mainBalances = result.historyBySim[SimProfileEntity.MAIN_SIM_ID]?.latestBalances.orEmpty()
                        if (mainBalances.isNotEmpty()) {
                            runCatching { preferencesRepository.setDetectedBalances(mainBalances) }
                        }
                    }
                    val summary = SmsPermissionHelper.formatProviderCountsSummary(
                        foundCountsByProvider = result.foundCountsByProvider,
                        importedCountsByProvider = result.importedCountsByProvider
                    ).ifBlank { if (doFullScan) "" else prefs.lastScanProviderSummary }
                    runCatching {
                        preferencesRepository.setLastScanSummary(
                            timestampMillis = scanTimestamp,
                            providerSummary = summary,
                            scannedCount = rawMessages.size,
                            importedCount = result.importedCount,
                            status = "OK",
                            markFullScanCompleted = doFullScan
                        )
                    }
                    _smsScanState.value = SmsScanUiState(
                        isScanning = false,
                        hasCompletedScan = true,
                        scannedCount = rawMessages.size,
                        importedCount = result.importedCount,
                        providerSummary = summary,
                        errorMessage = null,
                        wasFullScan = doFullScan
                    )
                } else {
                    val status = if (doFullScan) "EMPTY_INBOX" else "NO_NEW_MESSAGES"
                    val summary = if (doFullScan) "" else prefs.lastScanProviderSummary
                    runCatching {
                        preferencesRepository.setLastScanSummary(
                            timestampMillis = scanTimestamp,
                            providerSummary = summary,
                            scannedCount = 0,
                            importedCount = 0,
                            status = status,
                            markFullScanCompleted = doFullScan
                        )
                    }
                    _smsScanState.value = SmsScanUiState(
                        isScanning = false,
                        hasCompletedScan = true,
                        scannedCount = 0,
                        importedCount = 0,
                        providerSummary = summary,
                        errorMessage = null,
                        wasFullScan = doFullScan
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _smsScanState.update {
                    it.copy(
                        isScanning = false,
                        hasCompletedScan = true,
                        errorMessage = t.localizedMessage ?: "Unable to scan SMS messages"
                    )
                }
            } finally {
                isIncrementalScanInFlight.set(false)
                val queuedContext = pendingFullScanRequestContext
                if (queuedContext != null) {
                    pendingFullScanRequestContext = null
                    val queuedUserTriggered = pendingFullScanUserTriggered
                    pendingFullScanUserTriggered = false
                    scanInboxInternal(
                        appContext = queuedContext,
                        forceFullScan = true,
                        force = true,
                        isUserTriggered = queuedUserTriggered
                    )
                }
            }
        }
    }

    fun loadAccountHistory(context: Context) {
        refreshIncrementalOnEnter(context, force = false)
    }

    fun markCandidateNotMine(candidate: DetectedAccountCandidateEntity) {
        viewModelScope.launch {
            runCatching { repository.ignoreCandidateSender(candidate) }
        }
    }

    fun dismissCandidateLater(candidateId: Long) {
        viewModelScope.launch {
            runCatching { repository.markCandidateLater(candidateId) }
        }
    }

    fun applyIncomeToSavings(
        context: Context,
        transactionId: Long,
        goalId: Long,
        amountToAdd: Double,
        note: String = ""
    ) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            try {
                val updated = repository.applyIncomeToSavingsPlan(transactionId, goalId, amountToAdd, note)
                if (updated != null && updated.currentSavedAmount >= updated.targetAmount) {
                    val due = repository.checkAndRecordGoalOutcomes()
                    due.forEach { g ->
                        SmsTransactionReceiver.postSavingsOutcomeNotification(
                            context = appContext,
                            goalId = g.id,
                            goalName = g.name,
                            savedAmount = g.currentSavedAmount,
                            targetAmount = g.targetAmount
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep UI resilient
            }
        }
    }

    fun dismissIncomeSavingsPrompt(transactionId: Long) {
        viewModelScope.launch {
            runCatching { repository.dismissIncomeSavingsPrompt(transactionId) }
        }
    }

    fun registerCustomAccountAndImport(
        context: Context,
        candidate: DetectedAccountCandidateEntity?,
        customName: String,
        rawSender: String,
        iconKey: String,
        colorHex: Long,
        targetSimProfileId: Long? = null,
        onResult: (Result<FinanceRepository.RegisteredAccountImportResult>) -> Unit = {}
    ) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch(Dispatchers.IO) {
            val result: Result<FinanceRepository.RegisteredAccountImportResult> = try {
                val rawMessages = SmsInboxScanner.scanRawInboxMessages(appContext)
                if (candidate != null) {
                    repository.importDetectedAccountCandidate(
                        candidate = candidate,
                        customName = customName,
                        iconKey = iconKey,
                        colorHex = colorHex,
                        inboxMessages = rawMessages,
                        targetSimProfileId = targetSimProfileId ?: candidate.simProfileId
                    )
                } else {
                    repository.registerCustomAccountAndImport(
                        candidate = null,
                        customName = customName,
                        rawSender = rawSender,
                        iconKey = iconKey,
                        colorHex = colorHex,
                        inboxMessages = rawMessages,
                        fallbackSimProfileId = targetSimProfileId ?: repository.activeSimProfileId.value
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun mergeReinsertedSim(oldSimId: Long, newSimId: Long) {
        viewModelScope.launch {
            repository.moveSimDataAndDelete(sourceSimProfileId = newSimId, targetSimProfileId = oldSimId)
            repository.dismissSimReinsertionMerge()
        }
    }

    fun dismissSimReinsertionMerge() {
        repository.dismissSimReinsertionMerge()
    }

    suspend fun deleteSimAccountCard(
        simProfileId: Long,
        accountKey: String,
        displayName: String,
        deleteTransactions: Boolean
    ): Result<FinanceRepository.DeletedAccountUndoSnapshot> =
        repository.deleteSimAccountCard(
            simProfileId = simProfileId,
            accountKey = accountKey,
            displayName = displayName,
            deleteTransactions = deleteTransactions
        )

    suspend fun restoreDeletedAccount(snapshot: FinanceRepository.DeletedAccountUndoSnapshot): Result<Unit> =
        repository.restoreDeletedAccount(snapshot)

    fun saveReasonHintAndPattern(
        transactionId: Long,
        userReason: String,
        applyAlways: Boolean,
        alsoUpdatePastIds: List<Long> = emptyList()
    ) {
        viewModelScope.launch {
            repository.saveUserReasonHintAndPattern(
                transactionId = transactionId,
                userReason = userReason,
                applyAlways = applyAlways,
                alsoUpdatePastIds = alsoUpdatePastIds
            )
        }
    }

    fun setTransactionExcludeFromRunway(transactionId: Long, exclude: Boolean) {
        viewModelScope.launch {
            repository.setTransactionExcludeFromRunway(transactionId, exclude)
        }
    }

    fun confirmVerifyReason(
        context: Context,
        transactionId: Long,
        userReason: String,
        applyAlways: Boolean
    ) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching {
                repository.confirmVerifyReasonItem(
                    transactionId = transactionId,
                    userReason = userReason,
                    applyAlways = applyAlways
                )
            }
            VerifyReasonNotificationHelper.cancelVerifyNotification(appContext, transactionId)
        }
    }

    fun markVerifyReasonLater(
        context: Context,
        queueId: Long,
        transactionId: Long
    ) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching { repository.markVerifyReasonLater(queueId) }
            VerifyReasonNotificationHelper.cancelVerifyNotification(appContext, transactionId)
        }
    }

    fun resetDismissedCandidatesForDeepLink() {
        repository.resetSessionDismissedCandidates()
    }

    fun updateAccountReason(sender: SmsBankSender, newReason: String, context: Context) {
        updateAccountReasonByKey(sender.name, newReason, context)
    }

    fun updateAccountReasonByKey(accountKey: String, newReason: String, context: Context) {
        val currentSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            runCatching {
                repository.updateSimAccountReasonByKey(currentSimId, accountKey, newReason)
                if (currentSimId == SimProfileEntity.MAIN_SIM_ID) {
                    val prefs = preferencesRepository.userPreferences.first()
                    val updated = prefs.detectedBalances.map { acc ->
                        if (acc.canonicalAccountKey.equals(accountKey, ignoreCase = true)) {
                            acc.copy(reason = newReason)
                        } else {
                            acc
                        }
                    }
                    preferencesRepository.setDetectedBalances(updated)
                }
                _accountHistoryBySim.update { bySim ->
                    val current = bySim[currentSimId] ?: return@update bySim
                    val updatedHistory = current.copy(
                        latestBalances = current.latestBalances.map { acc ->
                            if (acc.canonicalAccountKey.equals(accountKey, ignoreCase = true)) {
                                acc.copy(reason = newReason)
                            } else {
                                acc
                            }
                        }
                    )
                    bySim + (currentSimId to updatedHistory)
                }
            }
        }
    }

    fun refreshBalances(context: Context) {
        refreshIncrementalOnEnter(context, force = false)
    }

    fun previousMonth() {
        selectedMonthFlow.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        selectedMonthFlow.update { it.plusMonths(1) }
    }

    fun saveTransaction(transaction: TransactionEntity) {
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            val targetTx = if (transaction.id == 0L && transaction.simProfileId == SimProfileEntity.MAIN_SIM_ID) {
                transaction.copy(simProfileId = activeSimId)
            } else {
                transaction
            }
            repository.saveTransaction(targetTx)
        }
    }

    fun addPreservedMoney(
        context: Context,
        reason: String,
        amount: Double,
        payDateEpochMillis: Long?,
        accountKey: String?,
        note: String
    ) {
        val appContext = context.applicationContext ?: context
        val simId = repository.activeSimProfileId.value
        viewModelScope.launch {
            runCatching {
                val id = repository.addPreservedMoney(
                    reason = reason,
                    amount = amount,
                    simProfileId = simId,
                    payDateEpochMillis = payDateEpochMillis,
                    accountKey = accountKey,
                    note = note
                )
                if (payDateEpochMillis != null) {
                    val scheduled = com.keneni.finance.sms.PreservationReminderScheduler.scheduleReminder(
                        context = appContext,
                        preservationId = id,
                        reason = reason.trim(),
                        amount = amount,
                        payDateEpochMillis = payDateEpochMillis
                    )
                    if (!scheduled) {
                        checkDuePreservationsNow(appContext)
                    }
                }
            }
        }
    }

    fun updatePreservedMoney(
        context: Context,
        item: com.keneni.finance.data.local.entity.PreservedMoneyEntity
    ) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching {
                repository.updatePreservedMoney(item)
                if (item.payDateEpochMillis != null && item.status == com.keneni.finance.data.local.entity.PreservedMoneyEntity.STATUS_ACTIVE) {
                    val scheduled = com.keneni.finance.sms.PreservationReminderScheduler.scheduleReminder(
                        context = appContext,
                        preservationId = item.id,
                        reason = item.reason.trim(),
                        amount = item.amount,
                        payDateEpochMillis = item.payDateEpochMillis
                    )
                    if (!scheduled) {
                        checkDuePreservationsNow(appContext)
                    }
                } else {
                    com.keneni.finance.sms.PreservationReminderScheduler.cancelReminder(appContext, item.id)
                }
            }
        }
    }

    fun markPreservedMoneyPaid(context: Context, id: Long, recordExpense: Boolean) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching {
                repository.markPreservedMoneyPaid(id = id, recordExpense = recordExpense)
                com.keneni.finance.sms.PreservationReminderScheduler.cancelReminder(appContext, id)
            }
        }
    }

    fun cancelPreservedMoney(context: Context, id: Long) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching {
                repository.cancelPreservedMoney(id = id)
                com.keneni.finance.sms.PreservationReminderScheduler.cancelReminder(appContext, id)
            }
        }
    }

    fun deletePreservedMoney(context: Context, id: Long) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching {
                repository.deletePreservedMoney(id = id)
                com.keneni.finance.sms.PreservationReminderScheduler.cancelReminder(appContext, id)
            }
        }
    }

    fun checkDuePreservations(context: Context) {
        val appContext = context.applicationContext ?: context
        viewModelScope.launch {
            runCatching { checkDuePreservationsNow(appContext) }
        }
    }

    private suspend fun checkDuePreservationsNow(appContext: Context) {
        val due = repository.checkAndRecordDuePreservations()
        due.forEach { item ->
            SmsTransactionReceiver.postPreservationReminderNotification(
                context = appContext,
                preservationId = item.id,
                reason = item.reason,
                amount = item.amount
            )
        }
        val all = repository.getAllPreservedMoneySnapshot()
        com.keneni.finance.sms.PreservationReminderScheduler.rescheduleAllActive(appContext, all)
    }

    fun moveTransactionToSim(transactionId: Long, targetSimProfileId: Long) {
        viewModelScope.launch {
            repository.moveTransactionToSim(transactionId, targetSimProfileId)
        }
    }

    fun moveAccountToSim(sourceSimProfileId: Long, sender: SmsBankSender, targetSimProfileId: Long) {
        viewModelScope.launch {
            repository.moveAccountToSim(sourceSimProfileId, sender, targetSimProfileId)
        }
    }

    fun moveAccountKeyToSim(
        sourceSimProfileId: Long,
        accountKey: String,
        displayName: String,
        targetSimProfileId: Long
    ) {
        viewModelScope.launch {
            repository.moveAccountKeyToSim(sourceSimProfileId, accountKey, displayName, targetSimProfileId)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    fun loadStudentDemoData() {
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            repository.loadStudentDemoData(activeSimId)
        }
    }

    companion object {
        private const val INCREMENTAL_COOLDOWN_MILLIS = 15_000L

        fun computeDashboard(
            month: YearMonth,
            currencyCode: String,
            rawAllTxs: List<TransactionWithCategory>,
            pendingCount: Int,
            allBudgets: List<BudgetEntity> = emptyList(),
            allCats: List<CategoryEntity> = emptyList(),
            hasPromptedSmsPermissions: Boolean = false,
            detectedBalances: List<DetectedAccountBalance> = emptyList(),
            smsMovements: List<AccountMovement> = emptyList(),
            historyLatestBalances: List<DetectedAccountBalance> = emptyList(),
            userName: String = "",
            hasCompletedNamePrompt: Boolean = false,
            languageCode: String = "en",
            hasChosenLanguage: Boolean = false,
            hasCompletedHowToUseGuide: Boolean = false,
            isTotalBalanceHidden: Boolean = false,
            hiddenAccountIds: Set<String> = emptySet(),
            activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
            activeSimProfile: SimProfileEntity? = null,
            visibleSimProfiles: List<SimProfileEntity> = emptyList(),
            allSimProfiles: List<SimProfileEntity> = emptyList(),
            pendingNewSimPrompt: SimProfileEntity? = null,
            registeredAccounts: List<RegisteredAccountEntity> = emptyList(),
            pendingNewAccountCandidate: DetectedAccountCandidateEntity? = null,
            pendingAccountCandidatesCount: Int = 0
        ): DashboardUiState {
            val allTxs = rawAllTxs.filter {
                it.transaction.isApproved && it.transaction.simProfileId == activeSimProfileId
            }

            val resolvedBalance = AccountBalanceCalculator.resolve(
                detectedBalances = detectedBalances,
                historyLatestBalances = historyLatestBalances,
                approvedTransactions = allTxs,
                smsMovements = smsMovements
            )

            val monthTxs = allTxs.filter { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == month }
            val monthIncome = monthTxs
                .filter { it.transaction.type == TransactionType.INCOME }
                .sumOf { it.transaction.amount }
            val monthExpense = monthTxs
                .filter { it.transaction.type == TransactionType.EXPENSE }
                .sumOf { it.transaction.amount }

            val chartPoints = (5 downTo 0).map { offset ->
                val ym = month.minusMonths(offset.toLong())
                val txsForYm = allTxs.filter { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == ym }
                MonthlyChartPoint(
                    yearMonth = ym,
                    income = txsForYm.filter { it.transaction.type == TransactionType.INCOME }.sumOf { it.transaction.amount },
                    expense = txsForYm.filter { it.transaction.type == TransactionType.EXPENSE }.sumOf { it.transaction.amount }
                )
            }

            val monthKey = month.toString()
            val monthBudgets = allBudgets.filter {
                it.yearMonth == monthKey && it.simProfileId == activeSimProfileId
            }
            val overallBudget = monthBudgets.firstOrNull {
                it.categoryId == BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
            }
            val categoriesById = allCats.associateBy { it.id }
            val spentByCategory = monthTxs
                .filter { it.transaction.type == TransactionType.EXPENSE }
                .groupBy { it.transaction.categoryId }
                .mapValues { (_, list) -> list.sumOf { it.transaction.amount } }

            val categoryBudgets = monthBudgets
                .filter { it.categoryId != BudgetEntity.OVERALL_BUDGET_CATEGORY_ID }
                .mapNotNull { b ->
                    val cat = categoriesById[b.categoryId] ?: return@mapNotNull null
                    CategoryBudgetProgress(
                        budgetId = b.id,
                        category = cat,
                        limitAmount = b.limitAmount,
                        spentAmount = spentByCategory[cat.id] ?: 0.0
                    )
                }
                .sortedByDescending { it.percentageInt }
                .take(3)

            val trendingExpenditure = TrendingExpenditureAggregator.aggregate(
                transactions = allTxs,
                smsMovements = smsMovements,
                referenceMonth = month
            )
            val homeDailySummary = DailyTransactionsRanker.computeHomeDailySummary(
                allTransactions = allTxs,
                today = LocalDate.now()
            )

            return DashboardUiState(
                selectedMonth = month,
                currencyCode = currencyCode,
                totalBalance = resolvedBalance.totalAvailableBalance,
                balanceBreakdownText = resolvedBalance.breakdownText,
                isBalanceFromSms = resolvedBalance.isFromTrueSmsBalances,
                accountsWithoutTrueBalance = resolvedBalance.accountsWithoutTrueBalance,
                incomeThisMonth = monthIncome,
                expensesThisMonth = monthExpense,
                recentTransactions = allTxs.take(5),
                last6MonthsChart = chartPoints,
                overallBudgetLimit = overallBudget?.limitAmount ?: 0.0,
                overallBudgetSpent = monthExpense,
                topCategoryBudgets = categoryBudgets,
                categories = allCats,
                hasAnyTransactions = allTxs.isNotEmpty(),
                pendingSmsCount = pendingCount,
                hasPromptedSmsPermissions = hasPromptedSmsPermissions,
                detectedBalances = resolvedBalance.latestPerAccount,
                isPreferencesLoaded = true,
                userName = userName,
                hasCompletedNamePrompt = hasCompletedNamePrompt,
                languageCode = languageCode,
                hasChosenLanguage = hasChosenLanguage,
                hasCompletedHowToUseGuide = hasCompletedHowToUseGuide,
                isTotalBalanceHidden = isTotalBalanceHidden,
                hiddenAccountIds = hiddenAccountIds,
                trendingExpenditure = trendingExpenditure,
                homeDailySummary = homeDailySummary,
                allApprovedTransactions = allTxs,
                activeSimProfileId = activeSimProfileId,
                activeSimProfile = activeSimProfile,
                visibleSimProfiles = visibleSimProfiles,
                allSimProfiles = allSimProfiles,
                pendingNewSimPrompt = pendingNewSimPrompt,
                registeredAccounts = registeredAccounts,
                pendingNewAccountCandidate = pendingNewAccountCandidate,
                pendingAccountCandidatesCount = pendingAccountCandidatesCount
            )
        }
    }
}

// ---------------- Activity (Transactions) ----------------

data class TransactionsUiState(
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val transactions: List<TransactionWithCategory> = emptyList(),
    val filteredResult: ActivityFilterResult = ActivityFilterResult(),
    val availableReasonCategories: List<String> = emptyList(),
    val filterState: ActivityFilterState = ActivityFilterState(),
    val categories: List<CategoryEntity> = emptyList(),
    val pendingSms: List<PendingSmsEntity> = emptyList(),
    val activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val activeSimProfile: SimProfileEntity? = null,
    val allSimProfiles: List<SimProfileEntity> = emptyList()
)

@OptIn(FlowPreview::class)
class TransactionsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val filterStateFlow = MutableStateFlow(ActivityFilterState())
    private val searchQueryFlow = MutableStateFlow("")
    private val debouncedSearchQueryFlow = searchQueryFlow
        .debounce(120L)
        .distinctUntilChanged()

    private val heavyResultFlow = combine(
        combine(
            repository.activeSimProfileId,
            repository.allSimProfiles,
            preferencesRepository.userPreferences
        ) { activeSimId, profiles, prefs ->
            Triple(activeSimId, profiles, prefs)
        },
        repository.allTransactions,
        repository.allCategories,
        repository.allPendingSms,
        combine(filterStateFlow, debouncedSearchQueryFlow) { filters, debouncedQuery ->
            filters.copy(searchQuery = debouncedQuery)
        }.distinctUntilChanged()
    ) { (activeSimId, profiles, prefs), allTxs, allCats, pendingList, filters ->
        val activeProfile = profiles.firstOrNull { it.id == activeSimId }
            ?: profiles.firstOrNull { it.isDefault && !it.isHidden }
            ?: profiles.firstOrNull()
        val effectiveSimId = activeProfile?.id ?: activeSimId

        val simTxs = allTxs.filter { it.transaction.simProfileId == effectiveSimId }
        val simPending = pendingList.filter { it.simProfileId == effectiveSimId }
        val approved = filterApprovedChronological(simTxs)
        val availableCats = ActivityFilterEngine.availableReasonCategories(approved)
        val effectiveFilters = if (filters.selectedCategory != null &&
            availableCats.none { it.equals(filters.selectedCategory, ignoreCase = true) }
        ) {
            filters.copy(selectedCategory = null)
        } else {
            filters
        }
        val filteredResult = ActivityFilterEngine.apply(approved, effectiveFilters)
        TransactionsUiState(
            currencyCode = prefs.currencyCode,
            transactions = approved,
            filteredResult = filteredResult,
            availableReasonCategories = availableCats,
            filterState = effectiveFilters,
            categories = allCats,
            pendingSms = simPending,
            activeSimProfileId = effectiveSimId,
            activeSimProfile = activeProfile,
            allSimProfiles = profiles
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(TransactionsUiState())
        }

    val uiState: StateFlow<TransactionsUiState> = combine(
        heavyResultFlow,
        searchQueryFlow
    ) { computed, liveQuery ->
        if (computed.filterState.searchQuery == liveQuery) {
            computed
        } else {
            computed.copy(filterState = computed.filterState.copy(searchQuery = liveQuery))
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TransactionsUiState()
        )

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun setCategoryFilter(categoryName: String?) {
        filterStateFlow.update { it.copy(selectedCategory = categoryName) }
    }

    fun setSortOption(option: ActivitySortOption) {
        filterStateFlow.update { it.copy(sortOption = option) }
    }

    fun setDirectionFilter(direction: ActivityDirectionFilter) {
        filterStateFlow.update { it.copy(direction = direction) }
    }

    fun setMinAmount(minAmount: Double?) {
        filterStateFlow.update { it.copy(minAmount = minAmount) }
    }

    fun clearFilters() {
        searchQueryFlow.value = ""
        filterStateFlow.value = ActivityFilterState()
    }

    fun saveTransaction(transaction: TransactionEntity) {
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            val targetTx = if (transaction.id == 0L && transaction.simProfileId == SimProfileEntity.MAIN_SIM_ID) {
                transaction.copy(simProfileId = activeSimId)
            } else {
                transaction
            }
            repository.saveTransaction(targetTx)
        }
    }

    fun moveTransactionToSim(transactionId: Long, targetSimProfileId: Long) {
        viewModelScope.launch {
            repository.moveTransactionToSim(transactionId, targetSimProfileId)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    fun updatePendingSmsReason(pendingId: Long, reason: String) {
        viewModelScope.launch {
            repository.updatePendingSmsReason(pendingId, reason)
        }
    }

    fun approvePendingSms(pendingId: Long, categoryId: Long?, reasonOverride: String? = null) {
        viewModelScope.launch {
            repository.approvePendingSms(pendingId, categoryId, reasonOverride)
        }
    }

    fun approvePendingWithEdits(pendingId: Long, editedTx: TransactionEntity) {
        viewModelScope.launch {
            repository.approvePendingWithEdits(pendingId, editedTx)
        }
    }

    fun rejectPendingSms(pendingId: Long) {
        viewModelScope.launch {
            repository.rejectPendingSms(pendingId)
        }
    }

    fun saveReasonHintAndPattern(
        transactionId: Long,
        userReason: String,
        applyAlways: Boolean,
        alsoUpdatePastIds: List<Long> = emptyList()
    ) {
        viewModelScope.launch {
            repository.saveUserReasonHintAndPattern(
                transactionId = transactionId,
                userReason = userReason,
                applyAlways = applyAlways,
                alsoUpdatePastIds = alsoUpdatePastIds
            )
        }
    }

    fun setTransactionExcludeFromRunway(transactionId: Long, exclude: Boolean) {
        viewModelScope.launch {
            repository.setTransactionExcludeFromRunway(transactionId, exclude)
        }
    }

    companion object {
        fun filterApprovedChronological(
            items: List<TransactionWithCategory>
        ): List<TransactionWithCategory> =
            items
                .filter { it.transaction.isApproved }
                .sortedWith(
                    compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.createdAt }
                )
    }
}

// ---------------- Statistics (Analytics) ----------------

enum class StatisticsPeriod(val label: String) {
    MONTH("Month"),
    THREE_MONTHS("3 months"),
    YEAR("Year")
}

data class AnalyticsUiState(
    val selectedPeriod: StatisticsPeriod = StatisticsPeriod.MONTH,
    val selectedAccountScope: StatisticsAccountScope = StatisticsAccountScope.AllAccounts,
    val availableAccountScopes: List<StatisticsAccountScope> = listOf(StatisticsAccountScope.AllAccounts),
    val referenceMonth: YearMonth = YearMonth.now(),
    val effectiveReferenceMonth: YearMonth = YearMonth.now(),
    val isShowingFallbackMonth: Boolean = false,
    val hasOlderDataOutsidePeriod: Boolean = false,
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val barPoints: List<MonthlyChartPoint> = emptyList(),
    val periodIncome: Double = 0.0,
    val periodExpense: Double = 0.0,
    val expenseCategorySlices: List<CategorySlice> = emptyList(),
    val categoryTransactionCounts: Map<Long, Int> = emptyMap(),
    val spendingReasonSlices: List<SpendingReasonSlice> = emptyList(),
    val incomeSourceSlices: List<IncomeSourceSlice> = emptyList(),
    val expenseExtremes: ExpenseExtremesSummary = ExpenseExtremesSummary(),
    val weeklyReview: WeeklyReviewSummary = WeeklyReviewSummary(),
    val dailyReview: DailyReviewSummary = DailyReviewSummary(),
    val periodExpenseTransactions: List<TransactionWithCategory> = emptyList(),
    val scopedApprovedTransactions: List<TransactionWithCategory> = emptyList(),
    val allApprovedTransactions: List<TransactionWithCategory> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val activeSimProfile: SimProfileEntity? = null,
    val allSimProfiles: List<SimProfileEntity> = emptyList()
)

class AnalyticsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedPeriodFlow = MutableStateFlow(StatisticsPeriod.MONTH)
    private val selectedAccountScopeFlow = MutableStateFlow<StatisticsAccountScope>(StatisticsAccountScope.AllAccounts)
    private val selectedReviewDateFlow = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<AnalyticsUiState> = combine(
        combine(selectedPeriodFlow, selectedAccountScopeFlow, selectedReviewDateFlow) { period, scope, reviewDate ->
            Triple(period, scope, reviewDate)
        },
        combine(
            repository.activeSimProfileId,
            repository.allSimProfiles,
            repository.allSimAccounts,
            preferencesRepository.userPreferences,
            repository.allRegisteredAccounts
        ) { activeSimId, profiles, accounts, prefs, registered ->
            AnalyticsSimInputs(activeSimId, profiles, accounts, prefs, registered)
        },
        repository.allTransactions,
        repository.allCategories
    ) { (period, scope, reviewDate), simInputs, rawAllTxs, allCats ->
        val (activeSimId, profiles, simAccounts, prefs, registeredAccounts) = simInputs
        val activeProfile = profiles.firstOrNull { it.id == activeSimId }
            ?: profiles.firstOrNull { it.isDefault && !it.isHidden }
            ?: profiles.firstOrNull()
        val effectiveSimId = activeProfile?.id ?: activeSimId

        val registeredByKey = registeredAccounts.associateBy { it.accountKey.uppercase(java.util.Locale.US) }
        val simTxs = rawAllTxs.filter { it.transaction.simProfileId == effectiveSimId }
        val simBalances = simAccounts
            .filter { it.simProfileId == effectiveSimId }
            .mapNotNull { acc ->
                val effectiveBalDate = acc.explicitBalanceDateMillis.takeIf { it > 0L } ?: acc.dateEpochMillis
                val builtIn = SmsBankSender.entries.firstOrNull {
                    it.name.equals(acc.senderName, ignoreCase = true)
                }
                if (builtIn != null) {
                    DetectedAccountBalance(
                        sender = builtIn,
                        balance = acc.balance,
                        dateEpochMillis = acc.dateEpochMillis,
                        snippet = acc.snippetMasked,
                        reason = acc.reason,
                        simProfileId = acc.simProfileId,
                        balanceMessageDateMillis = effectiveBalDate,
                        postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                        postAnchorDelta = acc.postAnchorDelta
                    )
                } else {
                    val reg = registeredByKey[acc.senderName.uppercase(java.util.Locale.US)]
                    if (reg != null || acc.senderName.startsWith("CUSTOM_", ignoreCase = true)) {
                        val display = reg?.displayName ?: acc.senderName.removePrefix("CUSTOM_").ifBlank { acc.senderName }
                        DetectedAccountBalance(
                            sender = SmsBankSender.CBE,
                            balance = acc.balance,
                            dateEpochMillis = acc.dateEpochMillis,
                            snippet = acc.snippetMasked,
                            reason = acc.reason,
                            simProfileId = acc.simProfileId,
                            customAccountKey = reg?.accountKey ?: acc.senderName,
                            customDisplayName = display,
                            customIconKey = reg?.iconKey ?: "bank",
                            customColorHex = reg?.colorHex ?: 0xFF0EA5E9L,
                            balanceMessageDateMillis = effectiveBalDate,
                            postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                            postAnchorDelta = acc.postAnchorDelta
                        )
                    } else {
                        null
                    }
                }
            }
            .ifEmpty {
                if (simAccounts.isEmpty() && effectiveSimId == SimProfileEntity.MAIN_SIM_ID) {
                    prefs.detectedBalances
                } else {
                    emptyList()
                }
            }

        val available = StatisticsAnalyticsCalculator.availableAccountScopes(simTxs, simBalances, registeredAccounts)
        val effectiveScope = if (scope in available) scope else StatisticsAccountScope.AllAccounts
        computeStatistics(
            period = period,
            referenceMonth = YearMonth.now(),
            currencyCode = prefs.currencyCode,
            rawAllTransactions = simTxs,
            categories = allCats,
            referenceDate = LocalDate.now(),
            selectedDailyReviewDate = reviewDate,
            accountScope = effectiveScope,
            detectedBalances = simBalances,
            activeSimProfileId = effectiveSimId,
            activeSimProfile = activeProfile,
            allSimProfiles = profiles,
            registeredAccounts = registeredAccounts
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(AnalyticsUiState())
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AnalyticsUiState()
        )

    private data class AnalyticsSimInputs(
        val activeSimId: Long,
        val profiles: List<SimProfileEntity>,
        val accounts: List<SimAccountEntity>,
        val prefs: UserPreferences,
        val registeredAccounts: List<RegisteredAccountEntity>
    )

    fun setPeriod(period: StatisticsPeriod) {
        selectedPeriodFlow.value = period
    }

    fun setAccountScope(scope: StatisticsAccountScope) {
        selectedAccountScopeFlow.value = scope
    }

    fun previousReviewDay() {
        selectedReviewDateFlow.update { it.minusDays(1) }
    }

    fun nextReviewDay() {
        val today = LocalDate.now()
        selectedReviewDateFlow.update { current ->
            val next = current.plusDays(1)
            if (next.isAfter(today)) today else next
        }
    }

    fun saveTransaction(transaction: TransactionEntity) {
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            val targetTx = if (transaction.id == 0L && transaction.simProfileId == SimProfileEntity.MAIN_SIM_ID) {
                transaction.copy(simProfileId = activeSimId)
            } else {
                transaction
            }
            repository.saveTransaction(targetTx)
        }
    }

    fun moveTransactionToSim(transactionId: Long, targetSimProfileId: Long) {
        viewModelScope.launch {
            repository.moveTransactionToSim(transactionId, targetSimProfileId)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    companion object {
        fun monthsForPeriod(
            period: StatisticsPeriod,
            referenceMonth: YearMonth = YearMonth.now()
        ): List<YearMonth> {
            val monthCount = when (period) {
                StatisticsPeriod.MONTH -> 1
                StatisticsPeriod.THREE_MONTHS -> 3
                StatisticsPeriod.YEAR -> 12
            }
            return ((monthCount - 1) downTo 0).map { offset ->
                referenceMonth.minusMonths(offset.toLong())
            }
        }

        fun computeStatistics(
            period: StatisticsPeriod,
            referenceMonth: YearMonth = YearMonth.now(),
            currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
            rawAllTransactions: List<TransactionWithCategory>,
            categories: List<CategoryEntity> = emptyList(),
            referenceDate: LocalDate = LocalDate.now(),
            selectedDailyReviewDate: LocalDate = referenceDate,
            accountScope: StatisticsAccountScope = StatisticsAccountScope.AllAccounts,
            detectedBalances: List<DetectedAccountBalance> = emptyList(),
            activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
            activeSimProfile: SimProfileEntity? = null,
            allSimProfiles: List<SimProfileEntity> = emptyList(),
            registeredAccounts: List<RegisteredAccountEntity> = emptyList()
        ): AnalyticsUiState {
            val allApproved = rawAllTransactions.filter {
                it.transaction.isApproved && it.transaction.simProfileId == activeSimProfileId
            }
            val availableScopes = StatisticsAnalyticsCalculator.availableAccountScopes(allApproved, detectedBalances, registeredAccounts)
            val approvedTxs = StatisticsAnalyticsCalculator.filterTransactionsByAccountScope(allApproved, accountScope)

            var effectiveMonth = referenceMonth
            var months = monthsForPeriod(period, effectiveMonth)
            var monthSet = months.toSet()

            var periodTxs = approvedTxs.filter {
                FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) in monthSet
            }

            var isFallbackMonth = false
            var hasOlderOutside = false
            if (periodTxs.isEmpty() && approvedTxs.isNotEmpty()) {
                if (period == StatisticsPeriod.MONTH) {
                    val latestMonth = StatisticsAnalyticsCalculator.latestTransactionMonth(approvedTxs)
                    if (latestMonth != null && latestMonth != referenceMonth) {
                        effectiveMonth = latestMonth
                        months = monthsForPeriod(period, effectiveMonth)
                        monthSet = months.toSet()
                        periodTxs = approvedTxs.filter {
                            FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) in monthSet
                        }
                        isFallbackMonth = periodTxs.isNotEmpty()
                    }
                } else {
                    hasOlderOutside = true
                }
            }

            val txByMonth = periodTxs.groupBy {
                FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis)
            }

            val barPoints = months.map { ym ->
                val ymTxs = txByMonth[ym].orEmpty()
                MonthlyChartPoint(
                    yearMonth = ym,
                    income = ymTxs
                        .filter { it.transaction.type == TransactionType.INCOME }
                        .sumOf { it.transaction.amount },
                    expense = ymTxs
                        .filter { it.transaction.type == TransactionType.EXPENSE }
                        .sumOf { it.transaction.amount }
                )
            }

            val periodIncomes = periodTxs
                .filter { it.transaction.type == TransactionType.INCOME }
                .sortedWith(
                    compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.createdAt }
                )
            val periodIncome = periodIncomes.sumOf { it.transaction.amount }

            val periodExpenses = periodTxs
                .filter { it.transaction.type == TransactionType.EXPENSE }
                .sortedWith(
                    compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.createdAt }
                )

            val periodExpense = periodExpenses.sumOf { it.transaction.amount }

            val spendingReasonSlices = StatisticsAnalyticsCalculator.computeSpendingByReason(periodExpenses)
            val categoryCounts = mutableMapOf<Long, Int>()
            val expenseSlices = spendingReasonSlices.mapIndexed { idx, reasonSlice ->
                val sliceId = reasonSlice.categoryId?.takeIf { id ->
                    spendingReasonSlices.count { it.categoryId == id } == 1
                } ?: -(idx + 1L)
                categoryCounts[sliceId] = reasonSlice.transactionCount
                CategorySlice(
                    categoryId = sliceId,
                    name = reasonSlice.label,
                    iconKey = reasonSlice.categoryIconKey ?: "other_expense",
                    colorHex = reasonSlice.categoryColorHex,
                    amount = reasonSlice.amount,
                    percentage = reasonSlice.percentage
                )
            }
            val incomeSourceSlices = StatisticsAnalyticsCalculator.computeIncomeSources(periodIncomes)
            val expenseExtremes = StatisticsAnalyticsCalculator.computeExpenseExtremes(periodExpenses)
            val weeklyReview = StatisticsAnalyticsCalculator.computeWeeklyReview(
                approvedTransactions = approvedTxs,
                currencyCode = currencyCode,
                referenceDate = referenceDate
            )
            val dailyReview = StatisticsAnalyticsCalculator.computeDailyReview(
                approvedTransactions = approvedTxs,
                selectedDate = selectedDailyReviewDate,
                today = referenceDate,
                currencyCode = currencyCode
            )

            return AnalyticsUiState(
                selectedPeriod = period,
                selectedAccountScope = accountScope,
                availableAccountScopes = availableScopes,
                referenceMonth = referenceMonth,
                effectiveReferenceMonth = effectiveMonth,
                isShowingFallbackMonth = isFallbackMonth,
                hasOlderDataOutsidePeriod = hasOlderOutside,
                currencyCode = currencyCode,
                barPoints = barPoints,
                periodIncome = periodIncome,
                periodExpense = periodExpense,
                expenseCategorySlices = expenseSlices,
                categoryTransactionCounts = categoryCounts,
                spendingReasonSlices = spendingReasonSlices,
                incomeSourceSlices = incomeSourceSlices,
                expenseExtremes = expenseExtremes,
                weeklyReview = weeklyReview,
                dailyReview = dailyReview,
                periodExpenseTransactions = periodExpenses,
                scopedApprovedTransactions = approvedTxs,
                allApprovedTransactions = approvedTxs,
                categories = categories,
                activeSimProfileId = activeSimProfileId,
                activeSimProfile = activeSimProfile,
                allSimProfiles = allSimProfiles
            )
        }
    }
}

// ---------------- Budgets ----------------

data class BudgetsUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val overallBudget: BudgetEntity? = null,
    val totalSpentThisMonth: Double = 0.0,
    val categoryBudgets: List<CategoryBudgetProgress> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList()
) {
    val overallLimit: Double get() = overallBudget?.limitAmount ?: 0.0
    val overallRemaining: Double get() = overallLimit - totalSpentThisMonth
    val overallProgress: Float
        get() = if (overallLimit <= 0.0) 0f else (totalSpentThisMonth / overallLimit).toFloat().coerceIn(0f, 1f)
    val overallPercentageInt: Int
        get() = if (overallLimit <= 0.0) 0 else ((totalSpentThisMonth / overallLimit) * 100.0).toInt()
}

class BudgetsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())

    val uiState: StateFlow<BudgetsUiState> = combine(
        combine(selectedMonthFlow, repository.activeSimProfileId) { month, simId -> month to simId },
        preferencesRepository.userPreferences,
        repository.allBudgets,
        repository.allTransactions,
        repository.allCategories
    ) { (month, activeSimId), prefs, allBudgets, allTxs, allCats ->
        val monthKey = month.toString()
        val monthBudgets = allBudgets.filter {
            it.yearMonth == monthKey && it.simProfileId == activeSimId
        }
        val overallBudget = monthBudgets.firstOrNull {
            it.categoryId == BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
        }

        val monthExpenses = allTxs.filter {
            it.transaction.isApproved &&
                it.transaction.simProfileId == activeSimId &&
                it.transaction.type == TransactionType.EXPENSE &&
                FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == month
        }
        val totalSpent = monthExpenses.sumOf { it.transaction.amount }
        val spentByCat = monthExpenses
            .groupBy { it.transaction.categoryId }
            .mapValues { (_, items) -> items.sumOf { it.transaction.amount } }

        val catsById = allCats.associateBy { it.id }
        val categoryBudgetItems = monthBudgets
            .filter { it.categoryId != BudgetEntity.OVERALL_BUDGET_CATEGORY_ID }
            .mapNotNull { b ->
                val cat = catsById[b.categoryId] ?: return@mapNotNull null
                CategoryBudgetProgress(
                    budgetId = b.id,
                    category = cat,
                    limitAmount = b.limitAmount,
                    spentAmount = spentByCat[cat.id] ?: 0.0
                )
            }
            .sortedByDescending { it.percentageInt }

        BudgetsUiState(
            selectedMonth = month,
            currencyCode = prefs.currencyCode,
            overallBudget = overallBudget,
            totalSpentThisMonth = totalSpent,
            categoryBudgets = categoryBudgetItems,
            expenseCategories = allCats.filter { it.type == TransactionType.EXPENSE }
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(BudgetsUiState())
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = BudgetsUiState()
        )

    fun previousMonth() {
        selectedMonthFlow.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        selectedMonthFlow.update { it.plusMonths(1) }
    }

    fun saveBudget(categoryId: Long, limitAmount: Double) {
        val monthKey = selectedMonthFlow.value.toString()
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            repository.upsertBudget(monthKey, categoryId, limitAmount, activeSimId)
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
        }
    }
}

// ---------------- Categories ----------------

data class CategoriesUiState(
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val selectedType: TransactionType = TransactionType.EXPENSE,
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val transactionCounts: Map<Long, Int> = emptyMap(),
    val categoryTotals: Map<Long, Double> = emptyMap(),
    val pendingEditError: CategoryValidationError? = null
) {
    val activeCategories: List<CategoryEntity>
        get() = if (selectedType == TransactionType.INCOME) incomeCategories else expenseCategories
}

class CategoriesViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedTypeFlow = MutableStateFlow(TransactionType.EXPENSE)
    private val pendingErrorFlow = MutableStateFlow<CategoryValidationError?>(null)

    val uiState: StateFlow<CategoriesUiState> = combine(
        combine(selectedTypeFlow, repository.activeSimProfileId) { type, simId -> type to simId },
        repository.allCategories,
        repository.allTransactions,
        preferencesRepository.userPreferences,
        pendingErrorFlow
    ) { (selectedType, activeSimId), allCats, allTxs, prefs, editError ->
        val catIdByKey = allCats.associate { (it.name.trim().lowercase() to it.type) to it.id }
        val counts = mutableMapOf<Long, Int>()
        val totals = mutableMapOf<Long, Double>()
        for (item in allTxs) {
            val tx = item.transaction
            if (!tx.isApproved || tx.simProfileId != activeSimId) continue
            val targetCatId = if (tx.isCategoryPinned) {
                tx.categoryId
            } else {
                val resolved = ReasonCategoryClassifier.resolveForTransaction(item)
                catIdByKey[resolved.name.trim().lowercase() to tx.type] ?: tx.categoryId
            }
            counts[targetCatId] = (counts[targetCatId] ?: 0) + 1
            totals[targetCatId] = (totals[targetCatId] ?: 0.0) + tx.amount
        }
        CategoriesUiState(
            currencyCode = prefs.currencyCode,
            selectedType = selectedType,
            incomeCategories = allCats.filter { it.type == TransactionType.INCOME },
            expenseCategories = allCats.filter { it.type == TransactionType.EXPENSE },
            transactionCounts = counts,
            categoryTotals = totals,
            pendingEditError = editError
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(CategoriesUiState())
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CategoriesUiState()
        )

    fun selectType(type: TransactionType) {
        selectedTypeFlow.value = type
    }

    fun clearError() {
        pendingErrorFlow.value = null
    }

    fun createCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            when (val result = repository.createCustomCategory(name, type, iconKey, colorHex)) {
                is CategoryMutationResult.Success -> {
                    pendingErrorFlow.value = null
                    selectedTypeFlow.value = type
                    onSuccess()
                }
                is CategoryMutationResult.ValidationError -> {
                    pendingErrorFlow.value = result.error
                }
            }
        }
    }

    fun updateCategory(
        categoryId: Long,
        newName: String,
        iconKey: String,
        colorHex: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            when (val result = repository.updateCategoryAndTransactions(categoryId, newName, iconKey, colorHex)) {
                is CategoryMutationResult.Success -> {
                    pendingErrorFlow.value = null
                    onSuccess()
                }
                is CategoryMutationResult.ValidationError -> {
                    pendingErrorFlow.value = result.error
                }
            }
        }
    }

    fun deleteCategoryAndMove(
        sourceCategoryId: Long,
        targetCategoryId: Long?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.deleteCategoryAndMoveTransactions(sourceCategoryId, targetCategoryId)
            onDone()
        }
    }

    fun mergeCategories(
        sourceCategoryId: Long,
        targetCategoryId: Long,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.mergeCategories(sourceCategoryId, targetCategoryId)
            onDone()
        }
    }
}

// ---------------- Notifications ----------------

class NotificationsViewModel(
    private val repository: FinanceRepository
) : ViewModel() {
    val simProfiles: StateFlow<List<SimProfileEntity>> =
        repository.allSimProfiles.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeSimProfileId: StateFlow<Long> = repository.activeSimProfileId

    val notifications: StateFlow<List<NotificationEntity>> = combine(
        repository.allNotifications,
        repository.activeSimProfileId,
        repository.allSimProfiles
    ) { allNotifs, activeSimId, profiles ->
        val hiddenIds = profiles.filter { it.isHidden }.map { it.id }.toSet()
        allNotifs.filter { it.simProfileId == activeSimId && it.simProfileId !in hiddenIds }
    }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val unreadCount: StateFlow<Int> = combine(
        repository.allNotifications,
        repository.activeSimProfileId,
        repository.allSimProfiles
    ) { allNotifs, activeSimId, profiles ->
        val hiddenIds = profiles.filter { it.isHidden }.map { it.id }.toSet()
        allNotifs.count { !it.isRead && it.simProfileId == activeSimId && it.simProfileId !in hiddenIds }
    }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(0)
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    fun markAllRead() {
        val activeSimId = repository.activeSimProfileId.value
        viewModelScope.launch {
            repository.markAllNotificationsRead(activeSimId)
        }
    }

    fun markRead(id: Long) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }
}
