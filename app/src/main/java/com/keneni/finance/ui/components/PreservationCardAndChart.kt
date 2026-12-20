package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalV121Strings
import com.keneni.finance.ui.util.PreservationCalculator
import com.keneni.finance.ui.util.PreservationChartPoint
import com.keneni.finance.ui.util.PreservationPrediction
import com.keneni.finance.ui.util.PreservationSummary

/**
 * Quiet Home card titled "Preserved money".
 * Shows Total balance, Preserved, and Free to spend (= balance - preserved),
 * respecting the existing eye/hide toggle. Displays a compact red shortfall
 * indicator when balance is below preserved total, or a due-today badge.
 */
@Composable
fun PreservedMoneyHomeCard(
    summary: PreservationSummary,
    currencyCode: String,
    isBalanceHidden: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v121 = LocalV121Strings.current
    val financeColors = LocalFinanceColors.current
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    fun moneyOrMask(amount: Double): String =
        if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(amount, currencyCode)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("home_preserved_money_card"),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        shadowElevation = 4.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (summary.isShortfall) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (summary.isShortfall) Icons.Rounded.WarningAmber else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (summary.isShortfall) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = v121.preservedMoneyTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (summary.dueReminders.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = v121.dueTodayBadge(summary.dueReminders.size),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = v121.tapToManageHint,
                    tint = mutedColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Three concise figures: Total balance | Preserved | Free to spend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = v121.totalBalanceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = moneyOrMask(summary.totalBalance),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_preserved_total_balance")
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = v121.preservedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = moneyOrMask(summary.preservedTotal),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (summary.preservedTotal > 0.0) MaterialTheme.colorScheme.primary else mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_preserved_amount")
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = v121.freeToSpendLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = moneyOrMask(summary.freeToSpend),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            summary.isShortfall -> MaterialTheme.colorScheme.error
                            summary.freeToSpend > 0.0 -> financeColors.income
                            else -> mutedColor
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_preserved_free_to_spend")
                    )
                }
            }

            if (summary.isShortfall) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_preserved_shortfall_banner")
                ) {
                    Text(
                        text = v121.shortfallWarning(moneyOrMask(summary.shortfallAmount)),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            } else {
                val compactLine = compactPredictionLine(summary, isBalanceHidden, v121)
                if (compactLine != null) {
                    Text(
                        text = compactLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_preserved_prediction_line")
                    )
                }
            }
        }
    }
}

private fun compactPredictionLine(
    summary: PreservationSummary,
    isBalanceHidden: Boolean,
    v121: com.keneni.finance.ui.util.V121Strings
): String? {
    val pred = summary.prediction
    return when {
        isBalanceHidden -> null
        !pred.hasValidBalance -> null
        summary.freeToSpend <= 0.0 && summary.preservedTotal > 0.0 -> v121.predictionCompactEmpty
        pred.hasEnoughData && !pred.isZeroSpend && pred.daysUntilEmpty != null && pred.predictedEmptyDate != null -> {
            v121.predictionCompactLine(
                pred.daysUntilEmpty,
                PreservationCalculator.formatShortDate(pred.predictedEmptyDate)
            )
        }
        summary.activeItems.isEmpty() -> v121.nonePreservedYet
        else -> null
    }
}

/**
 * Simple Payno/coal-matched Canvas chart comparing planned free-money decline
 * (dashed muted line) against actual recent free/balance trend (solid primary line).
 */
@Composable
fun PreservationRunwayChart(
    prediction: PreservationPrediction,
    currencyCode: String,
    isBalanceHidden: Boolean,
    modifier: Modifier = Modifier
) {
    val v121 = LocalV121Strings.current
    val financeColors = LocalFinanceColors.current
    val plannedPoints = prediction.plannedDeclinePoints
    val actualPoints = prediction.actualTrendPoints

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("preservation_runway_chart"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = v121.chartTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendItem(color = MaterialTheme.colorScheme.primary, label = v121.chartActualLegend)
                ChartLegendItem(color = MaterialTheme.colorScheme.onSurfaceVariant, label = v121.chartPlannedLegend)
            }
        }

        if (isBalanceHidden || (plannedPoints.size < 2 && actualPoints.size < 2)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (isBalanceHidden) v121.hiddenMask else v121.chartEmptyState,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Column
        }

        val actualColor = MaterialTheme.colorScheme.primary
        val plannedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
        val gridColor = financeColors.cardBorder.copy(alpha = 0.55f)
        val allValues = (plannedPoints.map { it.value } + actualPoints.map { it.value })
        val maxVal = (allValues.maxOrNull() ?: 1.0).coerceAtLeast(1.0)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    val padH = 8.dp.toPx()
                    val padV = 10.dp.toPx()
                    val drawW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val drawH = (size.height - padV * 2f).coerceAtLeast(1f)

                    // Subtle horizontal grid lines
                    for (step in 0..2) {
                        val y = padV + drawH * (step / 2f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(padH + drawW, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    fun drawSeries(points: List<PreservationChartPoint>, color: Color, dashed: Boolean) {
                        if (points.size < 2) return
                        val path = Path()
                        points.forEachIndexed { idx, pt ->
                            val x = padH + drawW * (idx.toFloat() / (points.size - 1).toFloat())
                            val normalized = (pt.value / maxVal).coerceIn(0.0, 1.0).toFloat()
                            val y = padV + drawH * (1f - normalized)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = if (dashed) {
                                    PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                } else {
                                    null
                                }
                            )
                        )
                        val last = points.last()
                        val lx = padH + drawW
                        val ly = padV + drawH * (1f - (last.value / maxVal).coerceIn(0.0, 1.0).toFloat())
                        drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(lx, ly))
                    }

                    drawSeries(plannedPoints, plannedColor, dashed = true)
                    drawSeries(actualPoints, actualColor, dashed = false)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val leftLabel = actualPoints.firstOrNull()?.label ?: plannedPoints.firstOrNull()?.label.orEmpty()
                    val rightLabel = plannedPoints.lastOrNull()?.label ?: actualPoints.lastOrNull()?.label.orEmpty()
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FinanceFormatters.formatMoney(maxVal, currencyCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(8.dp),
            shape = CircleShape,
            color = color
        ) {}
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
