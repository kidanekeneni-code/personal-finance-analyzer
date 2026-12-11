package com.keneni.finance.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.GlowingHeroBalanceCard
import com.keneni.finance.ui.components.PendingSmsNoticeBanner
import com.keneni.finance.ui.components.RichPathPrimaryFab
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import java.time.LocalTime
import java.time.YearMonth

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    onNavigateToActivity: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(
        uiState = uiState,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onNavigateToActivity = onNavigateToActivity,
        onNavigateToSettings = onNavigateToSettings
    )
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onSaveTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onNavigateToActivity: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val tokens = LocalRichPathTokens.current
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    val greeting = remember { timeOfDayGreeting() }
    val latestTransactions = remember(uiState.recentTransactions) {
        uiState.recentTransactions.take(3)
    }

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
            },
            onDelete = { id ->
                onDeleteTransaction(id)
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
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            RichPathPrimaryFab(
                onClick = { showAddSheet = true },
                contentDescription = stringResource(R.string.cd_quick_add),
                modifier = Modifier.testTag("dashboard_quick_add_fab")
            )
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
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = tokens.spacing.bottomFabClearance
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                // Header: Home + Greeting + Single Settings Gear Icon
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_home),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Hero Card: Available Balance (largest number) + Income & Expenses totals from Room
                item {
                    GlowingHeroBalanceCard(
                        totalBalance = uiState.totalBalance,
                        monthlyIncome = uiState.incomeThisMonth,
                        monthlyExpense = uiState.expensesThisMonth,
                        currencyCode = uiState.currencyCode
                    )
                }

                // Pending SMS Notice (strictly hidden when pendingSmsCount == 0)
                if (uiState.pendingSmsCount > 0) {
                    item {
                        PendingSmsNoticeBanner(
                            pendingCount = uiState.pendingSmsCount,
                            onClick = onNavigateToActivity
                        )
                    }
                }

                // Latest 3 Transactions Only (tap opens Details view; no extra buttons)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                        Text(
                            text = stringResource(R.string.label_recent_transactions),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        if (latestTransactions.isEmpty()) {
                            FinanceCard {
                                Text(
                                    text = "No transactions yet. Tap + to add your first entry.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            FinanceCard(contentPadding = 12.dp) {
                                latestTransactions.forEachIndexed { index, item ->
                                    TransactionRowItem(
                                        item = item,
                                        currencyCode = uiState.currencyCode,
                                        onClick = { selectedDetailItem = item }
                                    )
                                    if (index < latestTransactions.lastIndex) {
                                        HorizontalDivider(
                                            color = LocalFinanceColors.current.cardBorder.copy(alpha = 0.7f)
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

private fun timeOfDayGreeting(hour: Int = LocalTime.now().hour): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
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
                categories = SamplePreviewData.categories,
                hasAnyTransactions = true,
                pendingSmsCount = 0
            ),
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
            onNavigateToSettings = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenEmptyPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        DashboardScreen(
            uiState = DashboardUiState(
                currencyCode = "ETB",
                totalBalance = 0.0,
                incomeThisMonth = 0.0,
                expensesThisMonth = 0.0,
                recentTransactions = emptyList(),
                hasAnyTransactions = false,
                pendingSmsCount = 0
            ),
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
            onNavigateToSettings = {}
        )
    }
}
