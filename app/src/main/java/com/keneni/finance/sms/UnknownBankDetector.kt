package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import java.util.Locale

data class UnknownBankDetectionResult(
    val qualifies: Boolean,
    val confidenceScore: Int,
    val senderKey: String,
    val rawSender: String,
    val suggestedDisplayName: String,
    val maskedAccountTail: String,
    val detectedBalance: Double?,
    val detectedAmount: Double?,
    val isIncoming: Boolean?,
    val referenceId: String?,
    val cleanSnippet: String,
    val exclusionReason: String? = null,
    val matchedSignals: List<String> = emptyList()
)

/**
 * Pure Kotlin local detector & transparent confidence scorer for unknown bank/mobile-money SMS senders.
 *
 * Scoring policy (0..100, threshold = 50):
 * - Hard Exclusions (force score = 0, never qualify):
 *   1. OTP / verification / security codes
 *   2. Promotional / marketing / lottery / discount messages
 *   3. Airtime / data-bundle promo without genuine bank transaction + balance/ref evidence
 *   4. Informal personal chat ("please send me", "borrow", etc.) without masked account + ref
 *   5. Reversal / failed / declined / cancelled transaction notices
 * - Hard Minimum Gate:
 *   Must extract a valid numeric balance (>= 0 with explicit balance phrase) OR
 *   a valid credit/debit amount (> 0 with explicit movement verb). Amount alone is never enough.
 * - Weighted Signals:
 *   +30 Explicit balance phrase + numeric balance (EN / AM / OM)
 *   +30 Explicit credit/debit movement verb + numeric amount (EN / AM / OM)
 *   +15 Currency token (ETB, Birr, Br, ብር, Qarshii)
 *   +15 Masked/labeled account number (e.g. 1***1234, ****5678, a/c 1234)
 *   +10 Reference / Txn ID (Ref, FT..., TXN...)
 *   +10 Bank / wallet / account keyword in sender or body (EN / AM / OM)
 *   +10 Institutional sender (alphanumeric name or 3..6 digit shortcode)
 *   -30 Unmasked mobile phone sender (+2519.../09.../07...) lacking masked account + ref
 */
object UnknownBankDetector {

    const val CONFIDENCE_THRESHOLD = 50

    private val otpExclusionKeywords = listOf(
        "otp",
        "verification code",
        "verify code",
        "one time password",
        "one-time password",
        "one time pin",
        "do not share",
        "don't share",
        "never share",
        "security code",
        "auth code",
        "login code",
        "pin is",
        "passcode",
        "2fa",
        "ማረጋገጫ ኮድ",
        "የማረጋገጫ ኮድ",
        "koodii mirkaneessaa"
    )

    private val promoExclusionKeywords = listOf(
        "promo",
        "promotion",
        "discount",
        "% off",
        "special offer",
        "limited offer",
        "limited time",
        "win ",
        "winner",
        "congratulations",
        "jackpot",
        "lottery",
        "raffle",
        "free gift",
        "subscribe",
        "unsubscribe",
        "dial *",
        "apply now",
        "click here",
        "visit our",
        "ፕሮሞ",
        "ቅናሽ",
        "ሽልማት",
        "beeksisa",
        "badhaasa"
    )

