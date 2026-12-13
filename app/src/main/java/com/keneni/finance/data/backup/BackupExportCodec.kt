package com.keneni.finance.data.backup

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.preferences.UserPreferences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class BackupSettingsSnapshot(
    val smsDetectionEnabled: Boolean,
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val isDarkTheme: Boolean = true
)

data class ValidatedBackupData(
    val formatVersion: Int,
    val exportedAtEpochMillis: Long,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val settings: BackupSettingsSnapshot
)

/**
 * Pure Kotlin CSV and JSON backup codec with strict schema validation and zero Android dependencies.
 */
object BackupExportCodec {
    const val CURRENT_BACKUP_VERSION = 1
    const val APP_IDENTIFIER = "Personal Finance Analyzer"
    const val CSV_HEADER = "date,type,amount,category,reason,source"

    fun encodeApprovedTransactionsCsv(
        transactions: List<TransactionEntity>,
        categoriesById: Map<Long, CategoryEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val approvedSorted = transactions
            .filter { it.isApproved }
            .sortedWith(
                compareByDescending<TransactionEntity> { it.dateEpochMillis }
                    .thenByDescending { it.createdAt }
            )

        val sb = StringBuilder()
        sb.appendLine(CSV_HEADER)
        for (tx in approvedSorted) {
            val isoDate = Instant.ofEpochMilli(tx.dateEpochMillis)
                .atZone(zoneId)
                .toLocalDate()
                .format(dateFormatter)
            val categoryName = categoriesById[tx.categoryId]?.name ?: "Other"
            val rawReason = when {
                tx.note.isNotBlank() -> tx.note
                !tx.title.equals(categoryName, ignoreCase = true) -> tx.title
                else -> ""
            }
            val description = com.keneni.finance.data.local.ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits(rawReason, tx.type)
            val row = listOf(
                csvEscape(isoDate),
                csvEscape(tx.type.name),
                String.format(Locale.US, "%.2f", tx.amount),
                csvEscape(categoryName),
                csvEscape(description),
                csvEscape(tx.source.label)
            ).joinToString(",")
            sb.appendLine(row)
        }
        return sb.toString()
    }

    fun csvEscape(value: String): String {
        val escapedQuotes = value.replace("\"", "\"\"")
        return if (
            escapedQuotes.contains(',') ||
            escapedQuotes.contains('"') ||
            escapedQuotes.contains('\n') ||
            escapedQuotes.contains('\r')
        ) {
            "\"$escapedQuotes\""
        } else {
            escapedQuotes
        }
    }

    fun encodeJsonBackup(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        settings: BackupSettingsSnapshot,
        exportedAtEpochMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"app\": ").append(jsonString(APP_IDENTIFIER)).append(",\n")
        sb.append("  \"formatVersion\": ").append(CURRENT_BACKUP_VERSION).append(",\n")
        sb.append("  \"exportedAt\": ").append(exportedAtEpochMillis).append(",\n")

        sb.append("  \"settings\": {\n")
        sb.append("    \"smsDetectionEnabled\": ").append(settings.smsDetectionEnabled).append(",\n")
        sb.append("    \"currencyCode\": ").append(jsonString(settings.currencyCode)).append(",\n")
        sb.append("    \"isDarkTheme\": ").append(settings.isDarkTheme).append("\n")
        sb.append("  },\n")

        sb.append("  \"categories\": [")
        if (categories.isNotEmpty()) sb.append('\n')
        categories.forEachIndexed { idx, cat ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(cat.id).append(",\n")
            sb.append("      \"name\": ").append(jsonString(cat.name)).append(",\n")
            sb.append("      \"type\": ").append(jsonString(cat.type.name)).append(",\n")
            sb.append("      \"iconKey\": ").append(jsonString(cat.iconKey)).append(",\n")
            sb.append("      \"colorHex\": ").append(cat.colorHex).append(",\n")
            sb.append("      \"isDefault\": ").append(cat.isDefault).append("\n")
            sb.append("    }")
            if (idx < categories.lastIndex) sb.append(',')
            sb.append('\n')
        }
        if (categories.isNotEmpty()) sb.append("  ")
        sb.append("],\n")

