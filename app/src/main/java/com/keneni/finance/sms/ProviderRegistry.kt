package com.keneni.finance.sms

import java.util.Locale

enum class ProviderMatchKind {
    EXACT_SENDER,
    SHARED_PLATFORM_SUB_INSTITUTION,
    SAFE_BODY_FALLBACK
}

data class EthiopianBankSpec(
    val key: String,
    val shortLabel: String,
    val fullNames: List<String>,
    val senderAliases: List<String>,
    val compoundBodyPhrases: List<String>,
    val officialDomains: List<String>,
    val iconKey: String,
    val colorHex: Long,
    val builtInSender: SmsBankSender? = null,
    val isSharedPlatform: Boolean = false
) {
    val accountKey: String
        get() = builtInSender?.name ?: key

    val normalizedSenderAliases: Set<String> by lazy {
        senderAliases.mapNotNull { ProviderRegistry.normalizeSenderToken(it).takeIf(String::isNotEmpty) }.toSet()
    }
}

data class MatchedProvider(
    val spec: EthiopianBankSpec,
    val matchKind: ProviderMatchKind
)

/**
 * Data-driven registry for Ethiopian banks & mobile wallets.
 * Supports:
 * - Punctuation/space/country-code normalized exact sender matching (including 11-char GSM truncation)
 * - Shared platform attribution (eBirr -> sub-institution named in body/URL such as COOPay/Nib/Wegagen/Ahadu)
 * - Safe body fallback ONLY when sender matches no known bank and body contains a full compound bank name
 *   or official domain PLUS a financial anchor (currency+amount, ledger verb, balance, or reference).
 */
object ProviderRegistry {