    private val failureExclusionKeywords = listOf(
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

    private val airtimeMarketingKeywords = listOf(
        "airtime",
        "data bundle",
        "data package",
        "voice package",
        "internet package",
        "recharge",
        "top-up",
        "top up",
        "kaardii",
        "የአየር ሰዓት"
    )

    private val personalChatKeywords = listOf(
        "can you send",
        "could you send",
        "please send",
        "pls send",
        "send me",
        "lend me",
        "borrow",
        "call me",
        "text me",
        "meet me",
        "how are you",
        "akkam jirta",
        "ደህና ነህ",
        "ደህና ነሽ"
    )

    private val incomingMovementKeywords = listOf(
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

    private val outgoingMovementKeywords = listOf(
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
        "ተወስዷል",
        "ተላልፏል",
        "ተከፍሏል",
        "baasii",
        "ergame",
        "kaffalame"
    )

    private val balanceKeywords = listOf(
        "balance",
        "available balance",
        "current balance",
        "remaining balance",
        "new balance",
        "bal:",
        "bal=",
        "bal ",
        "ቀሪ ሂሳብ",
        "ባላንስ",
        "haftee",
        "balansii",
        "maallaqa hafe"
    )

    private val bankDomainKeywords = listOf(
        "bank",
        "baankii",
        "ባንክ",
        "microfinance",
        "wallet",
        "sacco",
        "mfi",
        "account",
        "acct",
        "a/c",
        "ሂሳብ",
        "herrega",
        "dashen",
        "amole",
        "nib",
        "hibret",
        "united bank",
        "wegagen",
        "zemen",
        "berhan",
        "enat",
        "coop",
        "oromia",
        "siinqee",
        "tsedey",
        "abay",
        "lion",
        "anbessa",
        "bunna",
        "debub",
        "global bank",
        "addis bank",
        "zamzam",
        "hijra",
        "shabelle",
        "ahadu",
        "tsehay",
        "goh",
        "amhara bank",
        "mpesa",
        "m-pesa",
        "kacha",
        "chapa",
        "hellocash"
    )

    private val knownBankDisplayNames = listOf(
        "dashen" to "Dashen Bank",
        "amole" to "Dashen Amole",
        "nib" to "Nib Bank",
        "hibret" to "Hibret Bank",
        "wegagen" to "Wegagen Bank",
        "zemen" to "Zemen Bank",
        "berhan" to "Berhan Bank",
        "enat" to "Enat Bank",
        "coop" to "Coopbank",
        "oromia" to "Oromia Bank",
        "siinqee" to "Siinqee Bank",
        "tsedey" to "Tsedey Bank",
        "abay" to "Abay Bank",
        "anbessa" to "Lion Bank",
        "lion" to "Lion Bank",
        "bunna" to "Bunna Bank",
        "debub" to "Debub Global",
        "zamzam" to "ZamZam Bank",
        "hijra" to "Hijra Bank",
        "shabelle" to "Shabelle Bank",
        "ahadu" to "Ahadu Bank",
        "tsehay" to "Tsehay Bank",
        "goh" to "Goh Betoch Bank",
        "amhara" to "Amhara Bank",
        "mpesa" to "M-Pesa",
        "m-pesa" to "M-Pesa",
        "kacha" to "Kacha",
        "chapa" to "Chapa",
        "hellocash" to "HelloCash"
    )

    private val currencyRegex = Regex("""(?i)(?:\b(?:ETB|Birr|Br|Qarshii)\b|ብር)""")
    private val phoneSenderRegex = Regex("""^(?:\+?251|0)?[79]\d{8}$""")
    private val maskedOrLabeledAccountRegex = Regex(
        """(?i)(?:\b(?:acc(?:ount)?|acct|a/c|herrega|ሂሳብ)\s*(?:no\.?|number|#|:)?\s*[0-9*Xx•\-]{4,24}\b|\b\d{1,6}[*Xx•]{2,}\d{2,6}\b|[*Xx•]{3,}\d{2,4}\b)"""
    )
    private val referenceRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*([A-Z0-9]{5,24})\b"""
    )

    private val balanceRegexes = listOf(
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*(?:ETB|Birr|Br\.?|ብር)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር)"""),
        Regex("""(?i)\bbal(?:ance|ansii)?\s*[:=]\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)\bbal\s+(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)(?:ቀሪ\s*ሂሳብ|ባላንስ|haftee(?:\s+herregaa)?|balansii(?:\s+keessan)?)\s*[:=]?\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*(?:ቀሪ\s*ሂሳብ|haftee|balansii)""")
    )

