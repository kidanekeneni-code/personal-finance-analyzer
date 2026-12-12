package com.keneni.finance.data.local

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import java.util.Locale
import kotlin.math.abs

data class ReasonCategoryResult(
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: Long,
    val isCustom: Boolean = false
)

/**
 * Single source of truth for reason-based categorization across SMS import, manual entry/edit,
 * Statistics ("Spending by category" & "Where money is coming from"), Home Trending, Activity,
 * and idempotent upgrade migration.
 *
 * Replaces payment-nature buckets (like "Bills", "Service charge", "Fees") with real spending/income
 * reasons: Coffee, Internet, Transport, Food, Airtime, Electricity, Water, Salary, Shopping, Rent,
 * Health, Education, Transfer to <Name>, Received from <Source>, Cash, Other, Not found, plus
 * user-typed custom reasons as their own title-cased categories.
 */
object ReasonCategoryClassifier {

    const val CATEGORY_NOT_FOUND = "Not found"
    const val CATEGORY_OTHER_EXPENSE = "Other"
    const val CATEGORY_OTHER_INCOME = "Other income"
    const val CATEGORY_TRANSFER_GENERIC = "Transfer to person"
    const val CATEGORY_RECEIVED_GENERIC = "Received from"

    private val legacyPaymentNatureNames = setOf(
        "bills",
        "bill",
        "utilities",
        "utility",
        "fees",
        "fee",
        "service charge",
        "bank fee",
        "charges"
    )

    private val transferToRegex = Regex(
        """(?i)\b(?:transfer(?:red)?|sent|paid|payment)\s+to\s+([A-Za-z][A-Za-z0-9 .'\-]{1,36})"""
    )
    private val receivedFromRegex = Regex(
        """(?i)\b(?:received|credited|deposited|transfer(?:red)?)\s+from\s+([A-Za-z][A-Za-z0-9 .'\-]{1,36})"""
    )
    private val simpleFromRegex = Regex(
        """(?i)^from\s+([A-Za-z][A-Za-z0-9 .'\-]{1,36})$"""
    )
    private val leadingPaidForRegex = Regex(
        """(?i)^(?:paid|payment|purchase|bought|spent)\s+(?:for|on|at)\s+"""
    )

    private val customPalette = listOf(
        0xFFEC4899,
        0xFF8B5CF6,
        0xFF0EA5E9,
        0xFF14B8A6,
        0xFFF97316,
        0xFF6366F1,
        0xFF10B981,
        0xFFF43F5E,
        0xFFEAB308
    )

    fun isLegacyPaymentNatureCategory(name: String?): Boolean {
        val clean = name?.trim()?.lowercase(Locale.US) ?: return false
        return clean in legacyPaymentNatureNames
    }