    val specs: List<EthiopianBankSpec> = listOf(
        EthiopianBankSpec(
            key = "TELEBIRR",
            shortLabel = "Telebirr",
            fullNames = listOf("Telebirr", "Ethio Telecom Telebirr"),
            senderAliases = listOf("127", "telebirr", "ethiotelecom", "ethio telecom"),
            compoundBodyPhrases = listOf("telebirr"),
            officialDomains = listOf("telebirr.et", "ethiotelecom.et"),
            iconKey = "wallet",
            colorHex = 0xFF0F9D68L,
            builtInSender = SmsBankSender.TELEBIRR
        ),
        EthiopianBankSpec(
            key = "CBE",
            shortLabel = "CBE",
            fullNames = listOf("Commercial Bank of Ethiopia", "CBE Birr"),
            senderAliases = listOf(
                "cbe", "cbebirr", "cbe birr", "889",
                "commercial bank", "commercial bank of ethiopia",
                "commercialb", "commercial", "combanketh"
            ),
            compoundBodyPhrases = listOf("commercial bank of ethiopia", "cbe birr", "cbebirr"),
            officialDomains = listOf("combanketh.et", "cbebirr.et"),
            iconKey = "bank",
            colorHex = 0xFF7E3AF2L,
            builtInSender = SmsBankSender.CBE
        ),
        EthiopianBankSpec(
            key = "AWASH",
            shortLabel = "Awash",
            fullNames = listOf("Awash Bank", "Awash International Bank", "AwashBirr"),
            senderAliases = listOf(
                "awash", "awashbank", "awash bank", "awashbirr", "awash birr",
                "awashbirrpro", "awashb", "awashba", "awashint", "aib"
            ),
            compoundBodyPhrases = listOf(
                "awash bank", "awash international bank", "awashbirr", "awash birr", "awashbank"
            ),
            officialDomains = listOf("awashbank.com", "awashbirr.com"),
            iconKey = "bank",
            colorHex = 0xFF0E8A98L,
            builtInSender = SmsBankSender.AWASH
        ),
        EthiopianBankSpec(
            key = "BOA",
            shortLabel = "Abyssinia",
            fullNames = listOf("Bank of Abyssinia", "Abyssinia Bank"),
            senderAliases = listOf(
                "boa", "boamobile", "abyssinia", "abyssiniabank", "abyssinia bank",
                "bank of abyssinia", "bankofabyssinia", "bankofaby"
            ),
            compoundBodyPhrases = listOf("bank of abyssinia", "abyssinia bank", "boamobile"),
            officialDomains = listOf("bankofabyssinia.com", "abyssiniabank.com"),
            iconKey = "bank",
            colorHex = 0xFFD97706L,
            builtInSender = SmsBankSender.BOA
        ),
        EthiopianBankSpec(
            key = "AMOLE",
            shortLabel = "Amole",
            fullNames = listOf("Amole Wallet", "Dashen Amole"),
            senderAliases = listOf("amole", "dashenamole", "amolewallet"),
            compoundBodyPhrases = listOf("dashen amole", "amole wallet", "amole pay"),
            officialDomains = listOf("amole.com", "myamole.com"),
            iconKey = "wallet",
            colorHex = 0xFF2563EBL
        ),
        EthiopianBankSpec(
            key = "DASHEN",
            shortLabel = "Dashen",
            fullNames = listOf("Dashen Bank"),
            senderAliases = listOf("dashen", "dashenbank", "dashen bank", "dbsuperapp", "dashensupe"),
            compoundBodyPhrases = listOf("dashen bank", "dashen superapp", "db superapp"),
            officialDomains = listOf("dashenbanksc.com"),
            iconKey = "bank",
            colorHex = 0xFF1D4ED8L
        ),
        EthiopianBankSpec(
            key = "HIBRET",
            shortLabel = "Hibret",
            fullNames = listOf("Hibret Bank", "United Bank"),
            senderAliases = listOf("hibret", "hibretbank", "hibret bank", "united bank", "unitedbank", "united", "8818"),
            compoundBodyPhrases = listOf("hibret bank", "united bank"),
            officialDomains = listOf("hibretbank.com.et"),
            iconKey = "bank",
            colorHex = 0xFF0D9488L
        ),
        EthiopianBankSpec(
            key = "WEGAGEN",
            shortLabel = "Wegagen",
            fullNames = listOf("Wegagen Bank"),
            senderAliases = listOf("wegagen", "wegagenbank", "wegagen bank", "wegagenban"),
            compoundBodyPhrases = listOf("wegagen bank"),
            officialDomains = listOf("wegagenbanksc.com", "wegagen.com"),
            iconKey = "bank",
            colorHex = 0xFFF97316L
        ),
        EthiopianBankSpec(
            key = "NIB",
            shortLabel = "Nib",
            fullNames = listOf("Nib Bank", "Nib International Bank"),
            senderAliases = listOf("nib", "nibbank", "nib bank", "nibintbank", "nibinternationalbank", "nibinterna"),
            compoundBodyPhrases = listOf("nib bank", "nib international bank"),
            officialDomains = listOf("nibbanksc.com"),
            iconKey = "bank",
            colorHex = 0xFFCA8A04L
        ),
        EthiopianBankSpec(
            key = "COOP",
            shortLabel = "Coop",
            fullNames = listOf("Cooperative Bank of Oromia", "Coopbank", "COOPay-Ebirr"),
            senderAliases = listOf(
                "coop", "cbo", "coopbank", "coop bank", "cooperative",
                "cooperative bank of oromia", "cooperativebankoforomia",
                "coopay", "coopayebirr", "coopay ebirr"
            ),
            compoundBodyPhrases = listOf("cooperative bank of oromia", "coopbank", "coop bank", "coopay-ebirr", "coopay"),
            officialDomains = listOf("coopbankoromia.com.et"),
            iconKey = "bank",
            colorHex = 0xFF0284C7L
        ),
        EthiopianBankSpec(
            key = "BUNNA",
            shortLabel = "Bunna",
            fullNames = listOf("Bunna Bank", "Bunna International Bank"),
            senderAliases = listOf("bunna", "bunnabank", "bunna bank", "bunnab", "bunnaint"),
            compoundBodyPhrases = listOf("bunna bank", "bunna international bank"),
            officialDomains = listOf("bunnabanksc.com"),
            iconKey = "bank",
            colorHex = 0xFF92400EL
        ),
        EthiopianBankSpec(
            key = "BERHAN",
            shortLabel = "Berhan",
            fullNames = listOf("Berhan Bank", "Berhan International Bank"),
            senderAliases = listOf("berhan", "berhanbank", "berhan bank", "berhanint"),
            compoundBodyPhrases = listOf("berhan bank", "berhan international bank"),
            officialDomains = listOf("berhanbanksc.com"),
            iconKey = "bank",
            colorHex = 0xFFEAB308L
        ),
        EthiopianBankSpec(
            key = "ABAY",
            shortLabel = "Abay",
            fullNames = listOf("Abay Bank"),
            senderAliases = listOf("abay", "abaybank", "abay bank"),
            compoundBodyPhrases = listOf("abay bank"),
            officialDomains = listOf("abaybank.com.et"),
            iconKey = "bank",
            colorHex = 0xFF0369A1L
        ),
        EthiopianBankSpec(
            key = "ADDIS",
            shortLabel = "Addis",
            fullNames = listOf("Addis International Bank", "Addis Bank"),
            senderAliases = listOf("addis", "addisbank", "addis bank", "addis international bank", "addisinter", "addisint"),
            compoundBodyPhrases = listOf("addis international bank", "addis bank"),
            officialDomains = listOf("addisbanksc.com"),
            iconKey = "bank",
            colorHex = 0xFF4F46E5L
        ),
        EthiopianBankSpec(
            key = "DEBUB_GLOBAL",
            shortLabel = "Debub Global",
            fullNames = listOf("Debub Global Bank", "Global Bank Ethiopia"),
            senderAliases = listOf(
                "debub", "debubglobal", "debub global", "debubgloba",
                "dgb", "globalbank", "global bank", "global bank ethiopia", "gbe"
            ),
            compoundBodyPhrases = listOf("debub global bank", "global bank ethiopia", "debub global"),
            officialDomains = listOf("globalbankethiopia.com", "debubglobalbank.com"),
            iconKey = "bank",
            colorHex = 0xFF0891B2L
        ),
        EthiopianBankSpec(
            key = "ENAT",
            shortLabel = "Enat",
            fullNames = listOf("Enat Bank"),
            senderAliases = listOf("enat", "enatbank", "enat bank"),
            compoundBodyPhrases = listOf("enat bank"),
            officialDomains = listOf("enatbanksc.com"),
            iconKey = "bank",
            colorHex = 0xFFDB2777L
        ),
        EthiopianBankSpec(
            key = "AMHARA",
            shortLabel = "Amhara",
            fullNames = listOf("Amhara Bank"),
            senderAliases = listOf("amhara", "amharabank", "amhara bank"),
            compoundBodyPhrases = listOf("amhara bank"),
            officialDomains = listOf("amharabank.com.et"),
            iconKey = "bank",
            colorHex = 0xFF15803DL
        ),
        EthiopianBankSpec(
            key = "TSEDEY",
            shortLabel = "Tsedey",
            fullNames = listOf("Tsedey Bank"),
            senderAliases = listOf("tsedey", "tsedeybank", "tsedey bank"),
            compoundBodyPhrases = listOf("tsedey bank"),
            officialDomains = listOf("tsedeybank.com.et"),
            iconKey = "bank",
            colorHex = 0xFF16A34AL
        ),
        EthiopianBankSpec(
            key = "SIINQEE",
            shortLabel = "Siinqee",
            fullNames = listOf("Siinqee Bank"),
            senderAliases = listOf("siinqee", "siinqeebank", "siinqee bank", "sinqee", "sinqeebank"),
            compoundBodyPhrases = listOf("siinqee bank", "sinqee bank"),
            officialDomains = listOf("siinqeebank.com"),
            iconKey = "bank",
            colorHex = 0xFF047857L
        ),
        EthiopianBankSpec(
            key = "ZAMZAM",
            shortLabel = "ZamZam",
            fullNames = listOf("ZamZam Bank"),
            senderAliases = listOf("zamzam", "zamzambank", "zamzam bank"),
            compoundBodyPhrases = listOf("zamzam bank"),
            officialDomains = listOf("zamzambank.com"),
            iconKey = "bank",
            colorHex = 0xFF059669L
        ),
        EthiopianBankSpec(
            key = "HIJRA",
            shortLabel = "Hijra",
            fullNames = listOf("Hijra Bank"),
            senderAliases = listOf("hijra", "hijrabank", "hijra bank"),
            compoundBodyPhrases = listOf("hijra bank"),
            officialDomains = listOf("hijra-bank.com", "hijrabank.com"),
            iconKey = "bank",
            colorHex = 0xFF10B981L
        ),
        EthiopianBankSpec(
            key = "SHABELLE",
            shortLabel = "Shabelle",
            fullNames = listOf("Shabelle Bank"),
            senderAliases = listOf("shabelle", "shabellebank", "shabelle bank", "shabelleba", "shabelle ba"),
            compoundBodyPhrases = listOf("shabelle bank"),
            officialDomains = listOf("shabellebank.com"),
            iconKey = "bank",
            colorHex = 0xFF0EA5E9L
        ),
        EthiopianBankSpec(
            key = "OROMIA_BANK",
            shortLabel = "Oromia Bank",
            fullNames = listOf("Oromia Bank", "Oromia International Bank"),
            senderAliases = listOf("oromia", "oromiabank", "oromia bank", "oromiaint", "oib"),
            compoundBodyPhrases = listOf("oromia bank", "oromia international bank"),
            officialDomains = listOf("oromiabank.com"),
            iconKey = "bank",
            colorHex = 0xFF065F46L
        ),
        EthiopianBankSpec(
            key = "LION",
            shortLabel = "Lion",
            fullNames = listOf("Lion International Bank", "Anbessa Bank"),
            senderAliases = listOf(
                "anbesa", "anbesabank", "anbessa", "anbessabank", "anbessa bank",
                "lion", "lionbank", "lion bank", "lionint", "lioninterna", "lib"
            ),
            compoundBodyPhrases = listOf("lion international bank", "lion bank", "anbessa bank", "anbesa bank"),
            officialDomains = listOf("anbesabank.com"),
            iconKey = "bank",
            colorHex = 0xFFB45309L
        ),
        EthiopianBankSpec(
            key = "ZEMEN",
            shortLabel = "Zemen",
            fullNames = listOf("Zemen Bank"),
            senderAliases = listOf("zemen", "zemenbank", "zemen bank"),
            compoundBodyPhrases = listOf("zemen bank"),
            officialDomains = listOf("zemenbank.com"),
            iconKey = "bank",
            colorHex = 0xFFDC2626L
        ),
        EthiopianBankSpec(
            key = "GOH_BETOCH",
            shortLabel = "Goh Betoch",
            fullNames = listOf("Goh Betoch Bank"),
            senderAliases = listOf("goh", "gohbank", "goh bank", "gohbetoch", "goh betoch", "gohbetochb"),
            compoundBodyPhrases = listOf("goh betoch bank", "goh betoch"),
            officialDomains = listOf("gohbetochbank.com"),
            iconKey = "bank",
            colorHex = 0xFF7C3AEDL
        ),
        EthiopianBankSpec(
            key = "TSEHAY",
            shortLabel = "Tsehay",
            fullNames = listOf("Tsehay Bank"),
            senderAliases = listOf("tsehay", "tsehaybank", "tsehay bank"),
            compoundBodyPhrases = listOf("tsehay bank"),
            officialDomains = listOf("tsehaybank.com.et"),
            iconKey = "bank",
            colorHex = 0xFFF59E0BL
        ),
        EthiopianBankSpec(
            key = "AHADU",
            shortLabel = "Ahadu",
            fullNames = listOf("Ahadu Bank"),
            senderAliases = listOf("ahadu", "ahadubank", "ahadu bank"),
            compoundBodyPhrases = listOf("ahadu bank"),
            officialDomains = listOf("ahadubank.com"),
            iconKey = "bank",
            colorHex = 0xFF6366F1L
        ),
        EthiopianBankSpec(
            key = "SIKET",
            shortLabel = "Siket",
            fullNames = listOf("Siket Bank"),
            senderAliases = listOf("siket", "siketbank", "siket bank"),
            compoundBodyPhrases = listOf("siket bank"),
            officialDomains = listOf("siketbank.com"),
            iconKey = "bank",
            colorHex = 0xFF14B8A6L
        ),
        EthiopianBankSpec(
            key = "MPESA",
            shortLabel = "M-Pesa",
            fullNames = listOf("M-Pesa", "Safaricom M-Pesa"),
            senderAliases = listOf("mpesa", "m-pesa", "safaricom", "safaricomet", "safaricommpesa", "safaricom m"),
            compoundBodyPhrases = listOf("m-pesa", "mpesa", "safaricom m-pesa"),
            officialDomains = listOf("safaricom.et", "m-pesa.et"),
            iconKey = "wallet",
            colorHex = 0xFF16A34AL
        ),
        EthiopianBankSpec(
            key = "KACHA",
            shortLabel = "Kacha",
            fullNames = listOf("Kacha"),
            senderAliases = listOf("kacha", "kachadfs", "kachawallet"),
            compoundBodyPhrases = listOf("kacha wallet", "kacha digital", "kacha pay"),
            officialDomains = listOf("kacha.et"),
            iconKey = "wallet",
            colorHex = 0xFF0EA5E9L
        ),
        EthiopianBankSpec(
            key = "YAYA",
            shortLabel = "Yaya",
            fullNames = listOf("Yaya Wallet"),
            senderAliases = listOf("yaya", "yayawallet", "yaya wallet"),
            compoundBodyPhrases = listOf("yaya wallet", "yaya pay"),
            officialDomains = listOf("yayawallet.com"),
            iconKey = "wallet",
            colorHex = 0xFF8B5CF6L
        ),
        EthiopianBankSpec(
            key = "EBIRR",
            shortLabel = "eBirr",
            fullNames = listOf("eBirr"),
            senderAliases = listOf("ebirr", "e-birr", "ebirrpay"),
            compoundBodyPhrases = listOf("ebirr", "e-birr"),
            officialDomains = listOf("ebirr.com"),
            iconKey = "wallet",
            colorHex = 0xFF0284C7L,
            isSharedPlatform = true
        )
    )

