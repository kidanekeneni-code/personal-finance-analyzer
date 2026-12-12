package com.keneni.finance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Payno App Design Palette & Compatibility Aliases
val PaynoNavyPrimary = Color(0xFF1B2A4A)
val PaynoNavyDarkBackground = Color(0xFF0B132B)
val PaynoNavySurface = Color(0xFF131D38)
val PaynoCardDark = Color(0xFF1E293B)
val PaynoCardElevatedDark = Color(0xFF27354F)
val PaynoBorderDark = Color(0xFF334155)

val PaynoLightBackground = Color(0xFFF4F7FA)
val PaynoLightSurface = Color(0xFFFFFFFF)
val PaynoLightCardElevated = Color(0xFFEEF3F8)
val PaynoLightBorder = Color(0xFFDCE4EE)

val PaynoAccentBlue = Color(0xFF2563EB)
val PaynoAccentBlueContainer = Color(0xFFDBEAFE)

// Compatibility Aliases for RichPath references across codebase
val RichPathBackground = PaynoNavyDarkBackground
val RichPathSurface = PaynoNavySurface
val RichPathCardPrimary = PaynoCardDark
val RichPathCardElevated = PaynoCardElevatedDark
val RichPathCardHighest = Color(0xFF334155)
val RichPathBorder = PaynoBorderDark
val RichPathTextPrimary = Color(0xFFF8FAFC)
val RichPathTextSecondary = Color(0xFF94A3B8)

val RichPathOrangePrimary = PaynoAccentBlue
val RichPathOrangeSecondary = PaynoAccentBlue
val RichPathOrangeContainerDark = Color(0xFF1E3A8A)
val RichPathOnOrange = Color(0xFFFFFFFF)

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

val IncomeGreenDark = Color(0xFF4ADE80)
val IncomeGreenContainerDark = Color(0xFF064E3B)
val ExpenseRedDark = Color(0xFFF87171)
val ExpenseRedContainerDark = Color(0xFF7F1D1D)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberContainerDark = Color(0xFF78350F)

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
    neonBorder = PaynoAccentBlue.copy(alpha = 0.4f),
    neonGlow = PaynoAccentBlue.copy(alpha = 0.15f),
    secondaryOrange = PaynoAccentBlue,
    chartGrid = Color(0xFF1E293B),
    heroTextPrimary = Color(0xFFF8FAFC),
    heroTextSecondary = Color(0xFF94A3B8)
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
