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

data class ParsedSmsIncome(
    val sender: SmsBankSender,
    val rawSender: String,
    val amount: Double,
    val dateEpochMillis: Long,
    val referenceId: String?,
    val dedupeKey: String,
    val bodyPreview: String
)

data class DetectedAccountBalance(
    val sender: SmsBankSender,
    val balance: Double,
    val dateEpochMillis: Long,
    val snippet: String = ""
)


/**
 * Pure Kotlin local SMS alert parser for allowlisted Ethiopian bank & mobile money senders.
 * Zero network calls, zero AI/cloud APIs, and zero Android framework dependencies.
 */
object LocalSmsTransactionParser {

    private val incomingKeywords = listOf(
        "received",
        "credited",
        "credit alert",
        "deposited",
        "deposit of",
        "transferred to your",
        "transferred to you",
        "inward"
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
        "pin is",
        "promo",
        "promotion",
        "discount",
        "win ",
        "dial *",
        "subscribe",
        "bonus"
    )

    private val outgoingKeywords = listOf(
        "debited",
        "debit alert",
        "withdrawn",
        "withdrew",
        "transferred from your",
        "you transferred",
        "you have sent",
        "you sent",
        "sent etb",
        "sent birr",
        "paid to",
        "you paid",
        "paid etb",
        "paid birr",
        "payment of",
        "purchase of",
        "deducted",
        "cash out",
        "cash-out",
        "airtime",
        "recharged"
    )

    private val verbAmountRegex = Regex(
        """(?i)(?:credited\s+with|credited|received|deposited|deposit\s+of)\s+(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val prefixCurrencyRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val suffixCurrencyRegex = Regex(
        """(?i)([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?)"""
    )

    private val referenceRegex = Regex(
        """(?i)\b(?:ref(?:erence)?(?:\.?\s*(?:no\.?|number|id|#))?|tx(?:n)?(?:\.?\s*(?:id|no\.?|ref))?|transaction(?:\s*(?:id|no\.?|number|ref))?|ft(?:\.?\s*(?:no\.?|id))?|receipt(?:\.?\s*(?:no\.?|id))?)\s*(?:is\s+|[:#.\-]\s*)*([A-Z0-9]{5,24})\b"""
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

    fun parseIncomingAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedSmsIncome? {
        val sender = matchAllowlistedSender(rawSender) ?: return null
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

        val referenceId = extractReferenceId(normalizedBody)
        val dedupeKey = buildDedupeKey(
            sender = sender,
            amount = amount,
            timestampMillis = timestampMillis,
            referenceId = referenceId,
            zoneId = zoneId
        )

        val preview = normalizedBody.take(180)
        return ParsedSmsIncome(
            sender = sender,
            rawSender = rawSender?.trim().orEmpty(),
            amount = amount,
            dateEpochMillis = timestampMillis,
            referenceId = referenceId,
            dedupeKey = dedupeKey,
            bodyPreview = preview
        )
    }

    private val balanceAlertRegexes = listOf(
        // "balance is ETB 30.00", "current balance is ETB 40.00", "available balance: 1,500.50"
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "balance is 30.00 ETB"
        Regex("""(?i)\b(?:available|current|remaining|account|your|new)?\s*balance\s*(?:is)?\s*[:=]?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?)"""),
        // "bal: ETB 30.00", "bal = 30.00"
        Regex("""(?i)\bbal(?:ance)?\s*[:=]\s*(?:ETB|Birr|Br\.?)?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "bal ETB 30.00", "bal birr 30"
        Regex("""(?i)\bbal\s+(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // "ETB 30.00 available balance"
        Regex("""(?i)(?:ETB|Birr|Br\.?)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:available|current|remaining)?\s*balance\b"""),
        // Amharic "ቀሪ ሂሳብ ETB 500.00" or "ቀሪ ሂሳብ: 500.00 ብር"
        Regex("""(?i)ቀሪ\s*ሂሳብ\s*[:=]?\s*(?:ETB|Birr|Br\.?|ብር)?\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""),
        // Amharic "500.00 ብር ቀሪ ሂሳብ"
        Regex("""([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:ETB|Birr|Br\.?|ብር)?\s*ቀሪ\s*ሂሳብ""")
    )

    /**
     * Parses the latest account or mobile money balance from allowlisted bank SMS messages.
     * Rejects OTP, promotional, reversed, failed, or cancelled messages.
     * Returns null if sender is not allowlisted or no valid non-negative balance is detected.
     */
    fun parseBalanceAlert(
        rawSender: String?,
        body: String?,
        timestampMillis: Long
    ): DetectedAccountBalance? {
        val sender = matchAllowlistedSender(rawSender) ?: return null
        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalizedBody.isEmpty()) return null

        val lower = normalizedBody.lowercase(Locale.US)

        // Ignore failure, reversal, OTP, and promo messages
        if (failureOrReversalKeywords.any { lower.contains(it) }) return null
        if (otpOrPromoKeywords.any { lower.contains(it) }) return null

        val hasBalanceKeyword = lower.contains("balance") ||
            lower.contains("bal:") ||
            lower.contains("bal ") ||
            normalizedBody.contains("ቀሪ ሂሳብ")
        if (!hasBalanceKeyword) return null

        for (regex in balanceAlertRegexes) {
            val match = regex.find(normalizedBody)
            if (match != null) {
                val numStr = match.groupValues.getOrNull(1)
                if (!numStr.isNullOrEmpty()) {
                    val amount = parseNumber(numStr)
                    if (amount != null && amount.isFinite() && amount >= 0.0) {
                        return DetectedAccountBalance(
                            sender = sender,
                            balance = amount,
                            dateEpochMillis = timestampMillis,
                            snippet = normalizedBody.take(160)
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
    ): String {
        val cleanRef = referenceId?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        if (cleanRef != null) {
            return "REF:${sender.name}:$cleanRef"
        }
        val localDate = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
        val amountKey = String.format(Locale.US, "%.2f", amount)
        val payload = "${sender.name}|$amountKey|$localDate"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "HASH:$hex"
    }

    private fun extractTransactionAmount(body: String, lower: String): Double? {
        // 1. Prefer amount directly following an incoming verb ("credited with ETB 2,500.00")
        verbAmountRegex.find(body)?.groupValues?.getOrNull(1)?.let { num ->
            parseNumber(num)?.let { return it }
        }

        // 2. Otherwise search before any trailing "balance" / "bal" section so balance isn't picked
        val balanceIdx = listOf(
            lower.indexOf("balance"),
            lower.indexOf("bal:")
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
}