    private val specByKey: Map<String, EthiopianBankSpec> = specs.associateBy { it.key.uppercase(Locale.US) }

    private val financialAnchorVerbRegex = Regex(
        """(?i)\b(?:credited|debited|received|deposited|withdrawn|withdrew|transferred|paid|deducted|balance|bal\s*[:=]|ref(?:erence)?|txn|transaction|haftee|balansii)\b|ቀሪ\s*ሂሳብ|ገብቷል|ተወስዷል|ተላልፏል|ተከፍሏል"""
    )
    private val financialAnchorCurrencyRegex = Regex(
        """(?i)(?:ETB|Birr|Br\.?|ብር|Qarshii)\s*[0-9]|[0-9]\s*(?:ETB|Birr|Br\.?|ብር|Qarshii)"""
    )
    private val mobilePhoneSenderRegex = Regex("""^(?:\+?251|0)?[79]\d{8}$""")

    /**
     * Normalizes a raw SMS sender by lowercasing, stripping country prefix (+251/251) on numeric senders,
     * and stripping all spaces and punctuation (so "A.W.A.S.H.", "Awash-Bank", "Awash Bank" -> "awash"/"awashbank").
     */
    fun normalizeSenderToken(rawSender: String?): String {
        val raw = rawSender?.trim()?.lowercase(Locale.US) ?: return ""
        if (raw.isEmpty()) return ""
        val stripped = raw.replace(Regex("[^a-z0-9]+"), "")
        if (stripped.isEmpty()) return ""
        // Strip Ethiopia country prefix 251 ONLY for numeric shortcodes/numbers like +251889
        if (stripped.all { it.isDigit() } && stripped.startsWith("251") && stripped.length in 6..8) {
            return stripped.removePrefix("251")
        }
        return stripped
    }

