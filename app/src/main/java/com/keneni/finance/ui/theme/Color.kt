package com.keneni.finance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Dark theme obsidian fintech palette
val ObsidianBackground = Color(0xFF0A0F14)
val ObsidianSurface = Color(0xFF111821)
val ObsidianSurfaceElevated = Color(0xFF18222F)
val ObsidianSurfaceHighest = Color(0xFF212E3E)
val ObsidianBorder = Color(0xFF243242)
val ObsidianOnBackground = Color(0xFFF1F5F9)
val ObsidianOnSurfaceVariant = Color(0xFF94A3B8)

val AccentTealDark = Color(0xFF2DD4BF)
val AccentTealContainerDark = Color(0xFF0D3B38)
val AccentOnTealDark = Color(0xFF042F2E)
val AccentSecondaryDark = Color(0xFF38BDF8)
val AccentSecondaryContainerDark = Color(0xFF0C2D48)

// Light theme alabaster palette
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
val IncomeGreenDark = Color(0xFF22C55E)
val IncomeGreenContainerDark = Color(0xFF0F2E1E)
val ExpenseRedDark = Color(0xFFF43F5E)
val ExpenseRedContainerDark = Color(0xFF35141E)
val WarningAmberDark = Color(0xFFF59E0B)
val WarningAmberContainerDark = Color(0xFF34240B)

val IncomeGreenLight = Color(0xFF16A34A)
val IncomeGreenContainerLight = Color(0xFFDCFCE7)
val ExpenseRedLight = Color(0xFFDC2626)
val ExpenseRedContainerLight = Color(0xFFFEE2E2)
val WarningAmberLight = Color(0xFFD97706)
val WarningAmberContainerLight = Color(0xFFFEF3C7)

@Immutable
data class FinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardBorder: Color,
    val chartGrid: Color,
    val heroTextPrimary: Color,
    val heroTextSecondary: Color
)

val DarkFinanceColors = FinanceColors(
    income = IncomeGreenDark,
    incomeContainer = IncomeGreenContainerDark,
    expense = ExpenseRedDark,
    expenseContainer = ExpenseRedContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    cardBorder = ObsidianBorder,
    chartGrid = Color(0xFF1E293B),
    heroTextPrimary = Color(0xFFF8FAFC),
    heroTextSecondary = Color(0xFFCBD5E1)
)

val LightFinanceColors = FinanceColors(
    income = IncomeGreenLight,
    incomeContainer = IncomeGreenContainerLight,
    expense = ExpenseRedLight,
    expenseContainer = ExpenseRedContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    cardBorder = AlabasterBorder,
    chartGrid = Color(0xFFE2E8F0),
    heroTextPrimary = Color(0xFFF8FAFC),
    heroTextSecondary = Color(0xFFCBD5E1)
)

val LocalFinanceColors = staticCompositionLocalOf { DarkFinanceColors }
