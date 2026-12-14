package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType

data class CategorizedSmsMovement(
    val categoryName: String,
    val type: TransactionType,
    val displayReason: String,
    val iconKey: String = "other_expense",
    val colorHex: Long = 0xFF64748B,
    val confidence: String = TransactionEntity.REASON_CONFIDENCE_HIGH,
    val counterpartyBank: String? = null
)

/**
 * Pure Kotlin reason-category classifier for SMS movements.
 * Delegates to [ReasonCategoryClassifier] so SMS imports, manual entries, Statistics,
 * Activity, and Trending all share the exact same prefix-free reason taxonomy.
 */
object SmsCategorizer {

    fun categorize(movement: ParsedSmsMovement): CategorizedSmsMovement {
        val type = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
        val cleanReason = ReasonCategoryClassifier.sanitizeReasonInput(movement.reason)
        val cleanPreview = ReasonCategoryClassifier.stripLeadingGreetings(movement.bodyPreview)
        val result = ReasonCategoryClassifier.classify(
            reason = cleanReason,
            type = type,
            fallbackCategoryName = null,
            bodyPreview = cleanPreview,
            source = TransactionSource.SMS
        )
        val safeCategoryName = if (ReasonCategoryClassifier.isGreetingCategoryOrReason(result.name)) {
            ReasonCategoryClassifier.CATEGORY_NOT_FOUND
        } else {
            result.name
        }
        val displayReason = when {
            !result.personName.isNullOrBlank() -> result.personName
            safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) -> ""
            cleanReason.isBlank() -> safeCategoryName
            cleanReason.startsWith("Paid for ", ignoreCase = true) ||
                cleanReason.startsWith("Transfer to ", ignoreCase = true) ||
                cleanReason.startsWith("Transferred to ", ignoreCase = true) ||
                cleanReason.startsWith("Received from ", ignoreCase = true) ||
                cleanReason.startsWith("Payment to ", ignoreCase = true) -> safeCategoryName
            else -> cleanReason
        }
        val confidence = when {
            safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ->
                TransactionEntity.REASON_CONFIDENCE_NONE
            movement.reasonConfidence == TransactionEntity.REASON_CONFIDENCE_LOW ->
                TransactionEntity.REASON_CONFIDENCE_LOW
            safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_TRANSFER_GENERIC, ignoreCase = true) ||
                safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_RECEIVED_GENERIC, ignoreCase = true) ||
                safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_OTHER_EXPENSE, ignoreCase = true) ||
                safeCategoryName.equals(ReasonCategoryClassifier.CATEGORY_OTHER_INCOME, ignoreCase = true) ->
                TransactionEntity.REASON_CONFIDENCE_LOW
            else -> movement.reasonConfidence
        }
        return CategorizedSmsMovement(
            categoryName = safeCategoryName,
            type = type,
            displayReason = displayReason,
            iconKey = result.iconKey,
            colorHex = result.colorHex,
            confidence = confidence,
            counterpartyBank = movement.counterpartyBank ?: result.counterpartyBank
        )
    }
}