    fun isUnmaskedPersonalPhoneSender(rawSender: String?): Boolean {
        val compact = rawSender?.trim()?.replace(Regex("[\\s\\-]+"), "").orEmpty()
        if (compact.isEmpty()) return false
        return mobilePhoneSenderRegex.matches(compact) ||
            (compact.count { it.isDigit() } >= 9 && !compact.any { it.isLetter() })
    }

    fun findByKey(accountKey: String?): EthiopianBankSpec? {
        val clean = accountKey?.trim()?.uppercase(Locale.US) ?: return null
        return specByKey[clean] ?: specs.firstOrNull {
            clean.removePrefix("CUSTOM_") in it.normalizedSenderAliases.map { a -> a.uppercase(Locale.US) }
        }
    }

    /**
     * Matches sender against known Ethiopian institutions (exact normalized sender match),
     * resolving shared eBirr platform to sub-institutions named in body/URL when present,
     * and falling back ONLY when sender matches NO known bank AND body contains a compound
     * bank name or official domain + financial anchor.
     */
    fun matchProvider(rawSender: String?, body: String? = null): MatchedProvider? {
        val senderNorm = normalizeSenderToken(rawSender)
        val exactMatch = if (senderNorm.isNotEmpty()) {
            specs.firstOrNull { senderNorm in it.normalizedSenderAliases }
        } else {
            null
        }

        if (exactMatch != null) {
            if (exactMatch.isSharedPlatform) {
                resolveSharedPlatformSubInstitution(body)?.let { sub ->
                    return MatchedProvider(sub, ProviderMatchKind.SHARED_PLATFORM_SUB_INSTITUTION)
                }
            }
            return MatchedProvider(exactMatch, ProviderMatchKind.EXACT_SENDER)
        }

        // Personal mobile numbers (+2519/09/+2517/07) are rejected for bank body fallback
        if (isUnmaskedPersonalPhoneSender(rawSender)) return null

        // Safe body fallback ONLY when sender did NOT match any known bank
        val fallback = matchSafeBodyFallback(body) ?: return null
        return MatchedProvider(fallback, ProviderMatchKind.SAFE_BODY_FALLBACK)
    }

