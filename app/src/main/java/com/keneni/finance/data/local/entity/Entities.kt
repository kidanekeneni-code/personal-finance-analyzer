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
        Index(value = ["isApproved"])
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
    val isCategoryPinned: Boolean = false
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
    indices = [Index(value = ["yearMonth", "categoryId"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val yearMonth: String, // Format: "YYYY-MM"
    val categoryId: Long = OVERALL_BUDGET_CATEGORY_ID,
    val limitAmount: Double
) {
    companion object {
        const val OVERALL_BUDGET_CATEGORY_ID: Long = -1L
    }
}

@Entity(
    tableName = "pending_sms",
    indices = [Index(value = ["dedupeKey"], unique = true)]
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
    val counterpartyAccountMasked: String? = null
)

@Entity(tableName = "handled_sms_keys")
data class HandledSmsKeyEntity(
    @PrimaryKey val dedupeKey: String,
    val handledAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notifications",
    indices = [Index(value = ["dedupeKey"], unique = true)]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val type: String = "INFO",
    val dedupeKey: String
)


