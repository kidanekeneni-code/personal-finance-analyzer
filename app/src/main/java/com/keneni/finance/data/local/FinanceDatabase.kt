package com.keneni.finance.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.keneni.finance.data.local.dao.BudgetDao
import com.keneni.finance.data.local.dao.CategoryDao
import com.keneni.finance.data.local.dao.HandledSmsKeyDao
import com.keneni.finance.data.local.dao.NotificationDao
import com.keneni.finance.data.local.dao.PendingSmsDao
import com.keneni.finance.data.local.dao.TransactionDao
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.FinanceTypeConverters
import com.keneni.finance.data.local.entity.HandledSmsKeyEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.TransactionEntity

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        PendingSmsEntity::class,
        HandledSmsKeyEntity::class,
        NotificationEntity::class
    ],
    version = 8,
    exportSchema = false
)
@TypeConverters(FinanceTypeConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingSmsDao(): PendingSmsDao
    abstract fun handledSmsKeyDao(): HandledSmsKeyDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        private const val DATABASE_NAME = "personal_finance_analyzer.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN isApproved INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_isApproved ON transactions(isApproved)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_sms` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `senderName` TEXT NOT NULL,
                        `rawSender` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `dateEpochMillis` INTEGER NOT NULL,
                        `referenceId` TEXT,
                        `dedupeKey` TEXT NOT NULL,
                        `bodyPreview` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_sms_dedupeKey` ON `pending_sms` (`dedupeKey`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `pending_sms` ADD COLUMN `isApproved` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `handled_sms_keys` (
                        `dedupeKey` TEXT NOT NULL PRIMARY KEY,
                        `handledAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `pending_sms` ADD COLUMN `detectedReason` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL DEFAULT 0,
                        `type` TEXT NOT NULL DEFAULT 'INFO',
                        `dedupeKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_dedupeKey` ON `notifications` (`dedupeKey`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN counterpartyAccountMasked TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE pending_sms ADD COLUMN counterpartyAccountMasked TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isCategoryPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: FinanceDatabase? = null

        fun getInstance(context: Context): FinanceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinanceDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