    fun matchExactSender(rawSender: String?, body: String? = null): EthiopianBankSpec? {
        val senderNorm = normalizeSenderToken(rawSender)
        if (senderNorm.isEmpty()) return null
        val exact = specs.firstOrNull { senderNorm in it.normalizedSenderAliases } ?: return null
        if (exact.isSharedPlatform) {
            resolveSharedPlatformSubInstitution(body)?.let { return it }
        }
        return exact
    }

    fun resolveSharedPlatformSubInstitution(body: String?): EthiopianBankSpec? {
        val lower = body?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return null
        return specs
            .filter { !it.isSharedPlatform && it.builtInSender != SmsBankSender.TELEBIRR }
            .firstOrNull { spec ->
                spec.compoundBodyPhrases.any { lower.contains(it) } ||
                    spec.officialDomains.any { lower.contains(it) } ||
                    // eBirr sub-institution codes in URLs or partner labels
                    (spec.key == "COOP" && (lower.contains("coopay") || lower.contains("cbo"))) ||
                    (spec.key == "NIB" && lower.contains("nib")) ||
                    (spec.key == "WEGAGEN" && lower.contains("wegagen")) ||
                    (spec.key == "AHADU" && lower.contains("ahadu"))
            }
    }

    private fun matchSafeBodyFallback(body: String?): EthiopianBankSpec? {
        val normalizedBody = body?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (normalizedBody.isEmpty()) return null
        val lower = normalizedBody.lowercase(Locale.US)

        val hasFinancialAnchor = financialAnchorVerbRegex.containsMatchIn(normalizedBody) &&
            financialAnchorCurrencyRegex.containsMatchIn(normalizedBody)
        if (!hasFinancialAnchor) return null

        return specs.firstOrNull { spec ->
            spec.compoundBodyPhrases.any { phrase -> lower.contains(phrase) } ||
                spec.officialDomains.any { domain -> lower.contains(domain) }
        }
    }

