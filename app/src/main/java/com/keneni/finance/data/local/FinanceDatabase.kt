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
import com.keneni.finance.data.local.dao.DetectedAccountCandidateDao
import com.keneni.finance.data.local.dao.HandledSmsKeyDao
import com.keneni.finance.data.local.dao.IgnoredSenderDao
import com.keneni.finance.data.local.dao.LearnedReasonPatternDao
import com.keneni.finance.data.local.dao.NotificationDao
import com.keneni.finance.data.local.dao.PendingSmsDao
import com.keneni.finance.data.local.dao.PreservedMoneyDao
import com.keneni.finance.data.local.dao.RegisteredAccountDao
import com.keneni.finance.data.local.dao.SavingsContributionDao
import com.keneni.finance.data.local.dao.SavingsGoalDao
import com.keneni.finance.data.local.dao.SimAccountDao
import com.keneni.finance.data.local.dao.SimProfileDao
import com.keneni.finance.data.local.dao.TransactionDao
import com.keneni.finance.data.local.dao.VerifyReasonQueueDao
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.FinanceTypeConverters
import com.keneni.finance.data.local.entity.HandledSmsKeyEntity
import com.keneni.finance.data.local.entity.IgnoredSenderEntity
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import com.keneni.finance.data.local.entity.RegisteredAccountEntity
import com.keneni.finance.data.local.entity.SavingsContributionEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity

