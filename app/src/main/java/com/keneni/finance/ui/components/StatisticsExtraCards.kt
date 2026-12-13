package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.DailyReviewSummary
import com.keneni.finance.ui.util.ExpenseExtremesSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.IncomeSourceSlice
import com.keneni.finance.ui.util.LocalHideAmounts
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.SpendingReasonSlice
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.WeeklyReviewSummary
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Grouped Spending Reasons breakdown rendered inside the Spending by Category card.
 * Shows repeated reason count (e.g. "Internet ×3"), total ETB, and share %.
 * Tapping a reason opens CategoryDetailOverlay with its transactions one by one.
 */
@Composable
fun SpendingReasonsSubSection(
    reasons: List<SpendingReasonSlice>,
    currencyCode: String,
    onReasonClick: (SpendingReasonSlice) -> Unit
) {
    if (reasons.isEmpty()) return
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
    Spacer(modifier = Modifier.height(14.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.topSpendingReasons,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = strings.tapForDetails,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.testTag("stats_spending_reasons_section")
    ) {
        reasons.take(6).forEachIndexed { idx, slice ->
            val countTag = if (slice.transactionCount > 1) " ×${slice.transactionCount}" else ""
            val barColor = Color(slice.categoryColorHex)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onReasonClick(slice) }
                    .padding(vertical = 4.dp, horizontal = 2.dp)
                    .testTag("stats_reason_row_$idx"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (slice.providerSender != null && slice.categoryIconKey == null) {
                    ProviderIcon(sender = slice.providerSender, size = 34.dp, showInitialBadge = false)
                } else {
                    CategoryIconBadge(
                        iconKey = slice.categoryIconKey,
                        colorHex = slice.categoryColorHex,
                        size = 34.dp,
                        iconSize = 17.dp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${slice.label}$countTag",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${FinanceFormatters.formatMoney(slice.amount, currencyCode, hideAmounts = LocalHideAmounts.current)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { (slice.percentage / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * NEW Chart in Statistics: "Where money is coming from" — colored donut + source bars with %.
 */
@Composable
fun IncomeSourcesCard(
    slices: List<IncomeSourceSlice>,
    totalIncome: Double,
    currencyCode: String,
    selectedPeriodIndex: Int = 2,
    onPeriodSelected: (Int) -> Unit = {},
    periodSubtitle: String = "",
    emptyStateMessage: String = "No approved income in this period.",
    onSelectSource: (IncomeSourceSlice) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val donutSlices = slices.map { slice ->
        CategorySlice(
            categoryId = slice.id,
            name = slice.label,
            iconKey = "other_income",
            colorHex = slice.colorHex,
            amount = slice.amount,
            percentage = slice.percentage
        )
    }

    FinanceCard(modifier = Modifier.testTag("stats_income_sources_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.whereMoneyComingFrom,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = strings.income,
                style = MaterialTheme.typography.labelMedium,
                color = financeColors.income
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        PaynoOvalPillToggle(
            options = listOf(strings.periodDaily, strings.periodWeekly, strings.periodMonthly),
            selectedIndex = selectedPeriodIndex,
            onSelect = onPeriodSelected,
            isDarkTheme = financeColors.isDark,
            height = 36.dp,
            optionTagPrefix = "stats_income_period"
        )

        if (periodSubtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = periodSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            CategoryDonutChart(
                slices = donutSlices,
                totalAmount = totalIncome,
                currencyCode = currencyCode,
                centerLabel = strings.income,
                onSliceClick = { clicked ->
                    slices.firstOrNull { it.id == clicked.categoryId }?.let(onSelectSource)
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (slices.isEmpty()) {
            Text(
                text = emptyStateMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = strings.tapSourceDetails,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                slices.forEach { slice ->
                    val countTag = if (slice.transactionCount > 1) " ×${slice.transactionCount}" else ""
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSource(slice) }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("stats_income_source_${slice.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (slice.providerSender != null) {
                            ProviderIcon(sender = slice.providerSender, size = 36.dp, showInitialBadge = false)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(slice.colorHex).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(slice.colorHex))
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${slice.label}$countTag",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${FinanceFormatters.formatMoney(slice.amount, currencyCode, hideAmounts = LocalHideAmounts.current)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LocalFinanceColors.current.income
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (slice.percentage / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = Color(slice.colorHex),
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

/**
 * Expense Extremes card: Biggest single expense, Biggest reason total (if distinct),
 * and Smallest expense — each tappable to open Transaction Detail or Category/Reason Detail.
 */
@Composable
fun ExpenseExtremesCard(
    extremes: ExpenseExtremesSummary,
    currencyCode: String,
    onTransactionClick: (TransactionWithCategory) -> Unit,
    onReasonTotalClick: (SpendingReasonSlice) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current

    FinanceCard(modifier = Modifier.testTag("stats_expense_extremes_card")) {
        Text(
            text = strings.spendingHighlights,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!extremes.hasData) {
            Text(
                text = strings.noExpensesRecordedPeriod,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@FinanceCard
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            extremes.biggestSingleExpense?.let { biggest ->
                ExtremeTransactionRow(
                    badgeLabel = strings.biggestSingleExpense,
                    item = biggest,
                    currencyCode = currencyCode,
                    amountColor = financeColors.expense,
                    testTag = "stats_biggest_single_expense",
                    onClick = { onTransactionClick(biggest) }
                )
            }

            if (extremes.showReasonTotalSeparately) {
                extremes.biggestReasonTotal?.let { reasonTotal ->
                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onReasonTotalClick(reasonTotal) }
                            .padding(vertical = 4.dp)
                            .testTag("stats_biggest_reason_total"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (reasonTotal.providerSender != null && reasonTotal.categoryIconKey == null) {
                            ProviderIcon(sender = reasonTotal.providerSender, size = 40.dp, showInitialBadge = false)
                        } else {
                            CategoryIconBadge(
                                iconKey = reasonTotal.categoryIconKey,
                                colorHex = reasonTotal.categoryColorHex,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.biggestReasonTotal,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${reasonTotal.label} ×${reasonTotal.transactionCount}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.spendingShareText(String.format(Locale.US, "%.1f", reasonTotal.percentage)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FinanceFormatters.formatMoney(reasonTotal.amount, currencyCode, hideAmounts = LocalHideAmounts.current),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = financeColors.expense
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = strings.tapForDetails,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            extremes.smallestSingleExpense?.let { smallest ->
                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                ExtremeTransactionRow(
                    badgeLabel = strings.smallestExpense,
                    item = smallest,
                    currencyCode = currencyCode,
                    amountColor = financeColors.expense,
                    testTag = "stats_smallest_expense",
                    onClick = { onTransactionClick(smallest) }
                )
            }
        }
    }
}

@Composable
private fun ExtremeTransactionRow(
    badgeLabel: String,
    item: TransactionWithCategory,
    currencyCode: String,
    amountColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val tx = item.transaction
    val sender = if (tx.source == TransactionSource.SMS) {
        StatisticsAnalyticsCalculator.inferSender(tx.paymentMethod, tx.source)
    } else {
        null
    }
    val reasonLabel = StatisticsAnalyticsCalculator.spendingReasonLabel(item)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (sender != null) {
            ProviderIcon(sender = sender, size = 40.dp, showInitialBadge = true)
        } else {
            CategoryIconBadge(
                iconKey = item.category?.iconKey,
                colorHex = item.category?.colorHex ?: 0xFF64748B,
                size = 40.dp,
                iconSize = 20.dp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = reasonLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = FinanceFormatters.formatDate(tx.dateEpochMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = FinanceFormatters.formatSignedMoney(
                amount = tx.amount,
                currencyCode = currencyCode,
                isPositive = false,
                hideAmounts = LocalHideAmounts.current
            ),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = amountColor
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "View transaction detail",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Daily Review card with < date > selector arrows, today vs yesterday comparison,
 * hourly mini bars, simple English summary, and tappable day transactions.
 */
@Composable
fun DailyReviewCard(
    review: DailyReviewSummary,
    currencyCode: String,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onTransactionClick: (TransactionWithCategory) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val dateLabel = if (review.isToday) {
        "${strings.todayLabel} (${review.selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))})"
    } else {
        review.selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
    }

    FinanceCard(modifier = Modifier.testTag("stats_daily_review_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.dailyReview,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPreviousDay,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("daily_review_prev_day")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous day",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onNextDay,
                    enabled = review.canGoNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("daily_review_next_day")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next day",
                        tint = if (review.canGoNext) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = strings.dailyReviewSummaryText(
                selectedDate = review.selectedDate,
                isToday = review.isToday,
                daySpent = review.daySpent,
                dayReceived = review.dayReceived,
                currencyCode = currencyCode,
                biggestReason = review.biggestReason,
                percentChange = review.percentChangeVsPreviousDay,
                hideAmounts = LocalHideAmounts.current
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (!review.hasActivity) {
            return@FinanceCard
        }

        Spacer(modifier = Modifier.height(14.dp))

        ReviewMetricsStrip(
            spent = review.daySpent,
            received = review.dayReceived,
            net = review.dayNet,
            txCount = review.dayTransactionCount,
            biggestReason = review.biggestReason,
            percentChange = review.percentChangeVsPreviousDay,
            comparisonLabel = if (review.isToday) strings.vsYesterday else strings.vsPrevDay,
            currencyCode = currencyCode
        )

        if (review.hourlyBuckets.isNotEmpty() && review.daySpent > 0.0) {
            Spacer(modifier = Modifier.height(14.dp))
            MiniReviewBarChart(
                labels = review.hourlyBuckets.map { it.label },
                values = review.hourlyBuckets.map { it.amount },
                highlightIndex = review.hourlyBuckets.indices.maxByOrNull { review.hourlyBuckets[it].amount },
                barColor = financeColors.expense
            )
        }

        if (review.dayTransactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                review.dayTransactions.take(4).forEach { item ->
                    TransactionRowItem(
                        item = item,
                        currencyCode = currencyCode,
                        onClick = { onTransactionClick(item) }
                    )
                }
            }
        }
    }
}

/**
 * Weekly Review card (Mon-Sun this week vs last week) with 7-day bar chart,
 * honest % change badge, simple English sentence, and tappable recent transactions.
 */
@Composable
fun WeeklyReviewCard(
    review: WeeklyReviewSummary,
    currencyCode: String,
    onTransactionClick: (TransactionWithCategory) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val rangeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    val rangeStr = "${review.weekStart.format(rangeFormatter)} – ${review.weekEnd.format(rangeFormatter)}"

    FinanceCard(modifier = Modifier.testTag("stats_weekly_review_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.weeklyReview,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = rangeStr,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = strings.weeklyReviewSummaryText(
                thisWeekSpent = review.thisWeekSpent,
                thisWeekReceived = review.thisWeekReceived,
                currencyCode = currencyCode,
                biggestReason = review.biggestReasonThisWeek,
                percentChange = review.percentChangeVsLastWeek,
                hideAmounts = LocalHideAmounts.current
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (!review.hasThisWeekActivity) {
            return@FinanceCard
        }

        Spacer(modifier = Modifier.height(14.dp))

        ReviewMetricsStrip(
            spent = review.thisWeekSpent,
            received = review.thisWeekReceived,
            net = review.thisWeekNet,
            txCount = review.thisWeekTransactionCount,
            biggestReason = review.biggestReasonThisWeek,
            percentChange = review.percentChangeVsLastWeek,
            comparisonLabel = strings.vsLastWeek,
            currencyCode = currencyCode
        )

        if (review.dailySpending.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            MiniReviewBarChart(
                labels = review.dailySpending.map { it.shortLabel },
                values = review.dailySpending.map { it.amount },
                highlightIndex = review.dailySpending.indexOfFirst { it.isToday }.takeIf { it >= 0 },
                barColor = financeColors.expense
            )
        }

        if (review.thisWeekTransactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                review.thisWeekTransactions.take(3).forEach { item ->
                    TransactionRowItem(
                        item = item,
                        currencyCode = currencyCode,
                        onClick = { onTransactionClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewMetricsStrip(
    spent: Double,
    received: Double,
    net: Double,
    txCount: Int,
    biggestReason: String?,
    percentChange: Int?,
    comparisonLabel: String,
    currencyCode: String
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val hideAmounts = LocalHideAmounts.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactMetricBox(
            label = strings.spentLabel,
            value = FinanceFormatters.formatCompactMoney(spent, currencyCode, hideAmounts = hideAmounts),
            valueColor = financeColors.expense,
            modifier = Modifier.weight(1f)
        )
        CompactMetricBox(
            label = strings.receivedLabel,
            value = FinanceFormatters.formatCompactMoney(received, currencyCode, hideAmounts = hideAmounts),
            valueColor = financeColors.income,
            modifier = Modifier.weight(1f)
        )
        CompactMetricBox(
            label = strings.netLabel,
            value = FinanceFormatters.formatCompactMoney(net, currencyCode, hideAmounts = hideAmounts),
            valueColor = if (net >= 0.0) financeColors.income else financeColors.expense,
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = strings.txCountText(txCount),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        if (!biggestReason.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = strings.topPrefixText(biggestReason),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (percentChange != null) {
            val isUp = percentChange > 0
            val badgeBg = if (isUp) financeColors.expenseContainer else financeColors.incomeContainer
            val badgeFg = if (isUp) financeColors.expense else financeColors.income
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (percentChange != 0) {
                        Icon(
                            imageVector = if (isUp) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = "${abs(percentChange)}% $comparisonLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMetricBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, financeColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniReviewBarChart(
    labels: List<String>,
    values: List<Double>,
    highlightIndex: Int?,
    barColor: Color
) {
    val gridColor = LocalFinanceColors.current.chartGrid
    val maxVal = values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val topPad = 6.dp.toPx()
            val bottomPad = 4.dp.toPx()
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            drawLine(
                color = gridColor,
                start = Offset(0f, topPad + chartH),
                end = Offset(size.width, topPad + chartH),
                strokeWidth = 1.dp.toPx()
            )
            if (values.isEmpty()) return@Canvas
            val groupW = size.width / values.size
            val barW = (groupW * 0.44f).coerceIn(8.dp.toPx(), 20.dp.toPx())
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

            values.forEachIndexed { idx, amt ->
                val h = if (amt > 0.0) {
                    ((amt / maxVal).toFloat() * chartH).coerceIn(4.dp.toPx(), chartH)
                } else {
                    0f
                }
                if (h > 0f) {
                    val left = groupW * idx + (groupW - barW) / 2f
                    val color = if (idx == highlightIndex) barColor else barColor.copy(alpha = 0.65f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, topPad + chartH - h),
                        size = Size(barW, h),
                        cornerRadius = radius
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (idx == highlightIndex) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (idx == highlightIndex) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeSourceTransactionsSheet(
    slice: IncomeSourceSlice,
    periodLabel: String,
    currencyCode: String,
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
                if (slice.providerSender != null) {
                    ProviderIcon(sender = slice.providerSender, size = 44.dp, showInitialBadge = true)
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(slice.colorHex).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(slice.colorHex))
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$periodLabel • ${FinanceFormatters.formatMoney(slice.amount, currencyCode, hideAmounts = LocalHideAmounts.current)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = financeColors.cardBorder)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(
                    items = slice.transactions,
                    key = { _, item -> item.transaction.id }
                ) { index, item ->
                    TransactionRowItem(
                        item = item,
                        currencyCode = currencyCode,
                        showSourceLabel = true,
                        onClick = { onTransactionClick(item) }
                    )
                    if (index < slice.transactions.lastIndex) {
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}
