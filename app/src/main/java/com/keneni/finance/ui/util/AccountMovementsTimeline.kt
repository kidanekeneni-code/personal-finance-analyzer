package com.keneni.finance.ui.util

import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import java.util.Locale
import kotlin.math.abs

enum class MovementFilterMode(val title: String) {
    MONEY_IN("Money In"),
    MONEY_OUT("Money Out"),
    ALL_MOVEMENTS("All Movements")
}

data class TimelineMovementItem(
    val id: String,
    val transaction: TransactionWithCategory?,
    val sender: SmsBankSender?,
    val isIncoming: Boolean,
    val amount: Double,
    val dateEpochMillis: Long,
    val reason: String,
    val categoryName: String,
    val runningBalanceAfter: Double? = null
)

data class AccountTimelineSummary(
    val totalIn: Double,
    val totalOut: Double,
    val inCount: Int,
    val outCount: Int,
    val allItems: List<TimelineMovementItem>
) {
    fun filtered(mode: MovementFilterMode): List<TimelineMovementItem> = when (mode) {
        MovementFilterMode.MONEY_IN -> allItems.filter { it.isIncoming }
        MovementFilterMode.MONEY_OUT -> allItems.filter { !it.isIncoming }
        MovementFilterMode.ALL_MOVEMENTS -> allItems
    }

    fun filteredTotal(mode: MovementFilterMode): Double = when (mode) {
        MovementFilterMode.MONEY_IN -> totalIn
        MovementFilterMode.MONEY_OUT -> totalOut
        MovementFilterMode.ALL_MOVEMENTS -> totalIn - totalOut
    }

    fun filteredCount(mode: MovementFilterMode): Int = when (mode) {
        MovementFilterMode.MONEY_IN -> inCount
        MovementFilterMode.MONEY_OUT -> outCount
        MovementFilterMode.ALL_MOVEMENTS -> allItems.size
    }
}

/**
 * Unified, reconciled timeline builder for Account Detail and Total Detail.
 * Combines imported SMS + manual approved transactions with any unimported inbox movements
 * (deduplicated) so Total In, Total Out, and All Movements always reconcile 100% and sort newest first.
 */
object AccountMovementsTimeline {

    private const val DEDUPE_TIME_WINDOW_MILLIS = 120_000L
    private const val DEDUPE_AMOUNT_EPSILON = 0.01
    private const val BALANCE_MATCH_WINDOW_MILLIS = 15_000L

    fun build(
        transactions: List<TransactionWithCategory>,
        smsMovements: List<AccountMovement> = emptyList(),
        balanceHistory: List<AccountBalancePoint> = emptyList(),
        senderFilter: SmsBankSender? = null
    ): AccountTimelineSummary {
        val approved = transactions.filter { it.transaction.isApproved }
        val matchingTxs = if (senderFilter != null) {
            approved.filter { item ->
                inferSender(item.transaction.paymentMethod, item.transaction.source) == senderFilter
            }
        } else {
            approved
        }

        val matchingSms = if (senderFilter != null) {
            smsMovements.filter { it.sender == senderFilter }
        } else {
            smsMovements
        }

        val txItems = matchingTxs.map { item ->
            val tx = item.transaction
            val isIncoming = tx.type == TransactionType.INCOME
            val sender = inferSender(tx.paymentMethod, tx.source)
            val cleanReason = tx.note.trim().takeIf { it.isNotEmpty() }
                ?: if (tx.source == TransactionSource.SMS) "Reason: Not found" else (item.category?.name ?: tx.title)
            val catName = item.category?.name ?: tx.title.ifBlank { if (isIncoming) "Income" else "Expense" }
            TimelineMovementItem(
                id = "tx_${tx.id}",
                transaction = item,
                sender = sender,
                isIncoming = isIncoming,
                amount = tx.amount,
                dateEpochMillis = tx.dateEpochMillis,
                reason = cleanReason,
                categoryName = catName,
                runningBalanceAfter = findRunningBalance(sender, tx.dateEpochMillis, balanceHistory)
            )
        }

        val unmatchedSmsItems = matchingSms
            .filter { it.amount > 0.0 }
            .filterNot { movement ->
                matchingTxs.any { item ->
                    val tx = item.transaction
                    val txIncoming = tx.type == TransactionType.INCOME
                    tx.source == TransactionSource.SMS &&
                        txIncoming == movement.isIncoming &&
                        abs(tx.amount - movement.amount) <= DEDUPE_AMOUNT_EPSILON &&
                        abs(tx.dateEpochMillis - movement.dateEpochMillis) <= DEDUPE_TIME_WINDOW_MILLIS
                }
            }
            .mapIndexed { idx, movement ->
                val cleanReason = movement.reason.trim().ifBlank { "Reason: Not found" }
                TimelineMovementItem(
                    id = "sms_${movement.sender.name}_${movement.dateEpochMillis}_$idx",
                    transaction = null,
                    sender = movement.sender,
                    isIncoming = movement.isIncoming,
                    amount = movement.amount,
                    dateEpochMillis = movement.dateEpochMillis,
                    reason = cleanReason,
                    categoryName = movement.sender.accountDisplayName(),
                    runningBalanceAfter = findRunningBalance(movement.sender, movement.dateEpochMillis, balanceHistory)
                )
            }

        val sortedAll = (txItems + unmatchedSmsItems).sortedWith(
            compareByDescending<TimelineMovementItem> { it.dateEpochMillis }
                .thenByDescending { it.amount }
        )

        val inItems = sortedAll.filter { it.isIncoming }
        val outItems = sortedAll.filter { !it.isIncoming }

        return AccountTimelineSummary(
            totalIn = inItems.sumOf { it.amount },
            totalOut = outItems.sumOf { it.amount },
            inCount = inItems.size,
            outCount = outItems.size,
            allItems = sortedAll
        )
    }

    private fun findRunningBalance(
        sender: SmsBankSender?,
        dateEpochMillis: Long,
        balanceHistory: List<AccountBalancePoint>
    ): Double? {
        if (balanceHistory.isEmpty()) return null
        return balanceHistory
            .filter { point ->
                (sender == null || point.sender == sender) &&
                    abs(point.dateEpochMillis - dateEpochMillis) <= BALANCE_MATCH_WINDOW_MILLIS
            }
            .minByOrNull { abs(it.dateEpochMillis - dateEpochMillis) }
            ?.balance
    }

    private fun inferSender(paymentMethod: String, source: TransactionSource): SmsBankSender? {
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
