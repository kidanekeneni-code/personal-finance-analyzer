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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.screens.AnalyticsRoute
import com.keneni.finance.ui.screens.DashboardRoute
import com.keneni.finance.ui.screens.SettingsRoute
import com.keneni.finance.ui.screens.TransactionsRoute
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathOrangePrimary
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory
import com.keneni.finance.ui.viewmodel.TransactionsViewModel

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
        selectedIcon = Icons.Rounded.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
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
    data class Account(val sender: com.keneni.finance.sms.SmsBankSender) : DetailDestination()
    object Total : DetailDestination()
}

/**
 * Deterministic navigation state machine replacing fragile NavController stack transitions.
 */
class FinanceNavigationState(
    initialTab: FinanceTab = FinanceTab.HOME,
    initialSettingsOpen: Boolean = false,
    initialNotificationsOpen: Boolean = false,
    initialPreviousTab: FinanceTab = FinanceTab.HOME,
    initialDetail: DetailDestination? = null
) {
    var selectedTab by mutableStateOf(initialTab)
    var isSettingsOpen by mutableStateOf(initialSettingsOpen)
    var isNotificationsOpen by mutableStateOf(initialNotificationsOpen)
    var previousTabBeforeSettings by mutableStateOf(initialPreviousTab)
    var currentDetail by mutableStateOf<DetailDestination?>(initialDetail)

    fun selectTab(tab: FinanceTab) {
        currentDetail = null
        isSettingsOpen = false
        isNotificationsOpen = false
        selectedTab = tab
    }

    fun openSettings() {
        currentDetail = null
        isNotificationsOpen = false
        previousTabBeforeSettings = selectedTab
        isSettingsOpen = true
    }

    fun closeSettings() {
        isSettingsOpen = false
        selectedTab = previousTabBeforeSettings
    }

    fun openNotifications() {
        currentDetail = null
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
            currentDetail != null -> {
                currentDetail = null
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
            save = { listOf(it.selectedTab.name, it.isSettingsOpen, it.isNotificationsOpen, it.previousTabBeforeSettings.name) },
            restore = { saved ->
                FinanceNavigationState(
                    initialTab = runCatching { FinanceTab.valueOf(saved[0] as String) }.getOrDefault(FinanceTab.HOME),
                    initialSettingsOpen = saved[1] as? Boolean ?: false,
                    initialNotificationsOpen = saved[2] as? Boolean ?: false,
                    initialPreviousTab = runCatching { FinanceTab.valueOf(saved[3] as String) }.getOrDefault(FinanceTab.HOME)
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
    }
) {
    // Intercept back button when detail open, settings open, notifications open, or not on Home
    BackHandler(enabled = navState.currentDetail != null || navState.isSettingsOpen || navState.isNotificationsOpen || navState.selectedTab != FinanceTab.HOME) {
        navState.handleBack()
    }

    val dashboardViewModel: DashboardViewModel = viewModel(factory = viewModelFactory)
    val transactionsViewModel: TransactionsViewModel = viewModel(factory = viewModelFactory)
    val analyticsViewModel: AnalyticsViewModel = viewModel(factory = viewModelFactory)
    val notificationsViewModel: com.keneni.finance.ui.viewmodel.NotificationsViewModel = viewModel(factory = viewModelFactory)

    val fadeMs = LocalRichPathTokens.current.motion.fadeDurationMs

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                if (!navState.isSettingsOpen && !navState.isNotificationsOpen && navState.currentDetail == null) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FinanceTab.entries.forEach { tab ->
                            val selected = navState.selectedTab == tab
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
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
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
                        settingsViewModel = settingsViewModel,
                        notificationsViewModel = notificationsViewModel,
                        fadeMs = fadeMs
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!navState.isSettingsOpen && !navState.isNotificationsOpen && navState.currentDetail == null) {
                        FinanceBottomNavigationBar(
                            selectedTab = navState.selectedTab,
                            onSelectTab = { navState.selectTab(it) }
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
                        settingsViewModel = settingsViewModel,
                        notificationsViewModel = notificationsViewModel,
                        fadeMs = fadeMs
                    )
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
    settingsViewModel: AppSettingsViewModel,
    notificationsViewModel: com.keneni.finance.ui.viewmodel.NotificationsViewModel,
    fadeMs: Int
) {
    val currentDetail = navState.currentDetail
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val unreadNotifCount by notificationsViewModel.unreadCount.collectAsStateWithLifecycle()

    if (currentDetail != null) {
        val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
        val history by dashboardViewModel.accountHistory.collectAsStateWithLifecycle()
        when (currentDetail) {
            is DetailDestination.Account -> {
                val accBalance = uiState.detectedBalances.firstOrNull { it.sender == currentDetail.sender }
                val historyPoints = history?.balanceHistory?.get(currentDetail.sender) ?: emptyList()
                val movements = history?.recentMovements?.get(currentDetail.sender) ?: emptyList()
                com.keneni.finance.ui.screens.AccountDetailScreen(
                    sender = currentDetail.sender,
                    currencyCode = uiState.currencyCode,
                    accountBalance = accBalance,
                    historyPoints = historyPoints,
                    movements = movements,
                    onNavigateBack = { navState.closeDetail() },
                    onUpdateReason = { newReason ->
                        dashboardViewModel.updateAccountReason(currentDetail.sender, newReason, context)
                    }
                )
            }
            DetailDestination.Total -> {
                com.keneni.finance.ui.screens.TotalDetailScreen(
                    totalBalance = uiState.totalBalance,
                    monthlyIncome = uiState.incomeThisMonth,
                    monthlyExpense = uiState.expensesThisMonth,
                    currencyCode = uiState.currencyCode,
                    detectedBalances = uiState.detectedBalances,
                    onNavigateBack = { navState.closeDetail() },
                    onSelectAccount = { sender ->
                        navState.openDetail(DetailDestination.Account(sender))
                    }
                )
            }
        }
    } else if (navState.isNotificationsOpen) {
        com.keneni.finance.ui.screens.NotificationsRoute(
            viewModel = notificationsViewModel,
            onNavigateBack = { navState.closeNotifications() }
        )
    } else if (navState.isSettingsOpen) {
        SettingsRoute(
            viewModel = settingsViewModel,
            onNavigateBack = { navState.closeSettings() }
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
                    onNavigateToSettings = { navState.openSettings() },
                    onNavigateToNotifications = { navState.openNotifications() },
                    onToggleTheme = { settingsViewModel.setDarkTheme(!settingsState.isDarkTheme) },
                    onSelectAccount = { sender -> navState.openDetail(DetailDestination.Account(sender)) },
                    onSelectTotal = { navState.openDetail(DetailDestination.Total) }
                )
                FinanceTab.ACTIVITY -> TransactionsRoute(viewModel = transactionsViewModel)
                FinanceTab.STATISTICS -> AnalyticsRoute(viewModel = analyticsViewModel)
            }
        }
    }
}

@Composable
private fun FinanceBottomNavigationBar(
    selectedTab: FinanceTab,
    onSelectTab: (FinanceTab) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        color = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle top neon-orange edge highlight in dark mode
            if (financeColors.isDark) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    financeColors.cardBorder,
                                    RichPathOrangePrimary.copy(alpha = 0.45f),
                                    financeColors.cardBorder
                                )
                            )
                        )
                )
            } else {
                HorizontalDivider(color = financeColors.cardBorder)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FinanceTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 4.dp)
                            .testTag("bottom_nav_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) {
                                        if (financeColors.isDark) RichPathOrangePrimary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (selected) {
                                GlowingIndicatorDot(
                                    color = MaterialTheme.colorScheme.primary,
                                    size = 4.dp
                                )
                            }
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
