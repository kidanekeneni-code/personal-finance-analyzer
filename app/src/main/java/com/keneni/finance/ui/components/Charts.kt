package com.keneni.finance.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.FinanceFormatters
import java.time.YearMonth
import kotlin.math.max

data class MonthlyChartPoint(
    val yearMonth: YearMonth,
    val income: Double,
    val expense: Double
)

data class CategorySlice(
    val categoryId: Long,
    val name: String,
    val iconKey: String,
    val colorHex: Long,
    val amount: Double,
    val percentage: Float
)

@Composable
fun ChartLegendRow(
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendDot(color = financeColors.income, label = "Income")
        LegendDot(color = financeColors.expense, label = "Expenses")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun MonthlyCashflowBarChart(
    points: List<MonthlyChartPoint>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
        )
    }

    val maxVal = max(
        points.maxOfOrNull { max(it.income, it.expense) } ?: 0.0,
        1.0
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
        ) {
            val gridLines = 3
            val topPad = 12.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val chartHeight = size.height - topPad - bottomPad

            for (i in 0..gridLines) {
                val y = topPad + (chartHeight / gridLines) * i
                drawLine(
                    color = financeColors.chartGrid,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (points.isEmpty()) return@Canvas

            val groupWidth = size.width / points.size
            val barWidth = (groupWidth * 0.28f).coerceIn(8.dp.toPx(), 18.dp.toPx())
            val gapBetweenBars = 4.dp.toPx()
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            points.forEachIndexed { index, point ->
                val centerX = groupWidth * index + groupWidth / 2f
                val incomeHeight = ((point.income / maxVal).toFloat() * chartHeight * progress.value)
                    .coerceAtLeast(if (point.income > 0) 4.dp.toPx() else 0f)
                val expenseHeight = ((point.expense / maxVal).toFloat() * chartHeight * progress.value)
                    .coerceAtLeast(if (point.expense > 0) 4.dp.toPx() else 0f)

                val baseY = topPad + chartHeight

                if (incomeHeight > 0f) {
                    drawRoundRect(
                        color = financeColors.income,
                        topLeft = Offset(centerX - gapBetweenBars / 2f - barWidth, baseY - incomeHeight),
                        size = Size(barWidth, incomeHeight),
                        cornerRadius = radius
                    )
                }
                if (expenseHeight > 0f) {
                    drawRoundRect(
                        color = financeColors.expense,
                        topLeft = Offset(centerX + gapBetweenBars / 2f, baseY - expenseHeight),
                        size = Size(barWidth, expenseHeight),
                        cornerRadius = radius
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { point ->
                Text(
                    text = FinanceFormatters.formatShortMonth(point.yearMonth),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CategoryDonutChart(
    slices: List<CategorySlice>,
    totalAmount: Double,
    currencyCode: String,
    centerLabel: String,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progress = remember { Animatable(0f) }

    LaunchedEffect(slices) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(184.dp)) {
            val strokeWidth = 24.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            // Background track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )

            if (slices.isNotEmpty() && totalAmount > 0.0) {
                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                slices.forEach { slice ->
                    val rawSweep = (slice.amount / totalAmount).toFloat() * 360f
                    val animatedSweep = (rawSweep - gapDegrees).coerceAtLeast(1f) * progress.value
                    drawArc(
                        color = Color(slice.colorHex),
                        startAngle = startAngle,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = FinanceFormatters.formatCompactMoney(totalAmount, currencyCode),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SpendingTrendLineChart(
    points: List<MonthlyChartPoint>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface

    val maxVal = max(
        points.maxOfOrNull { max(it.income, it.expense) } ?: 0.0,
        1.0
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
        ) {
            val topPad = 14.dp.toPx()
            val bottomPad = 12.dp.toPx()
            val sidePad = 16.dp.toPx()
            val chartHeight = size.height - topPad - bottomPad
            val chartWidth = size.width - sidePad * 2

            // Horizontal gridlines
            for (i in 0..3) {
                val y = topPad + (chartHeight / 3f) * i
                drawLine(
                    color = financeColors.chartGrid,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (points.size < 2) return@Canvas

            val stepX = chartWidth / (points.size - 1)

            fun pointOffset(index: Int, value: Double): Offset {
                val x = sidePad + index * stepX
                val y = topPad + chartHeight - ((value / maxVal).toFloat() * chartHeight)
                return Offset(x, y)
            }

            val incomeOffsets = points.mapIndexed { i, p -> pointOffset(i, p.income) }
            val expenseOffsets = points.mapIndexed { i, p -> pointOffset(i, p.expense) }

            // Expense area subtle gradient
            val expenseFill = Path().apply {
                moveTo(expenseOffsets.first().x, topPad + chartHeight)
                expenseOffsets.forEach { lineTo(it.x, it.y) }
                lineTo(expenseOffsets.last().x, topPad + chartHeight)
                close()
            }
            drawPath(
                path = expenseFill,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        financeColors.expense.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    startY = topPad,
                    endY = topPad + chartHeight
                )
            )

            // Income line
            val incomePath = Path().apply {
                moveTo(incomeOffsets.first().x, incomeOffsets.first().y)
                incomeOffsets.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path = incomePath,
                color = financeColors.income,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Expense line
            val expensePath = Path().apply {
                moveTo(expenseOffsets.first().x, expenseOffsets.first().y)
                expenseOffsets.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path = expensePath,
                color = financeColors.expense,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Nodes
            incomeOffsets.forEach { offset ->
                drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = offset)
                drawCircle(color = financeColors.income, radius = 3.5.dp.toPx(), center = offset)
            }
            expenseOffsets.forEach { offset ->
                drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = offset)
                drawCircle(color = financeColors.expense, radius = 3.5.dp.toPx(), center = offset)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { point ->
                Text(
                    text = FinanceFormatters.formatShortMonth(point.yearMonth),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
