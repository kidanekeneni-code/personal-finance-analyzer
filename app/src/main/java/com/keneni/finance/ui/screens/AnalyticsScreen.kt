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
import com.keneni.finance.ui.components.CategoryDetailOverlay
import com.keneni.finance.ui.components.CategoryDonutChart
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.CategorySlice
import com.keneni.finance.ui.components.ChartLegendRow
import com.keneni.finance.ui.components.DailyReviewCard
import com.keneni.finance.ui.components.ExpenseExtremesCard
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.IncomeSourceTransactionsSheet
import com.keneni.finance.ui.components.IncomeSourcesCard
import com.keneni.finance.ui.components.MonthlyCashflowBarChart
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.components.WeeklyReviewCard
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.IncomeSourceSlice
import com.keneni.finance.ui.util.SpendingReasonSlice
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.viewmodel.AnalyticsUiState
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import java.time.YearMonth
import java.util.Locale

@Composable
fun AnalyticsRoute(
    viewModel: AnalyticsViewModel,
    initialSelectedCategoryId: Long? = null,
    initialSelectedReasonLabel: String? = null,
    onConsumeInitialCategory: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsScreen(
        uiState = uiState,
        onPeriodSelected = viewModel::setPeriod,
        onPreviousReviewDay = viewModel::previousReviewDay,
        onNextReviewDay = viewModel::nextReviewDay,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        initialSelectedCategoryId = initialSelectedCategoryId,
        initialSelectedReasonLabel = initialSelectedReasonLabel,
        onConsumeInitialCategory = onConsumeInitialCategory
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    onPeriodSelected: (StatisticsPeriod) -> Unit,
    onPreviousReviewDay: () -> Unit = {},
    onNextReviewDay: () -> Unit = {},
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    initialSelectedCategoryId: Long? = null,
    initialSelectedReasonLabel: String? = null,
    onConsumeInitialCategory: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    var selectedBarIndex by remember(uiState.selectedPeriod) { mutableStateOf<Int?>(null) }
    var selectedCategoryId by remember(uiState.selectedPeriod) { mutableStateOf<Long?>(null) }
    var selectedReasonLabel by remember(uiState.selectedPeriod) { mutableStateOf<String?>(null) }
    var selectedIncomeSourceId by remember(uiState.selectedPeriod) { mutableStateOf<Long?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(initialSelectedCategoryId, initialSelectedReasonLabel) {
        if (!initialSelectedReasonLabel.isNullOrBlank()) {
            selectedReasonLabel = initialSelectedReasonLabel
            selectedCategoryId = null
            onConsumeInitialCategory()
        } else if (initialSelectedCategoryId != null) {
            selectedCategoryId = initialSelectedCategoryId
            selectedReasonLabel = null
            onConsumeInitialCategory()
        }
    }

    val activeCategorySlice = remember(uiState.expenseCategorySlices, selectedCategoryId) {
        selectedCategoryId?.let { id ->
            uiState.expenseCategorySlices.firstOrNull { it.categoryId == id }
        }
    }

    val activeReasonSlice = remember(uiState.spendingReasonSlices, selectedReasonLabel) {
        selectedReasonLabel?.let { label ->
            uiState.spendingReasonSlices.firstOrNull { it.label.equals(label, ignoreCase = true) }
        }
    }

    val activeIncomeSource: IncomeSourceSlice? = remember(uiState.incomeSourceSlices, selectedIncomeSourceId) {
        selectedIncomeSourceId?.let { id ->
            uiState.incomeSourceSlices.firstOrNull { it.id == id }
        }
    }

    val activeCategoryDetail = remember(
        activeCategorySlice,
        activeReasonSlice,
        uiState.periodExpenseTransactions,
        uiState.periodExpense
    ) {
        when {
            activeReasonSlice != null -> StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
                title = activeReasonSlice.label,
                isReasonFilter = true,
                matchingTransactions = activeReasonSlice.transactions,
                totalPeriodExpenses = uiState.periodExpense,
                categoryId = activeReasonSlice.categoryId,
                iconKey = activeReasonSlice.categoryIconKey,
                colorHex = activeReasonSlice.categoryColorHex,
                providerSender = activeReasonSlice.providerSender
            )
            activeCategorySlice != null -> {
                val matching = uiState.periodExpenseTransactions.filter {
                    it.transaction.categoryId == activeCategorySlice.categoryId
                }
                StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
                    title = activeCategorySlice.name,
                    isReasonFilter = false,
                    matchingTransactions = matching,
                    totalPeriodExpenses = uiState.periodExpense,
                    categoryId = activeCategorySlice.categoryId,
                    iconKey = activeCategorySlice.iconKey,
                    colorHex = activeCategorySlice.colorHex
                )
            }
            else -> null
        }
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
            allTransactions = uiState.allApprovedTransactions,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            },
            onDelete = onDeleteTransaction
        )
    }

    activeIncomeSource?.let { source ->
        IncomeSourceTransactionsSheet(
            slice = source,
            periodLabel = if (uiState.isShowingFallbackMonth) {
                FinanceFormatters.formatYearMonth(uiState.effectiveReferenceMonth)
            } else {
                uiState.selectedPeriod.label
            },
            currencyCode = uiState.currencyCode,
            onDismiss = { selectedIncomeSourceId = null },
            onTransactionClick = { item -> selectedDetailItem = item }
        )
    }

    // Full Category / Repeated Reason Detail screen overlay (Back returns to Statistics)
    if (activeCategoryDetail != null) {
        CategoryDetailOverlay(
            detail = activeCategoryDetail,
            periodLabel = if (uiState.isShowingFallbackMonth) {
                FinanceFormatters.formatYearMonth(uiState.effectiveReferenceMonth)
            } else {
                uiState.selectedPeriod.label
            },
            currencyCode = uiState.currencyCode,
            onNavigateBack = {
                selectedCategoryId = null
                selectedReasonLabel = null
            },
            onTransactionClick = { item -> selectedDetailItem = item }
        )
        return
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodSegmentedSelector(
                        selectedPeriod = uiState.selectedPeriod,
                        onPeriodSelected = onPeriodSelected
                    )
                    if (uiState.isShowingFallbackMonth) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stats_fallback_month_banner")
                        ) {
                            Text(
                                text = "Showing ${FinanceFormatters.formatYearMonth(uiState.effectiveReferenceMonth)} (latest month with data)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    } else if (uiState.hasOlderDataOutsidePeriod) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stats_older_data_hint")
                        ) {
                            Text(
                                text = "No entries in this period. Try a wider period like Year to see earlier messages.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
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
                        val highlightedSliceId = selectedReasonLabel?.let { lbl ->
                            uiState.expenseCategorySlices.firstOrNull { it.name.equals(lbl, ignoreCase = true) }?.categoryId
                        } ?: selectedCategoryId
                        CategoryDonutChart(
                            slices = uiState.expenseCategorySlices,
                            totalAmount = uiState.periodExpense,
                            currencyCode = uiState.currencyCode,
                            centerLabel = "Expenses",
                            selectedCategoryId = highlightedSliceId,
                            onSliceClick = { slice ->
                                selectedCategoryId = null
                                selectedReasonLabel = slice.name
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
                            text = "Tap a category to see details & transactions",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.expenseCategorySlices.forEach { slice ->
                                CategoryLegendRow(
                                    slice = slice,
                                    transactionCount = uiState.categoryTransactionCounts[slice.categoryId] ?: 0,
                                    currencyCode = uiState.currencyCode,
                                    onClick = {
                                        selectedCategoryId = null
                                        selectedReasonLabel = slice.name
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Chart 3: Where money is coming from (Income sources donut + %)
            item(key = "stats_income_sources") {
                IncomeSourcesCard(
                    slices = uiState.incomeSourceSlices,
                    totalIncome = uiState.periodIncome,
                    currencyCode = uiState.currencyCode,
                    onSelectSource = { source -> selectedIncomeSourceId = source.id }
                )
            }

            // Spending Highlights: Biggest single expense, Biggest reason total, Smallest expense
            item(key = "stats_expense_extremes") {
                ExpenseExtremesCard(
                    extremes = uiState.expenseExtremes,
                    currencyCode = uiState.currencyCode,
                    onTransactionClick = { item -> selectedDetailItem = item },
                    onReasonTotalClick = { reason -> selectedReasonLabel = reason.label }
                )
            }

            // Daily Review (today vs yesterday, < date > arrows, hourly mini bars)
            item(key = "stats_daily_review") {
                DailyReviewCard(
                    review = uiState.dailyReview,
                    currencyCode = uiState.currencyCode,
                    onPreviousDay = onPreviousReviewDay,
                    onNextDay = onNextReviewDay,
                    onTransactionClick = { item -> selectedDetailItem = item }
                )
            }

            // Weekly Review (Mon-Sun this week vs last week, 7-day bars, summary)
            item(key = "stats_weekly_review") {
                WeeklyReviewCard(
                    review = uiState.weeklyReview,
                    currencyCode = uiState.currencyCode,
                    onTransactionClick = { item -> selectedDetailItem = item }
                )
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
    transactionCount: Int,
    currencyCode: String,
    onClick: () -> Unit
) {
    val sliceColor = Color(slice.colorHex)
    val countSuffix = if (transactionCount > 1) " ×$transactionCount" else ""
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
                    text = "${slice.name}$countSuffix",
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
