package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TrendDirection {
    UP,
    DOWN,
    NONE
}

data class TrendingExpenditureItem(
    val label: String,
    val amount: Double,
    val shareFraction: Float,
    val sharePercent: Int,
    val transactionCount: Int,
    val trendDirection: TrendDirection = TrendDirection.NONE,
    val previousMonthAmount: Double? = null,
    val categoryId: Long? = null,
    val categoryIconKey: String? = null,
    val categoryColorHex: Long? = null,
    val providerSender: SmsBankSender? = null,
    val isFromReason: Boolean = false
)

data class TrendingExpenditureSummary(
    val referenceMonth: YearMonth = YearMonth.now(),
    val totalExpenditure: Double = 0.0,
    val greatestItem: TrendingExpenditureItem? = null,
    val topItems: List<TrendingExpenditureItem> = emptyList(),
    val hasPreviousMonthData: Boolean = false
) {
    val isEmpty: Boolean get() = topItems.isEmpty() || totalExpenditure <= 0.0
}

/**
 * Pure expenditure aggregation for Home "Trending transactions".
 *
 * Combines real approved expense transactions and outgoing SMS-detected movements
 * (deduplicated against already-approved SMS expenses), grouped by reason text
 * when available or category/provider fallback otherwise.
 *
 * Period logic:
 * - Current period: [referenceMonth] (matching Dashboard and Statistics "Month").
 * - Comparison period: [referenceMonth].minusMonths(1).
 * - Trend arrow is UP/DOWN only when previous-month spending exists for that reason/category;
 *   otherwise [TrendDirection.NONE] so no misleading arrow is shown.
 */
object TrendingExpenditureAggregator {

    private const val DEDUPE_TIME_WINDOW_MILLIS = 120_000L
    private const val DEDUPE_AMOUNT_EPSILON = 0.01
    private const val TREND_EQUAL_EPSILON = 0.01

    private data class ExpenditureRecord(
        val label: String,
        val groupKey: String,
        val amount: Double,
        val dateEpochMillis: Long,
        val categoryId: Long?,
        val categoryIconKey: String?,
        val categoryColorHex: Long?,
        val providerSender: SmsBankSender?,
        val isFromReason: Boolean
    )

