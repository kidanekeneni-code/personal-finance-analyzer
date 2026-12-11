package com.keneni.finance.data.repository

import androidx.room.withTransaction
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class FinanceRepository(
    private val database: FinanceDatabase
) {
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val budgetDao = database.budgetDao()

    val allCategories: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    val allTransactions: Flow<List<TransactionWithCategory>> =
        transactionDao.observeAllTransactionsWithCategory()
    val allBudgets: Flow<List<BudgetEntity>> = budgetDao.observeAllBudgets()

    fun observeTransactionById(id: Long): Flow<TransactionWithCategory?> =
        transactionDao.observeTransactionById(id)

    suspend fun ensureDefaultCategories() = withContext(Dispatchers.IO) {
        val existingKeys = categoryDao.getAllCategoriesSnapshot()
            .map { it.name.lowercase() to it.type }
            .toSet()
        val missingDefaults = DefaultCategories.allDefaults.filter { def ->
            (def.name.lowercase() to def.type) !in existingKeys
        }
        if (missingDefaults.isNotEmpty()) {
            categoryDao.insertAll(missingDefaults)
        }
    }

    // Categories
    suspend fun saveCategory(category: CategoryEntity): Long = withContext(Dispatchers.IO) {
        if (category.id == 0L) {
            categoryDao.insertCategory(category)
        } else {
            categoryDao.updateCategory(category)
            category.id
        }
    }

    suspend fun deleteCustomCategory(category: CategoryEntity) = withContext(Dispatchers.IO) {
        if (category.isDefault) return@withContext
        database.withTransaction {
            val fallback = categoryDao.findCategoryByNameAndType("Other", category.type)
            if (fallback != null && fallback.id != category.id) {
                transactionDao.reassignCategory(category.id, fallback.id)
            }
            budgetDao.deleteBudgetsByCategory(category.id)
            categoryDao.deleteCategory(category)
        }
    }

    // Transactions
    suspend fun saveTransaction(transaction: TransactionEntity): Long = withContext(Dispatchers.IO) {
        if (transaction.id == 0L) {
            transactionDao.insertTransaction(transaction)
        } else {
            transactionDao.updateTransaction(transaction)
            transaction.id
        }
    }

    suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
        transactionDao.deleteTransactionById(id)
    }

    // Budgets
    suspend fun upsertBudget(yearMonth: String, categoryId: Long, limitAmount: Double) =
        withContext(Dispatchers.IO) {
            budgetDao.upsertBudget(
                BudgetEntity(
                    yearMonth = yearMonth,
                    categoryId = categoryId,
                    limitAmount = limitAmount
                )
            )
        }

    suspend fun deleteBudget(id: Long) = withContext(Dispatchers.IO) {
        budgetDao.deleteBudgetById(id)
    }

    // Export CSV (returns UTF-8 CSV content)
    suspend fun generateCsvExport(currencyCode: String): String = withContext(Dispatchers.IO) {
        val categoriesById = categoryDao.getAllCategoriesSnapshot().associateBy { it.id }
        val transactions = transactionDao.getAllTransactionsSnapshot()
        val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val zone = ZoneId.systemDefault()

        val sb = StringBuilder()
        sb.appendLine("Date,Type,Category,Title,Amount ($currencyCode),Payment Method,Note")
        for (tx in transactions) {
            val date = Instant.ofEpochMilli(tx.dateEpochMillis).atZone(zone).toLocalDate()
                .format(dateFormatter)
            val categoryName = categoriesById[tx.categoryId]?.name ?: "Other"
            sb.appendLine(
                listOf(
                    csvEscape(date),
                    csvEscape(tx.type.name),
                    csvEscape(categoryName),
                    csvEscape(tx.title),
                    String.format(java.util.Locale.US, "%.2f", tx.amount),
                    csvEscape(tx.paymentMethod),
                    csvEscape(tx.note)
                ).joinToString(",")
            )
        }
        sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) {
            "\"$clean\""
        } else {
            clean
        }
    }

    // Backup to JSON
    suspend fun generateJsonBackup(): String = withContext(Dispatchers.IO) {
        val categories = categoryDao.getAllCategoriesSnapshot()
        val transactions = transactionDao.getAllTransactionsSnapshot()
        val budgets = budgetDao.getAllBudgetsSnapshot()

        val root = JSONObject().apply {
            put("app", "Personal Finance Analyzer")
            put("schemaVersion", 1)
            put("exportedAt", System.currentTimeMillis())

            put("categories", JSONArray().apply {
                categories.forEach { cat ->
                    put(JSONObject().apply {
                        put("id", cat.id)
                        put("name", cat.name)
                        put("type", cat.type.name)
                        put("iconKey", cat.iconKey)
                        put("colorHex", cat.colorHex)
                        put("isDefault", cat.isDefault)
                    })
                }
            })

            put("transactions", JSONArray().apply {
                transactions.forEach { tx ->
                    put(JSONObject().apply {
                        put("id", tx.id)
                        put("title", tx.title)
                        put("amount", tx.amount)
                        put("type", tx.type.name)
                        put("categoryId", tx.categoryId)
                        put("dateEpochMillis", tx.dateEpochMillis)
                        put("note", tx.note)
                        put("paymentMethod", tx.paymentMethod)
                        put("source", tx.source.name)
                        put("isApproved", tx.isApproved)
                        put("createdAt", tx.createdAt)
                    })
                }
            })

            put("budgets", JSONArray().apply {
                budgets.forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("yearMonth", b.yearMonth)
                        put("categoryId", b.categoryId)
                        put("limitAmount", b.limitAmount)
                    })
                }
            })
        }
        root.toString(2)
    }

    // Restore from JSON
    suspend fun restoreFromJsonBackup(jsonString: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonString)
            val catArray = root.optJSONArray("categories") ?: JSONArray()
            val txArray = root.optJSONArray("transactions") ?: JSONArray()
            val budgetArray = root.optJSONArray("budgets") ?: JSONArray()

            val restoredCategories = buildList {
                for (i in 0 until catArray.length()) {
                    val obj = catArray.getJSONObject(i)
                    add(
                        CategoryEntity(
                            id = obj.getLong("id"),
                            name = obj.getString("name"),
                            type = TransactionType.valueOf(obj.getString("type")),
                            iconKey = obj.optString("iconKey", "other_expense"),
                            colorHex = obj.optLong("colorHex", 0xFF64748B),
                            isDefault = obj.optBoolean("isDefault", false)
                        )
                    )
                }
            }

            val restoredTransactions = buildList {
                for (i in 0 until txArray.length()) {
                    val obj = txArray.getJSONObject(i)
                    add(
                        TransactionEntity(
                            id = obj.optLong("id", 0L),
                            title = obj.getString("title"),
                            amount = obj.getDouble("amount"),
                            type = TransactionType.valueOf(obj.getString("type")),
                            categoryId = obj.getLong("categoryId"),
                            dateEpochMillis = obj.getLong("dateEpochMillis"),
                            note = obj.optString("note", ""),
                            paymentMethod = obj.optString("paymentMethod", "Cash"),
                            source = runCatching {
                                TransactionSource.valueOf(obj.optString("source", TransactionSource.MANUAL.name))
                            }.getOrDefault(TransactionSource.MANUAL),
                            isApproved = obj.optBoolean("isApproved", true),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val restoredBudgets = buildList {
                for (i in 0 until budgetArray.length()) {
                    val obj = budgetArray.getJSONObject(i)
                    add(
                        BudgetEntity(
                            id = obj.optLong("id", 0L),
                            yearMonth = obj.getString("yearMonth"),
                            categoryId = obj.optLong("categoryId", BudgetEntity.OVERALL_BUDGET_CATEGORY_ID),
                            limitAmount = obj.getDouble("limitAmount")
                        )
                    )
                }
            }

            database.withTransaction {
                budgetDao.deleteAllBudgets()
                transactionDao.deleteAllTransactions()
                categoryDao.deleteAllCategories()

                if (restoredCategories.isNotEmpty()) {
                    categoryDao.insertAll(restoredCategories)
                } else {
                    categoryDao.insertAll(DefaultCategories.allDefaults)
                }
                if (restoredTransactions.isNotEmpty()) {
                    transactionDao.insertAll(restoredTransactions)
                }
                if (restoredBudgets.isNotEmpty()) {
                    budgetDao.insertAll(restoredBudgets)
                }
            }
            restoredTransactions.size
        }
    }

    // User-triggered optional Student Demo Dataset (clearly labeled sample data)
    suspend fun loadStudentDemoData() = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        val categories = categoryDao.getAllCategoriesSnapshot()
        fun catId(name: String, type: TransactionType): Long =
            categories.firstOrNull { it.name.equals(name, ignoreCase = true) && it.type == type }?.id
                ?: categories.first { it.type == type }.id

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val currentYm = YearMonth.from(today)
        val prevYm = currentYm.minusMonths(1)
        val twoMonthsAgoYm = currentYm.minusMonths(2)

        fun dayMillis(ym: YearMonth, day: Int): Long {
            val clampedDay = day.coerceIn(1, ym.lengthOfMonth())
            return ym.atDay(clampedDay).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        }

        val sampleTransactions = listOf(
            // Current month — Student-friendly sample records
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, 1),
                note = "Demo sample allowance for month",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Peer Tutoring Session [Sample]",
                amount = 1800.0,
                type = TransactionType.INCOME,
                categoryId = catId("Freelance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo sample part-time study tutoring",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Campus Cafeteria & Shiro [Sample]",
                amount = 850.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo weekly meal budget sample",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Minibus & Bajaj Commute [Sample]",
                amount = 420.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo campus commute sample",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Textbooks & Lecture Prints [Sample]",
                amount = 1150.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo study handouts and notebooks",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Mobile Data & Study Bundle [Sample]",
                amount = 350.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 1)),
                note = "Demo monthly internet bundle",
                paymentMethod = "Telebirr"
            ),
            // Previous month — enables Month Comparison & Trends charts
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(prevYm, 2),
                note = "Previous month demo allowance",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Cafeteria & Groceries [Sample]",
                amount = 2100.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 12),
                note = "Previous month demo food costs",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "City Bus & Minibus [Sample]",
                amount = 760.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 15),
                note = "Previous month demo transport",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Lab Manual & Printing [Sample]",
                amount = 980.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 19),
                note = "Previous month study materials",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Dormitory Supplies [Sample]",
                amount = 900.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Accommodation", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 8),
                note = "Previous month demo accommodation",
                paymentMethod = "Cash"
            ),
            // Two months ago — richer trend line
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6000.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 1),
                note = "Demo allowance",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Food & Coffee [Sample]",
                amount = 1950.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 14),
                note = "Demo meals",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Transport Pass [Sample]",
                amount = 680.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 18),
                note = "Demo transport",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Course Reference Books [Sample]",
                amount = 1320.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 22),
                note = "Demo study costs",
                paymentMethod = "Telebirr"
            )
        )

        val currentYmStr = currentYm.toString()
        val sampleBudgets = listOf(
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = BudgetEntity.OVERALL_BUDGET_CATEGORY_ID,
                limitAmount = 5500.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Food", TransactionType.EXPENSE),
                limitAmount = 2200.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                limitAmount = 800.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Education", TransactionType.EXPENSE),
                limitAmount = 1500.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                limitAmount = 500.0
            )
        )

        database.withTransaction {
            transactionDao.insertAll(sampleTransactions)
            budgetDao.insertAll(sampleBudgets)
        }
    }

    // Clear all user data (preserves default categories)
    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            budgetDao.deleteAllBudgets()
            transactionDao.deleteAllTransactions()
            categoryDao.deleteCustomCategories()
            if (categoryDao.getCategoryCount() == 0) {
                categoryDao.insertAll(DefaultCategories.allDefaults)
            }
        }
    }
}