    /**
     * Resolves a bank/wallet mention (full name, alias, short name) into its clean short label
     * (e.g. "Commercial Bank of Ethiopia" -> "CBE", "Awash International Bank" -> "Awash",
     * "Bank of Abyssinia" -> "Abyssinia"). Returns null if input is not a known bank/wallet.
     */
    fun resolveBankShortLabel(rawName: String?): String? {
        val clean = rawName?.trim()?.lowercase(Locale.US)
            ?.replace(Regex("[^a-z0-9\\s]+"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?: return null
        if (clean.isEmpty()) return null
        val compact = clean.replace(" ", "")

        if (compact == "ethiotelecom") return null

        for (spec in specs) {
            if (clean == spec.shortLabel.lowercase(Locale.US)) return spec.shortLabel
            if (spec.fullNames.any { it.lowercase(Locale.US) == clean }) return spec.shortLabel
            if (spec.compoundBodyPhrases.any { clean == it || clean.contains(it) }) return spec.shortLabel
            if (compact in spec.normalizedSenderAliases && !compact.all(Char::isDigit)) {
                return spec.shortLabel
            }
        }
        return null
    }

    /**
     * Finds a bank mentioned anywhere inside a reason/party string (e.g. "Amerti Kidane at Commercial Bank of Ethiopia")
     * returning Pair(bankShortLabel, matchedPhraseToStrip) or null.
     */
    fun findMentionedBankInText(rawText: String?): Pair<String, String>? {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.US)
        for (spec in specs) {
            for (phrase in (spec.fullNames + spec.compoundBodyPhrases)) {
                val idx = lower.indexOf(phrase.lowercase(Locale.US))
                if (idx >= 0) {
                    val matchedOriginal = text.substring(idx, idx + phrase.length)
                    return spec.shortLabel to matchedOriginal
                }
            }
        }
        // Check exact token match for short acronyms like CBE, BOA, AIB, CBO when clearly bank token
        val words = text.split(Regex("\\s+"))
        if (words.size <= 3) {
            for (spec in specs) {
                if (words.any { w ->
                        val cleaned = w.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                        cleaned == spec.shortLabel.lowercase(Locale.US) ||
                            cleaned in listOf("cbe", "boa", "awashbank", "telebirr", "dashen", "hibret", "amole", "mpesa") &&
                            cleaned in spec.normalizedSenderAliases
                    }
                ) {
                    val matchedWord = words.firstOrNull { w ->
                        val cleaned = w.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                        cleaned in spec.normalizedSenderAliases
                    }.orEmpty()
                    return spec.shortLabel to matchedWord
                }
            }
        }
        return null
    }

    fun inferByPaymentMethod(paymentMethod: String?): EthiopianBankSpec? {
        val raw = paymentMethod?.trim().orEmpty()
        if (raw.isEmpty()) return null
        findByKey(raw)?.let { return it }
        val lower = raw.lowercase(Locale.US)
        val norm = normalizeSenderToken(raw)
        return specs.firstOrNull { spec ->
            spec.shortLabel.equals(raw, ignoreCase = true) ||
                norm in spec.normalizedSenderAliases ||
                spec.compoundBodyPhrases.any { lower.contains(it) } ||
                spec.fullNames.any { lower.contains(it.lowercase(Locale.US)) }
        }
    }

    fun toCustomMatchSpec(spec: EthiopianBankSpec): CustomAccountMatchSpec =
        CustomAccountMatchSpec(
            accountKey = spec.accountKey,
            displayName = spec.shortLabel,
            senderPatterns = spec.senderAliases,
            iconKey = spec.iconKey,
            colorHex = spec.colorHex
        )

    fun isGenericChannelToken(token: String): Boolean {
        val clean = token.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        if (clean.isEmpty()) return true
        if (clean in setOf(
                "bank", "atm", "wallet", "account", "acct", "acc", "mobile", "branch",
                "transfer", "transferred", "received", "credited", "debited", "paid", "payment",
                "etb", "birr", "br", "qarshii", "ethiopia", "balance", "ref", "reference", "txn",
                "transaction", "dear", "customer", "valued", "you", "your"
            )
        ) return true
        return specs.any { spec ->
            clean == spec.key.lowercase(Locale.US).replace("_", "") ||
                clean == spec.shortLabel.lowercase(Locale.US).replace(" ", "") ||
                clean in spec.normalizedSenderAliases
        }
    }
}
