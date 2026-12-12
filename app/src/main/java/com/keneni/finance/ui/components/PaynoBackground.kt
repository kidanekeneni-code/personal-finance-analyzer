package com.keneni.finance.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.keneni.finance.ui.theme.LocalFinanceColors

@Composable
fun PaynoBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val bgColor = MaterialTheme.colorScheme.background
    val stripeColor = if (financeColors.isDark) {
        Color(0xFFFFFFFF).copy(alpha = 0.045f)
    } else {
        Color(0xFF1B2A4A).copy(alpha = 0.038f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stripeInterval = 28.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = stripeColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                x += stripeInterval
            }
        }
        content()
    }
}
