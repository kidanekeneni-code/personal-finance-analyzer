package com.keneni.finance.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.components.PaynoBottomBar
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.screens.AnalyticsRoute
import com.keneni.finance.ui.screens.CategoriesRoute
import com.keneni.finance.ui.screens.DashboardRoute
import com.keneni.finance.ui.screens.HowToUseGuideScreen
import com.keneni.finance.ui.screens.SavingsRoute
import com.keneni.finance.ui.screens.SettingsRoute
import com.keneni.finance.ui.screens.TransactionsRoute
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathOrangePrimary
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.CategoriesViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory
import com.keneni.finance.ui.viewmodel.SavingsViewModel
import com.keneni.finance.ui.viewmodel.TransactionsViewModel
import kotlinx.coroutines.launch

enum class FinanceTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = "home",
        label = "Home",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    ACTIVITY(
        route = "activity",
        label = "Activity",
        selectedIcon = Icons.Rounded.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet
    ),
    STATISTICS(
        route = "statistics",
        label = "Statistics",
        selectedIcon = Icons.Rounded.PieChart,
        unselectedIcon = Icons.Outlined.PieChartOutline
    )
}

const val ROUTE_SETTINGS = "settings"

sealed class DetailDestination {
    data class Account(
        val sender: com.keneni.finance.sms.SmsBankSender,
        val accountKey: String = sender.name,
        val displayName: String = sender.displayName,
        val iconKey: String? = null,
        val colorHex: Long? = null
    ) : DetailDestination()
    object Total : DetailDestination()
    data class DailyTransactions(
        val initialDateEpochDay: Long,
        val initialPeriod: com.keneni.finance.ui.util.HomeTransactionsPeriod = com.keneni.finance.ui.util.HomeTransactionsPeriod.DAILY,
        val initialFilter: com.keneni.finance.ui.util.DailyFilterType = com.keneni.finance.ui.util.DailyFilterType.EXPENSES
    ) : DetailDestination()
    data class TrendingList(
        val initialPeriod: com.keneni.finance.ui.util.HomeTransactionsPeriod = com.keneni.finance.ui.util.HomeTransactionsPeriod.DAILY,
        val initialFilter: com.keneni.finance.ui.util.DailyFilterType = com.keneni.finance.ui.util.DailyFilterType.EXPENSES
    ) : DetailDestination()
    data class Savings(
        val initialResultGoalId: Long? = null
    ) : DetailDestination()
    object Preservation : DetailDestination()
}

/**
 * Deterministic navigation state machine replacing fragile NavController stack transitions.
 */
