package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

enum class SmsBankSender(val displayName: String) {
    TELEBIRR("Telebirr"),
    CBE("CBE"),
    AWASH("Awash"),
    BOA("BOA")
}

fun SmsBankSender.accountDisplayName(): String = displayName

data class CustomAccountMatchSpec(
    val accountKey: String,
    val displayName: String,
    val senderPatterns: List<String>,
    val iconKey: String = "bank",
    val colorHex: Long = 0xFF0EA5E9L
)

data class ParsedSmsIncome(
    val sender: SmsBankSender,
    val rawSender: String,
    val amount: Double,
    val dateEpochMillis: Long,
    val referenceId: String?,
    val dedupeKey: String,
    val bodyPreview: String,
    val reason: String = "",
    val counterpartyAccountMasked: String? = null,
    val counterpartyBank: String? = null,
    val reasonConfidence: String = TransactionEntity.REASON_CONFIDENCE_HIGH,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null,
    val customIconKey: String? = null,
    val customColorHex: Long? = null
) {
    val canonicalAccountKey: String get() = customAccountKey ?: sender.name
    val accountDisplayName: String get() = customDisplayName ?: sender.displayName
    val isCustomAccount: Boolean get() = customAccountKey != null
}

data class DetectedAccountBalance(
    val sender: SmsBankSender,
    val balance: Double,
    val dateEpochMillis: Long,
    val snippet: String = "",
    val reason: String = "",
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null,
    val simProfileId: Long = 1L,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null,
    val customIconKey: String? = null,
    val customColorHex: Long? = null,
    val balanceMessageDateMillis: Long = dateEpochMillis,
    val postAnchorAdjustmentCount: Int = 0,
    val postAnchorDelta: Double = 0.0
) {
    val canonicalAccountKey: String get() = customAccountKey ?: sender.name
    val accountDisplayName: String get() = customDisplayName ?: sender.displayName
    val isCustomAccount: Boolean get() = customAccountKey != null
}

data class AccountBalancePoint(
    val sender: SmsBankSender,
    val balance: Double,
    val dateEpochMillis: Long,
    val reason: String = "",
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null
) {
    val canonicalAccountKey: String get() = customAccountKey ?: sender.name
}

data class ParsedSmsMovement(
    val sender: SmsBankSender,
    val rawSender: String,
    val amount: Double,
    val isIncoming: Boolean,
    val dateEpochMillis: Long,
    val referenceId: String?,
    val dedupeKey: String,
    val reason: String = "",
    val bodyPreview: String = "",
    val counterpartyAccountMasked: String? = null,
    val counterpartyBank: String? = null,
    val reasonConfidence: String = TransactionEntity.REASON_CONFIDENCE_HIGH,
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null,
    val customIconKey: String? = null,
    val customColorHex: Long? = null,
    val reportedBalance: Double? = null
) {
    val canonicalAccountKey: String get() = customAccountKey ?: sender.name
    val accountDisplayName: String get() = customDisplayName ?: sender.displayName
    val isCustomAccount: Boolean get() = customAccountKey != null
}

data class AccountMovement(
    val sender: SmsBankSender,
    val amount: Double,
    val isIncoming: Boolean,
    val dateEpochMillis: Long,
    val reason: String = "",
    val referenceId: String? = null,
    val dedupeKey: String = "",
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null,
    val counterpartyBank: String? = null,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null
) {
    val canonicalAccountKey: String get() = customAccountKey ?: sender.name
    val accountDisplayName: String get() = customDisplayName ?: sender.displayName
}

data class RawSmsMessage(
    val address: String?,
    val body: String?,
    val dateEpochMillis: Long,
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null
)

data class ParsedAccountHistory(
    val latestBalances: List<DetectedAccountBalance>,
    val balanceHistory: Map<SmsBankSender, List<AccountBalancePoint>>,
    val recentMovements: Map<SmsBankSender, List<AccountMovement>>,
    val allMovements: List<ParsedSmsMovement> = emptyList(),
    val customBalanceHistory: Map<String, List<AccountBalancePoint>> = emptyMap(),
    val customRecentMovements: Map<String, List<AccountMovement>> = emptyMap()
)

private data class ResolvedSmsProvider(
    val allowlisted: SmsBankSender?,
    val customMatch: CustomAccountMatchSpec?
) {
    val isMatched: Boolean get() = allowlisted != null || customMatch != null
    val accountKey: String get() = customMatch?.accountKey ?: allowlisted!!.name
}

private data class ReasonExtraction(
    val reason: String,
    val counterpartyBank: String? = null,
    val confidence: String = TransactionEntity.REASON_CONFIDENCE_NONE
)

/**
 * Pure Kotlin local SMS alert parser for allowlisted + ProviderRegistry Ethiopian banks/wallets
 * + user-registered custom bank senders.
 * Zero network calls, zero AI/cloud APIs, and zero Android framework dependencies.
 */
object LocalSmsTransactionParser {

    const val MAX_REASON_LENGTH = 60

    private val incomingKeywords = listOf(
        "received",
        "credited",
        "credited by",
        "credited of",
        "credit of",
        "credit alert",
        "credit:",
        "has been credited",
        "is credited",
        "added to your",
        "deposited",
        "deposit of",
        "transferred to your",
        "transferred to you",
        "interest credited",
        "interest of",
        "inward",
        "cash in",
        "cash-in",
        "refunded",
        "ገብቷል",
        "ተቀምጧል",
        "galii",
        "kuufame",
        "fudhatame"
    )

    private val primaryCreditRegex = Regex(
        """(?i)\b(?:cr\.?\s*(?:etb|birr|br\.?|[0-9])|credit\s*(?:alert|of|:|=))\b"""
    )

    private val failureOrReversalKeywords = listOf(
        "reversed",
        "reversal",
        "failed",
        "unsuccessful",
        "cancelled",
        "canceled",
        "declined",
        "rejected",
        "refunded back",
        "could not be completed",
        "unable to",
        "not credited",
        "error occurred"
    )

    private val strictOtpKeywords = listOf(
        "otp",
        "verification code",
        "verify code",
        "one time password",
        "one-time password",
        "one time pin",
        "pin is",
        "passcode",
        "2fa",
        "security code",
        "ማረጋገጫ ኮድ",
        "የማረጋገጫ ኮድ",
        "koodii mirkaneessaa"
    )

    private val shareWarningKeywords = listOf(
        "do not share",
        "don't share",
        "never share"
    )

    private val promoKeywords = listOf(
        "promo",
        "promotion",
        "discount",
        "% off",
        "win ",
        "winner",
        "jackpot",
        "lottery",
        "raffle",
        "unsubscribe",
        "special offer",
        "apply for loan",
        "loan offer",
        "ፕሮሞ",
        "ቅናሽ",
        "ሽልማት"
    )

    private val primaryDebitRegex = Regex(
        """(?i)\b(?:your\s+(?:account|a/c|acct|wallet)\s+(?:has\s+been\s+|was\s+|is\s+)?(?:debited|deducted)|(?:has\s+been\s+|was\s+)?debited\s+(?:with|for|by|from)|debit\s+(?:alert|of)|withdrawn|withdrew|transferred\s+from\s+your|you\s+(?:have\s+)?(?:transferred|sent|paid|purchased|bought|recharged)|paid\s+(?:etb|birr|br|to|for)|payment\s+of|purchase\s+of|cash\s*out)\b|ተወስዷል|ተላልፏል|ተከፍሏል|\b(?:baasii|ergame|kaffalame)\b"""
    )