    /**
     * Classifies a reason string + transaction type into a canonical reason category.
     *
     * Priority:
     * 1. Explicit reason text (user-typed or SMS-parsed) keyword rules -> built-in reason category.
     * 2. Person/source patterns ("Transfer to Abebe", "Received from Sara") -> named reason category.
     * 3. Non-empty custom reason text -> its own Title-Cased reason category (e.g. "gym membership" -> "Gym Membership").
     * 4. Optional SMS body keyword scan when reason was blank.
     * 5. Valid non-legacy existing category (e.g. manual user picked "Coffee" with blank note) -> keep it.
     * 6. Otherwise -> "Not found".
     */
    fun classify(
        reason: String?,
        type: TransactionType,
        fallbackCategoryName: String? = null,
        bodyPreview: String = "",
        source: TransactionSource = TransactionSource.MANUAL
    ): ReasonCategoryResult {
        val cleanedReason = sanitizeReasonInput(reason)
        val cleanedFallback = fallbackCategoryName?.trim().orEmpty()

        // 1. Classify from explicit reason text first
        if (cleanedReason.isNotEmpty()) {
            classifyFromText(cleanedReason, type)?.let { return it }

            // Explicit generic "Other" / "Other income"
            if (cleanedReason.equals(CATEGORY_OTHER_EXPENSE, ignoreCase = true) ||
                cleanedReason.equals(CATEGORY_OTHER_INCOME, ignoreCase = true)
            ) {
                return defaultMeta(
                    if (type == TransactionType.INCOME) CATEGORY_OTHER_INCOME else CATEGORY_OTHER_EXPENSE,
                    type
                )
            }

            // Generic bank fee/service charge -> Other (not payment-nature Bills)
            val lowerReason = cleanedReason.lowercase(Locale.US)
            if (containsAny(lowerReason, "service charge", "bank fee", "sms fee", "commission", "vat", "charge")) {
                return defaultMeta(
                    if (type == TransactionType.INCOME) CATEGORY_OTHER_INCOME else CATEGORY_OTHER_EXPENSE,
                    type
                )
            }

            // Custom user-typed or specific reason -> its own title-cased category!
            val customLabel = toTitleCaseReason(
                cleanedReason.replace(leadingPaidForRegex, "").trim().ifBlank { cleanedReason }
            )
            if (customLabel.isNotEmpty()) {
                // Re-check if stripped label matches a built-in reason category (e.g. "Paid for coffee" -> "Coffee")
                classifyFromText(customLabel, type)?.let { return it }
                return customCategoryMeta(customLabel, type)
            }
        }

        // 2. If reason text was blank, inspect SMS body preview for keywords
        val cleanedBody = bodyPreview.trim()
        if (cleanedBody.isNotEmpty()) {
            classifyFromText(cleanedBody, type)?.let { return it }
        }

        // 3. Preserve valid non-legacy category (e.g. manual entry where user tapped "Coffee" chip with no note)
        if (cleanedFallback.isNotEmpty() &&
            !isLegacyPaymentNatureCategory(cleanedFallback) &&
            !cleanedFallback.equals(CATEGORY_NOT_FOUND, ignoreCase = true)
        ) {
            // For SMS with blank reason, if legacy migration assigned "Other" / "Other income" with no reason,
            // classify honestly as "Not found" so unreasoned SMS messages group under "Not found".
            val isGenericOtherFallback = cleanedFallback.equals(CATEGORY_OTHER_EXPENSE, ignoreCase = true) ||
                cleanedFallback.equals(CATEGORY_OTHER_INCOME, ignoreCase = true)
            if (!(source == TransactionSource.SMS && isGenericOtherFallback)) {
                return lookupKnownOrCustom(cleanedFallback, type)
            }
        }

        // 4. Honest fallback when no reason exists
        return defaultMeta(CATEGORY_NOT_FOUND, type)
    }

    /**
     * Resolves the display/grouping Reason Category for any stored [TransactionWithCategory].
     * Guarantees legacy unmigrated rows (e.g. category = "Bills", note = "Paid for internet")
     * immediately show and group as "Internet" everywhere.
     */
    fun resolveForTransaction(item: TransactionWithCategory): ReasonCategoryResult {
        val tx = item.transaction
        return classify(
            reason = tx.note,
            type = tx.type,
            fallbackCategoryName = item.category?.name ?: tx.title,
            source = tx.source
        )
    }

    /**
     * Pure deterministic migration planner for existing transactions (also directly unit-testable).
     * Returns updated (TransactionEntity, ReasonCategoryResult) only for rows whose category/title
     * needs updating, making repeated runs 100% idempotent with zero data loss or duplicates.
     */
    fun planMigrationUpdates(
        transactions: List<TransactionWithCategory>
    ): List<Pair<TransactionEntity, ReasonCategoryResult>> {
        val updates = mutableListOf<Pair<TransactionEntity, ReasonCategoryResult>>()
        for (item in transactions) {
            val tx = item.transaction
            val currentCatName = item.category?.name?.trim().orEmpty()
            val shouldInspect = tx.source == TransactionSource.SMS ||
                isLegacyPaymentNatureCategory(currentCatName) ||
                tx.note.isNotBlank()
            if (!shouldInspect) continue

            val resolved = resolveForTransaction(item)
            val alreadyMatches = currentCatName.equals(resolved.name, ignoreCase = true) &&
                tx.title.equals(resolved.name, ignoreCase = true)
            if (!alreadyMatches) {
                updates.add(tx to resolved)
            }
        }
        return updates
    }

