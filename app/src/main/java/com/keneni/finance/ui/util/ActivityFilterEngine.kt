package com.keneni.finance.ui.util

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import java.util.Locale

enum class ActivitySortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST_AMOUNT("Highest amount"),
    LOWEST_AMOUNT("Lowest amount")
}

enum class ActivityDirectionFilter(val label: String) {
    ALL("All"),
    IN("In"),
    OUT("Out")
}

data class ActivityFilterState(
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val sortOption: ActivitySortOption = ActivitySortOption.NEWEST,
    val direction: ActivityDirectionFilter = ActivityDirectionFilter.ALL,
    val minAmount: Double? = null
) {
    val isFiltered: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedCategory != null ||
            direction != ActivityDirectionFilter.ALL ||
            (minAmount != null && minAmount > 0.0) ||
            sortOption != ActivitySortOption.NEWEST

    val hasActiveFilterCriteria: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedCategory != null ||
            direction != ActivityDirectionFilter.ALL ||
            (minAmount != null && minAmount > 0.0)
}

data class ActivityFilterResult(
    val items: List<TransactionWithCategory> = emptyList(),
    val count: Int = 0,
    val totalAmount: Double = 0.0,
    val totalIn: Double = 0.0,
    val totalOut: Double = 0.0
)

/**
 * Pure filter & sort engine for Activity screen.
 * Combines reason-category chips, text search (reason/category/provider), direction (In/Out/All),
 * greater-than amount threshold (e.g. >100 ETB, >500, >1000, or custom), and sort order.
 */
object ActivityFilterEngine {

    /**
     * Returns only the reason categories actually present in [transactions], sorted by frequency
     * then total amount descending so the horizontal chip bar stays compact and relevant.
     */
    fun availableReasonCategories(
        transactions: List<TransactionWithCategory>
    ): List<String> {
        if (transactions.isEmpty()) return emptyList()
        return transactions
            .groupBy { ReasonCategoryClassifier.resolveForTransaction(it).name }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<TransactionWithCategory>>> { it.value.size }
                    .thenByDescending { entry -> entry.value.sumOf { it.transaction.amount } }
                    .thenBy { it.key.lowercase(Locale.US) }
            )
            .map { it.key }
    }

    fun apply(
        transactions: List<TransactionWithCategory>,
        state: ActivityFilterState
    ): ActivityFilterResult {
        val query = state.searchQuery.trim().lowercase(Locale.US)
        val targetCat = state.selectedCategory?.trim()?.takeIf { it.isNotEmpty() }
        val threshold = state.minAmount?.takeIf { it.isFinite() && it > 0.0 }

        val filtered = transactions.filter { item ->
            val tx = item.transaction
            val reasonCategory = ReasonCategoryClassifier.resolveForTransaction(item).name

            val matchesDirection = when (state.direction) {
                ActivityDirectionFilter.ALL -> true
                ActivityDirectionFilter.IN -> tx.type == TransactionType.INCOME
                ActivityDirectionFilter.OUT -> tx.type == TransactionType.EXPENSE
            }
            if (!matchesDirection) return@filter false

            if (targetCat != null && !reasonCategory.equals(targetCat, ignoreCase = true)) {
                return@filter false
            }

            if (threshold != null && tx.amount <= threshold) {
                return@filter false
            }

            if (query.isNotEmpty()) {
                val haystack = buildString {
                    append(reasonCategory)
                    append(' ')
                    append(tx.note)
                    append(' ')
                    append(tx.title)
                    append(' ')
                    append(item.category?.name.orEmpty())
                    append(' ')
                    append(tx.paymentMethod)
                    append(' ')
                    append(tx.source.label)
                }.lowercase(Locale.US)
                if (!haystack.contains(query)) {
                    return@filter false
                }
            }

            true
        }

        val sorted = when (state.sortOption) {
            ActivitySortOption.NEWEST -> filtered.sortedWith(
                compareByDescending<TransactionWithCategory> { it.transaction.dateEpochMillis }
                    .thenByDescending { it.transaction.createdAt }
            )
            ActivitySortOption.OLDEST -> filtered.sortedWith(
                compareBy<TransactionWithCategory> { it.transaction.dateEpochMillis }
                    .thenBy { it.transaction.createdAt }
            )
            ActivitySortOption.HIGHEST_AMOUNT -> filtered.sortedWith(
                compareByDescending<TransactionWithCategory> { it.transaction.amount }
                    .thenByDescending { it.transaction.dateEpochMillis }
            )
            ActivitySortOption.LOWEST_AMOUNT -> filtered.sortedWith(
                compareBy<TransactionWithCategory> { it.transaction.amount }
                    .thenByDescending { it.transaction.dateEpochMillis }
            )
        }

        val totalIn = sorted
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount }
        val totalOut = sorted
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amount }
        val totalAmount = sorted.sumOf { it.transaction.amount }

        return ActivityFilterResult(
            items = sorted,
            count = sorted.size,
            totalAmount = totalAmount,
            totalIn = totalIn,
            totalOut = totalOut
        )
    }
}