        sb.append("  \"transactions\": [")
        if (transactions.isNotEmpty()) sb.append('\n')
        transactions.forEachIndexed { idx, tx ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(tx.id).append(",\n")
            sb.append("      \"title\": ").append(jsonString(tx.title)).append(",\n")
            sb.append("      \"amount\": ").append(tx.amount).append(",\n")
            sb.append("      \"type\": ").append(jsonString(tx.type.name)).append(",\n")
            sb.append("      \"categoryId\": ").append(tx.categoryId).append(",\n")
            sb.append("      \"dateEpochMillis\": ").append(tx.dateEpochMillis).append(",\n")
            sb.append("      \"note\": ").append(jsonString(tx.note)).append(",\n")
            sb.append("      \"reason\": ").append(jsonString(tx.note)).append(",\n")
            sb.append("      \"paymentMethod\": ").append(jsonString(tx.paymentMethod)).append(",\n")
            sb.append("      \"source\": ").append(jsonString(tx.source.name)).append(",\n")
            sb.append("      \"isApproved\": ").append(tx.isApproved).append(",\n")
            sb.append("      \"isCategoryPinned\": ").append(tx.isCategoryPinned).append(",\n")
            sb.append("      \"createdAt\": ").append(tx.createdAt)
            if (tx.counterpartyAccountMasked != null) {
                sb.append(",\n      \"counterpartyAccountMasked\": ").append(jsonString(tx.counterpartyAccountMasked))
            }
            sb.append("\n    }")
            if (idx < transactions.lastIndex) sb.append(',')
            sb.append('\n')
        }
        if (transactions.isNotEmpty()) sb.append("  ")
        sb.append("]\n")
        sb.append("}")
        return sb.toString()
    }

    fun parseAndValidateJsonBackup(jsonString: String): Result<ValidatedBackupData> = runCatching {
        if (jsonString.isBlank()) {
            throw IllegalArgumentException("Backup file is empty.")
        }

        val parsed = PureJsonParser(jsonString).parseRootObject()

        val formatVersion = parsed.requireInt("formatVersion")
        if (formatVersion != CURRENT_BACKUP_VERSION) {
            throw IllegalArgumentException("Unsupported backup version: $formatVersion")
        }

        val exportedAt = parsed.requireLong("exportedAt")
        if (exportedAt < 0L) {
            throw IllegalArgumentException("Invalid backup timestamp.")
        }

        val settingsObj = parsed.requireObject("settings")
        val smsDetectionEnabled = settingsObj.requireBoolean("smsDetectionEnabled")
        val currencyCode = settingsObj.optionalString("currencyCode", UserPreferences.DEFAULT_CURRENCY)
        if (currencyCode.isBlank()) {
            throw IllegalArgumentException("Invalid currency setting in backup.")
        }
        val isDarkTheme = settingsObj.optionalBoolean("isDarkTheme", true)

        val categoryArray = parsed.requireArray("categories")
        val categories = mutableListOf<CategoryEntity>()
        val seenCategoryIds = HashSet<Long>()

        for ((index, element) in categoryArray.withIndex()) {
            val obj = element.asObject("Category #$index must be an object.")
            val id = obj.requireLong("id")
            if (id <= 0L) throw IllegalArgumentException("Category #$index has invalid ID: $id")
            if (!seenCategoryIds.add(id)) {
                throw IllegalArgumentException("Duplicate category ID in backup: $id")
            }

            val name = obj.requireString("name")
            if (name.isBlank()) throw IllegalArgumentException("Category #$index has blank name.")

            val typeRaw = obj.requireString("type")
            val type = TransactionType.entries.firstOrNull { it.name == typeRaw }
                ?: throw IllegalArgumentException("Category #$index has invalid type: $typeRaw")

            val iconKey = obj.requireString("iconKey")
            if (iconKey.isBlank()) throw IllegalArgumentException("Category #$index has blank iconKey.")

            val colorHex = obj.requireLong("colorHex")
            val isDefault = obj.requireBoolean("isDefault")

            categories.add(
                CategoryEntity(
                    id = id,
                    name = name,
                    type = type,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    isDefault = isDefault
                )
            )
        }

        val categoriesById = categories.associateBy { it.id }

        val txArray = parsed.requireArray("transactions")
        val transactions = mutableListOf<TransactionEntity>()
        val seenTxIds = HashSet<Long>()

        for ((index, element) in txArray.withIndex()) {
            val obj = element.asObject("Transaction #$index must be an object.")
            val id = obj.requireLong("id")
            if (id <= 0L) throw IllegalArgumentException("Transaction #$index has invalid ID: $id")
            if (!seenTxIds.add(id)) {
                throw IllegalArgumentException("Duplicate transaction ID in backup: $id")
            }

            val title = obj.requireString("title")
            val amount = obj.requireDouble("amount")
            if (!amount.isFinite() || amount <= 0.0) {
                throw IllegalArgumentException("Transaction #$index has invalid amount: $amount")
            }

            val typeRaw = obj.requireString("type")
            val type = TransactionType.entries.firstOrNull { it.name == typeRaw }
                ?: throw IllegalArgumentException("Transaction #$index has invalid type: $typeRaw")

            val categoryId = obj.requireLong("categoryId")
            val matchedCategory = categoriesById[categoryId]
                ?: throw IllegalArgumentException("Transaction #$index references missing category ID: $categoryId")
            if (matchedCategory.type != type) {
                throw IllegalArgumentException("Transaction #$index category type mismatch for ID $categoryId")
            }

            val dateEpochMillis = obj.requireLong("dateEpochMillis")
            if (dateEpochMillis < 0L) {
                throw IllegalArgumentException("Transaction #$index has invalid date.")
            }

            val legacyNote = obj.optionalString("note", "")
            val reasonField = obj.optionalString("reason", "")
            val note = if (reasonField.isNotEmpty()) reasonField else legacyNote
            val paymentMethod = obj.optionalString("paymentMethod", "Cash")

            val sourceRaw = obj.requireString("source")
            val source = TransactionSource.entries.firstOrNull { it.name == sourceRaw }
                ?: throw IllegalArgumentException("Transaction #$index has invalid source: $sourceRaw")

            val isApproved = obj.requireBoolean("isApproved")
            val isCategoryPinned = obj.optionalBoolean("isCategoryPinned", false)
            val createdAt = obj.optionalLong("createdAt", dateEpochMillis)
            val counterpartyAccountMasked = obj.optionalNullableString("counterpartyAccountMasked")

            transactions.add(
                TransactionEntity(
                    id = id,
                    title = title,
                    amount = amount,
                    type = type,
                    categoryId = categoryId,
                    dateEpochMillis = dateEpochMillis,
                    note = note,
                    paymentMethod = paymentMethod,
                    source = source,
                    isApproved = isApproved,
                    createdAt = createdAt,
                    counterpartyAccountMasked = counterpartyAccountMasked,
                    isCategoryPinned = isCategoryPinned
                )
            )
        }

        ValidatedBackupData(
            formatVersion = formatVersion,
            exportedAtEpochMillis = exportedAt,
            categories = categories,
            transactions = transactions,
            settings = BackupSettingsSnapshot(
                smsDetectionEnabled = smsDetectionEnabled,
                currencyCode = currencyCode,
                isDarkTheme = isDarkTheme
            )
        )
    }

    private fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 4)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}

