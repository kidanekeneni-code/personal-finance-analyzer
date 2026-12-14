package com.keneni.finance.sms

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import java.util.Locale

data class SimDeviceSubscription(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String,
    val displayName: String,
    val maskedNumber: String?
)

object SimBadgePalette {
    val colors: List<Long> = listOf(
        0xFF2563EBL, // Blue
        0xFF16A34AL, // Emerald
        0xFFD97706L, // Amber
        0xFF7C3AEDL, // Violet
        0xFF0D9488L, // Teal
        0xFFDB2777L, // Rose
        0xFF475569L  // Slate
    )

    val iconKeys: List<String> = listOf(
        "sim_1",
        "sim_2",
        "person",
        "work",
        "shield",
        "phone"
    )

    fun nextAccentColor(index: Int): Long =
        colors[index.mod(colors.size)]

    fun defaultIconForSlot(slotIndex: Int?): String = when (slotIndex) {
        0 -> "sim_1"
        1 -> "sim_2"
        else -> "phone"
    }
}

/**
 * Pure & Android-guarded helpers for dual SIM identification and strict number masking.
 * Privacy guarantee: never keeps, returns, logs, or stores full phone or account numbers.
 */
object SimIdentityUtils {

    private val fullPhoneRegex = Regex("""(?:\+?251[\d\s\-]{7,12}|\b0[79][\d\s\-]{7,10}\b)""")
    private val longDigitRunRegex = Regex("""\b\d{6,24}\b(?!\.\d)""")

    private val counterpartyClauseStripRegexes = listOf(
        Regex("""(?i)\bpurchase\s+made\s+for\s+[+\d*Xx•\s\-]{4,24}"""),
        Regex("""(?i)\b(?:bought|recharged|purchased|topped\s+up)\s+(?:for|to)\s+[+\d*Xx•\s\-]{4,24}"""),
        Regex("""(?i)\b(?:transferred|transfer|sent|paid|payment)\b[^.;,\n]*?\bto\s+(?!your\b|you\b)[^.;,\n()]{1,42}\(\s*[+\d*Xx•\s\-]{4,24}\s*\)"""),
        Regex("""(?i)\b(?:received|credited|deposited|transferred)\b[^.;,\n]*?\b(?:from|by)\s+(?!your\b)[^.;,\n()]{1,42}\(\s*[+\d*Xx•\s\-]{4,24}\s*\)"""),
        Regex("""(?i)\b(?:transferred|transfer|sent|paid|payment)\b[^.;,\n]*?\bto\s+(?!your\b)(?:account|acct|acc|a/c)\s*(?:no\.?|number|#|:)?\s*[+\d*Xx•\-]{4,24}"""),
        Regex("""(?i)\b(?:received|credited|deposited|transferred)\b[^.;,\n]*?\bfrom\s+(?!your\b)(?:account|acct|acc|a/c)\s*(?:no\.?|number|#|:)?\s*[+\d*Xx•\-]{4,24}""")
    )

    private val ownYourAccountRegex = Regex(
        """(?i)\byour\s+(?:[A-Za-z]{2,16}\s+)?(?:account|acct|acc|a/c|wallet)\s*(?:no\.?|number|#|:)?\s*([+\d*Xx•\-]{4,24})"""
    )
    private val ownAccountActionRegex = Regex(
        """(?i)(?:^|[.!?\n,;:]\s*|\b(?:in|into|on)\s+)(?:account|acct|acc|a/c|wallet)\s*(?:no\.?|number|#|:)?\s*([+\d*Xx•\-]{4,24})\s+(?:has\s+been|was|is|credited|debited|deducted|deposited|charged|updated|with)\b"""
    )
    private val ownAccountLabeledPrefixRegex = Regex(
        """(?i)(?:^|[.!?\n,;:]\s*)(?:acc(?:ount)?|acct|a/c)\s*(?:no\.?|number|#|:)\s*([+\d*Xx•\-]{4,24})"""
    )
    private val ownAmharicOromoAccountRegex = Regex(
        """(?i)(?:የእርስዎ\s+ሂሳብ|ሂሳብ(?:\s+ቁጥር)?|herrega(?:\s+keessan)?|lakkoofsa\s+herregaa)\s*(?:no\.?|#|:)?\s*([+\d*Xx•\-]{4,24})"""
    )

    /**
     * Converts any raw phone or account string to masked trailing digits only (e.g. "•••• 1234").
     * Returns null if fewer than 2 digits exist. Never preserves > 4 digits.
     */
    fun maskDigitsOnly(raw: String?): String? {
        val digits = raw.orEmpty().filter(Char::isDigit)
        if (digits.length < 2) return null
        val tail = if (digits.length >= 4) digits.takeLast(4) else digits.takeLast(2)
        return "•••• $tail"
    }

    /**
     * Canonical normalized representation for an account tail (e.g. "•••• 1234" or "").
     * Ensures "••••4848", "****4848", and "•••• 4848" compare identically everywhere.
     */
    fun normalizeAccountTail(raw: String?): String = maskDigitsOnly(raw).orEmpty()

    /**
     * Scrubs full phone numbers and long account/reference digit runs from SMS snippets/notes
     * before storing in DB or exporting, preserving only last 4 digits where helpful.
     */
    fun scrubRawNumbers(text: String?): String {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        var scrubbed = fullPhoneRegex.replace(raw) { match ->
            maskDigitsOnly(match.value) ?: "••••"
        }
        scrubbed = longDigitRunRegex.replace(scrubbed) { match ->
            maskDigitsOnly(match.value) ?: "••••"
        }
        return scrubbed.trim()
    }

