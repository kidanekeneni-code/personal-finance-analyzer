package com.keneni.finance.ui.util

import com.keneni.finance.data.local.entity.CategoryEntity

data class TransactionValidationResult(
    val isValid: Boolean,
    val amount: Double? = null,
    val amountError: String? = null,
    val categoryError: String? = null,
    val dateError: String? = null
)

object TransactionValidator {
    fun validate(
        amountInput: String,
        selectedCategory: CategoryEntity?,
        dateEpochMillis: Long?
    ): TransactionValidationResult {
        val trimmedAmount = amountInput.trim()
        val parsedAmount = trimmedAmount.toDoubleOrNull()
        val amountError = when {
            trimmedAmount.isEmpty() -> "Amount is required"
            parsedAmount == null || !parsedAmount.isFinite() -> "Enter a valid number"
            parsedAmount <= 0.0 -> "Amount must be greater than 0"
            else -> null
        }

        val categoryError = if (selectedCategory == null) {
            "Category is required"
        } else {
            null
        }

        val dateError = if (dateEpochMillis == null || dateEpochMillis <= 0L) {
            "Date is required"
        } else {
            null
        }

        val isValid = amountError == null && categoryError == null && dateError == null
        return TransactionValidationResult(
            isValid = isValid,
            amount = if (amountError == null) parsedAmount else null,
            amountError = amountError,
            categoryError = categoryError,
            dateError = dateError
        )
    }
}