    private val outgoingKeywords = listOf(
        "debited",
        "debit alert",
        "debit of",
        "withdrawn",
        "withdrew",
        "transferred from your",
        "you transferred",
        "you have transferred",
        "you have sent",
        "you sent",
        "sent etb",
        "sent birr",
        "paid to",
        "paid for",
        "you paid",
        "paid etb",
        "paid birr",
        "payment of",
        "purchase of",
        "purchased",
        "bought",
        "deducted",
        "cash out",
        "cash-out",
        "airtime",
        "internet",
        "package",
        "service charge",
        "recharged",
        "ተወስዷል",
        "ተላልፏል",
        "ተከፍሏል",
        "baasii",
        "ergame",
        "kaffalame"
    )

    private val verbAmountRegex = Regex(
        """(?i)\b(?:credited\s+(?:with|by|of)|credit\s+(?:of|alert\s*:?|[:=])|credited|debited\s+(?:with|by|of|for)|debit\s+(?:of|alert\s*:?|[:=])|debited|received|deposited|deposit\s+of|interest\s+of|transferred|paid|sent|withdrawn|withdrew|purchased|deducted|cr\.?|dr\.?|galii|baasii)\s+(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val prefixCurrencyRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?|ብር|Qarshii)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val suffixCurrencyRegex = Regex(
        """(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)"""
    )

    private val referenceRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*([A-Z0-9]{5,24})\b"""
    )

