package com.keneni.finance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Payno App Design Palette & Compatibility Aliases
val PaynoNavyPrimary = Color(0xFF1B2A4A)
// Dark mode: rich coal/charcoal monochrome (zero blue/navy, not flat pure black)
val PaynoDarkBackground = Color(0xFF121214)
val PaynoDarkSurface = Color(0xFF151518)
val PaynoNavyDarkBackground = PaynoDarkBackground
val PaynoNavySurface = PaynoDarkSurface
val PaynoCardDark = Color(0xFF1B1B1E)
val PaynoCardElevatedDark = Color(0xFF202024)
val PaynoBorderDark = Color(0xFF2C2C30)

val PaynoLightBackground = Color(0xFFF4F7FA)
val PaynoLightSurface = Color(0xFFFFFFFF)
val PaynoLightCardElevated = Color(0xFFEEF3F8)
val PaynoLightBorder = Color(0xFFDCE4EE)

val PaynoAccentBlue = Color(0xFF2563EB)
val PaynoAccentBlueContainer = Color(0xFFDBEAFE)

// Monochrome white/grey shades for charts in dark mode
val DarkChartMonochromeShades = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFD4D4D4),
    Color(0xFFA3A3A3),
    Color(0xFF737373),
    Color(0xFF525252),
    Color(0xFF3A3A3A)
)

// Compatibility Aliases for RichPath references across codebase (coal charcoal monochrome dark)
val RichPathBackground = PaynoDarkBackground
val RichPathSurface = PaynoDarkSurface
val RichPathCardPrimary = PaynoCardDark
val RichPathCardElevated = PaynoCardElevatedDark
val RichPathCardHighest = Color(0xFF2E2E32)
val RichPathBorder = PaynoBorderDark
val RichPathTextPrimary = Color(0xFFFFFFFF)
val RichPathTextSecondary = Color(0xFFA3A3A3)

val RichPathOrangePrimary = Color(0xFFFFFFFF)
val RichPathOrangeSecondary = Color(0xFFA3A3A3)
val RichPathOrangeContainerDark = Color(0xFF26262A)
val RichPathOnOrange = Color(0xFF121214)

val AlabasterBackground = PaynoLightBackground
val AlabasterSurface = PaynoLightSurface
val AlabasterSurfaceElevated = PaynoLightCardElevated
val AlabasterSurfaceHighest = Color(0xFFE2E8F0)
val AlabasterBorder = PaynoLightBorder
val AlabasterOnBackground = PaynoNavyPrimary
val AlabasterOnSurfaceVariant = Color(0xFF475569)

val AccentTealLight = PaynoAccentBlue
val AccentTealContainerLight = PaynoAccentBlueContainer
val AccentOnTealLight = Color(0xFFFFFFFF)
val AccentSecondaryLight = PaynoAccentBlue
val AccentSecondaryContainerLight = PaynoAccentBlueContainer

// Semantic income (green) and expense (red) in dark mode on coal/charcoal surfaces
val IncomeGreenDark = Color(0xFF4ADE80)
val IncomeGreenContainerDark = Color(0xFF143322)
val ExpenseRedDark = Color(0xFFF87171)
val ExpenseRedContainerDark = Color(0xFF3B1A1A)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberContainerDark = Color(0xFF3A2810)

val IncomeGreenLight = Color(0xFF16A34A)
val IncomeGreenContainerLight = Color(0xFFDCFCE7)
val ExpenseRedLight = Color(0xFFDC2626)
val ExpenseRedContainerLight = Color(0xFFFEE2E2)
val WarningAmberLight = Color(0xFFD97706)
val WarningAmberContainerLight = Color(0xFFFEF3C7)

@Immutable
data class FinanceColors(
    val isDark: Boolean,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val cardBorder: Color,
    val neonBorder: Color,
    val neonGlow: Color,
    val secondaryOrange: Color,
    val chartGrid: Color,
    val heroTextPrimary: Color,
    val heroTextSecondary: Color
)

val DarkFinanceColors = FinanceColors(
    isDark = true,
    income = IncomeGreenDark,
    incomeContainer = IncomeGreenContainerDark,
    expense = ExpenseRedDark,
    expenseContainer = ExpenseRedContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    cardSurface = PaynoCardDark,
    cardSurfaceElevated = PaynoCardElevatedDark,
    cardBorder = PaynoBorderDark,
    neonBorder = Color(0xFFFFFFFF).copy(alpha = 0.14f),
    neonGlow = Color(0xFFFFFFFF).copy(alpha = 0.06f),
    secondaryOrange = Color(0xFFD4D4D4),
    chartGrid = Color(0xFF2A2A2E),
    heroTextPrimary = Color(0xFFFFFFFF),
    heroTextSecondary = Color(0xFFA3A3A3)
)

val LightFinanceColors = FinanceColors(
    isDark = false,
    income = IncomeGreenLight,
    incomeContainer = IncomeGreenContainerLight,
    expense = ExpenseRedLight,
    expenseContainer = ExpenseRedContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    cardSurface = PaynoLightSurface,
    cardSurfaceElevated = PaynoLightCardElevated,
    cardBorder = PaynoLightBorder,
    neonBorder = PaynoLightBorder,
    neonGlow = PaynoAccentBlue.copy(alpha = 0.08f),
    secondaryOrange = PaynoAccentBlue,
    chartGrid = Color(0xFFE2E8F0),
    heroTextPrimary = PaynoNavyPrimary,
    heroTextSecondary = Color(0xFF475569)
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }
