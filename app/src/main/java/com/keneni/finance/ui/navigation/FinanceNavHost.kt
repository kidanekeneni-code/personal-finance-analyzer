package com.keneni.finance.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.screens.AnalyticsRoute
import com.keneni.finance.ui.screens.BudgetsRoute
import com.keneni.finance.ui.screens.CategoriesRoute
import com.keneni.finance.ui.screens.DashboardRoute
import com.keneni.finance.ui.screens.SettingsRoute
import com.keneni.finance.ui.screens.TransactionsRoute
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathOrangePrimary
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.BudgetsViewModel
import com.keneni.finance.ui.viewmodel.CategoriesViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory
import com.keneni.finance.ui.viewmodel.TransactionsViewModel

enum class FinanceDestination(
    val route: String,
    val shortLabel: String,
    val fullLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        route = "dashboard",
        shortLabel = "Home",
        fullLabel = "Dashboard",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    TRANSACTIONS(
        route = "transactions",
        shortLabel = "Ledger",
        fullLabel = "Transactions",
        selectedIcon = Icons.Rounded.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
    ),
    ANALYTICS(
        route = "analytics",
        shortLabel = "Stats",
        fullLabel = "Analytics",
        selectedIcon = Icons.Rounded.PieChart,
        unselectedIcon = Icons.Outlined.PieChartOutline
    ),
    BUDGETS(
        route = "budgets",
        shortLabel = "Budgets",
        fullLabel = "Budgets",
        selectedIcon = Icons.Rounded.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet
    ),
    CATEGORIES(
        route = "categories",
        shortLabel = "Category",
        fullLabel = "Categories",
        selectedIcon = Icons.Rounded.Category,
        unselectedIcon = Icons.Outlined.Category
    ),
    SETTINGS(
        route = "settings",
        shortLabel = "Settings",
        fullLabel = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

@Composable
fun FinanceAppShell(
    viewModelFactory: FinanceViewModelFactory,
    settingsViewModel: AppSettingsViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: FinanceDestination.DASHBOARD.route

    fun navigateTo(destination: FinanceDestination) {
        if (currentRoute == destination.route) return
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FinanceDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.fullLabel
                                )
                            },
                            label = {
                                Text(
                                    text = dest.fullLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("nav_rail_${dest.route}")
                        )
                    }
                }
                VerticalDivider(color = LocalFinanceColors.current.cardBorder)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    FinanceNavHost(
                        navController = navController,
                        viewModelFactory = viewModelFactory,
                        settingsViewModel = settingsViewModel,
                        onNavigate = ::navigateTo
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    FinanceBottomNavigationBar(
                        currentRoute = currentRoute,
                        onSelectDestination = ::navigateTo
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(innerPadding)
                ) {
                    FinanceNavHost(
                        navController = navController,
                        viewModelFactory = viewModelFactory,
                        settingsViewModel = settingsViewModel,
                        onNavigate = ::navigateTo
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceBottomNavigationBar(
    currentRoute: String,
    onSelectDestination: (FinanceDestination) -> Unit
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
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FinanceDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectDestination(dest) }
                            .padding(vertical = 4.dp)
                            .testTag("bottom_nav_${dest.route}"),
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
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.fullLabel,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (selected) {
                                GlowingIndicatorDot(
                                    color = MaterialTheme.colorScheme.primary,
                                    size = 4.dp
                                )
                            }
                            Text(
                                text = dest.shortLabel,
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

@Composable
private fun FinanceNavHost(
    navController: NavHostController,
    viewModelFactory: FinanceViewModelFactory,
    settingsViewModel: AppSettingsViewModel,
    onNavigate: (FinanceDestination) -> Unit
) {
    val fadeMs = LocalRichPathTokens.current.motion.fadeDurationMs

    NavHost(
        navController = navController,
        startDestination = FinanceDestination.DASHBOARD.route,
        enterTransition = { fadeIn(animationSpec = tween(fadeMs)) },
        exitTransition = { fadeOut(animationSpec = tween(fadeMs)) }
    ) {
        composable(FinanceDestination.DASHBOARD.route) {
            val vm: DashboardViewModel = viewModel(factory = viewModelFactory)
            DashboardRoute(
                viewModel = vm,
                onNavigateToTransactions = { onNavigate(FinanceDestination.TRANSACTIONS) },
                onNavigateToBudgets = { onNavigate(FinanceDestination.BUDGETS) },
                onNavigateToAnalytics = { onNavigate(FinanceDestination.ANALYTICS) }
            )
        }
        composable(FinanceDestination.TRANSACTIONS.route) {
            val vm: TransactionsViewModel = viewModel(factory = viewModelFactory)
            TransactionsRoute(viewModel = vm)
        }
        composable(FinanceDestination.ANALYTICS.route) {
            val vm: AnalyticsViewModel = viewModel(factory = viewModelFactory)
            AnalyticsRoute(viewModel = vm)
        }
        composable(FinanceDestination.BUDGETS.route) {
            val vm: BudgetsViewModel = viewModel(factory = viewModelFactory)
            BudgetsRoute(viewModel = vm)
        }
        composable(FinanceDestination.CATEGORIES.route) {
            val vm: CategoriesViewModel = viewModel(factory = viewModelFactory)
            CategoriesRoute(viewModel = vm)
        }
        composable(FinanceDestination.SETTINGS.route) {
            SettingsRoute(viewModel = settingsViewModel)
        }
    }
}