@Database(
    entities = [
        SimProfileEntity::class,
        SimAccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        PendingSmsEntity::class,
        HandledSmsKeyEntity::class,
        NotificationEntity::class,
        RegisteredAccountEntity::class,
        DetectedAccountCandidateEntity::class,
        IgnoredSenderEntity::class,
        LearnedReasonPatternEntity::class,
        SavingsGoalEntity::class,
        SavingsContributionEntity::class,
        VerifyReasonQueueEntity::class,
        PreservedMoneyEntity::class
    ],
    version = 15,
    exportSchema = false
)
@TypeConverters(FinanceTypeConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun simProfileDao(): SimProfileDao
    abstract fun simAccountDao(): SimAccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingSmsDao(): PendingSmsDao
    abstract fun handledSmsKeyDao(): HandledSmsKeyDao
    abstract fun notificationDao(): NotificationDao
    abstract fun registeredAccountDao(): RegisteredAccountDao
    abstract fun detectedAccountCandidateDao(): DetectedAccountCandidateDao
    abstract fun ignoredSenderDao(): IgnoredSenderDao
    abstract fun learnedReasonPatternDao(): LearnedReasonPatternDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun savingsContributionDao(): SavingsContributionDao
    abstract fun verifyReasonQueueDao(): VerifyReasonQueueDao
    abstract fun preservedMoneyDao(): PreservedMoneyDao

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

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sim_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subscriptionId` INTEGER DEFAULT NULL,
                        `slotIndex` INTEGER DEFAULT NULL,
                        `name` TEXT NOT NULL,
                        `carrierName` TEXT DEFAULT NULL,
                        `maskedNumber` TEXT DEFAULT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL DEFAULT 0,
                        `isHidden` INTEGER NOT NULL DEFAULT 0,
                        `isUnknownBucket` INTEGER NOT NULL DEFAULT 0,
                        `needsNamingPrompt` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL,
                        `lastSeenAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sim_profiles_subscriptionId` ON `sim_profiles` (`subscriptionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sim_profiles_isDefault` ON `sim_profiles` (`isDefault`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sim_profiles_isUnknownBucket` ON `sim_profiles` (`isUnknownBucket`)")

                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `sim_profiles`
                    (`id`, `subscriptionId`, `slotIndex`, `name`, `carrierName`, `maskedNumber`, `colorHex`, `iconKey`, `isDefault`, `isHidden`, `isUnknownBucket`, `needsNamingPrompt`, `createdAt`, `lastSeenAt`)
                    VALUES (1, NULL, 0, 'Main SIM', NULL, NULL, 4280640491, 'sim_1', 1, 0, 0, 0, $now, $now)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sim_accounts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `senderName` TEXT NOT NULL,
                        `balance` REAL NOT NULL,
                        `dateEpochMillis` INTEGER NOT NULL,
                        `snippetMasked` TEXT NOT NULL DEFAULT '',
                        `accountDigitsMasked` TEXT NOT NULL DEFAULT '',
                        `reason` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sim_accounts_simProfileId_senderName` ON `sim_accounts` (`simProfileId`, `senderName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sim_accounts_simProfileId` ON `sim_accounts` (`simProfileId`)")

                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `simProfileId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `smsSubscriptionId` INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_simProfileId` ON `transactions` (`simProfileId`)")

                db.execSQL("DROP INDEX IF EXISTS `index_budgets_yearMonth_categoryId`")
                db.execSQL("ALTER TABLE `budgets` ADD COLUMN `simProfileId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId_simProfileId` ON `budgets` (`yearMonth`, `categoryId`, `simProfileId`)")

                db.execSQL("ALTER TABLE `pending_sms` ADD COLUMN `simProfileId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `pending_sms` ADD COLUMN `smsSubscriptionId` INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sms_simProfileId` ON `pending_sms` (`simProfileId`)")

                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `simProfileId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_simProfileId` ON `notifications` (`simProfileId`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `registered_accounts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `accountKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `senderPatterns` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL DEFAULT 'bank',
                        `colorHex` INTEGER NOT NULL DEFAULT 4279150057,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_registered_accounts_accountKey` ON `registered_accounts` (`accountKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `detected_account_candidates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `senderKey` TEXT NOT NULL,
                        `rawSender` TEXT NOT NULL,
                        `suggestedName` TEXT NOT NULL,
                        `maskedAccountTail` TEXT NOT NULL DEFAULT '',
                        `sampleSnippet` TEXT NOT NULL DEFAULT '',
                        `detectedBalance` REAL DEFAULT NULL,
                        `detectedAmount` REAL DEFAULT NULL,
                        `isIncoming` INTEGER DEFAULT NULL,
                        `confidenceScore` INTEGER NOT NULL DEFAULT 0,
                        `latestSmsDateMillis` INTEGER NOT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_detected_account_candidates_senderKey_maskedAccountTail_simProfileId` ON `detected_account_candidates` (`senderKey`, `maskedAccountTail`, `simProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_detected_account_candidates_simProfileId` ON `detected_account_candidates` (`simProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_detected_account_candidates_status` ON `detected_account_candidates` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ignored_senders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `senderKey` TEXT NOT NULL,
                        `rawSender` TEXT NOT NULL,
                        `displayLabel` TEXT NOT NULL,
                        `maskedAccountTail` TEXT NOT NULL DEFAULT '',
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ignored_senders_senderKey` ON `ignored_senders` (`senderKey`)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sim_profiles` ADD COLUMN `isRemovedFromDevice` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `isNoteUserEdited` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `reasonSource` TEXT NOT NULL DEFAULT 'AUTO'")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `reasonParserVersion` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `reasonConfidence` TEXT NOT NULL DEFAULT 'HIGH'")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `counterpartyBank` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `simAttributionStatus` TEXT NOT NULL DEFAULT 'CONFIRMED'")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `excludeFromRunway` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("DROP INDEX IF EXISTS `index_ignored_senders_senderKey`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ignored_senders_senderKey_simProfileId_maskedAccountTail` ON `ignored_senders` (`senderKey`, `simProfileId`, `maskedAccountTail`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ignored_senders_senderKey` ON `ignored_senders` (`senderKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ignored_senders_simProfileId` ON `ignored_senders` (`simProfileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `learned_reason_patterns` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `providerKey` TEXT NOT NULL,
                        `senderPattern` TEXT NOT NULL DEFAULT '',
                        `direction` TEXT NOT NULL,
                        `signatureTokens` TEXT NOT NULL,
                        `merchantOrCounterparty` TEXT NOT NULL DEFAULT '',
                        `minAmount` REAL DEFAULT NULL,
                        `maxAmount` REAL DEFAULT NULL,
                        `targetReason` TEXT NOT NULL,
                        `targetCategoryName` TEXT NOT NULL DEFAULT '',
                        `matchCount` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_reason_patterns_providerKey_direction` ON `learned_reason_patterns` (`providerKey`, `direction`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_reason_patterns_updatedAt` ON `learned_reason_patterns` (`updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `name` TEXT NOT NULL,
                        `targetAmount` REAL NOT NULL,
                        `startingAmount` REAL NOT NULL DEFAULT 0.0,
                        `currentSavedAmount` REAL NOT NULL DEFAULT 0.0,
                        `targetDateEpochMillis` INTEGER NOT NULL,
                        `frequency` TEXT NOT NULL DEFAULT 'WEEKLY',
                        `linkedAccountKey` TEXT DEFAULT NULL,
                        `isPaused` INTEGER NOT NULL DEFAULT 0,
                        `isOpenEnded` INTEGER NOT NULL DEFAULT 0,
                        `completedAt` INTEGER DEFAULT NULL,
                        `outcomeNotifiedAt` INTEGER DEFAULT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_simProfileId` ON `savings_goals` (`simProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_isPaused` ON `savings_goals` (`isPaused`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_contributions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goalId` INTEGER NOT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `amount` REAL NOT NULL,
                        `dateEpochMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_goalId` ON `savings_contributions` (`goalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_simProfileId` ON `savings_contributions` (`simProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_dateEpochMillis` ON `savings_contributions` (`dateEpochMillis`)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sim_accounts` ADD COLUMN `explicitBalance` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `sim_accounts` ADD COLUMN `explicitBalanceDateMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `sim_accounts` SET `explicitBalance` = `balance`, `explicitBalanceDateMillis` = `dateEpochMillis` WHERE `explicitBalance` IS NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `accountKey` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `savingsPromptStatus` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `manualDailyLimit` REAL DEFAULT NULL")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `reportedBalance` REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE `sim_accounts` ADD COLUMN `postAnchorAdjustmentCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sim_accounts` ADD COLUMN `postAnchorDelta` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `verify_reason_queue` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `transactionId` INTEGER NOT NULL,
                        `dedupeKey` TEXT NOT NULL,
                        `senderKey` TEXT NOT NULL,
                        `bankDisplayName` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `isIncoming` INTEGER NOT NULL,
                        `dateEpochMillis` INTEGER NOT NULL,
                        `detectedReason` TEXT NOT NULL DEFAULT '',
                        `reasonConfidence` TEXT NOT NULL DEFAULT 'NONE',
                        `bodyPreview` TEXT NOT NULL DEFAULT '',
                        `counterpartyMasked` TEXT DEFAULT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `simName` TEXT NOT NULL DEFAULT 'Main SIM',
                        `isFriendOrSecondarySim` INTEGER NOT NULL DEFAULT 0,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_verify_reason_queue_transactionId` ON `verify_reason_queue` (`transactionId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_verify_reason_queue_dedupeKey` ON `verify_reason_queue` (`dedupeKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_verify_reason_queue_status` ON `verify_reason_queue` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_verify_reason_queue_simProfileId` ON `verify_reason_queue` (`simProfileId`)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `preserved_money` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `simProfileId` INTEGER NOT NULL DEFAULT 1,
                        `reason` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `payDateEpochMillis` INTEGER DEFAULT NULL,
                        `accountKey` TEXT DEFAULT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `paidExpenseTxId` INTEGER DEFAULT NULL,
                        `reminderNotifiedAt` INTEGER DEFAULT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_preserved_money_simProfileId` ON `preserved_money` (`simProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_preserved_money_status` ON `preserved_money` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_preserved_money_payDateEpochMillis` ON `preserved_money` (`payDateEpochMillis`)")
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
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
