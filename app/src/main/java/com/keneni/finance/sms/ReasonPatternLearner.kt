package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import java.util.Locale
import kotlin.math.abs

data class ReasonPatternDraft(
    val providerKey: String,
    val senderPattern: String,
    val direction: TransactionType,
    val signatureTokens: List<String>,
    val merchantOrCounterparty: String,
    val minAmount: Double?,
    val maxAmount: Double?,
    val canSaveAsAlwaysRule: Boolean
)

/**
 * Pure Kotlin learner & matcher for user-taught transaction reason patterns.
 *
 * Privacy & safety rules:
 * - Never stores raw SMS text, unmasked phone numbers, or full account numbers.
 * - Never creates a rule bound solely to a generic bank/channel word (Telebirr, CBE, Awash, ATM, Bank).
 * - Requires >= 2 distinctive non-generic tokens (or 1 distinctive token + masked counterparty tail).
 * - Never overrides USER_EDITED or pinned transactions.
 */
object ReasonPatternLearner {

    private val urlRegex = Regex("""(?i)\b(?:https?://|www\.)\S+|\b[a-z0-9.-]+\.(?:com|et|org|net|gov)/\S*""")
    private val balanceClauseRegex = Regex(
        """(?i)(?:\byour\s+)?(?:\b(?:available|current|remaining|account|new)\s+)?\bbalance\b(?:[^.;\n]|\.(?=\d))*|\bbal\s*[:=](?:[^.;\n]|\.(?=\d))*|ቀሪ\s*ሂሳብ(?:[^.;\n]|\.(?=\d))*|(?:haftee|balansii)(?:[^.;\n]|\.(?=\d))*"""
    )
    private val refClauseRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*[A-Z0-9\-]{4,28}\b"""
    )
    private val numberOrPhoneRegex = Regex("""(?:\+?251[\d\s\-]{7,12}|\b0[79][\d\s\-]{7,10}\b|\b[\d,.*Xx•]{3,}\b)""")

    private val stopWords = setOf(
        "you", "your", "yours", "we", "our", "the", "a", "an", "and", "or", "for", "from", "to", "at",
        "in", "on", "of", "by", "via", "with", "is", "was", "were", "has", "have", "been", "be",
        "dear", "customer", "valued", "selam", "akkam", "jirtu", "hello", "hi", "greetings",
        "account", "acct", "acc", "wallet", "mobile", "phone", "number", "no", "id", "branch",
        "etb", "birr", "br", "qarshii", "amount", "credited", "debited", "received", "transferred",
        "transfer", "deposited", "deposit", "withdrawn", "withdrew", "paid", "payment", "sent",
        "deducted", "purchased", "purchase", "service", "charge", "fee", "commission", "tax", "vat",
        "balance", "available", "current", "remaining", "new", "ref", "reference", "txn", "transaction",
        "thank", "thanks", "please", "date", "time", "today", "successfully", "completed", "success"
    )

    fun normalizeProviderKey(paymentMethodOrSender: String?): String {
        val raw = paymentMethodOrSender?.trim().orEmpty()
        if (raw.isEmpty()) return "UNKNOWN"
        ProviderRegistry.inferByPaymentMethod(raw)?.let { return it.accountKey }
        ProviderRegistry.matchExactSender(raw)?.let { return it.accountKey }
        return raw.uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_").trim('_').ifEmpty { "UNKNOWN" }
    }

    fun extractSignatureTokens(
        bodyPreviewOrNote: String?,
        counterpartyMasked: String? = null
    ): List<String> {
        val strippedGreeting = ReasonCategoryClassifier.stripLeadingGreetings(bodyPreviewOrNote.orEmpty())
        val scrubbed = strippedGreeting
            .replace(urlRegex, " ")
            .replace(balanceClauseRegex, " ")
            .replace(refClauseRegex, " ")
            .replace(numberOrPhoneRegex, " ")

        val words = scrubbed
            .lowercase(Locale.US)
            .split(Regex("[^\\p{L}0-9]+"))
            .map { it.trim() }
            .filter { token ->
                token.length >= 3 &&
                    token !in stopWords &&
                    !token.all(Char::isDigit) &&
                    !ProviderRegistry.isGenericChannelToken(token)
            }
            .distinct()
            .take(8)
            .toMutableList()

        val tailDigits = counterpartyMasked?.filter(Char::isDigit)?.takeLast(4).orEmpty()
        if (tailDigits.length >= 4) {
            words.add("acct_$tailDigits")
        }
        return words.distinct()
    }

    fun buildPatternDraft(
        providerKey: String,
        rawSender: String,
        direction: TransactionType,
        bodyPreviewOrNote: String?,
        amount: Double,
        counterpartyMasked: String? = null,
        includeAmountRange: Boolean = false
    ): ReasonPatternDraft {
        val normProvider = normalizeProviderKey(providerKey)
        val tokens = extractSignatureTokens(bodyPreviewOrNote, counterpartyMasked)
        val nonAcctTokens = tokens.filterNot { it.startsWith("acct_") }
        val hasCounterpartyTail = tokens.any { it.startsWith("acct_") }
        val canSave = nonAcctTokens.size >= 2 || (nonAcctTokens.isNotEmpty() && hasCounterpartyTail)

        val merchantHint = nonAcctTokens.take(3).joinToString(" ")
        val minAmt = if (includeAmountRange && amount > 0.0) (amount * 0.70).coerceAtLeast(1.0) else null
        val maxAmt = if (includeAmountRange && amount > 0.0) amount * 1.35 else null

        return ReasonPatternDraft(
            providerKey = normProvider,
            senderPattern = ProviderRegistry.normalizeSenderToken(rawSender),
            direction = direction,
            signatureTokens = tokens,
            merchantOrCounterparty = merchantHint,
            minAmount = minAmt,
            maxAmount = maxAmt,
            canSaveAsAlwaysRule = canSave
        )
    }

    fun toEntity(
        draft: ReasonPatternDraft,
        userReason: String,
        targetCategoryName: String
    ): LearnedReasonPatternEntity {
        val now = System.currentTimeMillis()
        return LearnedReasonPatternEntity(
            providerKey = draft.providerKey,
            senderPattern = draft.senderPattern,
            direction = draft.direction,
            signatureTokens = draft.signatureTokens.joinToString("|"),
            merchantOrCounterparty = draft.merchantOrCounterparty,
            minAmount = draft.minAmount,
            maxAmount = draft.maxAmount,
            targetReason = userReason.trim(),
            targetCategoryName = targetCategoryName.trim(),
            matchCount = 1,
            createdAt = now,
            updatedAt = now
        )
    }

    fun findBestMatch(
        providerKey: String,
        direction: TransactionType,
        bodyPreviewOrNote: String?,
        amount: Double,
        counterpartyMasked: String? = null,
        patterns: List<LearnedReasonPatternEntity>
    ): LearnedReasonPatternEntity? {
        if (patterns.isEmpty()) return null
        val normProvider = normalizeProviderKey(providerKey)
        val candidateTokens = extractSignatureTokens(bodyPreviewOrNote, counterpartyMasked).toSet()
        if (candidateTokens.isEmpty()) return null

        var bestPattern: LearnedReasonPatternEntity? = null
        var bestScore = 0.0

        for (pattern in patterns) {
            if (pattern.direction != direction) continue
            val patProvider = normalizeProviderKey(pattern.providerKey)
            if (patProvider != "UNKNOWN" && patProvider != normProvider) continue

            if (pattern.minAmount != null && amount < pattern.minAmount) continue
            if (pattern.maxAmount != null && amount > pattern.maxAmount) continue

            val patTokens = pattern.signatureTokens
                .split('|')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !ProviderRegistry.isGenericChannelToken(it) }
                .toSet()
            if (patTokens.isEmpty()) continue

            val nonAcctPat = patTokens.filterNot { it.startsWith("acct_") }
            val hasAcctMatch = patTokens.any { it.startsWith("acct_") && it in candidateTokens }
            val nonAcctOverlap = nonAcctPat.count { it in candidateTokens }

            // Guard against accidental broad matching
            val qualifies = when {
                nonAcctPat.size >= 2 -> nonAcctOverlap >= 2 || (nonAcctOverlap >= 1 && hasAcctMatch)
                nonAcctPat.size == 1 -> nonAcctOverlap == 1 && hasAcctMatch
                else -> false
            }
            if (!qualifies) continue

            var score = nonAcctOverlap * 10.0 + (if (hasAcctMatch) 8.0 else 0.0)
            if (pattern.minAmount != null && pattern.maxAmount != null) {
                val mid = (pattern.minAmount + pattern.maxAmount) / 2.0
                if (abs(amount - mid) <= mid * 0.2) score += 2.0
            }
            if (score > bestScore) {
                bestScore = score
                bestPattern = pattern
            }
        }
        return bestPattern
    }

    fun findMatchingPastLowConfidenceTransactions(
        pattern: LearnedReasonPatternEntity,
        transactions: List<TransactionWithCategory>,
        excludeTransactionId: Long? = null
    ): List<TransactionWithCategory> {
        return transactions.filter { item ->
            val tx = item.transaction
            if (excludeTransactionId != null && tx.id == excludeTransactionId) return@filter false
            if (tx.type != pattern.direction) return@filter false
            if (tx.isCategoryPinned || tx.isNoteUserEdited) return@filter false
            if (tx.reasonSource == TransactionEntity.REASON_SOURCE_USER_EDITED) return@filter false

            val catName = item.category?.name ?: tx.title
            val isNeedsReason = catName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                catName.equals(ReasonCategoryClassifier.CATEGORY_TRANSFER_GENERIC, ignoreCase = true) ||
                catName.equals(ReasonCategoryClassifier.CATEGORY_RECEIVED_GENERIC, ignoreCase = true) ||
                tx.reasonConfidence == TransactionEntity.REASON_CONFIDENCE_NONE ||
                tx.reasonConfidence == TransactionEntity.REASON_CONFIDENCE_LOW
            if (!isNeedsReason) return@filter false

            val matched = findBestMatch(
                providerKey = tx.paymentMethod,
                direction = tx.type,
                bodyPreviewOrNote = tx.note.ifBlank { tx.title },
                amount = tx.amount,
                counterpartyMasked = tx.counterpartyAccountMasked,
                patterns = listOf(pattern)
            )
            matched != null
        }
    }
}