    private val verbAmountRegex = Regex(
        """(?i)(?:credited\s+with|credited|debited\s+with|debited|received|deposited|deposit\s+of|withdrawn|withdrew|deducted|transferred|sent|paid|galii|baasii)\s+(?:ETB|Birr|Br\.?|ብር|Qarshii)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )
    private val prefixCurrencyRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?|ብር|Qarshii)\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )
    private val suffixCurrencyRegex = Regex(
        """(?i)([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)"""
    )

    fun normalizeSenderKey(rawSender: String?): String {
        val cleaned = rawSender.orEmpty()
            .trim()
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]+"), "")
        if (cleaned.isEmpty()) return ""
        return if (cleaned.startsWith("CUSTOM_")) cleaned else "CUSTOM_$cleaned"
    }

    fun normalizeRawSenderPattern(rawSender: String?): String =
        rawSender.orEmpty()
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun suggestDisplayName(rawSender: String?, body: String? = null): String {
        val trimmedSender = rawSender?.trim().orEmpty()
        val combinedLower = "${trimmedSender.lowercase(Locale.US)} ${body.orEmpty().lowercase(Locale.US)}"
        knownBankDisplayNames.firstOrNull { (token, _) -> combinedLower.contains(token) }
            ?.let { return it.second }

        val withoutDigits = SimIdentityUtils.scrubRawNumbers(trimmedSender)
            .replace(Regex("[•*]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val senderHasLetters = withoutDigits.any { it.isLetter() }
        if (senderHasLetters && !ReasonCategoryClassifier.isGreetingCategoryOrReason(withoutDigits)) {
            return withoutDigits.take(26)
        }
        val shortCode = trimmedSender.filter { it.isDigit() }
        return if (shortCode.length in 3..6) {
            "Bank $shortCode"
        } else {
            "New Bank"
        }
    }

    fun inspect(rawSender: String?, body: String?): UnknownBankDetectionResult {
        val sender = rawSender?.trim().orEmpty()
        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        val senderKey = normalizeSenderKey(sender)
        val cleanSnippet = SimIdentityUtils.scrubRawNumbers(
            ReasonCategoryClassifier.stripLeadingGreetings(normalizedBody)
        ).take(160)

        if (sender.isEmpty() || senderKey.isEmpty() || normalizedBody.isEmpty()) {
            return rejected(senderKey, sender, cleanSnippet, "Empty sender or body")
        }

        val lowerBody = normalizedBody.lowercase(Locale.US)
        val lowerSender = sender.lowercase(Locale.US)
        val combinedLower = "$lowerSender $lowerBody"

        // Hard exclusions first
        if (otpExclusionKeywords.any { lowerBody.contains(it) }) {
            return rejected(senderKey, sender, cleanSnippet, "OTP or verification code")
        }
        if (failureExclusionKeywords.any { lowerBody.contains(it) }) {
            return rejected(senderKey, sender, cleanSnippet, "Failed or reversed notice")
        }
        if (promoExclusionKeywords.any { lowerBody.contains(it) }) {
            return rejected(senderKey, sender, cleanSnippet, "Promotional or lottery message")
        }

        val maskedAccountTail = SimIdentityUtils.extractMaskedAccountFingerprint(null, normalizedBody).orEmpty()
        val referenceId = extractReferenceId(normalizedBody)
        val hasMaskedAccount = maskedAccountTail.isNotEmpty() || maskedOrLabeledAccountRegex.containsMatchIn(normalizedBody)

        if (personalChatKeywords.any { lowerBody.contains(it) } && !(hasMaskedAccount && referenceId != null)) {
            return rejected(senderKey, sender, cleanSnippet, "Personal chat message")
        }

        val detectedBalance = extractBalance(normalizedBody)
        val hasBalancePhrase = balanceKeywords.any { lowerBody.contains(it) }
        val hasBalance = detectedBalance != null && detectedBalance >= 0.0 && hasBalancePhrase

        val isIncomingVerb = incomingMovementKeywords.any { lowerBody.contains(it) }
        val isOutgoingVerb = outgoingMovementKeywords.any { lowerBody.contains(it) }
        val isIncoming = when {
            isIncomingVerb && !isOutgoingVerb -> true
            isOutgoingVerb -> false
            else -> null
        }
        val detectedAmount = if (isIncoming != null) extractMovementAmount(normalizedBody, lowerBody) else null
        val hasMovement = isIncoming != null && detectedAmount != null && detectedAmount > 0.0

        val isAirtimePromo = airtimeMarketingKeywords.any { lowerBody.contains(it) }
        if (isAirtimePromo && !(hasBalance && (hasMaskedAccount || referenceId != null))) {
            return rejected(senderKey, sender, cleanSnippet, "Airtime or bundle marketing")
        }

        // Minimum gate: must have parsed balance OR parsed credit/debit movement
        if (!hasBalance && !hasMovement) {
            return rejected(senderKey, sender, cleanSnippet, "No balance or credit/debit transaction detected")
        }

        var score = 0
        val signals = mutableListOf<String>()

        if (hasBalance) {
            score += 30
            signals += "balance"
        }
        if (hasMovement) {
            score += 30
            signals += if (isIncoming == true) "credit_verb" else "debit_verb"
        }
        if (currencyRegex.containsMatchIn(normalizedBody)) {
            score += 15
            signals += "currency"
        }
        if (hasMaskedAccount) {
            score += 15
            signals += "masked_account"
        }
        if (referenceId != null) {
            score += 10
            signals += "reference_id"
        }
        if (bankDomainKeywords.any { combinedLower.contains(it) }) {
            score += 10
            signals += "bank_keyword"
        }

        val compactSender = sender.replace(Regex("[\\s\\-]"), "")
        val isPhoneSender = phoneSenderRegex.matches(compactSender) ||
            (compactSender.count { it.isDigit() } >= 9 && !compactSender.any { it.isLetter() })
        val isInstitutionalSender = !isPhoneSender &&
            (sender.any { it.isLetter() } || (compactSender.all { it.isDigit() } && compactSender.length in 3..6))

        if (isInstitutionalSender) {
            score += 10
            signals += "institutional_sender"
        } else if (isPhoneSender && !(hasMaskedAccount && referenceId != null)) {
            score -= 30
            signals += "phone_sender_penalty"
        }

        val clampedScore = score.coerceIn(0, 100)
        val qualifies = clampedScore >= CONFIDENCE_THRESHOLD

        return UnknownBankDetectionResult(
            qualifies = qualifies,
            confidenceScore = clampedScore,
            senderKey = senderKey,
            rawSender = sender,
            suggestedDisplayName = suggestDisplayName(sender, normalizedBody),
            maskedAccountTail = maskedAccountTail,
            detectedBalance = detectedBalance.takeIf { hasBalance },
            detectedAmount = detectedAmount.takeIf { hasMovement },
            isIncoming = isIncoming.takeIf { hasMovement },
            referenceId = referenceId,
            cleanSnippet = cleanSnippet,
            exclusionReason = if (qualifies) null else "Score $clampedScore below threshold $CONFIDENCE_THRESHOLD",
            matchedSignals = signals
        )
    }

    private fun extractBalance(body: String): Double? {
        for (regex in balanceRegexes) {
            val match = regex.find(body) ?: continue
            val rawNum = match.groupValues.getOrNull(1) ?: continue
            val value = rawNum.replace(",", "").toDoubleOrNull()
            if (value != null && value.isFinite() && value >= 0.0) {
                return value
            }
        }
        return null
    }

    private fun extractMovementAmount(body: String, lowerBody: String): Double? {
        verbAmountRegex.find(body)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let {
            if (it.isFinite() && it > 0.0) return it
        }
        val balIdx = listOf(
            lowerBody.indexOf("balance"),
            lowerBody.indexOf("bal:"),
            lowerBody.indexOf("ቀሪ ሂሳብ"),
            lowerBody.indexOf("haftee"),
            lowerBody.indexOf("balansii")
        ).filter { it > 0 }.minOrNull()
        val slice = if (balIdx != null) body.substring(0, balIdx) else body

        prefixCurrencyRegex.find(slice)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let {
            if (it.isFinite() && it > 0.0) return it
        }
        suffixCurrencyRegex.find(slice)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()?.let {
            if (it.isFinite() && it > 0.0) return it
        }
        return null
    }

    private fun extractReferenceId(body: String): String? {
        val match = referenceRegex.find(body) ?: return null
        val token = match.groupValues.getOrNull(1)?.trim()?.uppercase(Locale.US) ?: return null
        return token.takeIf { it.any(Char::isDigit) || it.length >= 6 }
    }

    private fun rejected(
        senderKey: String,
        rawSender: String,
        cleanSnippet: String,
        reason: String
    ) = UnknownBankDetectionResult(
        qualifies = false,
        confidenceScore = 0,
        senderKey = senderKey,
        rawSender = rawSender,
        suggestedDisplayName = suggestDisplayName(rawSender),
        maskedAccountTail = "",
        detectedBalance = null,
        detectedAmount = null,
        isIncoming = null,
        referenceId = null,
        cleanSnippet = cleanSnippet,
        exclusionReason = reason
    )
}