private sealed interface JsonNode {
    data class Obj(val entries: Map<String, JsonNode>) : JsonNode
    data class Arr(val items: List<JsonNode>) : JsonNode
    data class Str(val value: String) : JsonNode
    data class Num(val raw: String) : JsonNode
    data class Bool(val value: Boolean) : JsonNode
    data object Null : JsonNode
}

private fun JsonNode.asObject(errorMessage: String): JsonNode.Obj =
    this as? JsonNode.Obj ?: throw IllegalArgumentException(errorMessage)

private fun JsonNode.Obj.requireObject(key: String): JsonNode.Obj {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    return value as? JsonNode.Obj ?: throw IllegalArgumentException("Field '$key' must be an object.")
}

private fun JsonNode.Obj.requireArray(key: String): List<JsonNode> {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    return (value as? JsonNode.Arr)?.items
        ?: throw IllegalArgumentException("Field '$key' must be an array.")
}

private fun JsonNode.Obj.requireString(key: String): String {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    return (value as? JsonNode.Str)?.value
        ?: throw IllegalArgumentException("Field '$key' must be a string.")
}

private fun JsonNode.Obj.optionalString(key: String, default: String): String {
    val value = entries[key] ?: return default
    return (value as? JsonNode.Str)?.value
        ?: throw IllegalArgumentException("Field '$key' must be a string.")
}

private fun JsonNode.Obj.optionalNullableString(key: String): String? {
    val value = entries[key] ?: return null
    if (value is JsonNode.Null) return null
    return (value as? JsonNode.Str)?.value
}

private fun JsonNode.Obj.requireBoolean(key: String): Boolean {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    return (value as? JsonNode.Bool)?.value
        ?: throw IllegalArgumentException("Field '$key' must be a boolean.")
}

private fun JsonNode.Obj.optionalBoolean(key: String, default: Boolean): Boolean {
    val value = entries[key] ?: return default
    return (value as? JsonNode.Bool)?.value
        ?: throw IllegalArgumentException("Field '$key' must be a boolean.")
}

private fun JsonNode.Obj.requireInt(key: String): Int {
    val longVal = requireLong(key)
    if (longVal !in Int.MIN_VALUE..Int.MAX_VALUE) {
        throw IllegalArgumentException("Field '$key' is out of range.")
    }
    return longVal.toInt()
}

