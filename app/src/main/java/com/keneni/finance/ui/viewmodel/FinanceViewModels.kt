package com.keneni.finance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.backup.ValidatedBackupData
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.data.repository.FinanceRepository.CategoryMutationResult
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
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
import com.keneni.finance.ui.util.ExpenseExtremesSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.IncomeSourceSlice
import com.keneni.finance.ui.util.SpendingReasonSlice
import com.keneni.finance.ui.util.StatisticsAccountScope
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.util.TrendingExpenditureSummary
import com.keneni.finance.ui.util.WeeklyReviewSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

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
    val hiddenAccountIds: Set<String> = emptySet()
) {
    val hasAnyHiddenBalance: Boolean
        get() = isTotalBalanceHidden || hiddenAccountIds.isNotEmpty()
}

class AppSettingsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = preferencesRepository.userPreferences
        .map { prefs ->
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
                hiddenAccountIds = prefs.hiddenAccountIds
            )
        }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(isPreferencesLoaded = false)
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
    val detectedBalances: List<com.keneni.finance.sms.DetectedAccountBalance> = emptyList(),
    val isPreferencesLoaded: Boolean = false,
    val userName: String = "",
    val hasCompletedNamePrompt: Boolean = false,
    val languageCode: String = "en",
    val hasChosenLanguage: Boolean = false,
    val hasCompletedHowToUseGuide: Boolean = false,
    val isTotalBalanceHidden: Boolean = false,
    val hiddenAccountIds: Set<String> = emptySet(),
    val trendingExpenditure: TrendingExpenditureSummary = TrendingExpenditureSummary(),
    val homeDailySummary: com.keneni.finance.ui.util.HomeDailySummary = com.keneni.finance.ui.util.HomeDailySummary(),
    val allApprovedTransactions: List<TransactionWithCategory> = emptyList()
) {
    fun isAccountHidden(sender: SmsBankSender): Boolean =
        UserPreferences.accountVisibilityKey(sender) in hiddenAccountIds
}

class DashboardViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val _accountHistory = MutableStateFlow<com.keneni.finance.sms.ParsedAccountHistory?>(null)
    val accountHistory: StateFlow<com.keneni.finance.sms.ParsedAccountHistory?> = _accountHistory

    val uiState: StateFlow<DashboardUiState> = combine(
        selectedMonthFlow,
        preferencesRepository.userPreferences,
        combine(repository.allTransactions, repository.pendingSmsCount) { txs, pending ->
            txs to pending
        },
        combine(repository.allBudgets, repository.allCategories) { budgets, cats ->
            budgets to cats
        },
        _accountHistory
    ) { month, prefs, txsAndPending, budgetsAndCats, history ->
        val (rawAllTxs, pendingCount) = txsAndPending
        val (allBudgets, allCats) = budgetsAndCats
        val smsMovements = history?.recentMovements?.values?.flatten().orEmpty()
        computeDashboard(
            month = month,
            currencyCode = prefs.currencyCode,
            rawAllTxs = rawAllTxs,
            pendingCount = pendingCount,
            allBudgets = allBudgets,
            allCats = allCats,
            hasPromptedSmsPermissions = prefs.hasPromptedSmsPermissions,
            detectedBalances = prefs.detectedBalances,
            smsMovements = smsMovements,
            historyLatestBalances = history?.latestBalances.orEmpty(),
            userName = prefs.userName,
            hasCompletedNamePrompt = prefs.hasCompletedNamePrompt,
            languageCode = prefs.languageCode,
            hasChosenLanguage = prefs.hasChosenLanguage,
            hasCompletedHowToUseGuide = prefs.hasCompletedHowToUseGuide,
            isTotalBalanceHidden = prefs.isTotalBalanceHidden,
            hiddenAccountIds = prefs.hiddenAccountIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState(isPreferencesLoaded = false)
    )

    fun toggleTotalBalanceHidden() {
        viewModelScope.launch {
            preferencesRepository.toggleTotalBalanceHidden()
        }
    }

    fun toggleAccountBalanceHidden(sender: SmsBankSender) {
        viewModelScope.launch {
            preferencesRepository.toggleAccountBalanceHidden(sender)
        }
    }

    fun dismissSmsPermissionPrompt() {
        viewModelScope.launch {
            preferencesRepository.setHasPromptedSmsPermissions(true)
        }
    }

    fun onSmsPermissionGranted(context: android.content.Context) {
        viewModelScope.launch {
            preferencesRepository.setHasPromptedSmsPermissions(true)
            preferencesRepository.setSmsDetectionEnabled(true)
            refreshBalances(context)
        }
    }

    fun loadAccountHistory(context: android.content.Context) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val history = com.keneni.finance.sms.SmsInboxScanner.scanAccountHistory(context)
            _accountHistory.value = history
            if (history.latestBalances.isNotEmpty()) {
                preferencesRepository.setDetectedBalances(history.latestBalances)
            }
            if (history.allMovements.isNotEmpty()) {
                repository.importSmsMovements(
                    movements = history.allMovements,
                    isLiveSms = false
                )
            }
        }
    }

    fun updateAccountReason(sender: com.keneni.finance.sms.SmsBankSender, newReason: String, context: android.content.Context) {
        viewModelScope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            val updated = prefs.detectedBalances.map { acc ->
                if (acc.sender == sender) acc.copy(reason = newReason) else acc
            }
            preferencesRepository.setDetectedBalances(updated)
            _accountHistory.update { history ->
                history?.let { h ->
                    h.copy(
                        latestBalances = h.latestBalances.map { acc ->
                            if (acc.sender == sender) acc.copy(reason = newReason) else acc
                        }
                    )
                }
            }
        }
    }

    fun refreshBalances(context: android.content.Context) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val balances = com.keneni.finance.sms.SmsInboxScanner.scanLatestBalances(context)
            if (balances.isNotEmpty()) {
                preferencesRepository.setDetectedBalances(balances)
            }
        }
    }


    fun previousMonth() {
        selectedMonthFlow.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        selectedMonthFlow.update { it.plusMonths(1) }
    }

    fun saveTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            repository.saveTransaction(transaction)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    fun loadStudentDemoData() {
        viewModelScope.launch {
            repository.loadStudentDemoData()
        }
    }

    companion object {
        fun computeDashboard(
            month: YearMonth,
            currencyCode: String,
            rawAllTxs: List<TransactionWithCategory>,
            pendingCount: Int,
            allBudgets: List<BudgetEntity> = emptyList(),
            allCats: List<CategoryEntity> = emptyList(),
            hasPromptedSmsPermissions: Boolean = false,
            detectedBalances: List<com.keneni.finance.sms.DetectedAccountBalance> = emptyList(),
            smsMovements: List<com.keneni.finance.sms.AccountMovement> = emptyList(),
            historyLatestBalances: List<com.keneni.finance.sms.DetectedAccountBalance> = emptyList(),
            userName: String = "",
            hasCompletedNamePrompt: Boolean = false,
            languageCode: String = "en",
            hasChosenLanguage: Boolean = false,
            hasCompletedHowToUseGuide: Boolean = false,
            isTotalBalanceHidden: Boolean = false,
            hiddenAccountIds: Set<String> = emptySet()
        ): DashboardUiState {
            val allTxs = rawAllTxs.filter { it.transaction.isApproved }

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
            val monthBudgets = allBudgets.filter { it.yearMonth == monthKey }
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
            val homeDailySummary = com.keneni.finance.ui.util.DailyTransactionsRanker.computeHomeDailySummary(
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
                allApprovedTransactions = allTxs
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
    val pendingSms: List<PendingSmsEntity> = emptyList()
)

class TransactionsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val filterStateFlow = MutableStateFlow(ActivityFilterState())

    val uiState: StateFlow<TransactionsUiState> = combine(
        preferencesRepository.userPreferences,
        repository.allTransactions,
        repository.allCategories,
        repository.allPendingSms,
        filterStateFlow
    ) { prefs, allTxs, allCats, pendingList, filters ->
        val approved = filterApprovedChronological(allTxs)
        val availableCats = ActivityFilterEngine.availableReasonCategories(approved)
        // If selected category was deleted/no longer exists, clear only that chip cleanly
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
            pendingSms = pendingList
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TransactionsUiState()
    )

    fun setSearchQuery(query: String) {
        filterStateFlow.update { it.copy(searchQuery = query) }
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
        filterStateFlow.value = ActivityFilterState()
    }

    fun saveTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            repository.saveTransaction(transaction)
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
    val categories: List<CategoryEntity> = emptyList()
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
        preferencesRepository.userPreferences,
        repository.allTransactions,
        repository.allCategories
    ) { (period, scope, reviewDate), prefs, rawAllTxs, allCats ->
        val available = StatisticsAnalyticsCalculator.availableAccountScopes(rawAllTxs, prefs.detectedBalances)
        val effectiveScope = if (scope in available) scope else StatisticsAccountScope.AllAccounts
        computeStatistics(
            period = period,
            referenceMonth = YearMonth.now(),
            currencyCode = prefs.currencyCode,
            rawAllTransactions = rawAllTxs,
            categories = allCats,
            referenceDate = LocalDate.now(),
            selectedDailyReviewDate = reviewDate,
            accountScope = effectiveScope,
            detectedBalances = prefs.detectedBalances
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsUiState()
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
        viewModelScope.launch {
            repository.saveTransaction(transaction)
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
            detectedBalances: List<DetectedAccountBalance> = emptyList()
        ): AnalyticsUiState {
            val allApproved = rawAllTransactions.filter { it.transaction.isApproved }
            val availableScopes = StatisticsAnalyticsCalculator.availableAccountScopes(allApproved, detectedBalances)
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

            // Primary "Spending by Category" grouping uses Reason Categories (Coffee, Internet, Transport, etc.)
            val spendingReasonSlices = StatisticsAnalyticsCalculator.computeSpendingByReason(periodExpenses)
            val categoryCounts = mutableMapOf<Long, Int>()
            val expenseSlices = spendingReasonSlices.mapIndexed { idx, reasonSlice ->
                val sliceId = reasonSlice.categoryId?.takeIf { id ->
                    // Ensure unique slice IDs when multiple distinct reasons share a legacy categoryId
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
                categories = categories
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
        selectedMonthFlow,
        preferencesRepository.userPreferences,
        repository.allBudgets,
        repository.allTransactions,
        repository.allCategories
    ) { month, prefs, allBudgets, allTxs, allCats ->
        val monthKey = month.toString()
        val monthBudgets = allBudgets.filter { it.yearMonth == monthKey }
        val overallBudget = monthBudgets.firstOrNull {
            it.categoryId == BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
        }

        val monthExpenses = allTxs.filter {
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
    }.stateIn(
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
        viewModelScope.launch {
            repository.upsertBudget(monthKey, categoryId, limitAmount)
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
        selectedTypeFlow,
        repository.allCategories,
        repository.allTransactions,
        preferencesRepository.userPreferences,
        pendingErrorFlow
    ) { selectedType, allCats, allTxs, prefs, editError ->
        val catIdByKey = allCats.associate { (it.name.trim().lowercase() to it.type) to it.id }
        val counts = mutableMapOf<Long, Int>()
        val totals = mutableMapOf<Long, Double>()
        for (item in allTxs) {
            val tx = item.transaction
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
    }.stateIn(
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
    val notifications: StateFlow<List<com.keneni.finance.data.local.entity.NotificationEntity>> =
        repository.allNotifications.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val unreadCount: StateFlow<Int> =
        repository.unreadNotificationCount.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    fun markAllRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
        }
    }

    fun markRead(id: Long) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }
}
