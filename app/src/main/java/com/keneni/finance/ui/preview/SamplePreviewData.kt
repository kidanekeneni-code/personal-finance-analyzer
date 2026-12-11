package com.keneni.finance.ui.preview

import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.CategorySlice
import com.keneni.finance.ui.components.MonthlyChartPoint
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Sample / demo student-friendly data strictly for Jetpack Compose @Preview annotations.
 * Never injected automatically into the live production Room database.
 */
object SamplePreviewData {
    val categories: List<CategoryEntity> =
        DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = (idx + 1).toLong()) }

    private fun findCat(name: String, type: TransactionType): CategoryEntity =
        categories.first { it.name == name && it.type == type }

    private val zone = ZoneId.systemDefault()
    private val currentMonth = YearMonth.of(2026, 12)

    private fun epoch(day: Int): Long =
        LocalDate.of(2026, 12, day).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

    val transactions: List<TransactionWithCategory> = listOf(
        TransactionWithCategory(
            transaction = TransactionEntity(
                id = 1L,
                title = "Salary",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = findCat("Salary", TransactionType.INCOME).id,
                dateEpochMillis = epoch(1),
                note = "Monthly salary sample",
                paymentMethod = "Bank Transfer"
            ),
            category = findCat("Salary", TransactionType.INCOME)
        ),
        TransactionWithCategory(
            transaction = TransactionEntity(
                id = 2L,
                title = "Food",
                amount = 850.0,
                type = TransactionType.EXPENSE,
                categoryId = findCat("Food", TransactionType.EXPENSE).id,
                dateEpochMillis = epoch(2),
                note = "Weekly meals sample",
                paymentMethod = "Cash"
            ),
            category = findCat("Food", TransactionType.EXPENSE)
        ),
        TransactionWithCategory(
            transaction = TransactionEntity(
                id = 3L,
                title = "Transport",
                amount = 420.0,
                type = TransactionType.EXPENSE,
                categoryId = findCat("Transport", TransactionType.EXPENSE).id,
                dateEpochMillis = epoch(2),
                note = "Daily commute sample",
                paymentMethod = "Cash"
            ),
            category = findCat("Transport", TransactionType.EXPENSE)
        ),
        TransactionWithCategory(
            transaction = TransactionEntity(
                id = 4L,
                title = "Bills",
                amount = 1150.0,
                type = TransactionType.EXPENSE,
                categoryId = findCat("Bills", TransactionType.EXPENSE).id,
                dateEpochMillis = epoch(3),
                note = "Utilities & internet sample",
                paymentMethod = "Telebirr"
            ),
            category = findCat("Bills", TransactionType.EXPENSE)
        )
    )

    val monthlyPoints: List<MonthlyChartPoint> = listOf(
        MonthlyChartPoint(currentMonth.minusMonths(5), 5500.0, 4100.0),
        MonthlyChartPoint(currentMonth.minusMonths(4), 6000.0, 4350.0),
        MonthlyChartPoint(currentMonth.minusMonths(3), 6200.0, 4800.0),
        MonthlyChartPoint(currentMonth.minusMonths(2), 6000.0, 3950.0),
        MonthlyChartPoint(currentMonth.minusMonths(1), 6500.0, 4740.0),
        MonthlyChartPoint(currentMonth, 6500.0, 2420.0)
    )

    val categorySlices: List<CategorySlice> = listOf(
        CategorySlice(8L, "Bills", "bills", 0xFFEAB308, 1150.0, 47.5f),
        CategorySlice(5L, "Food", "food", 0xFFFF6B00, 850.0, 35.1f),
        CategorySlice(6L, "Transport", "transport", 0xFF3B82F6, 420.0, 17.4f)
    )

    val budgets: List<BudgetEntity> = listOf(
        BudgetEntity(1L, currentMonth.toString(), BudgetEntity.OVERALL_BUDGET_CATEGORY_ID, 5500.0),
        BudgetEntity(2L, currentMonth.toString(), findCat("Food", TransactionType.EXPENSE).id, 2000.0),
        BudgetEntity(3L, currentMonth.toString(), findCat("Transport", TransactionType.EXPENSE).id, 800.0),
        BudgetEntity(4L, currentMonth.toString(), findCat("Bills", TransactionType.EXPENSE).id, 1500.0)
    )
}