private fun JsonNode.Obj.requireLong(key: String): Long {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    val raw = (value as? JsonNode.Num)?.raw
        ?: throw IllegalArgumentException("Field '$key' must be an integer.")
    if (raw.contains('.') || raw.contains('e', ignoreCase = true)) {
        throw IllegalArgumentException("Field '$key' must be an integer.")
    }
    return raw.toLongOrNull()
        ?: throw IllegalArgumentException("Field '$key' is not a valid integer.")
}

private fun JsonNode.Obj.optionalLong(key: String, default: Long): Long {
    if (!entries.containsKey(key)) return default
    return requireLong(key)
}

private fun JsonNode.Obj.requireDouble(key: String): Double {
    val value = entries[key] ?: throw IllegalArgumentException("Missing required field: $key")
    val raw = (value as? JsonNode.Num)?.raw
        ?: throw IllegalArgumentException("Field '$key' must be a number.")
    return raw.toDoubleOrNull()
        ?: throw IllegalArgumentException("Field '$key' is not a valid number.")
}

private class PureJsonParser(private val input: String) {
    private var pos = 0

    fun parseRootObject(): JsonNode.Obj {
        skipWhitespace()
        val value = parseValue()
        skipWhitespace()
        if (pos != input.length) {
            throw IllegalArgumentException("Unexpected trailing characters in JSON.")
        }
        return value as? JsonNode.Obj
            ?: throw IllegalArgumentException("Backup root must be a JSON object.")
    }

    private fun parseValue(): JsonNode {
        skipWhitespace()
        if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON.")
        return when (val ch = input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> JsonNode.Str(parseString())
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos")
        }
    }

    private fun parseObject(): JsonNode.Obj {
        expect('{')
        skipWhitespace()
        val map = LinkedHashMap<String, JsonNode>()
        if (peek() == '}') {
            pos++
            return JsonNode.Obj(map)
        }
        while (true) {
            skipWhitespace()
            if (peek() != '"') throw IllegalArgumentException("Expected object key at position $pos")
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return JsonNode.Obj(map)
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at position $pos")
            }
        }
    }

    private fun parseArray(): JsonNode.Arr {
        expect('[')
        skipWhitespace()
        val list = ArrayList<JsonNode>()
        if (peek() == ']') {
            pos++
            return JsonNode.Arr(list)
        }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return JsonNode.Arr(list)
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at position $pos")
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) throw IllegalArgumentException("Unterminated escape sequence.")
                    when (val esc = input[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) {
                                throw IllegalArgumentException("Invalid unicode escape at position $pos")
                            }
                            val hex = input.substring(pos, pos + 4)
                            val code = hex.toIntOrNull(16)
                                ?: throw IllegalArgumentException("Invalid unicode escape '\\u$hex'")
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> {
                    if (ch.code < 0x20) {
                        throw IllegalArgumentException("Unescaped control character in string.")
                    }
                    sb.append(ch)
                }
            }
        }
        throw IllegalArgumentException("Unterminated string literal.")
    }

    private fun parseBoolean(): JsonNode.Bool {
        return if (input.startsWith("true", pos)) {
            pos += 4
            JsonNode.Bool(true)
        } else if (input.startsWith("false", pos)) {
            pos += 5
            JsonNode.Bool(false)
        } else {
            throw IllegalArgumentException("Invalid boolean literal at position $pos")
        }
    }

    private fun parseNull(): JsonNode.Null {
        if (input.startsWith("null", pos)) {
            pos += 4
            return JsonNode.Null
        }
        throw IllegalArgumentException("Invalid null literal at position $pos")
    }

    private fun parseNumber(): JsonNode.Num {
        val start = pos
        if (input[pos] == '-') pos++
        if (pos >= input.length || input[pos] !in '0'..'9') {
            throw IllegalArgumentException("Invalid number at position $start")
        }
        if (input[pos] == '0') {
            pos++
        } else {
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && input[pos] == '.') {
            pos++
            if (pos >= input.length || input[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid fractional number at position $start")
            }
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            if (pos >= input.length || input[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid exponent at position $start")
            }
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        return JsonNode.Num(input.substring(start, pos))
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos] in charArrayOf(' ', '\n', '\r', '\t')) {
            pos++
        }
    }

    private fun peek(): Char? = if (pos < input.length) input[pos] else null

    private fun expect(expected: Char) {
        if (pos >= input.length || input[pos] != expected) {
            throw IllegalArgumentException("Expected '$expected' at position $pos")
        }
        pos++
    }
}