    private val urlRegex = Regex("""(?i)\b(?:https?://|www\.)\S+|\b[a-z0-9.-]+\.(?:com|et|org|net|gov)/\S*""")
    private val balanceClauseRegex = Regex(
        """(?i)(?:\byour\s+)?(?:\b(?:available|avail\.?|current|cur\.?|remaining|rem\.?|account|acc\.?|a/c|net|ledger|new)\s+)?\bbal(?:ance)?\.?(?:\s*(?:is|of)|[:=]|\s+(?:etb|birr|br\.?|\d))(?:[^.;\n]|\.(?=\d))*|ቀሪ\s*ሂሳብ(?:[^.;\n]|\.(?=\d))*|(?:haftee|balansii)(?:[^.;\n]|\.(?=\d))*"""
    )
    private val refClauseRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*[A-Z0-9\-]{4,28}\b"""
    )
    private val unmaskedPhoneParenRegex = Regex("""\(\s*(?:\+?251|0)?\d[\d\s\-]{6,16}\s*\)""")
    private val unmaskedNumberRegex = Regex("""(?:\+?251\d{8,10}\b|\b0[79]\d{8}\b|\b\d{7,20}\b)""")
    private val dateTimeTailRegex = Regex(
        """(?i)\b(?:on|at)\s+\d{1,4}[-/]\d{1,2}[-/]\d{1,4}(?:\s+(?:at\s+)?\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AP]M)?)?.*$|\bat\s+\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AP]M)?.*$"""
    )
    private val trailingNoiseClauseRegex = Regex(
        """(?i)\b(?:via\s+pos|via\s+mobile|via\s+app|via\s+ussd|via\s+telebirr|via\s+cbe|using\s+.*|with\s+(?:ref|tx|id|account|etb|birr|br)\b.*|service\s+charge\b.*|transaction\s+fee\b.*|thank\s+you\b.*|visit\s+.*|for\s+more\s+info.*|if\s+you\s+did\s+not.*)$"""
    )
    private val currencyAmountRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?|ብር|Qarshii)\s*[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|(?:ETB|Birr|Br\.?|ብር|Qarshii)\s*[0-9]+(?:\.[0-9]{1,2})?|[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)|[0-9]+(?:\.[0-9]{1,2})?\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)"""
    )
    private val emptyParensRegex = Regex("""\(\s*[,.\-:/]*\s*\)|\[\s*[,.\-:/]*\s*]""")

    private val explicitReasonRegex = Regex(
        """(?i)\b(?:reason|remark|narration|purpose|description)\s*(?:is\s+|[:\-]\s*)+((?:[^.;\n]|\.(?=\d))+)"""
    )
    private val merchantPaymentNamedRegex = Regex(
        """(?i)\bmerchant\s+payment\b(?:[^.;\n]|\.(?=\d))*?\b(?:to|at)\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val purchaseAtRegex = Regex(
        """(?i)\b(?:pos\s+)?(?:purchase|purchased|bought)\b(?:[^.;\n]|\.(?=\d))*?\bat\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val transferToRegex = Regex(
        """(?i)\b(?:transferred|transfer|sent)\b(?:[^.;\n]|\.(?=\d))*?\bto\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val receivedFromRegex = Regex(
        """(?i)\b(?:received|credited|deposited|transferred)\b(?:[^.;\n]|\.(?=\d))*?\b(?:from|by)\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val paymentToRegex = Regex(
        """(?i)\b(?:paid|payment)\b(?:[^.;\n]|\.(?=\d))*?\bto\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val paidForRegex = Regex(
        """(?i)\b(?:paid|payment|bill\s+payment|debited|credited|deducted|withdrawn)\b(?:[^.;\n]|\.(?=\d))*?\bfor\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val debitedToRegex = Regex(
        """(?i)\b(?:debited|deducted)\b(?:[^.;\n]|\.(?=\d))*?\bto\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val atmAtLocationRegex = Regex(
        """(?i)\b(?:atm\s+(?:cash\s+)?withdrawal|cash\s+withdrawal(?:\s+at\s+atm)?|withdrawn)\b(?:[^.;\n]|\.(?=\d))*?\bat\s+((?:[^.;,\n]|\.(?=\d))+)"""
    )
    private val serviceChargePrimaryRegex = Regex(
        """(?i)(?:debited|deducted|charged)\b(?:[^.;\n]|\.(?=\d))*?\b(?:service\s*(?:charge|fee)|bank\s*(?:charge|fee)|sms\s*(?:charge|fee)|maintenance\s*fee|commission)|\b(?:monthly\s+)?(?:service\s*(?:charge|fee)|bank\s*(?:charge|fee)|sms\s*(?:charge|fee)|maintenance\s*fee)\s+(?:of\s+)?(?:ETB|Birr|Br\.?)?\s*[0-9.,]+\s*(?:ETB|Birr|Br\.?)?\s*(?:deducted|debited|charged)"""
    )

    private val genericPartyStopWords = setOf(
        "you", "your", "your account", "account", "acc", "acct", "bank", "customer",
        "dear", "dear customer", "dear valued customer", "dear sir", "dear madam",
        "selam", "ሰላም", "akkam", "akkam jirtu", "hello", "hi", "greetings",
        "etb", "birr", "br", "qarshii", "ብር", "mobile", "branch", "wallet",
        "cbe account", "awash account", "telebirr account", "your wallet",
        "your telebirr", "your telebirr account", "your cbe account", "your bank account",
        "account no", "account number", "atm", "merchant", "shop"
    )

    fun matchAllowlistedSender(rawSender: String?): SmsBankSender? =
        ProviderRegistry.matchExactSender(rawSender)?.builtInSender

    fun matchRegisteredCustomSender(
        rawSender: String?,
        customAccounts: List<CustomAccountMatchSpec>
    ): CustomAccountMatchSpec? {
        if (customAccounts.isEmpty()) return null
        val cleaned = UnknownBankDetector.normalizeRawSenderPattern(rawSender)
        val compact = ProviderRegistry.normalizeSenderToken(rawSender)
        if (cleaned.isEmpty() && compact.isEmpty()) return null
        val normalizedKey = UnknownBankDetector.normalizeSenderKey(rawSender)
        return customAccounts.firstOrNull { spec ->
            spec.accountKey.equals(normalizedKey, ignoreCase = true) ||
                spec.senderPatterns.any { pat ->
                    val normPat = UnknownBankDetector.normalizeRawSenderPattern(pat)
                    val compactPat = ProviderRegistry.normalizeSenderToken(pat)
                    (normPat.isNotEmpty() && (cleaned == normPat || cleaned.contains(normPat) || normPat.contains(cleaned))) ||
                        (compactPat.isNotEmpty() && compact == compactPat)
                }
        }
    }

    private fun resolveProvider(
        rawSender: String?,
        body: String?,
        customAccounts: List<CustomAccountMatchSpec>,
        includeAllRegistryBanks: Boolean = true
    ): ResolvedSmsProvider {
        val exactRegistry = ProviderRegistry.matchExactSender(rawSender, body)
        if (exactRegistry?.builtInSender != null) {
            return ResolvedSmsProvider(allowlisted = exactRegistry.builtInSender, customMatch = null)
        }

        val customMatch = matchRegisteredCustomSender(rawSender, customAccounts)
        if (customMatch != null) {
            return ResolvedSmsProvider(allowlisted = null, customMatch = customMatch)
        }

        val registryMatch = ProviderRegistry.matchProvider(rawSender, body)
        if (registryMatch != null) {
            if (registryMatch.spec.builtInSender != null) {
                return ResolvedSmsProvider(allowlisted = registryMatch.spec.builtInSender, customMatch = null)
            }
            if (includeAllRegistryBanks) {
                val matchingUserSpec = customAccounts.firstOrNull {
                    it.accountKey.equals(registryMatch.spec.key, ignoreCase = true) ||
                        it.accountKey.equals("CUSTOM_${registryMatch.spec.key}", ignoreCase = true)
                }
                return ResolvedSmsProvider(
                    allowlisted = null,
                    customMatch = matchingUserSpec ?: ProviderRegistry.toCustomMatchSpec(registryMatch.spec)
                )
            }
        }
        return ResolvedSmsProvider(allowlisted = null, customMatch = null)
    }

    fun extractReason(rawSender: String?, body: String?): String {
        val resolved = resolveProvider(rawSender, body, emptyList(), includeAllRegistryBanks = true)
        if (!resolved.isMatched) return ""
        return extractReasonUnchecked(body).reason
    }

    fun extractRegisteredReason(
        rawSender: String?,
        body: String?,
        customAccounts: List<CustomAccountMatchSpec>
    ): String {
        val resolved = resolveProvider(rawSender, body, customAccounts, includeAllRegistryBanks = true)
        if (!resolved.isMatched) return ""
        return extractReasonUnchecked(body).reason
    }

    private fun isBlockedOtpOrPromo(normalizedBody: String, lower: String): Boolean {
        if (strictOtpKeywords.any { lower.contains(it) }) return true
        if (promoKeywords.any { lower.contains(it) }) return true
        if (shareWarningKeywords.any { lower.contains(it) }) {
            // Only drop "do not share" if there is NO real financial movement + balance/ref
            val hasMovementVerb = incomingKeywords.any { lower.contains(it) } ||
                primaryDebitRegex.containsMatchIn(normalizedBody)
            val hasAmount = extractTransactionAmount(normalizedBody, lower) != null
            val hasAnchor = lower.contains("balance") ||
                lower.contains("bal:") ||
                lower.contains("ቀሪ ሂሳብ") ||
                lower.contains("haftee") ||
                extractReferenceId(normalizedBody) != null
            if (!(hasMovementVerb && hasAmount && hasAnchor)) {
                return true
            }
        }
        return false
    }

    private fun extractReasonUnchecked(body: String?): ReasonExtraction {
        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return ReasonExtraction("")
        if (normalizedBody.isEmpty()) return ReasonExtraction("")

        val lower = normalizedBody.lowercase(Locale.US)
        if (isBlockedOtpOrPromo(normalizedBody, lower)) return ReasonExtraction("")

        return extractReasonFromNormalized(normalizedBody, lower)
    }

    private fun extractReasonFromNormalized(normalizedBody: String, lower: String): ReasonExtraction {
        if (isBlockedOtpOrPromo(normalizedBody, lower)) return ReasonExtraction("")

        val greetingStripped = ReasonCategoryClassifier.stripLeadingGreetings(normalizedBody)
        if (greetingStripped.isEmpty()) return ReasonExtraction("")

        val cleanedText = greetingStripped
            .replace(urlRegex, " ")
            .replace(balanceClauseRegex, ". ")
            .replace(refClauseRegex, " ")
            .replace(unmaskedPhoneParenRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val cleanedLower = cleanedText.lowercase(Locale.US)

        // 1. Explicit Reason / Remark / Narration / Purpose field
        explicitReasonRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = false)
            if (resolved.reason.isNotEmpty()) return resolved
        }

        // 2. Merchant payment with merchant name
        merchantPaymentNamedRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Merchant payment: ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 3. Purchase at shop
        purchaseAtRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Purchase at ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 4. Transfer / Sent to named person, bank, or merchant
        transferToRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Transfer to ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 5. Payment to named entity
        paymentToRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val entityPart = raw.split(Regex("(?i)\\s+for\\s+"), limit = 2).firstOrNull().orEmpty()
            val resolved = resolveCleanReasonFromTarget(entityPart, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Payment to ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 6. Received / Credited / Deposited from named person or company
        receivedFromRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Received from ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 7. Paid / Debited / Credited "for <purpose>"
        paidForRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val rawLower = raw.lowercase(Locale.US)
            when {
                rawLower.contains("atm") || rawLower.contains("cash withdrawal") ->
                    return ReasonExtraction(formatAtmReason(), confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("salary") || rawLower.contains("payroll") || rawLower.contains("ደመወዝ") || rawLower.contains("mindaa") ->
                    return ReasonExtraction("Salary", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("interest") ->
                    return ReasonExtraction("Interest", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("loan") ->
                    return ReasonExtraction("Loan repayment", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                isServiceChargeText(rawLower) ->
                    return ReasonExtraction("Service charge", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("airtime") || rawLower.contains("recharge") || rawLower.contains("top-up") || rawLower.contains("top up") || rawLower.contains("kaardii") ->
                    return ReasonExtraction("Paid for airtime", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("electricity") || rawLower.contains("eeu") || rawLower.contains("power bill") || rawLower.contains("መብራት") || rawLower.contains("ibsaa") ->
                    return ReasonExtraction("Paid for electricity", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("water") || rawLower.contains("aawsa") || rawLower.contains("ውሃ") || rawLower.contains("bishaan") ->
                    return ReasonExtraction("Paid for water", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                rawLower.contains("internet") || rawLower.contains("broadband") || rawLower.contains("wifi") || rawLower.contains("wi-fi") || rawLower.contains("data bundle") || rawLower.contains("data package") || rawLower.contains("interneetii") ->
                    return ReasonExtraction("Paid for internet", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)
                else -> {
                    val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = false)
                    if (resolved.reason.isNotEmpty()) return resolved
                }
            }
        }

        // 7b. Debited / Deducted "to <person or bank>" (common in Awash / Ethiopian bank debit alerts)
        debitedToRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val resolved = resolveCleanReasonFromTarget(raw, isPartyTarget = true)
            if (resolved.reason.isNotEmpty()) {
                val label = if (resolved.counterpartyBank != null && resolved.reason == resolved.counterpartyBank) {
                    resolved.reason
                } else {
                    formatFinalReason("Transfer to ${resolved.reason}")
                }
                return resolved.copy(reason = label)
            }
        }

        // 8. Keyword-based purpose detection (EN / AM / Wellega OM)
        return when {
            cleanedLower.contains("salary") || cleanedLower.contains("payroll") || cleanedLower.contains("ደመወዝ") || cleanedLower.contains("mindaa") ->
                ReasonExtraction("Salary", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("interest") ->
                ReasonExtraction("Interest", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("loan repayment") || cleanedLower.contains("loan payment") ->
                ReasonExtraction("Loan repayment", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("atm") && (cleanedLower.contains("withdraw") || cleanedLower.contains("debit") || cleanedLower.contains("cash")) ->
                ReasonExtraction(formatAtmReason(), confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("cash withdrawal") || cleanedLower.contains("cash out") || cleanedLower.contains("cash-out") ->
                ReasonExtraction("Cash withdrawal", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("airtime") || cleanedLower.contains("recharged") || cleanedLower.contains("top-up") || cleanedLower.contains("top up") || cleanedLower.contains("kaardii") ->
                ReasonExtraction("Airtime", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("electricity") || cleanedLower.contains("power bill") || cleanedLower.contains("መብራት") || cleanedLower.contains("ibsaa") ->
                ReasonExtraction("Electricity", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("water bill") || cleanedLower.contains("water supply") || cleanedLower.contains("ውሃ") || cleanedLower.contains("bishaan") ->
                ReasonExtraction("Water", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("internet bill") || cleanedLower.contains("internet package") || cleanedLower.contains("data bundle") || cleanedLower.contains("data package") || cleanedLower.contains("interneetii") ->
                ReasonExtraction("Internet", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("coffee") || cleanedLower.contains("buna") || cleanedLower.contains("bunna") || cleanedLower.contains("ቡና") ->
                ReasonExtraction("Coffee", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            cleanedLower.contains("merchant payment") ->
                ReasonExtraction("Merchant payment", confidence = TransactionEntity.REASON_CONFIDENCE_LOW)

            cleanedLower.contains("pos purchase") || cleanedLower.contains("pos payment") ->
                ReasonExtraction("POS purchase", confidence = TransactionEntity.REASON_CONFIDENCE_LOW)

            incomingKeywords.none { cleanedLower.contains(it) } && serviceChargePrimaryRegex.containsMatchIn(cleanedText) ->
                ReasonExtraction("Service charge", confidence = TransactionEntity.REASON_CONFIDENCE_HIGH)

            else -> ReasonExtraction("", confidence = TransactionEntity.REASON_CONFIDENCE_NONE)
        }
    }

    private fun resolveCleanReasonFromTarget(raw: String, isPartyTarget: Boolean): ReasonExtraction {
        var cleaned = if (isPartyTarget) sanitizePartyName(raw) else sanitizeCandidate(raw)
        if (cleaned.isEmpty()) return ReasonExtraction("")

        // Separate bank mentions from person/merchant names cleanly
        ProviderRegistry.resolveBankShortLabel(cleaned)?.let { shortBank ->
            return ReasonExtraction(
                reason = formatFinalReason(shortBank),
                counterpartyBank = shortBank,
                confidence = TransactionEntity.REASON_CONFIDENCE_HIGH
            )
        }

        var foundBank: String? = null
        ProviderRegistry.findMentionedBankInText(cleaned)?.let { (shortBank, matchedPhrase) ->
            foundBank = shortBank
            if (matchedPhrase.isNotEmpty()) {
                cleaned = cleaned.replace(matchedPhrase, " ")
                    .replace(Regex("""(?i)\s+(?:at|via|to|on|in|through|bank)\s*$"""), "")
                    .replace(Regex("""\(\s*\)"""), " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                    .trimStart('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', ' ')
                    .trimEnd('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', ' ')
            }
        }

        val finalCandidate = if (isPartyTarget) sanitizePartyName(cleaned) else sanitizeCandidate(cleaned)
        if (finalCandidate.isEmpty()) {
            if (foundBank != null) {
                return ReasonExtraction(
                    reason = formatFinalReason(foundBank!!),
                    counterpartyBank = foundBank,
                    confidence = TransactionEntity.REASON_CONFIDENCE_HIGH
                )
            }
            return ReasonExtraction("")
        }

        return ReasonExtraction(
            reason = formatFinalReason(finalCandidate),
            counterpartyBank = foundBank,
            confidence = TransactionEntity.REASON_CONFIDENCE_HIGH
        )
    }

    private fun isServiceChargeText(lower: String): Boolean =
        lower.contains("service charge") ||
            lower.contains("service fee") ||
            lower.contains("bank charge") ||
            lower.contains("bank fee") ||
            lower.contains("sms charge") ||
            lower.contains("sms fee") ||
            lower.contains("maintenance fee") ||
            lower.contains("commission")

    private fun formatAtmReason(): String = "Cash withdrawal at ATM"

    private fun sanitizePartyName(raw: String): String {
        val cleaned = sanitizeCandidate(raw)
        if (cleaned.isEmpty()) return ""
        val greetingStripped = ReasonCategoryClassifier.stripLeadingGreetings(cleaned)
        if (greetingStripped.isEmpty()) return ""
        if (ReasonCategoryClassifier.isGreetingCategoryOrReason(greetingStripped)) return ""
        val lower = greetingStripped.lowercase(Locale.US)
        if (lower in genericPartyStopWords) return ""
        if (lower.startsWith("your ") || lower.startsWith("account ")) return ""
        if (lower.startsWith("ac ") || lower.startsWith("a/c")) return ""
        val nameOnly = greetingStripped.replace(Regex("""[\d*]+"""), " ").replace(Regex("""\s+"""), " ").trim()
        if (nameOnly.isEmpty() || !nameOnly.any { it.isLetter() }) return ""
        if (ReasonCategoryClassifier.isGreetingCategoryOrReason(nameOnly)) return ""
        return nameOnly
    }

    private fun sanitizeCandidate(raw: String): String {
        var text = raw
            .replace(urlRegex, " ")
            .replace(unmaskedPhoneParenRegex, " ")
            .replace(dateTimeTailRegex, "")
            .replace(trailingNoiseClauseRegex, "")
            .replace(currencyAmountRegex, " ")
            .replace(refClauseRegex, " ")
            .replace(unmaskedNumberRegex, " ")
            .replace(emptyParensRegex, " ")

        text = text.replace(Regex("""(?i)\b(?:account|acct|acc|a/c)\s*(?:no\.?|number|#)?\s*(?=\s|$)"""), " ")
        text = text.replace(Regex("""\b[\d*]{3,}\b"""), " ")
        text = text.replace(Regex("""\b(?:\d+[*]+|[*]+\d+)[\d*]*\b"""), " ")

        text = text
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimStart('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', '[', ']', '"', '\'', ' ')
            .trimEnd('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', '[', ']', '"', '\'', '!', '?', ' ')

        text = text.replace(Regex("""(?i)\s+\b(?:to|at|on|for|from|with|by|via|of|in|the|a|an)$"""), "").trim()

        val hasLetter = text.any { it.isLetter() }
        if (!hasLetter) return ""

        val lower = text.lowercase(Locale.US)
        if (lower.contains("balance") || lower.contains("otp") || lower.contains("http")) return ""

        return text
    }

    private fun formatFinalReason(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        if (collapsed.isEmpty()) return ""

        // Keep short all-caps acronyms like CBE intact
        if (collapsed.length <= 5 && collapsed.all { it.isUpperCase() || !it.isLetter() }) {
            return collapsed
        }

        val capitalized = collapsed.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
        }

        if (capitalized.length <= MAX_REASON_LENGTH) return capitalized

        val slice = capitalized.substring(0, MAX_REASON_LENGTH)
        val lastSpace = slice.lastIndexOf(' ')
        val trimmed = if (lastSpace >= 20) slice.substring(0, lastSpace) else slice
        return trimmed.trimEnd('.', ',', ':', ';', '-', '_', '/', ' ')
    }

    fun parseIncomingAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedSmsIncome? = parseRegisteredIncomingAlert(
        rawSender = rawSender,
        body = body,
        timestampMillis = timestampMillis,
        customAccounts = emptyList(),
        zoneId = zoneId,
        includeAllRegistryBanks = false
    )

    private val isoDateTimeRegex = Regex(
        """\b(20\d{2})[-/](\d{1,2})[-/](\d{1,2})(?:[T\s]+(?:at\s+)?(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*([AP]M))?)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val dmyDateTimeRegex = Regex(
        """\b(\d{1,2})[-/](\d{1,2})[-/](20\d{2})(?:[\s,]+(?:at\s+)?(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*([AP]M))?)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val dMonthYDateTimeRegex = Regex(
        """\b(\d{1,2})[\s\-](Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*[\s\-,]+(20\d{2})(?:[\s,]+(?:at\s+)?(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*([AP]M))?)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val monthDYDateTimeRegex = Regex(
        """\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\s+(\d{1,2}),?\s+(20\d{2})(?:[\s,]+(?:at\s+)?(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*([AP]M))?)?\b""",
        RegexOption.IGNORE_CASE
    )

    private fun parseMonthAbbrev(raw: String): Int? = when (raw.lowercase(Locale.US).take(3)) {
        "jan" -> 1
        "feb" -> 2
        "mar" -> 3
        "apr" -> 4
        "may" -> 5
        "jun" -> 6
        "jul" -> 7
        "aug" -> 8
        "sep" -> 9
        "oct" -> 10
        "nov" -> 11
        "dec" -> 12
        else -> null
    }

    private fun buildCandidateEpochMillis(
        year: Int,
        month: Int,
        day: Int,
        hourRaw: Int?,
        minuteRaw: Int?,
        secondRaw: Int?,
        ampm: String?,
        smsTimestampMillis: Long,
        zoneId: ZoneId
    ): Long? {
        if (year !in 2015..2040 || month !in 1..12 || day !in 1..31) return null
        val localDate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        val hasTime = hourRaw != null && minuteRaw != null
        val smsZoned = runCatching {
            Instant.ofEpochMilli(smsTimestampMillis).atZone(zoneId)
        }.getOrNull() ?: return null
        val candidateMillis = if (hasTime) {
            var hour = hourRaw!!
            val minute = minuteRaw!!
            val second = secondRaw ?: 0
            if (minute !in 0..59 || second !in 0..59) return null
            if (!ampm.isNullOrBlank()) {
                if (hour !in 1..12) return null
                hour = when {
                    ampm.equals("AM", ignoreCase = true) && hour == 12 -> 0
                    ampm.equals("PM", ignoreCase = true) && hour < 12 -> hour + 12
                    else -> hour
                }
            } else if (hour !in 0..23) {
                return null
            }
            runCatching {
                LocalDateTime.of(localDate.year, localDate.monthValue, localDate.dayOfMonth, hour, minute, second)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull() ?: return null
        } else {
            // If date-only matches the SMS receipt calendar day, keep SMS time so intra-day order is preserved.
            if (localDate == smsZoned.toLocalDate()) return null
            runCatching {
                LocalDateTime.of(localDate.year, localDate.monthValue, localDate.dayOfMonth, 12, 0, 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull() ?: return null
        }

        // Plausibility guard: accept delayed SMS up to 30 days old or small clock skew up to +12h;
        // ignore Ethiopian Calendar dates (~7-8 yrs off), future promo dates, or mismatched sample years.
        val diff = candidateMillis - smsTimestampMillis
        val maxPastMs = 30L * 86_400_000L
        val maxFutureMs = 12L * 3_600_000L
        return if (diff in -maxPastMs..maxFutureMs) candidateMillis else null
    }

    /**
     * Resolves the effective timestamp of a bank SMS: prefers the bank transaction date/time written
     * inside the message body when present and plausible relative to SMS receipt time, otherwise
     * falls back to [smsTimestampMillis].
     */
    fun extractEffectiveMessageTimestamp(
        body: String?,
        smsTimestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (body.isNullOrBlank() || smsTimestampMillis <= 0L) return smsTimestampMillis
        val normalized = body.trim().replace(Regex("\\s+"), " ")

        isoDateTimeRegex.find(normalized)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            val h = m.groupValues[4].toIntOrNull()
            val mi = m.groupValues[5].toIntOrNull()
            val s = m.groupValues[6].toIntOrNull()
            val ap = m.groupValues[7].ifBlank { null }
            if (y != null && mo != null && d != null) {
                buildCandidateEpochMillis(y, mo, d, h, mi, s, ap, smsTimestampMillis, zoneId)?.let { return it }
            }
        }

        dmyDateTimeRegex.find(normalized)?.let { m ->
            val p1 = m.groupValues[1].toIntOrNull()
            val p2 = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            val h = m.groupValues[4].toIntOrNull()
            val mi = m.groupValues[5].toIntOrNull()
            val s = m.groupValues[6].toIntOrNull()
            val ap = m.groupValues[7].ifBlank { null }
            if (p1 != null && p2 != null && y != null) {
                // Ethiopian banks predominantly use dd/MM/yyyy; fall back to MM/dd/yyyy only if p2 > 12.
                val (day, month) = if (p2 > 12 && p1 <= 12) p2 to p1 else p1 to p2
                buildCandidateEpochMillis(y, month, day, h, mi, s, ap, smsTimestampMillis, zoneId)?.let { return it }
            }
        }

        dMonthYDateTimeRegex.find(normalized)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = parseMonthAbbrev(m.groupValues[2])
            val y = m.groupValues[3].toIntOrNull()
            val h = m.groupValues[4].toIntOrNull()
            val mi = m.groupValues[5].toIntOrNull()
            val s = m.groupValues[6].toIntOrNull()
            val ap = m.groupValues[7].ifBlank { null }
            if (y != null && mo != null && d != null) {
                buildCandidateEpochMillis(y, mo, d, h, mi, s, ap, smsTimestampMillis, zoneId)?.let { return it }
            }
        }

        monthDYDateTimeRegex.find(normalized)?.let { m ->
            val mo = parseMonthAbbrev(m.groupValues[1])
            val d = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            val h = m.groupValues[4].toIntOrNull()
            val mi = m.groupValues[5].toIntOrNull()
            val s = m.groupValues[6].toIntOrNull()
            val ap = m.groupValues[7].ifBlank { null }
            if (y != null && mo != null && d != null) {
                buildCandidateEpochMillis(y, mo, d, h, mi, s, ap, smsTimestampMillis, zoneId)?.let { return it }
            }
        }

        return smsTimestampMillis
    }

    private val balanceKeywordRegex = Regex(
        """(?i)(?:\b(?:available|avail\.?|current|cur\.?|remaining|rem\.?|account|acc\.?|a/c|net|ledger|your|new)\s+)?\b(?:bal(?:ance|ansii)?|current\s+amount|available\s+amount)\.?(?:\s*\((?:ETB|Birr|Br\.?)\))?(?:\s*(?:is(?:\s+now)?|stands\s+at|of)|[:=\-]|\s+(?:etb|birr|br\.?|ብር|qarshii|\d))"""
    )

    private val balanceAlertRegexes = listOf(
        Regex("""(?i)(?:(?:\b(?:available|avail\.?|current|cur\.?|remaining|rem\.?|account|acc\.?|a/c|net|ledger|your|new)\s+)|\b)bal(?:ance)?\.?(?:\s*\((?:ETB|Birr|Br\.?)\))?\s*(?:is(?:\s+now)?|stands\s+at|of)?\s*[:=\-]?\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)(?:(?:\b(?:available|avail\.?|current|cur\.?|remaining|rem\.?|account|acc\.?|a/c|net|ledger|your|new)\s+)|\b)bal(?:ance)?\.?(?:\s*\((?:ETB|Birr|Br\.?)\))?\s*(?:is(?:\s+now)?|stands\s+at|of)?\s*[:=\-]?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)"""),
        Regex("""(?i)\b(?:current|available|avail\.?)\s+amount\s*(?:is(?:\s+now)?|of)?\s*[:=\-]?\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)\bbal(?:ance|ansii)?\s*[:=\-]\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)(?:ETB|Birr|Br\.?|ብር)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:available|avail\.?|current|cur\.?|remaining|net|ledger)?\s*bal(?:ance)?\b"""),
        Regex("""(?i)ቀሪ\s*ሂሳብ\s*[:=\-]?\s*(?:ETB|Birr|Br\.?|ብር)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር)?\s*ቀሪ\s*ሂሳብ"""),
        Regex("""(?i)(?:haftee(?:\s+herregaa)?|balansii(?:\s+keessan)?)\s*[:=\-]?\s*(?:ETB|Birr|Br\.?|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|Qarshii)?\s*(?:haftee|balansii)""")
    )

    private fun extractBalanceAmountFromNormalized(normalizedBody: String, lower: String): Double? {
        val hasBalanceKeyword = lower.contains("balance") ||
            lower.contains("current amount") ||
            lower.contains("available amount") ||
            balanceKeywordRegex.containsMatchIn(normalizedBody) ||
            lower.contains("haftee") ||
            lower.contains("balansii") ||
            normalizedBody.contains("ቀሪ ሂሳብ")
        if (!hasBalanceKeyword) return null

        for (regex in balanceAlertRegexes) {
            val match = regex.find(normalizedBody)
            if (match != null) {
                val numStr = match.groupValues.getOrNull(1)
                if (!numStr.isNullOrEmpty()) {
                    val amount = parseNumber(numStr)
                    if (amount != null && amount.isFinite() && amount >= 0.0) {
                        return amount
                    }
                }
            }
        }
        return null
    }

    fun parseBalanceAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        subscriptionId: Int? = null,
        simSlotIndex: Int? = null
    ): DetectedAccountBalance? = parseRegisteredBalanceAlert(
        rawSender = rawSender,
        body = body,
        timestampMillis = timestampMillis,
        customAccounts = emptyList(),
        subscriptionId = subscriptionId,
        simSlotIndex = simSlotIndex
    )

    fun parseRegisteredBalanceAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        customAccounts: List<CustomAccountMatchSpec>,
        subscriptionId: Int? = null,
        simSlotIndex: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DetectedAccountBalance? {
        val provider = resolveProvider(rawSender, body, customAccounts, includeAllRegistryBanks = true)
        if (!provider.isMatched) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)

        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (isBlockedOtpOrPromo(normalizedBody, lower)) return null

        val amount = extractBalanceAmountFromNormalized(normalizedBody, lower) ?: return null
        val effectiveDate = extractEffectiveMessageTimestamp(normalizedBody, timestampMillis, zoneId)
        val fingerprint = SimIdentityUtils.extractMaskedAccountFingerprint(provider.allowlisted, normalizedBody)
        val reasonRes = extractReasonFromNormalized(normalizedBody, lower)
        return DetectedAccountBalance(
            sender = provider.allowlisted ?: SmsBankSender.CBE,
            balance = amount,
            dateEpochMillis = effectiveDate,
            snippet = SimIdentityUtils.scrubRawNumbers(normalizedBody.take(160)),
            reason = reasonRes.reason,
            subscriptionId = subscriptionId,
            simSlotIndex = simSlotIndex,
            simFingerprintMasked = fingerprint,
            customAccountKey = provider.customMatch?.accountKey,
            customDisplayName = provider.customMatch?.displayName,
            customIconKey = provider.customMatch?.iconKey,
            customColorHex = provider.customMatch?.colorHex,
            balanceMessageDateMillis = effectiveDate,
            postAnchorAdjustmentCount = 0,
            postAnchorDelta = 0.0
        )
    }

    fun buildDedupeKey(
        sender: SmsBankSender,
        amount: Double,
        timestampMillis: Long,
        referenceId: String?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = buildAccountDedupeKey(
        accountKey = sender.name,
        amount = amount,
        timestampMillis = timestampMillis,
        referenceId = referenceId,
        zoneId = zoneId
    )

    fun buildAccountDedupeKey(
        accountKey: String,
        amount: Double,
        timestampMillis: Long,
        referenceId: String?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val cleanRef = referenceId?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        if (cleanRef != null) {
            return "REF:$accountKey:$cleanRef"
        }
        val localDate = runCatching {
            Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
        }.getOrElse { LocalDate.ofEpochDay(0) }
        val amountKey = String.format(Locale.US, "%.2f", amount)
        val payload = "$accountKey|$amountKey|$localDate"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "HASH:$hex"
    }

    fun buildMovementDedupeKey(
        sender: SmsBankSender,
        isIncoming: Boolean,
        amount: Double,
        timestampMillis: Long,
        referenceId: String?,
        reason: String = ""
    ): String = buildAccountMovementDedupeKey(
        accountKey = sender.name,
        isIncoming = isIncoming,
        amount = amount,
        timestampMillis = timestampMillis,
        referenceId = referenceId,
        reason = reason
    )

    fun buildAccountMovementDedupeKey(
        accountKey: String,
        isIncoming: Boolean,
        amount: Double,
        timestampMillis: Long,
        referenceId: String?,
        reason: String = ""
    ): String {
        val cleanRef = referenceId?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        if (cleanRef != null) {
            return "REF:$accountKey:$cleanRef"
        }
        val dir = if (isIncoming) "IN" else "OUT"
        val amountKey = String.format(Locale.US, "%.2f", amount)
        val epochSecond = timestampMillis / 1000L
        val normReason = reason.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)
        val payload = "$accountKey|$dir|$amountKey|$epochSecond|$normReason"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "MOV:$hex"
    }

    fun parseRegisteredIncomingAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        customAccounts: List<CustomAccountMatchSpec>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeAllRegistryBanks: Boolean = true
    ): ParsedSmsIncome? {
        val provider = resolveProvider(rawSender, body, customAccounts, includeAllRegistryBanks = includeAllRegistryBanks)
        if (!provider.isMatched) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)

        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (isBlockedOtpOrPromo(normalizedBody, lower)) return null

        val hasIncoming = incomingKeywords.any { lower.contains(it) } ||
            primaryCreditRegex.containsMatchIn(normalizedBody)
        if (!hasIncoming) return null

        // Only reject as non-incoming if there is a primary self-debit verb (not merely "service charge" or "airtime" in footnote/remark)
        val hasPrimaryDebit = primaryDebitRegex.containsMatchIn(normalizedBody)
        if (hasPrimaryDebit && !lower.contains("credited") && !lower.contains("deposited") && !lower.contains("received") && !primaryCreditRegex.containsMatchIn(normalizedBody)) {
            return null
        }
        if (lower.contains("transferred to ") &&
            !lower.contains("transferred to your") &&
            !lower.contains("transferred to you") &&
            !lower.contains("credited") &&
            !lower.contains("received")
        ) {
            return null
        }

        val amount = extractTransactionAmount(normalizedBody, lower) ?: return null
        if (!amount.isFinite() || amount <= 0.0) return null

        val accountKey = provider.accountKey
        val referenceId = extractReferenceId(normalizedBody)
        val dedupeKey = buildAccountDedupeKey(
            accountKey = accountKey,
            amount = amount,
            timestampMillis = timestampMillis,
            referenceId = referenceId,
            zoneId = zoneId
        )

        val extracted = extractReasonFromNormalized(normalizedBody, lower)
        val preview = normalizedBody.take(180)
        val cleanPreviewForAccount = ReasonCategoryClassifier.stripLeadingGreetings(normalizedBody)
        val bodyAccount = ReasonCategoryClassifier.extractPartyAndAccount(
            cleanPreviewForAccount,
            TransactionType.INCOME
        ).maskedAccount
        val party = ReasonCategoryClassifier.extractPartyAndAccount(
            extracted.reason,
            TransactionType.INCOME
        )
        val cleanReason = when {
            extracted.reason.isBlank() -> ""
            party.isPersonTransfer && party.personName != null -> party.cleanReason
            else -> extracted.reason
        }
        val finalBank = extracted.counterpartyBank ?: party.counterpartyBank
        return ParsedSmsIncome(
            sender = provider.allowlisted ?: SmsBankSender.CBE,
            rawSender = rawSender?.trim().orEmpty(),
            amount = amount,
            dateEpochMillis = timestampMillis,
            referenceId = referenceId,
            dedupeKey = dedupeKey,
            bodyPreview = preview,
            reason = cleanReason,
            counterpartyAccountMasked = party.maskedAccount ?: bodyAccount,
            counterpartyBank = finalBank,
            reasonConfidence = if (cleanReason.isBlank()) TransactionEntity.REASON_CONFIDENCE_NONE else extracted.confidence,
            customAccountKey = provider.customMatch?.accountKey,
            customDisplayName = provider.customMatch?.displayName,
            customIconKey = provider.customMatch?.iconKey,
            customColorHex = provider.customMatch?.colorHex
        )
    }

    fun parseMovementAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        subscriptionId: Int? = null,
        simSlotIndex: Int? = null
    ): ParsedSmsMovement? = parseRegisteredMovementAlert(
        rawSender = rawSender,
        body = body,
        timestampMillis = timestampMillis,
        customAccounts = emptyList(),
        subscriptionId = subscriptionId,
        simSlotIndex = simSlotIndex
    )

    fun parseRegisteredMovementAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        customAccounts: List<CustomAccountMatchSpec>,
        subscriptionId: Int? = null,
        simSlotIndex: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedSmsMovement? {
        val provider = resolveProvider(rawSender, body, customAccounts, includeAllRegistryBanks = true)
        if (!provider.isMatched) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)
        val effectiveDate = extractEffectiveMessageTimestamp(normalizedBody, timestampMillis, zoneId)
        val accountKey = provider.accountKey
        val smsFingerprint = SimIdentityUtils.extractMaskedAccountFingerprint(provider.allowlisted, normalizedBody)
        val reportedBalance = if (failureOrReversalKeywords.any { lower.contains(it) } || isBlockedOtpOrPromo(normalizedBody, lower)) {
            null
        } else {
            extractBalanceAmountFromNormalized(normalizedBody, lower)
        }

        val incoming = parseRegisteredIncomingAlert(rawSender, body, effectiveDate, customAccounts, zoneId)
        if (incoming != null) {
            val key = buildAccountMovementDedupeKey(
                accountKey = accountKey,
                isIncoming = true,
                amount = incoming.amount,
                timestampMillis = effectiveDate,
                referenceId = incoming.referenceId,
                reason = incoming.reason
            )
            return ParsedSmsMovement(
                sender = provider.allowlisted ?: SmsBankSender.CBE,
                rawSender = rawSender.orEmpty(),
                amount = incoming.amount,
                isIncoming = true,
                dateEpochMillis = effectiveDate,
                referenceId = incoming.referenceId,
                dedupeKey = key,
                reason = incoming.reason,
                bodyPreview = SimIdentityUtils.scrubRawNumbers(incoming.bodyPreview),
                counterpartyAccountMasked = incoming.counterpartyAccountMasked,
                counterpartyBank = incoming.counterpartyBank,
                reasonConfidence = incoming.reasonConfidence,
                subscriptionId = subscriptionId,
                simSlotIndex = simSlotIndex,
                simFingerprintMasked = smsFingerprint,
                customAccountKey = provider.customMatch?.accountKey,
                customDisplayName = provider.customMatch?.displayName,
                customIconKey = provider.customMatch?.iconKey,
                customColorHex = provider.customMatch?.colorHex,
                reportedBalance = reportedBalance
            )
        }

        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (isBlockedOtpOrPromo(normalizedBody, lower)) return null
        if (!outgoingKeywords.any { lower.contains(it) } && !primaryDebitRegex.containsMatchIn(normalizedBody)) return null

        val amount = extractTransactionAmount(normalizedBody, lower) ?: return null
        if (!amount.isFinite() || amount <= 0.0) return null

        val refId = extractReferenceId(normalizedBody)
        val extracted = extractReasonUnchecked(body)
        val bodyAccount = ReasonCategoryClassifier.extractPartyAndAccount(
            ReasonCategoryClassifier.stripLeadingGreetings(normalizedBody),
            TransactionType.EXPENSE
        ).maskedAccount
        val party = ReasonCategoryClassifier.extractPartyAndAccount(
            extracted.reason,
            TransactionType.EXPENSE
        )
        val reason = when {
            extracted.reason.isBlank() -> ""
            party.isPersonTransfer && party.personName != null -> party.cleanReason
            else -> extracted.reason
        }
        val finalBank = extracted.counterpartyBank ?: party.counterpartyBank
        val key = buildAccountMovementDedupeKey(
            accountKey = accountKey,
            isIncoming = false,
            amount = amount,
            timestampMillis = effectiveDate,
            referenceId = refId,
            reason = reason
        )
        val maskedAcct = party.maskedAccount ?: bodyAccount

        return ParsedSmsMovement(
            sender = provider.allowlisted ?: SmsBankSender.CBE,
            rawSender = rawSender.orEmpty(),
            amount = amount,
            isIncoming = false,
            dateEpochMillis = effectiveDate,
            referenceId = refId,
            dedupeKey = key,
            reason = reason,
            bodyPreview = SimIdentityUtils.scrubRawNumbers(normalizedBody.take(160)),
            counterpartyAccountMasked = maskedAcct,
            counterpartyBank = finalBank,
            reasonConfidence = if (reason.isBlank()) TransactionEntity.REASON_CONFIDENCE_NONE else extracted.confidence,
            subscriptionId = subscriptionId,
            simSlotIndex = simSlotIndex,
            simFingerprintMasked = smsFingerprint,
            customAccountKey = provider.customMatch?.accountKey,
            customDisplayName = provider.customMatch?.displayName,
            customIconKey = provider.customMatch?.iconKey,
            customColorHex = provider.customMatch?.colorHex,
            reportedBalance = reportedBalance
        )
    }

    private fun extractTransactionAmount(body: String, lower: String): Double? {
        val balanceMatchIdx = balanceKeywordRegex.find(body)?.range?.first
        val balanceIdx = listOfNotNull(
            balanceMatchIdx,
            lower.indexOf("balance").takeIf { it > 0 },
            lower.indexOf("bal:").takeIf { it > 0 },
            lower.indexOf("bal.").takeIf { it > 0 },
            lower.indexOf("cur bal").takeIf { it > 0 },
            lower.indexOf("avail bal").takeIf { it > 0 },
            lower.indexOf("net bal").takeIf { it > 0 },
            lower.indexOf("ledger bal").takeIf { it > 0 },
            lower.indexOf("ቀሪ ሂሳብ").takeIf { it > 0 },
            lower.indexOf("haftee").takeIf { it > 0 },
            lower.indexOf("balansii").takeIf { it > 0 }
        ).filter { it > 0 }.minOrNull()
        val searchSlice = if (balanceIdx != null) body.substring(0, balanceIdx) else body

        verbAmountRegex.find(searchSlice)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }
        verbAmountRegex.find(body)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }

        prefixCurrencyRegex.find(searchSlice)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }
        suffixCurrencyRegex.find(searchSlice)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }
        return null
    }

    private fun extractReferenceId(body: String): String? {
        val match = referenceRegex.find(body) ?: return null
        val candidate = match.groupValues.getOrNull(1)?.trim()?.uppercase(Locale.US) ?: return null
        return candidate.takeIf { it.any(Char::isDigit) || it.length >= 6 }
    }

    private fun parseNumber(raw: String): Double? =
        raw.replace(",", "").toDoubleOrNull()

    fun parseAccountHistory(messages: List<RawSmsMessage>): ParsedAccountHistory =
        parseAccountHistory(messages, emptyList())

    fun parseAccountHistory(
        messages: List<RawSmsMessage>,
        customAccounts: List<CustomAccountMatchSpec>
    ): ParsedAccountHistory {
        val latestPerAccountKey = linkedMapOf<String, DetectedAccountBalance>()
        val historyMap = mutableMapOf<SmsBankSender, MutableList<AccountBalancePoint>>()
        val customHistoryMap = mutableMapOf<String, MutableList<AccountBalancePoint>>()
        val movementsMap = mutableMapOf<SmsBankSender, MutableList<AccountMovement>>()
        val customMovementsMap = mutableMapOf<String, MutableList<AccountMovement>>()
        val allMovements = mutableListOf<ParsedSmsMovement>()
        val seenKeys = mutableSetOf<String>()

        val sortedDesc = messages
            .map { msg -> msg to extractEffectiveMessageTimestamp(msg.body, msg.dateEpochMillis) }
            .sortedByDescending { it.second }

        for ((msg, effectiveDate) in sortedDesc) {
            val address = msg.address
            val body = msg.body

            val detected = parseRegisteredBalanceAlert(
                rawSender = address,
                body = body,
                timestampMillis = msg.dateEpochMillis,
                customAccounts = customAccounts,
                subscriptionId = msg.subscriptionId,
                simSlotIndex = msg.simSlotIndex
            )
            if (detected != null) {
                val accountKey = detected.canonicalAccountKey
                val existingLatest = latestPerAccountKey[accountKey]
                if (existingLatest == null || detected.dateEpochMillis > existingLatest.dateEpochMillis) {
                    latestPerAccountKey[accountKey] = detected
                }
                val point = AccountBalancePoint(
                    sender = detected.sender,
                    balance = detected.balance,
                    dateEpochMillis = detected.dateEpochMillis,
                    reason = detected.reason,
                    subscriptionId = msg.subscriptionId,
                    simSlotIndex = msg.simSlotIndex,
                    simFingerprintMasked = detected.simFingerprintMasked ?: msg.simFingerprintMasked,
                    customAccountKey = detected.customAccountKey,
                    customDisplayName = detected.customDisplayName
                )
                if (detected.isCustomAccount) {
                    customHistoryMap.getOrPut(accountKey) { mutableListOf() }.add(point)
                } else {
                    historyMap.getOrPut(detected.sender) { mutableListOf() }.add(point)
                }
            }

            val parsedMovement = parseRegisteredMovementAlert(
                rawSender = address,
                body = body,
                timestampMillis = msg.dateEpochMillis,
                customAccounts = customAccounts,
                subscriptionId = msg.subscriptionId,
                simSlotIndex = msg.simSlotIndex
            )
            if (parsedMovement != null && seenKeys.add(parsedMovement.dedupeKey)) {
                allMovements.add(parsedMovement)
                val movementItem = AccountMovement(
                    sender = parsedMovement.sender,
                    amount = parsedMovement.amount,
                    isIncoming = parsedMovement.isIncoming,
                    dateEpochMillis = parsedMovement.dateEpochMillis,
                    reason = parsedMovement.reason,
                    referenceId = parsedMovement.referenceId,
                    dedupeKey = parsedMovement.dedupeKey,
                    subscriptionId = parsedMovement.subscriptionId,
                    simSlotIndex = parsedMovement.simSlotIndex,
                    simFingerprintMasked = parsedMovement.simFingerprintMasked ?: msg.simFingerprintMasked,
                    counterpartyBank = parsedMovement.counterpartyBank,
                    customAccountKey = parsedMovement.customAccountKey,
                    customDisplayName = parsedMovement.customDisplayName
                )
                if (parsedMovement.isCustomAccount) {
                    customMovementsMap.getOrPut(parsedMovement.canonicalAccountKey) { mutableListOf() }.add(movementItem)
                } else {
                    movementsMap.getOrPut(parsedMovement.sender) { mutableListOf() }.add(movementItem)
                }
            }
        }

        val finalHistory = historyMap.mapValues { (_, points) ->
            points.sortedBy { it.dateEpochMillis }.takeLast(30)
        }
        val finalCustomHistory = customHistoryMap.mapValues { (_, points) ->
            points.sortedBy { it.dateEpochMillis }.takeLast(30)
        }

        val finalMovements = movementsMap.mapValues { (_, movements) ->
            movements.sortedByDescending { it.dateEpochMillis }
        }
        val finalCustomMovements = customMovementsMap.mapValues { (_, movements) ->
            movements.sortedByDescending { it.dateEpochMillis }
        }

        return ParsedAccountHistory(
            latestBalances = latestPerAccountKey.values.toList(),
            balanceHistory = finalHistory,
            recentMovements = finalMovements,
            allMovements = allMovements.sortedByDescending { it.dateEpochMillis },
            customBalanceHistory = finalCustomHistory,
            customRecentMovements = finalCustomMovements
        )
    }
}