    fun aggregate(
        transactions: List<TransactionWithCategory>,
        smsMovements: List<AccountMovement> = emptyList(),
        referenceMonth: YearMonth = YearMonth.now(),
        topLimit: Int = 3
    ): TrendingExpenditureSummary {
        val approvedExpenses = transactions.filter { item ->
            val tx = item.transaction
            tx.isApproved && tx.type == TransactionType.EXPENSE && tx.amount > 0.0
        }

        val approvedSmsExpenses = approvedExpenses.filter {
            it.transaction.source == TransactionSource.SMS
        }

        val txRecords = approvedExpenses.map { item ->
            val tx = item.transaction
            val resolved = ReasonCategoryClassifier.resolveForTransaction(item)
            ExpenditureRecord(
                label = resolved.name,
                groupKey = normalizeKey(resolved.name),
                amount = tx.amount,
                dateEpochMillis = tx.dateEpochMillis,
                categoryId = item.category?.id ?: tx.categoryId.takeIf { it > 0L },
                categoryIconKey = resolved.iconKey,
                categoryColorHex = resolved.colorHex,
                providerSender = inferProviderSender(tx.paymentMethod, tx.source),
                isFromReason = true
            )
        }

        val smsRecords = smsMovements
            .filter { !it.isIncoming && it.amount > 0.0 }
            .filterNot { movement ->
                approvedSmsExpenses.any { approved ->
                    abs(approved.transaction.amount - movement.amount) <= DEDUPE_AMOUNT_EPSILON &&
                        abs(approved.transaction.dateEpochMillis - movement.dateEpochMillis) <= DEDUPE_TIME_WINDOW_MILLIS
                }
            }
            .map { movement ->
                val resolved = ReasonCategoryClassifier.classify(
                    reason = movement.reason,
                    type = TransactionType.EXPENSE,
                    fallbackCategoryName = null,
                    source = TransactionSource.SMS
                )
                ExpenditureRecord(
                    label = resolved.name,
                    groupKey = normalizeKey(resolved.name),
                    amount = movement.amount,
                    dateEpochMillis = movement.dateEpochMillis,
                    categoryId = null,
                    categoryIconKey = resolved.iconKey,
                    categoryColorHex = resolved.colorHex,
                    providerSender = movement.sender,
                    isFromReason = true
                )
            }

        val allRecords = txRecords + smsRecords
        val currentMonthRecords = allRecords.filter {
            FinanceFormatters.toYearMonth(it.dateEpochMillis) == referenceMonth
        }

        val previousMonth = referenceMonth.minusMonths(1)
        val previousMonthRecords = allRecords.filter {
            FinanceFormatters.toYearMonth(it.dateEpochMillis) == previousMonth
        }

        val hasPrevData = previousMonthRecords.isNotEmpty()
        val totalCurrent = currentMonthRecords.sumOf { it.amount }
        if (currentMonthRecords.isEmpty() || totalCurrent <= 0.0) {
            return TrendingExpenditureSummary(
                referenceMonth = referenceMonth,
                totalExpenditure = 0.0,
                greatestItem = null,
                topItems = emptyList(),
                hasPreviousMonthData = hasPrevData
            )
        }

        val previousByGroup: Map<String, Double> = previousMonthRecords
            .groupBy { it.groupKey }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val ranked = currentMonthRecords
            .groupBy { it.groupKey }
            .values
            .map { group ->
                val sumAmount = group.sumOf { it.amount }
                val shareFraction = (sumAmount / totalCurrent).toFloat().coerceIn(0f, 1f)
                val sharePercent = ((sumAmount / totalCurrent) * 100.0).roundToInt().coerceIn(0, 100)
                val representative = group.maxByOrNull { it.amount } ?: group.first()
                val dominantCategoryRecord = group
                    .filter { it.categoryId != null }
                    .groupBy { it.categoryId }
                    .maxByOrNull { (_, catList) -> catList.sumOf { it.amount } }
                    ?.value
                    ?.firstOrNull()
                val dominantProvider = group
                    .mapNotNull { it.providerSender }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key

                val prevAmount = previousByGroup[representative.groupKey]?.takeIf { it > 0.0 }
                val trend = when {
                    prevAmount == null -> TrendDirection.NONE
                    sumAmount - prevAmount > TREND_EQUAL_EPSILON -> TrendDirection.UP
                    prevAmount - sumAmount > TREND_EQUAL_EPSILON -> TrendDirection.DOWN
                    else -> TrendDirection.NONE
                }

                TrendingExpenditureItem(
                    label = representative.label,
                    amount = sumAmount,
                    shareFraction = shareFraction,
                    sharePercent = sharePercent,
                    transactionCount = group.size,
                    trendDirection = trend,
                    previousMonthAmount = prevAmount,
                    categoryId = dominantCategoryRecord?.categoryId,
                    categoryIconKey = representative.categoryIconKey ?: dominantCategoryRecord?.categoryIconKey,
                    categoryColorHex = representative.categoryColorHex ?: dominantCategoryRecord?.categoryColorHex,
                    providerSender = dominantProvider,
                    isFromReason = true
                )
            }
            .sortedWith(
                compareByDescending<TrendingExpenditureItem> { it.amount }
                    .thenBy { it.label.lowercase(Locale.US) }
            )

        val topItems = ranked.take(topLimit.coerceAtLeast(1))
        return TrendingExpenditureSummary(
            referenceMonth = referenceMonth,
            totalExpenditure = totalCurrent,
            greatestItem = topItems.firstOrNull(),
            topItems = topItems,
            hasPreviousMonthData = hasPrevData
        )
    }

    private fun sanitizeReason(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("not found", ignoreCase = true)) return null
        return trimmed
    }

    private fun normalizeKey(label: String): String =
        label.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)

    private fun inferProviderSender(
        paymentMethod: String,
        source: TransactionSource
    ): SmsBankSender? {
        if (source != TransactionSource.SMS && paymentMethod.equals("Cash", ignoreCase = true)) {
            return null
        }
        val lower = paymentMethod.lowercase(Locale.US)
        return when {
            "telebirr" in lower -> SmsBankSender.TELEBIRR
            "cbe" in lower || "commercial bank" in lower -> SmsBankSender.CBE
            "awash" in lower -> SmsBankSender.AWASH
            "abyssinia" in lower || "boa" in lower -> SmsBankSender.BOA
            else -> null
        }
    }
}