    /**
     * Extracts ONLY the user's OWN masked account tail from explicit own-account phrases
     * (e.g. "your account 1***4589", "Account 0132****7788 has been credited", "herrega 2***7788").
     * Never extracts counterparty/recipient/sender/package phone numbers from the body.
     */
    fun extractMaskedAccountFingerprint(sender: SmsBankSender?, body: String?): String? {
        val normalized = body?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (normalized.isEmpty()) return null

        var sanitized = normalized
        for (stripRegex in counterpartyClauseStripRegexes) {
            sanitized = stripRegex.replace(sanitized, " ")
        }

        ownYourAccountRegex.find(sanitized)?.groupValues?.getOrNull(1)?.let { token ->
            maskDigitsOnly(token)?.let { return it }
        }
        ownAccountActionRegex.find(sanitized)?.groupValues?.getOrNull(1)?.let { token ->
            maskDigitsOnly(token)?.let { return it }
        }
        ownAccountLabeledPrefixRegex.find(sanitized)?.groupValues?.getOrNull(1)?.let { token ->
            maskDigitsOnly(token)?.let { return it }
        }
        ownAmharicOromoAccountRegex.find(sanitized)?.groupValues?.getOrNull(1)?.let { token ->
            maskDigitsOnly(token)?.let { return it }
        }
        return null
    }

    fun formatCarrierOrLabel(raw: String?): String {
        val cleaned = scrubRawNumbers(raw)
        return cleaned.take(24).trim()
    }

    fun resolveSubscriptionIdFromIntent(intent: Intent?): Int? {
        if (intent == null) return null
        val extras = intent.extras ?: return null
        val candidateKeys = buildList {
            add("subscription")
            add(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX)
            add("sub_id")
            add("simId")
            add("phone")
        }
        for (key in candidateKeys) {
            if (!extras.containsKey(key)) continue
            @Suppress("DEPRECATION")
            val raw = extras.get(key)
            val parsed = when (raw) {
                is Int -> raw
                is Long -> raw.toInt()
                is String -> raw.toIntOrNull()
                else -> null
            }
            if (parsed != null && parsed >= 0 && parsed != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return parsed
            }
        }
        return null
    }

    fun resolveSlotIndexFromIntent(intent: Intent?): Int? {
        if (intent == null) return null
        val extras = intent.extras ?: return null
        val candidateKeys = listOf(
            "slot",
            SubscriptionManager.EXTRA_SLOT_INDEX,
            "slot_id",
            "simSlot"
        )
        for (key in candidateKeys) {
            if (!extras.containsKey(key)) continue
            @Suppress("DEPRECATION")
            val raw = extras.get(key)
            val parsed = when (raw) {
                is Int -> raw
                is Long -> raw.toInt()
                is String -> raw.toIntOrNull()
                else -> null
            }
            if (parsed != null && parsed >= 0) {
                return parsed
            }
        }
        return null
    }
}

/**
 * Safely queries Android SubscriptionManager with graceful handling when
 * READ_PHONE_STATE / READ_PHONE_NUMBERS are denied or OEM hides SIM info.
 */
object SimSubscriptionHelper {

    fun hasPhoneStatePermission(context: Context): Boolean {
        val phoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val phoneNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_NUMBERS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
        return phoneState || phoneNumbers
    }

    /**
     * Returns pair of (active device subscriptions, defaultSmsSubscriptionId or null).
     * Never throws if permission is denied and never returns full unmasked phone numbers.
     */
    fun readActiveSubscriptions(context: Context): Pair<List<SimDeviceSubscription>, Int?> {
        val manager = runCatching {
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        }.getOrNull() ?: return emptyList<SimDeviceSubscription>() to null

        val defaultSmsSubId = runCatching {
            val id = SubscriptionManager.getDefaultSmsSubscriptionId()
            if (id >= 0 && id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) id else null
        }.getOrNull()

        if (!hasPhoneStatePermission(context)) {
            return emptyList<SimDeviceSubscription>() to defaultSmsSubId
        }

        val infoList: List<SubscriptionInfo> = try {
            @Suppress("MissingPermission")
            manager.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }

        val mapped = infoList.mapNotNull { info ->
            val subId = info.subscriptionId
            if (subId < 0 || subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return@mapNotNull null
            }
            val slot = info.simSlotIndex.coerceAtLeast(0)
            val carrier = SimIdentityUtils.formatCarrierOrLabel(info.carrierName?.toString())
            val display = SimIdentityUtils.formatCarrierOrLabel(info.displayName?.toString())
            val rawNumber: String? = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("MissingPermission")
                    manager.getPhoneNumber(subId)
                } else {
                    @Suppress("DEPRECATION")
                    info.number
                }
            }.getOrNull()

            SimDeviceSubscription(
                subscriptionId = subId,
                slotIndex = slot,
                carrierName = carrier,
                displayName = display.ifBlank { carrier },
                maskedNumber = SimIdentityUtils.maskDigitsOnly(rawNumber)
            )
        }.sortedBy { it.slotIndex }

        return mapped to defaultSmsSubId
    }
}
