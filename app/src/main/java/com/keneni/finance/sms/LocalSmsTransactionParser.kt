package com.keneni.finance.sms

import java.security.MessageDigest
import java.time.Instant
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
    val customColorHex: Long? = null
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
    val subscriptionId: Int? = null,
    val simSlotIndex: Int? = null,
    val simFingerprintMasked: String? = null,
    val customAccountKey: String? = null,
    val customDisplayName: String? = null,
    val customIconKey: String? = null,
    val customColorHex: Long? = null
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

/**
 * Pure Kotlin local SMS alert parser for allowlisted + user-registered Ethiopian bank & mobile money senders.
 * Zero network calls, zero AI/cloud APIs, and zero Android framework dependencies.
 */
object LocalSmsTransactionParser {

    const val MAX_REASON_LENGTH = 60

    private val incomingKeywords = listOf(
        "received",
        "credited",
        "credit alert",
        "deposited",
        "deposit of",
        "transferred to your",
        "transferred to you",
        "inward",
        "ገብቷል",
        "ተቀምጧል",
        "galii",
        "kuufame",
        "fudhatame"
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

    private val otpOrPromoKeywords = listOf(
        "otp",
        "verification code",
        "one time password",
        "one-time password",
        "do not share this code",
        "do not share",
        "don't share",
        "never share",
        "pin is",
        "promo",
        "promotion",
        "discount",
        "win ",
        "dial *",
        "subscribe",
        "bonus",
        "ማረጋገጫ ኮድ",
        "koodii mirkaneessaa"
    )

    private val outgoingKeywords = listOf(
        "debited",
        "debit alert",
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
        """(?i)(?:credited\s+with|credited|received|deposited|deposit\s+of)\s+(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val prefixCurrencyRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val suffixCurrencyRegex = Regex(
        """(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?)"""
    )

    private val referenceRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*([A-Z0-9]{5,24})\b"""
    )

    // Sanitization & Reason Extraction Patterns
    // Note: (?:[^.;\n]|\.(?=\d)) allows decimal dots inside numbers (e.g. 500.00) while stopping at sentence periods.
    private val urlRegex = Regex("""(?i)\b(?:https?://|www\.)\S+|\b[a-z0-9.-]+\.(?:com|et|org|net|gov)/\S*""")
    private val balanceClauseRegex = Regex(
        """(?i)(?:\byour\s+)?(?:\b(?:available|current|remaining|account|new)\s+)?\bbalance\b(?:[^.;\n]|\.(?=\d))*|\bbal\s*[:=](?:[^.;\n]|\.(?=\d))*|ቀሪ\s*ሂሳብ(?:[^.;\n]|\.(?=\d))*"""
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
        """(?i)(?:ETB|Birr|Br\.?)\s*[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|(?:ETB|Birr|Br\.?)\s*[0-9]+(?:\.[0-9]{1,2})?|[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?\s*(?:ETB|Birr|Br\.?)|[0-9]+(?:\.[0-9]{1,2})?\s*(?:ETB|Birr|Br\.?)"""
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
        "telebirr", "cbe", "awash", "awashbank", "boa", "abyssinia",
        "cbe account", "awash account", "telebirr account", "your wallet",
        "your telebirr", "your telebirr account", "your cbe account", "your bank account",
        "account no", "account number", "atm"
    )

    fun matchAllowlistedSender(rawSender: String?): SmsBankSender? {
        val cleaned = rawSender
            ?.trim()
            ?.lowercase(Locale.US)
            ?.replace(Regex("[^a-z0-9]+"), " ")
            ?.trim()
            ?: return null
        if (cleaned.isEmpty()) return null

        return when {
            cleaned == "127" ||
                cleaned.contains("telebirr") ||
                cleaned.contains("ethiotelecom") ||
                cleaned.contains("ethio telecom") -> SmsBankSender.TELEBIRR

            cleaned == "cbe" ||
                cleaned.contains("cbebirr") ||
                cleaned.contains("cbe birr") ||
                cleaned.contains("commercial bank") ||
                cleaned.contains("commbanketh") -> SmsBankSender.CBE

            cleaned.contains("awash") -> SmsBankSender.AWASH

            cleaned == "boa" ||
                cleaned.contains("abyssinia") ||
                cleaned.contains("boamobile") -> SmsBankSender.BOA

            else -> null
        }
    }

    fun matchRegisteredCustomSender(
        rawSender: String?,
        customAccounts: List<CustomAccountMatchSpec>
    ): CustomAccountMatchSpec? {
        if (customAccounts.isEmpty()) return null
        val cleaned = UnknownBankDetector.normalizeRawSenderPattern(rawSender)
        if (cleaned.isEmpty()) return null
        val normalizedKey = UnknownBankDetector.normalizeSenderKey(rawSender)
        return customAccounts.firstOrNull { spec ->
            spec.accountKey.equals(normalizedKey, ignoreCase = true) ||
                spec.senderPatterns.any { pat ->
                    val normPat = UnknownBankDetector.normalizeRawSenderPattern(pat)
                    normPat.isNotEmpty() && (cleaned == normPat || cleaned.contains(normPat) || normPat.contains(cleaned))
                }
        }
    }

    /**
     * Extracts a short, clean human-readable reason from an allowlisted bank/mobile-money SMS.
     * Supports both incoming and outgoing messages for inbox display, pending review, and tests.
     * Returns empty string ("") when sender is not allowlisted, message is OTP/promo, or no reason is present.
     * Never leaks balance, transaction amount, reference number, OTP, full account/phone numbers, URLs, or full SMS.
     */
    fun extractReason(rawSender: String?, body: String?): String {
        matchAllowlistedSender(rawSender) ?: return ""
        return extractReasonUnchecked(body)
    }

    fun extractRegisteredReason(
        rawSender: String?,
        body: String?,
        customAccounts: List<CustomAccountMatchSpec>
    ): String {
        if (matchAllowlistedSender(rawSender) == null && matchRegisteredCustomSender(rawSender, customAccounts) == null) {
            return ""
        }
        return extractReasonUnchecked(body)
    }

    private fun extractReasonUnchecked(body: String?): String {
        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return ""
        if (normalizedBody.isEmpty()) return ""

        val lower = normalizedBody.lowercase(Locale.US)
        if (otpOrPromoKeywords.any { lower.contains(it) }) return ""

        return extractReasonFromNormalized(normalizedBody, lower)
    }

    private fun extractReasonFromNormalized(normalizedBody: String, lower: String): String {
        if (otpOrPromoKeywords.any { lower.contains(it) }) return ""

        val greetingStripped = com.keneni.finance.data.local.ReasonCategoryClassifier
            .stripLeadingGreetings(normalizedBody)
        if (greetingStripped.isEmpty()) return ""

        // Strip URLs, balance clauses, and reference IDs so they can never leak into a reason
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
            val sanitized = sanitizeCandidate(raw)
            if (sanitized.isNotEmpty()) {
                return formatFinalReason(sanitized)
            }
        }

        // 2. Merchant payment with merchant name ("Merchant payment of ETB 320 to Kaldis Coffee")
        merchantPaymentNamedRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val target = sanitizePartyName(raw)
            if (target.isNotEmpty()) {
                return formatFinalReason("Merchant payment: $target")
            }
        }

