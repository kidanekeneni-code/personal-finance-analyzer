package com.keneni.finance.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * RichPath Design System Tokens:
 * Spacing scale, corner radii, component dimensions, category palette, and motion rules.
 */
@Immutable
data class RichPathSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val bottomFabClearance: Dp = 96.dp
)

@Immutable
data class RichPathRadii(
    val chip: Dp = 12.dp,
    val input: Dp = 14.dp,
    val button: Dp = 14.dp,
    val microCard: Dp = 16.dp,
    val card: Dp = 20.dp,
    val hero: Dp = 24.dp,
    val sheet: Dp = 28.dp
)

@Immutable
data class RichPathSizing(
    val minTouchTarget: Dp = 48.dp,
    val buttonHeight: Dp = 50.dp,
    val cardBorderWidth: Dp = 1.dp,
    val iconSmall: Dp = 18.dp,
    val iconMedium: Dp = 22.dp,
    val iconBadge: Dp = 44.dp
)

@Immutable
data class RichPathMotion(
    val reducedMotion: Boolean = false,
    val fadeDurationMs: Int = 180
)

@Immutable
data class RichPathTokens(
    val spacing: RichPathSpacing = RichPathSpacing(),
    val radii: RichPathRadii = RichPathRadii(),
    val sizing: RichPathSizing = RichPathSizing(),
    val motion: RichPathMotion = RichPathMotion()
)

val LocalRichPathTokens = staticCompositionLocalOf { RichPathTokens() }

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}
