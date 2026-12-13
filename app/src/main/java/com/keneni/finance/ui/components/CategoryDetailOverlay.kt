package com.keneni.finance.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.util.CategoryOrReasonDetailSummary
import com.keneni.finance.ui.util.CategoryTimePoint
import com.keneni.finance.ui.util.CategoryValidator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Full-screen Payno-styled detail view for a Category or a grouped Repeated Reason.
 * Shows total, share %, count, average, most/least expensive (tappable), chart over time,
 * and every matching transaction ONE BY ONE (newest first, tappable to Transaction Detail).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CategoryDetailOverlay(
    detail: CategoryOrReasonDetailSummary,
    periodLabel: String,
    currencyCode: String,
    onNavigateBack: () -> Unit,
    onTransactionClick: (TransactionWithCategory) -> Unit,
    onEditCategory: (() -> Unit)? = null
) {
    BackHandler(onBack = onNavigateBack)

    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    val accentColor = Color(detail.colorHex)
    val dateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm", Locale.US)

    PaynoBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("category_detail_overlay"),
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
                    bottom = 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                // Header row with Back + Icon + Title
                item(key = "cat_detail_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("category_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (detail.isReasonFilter && detail.providerSender != null && detail.iconKey == null) {
                            ProviderIcon(sender = detail.providerSender, size = 38.dp, showInitialBadge = false)
                        } else {
                            CategoryIconBadge(
                                iconKey = detail.iconKey,
                                colorHex = detail.colorHex,
                                size = 38.dp,
                                iconSize = 20.dp
                            )
                        }
                        val editHandler = onEditCategory
                        val isEditableCategory = editHandler != null && !CategoryValidator.isProtectedNotFoundName(detail.title)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (isEditableCategory) {
                                        Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .combinedClickable(
                                                onClick = {},
                                                onLongClick = editHandler
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$periodLabel • ${strings.entriesCountText(detail.transactionCount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isEditableCategory) {
                            IconButton(
                                onClick = editHandler,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("category_detail_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = strings.editCategoryCd,
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                // Summary Metrics Card (Total, %, Count, Average)
                item(key = "cat_detail_summary") {
                    FinanceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = strings.totalSpentLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FinanceFormatters.formatMoney(detail.totalAmount, currencyCode),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.expense
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = financeColors.expenseContainer
                            ) {
                                Text(
                                    text = strings.spendingShareText(String.format(Locale.US, "%.1f", detail.sharePercent)),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = financeColors.expense,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DetailMetricColumn(
                                label = strings.countLabel,
                                value = "${detail.transactionCount}×",
                                modifier = Modifier.weight(1f)
                            )
                            DetailMetricColumn(
                                label = strings.averageLabel,
                                value = FinanceFormatters.formatMoney(detail.averageAmount, currencyCode),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Most Expensive & Least Expensive (both tappable -> TransactionDetailSheet)
                if (detail.mostExpensive != null || detail.leastExpensive != null) {
                    item(key = "cat_detail_extremes") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            detail.mostExpensive?.let { maxItem ->
                                Surface(
                                    onClick = { onTransactionClick(maxItem) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, financeColors.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 72.dp)
                                        .testTag("cat_detail_most_expensive")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = strings.mostExpensiveLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = FinanceFormatters.formatMoney(maxItem.transaction.amount, currencyCode),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = financeColors.expense,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = FinanceFormatters.formatDate(maxItem.transaction.dateEpochMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            detail.leastExpensive?.let { minItem ->
                                Surface(
                                    onClick = { onTransactionClick(minItem) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, financeColors.cardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 72.dp)
                                        .testTag("cat_detail_least_expensive")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = strings.leastExpensiveLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = FinanceFormatters.formatMoney(minItem.transaction.amount, currencyCode),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = FinanceFormatters.formatDate(minItem.transaction.dateEpochMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Chart Over Time
                if (detail.timelinePoints.isNotEmpty()) {
                    item(key = "cat_detail_chart") {
                        FinanceCard {
                            Text(
                                text = strings.spendingOverTimeLabel(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            CategoryTimelineBarChart(
                                points = detail.timelinePoints,
                                barColor = accentColor
                            )
                        }
                    }
                }

                // Transactions ONE BY ONE (newest first)
                item(key = "cat_detail_list_header") {
                    Text(
                        text = strings.transactionsCountHeaderText(detail.transactions.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (detail.transactions.isEmpty()) {
                    item(key = "cat_detail_empty") {
                        FinanceCard {
                            Text(
                                text = strings.noTransactionsRecordedPeriodText(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    item(key = "cat_detail_list_card") {
                        FinanceCard(contentPadding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                detail.transactions.forEachIndexed { index, item ->
                                    val tx = item.transaction
                                    val sender = if (tx.source == TransactionSource.SMS) {
                                        StatisticsAnalyticsCalculator.inferSender(tx.paymentMethod, tx.source)
                                    } else {
                                        null
                                    }
                                    val timeStr = dateTimeFormatter.format(
                                        Instant.ofEpochMilli(tx.dateEpochMillis).atZone(ZoneId.systemDefault())
                                    )
                                    val rawReason = tx.note.ifBlank {
                                        item.category?.name ?: tx.title
                                    }
                                    val reasonText = com.keneni.finance.data.local.ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits(rawReason, tx.type)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onTransactionClick(item) }
                                            .padding(horizontal = 6.dp, vertical = 8.dp)
                                            .testTag("cat_detail_tx_row_${tx.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (sender != null) {
                                            ProviderIcon(sender = sender, size = 40.dp, showInitialBadge = true)
                                        } else {
                                            CategoryIconBadge(
                                                iconKey = item.category?.iconKey,
                                                colorHex = item.category?.colorHex ?: detail.colorHex,
                                                size = 40.dp,
                                                iconSize = 20.dp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = reasonText,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$timeStr • ${tx.paymentMethod.ifBlank { tx.source.label }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = FinanceFormatters.formatSignedMoney(
                                                amount = tx.amount,
                                                currencyCode = currencyCode,
                                                isPositive = false
                                            ),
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
                                    if (index < detail.transactions.lastIndex) {
                                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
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
private fun DetailMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryTimelineBarChart(
    points: List<CategoryTimePoint>,
    barColor: Color
) {
    val gridColor = LocalFinanceColors.current.chartGrid
    val maxVal = points.maxOfOrNull { it.amount }?.takeIf { it > 0.0 } ?: 1.0

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val topPad = 8.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            for (i in 0..2) {
                val y = topPad + (chartH / 2f) * i
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (points.isEmpty()) return@Canvas
            val groupW = size.width / points.size
            val barW = (groupW * 0.45f).coerceIn(10.dp.toPx(), 28.dp.toPx())
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val h = ((pt.amount / maxVal).toFloat() * chartH).coerceIn(0f, chartH)
                if (h > 0f) {
                    val left = groupW * idx + (groupW - barW) / 2f
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, topPad + chartH - h),
                        size = Size(barW, h),
                        cornerRadius = radius
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
