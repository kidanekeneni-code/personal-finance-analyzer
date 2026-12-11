package com.keneni.finance.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.ui.components.CategoryDonutChart
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.ChartLegendRow
import com.keneni.finance.ui.components.EmptyStateCard
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.GlassMicroCard
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.MonthSelectorBar
import com.keneni.finance.ui.components.RichPathCategoryChip
import com.keneni.finance.ui.components.SpendingTrendLineChart
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.AnalyticsUiState
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import java.time.YearMonth
import java.util.Locale

@Composable
fun AnalyticsRoute(
    viewModel: AnalyticsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsScreen(
        uiState = uiState,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onBreakdownTypeChange = viewModel::setBreakdownType
    )
}

@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onBreakdownTypeChange: (TransactionType) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val breakdownTotal = if (uiState.breakdownType == TransactionType.EXPENSE) {
        uiState.monthlyExpense
    } else {
        uiState.monthlyIncome
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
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
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                    Text(
                        text = stringResource(R.string.nav_statistics),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Spending patterns, category share, and monthly trends",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                MonthSelectorBar(
                    selectedMonth = uiState.selectedMonth,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth
                )
            }

            // Monthly Overview HUD Micro-Cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnalyticsStatCard(
                        title = "Net Savings",
                        value = FinanceFormatters.formatMoney(uiState.netSavings, uiState.currencyCode, showSign = true),
                        subtitle = "Savings rate: ${uiState.savingsRatePercent}%",
                        accentColor = if (uiState.netSavings >= 0) financeColors.income else financeColors.expense,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        title = "Daily Avg Spend",
                        value = FinanceFormatters.formatMoney(uiState.averageDailyExpense, uiState.currencyCode),
                        subtitle = FinanceFormatters.formatShortMonth(uiState.selectedMonth) + " pace",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Income vs Expense Ratio Card
            item {
                FinanceCard {
                    Text(
                        text = "Income vs Expenses",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val totalFlow = uiState.monthlyIncome + uiState.monthlyExpense
                    val incomeRatio = if (totalFlow > 0.0) (uiState.monthlyIncome / totalFlow).toFloat() else 0.5f
                    val expenseRatio = if (totalFlow > 0.0) (uiState.monthlyExpense / totalFlow).toFloat() else 0.5f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        if (totalFlow > 0.0) {
                            if (incomeRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(incomeRatio.coerceAtLeast(0.01f))
                                        .fillMaxSize()
                                        .background(financeColors.income)
                                )
                            }
                            if (expenseRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(expenseRatio.coerceAtLeast(0.01f))
                                        .fillMaxSize()
                                        .background(financeColors.expense)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Total Income",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FinanceFormatters.formatMoney(uiState.monthlyIncome, uiState.currencyCode),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = financeColors.income
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Total Expenses",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FinanceFormatters.formatMoney(uiState.monthlyExpense, uiState.currencyCode),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = financeColors.expense
                            )
                        }
                    }
                }
            }

            // Category Breakdown Donut & List
            item {
                FinanceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Category Breakdown",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RichPathCategoryChip(
                                label = "Expense",
                                selected = uiState.breakdownType == TransactionType.EXPENSE,
                                onClick = { onBreakdownTypeChange(TransactionType.EXPENSE) },
                                accentColor = financeColors.expense,
                                modifier = Modifier.testTag("analytics_breakdown_expense")
                            )
                            RichPathCategoryChip(
                                label = "Income",
                                selected = uiState.breakdownType == TransactionType.INCOME,
                                onClick = { onBreakdownTypeChange(TransactionType.INCOME) },
                                accentColor = financeColors.income,
                                modifier = Modifier.testTag("analytics_breakdown_income")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (uiState.categorySlices.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Insights,
                            title = "No Data for ${FinanceFormatters.formatShortMonth(uiState.selectedMonth)}",
                            subtitle = "Add ${uiState.breakdownType.name.lowercase()} transactions in this month to visualize your category breakdown."
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CategoryDonutChart(
                                slices = uiState.categorySlices,
                                totalAmount = breakdownTotal,
                                currencyCode = uiState.currencyCode,
                                centerLabel = if (uiState.breakdownType == TransactionType.EXPENSE) "Spent" else "Earned"
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            uiState.categorySlices.forEach { slice ->
                                val sliceColor = Color(slice.colorHex)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = slice.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${FinanceFormatters.formatMoney(slice.amount, uiState.currencyCode)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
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
                        }
                    }
                }
            }

            // 6-Month Trends Line Chart (zero animation)
            item {
                FinanceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "6-Month Trends",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Income and spending trajectory",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ChartLegendRow()
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SpendingTrendLineChart(points = uiState.last6MonthsTrend)
                }
            }

            // Month-over-Month Comparison
            item {
                val prevMonthName = FinanceFormatters.formatShortMonth(uiState.selectedMonth.minusMonths(1))
                val currMonthName = FinanceFormatters.formatShortMonth(uiState.selectedMonth)
                FinanceCard {
                    Text(
                        text = "Month Comparison",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$currMonthName vs $prevMonthName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ComparisonRow(
                        label = "Income",
                        currentAmount = uiState.monthlyIncome,
                        previousAmount = uiState.previousMonthIncome,
                        deltaPercent = uiState.incomeDeltaPercent,
                        currencyCode = uiState.currencyCode,
                        positiveIsGood = true
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    ComparisonRow(
                        label = "Expenses",
                        currentAmount = uiState.monthlyExpense,
                        previousAmount = uiState.previousMonthExpense,
                        deltaPercent = uiState.expenseDeltaPercent,
                        currencyCode = uiState.currencyCode,
                        positiveIsGood = false
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    GlassMicroCard(
        modifier = modifier,
        accentColor = accentColor,
        contentPadding = 14.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlowingIndicatorDot(color = accentColor, size = 6.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    currentAmount: Double,
    previousAmount: Double,
    deltaPercent: Double?,
    currencyCode: String,
    positiveIsGood: Boolean
) {
    val financeColors = LocalFinanceColors.current
    val badgeColor = when {
        deltaPercent == null -> MaterialTheme.colorScheme.onSurfaceVariant
        (deltaPercent >= 0 && positiveIsGood) || (deltaPercent < 0 && !positiveIsGood) -> financeColors.income
        else -> financeColors.expense
    }
    val badgeBg = when {
        deltaPercent == null -> MaterialTheme.colorScheme.surfaceContainerHighest
        (deltaPercent >= 0 && positiveIsGood) || (deltaPercent < 0 && !positiveIsGood) -> financeColors.incomeContainer
        else -> financeColors.expenseContainer
    }
    val deltaText = deltaPercent?.let {
        val sign = if (it >= 0) "+" else ""
        String.format(Locale.US, "%s%.1f%%", sign, it)
    } ?: "N/A"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Current: ${FinanceFormatters.formatMoney(currentAmount, currencyCode)}  •  Prev: ${FinanceFormatters.formatMoney(previousAmount, currencyCode)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = badgeBg
        ) {
            Text(
                text = deltaText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                selectedMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                breakdownType = TransactionType.EXPENSE,
                monthlyIncome = 6500.0,
                monthlyExpense = 2420.0,
                netSavings = 4080.0,
                savingsRatePercent = 62,
                categorySlices = SamplePreviewData.categorySlices,
                last6MonthsTrend = SamplePreviewData.monthlyPoints,
                previousMonthIncome = 6500.0,
                previousMonthExpense = 4740.0,
                incomeDeltaPercent = 0.0,
                expenseDeltaPercent = -48.9,
                averageDailyExpense = 806.67
            ),
            onPreviousMonth = {},
            onNextMonth = {},
            onBreakdownTypeChange = {}
        )
    }
}