class FinanceNavigationState(
    initialTab: FinanceTab = FinanceTab.HOME,
    initialSettingsOpen: Boolean = false,
    initialGuideOpen: Boolean = false,
    initialCategoriesOpen: Boolean = false,
    initialNotificationsOpen: Boolean = false,
    initialPreviousTab: FinanceTab = FinanceTab.HOME,
    initialDetail: DetailDestination? = null
) {
    var selectedTab by mutableStateOf(initialTab)
    var isSettingsOpen by mutableStateOf(initialSettingsOpen)
    var isGuideOpen by mutableStateOf(initialGuideOpen)
    var isCategoriesOpen by mutableStateOf(initialCategoriesOpen)
    var isNotificationsOpen by mutableStateOf(initialNotificationsOpen)
    var previousTabBeforeSettings by mutableStateOf(initialPreviousTab)
    var currentDetail by mutableStateOf<DetailDestination?>(initialDetail)
    var pendingStatisticsCategoryId by mutableStateOf<Long?>(null)
    var pendingStatisticsReasonLabel by mutableStateOf<String?>(null)
    var pendingEditCategoryName by mutableStateOf<String?>(null)
    var pendingEditCategoryType by mutableStateOf<TransactionType?>(null)
    var pendingOpenManualImport by mutableStateOf(false)

    fun selectTab(tab: FinanceTab) {
        currentDetail = null
        isGuideOpen = false
        isCategoriesOpen = false
        isSettingsOpen = false
        isNotificationsOpen = false
        pendingEditCategoryName = null
        pendingEditCategoryType = null
        selectedTab = tab
    }

    fun openStatisticsForCategory(categoryId: Long?) {
        currentDetail = null
        isGuideOpen = false
        isCategoriesOpen = false
        isSettingsOpen = false
        isNotificationsOpen = false
        pendingStatisticsReasonLabel = null
        pendingStatisticsCategoryId = categoryId
        selectedTab = FinanceTab.STATISTICS
    }

    fun openStatisticsForReason(reasonLabel: String) {
        currentDetail = null
        isGuideOpen = false
        isCategoriesOpen = false
        isSettingsOpen = false
        isNotificationsOpen = false
        pendingStatisticsCategoryId = null
        pendingStatisticsReasonLabel = reasonLabel
        selectedTab = FinanceTab.STATISTICS
    }

    fun consumePendingStatisticsCategory() {
        pendingStatisticsCategoryId = null
        pendingStatisticsReasonLabel = null
    }

    fun openSettings(openManualImport: Boolean = false) {
        currentDetail = null
        isGuideOpen = false
        isCategoriesOpen = false
        isNotificationsOpen = false
        pendingOpenManualImport = openManualImport
        previousTabBeforeSettings = selectedTab
        isSettingsOpen = true
    }

    fun consumePendingOpenManualImport() {
        pendingOpenManualImport = false
    }

    fun closeSettings() {
        isGuideOpen = false
        isCategoriesOpen = false
        pendingOpenManualImport = false
        isSettingsOpen = false
        selectedTab = previousTabBeforeSettings
    }

    fun openHowToUseGuide() {
        currentDetail = null
        isCategoriesOpen = false
        isGuideOpen = true
    }

    fun closeHowToUseGuide() {
        isGuideOpen = false
    }

    fun openCategories(
        editCategoryName: String? = null,
        editCategoryType: TransactionType? = null
    ) {
        pendingEditCategoryName = editCategoryName
        pendingEditCategoryType = editCategoryType
        isGuideOpen = false
        isNotificationsOpen = false
        isCategoriesOpen = true
    }

    fun closeCategories() {
        isCategoriesOpen = false
        pendingEditCategoryName = null
        pendingEditCategoryType = null
    }

    fun openNotifications() {
        currentDetail = null
        isGuideOpen = false
        isCategoriesOpen = false
        isSettingsOpen = false
        isNotificationsOpen = true
    }

    fun closeNotifications() {
        isNotificationsOpen = false
    }

    fun openDetail(destination: DetailDestination) {
        currentDetail = destination
    }

    fun closeDetail() {
        currentDetail = null
    }

    /**
     * Handles system back press. Returns true if back event was handled internally,
     * false if it should trigger standard app exit.
     */
    fun handleBack(): Boolean {
        return when {
            isCategoriesOpen -> {
                closeCategories()
                true
            }
            currentDetail != null -> {
                currentDetail = null
                true
            }
            isGuideOpen -> {
                closeHowToUseGuide()
                true
            }
            isSettingsOpen -> {
                closeSettings()
                true
            }
            isNotificationsOpen -> {
                closeNotifications()
                true
            }
            selectedTab != FinanceTab.HOME -> {
                selectedTab = FinanceTab.HOME
                true
            }
            else -> false
        }
    }

    companion object {
        val Saver: Saver<FinanceNavigationState, Any> = listSaver(
            save = {
                listOf(
                    it.selectedTab.name,
                    it.isSettingsOpen,
                    it.isNotificationsOpen,
                    it.previousTabBeforeSettings.name,
                    it.isGuideOpen,
                    it.isCategoriesOpen
                )
            },
            restore = { saved ->
                FinanceNavigationState(
                    initialTab = runCatching { FinanceTab.valueOf(saved[0] as String) }.getOrDefault(FinanceTab.HOME),
                    initialSettingsOpen = saved[1] as? Boolean ?: false,
                    initialNotificationsOpen = saved[2] as? Boolean ?: false,
                    initialPreviousTab = runCatching { FinanceTab.valueOf(saved[3] as String) }.getOrDefault(FinanceTab.HOME),
                    initialGuideOpen = saved.getOrNull(4) as? Boolean ?: false,
                    initialCategoriesOpen = saved.getOrNull(5) as? Boolean ?: false
                )
            }
        )
    }
}

