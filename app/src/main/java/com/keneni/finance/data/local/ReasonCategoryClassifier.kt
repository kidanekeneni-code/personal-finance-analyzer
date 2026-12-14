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
    val isCustom: Boolean = false,
    val personName: String? = null,
    val baseCategoryName: String? = null,
    val fullDetailWording: String? = null,
    val maskedAccount: String? = null
)

data class PartyAccountResult(
    val cleanReason: String,
    val displayLabel: String,
    val personName: String?,
    val maskedAccount: String?,
    val isPersonTransfer: Boolean
)

/**
 * Single source of truth for reason-based categorization across SMS import, manual entry/edit,
 * Statistics ("Spending by category" & "Where money is coming from"), Home Trending, Activity,
 * and idempotent upgrade migration.
 *
 * Displays NAME ONLY everywhere (e.g. "Amerti", "Coffee", "Internet", "Lunch", "Breakfast", "Transport"),
 * stripping prefixes ("Received from", "Transferred to", "Paid for") and digit strings everywhere.
 * Stores counterparty account separately in masked form ("••••1234").
 */
object ReasonCategoryClassifier {

    const val CATEGORY_NOT_FOUND = "Not found"
    const val CATEGORY_OTHER_EXPENSE = "Other"
    const val CATEGORY_OTHER_INCOME = "Other income"
    const val CATEGORY_TRANSFER_GENERIC = "Sent"
    const val CATEGORY_RECEIVED_GENERIC = "Received"

