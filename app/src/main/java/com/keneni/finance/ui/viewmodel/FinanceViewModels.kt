package com.keneni.finance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.ui.components.CategorySlice
import com.keneni.finance.ui.components.MonthlyChartPoint
import com.keneni.finance.ui.util.FinanceFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

// ---------------- Shared App Settings & Data Actions ----------------

data class SettingsUiState(
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val isDarkTheme: Boolean = true,
    val transactionCount: Int = 0,
    val categoryCount: Int = 0,
    val budgetCount: Int = 0
)

class AppSettingsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.userPreferences,
        repository.allTransactions,
        repository.allCategories,
        repository.allBudgets
    ) { prefs, txs, cats, budgets ->
        SettingsUiState(
            currencyCode = prefs.currencyCode,
            isDarkTheme = prefs.isDarkTheme,
            transactionCount = txs.size,
            categoryCount = cats.size,
            budgetCount = budgets.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setCurrencyCode(code: String) {
        viewModelScope.launch {
            preferencesRepository.setCurrencyCode(code)
        }
    }

    fun setDarkTheme(isDark: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDarkTheme(isDark)
        }
    }

    fun loadStudentDemoData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.loadStudentDemoData()
            onComplete()
        }
    }

    fun clearAllUserData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearAllUserData()
            onComplete()
        }
    }

    suspend fun generateCsvExport(): String =
        repository.generateCsvExport(uiState.value.currencyCode)

    suspend fun generateJsonBackup(): String =
        repository.generateJsonBackup()

    suspend fun restoreJsonBackup(jsonContent: String): Result<Int> =
        repository.restoreFromJsonBackup(jsonContent)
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
    val incomeThisMonth: Double = 0.0,
    val expensesThisMonth: Double = 0.0,
    val recentTransactions: List<TransactionWithCategory> = emptyList(),
    val last6MonthsChart: List<MonthlyChartPoint> = emptyList(),
    val overallBudgetLimit: Double = 0.0,
    val overallBudgetSpent: Double = 0.0,
    val topCategoryBudgets: List<CategoryBudgetProgress> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val hasAnyTransactions: Boolean = false,
    val pendingSmsCount: Int = 0
)

class DashboardViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())

    val uiState: StateFlow<DashboardUiState> = combine(
        selectedMonthFlow,
        preferencesRepository.userPreferences,
        repository.allTransactions,
        repository.allBudgets,
        repository.allCategories
    ) { month, prefs, allTxs, allBudgets, allCats ->
        val totalIncomeAll = allTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val totalExpenseAll = allTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }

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

        DashboardUiState(
            selectedMonth = month,
            currencyCode = prefs.currencyCode,
            totalBalance = totalIncomeAll - totalExpenseAll,
            incomeThisMonth = monthIncome,
            expensesThisMonth = monthExpense,
            recentTransactions = allTxs.take(5),
            last6MonthsChart = chartPoints,
            overallBudgetLimit = overallBudget?.limitAmount ?: 0.0,
            overallBudgetSpent = monthExpense,
            topCategoryBudgets = categoryBudgets,
            categories = allCats,
            hasAnyTransactions = allTxs.isNotEmpty()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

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
}

// ---------------- Transactions ----------------

enum class DateFilterOption(val label: String) {
    ALL("All Time"),
    THIS_MONTH("This Month"),
    LAST_30_DAYS("Last 30 Days"),
    LAST_MONTH("Last Month")
}

data class TransactionsFilterState(
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val dateFilter: DateFilterOption = DateFilterOption.ALL,
    val categoryIdFilter: Long? = null
)

data class TransactionsUiState(
    val filter: TransactionsFilterState = TransactionsFilterState(),
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val transactions: List<TransactionWithCategory> = emptyList(),
    val groupedTransactions: Map<String, List<TransactionWithCategory>> = emptyMap(),
    val filteredIncomeTotal: Double = 0.0,
    val filteredExpenseTotal: Double = 0.0,
    val categories: List<CategoryEntity> = emptyList(),
    val totalCountInDb: Int = 0
)

class TransactionsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val filterFlow = MutableStateFlow(TransactionsFilterState())

    val uiState: StateFlow<TransactionsUiState> = combine(
        filterFlow,
        preferencesRepository.userPreferences,
        repository.allTransactions,
        repository.allCategories
    ) { filter, prefs, allTxs, allCats ->
        val today = LocalDate.now()
        val currentYm = YearMonth.from(today)
        val lastYm = currentYm.minusMonths(1)
        val query = filter.searchQuery.trim().lowercase()

        val filtered = allTxs.filter { item ->
            val tx = item.transaction
            val matchesQuery = query.isEmpty() ||
                tx.title.lowercase().contains(query) ||
                tx.note.lowercase().contains(query) ||
                tx.paymentMethod.lowercase().contains(query) ||
                (item.category?.name?.lowercase()?.contains(query) == true)

            val matchesType = filter.typeFilter == null || tx.type == filter.typeFilter
            val matchesCategory = filter.categoryIdFilter == null || tx.categoryId == filter.categoryIdFilter

            val txDate = FinanceFormatters.toLocalDate(tx.dateEpochMillis)
            val matchesDate = when (filter.dateFilter) {
                DateFilterOption.ALL -> true
                DateFilterOption.THIS_MONTH -> YearMonth.from(txDate) == currentYm
                DateFilterOption.LAST_30_DAYS -> !txDate.isBefore(today.minusDays(30))
                DateFilterOption.LAST_MONTH -> YearMonth.from(txDate) == lastYm
            }

            matchesQuery && matchesType && matchesCategory && matchesDate
        }

        val grouped = filtered.groupBy { item ->
            FinanceFormatters.formatRelativeDateHeader(item.transaction.dateEpochMillis)
        }

        TransactionsUiState(
            filter = filter,
            currencyCode = prefs.currencyCode,
            transactions = filtered,
            groupedTransactions = grouped,
            filteredIncomeTotal = filtered
                .filter { it.transaction.type == TransactionType.INCOME }
                .sumOf { it.transaction.amount },
            filteredExpenseTotal = filtered
                .filter { it.transaction.type == TransactionType.EXPENSE }
                .sumOf { it.transaction.amount },
            categories = allCats,
            totalCountInDb = allTxs.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TransactionsUiState()
    )

    fun updateSearch(query: String) {
        filterFlow.update { it.copy(searchQuery = query) }
    }

    fun setTypeFilter(type: TransactionType?) {
        filterFlow.update { it.copy(typeFilter = type) }
    }

    fun setDateFilter(dateFilter: DateFilterOption) {
        filterFlow.update { it.copy(dateFilter = dateFilter) }
    }

    fun setCategoryFilter(categoryId: Long?) {
        filterFlow.update { it.copy(categoryIdFilter = categoryId) }
    }

    fun clearFilters() {
        filterFlow.value = TransactionsFilterState()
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
}

// ---------------- Analytics ----------------

data class AnalyticsUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val breakdownType: TransactionType = TransactionType.EXPENSE,
    val monthlyIncome: Double = 0.0,
    val monthlyExpense: Double = 0.0,
    val netSavings: Double = 0.0,
    val savingsRatePercent: Int = 0,
    val categorySlices: List<CategorySlice> = emptyList(),
    val last6MonthsTrend: List<MonthlyChartPoint> = emptyList(),
    val previousMonthIncome: Double = 0.0,
    val previousMonthExpense: Double = 0.0,
    val incomeDeltaPercent: Double? = null,
    val expenseDeltaPercent: Double? = null,
    val averageDailyExpense: Double = 0.0
)

class AnalyticsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val breakdownTypeFlow = MutableStateFlow(TransactionType.EXPENSE)

    val uiState: StateFlow<AnalyticsUiState> = combine(
        selectedMonthFlow,
        breakdownTypeFlow,
        preferencesRepository.userPreferences,
        repository.allTransactions
    ) { month, breakdownType, prefs, allTxs ->
        val monthTxs = allTxs.filter { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == month }
        val prevMonth = month.minusMonths(1)
        val prevTxs = allTxs.filter { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == prevMonth }

        val monthIncome = monthTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val monthExpense = monthTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }

        val prevIncome = prevTxs
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val prevExpense = prevTxs
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }

        val netSavings = monthIncome - monthExpense
        val savingsRate = if (monthIncome > 0.0) {
            ((netSavings / monthIncome) * 100.0).toInt().coerceIn(-100, 100)
        } else {
            0
        }

        val breakdownTxs = monthTxs.filter { it.transaction.type == breakdownType }
        val breakdownTotal = breakdownTxs.sumOf { it.transaction.amount }

        val slices = breakdownTxs
            .groupBy { it.transaction.categoryId }
            .map { (catId, list) ->
                val cat = list.firstNotNullOfOrNull { it.category }
                val sum = list.sumOf { it.transaction.amount }
                CategorySlice(
                    categoryId = catId,
                    name = cat?.name ?: "Other",
                    iconKey = cat?.iconKey ?: "other_expense",
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    amount = sum,
                    percentage = if (breakdownTotal > 0.0) ((sum / breakdownTotal) * 100.0).toFloat() else 0f
                )
            }
            .sortedByDescending { it.amount }

        val trendPoints = (5 downTo 0).map { offset ->
            val ym = month.minusMonths(offset.toLong())
            val ymTxs = allTxs.filter { FinanceFormatters.toYearMonth(it.transaction.dateEpochMillis) == ym }
            MonthlyChartPoint(
                yearMonth = ym,
                income = ymTxs.filter { it.transaction.type == TransactionType.INCOME }.sumOf { it.transaction.amount },
                expense = ymTxs.filter { it.transaction.type == TransactionType.EXPENSE }.sumOf { it.transaction.amount }
            )
        }

        val daysElapsed = if (month == YearMonth.now()) {
            LocalDate.now().dayOfMonth.coerceAtLeast(1)
        } else {
            month.lengthOfMonth()
        }

        AnalyticsUiState(
            selectedMonth = month,
            currencyCode = prefs.currencyCode,
            breakdownType = breakdownType,
            monthlyIncome = monthIncome,
            monthlyExpense = monthExpense,
            netSavings = netSavings,
            savingsRatePercent = savingsRate,
            categorySlices = slices,
            last6MonthsTrend = trendPoints,
            previousMonthIncome = prevIncome,
            previousMonthExpense = prevExpense,
            incomeDeltaPercent = FinanceFormatters.calculatePercentDelta(monthIncome, prevIncome),
            expenseDeltaPercent = FinanceFormatters.calculatePercentDelta(monthExpense, prevExpense),
            averageDailyExpense = monthExpense / daysElapsed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsUiState()
    )

    fun previousMonth() {
        selectedMonthFlow.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        selectedMonthFlow.update { it.plusMonths(1) }
    }

    fun setBreakdownType(type: TransactionType) {
        breakdownTypeFlow.value = type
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
    val selectedType: TransactionType = TransactionType.EXPENSE,
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val transactionCounts: Map<Long, Int> = emptyMap()
) {
    val activeCategories: List<CategoryEntity>
        get() = if (selectedType == TransactionType.INCOME) incomeCategories else expenseCategories
}

class CategoriesViewModel(
    private val repository: FinanceRepository
) : ViewModel() {
    private val selectedTypeFlow = MutableStateFlow(TransactionType.EXPENSE)

    val uiState: StateFlow<CategoriesUiState> = combine(
        selectedTypeFlow,
        repository.allCategories,
        repository.allTransactions
    ) { selectedType, allCats, allTxs ->
        val counts = allTxs.groupingBy { it.transaction.categoryId }.eachCount()
        CategoriesUiState(
            selectedType = selectedType,
            incomeCategories = allCats.filter { it.type == TransactionType.INCOME },
            expenseCategories = allCats.filter { it.type == TransactionType.EXPENSE },
            transactionCounts = counts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CategoriesUiState()
    )

    fun selectType(type: TransactionType) {
        selectedTypeFlow.value = type
    }

    fun saveCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.saveCategory(category)
        }
    }

    fun deleteCustomCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCustomCategory(category)
        }
    }
}
