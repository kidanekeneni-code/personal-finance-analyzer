package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType

data class CategorizedSmsMovement(
    val categoryName: String,
    val type: TransactionType,
    val displayReason: String,
    val iconKey: String = "other_expense",
    val colorHex: Long = 0xFF64748B
)

/**
 * Pure Kotlin reason-category classifier for allowlisted SMS movements.
 * Delegates to [ReasonCategoryClassifier] so SMS imports, manual entries, Statistics,
 * Activity, and Trending all share the exact same reason-category taxonomy.
 */
object SmsCategorizer {

    fun categorize(movement: ParsedSmsMovement): CategorizedSmsMovement {
        val type = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
        val cleanReason = ReasonCategoryClassifier.sanitizeReasonInput(movement.reason)
        val result = ReasonCategoryClassifier.classify(
            reason = cleanReason,
            type = type,
            fallbackCategoryName = null,
            bodyPreview = movement.bodyPreview,
            source = TransactionSource.SMS
        )
        val displayReason = cleanReason.ifBlank {
            if (result.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)) {
                ""
            } else {
                result.name
            }
        }
        return CategorizedSmsMovement(
            categoryName = result.name,
            type = type,
            displayReason = displayReason,
            iconKey = result.iconKey,
            colorHex = result.colorHex
        )
    }
}