    private val legacyPaymentNatureNames = setOf(
        "bills",
        "bill",
        "utilities",
        "utility",
        "fees",
        "fee",
        "service charge",
        "bank fee",
        "charges",
        "transfer to person",
        "received from"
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

    private val unmaskedAccountParenRegex = Regex("""\(\s*(?:\+?251|0)?\d[\d\s*+\-]{2,18}\s*\)""")
    private val accountClauseRegex = Regex("""(?i)\b(?:acc(?:t|ount)?|no\.?|a/c)\s*[:#\-]?\s*([0-9*]{4,24})\b""")
    private val standaloneDigitsRegex = Regex("""\b\d{4,24}\b""")
    private val maskedTokenRegex = Regex("""\b(?:\d+[*]+|[*]+\d+)[\d*]*\b""")

    private val prefixStripRegex = Regex(
        """(?i)^(?:you\s+(?:have\s+)?)?(?:received|credited|deposited|transferred)\s+(?:from|by)\s+|""" +
        """(?i)^(?:you\s+(?:have\s+)?)?(?:transferred|transfer|sent|paid|payment)\s+to\s+|""" +
        """(?i)^(?:you\s+(?:have\s+)?)?(?:paid|payment|purchase|bought|spent)\s+(?:for|on|at)\s+|""" +
        """(?i)^merchant\s+payment\s*(?::|to|at)?\s*|""" +
        """(?i)^(?:pos\s+)?purchase\s*(?:at)?\s*|""" +
        """(?i)^(?:from|to|for|at|with|by|via)\s+"""
    )

    private val standaloneGreetingWords = setOf(
        "dear",
        "dear customer",
        "dear valued customer",
        "dear sir",
        "dear madam",
        "dear sir/madam",
        "sir/madam",
        "valued customer",
        "esteemed customer",
        "selam",
        "ሰላም",
        "ውድ",
        "ውድ ደንበኛ",
        "ውድ ደንበኛችን",
        "akkam",
        "akkam jirtu",
        "akkam jirtuu",
        "kabajamoo",
        "hello",
        "hi",
        "hey",
        "greetings"
    )

    private val leadingSenderPrefixRegex = Regex("""^([A-Za-z0-9 &._\-]{2,24}:\s+)""")

    private val leadingDearGreetingRegex = Regex(
        """(?i)^(?:dear|ውድ|kabajamoo)\b(?:\s+(?!your\b|you\b|we\b|our\b|the\b|this\b|account\b|acct\b|a/c\b|has\b|have\b|is\b|was\b|were\b|balance\b|bal\b|etb\b|birr\b|br\b|herrega\b|baankii\b|qarshii\b|ሂሳብ\b|ባላንስ\b)[A-Za-z\u1200-\u137F.'\-/]{1,24}){0,4}(?:\s*[,:;!\-\n]+|\s+(?=(?:your|you|we|our|the|this|account|acct|a/c|has|have|is|was|were|balance|bal|etb|birr|br|herrega|baankii|qarshii|ሂሳብ|ባላንስ)\b))"""
    )

    private val leadingOtherGreetingRegex = Regex(
        """(?i)^(?:selam|hello|hi|hey|greetings|akkam(?:\s+jirtuu?)?|ሰላም)\b(?:\s+(?!your\b|you\b|we\b|our\b|the\b|this\b|account\b|acct\b|a/c\b|has\b|have\b|is\b|was\b|were\b|balance\b|bal\b|etb\b|birr\b|br\b|herrega\b|baankii\b|qarshii\b|ሂሳብ\b|ባላንስ\b)[A-Za-z\u1200-\u137F.'\-/]{1,24}){0,3}(?:\s*[,:;!\-\n]+|\s+(?=(?:your|you|we|our|the|this|account|acct|a/c|has|have|is|was\b|were|balance|bal|etb|birr|br|herrega|baankii|qarshii|ሂሳብ|ባላንስ)\b))"""
    )

    private val standaloneDearPhraseRegex = Regex(
        """(?i)^(?:dear|ውድ|kabajamoo|selam|hello|hi|hey|greetings|akkam(?:\s+jirtuu?)?|ሰላም)(?:\s+[A-Za-z\u1200-\u137F.'\-/]{1,24}){0,4}$"""
    )

    private val inlineGreetingClauseRegex = Regex(
        """(?i)(?:^|[.!?\n]\s*)(?:dear|ውድ|kabajamoo|selam|hello|hi|greetings|akkam(?:\s+jirtuu?)?|ሰላም)\b[^.!?\n,;]*[,:;!\n]+\s*"""
    )

    fun stripLeadingGreetings(raw: String?): String {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""

        // Handle optional "<BankName>: Dear Keneni, ..." prefix cleanly
        val senderPrefixMatch = leadingSenderPrefixRegex.find(text)
        val senderPrefix = senderPrefixMatch?.groupValues?.getOrNull(1).orEmpty()
        var bodyPart = if (senderPrefix.isNotEmpty()) {
            text.removePrefix(senderPrefix).trimStart()
        } else {
            text
        }

        var changed = true
        while (changed && bodyPart.isNotEmpty()) {
            changed = false
            val afterDear = leadingDearGreetingRegex.replace(bodyPart, "").trimStart()
            if (afterDear != bodyPart) {
                bodyPart = afterDear
                changed = true
                continue
            }
            val afterOther = leadingOtherGreetingRegex.replace(bodyPart, "").trimStart()
            if (afterOther != bodyPart) {
                bodyPart = afterOther
                changed = true
            }
        }

        // If the entire remaining text is just a standalone greeting ("Dear Keneni"), strip it completely.
        val bodyPunctTrimmed = bodyPart.trim('.', ',', ':', ';', '-', '!', '?', ' ')
        if (bodyPunctTrimmed.isEmpty() ||
            bodyPunctTrimmed.lowercase(Locale.US) in standaloneGreetingWords ||
            standaloneDearPhraseRegex.matches(bodyPunctTrimmed)
        ) {
            return ""
        }

        // Also strip inline sentence-start greetings ("... . Dear Keneni, your balance ...")
        bodyPart = inlineGreetingClauseRegex.replace(bodyPart) { match ->
            val rawMatch = match.value
            if (rawMatch.startsWith(".") || rawMatch.startsWith("!") || rawMatch.startsWith("?") || rawMatch.startsWith("\n")) {
                ". "
            } else {
                ""
            }
        }.trim()

        return if (senderPrefix.isNotEmpty() && bodyPart.isNotEmpty()) {
            "$senderPrefix$bodyPart"
        } else {
            bodyPart
        }
    }

    fun isGreetingCategoryOrReason(raw: String?): Boolean {
        val trimmed = raw?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.trim('.', ',', ':', ';', '-', '!', '?', ' ')
            .orEmpty()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower in standaloneGreetingWords) return true
        if (standaloneDearPhraseRegex.matches(trimmed)) return true
        val withoutPrefix = trimmed.replace(prefixStripRegex, "").trim()
            .trim('.', ',', ':', ';', '-', '!', '?', ' ')
        if (withoutPrefix.isEmpty()) return false
        val withoutPrefixLower = withoutPrefix.lowercase(Locale.US)
        return withoutPrefixLower in standaloneGreetingWords ||
            standaloneDearPhraseRegex.matches(withoutPrefix)
    }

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

