package com.keneni.finance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// RichPath Futuristic Dark Finance Palette
val RichPathBackground = Color(0xFF000000)
val RichPathSurface = Color(0xFF080808)
val RichPathCardPrimary = Color(0xFF141414)
val RichPathCardElevated = Color(0xFF171717)
val RichPathCardHighest = Color(0xFF202022)
val RichPathBorder = Color(0xFF262629)
val RichPathTextPrimary = Color(0xFFF2F2F2)
val RichPathTextSecondary = Color(0xFF8E8E93)

val RichPathOrangePrimary = Color(0xFFFF6B00)
val RichPathOrangeSecondary = Color(0xFFFF922E)
val RichPathOrangeContainerDark = Color(0xFF2B1404)
val RichPathOnOrange = Color(0xFF080808)

// Light Theme Palette (preserved for Light Mode option)
val AlabasterBackground = Color(0xFFF4F7FA)
val AlabasterSurface = Color(0xFFFFFFFF)
val AlabasterSurfaceElevated = Color(0xFFEEF3F8)
val AlabasterSurfaceHighest = Color(0xFFE2E9F0)
val AlabasterBorder = Color(0xFFDCE4EE)
val AlabasterOnBackground = Color(0xFF0F172A)
val AlabasterOnSurfaceVariant = Color(0xFF475569)

val AccentTealLight = Color(0xFF0D9488)
val AccentTealContainerLight = Color(0xFFCCFBF1)
val AccentOnTealLight = Color(0xFFFFFFFF)
val AccentSecondaryLight = Color(0xFF0284C7)
val AccentSecondaryContainerLight = Color(0xFFE0F2FE)

// Semantic Finance Colors (Green = Income, Red = Expense, Amber = Warning)
val IncomeGreenDark = Color(0xFF55D69A)
val IncomeGreenContainerDark = Color(0xFF0C261A)
val ExpenseRedDark = Color(0xFFFF4D5E)
val ExpenseRedContainerDark = Color(0xFF2E0E13)
val WarningAmberDark = Color(0xFFFF922E)
val WarningAmberContainerDark = Color(0xFF2B1805)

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
    cardSurface = RichPathCardPrimary,
    cardSurfaceElevated = RichPathCardElevated,
    cardBorder = RichPathBorder,
    neonBorder = RichPathOrangePrimary.copy(alpha = 0.34f),
    neonGlow = RichPathOrangePrimary.copy(alpha = 0.16f),
    secondaryOrange = RichPathOrangeSecondary,
    chartGrid = Color(0xFF232327),
    heroTextPrimary = RichPathTextPrimary,
    heroTextSecondary = RichPathTextSecondary
)

val LightFinanceColors = FinanceColors(
    isDark = false,
    income = IncomeGreenLight,
    incomeContainer = IncomeGreenContainerLight,
    expense = ExpenseRedLight,
    expenseContainer = ExpenseRedContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    cardSurface = AlabasterSurface,
    cardSurfaceElevated = AlabasterSurfaceElevated,
    cardBorder = AlabasterBorder,
    neonBorder = AlabasterBorder,
    neonGlow = AccentTealLight.copy(alpha = 0.08f),
    secondaryOrange = AccentSecondaryLight,
    chartGrid = Color(0xFFE2E8F0),
    heroTextPrimary = Color(0xFFF8FAFC),
    heroTextSecondary = Color(0xFFCBD5E1)
)

val LocalFinanceColors = staticCompositionLocalOf { DarkFinanceColors }
