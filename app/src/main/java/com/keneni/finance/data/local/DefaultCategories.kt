package com.keneni.finance.data.local

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType

object DefaultCategories {
    val incomeCategoryNames: List<String> = listOf(
        "Salary",
        "Business",
        "Gift",
        "Received from",
        "Other income",
        "Not found"
    )

    val expenseCategoryNames: List<String> = listOf(
        "Coffee",
        "Internet",
        "Transport",
        "Food",
        "Airtime",
        "Electricity",
        "Water",
        "Shopping",
        "Rent",
        "Health",
        "Education",
        "Cash",
        "Transfer to person",
        "Other",
        "Not found"
    )

    val incomeDefaults: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Salary",
            type = TransactionType.INCOME,
            iconKey = "salary",
            colorHex = 0xFF22C55E,
            isDefault = true
        ),
        CategoryEntity(
            name = "Business",
            type = TransactionType.INCOME,
            iconKey = "business",
            colorHex = 0xFF06B6D4,
            isDefault = true
        ),
        CategoryEntity(
            name = "Gift",
            type = TransactionType.INCOME,
            iconKey = "gifts",
            colorHex = 0xFF34D399,
            isDefault = true
        ),
        CategoryEntity(
            name = "Received from",
            type = TransactionType.INCOME,
            iconKey = "received",
            colorHex = 0xFF10B981,
            isDefault = true
        ),
        CategoryEntity(
            name = "Other income",
            type = TransactionType.INCOME,
            iconKey = "other_income",
            colorHex = 0xFF84CC16,
            isDefault = true
        ),
        CategoryEntity(
            name = "Not found",
            type = TransactionType.INCOME,
            iconKey = "not_found",
            colorHex = 0xFF94A3B8,
            isDefault = true
        )
    )

    val expenseDefaults: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Coffee",
            type = TransactionType.EXPENSE,
            iconKey = "coffee",
            colorHex = 0xFFB45309,
            isDefault = true
        ),
        CategoryEntity(
            name = "Internet",
            type = TransactionType.EXPENSE,
            iconKey = "internet",
            colorHex = 0xFF0EA5E9,
            isDefault = true
        ),
        CategoryEntity(
            name = "Transport",
            type = TransactionType.EXPENSE,
            iconKey = "transport",
            colorHex = 0xFF3B82F6,
            isDefault = true
        ),
        CategoryEntity(
            name = "Food",
            type = TransactionType.EXPENSE,
            iconKey = "food",
            colorHex = 0xFFF97316,
            isDefault = true
        ),
        CategoryEntity(
            name = "Airtime",
            type = TransactionType.EXPENSE,
            iconKey = "airtime",
            colorHex = 0xFF6366F1,
            isDefault = true
        ),
        CategoryEntity(
            name = "Electricity",
            type = TransactionType.EXPENSE,
            iconKey = "electricity",
            colorHex = 0xFFEAB308,
            isDefault = true
        ),
        CategoryEntity(
            name = "Water",
            type = TransactionType.EXPENSE,
            iconKey = "water",
            colorHex = 0xFF06B6D4,
            isDefault = true
        ),
        CategoryEntity(
            name = "Shopping",
            type = TransactionType.EXPENSE,
            iconKey = "shopping",
            colorHex = 0xFFF43F5E,
            isDefault = true
        ),
        CategoryEntity(
            name = "Rent",
            type = TransactionType.EXPENSE,
            iconKey = "rent",
            colorHex = 0xFF8B5CF6,
            isDefault = true
        ),
        CategoryEntity(
            name = "Health",
            type = TransactionType.EXPENSE,
            iconKey = "health",
            colorHex = 0xFFEF4444,
            isDefault = true
        ),
        CategoryEntity(
            name = "Education",
            type = TransactionType.EXPENSE,
            iconKey = "education",
            colorHex = 0xFF10B981,
            isDefault = true
        ),
        CategoryEntity(
            name = "Cash",
            type = TransactionType.EXPENSE,
            iconKey = "cash",
            colorHex = 0xFF14B8A6,
            isDefault = true
        ),
        CategoryEntity(
            name = "Transfer to person",
            type = TransactionType.EXPENSE,
            iconKey = "transfer",
            colorHex = 0xFFA855F7,
            isDefault = true
        ),
        CategoryEntity(
            name = "Other",
            type = TransactionType.EXPENSE,
            iconKey = "other_expense",
            colorHex = 0xFF64748B,
            isDefault = true
        ),
        CategoryEntity(
            name = "Not found",
            type = TransactionType.EXPENSE,
            iconKey = "not_found",
            colorHex = 0xFF94A3B8,
            isDefault = true
        )
    )

    val allDefaults: List<CategoryEntity> = incomeDefaults + expenseDefaults

    /**
     * Returns ordered built-in reason categories for [type], followed by any user-created/custom
     * reason categories, while omitting legacy payment-nature buckets like "Bills".
     */
    fun builtInForType(
        categories: List<CategoryEntity>,
        type: TransactionType
    ): List<CategoryEntity> {
        val orderedNames = if (type == TransactionType.EXPENSE) {
            expenseCategoryNames
        } else {
            incomeCategoryNames
        }
        val matchingType = categories.filter {
            it.type == type && !ReasonCategoryClassifier.isLegacyPaymentNatureCategory(it.name)
        }
        val byName = matchingType.associateBy { it.name.lowercase() }
        val builtIn = orderedNames.mapNotNull { name -> byName[name.lowercase()] }
        val builtInSet = builtIn.map { it.name.lowercase() }.toSet()
        val customs = matchingType
            .filter { it.name.lowercase() !in builtInSet }
            .sortedBy { it.name.lowercase() }
        return builtIn + customs
    }
}
