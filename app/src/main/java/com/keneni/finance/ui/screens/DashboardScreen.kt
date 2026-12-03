package com.keneni.finance.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.ChartLegendRow
import com.keneni.finance.ui.components.EmptyStateCard
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.MonthSelectorBar
import com.keneni.finance.ui.components.MonthlyCashflowBarChart
import com.keneni.finance.ui.components.SectionHeader
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.CategoryBudgetProgress
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import java.time.YearMonth

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    onNavigateToTransactions: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToAnalytics: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(
        uiState = uiState,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onLoadStudentDemo = viewModel::loadStudentDemoData,
        onNavigateToTransactions = onNavigateToTransactions,
        onNavigateToBudgets = onNavigateToBudgets,
        onNavigateToAnalytics = onNavigateToAnalytics
    )
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onLoadStudentDemo: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToAnalytics: () -> Unit
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }

    if (showAddSheet || editingTransaction != null) {
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = editingTransaction,
            onDismiss = {
                showAddSheet = false
                editingTransaction = null
            },
            onSave = { tx ->
                onSaveTransaction(tx)
                showAddSheet = false
                editingTransaction = null
            }
        )
    }

    selectedDetailItem?.let { item ->
        TransactionDetailSheet(
            item = item,
            currencyCode = uiState.currencyCode,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            },
            onDelete = {
                onDeleteTransaction(item.transaction.id)
                selectedDetailItem = null
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("dashboard_quick_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_quick_add)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Month Selector
                item {
                    MonthSelectorBar(
                        selectedMonth = uiState.selectedMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth
                    )
                }

                // Hero Balance Card
                item {
                    HeroBalanceCard(
                        totalBalance = uiState.totalBalance,
                        monthlyIncome = uiState.incomeThisMonth,
                        monthlyExpense = uiState.expensesThisMonth,
                        currencyCode = uiState.currencyCode
                    )
                }

                // Empty State Onboarding Helper (only when DB has no transactions yet)
                item {
                    AnimatedVisibility(visible = !uiState.hasAnyTransactions) {
                        EmptyStateCard(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "Start Tracking Your ETB",
                            subtitle = "Your ledger stays 100% private on this device. Add your first transaction or load clearly marked student demo data to explore charts and budgets.",
                            primaryActionLabel = stringResource(R.string.action_add_transaction),
                            onPrimaryAction = { showAddSheet = true },
                            secondaryActionLabel = stringResource(R.string.action_load_demo),
                            onSecondaryAction = onLoadStudentDemo
                        )
                    }
                }

                // Monthly Cashflow Chart
                item {
                    FinanceCard(onClick = onNavigateToAnalytics) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.label_monthly_chart),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Last 6 months overview",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ChartLegendRow()
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        MonthlyCashflowBarChart(points = uiState.last6MonthsChart)
                    }
                }

                // Budget Progress Card
                item {
                    DashboardBudgetProgressCard(
                        overallLimit = uiState.overallBudgetLimit,
                        overallSpent = uiState.overallBudgetSpent,
                        topCategoryBudgets = uiState.topCategoryBudgets,
                        currencyCode = uiState.currencyCode,
                        onOpenBudgets = onNavigateToBudgets
                    )
                }

                // Recent Transactions
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.label_recent_transactions),
                            actionLabel = if (uiState.recentTransactions.isNotEmpty()) {
                                stringResource(R.string.label_see_all)
                            } else null,
                            onActionClick = onNavigateToTransactions
                        )

                        if (uiState.recentTransactions.isEmpty()) {
                            FinanceCard {
                                Text(
                                    text = "No transactions recorded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            FinanceCard(contentPadding = 12.dp) {
                                uiState.recentTransactions.forEachIndexed { index, item ->
                                    TransactionRowItem(
                                        item = item,
                                        currencyCode = uiState.currencyCode,
                                        onClick = { selectedDetailItem = item }
                                    )
                                    if (index < uiState.recentTransactions.lastIndex) {
                                        HorizontalDivider(
                                            color = LocalFinanceColors.current.cardBorder.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBalanceCard(
    totalBalance: Double,
    monthlyIncome: Double,
    monthlyExpense: Double,
    currencyCode: String
) {
    val financeColors = LocalFinanceColors.current
    val shape = RoundedCornerShape(24.dp)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        border = BorderStroke(1.dp, financeColors.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_mesh_1796310312696),
                contentDescription = stringResource(R.string.cd_hero_background),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC091018),
                                Color(0xE60B131E)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.label_total_balance),
                        style = MaterialTheme.typography.labelLarge,
                        color = financeColors.heroTextSecondary
                    )
                    Text(
                        text = FinanceFormatters.formatMoney(totalBalance, currencyCode),
                        style = MaterialTheme.typography.displaySmall,
                        color = financeColors.heroTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeroMetricPill(
                        label = stringResource(R.string.label_income_this_month),
                        amount = FinanceFormatters.formatMoney(monthlyIncome, currencyCode),
                        accentColor = financeColors.income,
                        icon = Icons.Rounded.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        label = stringResource(R.string.label_expenses_this_month),
                        amount = FinanceFormatters.formatMoney(monthlyExpense, currencyCode),
                        accentColor = financeColors.expense,
                        icon = Icons.Rounded.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    label: String,
    amount: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color(0x88131D2A),
        border = BorderStroke(1.dp, Color(0x33FFFFFF))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1)
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DashboardBudgetProgressCard(
    overallLimit: Double,
    overallSpent: Double,
    topCategoryBudgets: List<CategoryBudgetProgress>,
    currencyCode: String,
    onOpenBudgets: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    FinanceCard(onClick = onOpenBudgets) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.label_budget_progress),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Manage",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (overallLimit <= 0.0 && topCategoryBudgets.isEmpty()) {
            Text(
                text = "No monthly budget set yet. Tap to create an overall or category limit in $currencyCode.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            if (overallLimit > 0.0) {
                val fraction = (overallSpent / overallLimit).toFloat().coerceIn(0f, 1f)
                val pct = ((overallSpent / overallLimit) * 100.0).toInt()
                val barColor = when {
                    pct >= 100 -> financeColors.expense
                    pct >= 80 -> financeColors.warning
                    else -> financeColors.income
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${FinanceFormatters.formatMoney(overallSpent, currencyCode)} spent",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$pct% of ${FinanceFormatters.formatMoney(overallLimit, currencyCode)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = barColor
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }

            if (topCategoryBudgets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topCategoryBudgets.forEach { item ->
                        val catBarColor = when {
                            item.isOverBudget -> financeColors.expense
                            item.percentageInt >= 80 -> financeColors.warning
                            else -> Color(item.category.colorHex)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.category.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${FinanceFormatters.formatCompactMoney(item.spentAmount, currencyCode)} / ${FinanceFormatters.formatCompactMoney(item.limitAmount, currencyCode)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { item.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = catBarColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenDarkPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        DashboardScreen(
            uiState = DashboardUiState(
                selectedMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                totalBalance = 4080.0,
                incomeThisMonth = 6500.0,
                expensesThisMonth = 2420.0,
                recentTransactions = SamplePreviewData.transactions,
                last6MonthsChart = SamplePreviewData.monthlyPoints,
                overallBudgetLimit = 5500.0,
                overallBudgetSpent = 2420.0,
                categories = SamplePreviewData.categories,
                hasAnyTransactions = true
            ),
            onPreviousMonth = {},
            onNextMonth = {},
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onLoadStudentDemo = {},
            onNavigateToTransactions = {},
            onNavigateToBudgets = {},
            onNavigateToAnalytics = {}
        )
    }
}
