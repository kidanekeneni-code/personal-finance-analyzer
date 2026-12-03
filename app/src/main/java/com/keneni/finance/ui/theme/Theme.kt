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
    primary = RichPathOrangePrimary,
    onPrimary = RichPathOnOrange,
    primaryContainer = RichPathOrangeContainerDark,
    onPrimaryContainer = RichPathOrangeSecondary,
    secondary = RichPathOrangeSecondary,
    onSecondary = RichPathOnOrange,
    secondaryContainer = RichPathOrangeContainerDark,
    onSecondaryContainer = RichPathOrangeSecondary,
    background = RichPathBackground,
    onBackground = RichPathTextPrimary,
    surface = RichPathSurface,
    onSurface = RichPathTextPrimary,
    surfaceVariant = RichPathCardElevated,
    onSurfaceVariant = RichPathTextSecondary,
    surfaceContainerLowest = RichPathBackground,
    surfaceContainerLow = RichPathSurface,
    surfaceContainer = RichPathCardPrimary,
    surfaceContainerHigh = RichPathCardElevated,
    surfaceContainerHighest = RichPathCardHighest,
    outline = RichPathBorder,
    outlineVariant = Color(0xFF1C1C1F),
    error = ExpenseRedDark,
    onError = Color(0xFFFFFFFF),
    errorContainer = ExpenseRedContainerDark,
    onErrorContainer = ExpenseRedDark
)

private val LightColorScheme = lightColorScheme(
    primary = AccentTealLight,
    onPrimary = AccentOnTealLight,
    primaryContainer = AccentTealContainerLight,
    onPrimaryContainer = Color(0xFF0F766E),
    secondary = AccentSecondaryLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = AccentSecondaryContainerLight,
    onSecondaryContainer = AccentSecondaryLight,
    background = AlabasterBackground,
    onBackground = AlabasterOnBackground,
    surface = AlabasterSurface,
    onSurface = AlabasterOnBackground,
    surfaceVariant = AlabasterSurfaceElevated,
    onSurfaceVariant = AlabasterOnSurfaceVariant,
    surfaceContainerLowest = AlabasterBackground,
    surfaceContainerLow = AlabasterSurface,
    surfaceContainer = AlabasterSurfaceElevated,
    surfaceContainerHigh = AlabasterSurfaceHighest,
    outline = AlabasterBorder,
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
    darkTheme: Boolean = true,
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
