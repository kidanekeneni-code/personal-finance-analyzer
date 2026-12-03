package com.keneni.finance.ui.util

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

object FinanceFormatters {
    private val decimalSymbols = DecimalFormatSymbols(Locale.US)
    private val standardDecimal = DecimalFormat("#,##0.00", decimalSymbols)
    private val wholeDecimal = DecimalFormat("#,##0", decimalSymbols)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val shortMonthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
    private val mediumDateFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM dd", Locale.US)

    fun formatMoney(amount: Double, currencyCode: String, showSign: Boolean = false): String {
        val symbol = SupportedCurrencies.symbolFor(currencyCode)
        val absFormatted = standardDecimal.format(abs(amount))
        val prefix = when {
            amount < 0 -> "-"
            showSign && amount > 0 -> "+"
            else -> ""
        }
        return if (symbol.length > 1) {
            "$prefix$symbol $absFormatted"
        } else {
            "$prefix$symbol$absFormatted"
        }
    }

    fun formatCompactMoney(amount: Double, currencyCode: String): String {
        val symbol = SupportedCurrencies.symbolFor(currencyCode)
        val absValue = abs(amount)
        val formatted = when {
            absValue >= 1_000_000 -> String.format(Locale.US, "%.1fM", absValue / 1_000_000)
            absValue >= 1_000 -> String.format(Locale.US, "%.1fK", absValue / 1_000)
            else -> wholeDecimal.format(absValue)
        }
        val sign = if (amount < 0) "-" else ""
        return if (symbol.length > 1) "$sign$symbol $formatted" else "$sign$symbol$formatted"
    }

    fun formatCompactAxis(amount: Double): String {
        val absValue = abs(amount)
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

    fun formatRelativeDateHeader(epochMillis: Long): String {
        val date = toLocalDate(epochMillis)
        val today = LocalDate.now()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.format(shortDateFormatter)
        }
    }

    fun toLocalDate(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

    fun toYearMonth(epochMillis: Long): YearMonth = YearMonth.from(toLocalDate(epochMillis))

    fun localDateToEpochMillis(date: LocalDate): Long =
        date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun calculatePercentDelta(current: Double, previous: Double): Double? {
        if (previous <= 0.0) return null
        return ((current - previous) / previous) * 100.0
    }
}