    fun extractPartyAndAccount(raw: String?, type: TransactionType): PartyAccountResult {
        val trimmed = stripLeadingGreetings(raw?.trim().orEmpty())
        if (trimmed.isEmpty() || trimmed.equals("Not found", ignoreCase = true) || isGreetingCategoryOrReason(trimmed)) {
            val genericName = if (type == TransactionType.INCOME) CATEGORY_RECEIVED_GENERIC else CATEGORY_TRANSFER_GENERIC
            return PartyAccountResult(
                cleanReason = genericName,
                displayLabel = genericName,
                personName = null,
                maskedAccount = null,
                isPersonTransfer = false
            )
        }

        // 1. Extract masked account digits
        var maskedAccount: String? = null
        val parenMatch = unmaskedAccountParenRegex.find(trimmed)
        if (parenMatch != null) {
            val digits = parenMatch.value.filter { it.isDigit() }
            if (digits.length >= 4) {
                maskedAccount = "••••${digits.takeLast(4)}"
            } else if (digits.length >= 2) {
                maskedAccount = "••••${digits.takeLast(2)}"
            }
        }
        if (maskedAccount == null) {
            val accMatch = accountClauseRegex.find(trimmed) ?: maskedTokenRegex.find(trimmed) ?: standaloneDigitsRegex.find(trimmed)
            if (accMatch != null) {
                val digits = accMatch.value.filter { it.isDigit() }
                if (digits.length >= 4) {
                    maskedAccount = "••••${digits.takeLast(4)}"
                } else if (digits.length >= 2) {
                    maskedAccount = "••••${digits.takeLast(2)}"
                }
            }
        }

        // 2. Strip digit runs, account keywords, and reference noise from candidate text
        var text = trimmed
            .replace(unmaskedAccountParenRegex, " ")
            .replace(accountClauseRegex, " ")
            .replace(standaloneDigitsRegex, " ")
            .replace(maskedTokenRegex, " ")
            .replace(Regex("""(?i)\bref\b.*"""), " ")
            .replace(Regex("""(?i)\b(?:acc(?:t|ount)?|a/c|no\.?|#)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.', ',', ':', ';', '-', '_', '/', '(', ')', '[', ']')

        // 3. Strip prefixes and residual greeting wrappers
        text = text.replace(prefixStripRegex, "").trim()
            .trim('.', ',', ':', ';', '-', '_', '/', '(', ')', '[', ']')
        text = stripLeadingGreetings(text)

        val lower = text.lowercase(Locale.US)
        if (lower.isEmpty() || lower == "unknown" || lower == "person" || lower == "customer" || isGreetingCategoryOrReason(text)) {
            val genericName = if (type == TransactionType.INCOME) CATEGORY_RECEIVED_GENERIC else CATEGORY_TRANSFER_GENERIC
            return PartyAccountResult(
                cleanReason = genericName,
                displayLabel = genericName,
                personName = null,
                maskedAccount = maskedAccount,
                isPersonTransfer = false
            )
        }

        // 4. Check if remaining matches standard reason categories
        val matchedCategory = when {
            containsAny(lower, "coffee", "buna", "espresso", "macchiato", "latte", "cappuccino", "cafe") -> "Coffee"
            containsAny(lower, "internet", "mobile data", "data package", "data bundle", "wifi", "wi-fi", "broadband", " mb", " gb") -> "Internet"
            containsAny(lower, "airtime", "top-up", "top up", "recharge", "mobile card") -> "Airtime"
            containsAny(lower, "electricity", "electric", "eeu", "power bill", "light") -> "Electricity"
            containsAny(lower, "water", "aawsa", "water bill") -> "Water"
            containsAny(lower, "transport", "taxi", "bus", "fuel", "petrol", "ride", "feres", "bajaj") -> "Transport"
            lower.contains("lunch") -> "Lunch"
            lower.contains("breakfast") -> "Breakfast"
            lower.contains("dinner") -> "Dinner"
            containsAny(lower, "food", "restaurant", "bakery", "snack", "meal", "hotel", "burger", "pizza") -> "Food"
            containsAny(lower, "shopping", "supermarket", "market", "shop", "store", "mall") -> toTitleCaseReason(text).ifBlank { "Shopping" }
            containsAny(lower, "salary", "payroll", "wage") -> "Salary"
            containsAny(lower, "business", "client", "invoice", "freelance") -> "Business"
            containsAny(lower, "gift", "bonus", "reward") -> "Gift"
            containsAny(lower, "atm", "cash withdrawal", "cash out", "cash") -> "Cash"
            else -> null
        }

        if (matchedCategory != null) {
            return PartyAccountResult(
                cleanReason = matchedCategory,
                displayLabel = matchedCategory,
                personName = null,
                maskedAccount = maskedAccount,
                isPersonTransfer = false
            )
        }

        // 5. Treat as Person Name ONLY if person transfer affordance is present and text isn't raw SMS boilerplate
        val isRawSmsBoilerplate = lower.contains("has been ") ||
            lower.contains("have been ") ||
            lower.contains("credited") ||
            lower.contains("debited") ||
            lower.contains("withdrawn") ||
            lower.contains("deposited") ||
            lower.contains("balance") ||
            lower.contains("etb") ||
            lower.contains("birr") ||
            lower.startsWith("your ") ||
            lower.startsWith("you ") ||
            isGreetingCategoryOrReason(text)
        val hasExplicitToFrom = transferToRegex.containsMatchIn(trimmed) ||
            receivedFromRegex.containsMatchIn(trimmed) ||
            simpleFromRegex.containsMatchIn(trimmed) ||
            prefixStripRegex.containsMatchIn(trimmed)
        val hasPersonAffordance = !isRawSmsBoilerplate && (
            hasExplicitToFrom ||
                maskedAccount != null ||
                trimmed.contains(Regex("""(?i)\b(?:from|to|sent|received|transferred|transfer)\b"""))
            )

        if (hasPersonAffordance) {
            val fullPersonName = toTitleCaseReason(text)
            val shortName = fullPersonName.split(" ").firstOrNull { it.isNotBlank() } ?: fullPersonName
            val fullWording = if (type == TransactionType.INCOME) "Received from $fullPersonName" else "Transferred to $fullPersonName"

            return PartyAccountResult(
                cleanReason = fullWording,
                displayLabel = shortName,
                personName = fullPersonName,
                maskedAccount = maskedAccount,
                isPersonTransfer = true
            )
        }

        // 6. Otherwise custom reason category (e.g. "Gym Membership", "Cinema")
        val customName = toTitleCaseReason(text)
        return PartyAccountResult(
            cleanReason = customName,
            displayLabel = customName,
            personName = null,
            maskedAccount = maskedAccount,
            isPersonTransfer = false
        )
    }

    /**
     * Strips all prefixes and digit runs returning name-only label everywhere.
     */
    fun stripReasonLabelPrefixesAndDigits(raw: String?, type: TransactionType = TransactionType.EXPENSE): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals(CATEGORY_NOT_FOUND, ignoreCase = true)) {
            return CATEGORY_NOT_FOUND
        }
        val party = extractPartyAndAccount(trimmed, type)
        return party.displayLabel
    }

    fun isLegacyPaymentNatureCategory(name: String?): Boolean {
        val clean = name?.trim()?.lowercase(Locale.US) ?: return false
        return clean in legacyPaymentNatureNames
    }

    /**
     * Classifies a reason string + transaction type into a canonical reason category with NAME-ONLY.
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
            val party = extractPartyAndAccount(cleanedReason, type)
            if (party.isPersonTransfer && party.personName != null) {
                return ReasonCategoryResult(
                    name = party.displayLabel,
                    type = type,
                    iconKey = if (type == TransactionType.INCOME) "received" else "transfer",
                    colorHex = colorForDynamicLabel(party.personName, if (type == TransactionType.INCOME) 0xFF10B981 else 0xFFA855F7),
                    isCustom = true,
                    personName = party.personName,
                    baseCategoryName = if (type == TransactionType.INCOME) CATEGORY_RECEIVED_GENERIC else CATEGORY_TRANSFER_GENERIC,
                    fullDetailWording = party.cleanReason,
                    maskedAccount = party.maskedAccount
                )
            }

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

            // Custom user-typed or specific reason -> clean label without prefix
            val customLabel = party.displayLabel.ifBlank {
                toTitleCaseReason(
                    cleanedReason.replace(leadingPaidForRegex, "").trim().ifBlank { cleanedReason }
                )
            }
            if (customLabel.isNotEmpty() && !customLabel.equals(CATEGORY_NOT_FOUND, ignoreCase = true)) {
                classifyFromText(customLabel, type)?.let { return it }
                return customCategoryMeta(customLabel, type)
            }
        }

        // 2. If reason text was blank, inspect SMS body preview for keywords or party
        val cleanedBody = stripLeadingGreetings(bodyPreview.trim())
        if (cleanedBody.isNotEmpty() && !isGreetingCategoryOrReason(cleanedBody)) {
            classifyFromText(cleanedBody, type)?.let { return it }
            val explicitTarget = receivedFromRegex.find(cleanedBody)?.groupValues?.getOrNull(1)
                ?: transferToRegex.find(cleanedBody)?.groupValues?.getOrNull(1)
            if (explicitTarget != null) {
                val partyFromBody = extractPartyAndAccount(cleanedBody, type)
                if (partyFromBody.isPersonTransfer && partyFromBody.personName != null) {
                    return ReasonCategoryResult(
                        name = partyFromBody.displayLabel,
                        type = type,
                        iconKey = if (type == TransactionType.INCOME) "received" else "transfer",
                        colorHex = colorForDynamicLabel(partyFromBody.personName, if (type == TransactionType.INCOME) 0xFF10B981 else 0xFFA855F7),
                        isCustom = true,
                        personName = partyFromBody.personName,
                        baseCategoryName = if (type == TransactionType.INCOME) CATEGORY_RECEIVED_GENERIC else CATEGORY_TRANSFER_GENERIC,
                        fullDetailWording = partyFromBody.cleanReason,
                        maskedAccount = partyFromBody.maskedAccount
                    )
                }
            }
        }

        // 3. Preserve valid non-legacy, non-greeting category
        if (cleanedFallback.isNotEmpty() &&
            !isLegacyPaymentNatureCategory(cleanedFallback) &&
            !isGreetingCategoryOrReason(cleanedFallback) &&
            !cleanedFallback.equals(CATEGORY_NOT_FOUND, ignoreCase = true)
        ) {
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
     * and greeting-polluted rows (e.g. "Dear") cleanly resolve without losing user edits.
     */
    fun resolveForTransaction(item: TransactionWithCategory): ReasonCategoryResult {
        val tx = item.transaction
        val cat = item.category
        val party = if (tx.note.isNotBlank()) extractPartyAndAccount(tx.note, tx.type) else null
        val masked = tx.counterpartyAccountMasked ?: party?.maskedAccount

        val hasGreetingCategory = isGreetingCategoryOrReason(cat?.name) || isGreetingCategoryOrReason(tx.title)
        if (tx.isCategoryPinned && cat != null && !hasGreetingCategory) {
            return ReasonCategoryResult(
                name = cat.name,
                type = cat.type,
                iconKey = cat.iconKey,
                colorHex = cat.colorHex,
                isCustom = !cat.isDefault,
                personName = party?.takeIf { it.isPersonTransfer }?.personName,
                fullDetailWording = party?.takeIf { it.isPersonTransfer }?.cleanReason,
                maskedAccount = masked
            )
        }

        val classified = classify(
            reason = tx.note,
            type = tx.type,
            fallbackCategoryName = (cat?.name ?: tx.title).takeUnless { isGreetingCategoryOrReason(it) },
            source = tx.source
        )
        return if (cat != null && !hasGreetingCategory && cat.name.equals(classified.name, ignoreCase = true)) {
            classified.copy(
                iconKey = cat.iconKey,
                colorHex = cat.colorHex,
                isCustom = !cat.isDefault
            )
        } else {
            classified
        }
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
            val hasGreetingPollutedFields = isGreetingCategoryOrReason(currentCatName) ||
                isGreetingCategoryOrReason(tx.title) ||
                isGreetingCategoryOrReason(tx.note)
            if (tx.isCategoryPinned && !hasGreetingPollutedFields) continue

            val shouldInspect = hasGreetingPollutedFields ||
                tx.source == TransactionSource.SMS ||
                isLegacyPaymentNatureCategory(currentCatName) ||
                tx.note.isNotBlank() ||
                tx.counterpartyAccountMasked == null
            if (!shouldInspect) continue

            val resolved = resolveForTransaction(item)
            val party = extractPartyAndAccount(tx.note, tx.type)
            val noteHasDigits = tx.note.any { it.isDigit() }
            val cleanNote = when {
                isGreetingCategoryOrReason(tx.note) -> ""
                noteHasDigits && party.isPersonTransfer -> party.cleanReason
                else -> sanitizeReasonInput(tx.note).ifEmpty { tx.note }
            }
            val needsNoteClean = cleanNote != tx.note && (noteHasDigits || isGreetingCategoryOrReason(tx.note))
            val needsAccountUpdate = party.maskedAccount != null && tx.counterpartyAccountMasked != party.maskedAccount

            val alreadyMatches = currentCatName.equals(resolved.name, ignoreCase = true) &&
                tx.title.equals(resolved.name, ignoreCase = true) &&
                !needsNoteClean &&
                !needsAccountUpdate &&
                !hasGreetingPollutedFields
            if (!alreadyMatches) {
                val updatedTx = tx.copy(
                    note = if (needsNoteClean) cleanNote else tx.note,
                    isCategoryPinned = if (hasGreetingPollutedFields) false else tx.isCategoryPinned,
                    counterpartyAccountMasked = party.maskedAccount ?: tx.counterpartyAccountMasked
                )
                updates.add(updatedTx to resolved)
            }
        }
        return updates
    }

    fun sanitizeReasonInput(raw: String?): String {
        val collapsed = raw?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (collapsed.isEmpty()) return ""
        val stripped = stripLeadingGreetings(collapsed)
        if (stripped.isEmpty()) return ""
        val lower = stripped.lowercase(Locale.US)
        if (lower == "not found" || lower == "reason: not found" || lower == "unknown" || lower == "n/a") {
            return ""
        }
        if (isGreetingCategoryOrReason(stripped)) {
            return ""
        }
        return stripped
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
                    val party = extractPartyAndAccount(text, TransactionType.INCOME)
                    if (party.isPersonTransfer && party.personName != null) {
                        return ReasonCategoryResult(
                            name = party.displayLabel,
                            type = TransactionType.INCOME,
                            iconKey = "received",
                            colorHex = colorForDynamicLabel(party.personName, 0xFF10B981),
                            isCustom = true,
                            personName = party.personName,
                            baseCategoryName = CATEGORY_RECEIVED_GENERIC,
                            fullDetailWording = party.cleanReason,
                            maskedAccount = party.maskedAccount
                        )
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

            lower.contains("lunch") ->
                customCategoryMeta("Lunch", TransactionType.EXPENSE)

            lower.contains("breakfast") ->
                customCategoryMeta("Breakfast", TransactionType.EXPENSE)

            lower.contains("dinner") ->
                customCategoryMeta("Dinner", TransactionType.EXPENSE)

            containsAny(lower, "food", "restaurant", "bakery", "snack", "meal", "hotel", "injera", "shiro", "burger", "pizza", "tea") ->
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
                val party = extractPartyAndAccount(text, TransactionType.EXPENSE)
                if (party.isPersonTransfer && party.personName != null) {
                    return ReasonCategoryResult(
                        name = party.displayLabel,
                        type = TransactionType.EXPENSE,
                        iconKey = "transfer",
                        colorHex = colorForDynamicLabel(party.personName, 0xFFA855F7),
                        isCustom = true,
                        personName = party.personName,
                        baseCategoryName = CATEGORY_TRANSFER_GENERIC,
                        fullDetailWording = party.cleanReason,
                        maskedAccount = party.maskedAccount
                    )
                }
                if (lower.contains("transfer to") || lower == "transfer" || lower == "sent to" || lower == "sent") {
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
