package com.keneni.finance.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.keneni.finance.security.SecurityCryptoManager
import com.keneni.finance.ui.util.LocalV117Strings
import kotlin.math.hypot

/**
 * Tactile 3x3 pattern grid using Material 3 / Payno colors.
 * Emits normalized comma-separated dot indices (e.g. "0,1,2,5") on gesture completion.
 */
@Composable
fun PatternLockGrid(
    onPatternComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    enabled: Boolean = true,
    onPatternStart: () -> Unit = {}
) {
    val v117 = LocalV117Strings.current
    val activeColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val idleDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val idleRingColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val lineColor = activeColor.copy(alpha = 0.80f)

    var selectedPoints by remember { mutableStateOf<List<Int>>(emptyList()) }
    var currentPointer by remember { mutableStateOf<Offset?>(null) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }

    fun dotCenter(index: Int, width: Float, height: Float): Offset {
        val col = index % 3
        val row = index / 3
        val stepX = width / 3f
        val stepY = height / 3f
        return Offset(
            x = stepX * (col + 0.5f),
            y = stepY * (row + 0.5f)
        )
    }

    fun hitTestDot(pos: Offset, width: Float, height: Float): Int? {
        if (width <= 0f || height <= 0f) return null
        val hitRadius = (minOf(width, height) / 3f) * 0.38f
        for (idx in 0..8) {
            val center = dotCenter(idx, width, height)
            if (hypot((pos.x - center.x).toDouble(), (pos.y - center.y).toDouble()) <= hitRadius) {
                return idx
            }
        }
        return null
    }

    fun maybeAddIntermediatePoint(prev: Int, next: Int, currentList: MutableList<Int>) {
        val pr = prev / 3
        val pc = prev % 3
        val nr = next / 3
        val nc = next % 3
        if ((pr + nr) % 2 == 0 && (pc + nc) % 2 == 0) {
            val mid = ((pr + nr) / 2) * 3 + ((pc + nc) / 2)
            if (mid != prev && mid != next && mid !in currentList) {
                currentList.add(mid)
            }
        }
    }

    fun registerHit(pos: Offset) {
        val w = gridSize.width.toFloat()
        val h = gridSize.height.toFloat()
        val hit = hitTestDot(pos, w, h) ?: return
        if (hit !in selectedPoints) {
            val mutable = selectedPoints.toMutableList()
            mutable.lastOrNull()?.let { prev ->
                maybeAddIntermediatePoint(prev, hit, mutable)
            }
            mutable.add(hit)
            selectedPoints = mutable
        }
    }

    Canvas(
        modifier = modifier
            .sizeIn(minWidth = 180.dp, minHeight = 180.dp, maxWidth = 260.dp, maxHeight = 260.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(8.dp)
            .semantics { contentDescription = v117.patternGridAccessibility }
            .testTag("pattern_lock_grid")
            .onSizeChanged { gridSize = it }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        onPatternStart()
                        selectedPoints = emptyList()
                        currentPointer = offset
                        registerHit(offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentPointer = change.position
                        registerHit(change.position)
                    },
                    onDragEnd = {
                        currentPointer = null
                        val normalized = SecurityCryptoManager.normalizePattern(selectedPoints)
                        if (normalized.isNotEmpty()) {
                            onPatternComplete(normalized)
                        }
                        selectedPoints = emptyList()
                    },
                    onDragCancel = {
                        currentPointer = null
                        selectedPoints = emptyList()
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        onPatternStart()
                        val hit = hitTestDot(offset, gridSize.width.toFloat(), gridSize.height.toFloat())
                        if (hit != null) {
                            val updated = if (hit in selectedPoints) {
                                selectedPoints
                            } else {
                                selectedPoints + hit
                            }
                            selectedPoints = updated
                            if (updated.size >= 4) {
                                onPatternComplete(SecurityCryptoManager.normalizePattern(updated))
                                selectedPoints = emptyList()
                            }
                        }
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cellMin = minOf(w, h) / 3f
        val outerRadius = cellMin * 0.28f
        val innerRadius = cellMin * 0.10f

        if (selectedPoints.isNotEmpty()) {
            val path = Path()
            selectedPoints.forEachIndexed { idx, pointIdx ->
                val center = dotCenter(pointIdx, w, h)
                if (idx == 0) path.moveTo(center.x, center.y) else path.lineTo(center.x, center.y)
            }
            currentPointer?.let { ptr ->
                path.lineTo(ptr.x, ptr.y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        for (idx in 0..8) {
            val center = dotCenter(idx, w, h)
            val isSelected = idx in selectedPoints
            val ringColor = if (isSelected) activeColor else idleRingColor
            val dotColor = if (isSelected) activeColor else idleDotColor

            drawCircle(
                color = ringColor.copy(alpha = if (isSelected) 0.22f else 0.12f),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = ringColor,
                radius = outerRadius,
                center = center,
                style = Stroke(width = if (isSelected) 3.5f else 1.8f)
            )
            drawCircle(
                color = dotColor,
                radius = if (isSelected) innerRadius * 1.35f else innerRadius,
                center = center
            )
        }
    }
}
