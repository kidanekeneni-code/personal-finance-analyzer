package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.util.CategoryRoutineDelta
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.SavingsChartPoint
import com.keneni.finance.ui.util.SavingsPlanComparison
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Clean two-line Planned vs Actual savings chart using ONLY existing Payno/coal theme tokens.
 * Planned = muted dashed line; Actual = crisp solid primary/income line.
 * Tap anywhere on the chart to inspect exact values for that checkpoint.
 */
@Composable
fun PlannedVsActualLineChart(
    planned: List<SavingsChartPoint>,
    actual: List<SavingsChartPoint>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val plannedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val actualColor = if (financeColors.isDark) financeColors.income else MaterialTheme.colorScheme.primary
    val gridColor = financeColors.chartGrid
    val dotCenterColor = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surface

    var selectedIndex by remember(planned, actual) { mutableIntStateOf(-1) }

    val pointCount = max(planned.size, actual.size).coerceAtLeast(2)
    val maxVal = remember(planned, actual) {
        val peak = (planned.map { it.value } + actual.map { it.value }).maxOrNull() ?: 1.0
        max(1.0, peak * 1.12)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("planned_vs_actual_chart"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendChip(color = plannedColor, label = v114.plannedLineLabel, isDashed = true)
                LegendChip(color = actualColor, label = v114.actualLineLabel, isDashed = false)
            }
            Text(
                text = FinanceFormatters.formatCompactMoney(maxVal / 1.12, currencyCode),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Interactive detail callout when user taps a point
        if (selectedIndex in 0 until pointCount) {
            val p = planned.getOrNull(selectedIndex)
            val a = actual.getOrNull(selectedIndex)
            val label = p?.label ?: a?.label ?: ""
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        p?.let {
                            Text(
                                text = "${v114.plannedLineLabel}: ${FinanceFormatters.formatCompactMoney(it.value, currencyCode)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        a?.let {
                            Text(
                                text = "${v114.actualLineLabel}: ${FinanceFormatters.formatCompactMoney(it.value, currencyCode)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = actualColor
                            )
                        }
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .pointerInput(pointCount) {
                    detectTapGestures { offset ->
                        val stepX = size.width.toFloat() / max(1, pointCount - 1)
                        val idx = (offset.x / stepX).roundToInt().coerceIn(0, pointCount - 1)
                        selectedIndex = if (selectedIndex == idx) -1 else idx
                    }
                }
        ) {
            val topPad = 10.dp.toPx()
            val bottomPad = 10.dp.toPx()
            val leftPad = 6.dp.toPx()
            val rightPad = 6.dp.toPx()
            val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            // 3 clean horizontal grid lines
            for (i in 0..2) {
                val y = topPad + chartH * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + chartW, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            fun xFor(index: Int): Float =
                leftPad + (index.toFloat() / max(1, pointCount - 1)) * chartW

            fun yFor(value: Double): Float {
                val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                return topPad + chartH * (1f - ratio)
            }

            // Selected guide line
            if (selectedIndex in 0 until pointCount) {
                val sx = xFor(selectedIndex)
                drawLine(
                    color = gridColor.copy(alpha = 0.9f),
                    start = Offset(sx, topPad),
                    end = Offset(sx, topPad + chartH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            // Planned line (dashed muted)
            if (planned.size >= 2) {
                val plannedPath = Path()
                planned.forEachIndexed { idx, pt ->
                    val x = xFor(idx)
                    val y = yFor(pt.value)
                    if (idx == 0) plannedPath.moveTo(x, y) else plannedPath.lineTo(x, y)
                }
                drawPath(
                    path = plannedPath,
                    color = plannedColor,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                )
            }

            // Actual line (solid clean accent)
            if (actual.size >= 2) {
                val actualPath = Path()
                actual.forEachIndexed { idx, pt ->
                    val x = xFor(idx)
                    val y = yFor(pt.value)
                    if (idx == 0) actualPath.moveTo(x, y) else actualPath.lineTo(x, y)
                }
                drawPath(
                    path = actualPath,
                    color = actualColor,
                    style = Stroke(
                        width = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Endpoints & selected point dots
            actual.forEachIndexed { idx, pt ->
                if (idx == actual.lastIndex || idx == selectedIndex) {
                    val x = xFor(idx)
                    val y = yFor(pt.value)
                    drawCircle(
                        color = actualColor,
                        radius = if (idx == selectedIndex) 5.5.dp.toPx() else 4.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = dotCenterColor,
                        radius = 2.dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }
        }

        // X-axis clean labels (first, middle, last)
        if (planned.isNotEmpty()) {
            val firstLabel = planned.first().label
            val midLabel = planned[planned.size / 2].label
            val lastLabel = planned.last().label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(firstLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (planned.size > 2) {
                    Text(midLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(lastLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (selectedIndex < 0) {
            Text(
                text = v114.tapChartForDetailHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun LegendChip(
    color: Color,
    label: String,
    isDashed: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isDashed) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(modifier = Modifier.width(6.dp).height(2.dp).background(color, RoundedCornerShape(1.dp)))
                Box(modifier = Modifier.width(5.dp).height(2.dp).background(color, RoundedCornerShape(1.dp)))
            }
        } else {
            Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Horizontal category percent-change bars vs pre-plan 30d routine (e.g. "Coffee -30%").
 * Tap any row to view exact pre-plan vs during-plan daily average.
 */
@Composable
fun CategoryDeltaBarsChart(
    deltas: List<CategoryRoutineDelta>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    var selectedCategory by remember(deltas) { mutableStateOf<String?>(null) }
    val visibleDeltas = remember(deltas) { deltas.take(6) }
    val maxMagnitude = remember(visibleDeltas) {
        visibleDeltas.maxOfOrNull { abs(it.deltaPercent) }?.coerceAtLeast(20) ?: 100
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("category_delta_bars_chart"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        visibleDeltas.forEach { delta ->
            val isSaved = delta.deltaPercent <= 0
            val barColor = if (isSaved) financeColors.income else financeColors.expense
            val barFraction = (abs(delta.deltaPercent).toFloat() / maxMagnitude.toFloat()).coerceIn(0.08f, 1f)
            val isSelected = selectedCategory == delta.categoryName
            val signPrefix = if (delta.deltaPercent > 0) "+" else ""

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        selectedCategory = if (isSelected) null else delta.categoryName
                    }
                    .padding(vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = delta.categoryName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$signPrefix${delta.deltaPercent}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = barColor
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(financeColors.chartGrid)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(barFraction)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }

                if (isSelected) {
                    Text(
                        text = "${FinanceFormatters.formatCompactMoney(delta.prePlanDailyAvg, currencyCode)}/d → " +
                            "${FinanceFormatters.formatCompactMoney(delta.duringPlanDailyAvg, currencyCode)}/d " +
                            "(${FinanceFormatters.formatCompactMoney(delta.totalDuringPlan, currencyCode)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Grouped bar comparison between Plan A and Plan B across Goal, Saved, and Daily Routine.
 * Uses only Payno/coal theme tokens. Tap any metric group for exact figures.
 */
@Composable
fun PlanComparisonGroupedBarChart(
    comparison: SavingsPlanComparison,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val colorA = MaterialTheme.colorScheme.primary
    val colorB = financeColors.income

    data class MetricPair(val label: String, val aVal: Double, val bVal: Double)

    val metrics = remember(comparison, v114) {
        listOf(
            MetricPair(v114.goalMetricLabel, comparison.planA.targetAmount, comparison.planB.targetAmount),
            MetricPair(v114.savedMetricLabel, comparison.planA.savedAmount, comparison.planB.savedAmount),
            MetricPair(
                v114.dailyRoutineMetricLabel,
                comparison.planA.dailyRoutineDuringPlan,
                comparison.planB.dailyRoutineDuringPlan
            )
        )
    }

    var selectedMetricIdx by remember(comparison) { mutableIntStateOf(-1) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("plan_comparison_grouped_chart"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendChip(color = colorA, label = comparison.planA.goal.name, isDashed = false)
            LegendChip(color = colorB, label = comparison.planB.goal.name, isDashed = false)
        }

        metrics.forEachIndexed { idx, metric ->
            val maxPair = max(metric.aVal, metric.bVal).coerceAtLeast(1.0)
            val fracA = (metric.aVal / maxPair).toFloat().coerceIn(0.06f, 1f)
            val fracB = (metric.bVal / maxPair).toFloat().coerceIn(0.06f, 1f)
            val expanded = selectedMetricIdx == idx

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { selectedMetricIdx = if (expanded) -1 else idx }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = metric.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Plan A bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(financeColors.chartGrid)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fracA)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(colorA)
                        )
                    }
                    Text(
                        text = FinanceFormatters.formatCompactMoney(metric.aVal, currencyCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Plan B bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(financeColors.chartGrid)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fracB)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(colorB)
                        )
                    }
                    Text(
                        text = FinanceFormatters.formatCompactMoney(metric.bVal, currencyCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (expanded) {
                    Text(
                        text = "${comparison.planA.goal.name}: ${FinanceFormatters.formatMoney(metric.aVal, currencyCode)}  •  " +
                            "${comparison.planB.goal.name}: ${FinanceFormatters.formatMoney(metric.bVal, currencyCode)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
