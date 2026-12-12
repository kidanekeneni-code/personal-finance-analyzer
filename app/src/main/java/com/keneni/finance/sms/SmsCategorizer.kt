package com.keneni.finance.sms

import com.keneni.finance.data.local.entity.TransactionType
import java.util.Locale

data class CategorizedSmsMovement(
    val categoryName: String,
    val type: TransactionType,
    val displayReason: String
)

/**
 * Pure Kotlin automatic categorizer for allowlisted SMS movements.
 * Keeps built-in category structure simple while making Internet spending
 * clearly identifiable as "Internet" (under Bills) for Trending & Statistics.
 */
object SmsCategorizer {

    fun categorize(movement: ParsedSmsMovement): CategorizedSmsMovement {
        val rawReason = movement.reason.trim()
        val cleanReason = if (rawReason.equals("not found", ignoreCase = true)) "" else rawReason
        val searchText = "$cleanReason ${movement.bodyPreview}".lowercase(Locale.US)

        return if (movement.isIncoming) {
            categorizeIncome(cleanReason, searchText)
        } else {
            categorizeExpense(cleanReason, searchText)
        }
    }

    private fun categorizeIncome(cleanReason: String, searchText: String): CategorizedSmsMovement {
        return when {
            containsAny(searchText, "salary", "payroll", "wage", "stipend") -> {
                CategorizedSmsMovement(
                    categoryName = "Salary",
                    type = TransactionType.INCOME,
                    displayReason = cleanReason.ifBlank { "Salary" }
                )
            }
            containsAny(searchText, "business", "client", "invoice", "merchant", "sales") -> {
                CategorizedSmsMovement(
                    categoryName = "Business",
                    type = TransactionType.INCOME,
                    displayReason = cleanReason
                )
            }
            containsAny(searchText, "gift", "bonus", "reward", "birthday") -> {
                CategorizedSmsMovement(
                    categoryName = "Gift",
                    type = TransactionType.INCOME,
                    displayReason = cleanReason
                )
            }
            else -> {
                CategorizedSmsMovement(
                    categoryName = "Other income",
                    type = TransactionType.INCOME,
                    displayReason = cleanReason
                )
            }
        }
    }

    private fun categorizeExpense(cleanReason: String, searchText: String): CategorizedSmsMovement {
        return when {
            containsAny(searchText, "internet", "mobile data", "data package", "package", "bundle", "wifi", "wi-fi", "mb", "gb") -> {
                CategorizedSmsMovement(
                    categoryName = "Bills",
                    type = TransactionType.EXPENSE,
                    displayReason = "Internet"
                )
            }
            containsAny(searchText, "airtime", "recharge", "ethio telecom", "safaricom", "telecom") -> {
                CategorizedSmsMovement(
                    categoryName = "Bills",
                    type = TransactionType.EXPENSE,
                    displayReason = if (cleanReason.contains("internet", ignoreCase = true)) {
                        "Internet"
                    } else {
                        cleanReason.ifBlank { "Airtime" }
                    }
                )
            }
            containsAny(searchText, "electric", "electricity", "power", "water", "utility", "bill", "dstv") -> {
                CategorizedSmsMovement(
                    categoryName = "Bills",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
            containsAny(searchText, "food", "restaurant", "cafe", "coffee", "lunch", "dinner", "breakfast", "bakery", "hotel") -> {
                CategorizedSmsMovement(
                    categoryName = "Food",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
            containsAny(searchText, "transport", "taxi", "ride", "feres", "bajaj", "bus", "fuel", "petrol", "uber") -> {
                CategorizedSmsMovement(
                    categoryName = "Transport",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
            containsAny(searchText, "merchant", "purchase", "supermarket", "shop", "store", "mall", "market", "pos") -> {
                CategorizedSmsMovement(
                    categoryName = "Shopping",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
            containsAny(searchText, "atm", "withdraw", "cash out", "cash-out") -> {
                CategorizedSmsMovement(
                    categoryName = "Other",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason.ifBlank { "Cash withdrawal" }
                )
            }
            containsAny(searchText, "service charge", "fee", "commission", "vat", "charge") -> {
                CategorizedSmsMovement(
                    categoryName = "Other",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason.ifBlank { "Service charge" }
                )
            }
            containsAny(searchText, "transfer", "sent to", "paid to") -> {
                CategorizedSmsMovement(
                    categoryName = "Other",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
            else -> {
                CategorizedSmsMovement(
                    categoryName = "Other",
                    type = TransactionType.EXPENSE,
                    displayReason = cleanReason
                )
            }
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
