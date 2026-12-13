package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType

enum class CategoryValidationError {
    EMPTY_NAME,
    DUPLICATE_NAME,
    PROTECTED_CATEGORY_NAME
}

data class CategoryValidationResult(
    val isValid: Boolean,
    val normalizedName: String = "",
    val error: CategoryValidationError? = null
)

/**
 * Pure Kotlin category validation helper (empty, case-insensitive duplicates per type,
 * and protection of the system "Not found" fallback bucket).
 */
object CategoryValidator {
    const val MAX_CATEGORY_NAME_LENGTH = 42

    fun isProtectedNotFound(category: CategoryEntity?): Boolean =
        category != null && isProtectedNotFoundName(category.name)

    fun isProtectedNotFoundName(name: String?): Boolean =
        name?.trim()?.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) == true

    fun validate(
        nameInput: String,
        type: TransactionType,
        existingCategories: List<CategoryEntity>,
        editingCategoryId: Long? = null,
        editingExistingCategory: CategoryEntity? = null
    ): CategoryValidationResult {
        val trimmed = nameInput
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_CATEGORY_NAME_LENGTH)
            .trim()

        if (trimmed.isEmpty()) {
            return CategoryValidationResult(
                isValid = false,
                error = CategoryValidationError.EMPTY_NAME
            )
        }

        if (editingExistingCategory != null &&
            isProtectedNotFound(editingExistingCategory) &&
            !trimmed.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)
        ) {
            return CategoryValidationResult(
                isValid = false,
                error = CategoryValidationError.PROTECTED_CATEGORY_NAME
            )
        }

        if (editingExistingCategory == null &&
            trimmed.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)
        ) {
            return CategoryValidationResult(
                isValid = false,
                error = CategoryValidationError.DUPLICATE_NAME
            )
        }

        val duplicateExists = existingCategories.any { cat ->
            cat.type == type &&
                cat.id != (editingCategoryId ?: -1L) &&
                cat.name.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicateExists) {
            return CategoryValidationResult(
                isValid = false,
                error = CategoryValidationError.DUPLICATE_NAME
            )
        }

        return CategoryValidationResult(
            isValid = true,
            normalizedName = trimmed,
            error = null
        )
    }
}
