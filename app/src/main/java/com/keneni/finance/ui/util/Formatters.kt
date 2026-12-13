package com.keneni.finance.ui.util

import androidx.compose.runtime.staticCompositionLocalOf
import com.keneni.finance.data.preferences.SupportedCurrencies
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

val LocalHideAmounts = staticCompositionLocalOf { false }

object FinanceFormatters {
    private val decimalSymbols = DecimalFormatSymbols(Locale.US)
    private val standardDecimal = DecimalFormat("#,##0.00", decimalSymbols)
    private val wholeDecimal = DecimalFormat("#,##0", decimalSymbols)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val shortMonthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
    private val mediumDateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM dd", Locale.US)
    private val shortDateOnlyFormatter = DateTimeFormatter.ofPattern("MMM dd", Locale.US)

    fun maskedMoney(currencyCode: String): String {
        val symbol = SupportedCurrencies.symbolFor(currencyCode)
        return "•••• $symbol"
    }

    fun formatMoney(amount: Double, currencyCode: String, showSign: Boolean = false, hideAmounts: Boolean = false): String {
        if (hideAmounts) return maskedMoney(currencyCode)
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val symbol = SupportedCurrencies.symbolFor(currencyCode)
        val absFormatted = standardDecimal.format(abs(safeAmount))
        val prefix = when {
            safeAmount < 0 -> "-"
            showSign && safeAmount > 0 -> "+"
            else -> ""
        }
        return if (symbol.length > 1) {
            "$prefix$symbol $absFormatted"
        } else {
            "$prefix$symbol$absFormatted"
        }
    }

    fun formatSignedMoney(
        amount: Double,
        currencyCode: String,
        isPositive: Boolean,
        hideAmounts: Boolean = false
    ): String {
        if (hideAmounts) return maskedMoney(currencyCode)
        val safeAbs = abs(if (amount.isFinite()) amount else 0.0)
        val prefix = if (isPositive) "+" else "-"
        return "$prefix${formatMoney(safeAbs, currencyCode, showSign = false, hideAmounts = false)}"
    }

    fun formatCompactMoney(amount: Double, currencyCode: String, hideAmounts: Boolean = false): String {
        if (hideAmounts) return maskedMoney(currencyCode)
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val symbol = SupportedCurrencies.symbolFor(currencyCode)
        val absValue = abs(safeAmount)
        val formatted = when {
            absValue >= 1_000_000 -> String.format(Locale.US, "%.1fM", absValue / 1_000_000)
            absValue >= 1_000 -> String.format(Locale.US, "%.1fK", absValue / 1_000)
            else -> wholeDecimal.format(absValue)
        }
        val sign = if (safeAmount < 0) "-" else ""
        return if (symbol.length > 1) "$sign$symbol $formatted" else "$sign$symbol$formatted"
    }

    fun formatCompactAxis(amount: Double, hideAmounts: Boolean = false): String {
        if (hideAmounts) return "••••"
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val absValue = abs(safeAmount)
        return when {
            absValue >= 1_000_000 -> String.format(Locale.US, "%.1fM", absValue / 1_000_000)
            absValue >= 1_000 -> String.format(Locale.US, "%.1fK", absValue / 1_000)
            else -> wholeDecimal.format(absValue)
        }
    }

    fun formatYearMonth(yearMonth: YearMonth): String = yearMonth.format(monthYearFormatter)

    fun formatShortMonth(yearMonth: YearMonth): String = yearMonth.format(shortMonthFormatter)

    fun formatDate(epochMillis: Long): String {
        val date = toLocalDate(epochMillis)
        return date.format(mediumDateFormatter)
    }

    fun formatShortDate(date: LocalDate): String = date.format(shortDateOnlyFormatter)

    fun formatRelativeDateHeader(epochMillis: Long): String {
        val date = toLocalDate(epochMillis)
        val today = LocalDate.now()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.format(shortDateFormatter)
        }
    }

    fun toLocalDate(epochMillis: Long): LocalDate = runCatching {
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }.getOrDefault(LocalDate.now())

    fun toYearMonth(epochMillis: Long): YearMonth = YearMonth.from(toLocalDate(epochMillis))

    fun localDateToEpochMillis(date: LocalDate): Long =
        date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun calculatePercentDelta(current: Double, previous: Double): Double? {
        if (previous <= 0.0) return null
        return ((current - previous) / previous) * 100.0
    }
}