@Composable
fun FinanceAppShell(
    viewModelFactory: FinanceViewModelFactory,
    settingsViewModel: AppSettingsViewModel,
    navState: FinanceNavigationState = rememberSaveable(saver = FinanceNavigationState.Saver) {
        FinanceNavigationState()
    },
    pendingOpenAccountCandidates: Boolean = false,
    pendingOpenSavingsGoalId: Long? = null,
    pendingOpenVerifyReasonQueue: Boolean = false,
    pendingOpenPreservation: Boolean = false,
    onConsumeDeepLinks: () -> Unit = {}
) {
    // Intercept back button when categories, detail, guide, settings, notifications open, or not on Home
    BackHandler(enabled = navState.isCategoriesOpen || navState.currentDetail != null || navState.isGuideOpen || navState.isSettingsOpen || navState.isNotificationsOpen || navState.selectedTab != FinanceTab.HOME) {
        navState.handleBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val dashboardViewModel: DashboardViewModel = viewModel(factory = viewModelFactory)
    val transactionsViewModel: TransactionsViewModel = viewModel(factory = viewModelFactory)
    val analyticsViewModel: AnalyticsViewModel = viewModel(factory = viewModelFactory)
    val categoriesViewModel: CategoriesViewModel = viewModel(factory = viewModelFactory)
    val notificationsViewModel: com.keneni.finance.ui.viewmodel.NotificationsViewModel = viewModel(factory = viewModelFactory)
    val savingsViewModel: SavingsViewModel = viewModel(factory = viewModelFactory)

    LaunchedEffect(Unit) {
        savingsViewModel.checkGoalOutcomes(context)
        dashboardViewModel.checkDuePreservations(context)
    }

    var openVerifyQueueRequested by remember { mutableStateOf(false) }

    LaunchedEffect(pendingOpenAccountCandidates, pendingOpenSavingsGoalId, pendingOpenVerifyReasonQueue, pendingOpenPreservation) {
        if (pendingOpenPreservation) {
            navState.selectTab(FinanceTab.HOME)
            navState.openDetail(DetailDestination.Preservation)
            onConsumeDeepLinks()
        } else if (pendingOpenSavingsGoalId != null && pendingOpenSavingsGoalId > 0L) {
            navState.selectTab(FinanceTab.HOME)
            navState.openDetail(DetailDestination.Savings(initialResultGoalId = pendingOpenSavingsGoalId))
            onConsumeDeepLinks()
        } else if (pendingOpenAccountCandidates) {
            dashboardViewModel.resetDismissedCandidatesForDeepLink()
            navState.selectTab(FinanceTab.HOME)
            onConsumeDeepLinks()
        } else if (pendingOpenVerifyReasonQueue) {
            openVerifyQueueRequested = true
            navState.selectTab(FinanceTab.HOME)
            onConsumeDeepLinks()
        }
    }

    val dashboardUiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val v121 = com.keneni.finance.ui.util.LocalV121Strings.current
    var showAddSheet by remember { mutableStateOf(false) }

    if (showAddSheet) {
        TransactionEditorSheet(
            categories = dashboardUiState.categories,
            currencyCode = dashboardUiState.currencyCode,
            existingTransaction = null,
            simProfiles = dashboardUiState.allSimProfiles,
            activeSimProfileId = dashboardUiState.activeSimProfileId,
            onDismiss = { showAddSheet = false },
            onSave = { tx ->
                dashboardViewModel.saveTransaction(tx)
                showAddSheet = false
                if (tx.type == TransactionType.EXPENSE && tx.amount > 0.0) {
                    val simId = if (tx.id == 0L && tx.simProfileId == com.keneni.finance.data.local.entity.SimProfileEntity.MAIN_SIM_ID) {
                        dashboardUiState.activeSimProfileId
                    } else {
                        tx.simProfileId
                    }
                    val warning = com.keneni.finance.ui.util.PreservationCalculator.evaluateSpendWarning(
                        expenseAmount = tx.amount,
                        currentBalance = dashboardUiState.preservationSummary.totalBalance.takeIf {
                            dashboardUiState.detectedBalances.isNotEmpty()
                        },
                        allPreservations = dashboardUiState.allPreservedMoney,
                        simProfileId = simId,
                        accountKey = tx.accountKey
                    )
                    if (warning.shouldWarn) {
                        val freeLeftText = if (dashboardUiState.isTotalBalanceHidden) {
                            v121.hiddenMask
                        } else {
                            com.keneni.finance.ui.util.FinanceFormatters.formatMoney(
                                warning.remainingFreeAfterSpend,
                                dashboardUiState.currencyCode
                            )
                        }
                        val preservedText = if (dashboardUiState.isTotalBalanceHidden) {
                            v121.hiddenMask
                        } else {
                            com.keneni.finance.ui.util.FinanceFormatters.formatMoney(
                                warning.preservedTotal,
                                dashboardUiState.currencyCode
                            )
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                message = v121.spendWarningMessage(warning.primaryReason, freeLeftText, preservedText),
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            },
            onDelete = null
        )
    }

    val fadeMs = LocalRichPathTokens.current.motion.fadeDurationMs
    val strings = LocalStrings.current

    PaynoBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            if (useNavigationRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (!navState.isCategoriesOpen && !navState.isGuideOpen && !navState.isSettingsOpen && !navState.isNotificationsOpen && navState.currentDetail == null) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            FinanceTab.entries.forEach { tab ->
                                val selected = navState.selectedTab == tab
                                val tabLabel = strings.navLabel(tab.route)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navState.selectTab(tab) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                        VerticalDivider(color = LocalFinanceColors.current.cardBorder)
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        FinanceContentArea(
                            navState = navState,
                            dashboardViewModel = dashboardViewModel,
                            transactionsViewModel = transactionsViewModel,
                            analyticsViewModel = analyticsViewModel,
                            categoriesViewModel = categoriesViewModel,
                            settingsViewModel = settingsViewModel,
                            notificationsViewModel = notificationsViewModel,
                            savingsViewModel = savingsViewModel,
                            openVerifyQueueRequested = openVerifyQueueRequested,
                            onConsumeVerifyQueueRequest = { openVerifyQueueRequested = false },
                            snackbarHostState = snackbarHostState,
                            scope = scope,
                            fadeMs = fadeMs
                        )
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(12.dp)
                        )
                    }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!navState.isCategoriesOpen && !navState.isGuideOpen && !navState.isSettingsOpen && !navState.isNotificationsOpen && navState.currentDetail == null) {
                            PaynoBottomBar(
                                selectedTab = navState.selectedTab,
                                onSelectTab = { navState.selectTab(it) },
                                onAddClick = { showAddSheet = true },
                                onOpenSettings = { navState.openSettings() }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(innerPadding)
                    ) {
                        FinanceContentArea(
                            navState = navState,
                            dashboardViewModel = dashboardViewModel,
                            transactionsViewModel = transactionsViewModel,
                            analyticsViewModel = analyticsViewModel,
                            categoriesViewModel = categoriesViewModel,
                            settingsViewModel = settingsViewModel,
                            notificationsViewModel = notificationsViewModel,
                            savingsViewModel = savingsViewModel,
                            openVerifyQueueRequested = openVerifyQueueRequested,
                            onConsumeVerifyQueueRequest = { openVerifyQueueRequested = false },
                            snackbarHostState = snackbarHostState,
                            scope = scope,
                            fadeMs = fadeMs
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceContentArea(
    navState: FinanceNavigationState,
    dashboardViewModel: DashboardViewModel,
    transactionsViewModel: TransactionsViewModel,
    analyticsViewModel: AnalyticsViewModel,
    categoriesViewModel: CategoriesViewModel,
    settingsViewModel: AppSettingsViewModel,
    notificationsViewModel: com.keneni.finance.ui.viewmodel.NotificationsViewModel,
    savingsViewModel: SavingsViewModel,
    openVerifyQueueRequested: Boolean = false,
    onConsumeVerifyQueueRequest: () -> Unit = {},
    snackbarHostState: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
    fadeMs: Int
) {
    val currentDetail = navState.currentDetail
    val context = androidx.compose.ui.platform.LocalContext.current
    val v114 = LocalV114Strings.current
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val unreadNotifCount by notificationsViewModel.unreadCount.collectAsStateWithLifecycle()

    if (navState.isCategoriesOpen) {
        CategoriesRoute(
            viewModel = categoriesViewModel,
            onNavigateBack = { navState.closeCategories() },
            initialEditCategoryName = navState.pendingEditCategoryName,
            initialEditCategoryType = navState.pendingEditCategoryType
        )
    } else if (currentDetail != null) {
        val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
        val history by dashboardViewModel.accountHistory.collectAsStateWithLifecycle()
        when (currentDetail) {
            is DetailDestination.Account -> {
                val isCustom = currentDetail.accountKey.startsWith("CUSTOM_", ignoreCase = true)
                val accBalance = uiState.detectedBalances.firstOrNull {
                    it.canonicalAccountKey.equals(currentDetail.accountKey, ignoreCase = true)
                }
                val historyPoints = if (isCustom) {
                    history?.customBalanceHistory?.get(currentDetail.accountKey) ?: emptyList()
                } else {
                    history?.balanceHistory?.get(currentDetail.sender) ?: emptyList()
                }
                val movements = if (isCustom) {
                    history?.customRecentMovements?.get(currentDetail.accountKey) ?: emptyList()
                } else {
                    history?.recentMovements?.get(currentDetail.sender) ?: emptyList()
                }
                com.keneni.finance.ui.screens.AccountDetailScreen(
                    sender = currentDetail.sender,
                    currencyCode = uiState.currencyCode,
                    accountBalance = accBalance,
                    historyPoints = historyPoints,
                    movements = movements,
                    allTransactions = uiState.allApprovedTransactions,
                    categories = uiState.categories,
                    onNavigateBack = { navState.closeDetail() },
                    onUpdateReason = { newReason ->
                        dashboardViewModel.updateAccountReasonByKey(currentDetail.accountKey, newReason, context)
                    },
                    onSaveTransaction = dashboardViewModel::saveTransaction,
                    onDeleteTransaction = dashboardViewModel::deleteTransaction,
                    allSimProfiles = uiState.allSimProfiles,
                    activeSimProfile = uiState.activeSimProfile,
                    onMoveAccountToSim = { targetSimId ->
                        dashboardViewModel.moveAccountKeyToSim(
                            sourceSimProfileId = uiState.activeSimProfileId,
                            accountKey = currentDetail.accountKey,
                            displayName = currentDetail.displayName,
                            targetSimProfileId = targetSimId
                        )
                    },
                    onDeleteAccountCard = { deleteTxs ->
                        val simId = uiState.activeSimProfileId
                        val accKey = currentDetail.accountKey
                        val accName = currentDetail.displayName
                        navState.closeDetail()
                        scope.launch {
                            val res = dashboardViewModel.deleteSimAccountCard(
                                simProfileId = simId,
                                accountKey = accKey,
                                displayName = accName,
                                deleteTransactions = deleteTxs
                            )
                            res.onSuccess { snapshot ->
                                val action = snackbarHostState.showSnackbar(
                                    message = v114.accountDeletedUndoToast,
                                    actionLabel = v114.undoLabel,
                                    duration = SnackbarDuration.Long
                                )
                                if (action == SnackbarResult.ActionPerformed) {
                                    dashboardViewModel.restoreDeletedAccount(snapshot)
                                    snackbarHostState.showSnackbar(v114.accountRestoredToast)
                                }
                            }
                        }
                    },
                    accountKey = currentDetail.accountKey,
                    accountDisplayName = currentDetail.displayName,
                    customIconKey = currentDetail.iconKey,
                    customColorHex = currentDetail.colorHex,
                    preservedAmountForAccount = com.keneni.finance.ui.util.PreservationCalculator.totalPreservedAmount(
                        allPreservations = uiState.allPreservedMoney,
                        simProfileId = uiState.activeSimProfileId,
                        accountKey = currentDetail.accountKey
                    ),
                    isBalanceHidden = accBalance?.let { uiState.isAccountHidden(it) } ?: uiState.isTotalBalanceHidden
                )
            }
            DetailDestination.Total -> {
                val allSmsMovements = history?.recentMovements?.values?.flatten().orEmpty() +
                    history?.customRecentMovements?.values?.flatten().orEmpty()
                val allBalanceHistory = history?.balanceHistory?.values?.flatten().orEmpty() +
                    history?.customBalanceHistory?.values?.flatten().orEmpty()
                com.keneni.finance.ui.screens.TotalDetailScreen(
                    totalBalance = uiState.totalBalance,
                    monthlyIncome = uiState.incomeThisMonth,
                    monthlyExpense = uiState.expensesThisMonth,
                    currencyCode = uiState.currencyCode,
                    detectedBalances = uiState.detectedBalances,
                    balanceBreakdownText = uiState.balanceBreakdownText,
                    allTransactions = uiState.allApprovedTransactions,
                    categories = uiState.categories,
                    allSmsMovements = allSmsMovements,
                    allBalanceHistory = allBalanceHistory,
                    onNavigateBack = { navState.closeDetail() },
                    onSelectAccount = { account ->
                        navState.openDetail(
                            DetailDestination.Account(
                                sender = account.sender,
                                accountKey = account.canonicalAccountKey,
                                displayName = account.accountDisplayName,
                                iconKey = account.customIconKey,
                                colorHex = account.customColorHex
                            )
                        )
                    },
                    onSaveTransaction = dashboardViewModel::saveTransaction,
                    onDeleteTransaction = dashboardViewModel::deleteTransaction
                )
            }
            is DetailDestination.DailyTransactions -> {
                com.keneni.finance.ui.screens.DailyTransactionsScreen(
                    allTransactions = uiState.allApprovedTransactions,
                    categories = uiState.categories,
                    currencyCode = uiState.currencyCode,
                    isDarkTheme = settingsState.isDarkTheme,
                    initialDate = java.time.LocalDate.ofEpochDay(currentDetail.initialDateEpochDay),
                    initialPeriod = currentDetail.initialPeriod,
                    initialFilter = currentDetail.initialFilter,
                    onNavigateBack = { navState.closeDetail() },
                    onSaveTransaction = dashboardViewModel::saveTransaction,
                    onDeleteTransaction = dashboardViewModel::deleteTransaction,
                    onEditCategory = { catName, txType ->
                        navState.openCategories(editCategoryName = catName, editCategoryType = txType)
                    }
                )
            }
            is DetailDestination.TrendingList -> {
                com.keneni.finance.ui.screens.TrendingListScreen(
                    allTransactions = uiState.allApprovedTransactions,
                    categories = uiState.categories,
                    currencyCode = uiState.currencyCode,
                    isDarkTheme = settingsState.isDarkTheme,
                    initialPeriod = currentDetail.initialPeriod,
                    initialFilter = currentDetail.initialFilter,
                    onNavigateBack = { navState.closeDetail() },
                    onSaveTransaction = dashboardViewModel::saveTransaction,
                    onDeleteTransaction = dashboardViewModel::deleteTransaction,
                    onEditCategory = { catName, txType ->
                        navState.openCategories(editCategoryName = catName, editCategoryType = txType)
                    }
                )
            }
            is DetailDestination.Savings -> {
                SavingsRoute(
                    viewModel = savingsViewModel,
                    initialResultGoalId = currentDetail.initialResultGoalId,
                    onNavigateBack = { navState.closeDetail() }
                )
            }
            is DetailDestination.Preservation -> {
                com.keneni.finance.ui.screens.PreservationScreen(
                    summary = uiState.preservationSummary,
                    availableAccounts = uiState.detectedBalances,
                    currencyCode = uiState.currencyCode,
                    isBalanceHidden = uiState.isTotalBalanceHidden,
                    isDarkTheme = settingsState.isDarkTheme,
                    onNavigateBack = { navState.closeDetail() },
                    onAddPreservation = { reason, amount, payDate, accountKey, note ->
                        dashboardViewModel.addPreservedMoney(context, reason, amount, payDate, accountKey, note)
                    },
                    onUpdatePreservation = { item ->
                        dashboardViewModel.updatePreservedMoney(context, item)
                    },
                    onMarkPaid = { id, recordExpense ->
                        dashboardViewModel.markPreservedMoneyPaid(context, id, recordExpense)
                    },
                    onCancelPreserve = { id ->
                        dashboardViewModel.cancelPreservedMoney(context, id)
                    },
                    onDeletePreservation = { id ->
                        dashboardViewModel.deletePreservedMoney(context, id)
                    }
                )
            }
        }
    } else if (navState.isNotificationsOpen) {
        com.keneni.finance.ui.screens.NotificationsRoute(
            viewModel = notificationsViewModel,
            onNavigateBack = { navState.closeNotifications() }
        )
    } else if (navState.isGuideOpen) {
        HowToUseGuideScreen(
            languageCode = settingsState.languageCode,
            onFinish = { navState.closeHowToUseGuide() },
            onSkip = { navState.closeHowToUseGuide() },
            onBack = { navState.closeHowToUseGuide() },
            isDarkTheme = settingsState.isDarkTheme
        )
    } else if (navState.isSettingsOpen) {
        SettingsRoute(
            viewModel = settingsViewModel,
            onNavigateBack = { navState.closeSettings() },
            onOpenHowToUseGuide = { navState.openHowToUseGuide() },
            onOpenCategories = { navState.openCategories() },
            initialOpenManualImport = navState.pendingOpenManualImport,
            onConsumeInitialOpenManualImport = { navState.consumePendingOpenManualImport() }
        )
    } else {
        Crossfade(
            targetState = navState.selectedTab,
            animationSpec = tween(fadeMs),
            label = "tab_crossfade"
        ) { tab ->
            when (tab) {
                FinanceTab.HOME -> DashboardRoute(
                    viewModel = dashboardViewModel,
                    unreadNotificationCount = unreadNotifCount,
                    isDarkTheme = settingsState.isDarkTheme,
                    onNavigateToActivity = { navState.selectTab(FinanceTab.ACTIVITY) },
                    onNavigateToNotifications = { navState.openNotifications() },
                    onToggleTheme = { settingsViewModel.setDarkTheme(!settingsState.isDarkTheme) },
                    onSelectAccount = { sender, accountKey, displayName, iconKey, colorHex ->
                        navState.openDetail(
                            DetailDestination.Account(
                                sender = sender,
                                accountKey = accountKey,
                                displayName = displayName,
                                iconKey = iconKey,
                                colorHex = colorHex
                            )
                        )
                    },
                    onSelectTotal = { navState.openDetail(DetailDestination.Total) },
                    onOpenDailyTransactions = { date, period, filter ->
                        navState.openDetail(
                            DetailDestination.DailyTransactions(
                                initialDateEpochDay = date.toEpochDay(),
                                initialPeriod = period,
                                initialFilter = filter
                            )
                        )
                    },
                    onOpenTrendingList = { period, filter ->
                        navState.openDetail(
                            DetailDestination.TrendingList(
                                initialPeriod = period,
                                initialFilter = filter
                            )
                        )
                    },
                    onEditCategory = { catName, txType ->
                        navState.openCategories(editCategoryName = catName, editCategoryType = txType)
                    },
                    onOpenSavings = {
                        navState.openDetail(DetailDestination.Savings())
                    },
                    onOpenPreservation = {
                        navState.openDetail(DetailDestination.Preservation)
                    },
                    onOpenManualImport = {
                        navState.openSettings(openManualImport = true)
                    },
                    openVerifyQueueRequested = openVerifyQueueRequested,
                    onConsumeVerifyQueueRequest = onConsumeVerifyQueueRequest
                )
                FinanceTab.ACTIVITY -> TransactionsRoute(viewModel = transactionsViewModel)
                FinanceTab.STATISTICS -> AnalyticsRoute(
                    viewModel = analyticsViewModel,
                    initialSelectedCategoryId = navState.pendingStatisticsCategoryId,
                    initialSelectedReasonLabel = navState.pendingStatisticsReasonLabel,
                    onConsumeInitialCategory = { navState.consumePendingStatisticsCategory() },
                    onEditCategory = { catName, txType ->
                        navState.openCategories(editCategoryName = catName, editCategoryType = txType)
                    }
                )
            }
        }
    }
}


