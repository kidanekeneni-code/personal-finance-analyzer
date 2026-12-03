package com.keneni.finance.data.local

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType

object DefaultCategories {
    val incomeDefaults: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Salary",
            type = TransactionType.INCOME,
            iconKey = "salary",
            colorHex = 0xFF22C55E,
            isDefault = true
        ),
        CategoryEntity(
            name = "Allowance",
            type = TransactionType.INCOME,
            iconKey = "allowance",
            colorHex = 0xFF10B981,
            isDefault = true
        ),
        CategoryEntity(
            name = "Freelance",
            type = TransactionType.INCOME,
            iconKey = "freelance",
            colorHex = 0xFF14B8A6,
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
            name = "Gifts",
            type = TransactionType.INCOME,
            iconKey = "gifts",
            colorHex = 0xFF34D399,
            isDefault = true
        ),
        CategoryEntity(
            name = "Other",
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
            colorHex = 0xFFF97316,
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
            name = "Education",
            type = TransactionType.EXPENSE,
            iconKey = "education",
            colorHex = 0xFF8B5CF6,
            isDefault = true
        ),
        CategoryEntity(
            name = "Accommodation",
            type = TransactionType.EXPENSE,
            iconKey = "accommodation",
            colorHex = 0xFFEC4899,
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
            name = "Entertainment",
            type = TransactionType.EXPENSE,
            iconKey = "entertainment",
            colorHex = 0xFFA855F7,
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
            name = "Utilities",
            type = TransactionType.EXPENSE,
            iconKey = "utilities",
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
}