    fun sanitizeReasonInput(raw: String?): String {
        val trimmed = raw?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase(Locale.US)
        if (lower == "not found" || lower == "reason: not found" || lower == "unknown" || lower == "n/a") {
            return ""
        }
        return trimmed
    }

    fun toTitleCaseReason(raw: String): String {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return ""
        val lowercaseMinor = setOf("to", "from", "of", "at", "in", "for", "and", "on", "the")
        return clean.split(" ").mapIndexed { idx, word ->
            if (word.isEmpty()) {
                word
            } else if (idx > 0 && word.lowercase(Locale.US) in lowercaseMinor) {
                word.lowercase(Locale.US)
            } else {
                word.lowercase(Locale.US).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }.joinToString(" ").take(42).trim()
    }

    private fun classifyFromText(text: String, type: TransactionType): ReasonCategoryResult? {
        val lower = text.lowercase(Locale.US)

        if (type == TransactionType.INCOME) {
            return when {
                containsAny(lower, "salary", "payroll", "wage", "stipend") ->
                    defaultMeta("Salary", TransactionType.INCOME)

                containsAny(lower, "business", "client", "invoice", "sales", "freelance") ->
                    defaultMeta("Business", TransactionType.INCOME)

                containsAny(lower, "gift", "bonus", "reward", "birthday", "allowance") ->
                    defaultMeta("Gift", TransactionType.INCOME)

                else -> {
                    val fromMatch = receivedFromRegex.find(text)?.groupValues?.getOrNull(1)
                        ?: simpleFromRegex.find(text)?.groupValues?.getOrNull(1)
                    if (!fromMatch.isNullOrBlank()) {
                        val sourceName = toTitleCaseReason(fromMatch.trimEnd('.', ',', ';'))
                        if (sourceName.isNotEmpty() && !sourceName.equals("unknown", ignoreCase = true)) {
                            return ReasonCategoryResult(
                                name = "Received from $sourceName",
                                type = TransactionType.INCOME,
                                iconKey = "received",
                                colorHex = colorForDynamicLabel("Received from $sourceName", 0xFF10B981),
                                isCustom = true
                            )
                        }
                    }
                    if (lower.contains("received from") || lower == "received") {
                        defaultMeta(CATEGORY_RECEIVED_GENERIC, TransactionType.INCOME)
                    } else {
                        null
                    }
                }
            }
        }

        // EXPENSE keyword matching (specific reason categories first!)
        return when {
            containsAny(lower, "coffee", "buna", "espresso", "macchiato", "latte", "cappuccino", "cafe", "café") ->
                defaultMeta("Coffee", TransactionType.EXPENSE)

            containsAny(lower, "internet", "mobile data", "data package", "data bundle", "package", "bundle", "wifi", "wi-fi", "broadband", " mb", " gb") ->
                defaultMeta("Internet", TransactionType.EXPENSE)

            containsAny(lower, "airtime", "top-up", "top up", "recharge", "mobile card", "ethio telecom", "safaricom") ->
                defaultMeta("Airtime", TransactionType.EXPENSE)

            containsAny(lower, "electricity", "electric", "eeu", "power bill", "light bill", "light") ->
                defaultMeta("Electricity", TransactionType.EXPENSE)

            containsAny(lower, "water", "aawsa", "water bill", "water supply") ->
                defaultMeta("Water", TransactionType.EXPENSE)

            containsAny(lower, "transport", "taxi", "bus", "fuel", "petrol", "diesel", "ride", "feres", "bajaj", "uber", "train", "yango") ->
                defaultMeta("Transport", TransactionType.EXPENSE)

            containsAny(lower, "food", "restaurant", "lunch", "dinner", "breakfast", "bakery", "snack", "meal", "hotel", "injera", "shiro", "burger", "pizza", "tea") ->
                defaultMeta("Food", TransactionType.EXPENSE)

            containsAny(lower, "shopping", "supermarket", "market", "shop", "store", "mall", "clothes", "shoes", "merchant", "pos purchase", "pos payment") ->
                defaultMeta("Shopping", TransactionType.EXPENSE)

            containsAny(lower, "rent", "apartment", "housing", "landlord", "house rent", "room rent") ->
                defaultMeta("Rent", TransactionType.EXPENSE)

            containsAny(lower, "health", "pharmacy", "clinic", "hospital", "doctor", "medicine", "medical", "dental", "lab") ->
                defaultMeta("Health", TransactionType.EXPENSE)

            containsAny(lower, "education", "school", "tuition", "college", "university", "book", "course", "exam", "stationery") ->
                defaultMeta("Education", TransactionType.EXPENSE)

            containsAny(lower, "salary", "payroll", "wage") ->
                defaultMeta("Salary", TransactionType.EXPENSE)

            containsAny(lower, "atm", "cash withdrawal", "cash out", "cash-out", "withdraw", "cash") ->
                defaultMeta("Cash", TransactionType.EXPENSE)

            else -> {
                val transferMatch = transferToRegex.find(text)?.groupValues?.getOrNull(1)
                if (!transferMatch.isNullOrBlank()) {
                    val person = toTitleCaseReason(transferMatch.trimEnd('.', ',', ';'))
                    if (person.isNotEmpty() && !person.equals("person", ignoreCase = true)) {
                        return ReasonCategoryResult(
                            name = "Transfer to $person",
                            type = TransactionType.EXPENSE,
                            iconKey = "transfer",
                            colorHex = colorForDynamicLabel("Transfer to $person", 0xFFA855F7),
                            isCustom = true
                        )
                    }
                }
                if (lower.contains("transfer to") || lower == "transfer") {
                    defaultMeta(CATEGORY_TRANSFER_GENERIC, TransactionType.EXPENSE)
                } else {
                    null
                }
            }
        }
    }

    fun defaultMeta(name: String, type: TransactionType): ReasonCategoryResult {
        val match = DefaultCategories.allDefaults.firstOrNull {
            it.type == type && it.name.equals(name, ignoreCase = true)
        } ?: DefaultCategories.allDefaults.firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        if (match != null) {
            return ReasonCategoryResult(
                name = match.name,
                type = type,
                iconKey = match.iconKey,
                colorHex = match.colorHex,
                isCustom = false
            )
        }
        return customCategoryMeta(name, type)
    }

    fun lookupKnownOrCustom(name: String, type: TransactionType): ReasonCategoryResult {
        val match = DefaultCategories.allDefaults.firstOrNull {
            it.type == type && it.name.equals(name, ignoreCase = true)
        }
        return if (match != null) {
            ReasonCategoryResult(
                name = match.name,
                type = type,
                iconKey = match.iconKey,
                colorHex = match.colorHex,
                isCustom = false
            )
        } else {
            customCategoryMeta(toTitleCaseReason(name), type)
        }
    }

    private fun customCategoryMeta(label: String, type: TransactionType): ReasonCategoryResult {
        val lower = label.lowercase(Locale.US)
        val iconKey = when {
            lower.startsWith("transfer to") -> "transfer"
            lower.startsWith("received from") -> "received"
            else -> if (type == TransactionType.INCOME) "other_income" else "other_expense"
        }
        return ReasonCategoryResult(
            name = label,
            type = type,
            iconKey = iconKey,
            colorHex = colorForDynamicLabel(label, 0xFF8B5CF6),
            isCustom = true
        )
    }

    private fun colorForDynamicLabel(label: String, fallback: Long): Long {
        if (label.isBlank()) return fallback
        val idx = abs(label.lowercase(Locale.US).hashCode()) % customPalette.size
        return customPalette[idx]
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
