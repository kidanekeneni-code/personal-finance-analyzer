package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.CategoryDonutChart
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.CategorySlice
import com.keneni.finance.ui.components.ChartLegendRow
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.MonthlyCashflowBarChart
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.AnalyticsUiState
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import java.time.YearMonth
import java.util.Locale

@Composable
fun AnalyticsRoute(
    viewModel: AnalyticsViewModel,
    initialSelectedCategoryId: Long? = null,
    onConsumeInitialCategory: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsScreen(
        uiState = uiState,
        onPeriodSelected = viewModel::setPeriod,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        initialSelectedCategoryId = initialSelectedCategoryId,
        onConsumeInitialCategory = onConsumeInitialCategory
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    onPeriodSelected: (StatisticsPeriod) -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    initialSelectedCategoryId: Long? = null,
    onConsumeInitialCategory: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    var selectedBarIndex by remember(uiState.selectedPeriod) { mutableStateOf<Int?>(null) }
    var selectedCategoryId by remember(uiState.selectedPeriod) { mutableStateOf<Long?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(initialSelectedCategoryId) {
        if (initialSelectedCategoryId != null) {
            selectedCategoryId = initialSelectedCategoryId
            onConsumeInitialCategory()
        }
    }

    val activeCategorySlice = remember(uiState.expenseCategorySlices, selectedCategoryId) {
        selectedCategoryId?.let { id ->
            uiState.expenseCategorySlices.firstOrNull { it.categoryId == id }
        }
    }

    val categoryTransactions = remember(uiState.periodExpenseTransactions, activeCategorySlice) {
        activeCategorySlice?.let { slice ->
            uiState.periodExpenseTransactions.filter { it.transaction.categoryId == slice.categoryId }
        }.orEmpty()
    }

    editingTransaction?.let { existing ->
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = existing,
            onDismiss = { editingTransaction = null },
            onSave = { tx ->
                onSaveTransaction(tx)
                editingTransaction = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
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

    activeCategorySlice?.let { slice ->
        CategoryTransactionsSheet(
            slice = slice,
            periodLabel = uiState.selectedPeriod.label,
            currencyCode = uiState.currencyCode,
            transactions = categoryTransactions,
            onDismiss = { selectedCategoryId = null },
            onTransactionClick = { item -> selectedDetailItem = item }
        )
    }

    val hasAnyCashflow = uiState.periodIncome > 0.0 || uiState.periodExpense > 0.0
    val selectedBarPoint = selectedBarIndex
        ?.takeIf { it in uiState.barPoints.indices }
        ?.let { uiState.barPoints[it] }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("statistics_screen"),
            contentPadding = PaddingValues(
                start = tokens.spacing.md,
                end = tokens.spacing.md,
                top = tokens.spacing.md,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
        ) {
            // Simple header
            item(key = "stats_header") {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                    Text(
                        text = stringResource(R.string.nav_statistics),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Approved income and expenses",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Exactly 1 period selector with 3 options: Month / 3 months / Year
            item(key = "stats_period_selector") {
                PeriodSegmentedSelector(
                    selectedPeriod = uiState.selectedPeriod,
                    onPeriodSelected = onPeriodSelected
                )
            }

            // Chart 1: Income vs Expenses Bar Chart
            item(key = "stats_bar_chart") {
                FinanceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Income vs Expenses",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChartLegendRow()
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    MonthlyCashflowBarChart(
                        points = uiState.barPoints,
                        selectedIndex = selectedBarIndex,
                        onBarGroupClick = { index ->
                            selectedBarIndex = if (selectedBarIndex == index) null else index
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    if (!hasAnyCashflow && selectedBarPoint == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.empty_state),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(130.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No approved income or expenses in this period.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        BarFiguresDetailArea(
                            label = if (selectedBarPoint != null) {
                                FinanceFormatters.formatYearMonth(selectedBarPoint.yearMonth)
                            } else {
                                "${uiState.selectedPeriod.label} total"
                            },
                            income = selectedBarPoint?.income ?: uiState.periodIncome,
                            expense = selectedBarPoint?.expense ?: uiState.periodExpense,
                            currencyCode = uiState.currencyCode,
                            isBarSelected = selectedBarPoint != null,
                            onClearSelection = { selectedBarIndex = null }
                        )
                    }
                }
            }

            // Chart 2: Spending by Category Donut Chart (expenses only)
            item(key = "stats_donut_chart") {
                FinanceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Spending by Category",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Expenses",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryDonutChart(
                            slices = uiState.expenseCategorySlices,
                            totalAmount = uiState.periodExpense,
                            currencyCode = uiState.currencyCode,
                            centerLabel = "Expenses",
                            selectedCategoryId = selectedCategoryId,
                            onSliceClick = { slice ->
                                selectedCategoryId = slice.categoryId
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (uiState.expenseCategorySlices.isEmpty()) {
                        Text(
                            text = "No approved expenses in this period.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Tap a slice or category to view expenses",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.expenseCategorySlices.forEach { slice ->
                                CategoryLegendRow(
                                    slice = slice,
                                    currencyCode = uiState.currencyCode,
                                    onClick = { selectedCategoryId = slice.categoryId }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodSegmentedSelector(
    selectedPeriod: StatisticsPeriod,
    onPeriodSelected: (StatisticsPeriod) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, financeColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_period_selector")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatisticsPeriod.entries.forEach { period ->
                val selected = period == selectedPeriod
                Surface(
                    onClick = { onPeriodSelected(period) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = if (financeColors.isDark) 0.18f else 0.14f)
                    } else {
                        Color.Transparent
                    },
                    border = if (selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("stats_period_${period.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = period.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarFiguresDetailArea(
    label: String,
    income: Double,
    expense: Double,
    currencyCode: String,
    isBarSelected: Boolean,
    onClearSelection: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (isBarSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else financeColors.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isBarSelected) {
                    Modifier.clickable(onClick = onClearSelection)
                } else {
                    Modifier
                }
            )
            .testTag("stats_bar_detail")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isBarSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isBarSelected) "Tap to clear" else "Tap a bar for figures",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Income",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FinanceFormatters.formatMoney(income, currencyCode),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = financeColors.income,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FinanceFormatters.formatMoney(expense, currencyCode),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = financeColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryLegendRow(
    slice: CategorySlice,
    currencyCode: String,
    onClick: () -> Unit
) {
    val sliceColor = Color(slice.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("stats_category_row_${slice.categoryId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconKey = slice.iconKey,
            colorHex = slice.colorHex,
            size = 38.dp,
            iconSize = 19.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slice.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${FinanceFormatters.formatMoney(slice.amount, currencyCode)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (slice.percentage / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = sliceColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryTransactionsSheet(
    slice: CategorySlice,
    periodLabel: String,
    currencyCode: String,
    transactions: List<TransactionWithCategory>,
    onDismiss: () -> Unit,
    onTransactionClick: (TransactionWithCategory) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(
                    iconKey = slice.iconKey,
                    colorHex = slice.colorHex,
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = slice.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$periodLabel • ${FinanceFormatters.formatMoney(slice.amount, currencyCode)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = financeColors.cardBorder)

            if (transactions.isEmpty()) {
                Text(
                    text = "No approved expenses for ${slice.name} in this period.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = transactions,
                        key = { _, item -> item.transaction.id }
                    ) { index, item ->
                        TransactionRowItem(
                            item = item,
                            currencyCode = currencyCode,
                            showSourceLabel = true,
                            onClick = { onTransactionClick(item) }
                        )
                        if (index < transactions.lastIndex) {
                            HorizontalDivider(
                                color = financeColors.cardBorder.copy(alpha = 0.7f)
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
private fun AnalyticsScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        AnalyticsScreen(
            uiState = AnalyticsUiState(
                selectedPeriod = StatisticsPeriod.THREE_MONTHS,
                referenceMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                barPoints = SamplePreviewData.monthlyPoints.takeLast(3),
                periodIncome = 19000.0,
                periodExpense = 11110.0,
                expenseCategorySlices = SamplePreviewData.categorySlices,
                periodExpenseTransactions = SamplePreviewData.transactions.drop(1),
                categories = SamplePreviewData.categories
            ),
            onPeriodSelected = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AnalyticsScreenEmptyPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        AnalyticsScreen(
            uiState = AnalyticsUiState(
                selectedPeriod = StatisticsPeriod.MONTH,
                referenceMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                barPoints = listOf(SamplePreviewData.monthlyPoints.last().copy(income = 0.0, expense = 0.0)),
                periodIncome = 0.0,
                periodExpense = 0.0,
                expenseCategorySlices = emptyList(),
                periodExpenseTransactions = emptyList(),
                categories = SamplePreviewData.categories
            ),
            onPeriodSelected = {}
        )
    }
}
