package com.keneni.finance.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter

enum class TransactionType {
    INCOME,
    EXPENSE
}

enum class TransactionSource(val label: String) {
    MANUAL("Manual"),
    SMS("SMS")
}

class FinanceTypeConverters {
    @TypeConverter
    fun fromTransactionType(type: TransactionType): String = type.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType =
        TransactionType.entries.firstOrNull { it.name == value } ?: TransactionType.EXPENSE

    @TypeConverter
    fun fromTransactionSource(source: TransactionSource): String = source.name

    @TypeConverter
    fun toTransactionSource(value: String): TransactionSource =
        TransactionSource.entries.firstOrNull { it.name == value } ?: TransactionSource.MANUAL
}

@Entity(
    tableName = "sim_profiles",
    indices = [
        Index(value = ["subscriptionId"]),
        Index(value = ["isDefault"]),
        Index(value = ["isUnknownBucket"])
    ]
)
data class SimProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Int? = null,
    val slotIndex: Int? = null,
    val name: String,
    val carrierName: String? = null,
    val maskedNumber: String? = null,
    val colorHex: Long = 0xFF2563EBL,
    val iconKey: String = "sim_1",
    val isDefault: Boolean = false,
    val isHidden: Boolean = false,
    val isUnknownBucket: Boolean = false,
    val needsNamingPrompt: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val MAIN_SIM_ID: Long = 1L
        const val UNKNOWN_SIM_DEFAULT_NAME = "Unknown SIM"
        const val MAIN_SIM_DEFAULT_NAME = "Main SIM"
    }
}

@Entity(
    tableName = "sim_accounts",
    indices = [
        Index(value = ["simProfileId", "senderName"], unique = true),
        Index(value = ["simProfileId"])
    ]
)
data class SimAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val senderName: String,
    val balance: Double,
    val dateEpochMillis: Long,
    val snippetMasked: String = "",
    val accountDigitsMasked: String = "",
    val reason: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateEpochMillis"]),
        Index(value = ["categoryId"]),
        Index(value = ["type"]),
        Index(value = ["isApproved"]),
        Index(value = ["simProfileId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val type: TransactionType,
    val categoryId: Long,
    val dateEpochMillis: Long,
    val note: String = "",
    val paymentMethod: String = "Cash",
    val source: TransactionSource = TransactionSource.MANUAL,
    val isApproved: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val counterpartyAccountMasked: String? = null,
    val isCategoryPinned: Boolean = false,
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val smsSubscriptionId: Int? = null
)

data class TransactionWithCategory(
    @Embedded val transaction: TransactionEntity,
    @Relation(
        parentColumn = "categoryId",
        entityColumn = "id"
    )
    val category: CategoryEntity?
)

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["yearMonth", "categoryId", "simProfileId"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val yearMonth: String, // Format: "YYYY-MM"
    val categoryId: Long = OVERALL_BUDGET_CATEGORY_ID,
    val limitAmount: Double,
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID
) {
    companion object {
        const val OVERALL_BUDGET_CATEGORY_ID: Long = -1L
    }
}

@Entity(
    tableName = "pending_sms",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["simProfileId"])
    ]
)
data class PendingSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderName: String,
    val rawSender: String,
    val amount: Double,
    val dateEpochMillis: Long,
    val referenceId: String? = null,
    val dedupeKey: String,
    val bodyPreview: String = "",
    val detectedReason: String = "",
    val isApproved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val counterpartyAccountMasked: String? = null,
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val smsSubscriptionId: Int? = null
)

@Entity(tableName = "handled_sms_keys")
data class HandledSmsKeyEntity(
    @PrimaryKey val dedupeKey: String,
    val handledAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["simProfileId"])
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val type: String = "INFO",
    val dedupeKey: String,
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID
)

@Entity(
    tableName = "registered_accounts",
    indices = [
        Index(value = ["accountKey"], unique = true)
    ]
)
data class RegisteredAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountKey: String,
    val displayName: String,
    val senderPatterns: String,
    val iconKey: String = "bank",
    val colorHex: Long = 0xFF0EA5E9L,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun patternsList(): List<String> =
        senderPatterns.split('|', ',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(displayName) }

    fun toMatchSpec(): com.keneni.finance.sms.CustomAccountMatchSpec =
        com.keneni.finance.sms.CustomAccountMatchSpec(
            accountKey = accountKey,
            displayName = displayName,
            senderPatterns = patternsList(),
            iconKey = iconKey,
            colorHex = colorHex
        )
}

@Entity(
    tableName = "detected_account_candidates",
    indices = [
        Index(value = ["senderKey", "maskedAccountTail", "simProfileId"], unique = true),
        Index(value = ["simProfileId"]),
        Index(value = ["status"])
    ]
)
data class DetectedAccountCandidateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderKey: String,
    val rawSender: String,
    val suggestedName: String,
    val maskedAccountTail: String = "",
    val sampleSnippet: String = "",
    val detectedBalance: Double? = null,
    val detectedAmount: Double? = null,
    val isIncoming: Boolean? = null,
    val confidenceScore: Int = 0,
    val latestSmsDateMillis: Long = System.currentTimeMillis(),
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val status: String = STATUS_PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_ADDED = "ADDED"
        const val STATUS_IGNORED = "IGNORED"
    }
}

@Entity(
    tableName = "ignored_senders",
    indices = [
        Index(value = ["senderKey"], unique = true)
    ]
)
data class IgnoredSenderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderKey: String,
    val rawSender: String,
    val displayLabel: String,
    val maskedAccountTail: String = "",
    val simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val createdAt: Long = System.currentTimeMillis()
)