        // 3. Purchase at shop ("Purchase of ETB 640 at Shoa Supermarket")
        purchaseAtRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val shop = sanitizePartyName(raw)
            if (shop.isNotEmpty()) {
                return formatFinalReason("Purchase at $shop")
            }
        }

        // 4. Transfer / Sent to named person or masked account/phone
        transferToRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val recipient = sanitizePartyName(raw)
            if (recipient.isNotEmpty()) {
                return formatFinalReason("Transfer to $recipient")
            }
        }

        // 5. Payment to named entity ("payment to Ethio Telecom", "paid ETB 500 to Kaldis Coffee")
        paymentToRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            // If raw contains " for <purpose>", extract the entity before " for "
            val entityPart = raw.split(Regex("(?i)\\s+for\\s+"), limit = 2).firstOrNull().orEmpty()
            val entity = sanitizePartyName(entityPart)
            if (entity.isNotEmpty()) {
                return formatFinalReason("Payment to $entity")
            }
        }

        // 6. Received / Credited / Deposited from named person or company
        receivedFromRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val senderName = sanitizePartyName(raw)
            if (senderName.isNotEmpty()) {
                return formatFinalReason("Received from $senderName")
            }
        }

        // 7. Paid / Debited / Credited "for <purpose>"
        paidForRegex.find(cleanedText)?.groupValues?.getOrNull(1)?.let { raw ->
            val rawLower = raw.lowercase(Locale.US)
            when {
                rawLower.contains("atm") || rawLower.contains("cash withdrawal") ->
                    return formatFinalReason(formatAtmReason(raw))
                rawLower.contains("salary") || rawLower.contains("payroll") ->
                    return formatFinalReason("Salary")
                rawLower.contains("loan") ->
                    return formatFinalReason("Loan repayment")
                isServiceChargeText(rawLower) ->
                    return formatFinalReason("Service charge")
                rawLower.contains("airtime") || rawLower.contains("recharge") || rawLower.contains("top-up") || rawLower.contains("top up") ->
                    return formatFinalReason("Paid for airtime")
                rawLower.contains("electricity") || rawLower.contains("eeu") || rawLower.contains("power bill") ->
                    return formatFinalReason("Paid for electricity")
                rawLower.contains("water") || rawLower.contains("aawsa") ->
                    return formatFinalReason("Paid for water")
                rawLower.contains("internet") || rawLower.contains("broadband") || rawLower.contains("wifi") || rawLower.contains("wi-fi") || rawLower.contains("data bundle") || rawLower.contains("data package") ->
                    return formatFinalReason("Paid for internet")
                else -> {
                    val purpose = sanitizeCandidate(raw)
                    if (purpose.isNotEmpty()) {
                        return formatFinalReason("Paid for $purpose")
                    }
                }
            }
        }

        // 8. Keyword-based purpose detection (for messages without "to/from/for" syntax)
        return when {
            cleanedLower.contains("salary") || cleanedLower.contains("payroll") ->
                formatFinalReason("Salary")

            cleanedLower.contains("loan repayment") || cleanedLower.contains("loan payment") ->
                formatFinalReason("Loan repayment")

            cleanedLower.contains("atm") && (cleanedLower.contains("withdraw") || cleanedLower.contains("debit") || cleanedLower.contains("cash")) -> {
                val loc = atmAtLocationRegex.find(cleanedText)?.groupValues?.getOrNull(1)
                formatFinalReason(formatAtmReason(loc.orEmpty()))
            }

            cleanedLower.contains("cash withdrawal") || cleanedLower.contains("cash out") || cleanedLower.contains("cash-out") ->
                formatFinalReason("Cash withdrawal")

            cleanedLower.contains("airtime") || cleanedLower.contains("recharged") || cleanedLower.contains("top-up") || cleanedLower.contains("top up") ->
                formatFinalReason("Paid for airtime")

            cleanedLower.contains("electricity") || cleanedLower.contains("power bill") ->
                formatFinalReason("Paid for electricity")

            cleanedLower.contains("water bill") || cleanedLower.contains("water supply") ->
                formatFinalReason("Paid for water")

            cleanedLower.contains("internet bill") || cleanedLower.contains("internet package") || cleanedLower.contains("data bundle") || cleanedLower.contains("data package") ->
                formatFinalReason("Paid for internet")

            cleanedLower.contains("merchant payment") ->
                formatFinalReason("Merchant payment")

            cleanedLower.contains("pos purchase") || cleanedLower.contains("pos payment") ->
                formatFinalReason("POS purchase")

            // Standalone service charge / bank fee only when the transaction itself is the fee
            incomingKeywords.none { cleanedLower.contains(it) } && serviceChargePrimaryRegex.containsMatchIn(cleanedText) ->
                formatFinalReason("Service charge")

            else -> ""
        }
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

    private fun formatAtmReason(rawLocationOrClause: String): String {
        val lower = rawLocationOrClause.lowercase(Locale.US)
        if (lower.contains("atm") || rawLocationOrClause.isBlank()) {
            return "Cash withdrawal at ATM"
        }
        val cleanedLoc = sanitizePartyName(rawLocationOrClause)
        return if (cleanedLoc.isNotEmpty() && !cleanedLoc.equals("atm", ignoreCase = true)) {
            "Cash withdrawal at ATM"
        } else {
            "Cash withdrawal at ATM"
        }
    }

    private fun sanitizePartyName(raw: String): String {
        val cleaned = sanitizeCandidate(raw)
        if (cleaned.isEmpty()) return ""
        val greetingStripped = com.keneni.finance.data.local.ReasonCategoryClassifier.stripLeadingGreetings(cleaned)
        if (greetingStripped.isEmpty()) return ""
        if (com.keneni.finance.data.local.ReasonCategoryClassifier.isGreetingCategoryOrReason(greetingStripped)) return ""
        val lower = greetingStripped.lowercase(Locale.US)
        if (lower in genericPartyStopWords) return ""
        if (lower.startsWith("your ") || lower.startsWith("account ")) return ""
        if (lower.startsWith("ac ") || lower.startsWith("a/c")) return ""
        // Strip any residual numbers/asterisks so reasons show NAME ONLY
        val nameOnly = greetingStripped.replace(Regex("""[\d*]+"""), " ").replace(Regex("""\s+"""), " ").trim()
        if (nameOnly.isEmpty() || !nameOnly.any { it.isLetter() }) return ""
        if (com.keneni.finance.data.local.ReasonCategoryClassifier.isGreetingCategoryOrReason(nameOnly)) return ""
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

        // Strip leading "account" / "acc" / "a/c" boilerplate if followed by nothing meaningful
        text = text.replace(Regex("""(?i)\b(?:account|acct|acc|a/c)\s*(?:no\.?|number|#)?\s*(?=\s|$)"""), " ")

        // Strip any standalone digit runs or asterisk runs
        text = text.replace(Regex("""\b[\d*]{3,}\b"""), " ")
        text = text.replace(Regex("""\b(?:\d+[*]+|[*]+\d+)[\d*]*\b"""), " ")

        // Collapse whitespace and trim stray punctuation
        text = text
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimStart('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', '[', ']', '"', '\'', ' ')
            .trimEnd('.', ',', ':', ';', '-', '_', '/', '|', '(', ')', '[', ']', '"', '\'', '!', '?', ' ')

        // Strip dangling prepositions at the end ("to", "at", "on", "for", "from", "with", "by", "via", "of")
        text = text.replace(Regex("""(?i)\s+\b(?:to|at|on|for|from|with|by|via|of|in|the|a|an)$"""), "").trim()

        // Must contain at least one letter
        val hasLetter = text.any { it.isLetter() }
        if (!hasLetter) return ""

        // Reject if residual still mentions balance or reference
        val lower = text.lowercase(Locale.US)
        if (lower.contains("balance") || lower.contains("otp") || lower.contains("http")) return ""

        return text
    }

    private fun formatFinalReason(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        if (collapsed.isEmpty()) return ""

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
        zoneId = zoneId
    )

    private val balanceAlertRegexes = listOf(
        // "balance is ETB 30.00", "current balance is ETB 40.00", "available balance: 1,500.50"
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "balance is 30.00 ETB"
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?)"""),
        // "bal: ETB 30.00", "bal = 30.00"
        Regex("""(?i)\bbal(?:ance)?\s*[:=]\s*(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "bal ETB 30.00", "bal birr 30"
        Regex("""(?i)\bbal\s+(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "ETB 30.00 available balance"
        Regex("""(?i)(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:available|current|remaining)?\s*balance\b"""),
        // Amharic "ቀሪ ሂሳብ ETB 500.00" or "ቀሪ ሂሳብ: 500.00 ብር"
        Regex("""(?i)ቀሪ\s*ሂሳብ\s*[:=]?\s*(?:ETB|Birr|Br\.?|ብር)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // Amharic "500.00 ብር ቀሪ ሂሳብ"
        Regex("""([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር)?\s*ቀሪ\s*ሂሳብ"""),
        // Oromo "haftee / balansii: 500.00 ETB"
        Regex("""(?i)(?:haftee(?:\s+herregaa)?|balansii(?:\s+keessan)?)\s*[:=]?\s*(?:ETB|Birr|Br\.?|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // Oromo "500.00 Qarshii haftee"
        Regex("""(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|Qarshii)?\s*(?:haftee|balansii)""")
    )

    /**
     * Parses the latest account or mobile money balance (plus optional detected reason)
     * from allowlisted bank SMS messages.
     * Rejects OTP, promotional, reversed, failed, or cancelled messages.
     * Returns null if sender is not allowlisted or no valid non-negative balance is detected.
     */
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
        simSlotIndex: Int? = null
    ): DetectedAccountBalance? {
        val allowlisted = matchAllowlistedSender(rawSender)
        val customMatch = if (allowlisted == null) {
            matchRegisteredCustomSender(rawSender, customAccounts)
        } else {
            null
        }
        if (allowlisted == null && customMatch == null) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)

        // Ignore failure, reversal, OTP, and promo messages
        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (otpOrPromoKeywords.any { lower.contains(it) }) return null

        val hasBalanceKeyword = lower.contains("balance") ||
            lower.contains("bal:") ||
            lower.contains("bal ") ||
            lower.contains("haftee") ||
            lower.contains("balansii") ||
            normalizedBody.contains("ቀሪ ሂሳብ")
        if (!hasBalanceKeyword) return null

        val fingerprint = SimIdentityUtils.extractMaskedAccountFingerprint(allowlisted, normalizedBody)
        for (regex in balanceAlertRegexes) {
            val match = regex.find(normalizedBody)
            if (match != null) {
                val numStr = match.groupValues.getOrNull(1)
                if (!numStr.isNullOrEmpty()) {
                    val amount = parseNumber(numStr)
                    if (amount != null && amount.isFinite() && amount >= 0.0) {
                        val reason = extractReasonFromNormalized(normalizedBody, lower)
                        return DetectedAccountBalance(
                            sender = allowlisted ?: SmsBankSender.CBE,
                            balance = amount,
                            dateEpochMillis = timestampMillis,
                            snippet = SimIdentityUtils.scrubRawNumbers(normalizedBody.take(160)),
                            reason = reason,
                            subscriptionId = subscriptionId,
                            simSlotIndex = simSlotIndex,
                            simFingerprintMasked = fingerprint,
                            customAccountKey = customMatch?.accountKey,
                            customDisplayName = customMatch?.displayName,
                            customIconKey = customMatch?.iconKey,
                            customColorHex = customMatch?.colorHex
                        )
                    }
                }
            }
        }
        return null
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
        val localDate = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
        val amountKey = String.format(Locale.US, "%.2f", amount)
        val payload = "$accountKey|$amountKey|$localDate"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "HASH:$hex"
    }

    /**
     * Strong movement dedupe key supporting BOTH money in and money out:
     * - When provider reference ID exists: REF:{PROVIDER}:{REFERENCE} (matches legacy buildDedupeKey).
     * - Otherwise: SHA-256 of provider + direction + exact amount + timestamp second + normalized reason,
     *   so distinct same-day movements (e.g. two -5 ETB internet purchases) are both preserved while
     *   rescanning/reopening the exact same inbox message never creates duplicates.
     */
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
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedSmsIncome? {
        val allowlisted = matchAllowlistedSender(rawSender)
        val customMatch = if (allowlisted == null) {
            matchRegisteredCustomSender(rawSender, customAccounts)
        } else {
            null
        }
        if (allowlisted == null && customMatch == null) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)

        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (otpOrPromoKeywords.any { lower.contains(it) }) return null
        if (outgoingKeywords.any { lower.contains(it) }) return null
        if (lower.contains("transferred to ") &&
            !lower.contains("transferred to your") &&
            !lower.contains("transferred to you")
        ) return null
        if (incomingKeywords.none { lower.contains(it) }) return null

        val amount = extractTransactionAmount(normalizedBody, lower) ?: return null
        if (!amount.isFinite() || amount <= 0.0) return null

        val accountKey = customMatch?.accountKey ?: allowlisted!!.name
        val referenceId = extractReferenceId(normalizedBody)
        val dedupeKey = buildAccountDedupeKey(
            accountKey = accountKey,
            amount = amount,
            timestampMillis = timestampMillis,
            referenceId = referenceId,
            zoneId = zoneId
        )

        val rawReason = extractReasonFromNormalized(normalizedBody, lower)
        val preview = normalizedBody.take(180)
        val cleanPreviewForAccount = com.keneni.finance.data.local.ReasonCategoryClassifier
            .stripLeadingGreetings(normalizedBody)
        val bodyAccount = com.keneni.finance.data.local.ReasonCategoryClassifier.extractPartyAndAccount(
            cleanPreviewForAccount,
            com.keneni.finance.data.local.entity.TransactionType.INCOME
        ).maskedAccount
        val party = com.keneni.finance.data.local.ReasonCategoryClassifier.extractPartyAndAccount(
            rawReason,
            com.keneni.finance.data.local.entity.TransactionType.INCOME
        )
        val cleanReason = if (party.isPersonTransfer && party.personName != null) {
            party.cleanReason
        } else {
            rawReason
        }
        return ParsedSmsIncome(
            sender = allowlisted ?: SmsBankSender.CBE,
            rawSender = rawSender?.trim().orEmpty(),
            amount = amount,
            dateEpochMillis = timestampMillis,
            referenceId = referenceId,
            dedupeKey = dedupeKey,
            bodyPreview = preview,
            reason = cleanReason,
            counterpartyAccountMasked = party.maskedAccount ?: bodyAccount,
            customAccountKey = customMatch?.accountKey,
            customDisplayName = customMatch?.displayName,
            customIconKey = customMatch?.iconKey,
            customColorHex = customMatch?.colorHex
        )
    }

    /**
     * Parses BOTH incoming (money in) and outgoing (money out) alerts from allowlisted providers.
     */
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
        simSlotIndex: Int? = null
    ): ParsedSmsMovement? {
        val allowlisted = matchAllowlistedSender(rawSender)
        val customMatch = if (allowlisted == null) {
            matchRegisteredCustomSender(rawSender, customAccounts)
        } else {
            null
        }
        if (allowlisted == null && customMatch == null) return null

        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val accountKey = customMatch?.accountKey ?: allowlisted!!.name
        val smsFingerprint = SimIdentityUtils.extractMaskedAccountFingerprint(allowlisted, normalizedBody)

        val incoming = parseRegisteredIncomingAlert(rawSender, body, timestampMillis, customAccounts)
        if (incoming != null) {
            val key = buildAccountMovementDedupeKey(
                accountKey = accountKey,
                isIncoming = true,
                amount = incoming.amount,
                timestampMillis = timestampMillis,
                referenceId = incoming.referenceId,
                reason = incoming.reason
            )
            return ParsedSmsMovement(
                sender = allowlisted ?: SmsBankSender.CBE,
                rawSender = rawSender.orEmpty(),
                amount = incoming.amount,
                isIncoming = true,
                dateEpochMillis = timestampMillis,
                referenceId = incoming.referenceId,
                dedupeKey = key,
                reason = incoming.reason,
                bodyPreview = SimIdentityUtils.scrubRawNumbers(incoming.bodyPreview),
                counterpartyAccountMasked = incoming.counterpartyAccountMasked,
                subscriptionId = subscriptionId,
                simSlotIndex = simSlotIndex,
                simFingerprintMasked = incoming.counterpartyAccountMasked ?: smsFingerprint,
                customAccountKey = customMatch?.accountKey,
                customDisplayName = customMatch?.displayName,
                customIconKey = customMatch?.iconKey,
                customColorHex = customMatch?.colorHex
            )
        }

        val lower = normalizedBody.lowercase(Locale.US)
        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (otpOrPromoKeywords.any { lower.contains(it) }) return null
        if (!outgoingKeywords.any { lower.contains(it) }) return null

        val amount = extractTransactionAmount(normalizedBody, lower) ?: return null
        if (!amount.isFinite() || amount <= 0.0) return null

        val refId = extractReferenceId(normalizedBody)
        val rawReason = extractReasonUnchecked(body)
        val bodyAccount = com.keneni.finance.data.local.ReasonCategoryClassifier.extractPartyAndAccount(
            com.keneni.finance.data.local.ReasonCategoryClassifier.stripLeadingGreetings(normalizedBody),
            com.keneni.finance.data.local.entity.TransactionType.EXPENSE
        ).maskedAccount
        val party = com.keneni.finance.data.local.ReasonCategoryClassifier.extractPartyAndAccount(
            rawReason,
            com.keneni.finance.data.local.entity.TransactionType.EXPENSE
        )
        val reason = if (party.isPersonTransfer && party.personName != null) {
            party.cleanReason
        } else {
            rawReason
        }
        val key = buildAccountMovementDedupeKey(
            accountKey = accountKey,
            isIncoming = false,
            amount = amount,
            timestampMillis = timestampMillis,
            referenceId = refId,
            reason = reason
        )
        val maskedAcct = party.maskedAccount ?: bodyAccount

        return ParsedSmsMovement(
            sender = allowlisted ?: SmsBankSender.CBE,
            rawSender = rawSender.orEmpty(),
            amount = amount,
            isIncoming = false,
            dateEpochMillis = timestampMillis,
            referenceId = refId,
            dedupeKey = key,
            reason = reason,
            bodyPreview = SimIdentityUtils.scrubRawNumbers(normalizedBody.take(160)),
            counterpartyAccountMasked = maskedAcct,
            subscriptionId = subscriptionId,
            simSlotIndex = simSlotIndex,
            simFingerprintMasked = maskedAcct ?: smsFingerprint,
            customAccountKey = customMatch?.accountKey,
            customDisplayName = customMatch?.displayName,
            customIconKey = customMatch?.iconKey,
            customColorHex = customMatch?.colorHex
        )
    }

    private fun extractTransactionAmount(body: String, lower: String): Double? {
        // 1. Prefer amount directly following an incoming verb ("credited with ETB 2,500.00")
        verbAmountRegex.find(body)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }

        // 2. Otherwise search before any trailing "balance" / "bal" section so balance isn't picked
        val balanceIdx = listOf(
            lower.indexOf("balance"),
            lower.indexOf("bal:"),
            lower.indexOf("ቀሪ ሂሳብ"),
            lower.indexOf("haftee"),
            lower.indexOf("balansii")
        ).filter { it > 0 }.minOrNull()
        val searchSlice = if (balanceIdx != null) body.substring(0, balanceIdx) else body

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

        val sortedDesc = messages.sortedByDescending { it.dateEpochMillis }

        for (msg in sortedDesc) {
            val address = msg.address
            val body = msg.body
            val date = msg.dateEpochMillis

            val detected = parseRegisteredBalanceAlert(
                rawSender = address,
                body = body,
                timestampMillis = date,
                customAccounts = customAccounts,
                subscriptionId = msg.subscriptionId,
                simSlotIndex = msg.simSlotIndex
            )
            if (detected != null) {
                val accountKey = detected.canonicalAccountKey
                if (!latestPerAccountKey.containsKey(accountKey)) {
                    latestPerAccountKey[accountKey] = detected
                }
                val point = AccountBalancePoint(
                    sender = detected.sender,
                    balance = detected.balance,
                    dateEpochMillis = date,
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
                timestampMillis = date,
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
