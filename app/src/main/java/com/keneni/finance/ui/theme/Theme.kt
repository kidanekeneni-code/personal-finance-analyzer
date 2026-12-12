package com.keneni.finance.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF121214),
    primaryContainer = Color(0xFF26262A),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFD4D4D4),
    onSecondary = Color(0xFF121214),
    secondaryContainer = Color(0xFF26262A),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = PaynoDarkBackground,
    onBackground = Color(0xFFFFFFFF),
    surface = PaynoDarkSurface,
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = PaynoCardDark,
    onSurfaceVariant = Color(0xFFA3A3A3),
    surfaceContainerLowest = PaynoDarkBackground,
    surfaceContainerLow = PaynoDarkSurface,
    surfaceContainer = PaynoCardDark,
    surfaceContainerHigh = PaynoCardElevatedDark,
    surfaceContainerHighest = Color(0xFF2E2E32),
    outline = PaynoBorderDark,
    outlineVariant = Color(0xFF28282C),
    error = ExpenseRedDark,
    onError = Color(0xFF121214),
    errorContainer = ExpenseRedContainerDark,
    onErrorContainer = ExpenseRedDark
)

private val LightColorScheme = lightColorScheme(
    primary = PaynoNavyPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = PaynoAccentBlueContainer,
    onPrimaryContainer = PaynoNavyPrimary,
    secondary = PaynoAccentBlue,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = PaynoAccentBlueContainer,
    onSecondaryContainer = PaynoNavyPrimary,
    background = PaynoLightBackground,
    onBackground = PaynoNavyPrimary,
    surface = PaynoLightSurface,
    onSurface = PaynoNavyPrimary,
    surfaceVariant = PaynoLightCardElevated,
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = PaynoLightBackground,
    surfaceContainerLow = PaynoLightSurface,
    surfaceContainer = PaynoLightCardElevated,
    surfaceContainerHigh = PaynoLightSurface,
    surfaceContainerHighest = Color(0xFFCBD5E1),
    outline = PaynoLightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = ExpenseRedLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = ExpenseRedContainerLight,
    onErrorContainer = ExpenseRedLight
)

val FinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun PersonalFinanceTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financeColors = if (darkTheme) DarkFinanceColors else LightFinanceColors
    val reducedMotion = rememberReducedMotion()
    val tokens = RichPathTokens(
        motion = RichPathMotion(
            reducedMotion = reducedMotion,
            fadeDurationMs = if (reducedMotion) 0 else 180
        )
    )

    CompositionLocalProvider(
        LocalFinanceColors provides financeColors,
        LocalRichPathTokens provides tokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FinanceTypography,
            shapes = FinanceShapes,
            content = content
        )
    }
}
