package com.keneni.finance.data.local

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType

object DefaultCategories {
    val incomeCategoryNames: List<String> = listOf(
        "Salary",
        "Business",
        "Gift",
        "Other income"
    )

    val expenseCategoryNames: List<String> = listOf(
        "Food",
        "Transport",
        "Shopping",
        "Bills",
        "Other"
    )

    val incomeDefaults: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Salary",
            type = TransactionType.INCOME,
            iconKey = "salary",
            colorHex = 0xFF55D69A,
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
            name = "Other income",
            type = TransactionType.INCOME,
            iconKey = "other_income",
            colorHex = 0xFF84CC16,
            isDefault = true
        )
    )

    val expenseDefaults: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Food",
            type = TransactionType.EXPENSE,
            iconKey = "food",
            colorHex = 0xFFFF6B00,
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
            name = "Shopping",
            type = TransactionType.EXPENSE,
            iconKey = "shopping",
            colorHex = 0xFFF43F5E,
            isDefault = true
        ),
        CategoryEntity(
            name = "Bills",
            type = TransactionType.EXPENSE,
            iconKey = "bills",
            colorHex = 0xFFEAB308,
            isDefault = true
        ),
        CategoryEntity(
            name = "Other",
            type = TransactionType.EXPENSE,
            iconKey = "other_expense",
            colorHex = 0xFF64748B,
            isDefault = true
        )
    )

    val allDefaults: List<CategoryEntity> = incomeDefaults + expenseDefaults

    fun builtInForType(
        categories: List<CategoryEntity>,
        type: TransactionType
    ): List<CategoryEntity> {
        val orderedNames = if (type == TransactionType.EXPENSE) {
            expenseCategoryNames
        } else {
            incomeCategoryNames
        }
        val byName = categories
            .filter { it.type == type }
            .associateBy { it.name.lowercase() }
        return orderedNames.mapNotNull { name -> byName[name.lowercase()] }
    }
}
