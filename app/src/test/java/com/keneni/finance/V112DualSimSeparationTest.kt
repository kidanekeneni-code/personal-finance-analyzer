package com.keneni.finance

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SimDeviceSubscription
import com.keneni.finance.sms.SimIdentityUtils
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Verifies v1.1.2 Dual SIM Separation end-to-end:
 * - Strict SIM-scoped balances, transactions, Activity, Dashboard, Statistics, and notifications
 * - Hidden SIM handling & safe default switching
 * - New SIM prompt + skip auto-naming
 * - Missing sub_id / denied phone permission -> Unknown SIM bucket fallback (no silent Main SIM mixing)
 * - Strictly masked phone/account digits everywhere (zero full numbers stored or exported)
 * - Move single transaction / move full account between SIMs
 * - JSON/CSV multi-SIM backup & restore round-trip + v1.x backwards compatibility
 * - Room MIGRATION_8_9 preservation of existing user data under Main SIM
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V112DualSimSeparationTest {

    private lateinit var context: Context
    private lateinit var database: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun dualSimSmsImport_strictlySeparatesBalancesDashboardAndStatisticsPerSim() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        val synced = repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(
                    subscriptionId = 101,
                    slotIndex = 0,
                    carrierName = "Ethio Telecom",
                    displayName = "SIM 1",
                    maskedNumber = "•••• 1111"
                ),
                SimDeviceSubscription(
                    subscriptionId = 202,
                    slotIndex = 1,
                    carrierName = "Safaricom",
                    displayName = "SIM 2",
                    maskedNumber = "•••• 2222"
                )
            ),
            defaultSmsSubId = 101
        )
        val mainSim = synced.first { it.isDefault }
        val friendSim = synced.first { it.subscriptionId == 202 }
        assertEquals(SimProfileEntity.MAIN_SIM_ID, mainSim.id)
        assertTrue(friendSim.needsNamingPrompt)

        // Skip naming prompt -> keeps clean auto-name "SIM 2" and clears prompt flag
        repository.confirmNewSimPrompt(friendSim.id, null)
        val updatedFriend = database.simProfileDao().getSimProfileById(friendSim.id)!!
        assertEquals("SIM 2", updatedFriend.name)
        assertFalse(updatedFriend.needsNamingPrompt)

        val now = Instant.now().toEpochMilli()
        val messages = listOf(
            // SIM 1 (Main SIM): CBE balance 5,000 + outgoing 300 coffee
            RawSmsMessage(
                address = "CBE",
                body = "Dear Customer, your account 1000123456789 has been debited with ETB 300.00 for Coffee. Your Current Balance is ETB 5000.00. Ref TXN101",
                dateEpochMillis = now - 10_000L,
                subscriptionId = 101,
                simSlotIndex = 0
            ),
            // SIM 2 (Friend SIM): Telebirr balance 1,200 + outgoing 450 Transport
            RawSmsMessage(
                address = "127",
                body = "You have paid ETB 450.00 for Transport to Taxi. Your current balance is ETB 1200.00. Ref TB202",
                dateEpochMillis = now - 5_000L,
                subscriptionId = 202,
                simSlotIndex = 1
            )
        )

        val scanResult = repository.scanAndImportInbox(messages, isUserTriggered = false)
        assertEquals(2, scanResult.importedCount)

        val allAccounts = repository.allSimAccounts.first()
        val mainAccounts = allAccounts.filter { it.simProfileId == mainSim.id }
        val friendAccounts = allAccounts.filter { it.simProfileId == friendSim.id }

        assertEquals(1, mainAccounts.size)
        assertEquals("CBE", mainAccounts.first().senderName)
        assertEquals(5000.0, mainAccounts.first().balance, 0.001)

        assertEquals(1, friendAccounts.size)
        assertEquals("TELEBIRR", friendAccounts.first().senderName)
        assertEquals(1200.0, friendAccounts.first().balance, 0.001)

        val allTxs = repository.allTransactions.first()
        val cats = repository.allCategories.first()
        val currentYm = YearMonth.now()

        val mainDash = DashboardViewModel.computeDashboard(
            month = currentYm,
            currencyCode = "ETB",
            rawAllTxs = allTxs,
            pendingCount = 0,
            allCats = cats,
            detectedBalances = listOf(
                DetectedAccountBalance(
                    sender = SmsBankSender.CBE,
                    balance = 5000.0,
                    dateEpochMillis = now - 10_000L,
                    simProfileId = mainSim.id
                )
            ),
            activeSimProfileId = mainSim.id
        )
        assertEquals(5000.0, mainDash.totalBalance, 0.001)
        assertEquals(300.0, mainDash.expensesThisMonth, 0.001)
        assertEquals(1, mainDash.allApprovedTransactions.size)

        val friendDash = DashboardViewModel.computeDashboard(
            month = currentYm,
            currencyCode = "ETB",
            rawAllTxs = allTxs,
            pendingCount = 0,
            allCats = cats,
            detectedBalances = listOf(
                DetectedAccountBalance(
                    sender = SmsBankSender.TELEBIRR,
                    balance = 1200.0,
                    dateEpochMillis = now - 5_000L,
                    simProfileId = friendSim.id
                )
            ),
            activeSimProfileId = friendSim.id
        )
        assertEquals(1200.0, friendDash.totalBalance, 0.001)
        assertEquals(450.0, friendDash.expensesThisMonth, 0.001)
        assertEquals(1, friendDash.allApprovedTransactions.size)

        val mainStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = currentYm,
            rawAllTransactions = allTxs,
            categories = cats,
            activeSimProfileId = mainSim.id
        )
        val friendStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = currentYm,
            rawAllTransactions = allTxs,
            categories = cats,
            activeSimProfileId = friendSim.id
        )
        assertEquals(300.0, mainStats.periodExpense, 0.001)
        assertEquals(450.0, friendStats.periodExpense, 0.001)
    }

    @Test
    fun hiddenSim_isExcludedFromSwitcherAndResetsActiveProfileSafely() = runBlocking {
        repository.ensureMainSimProfile()
        val profiles = repository.syncDeviceSubscriptions(
            listOf(
                SimDeviceSubscription(11, 0, "Ethio", "SIM 1", "•••• 1010"),
                SimDeviceSubscription(22, 1, "Ethio", "SIM 2", "•••• 2020")
            ),
            defaultSmsSubId = 11
        )
        val sim2 = profiles.first { it.subscriptionId == 22 }
        repository.setActiveSimProfile(sim2.id)
        assertEquals(sim2.id, repository.activeSimProfileId.value)

        // Hide SIM 2 -> active SIM falls back cleanly to Main SIM
        repository.setSimProfileHidden(sim2.id, true)
        assertEquals(SimProfileEntity.MAIN_SIM_ID, repository.activeSimProfileId.value)

        val refreshed = repository.allSimProfiles.first()
        assertTrue(refreshed.first { it.id == sim2.id }.isHidden)
        assertEquals(1, refreshed.count { !it.isHidden })

        // Attempting to hide the only remaining visible SIM is safely ignored
        repository.setSimProfileHidden(SimProfileEntity.MAIN_SIM_ID, true)
        val afterGuard = repository.allSimProfiles.first()
        assertFalse(afterGuard.first { it.id == SimProfileEntity.MAIN_SIM_ID }.isHidden)
    }

    @Test
    fun missingSubId_fallsBackToUnknownSimBucket_andNeverLeaksFullPhoneOrAccountNumbers() = runBlocking {
        repository.ensureMainSimProfile()
        val rawBody = "Dear Customer, your account 1000987654321 and mobile +251911223344 sent ETB 250.00 to 0912345678 for Lunch. Current Balance is ETB 900.00. Ref UNK1"

        val parsedBal = LocalSmsTransactionParser.parseBalanceAlert(
            rawSender = "CBE",
            body = rawBody,
            timestampMillis = 1_765_600_000_000L,
            subscriptionId = null,
            simSlotIndex = null
        )
        assertNotNull(parsedBal)
        // Full numbers must NEVER survive into snippets or fingerprints
        assertFalse(parsedBal!!.snippet.contains("1000987654321"))
        assertFalse(parsedBal.snippet.contains("911223344"))
        assertFalse(parsedBal.snippet.contains("0912345678"))
        assertEquals("•••• 4321", parsedBal.simFingerprintMasked)

        // Because no SIM profile owns •••• 4321 yet and subscriptionId is null, resolve to Unknown SIM (never Main SIM!)
        val resolvedProfile = repository.resolveSimProfileForSms(
            subscriptionId = null,
            slotIndex = null,
            carrierName = null,
            maskedNumber = null,
            smsFingerprintMasked = parsedBal.simFingerprintMasked
        )
        assertTrue(resolvedProfile.isUnknownBucket)
        assertFalse(resolvedProfile.id == SimProfileEntity.MAIN_SIM_ID)
        assertEquals(SimIdentityUtils.maskDigitsOnly("+251911223344"), "•••• 3344")
        assertNull(SimIdentityUtils.maskDigitsOnly("abc"))
    }

    @Test
    fun moveTransactionAndMoveAccountToSim_reassignsAllRecordsCleanly() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()
        val profiles = repository.syncDeviceSubscriptions(
            listOf(
                SimDeviceSubscription(10, 0, "Ethio", "Main", "•••• 1001"),
                SimDeviceSubscription(20, 1, "Ethio", "Friend", "•••• 2002")
            ),
            defaultSmsSubId = 10
        )
        val mainSim = profiles.first { it.isDefault }
        val friendSim = profiles.first { it.subscriptionId == 20 }
        val cat = repository.allCategories.first().first { it.type == TransactionType.EXPENSE }

        // Save Telebirr account + 2 transactions + pending SMS + notification on Main SIM
        repository.saveSimAccountBalance(
            simProfileId = mainSim.id,
            detected = DetectedAccountBalance(
                sender = SmsBankSender.TELEBIRR,
                balance = 3400.0,
                dateEpochMillis = 1_765_600_000_000L,
                snippet = "Telebirr balance ETB 3400",
                reason = "Personal wallet",
                simProfileId = mainSim.id
            )
        )
        val tx1Id = repository.saveTransaction(
            TransactionEntity(
                title = cat.name,
                amount = 150.0,
                type = TransactionType.EXPENSE,
                categoryId = cat.id,
                dateEpochMillis = 1_765_600_000_000L,
                note = "Coffee",
                paymentMethod = "Telebirr",
                source = TransactionSource.SMS,
                isApproved = true,
                simProfileId = mainSim.id
            )
        )
        val cbeTxId = repository.saveTransaction(
            TransactionEntity(
                title = cat.name,
                amount = 500.0,
                type = TransactionType.EXPENSE,
                categoryId = cat.id,
                dateEpochMillis = 1_765_600_100_000L,
                note = "Shopping",
                paymentMethod = "CBE",
                source = TransactionSource.SMS,
                isApproved = true,
                simProfileId = mainSim.id
            )
        )
        database.pendingSmsDao().insertIgnoreDuplicate(
            PendingSmsEntity(
                senderName = "Telebirr",
                rawSender = "127",
                amount = 200.0,
                dateEpochMillis = 1_765_600_200_000L,
                dedupeKey = "pend_tb_move_1",
                bodyPreview = "Received ETB 200.00",
                createdAt = 1_765_600_200_000L,
                simProfileId = mainSim.id
            )
        )
        database.notificationDao().insertNotification(
            NotificationEntity(
                title = "Telebirr Alert",
                message = "New Telebirr credit",
                timestamp = 1_765_600_200_000L,
                type = "SMS",
                dedupeKey = "notif_tb_move_1",
                simProfileId = mainSim.id
            )
        )

        // 1. Move Telebirr account completely from Main SIM -> Friend SIM
        val movedCount = repository.moveAccountToSim(mainSim.id, SmsBankSender.TELEBIRR, friendSim.id)
        assertEquals(1, movedCount)

        val accounts = repository.allSimAccounts.first()
        assertTrue(accounts.none { it.simProfileId == mainSim.id && it.senderName == "TELEBIRR" })
        val movedAccount = accounts.first { it.simProfileId == friendSim.id && it.senderName == "TELEBIRR" }
        assertEquals(3400.0, movedAccount.balance, 0.001)
        assertEquals("Personal wallet", movedAccount.reason)

        val txsAfterAccMove = repository.allTransactions.first()
        assertEquals(friendSim.id, txsAfterAccMove.first { it.transaction.id == tx1Id }.transaction.simProfileId)
        assertEquals(mainSim.id, txsAfterAccMove.first { it.transaction.id == cbeTxId }.transaction.simProfileId)
        assertEquals(friendSim.id, repository.allPendingSms.first().single().simProfileId)
        assertEquals(friendSim.id, repository.allNotifications.first().single().simProfileId)

        // 2. Move individual CBE transaction from Main SIM -> Friend SIM
        assertTrue(repository.moveTransactionToSim(cbeTxId, friendSim.id))
        val cbeAfter = repository.allTransactions.first().first { it.transaction.id == cbeTxId }
        assertEquals(friendSim.id, cbeAfter.transaction.simProfileId)
    }

    @Test
    fun backupJsonAndCsvRoundTrip_preservesSimProfilesAndMasksPhoneNumbers() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()
        val profiles = repository.syncDeviceSubscriptions(
            listOf(
                SimDeviceSubscription(101, 0, "Ethio", "Main SIM", "0911223344"),
                SimDeviceSubscription(202, 1, "Safaricom", "SIM 2", "+251700998877")
            ),
            defaultSmsSubId = 101
        )
        val friendSim = profiles.first { it.subscriptionId == 202 }
        repository.confirmNewSimPrompt(friendSim.id, "Guest SIM")
        val cat = repository.allCategories.first().first { it.type == TransactionType.EXPENSE }

        repository.saveSimAccountBalance(
            simProfileId = friendSim.id,
            detected = DetectedAccountBalance(
                sender = SmsBankSender.AWASH,
                balance = 775.0,
                dateEpochMillis = 1_765_600_000_000L,
                snippet = "Awash balance ETB 775 for 0911223344",
                reason = "Guest",
                simProfileId = friendSim.id,
                simFingerprintMasked = "123456789"
            )
        )
        repository.saveTransaction(
            TransactionEntity(
                title = cat.name,
                amount = 80.0,
                type = TransactionType.EXPENSE,
                categoryId = cat.id,
                dateEpochMillis = 1_765_600_000_000L,
                note = "Coffee",
                paymentMethod = "Awash",
                source = TransactionSource.SMS,
                isApproved = true,
                simProfileId = friendSim.id
            )
        )

        val csv = repository.generateCsvExport()
        assertTrue(csv.lines().first() == BackupExportCodec.CSV_HEADER_WITH_SIM)
        assertTrue(csv.contains("Guest SIM"))
        assertTrue(csv.contains("•••• 8877"))
        assertFalse(csv.contains("0911223344"))
        assertFalse(csv.contains("700998877"))

        val json = repository.generateJsonBackup(
            BackupSettingsSnapshot(
                smsDetectionEnabled = true,
                currencyCode = "ETB",
                isDarkTheme = true
            )
        )
        assertFalse(json.contains("0911223344"))
        assertFalse(json.contains("700998877"))
        assertFalse(json.contains("123456789"))
        assertTrue(json.contains("Guest SIM"))

        val validated = repository.validateJsonBackup(json).getOrThrow()
        assertEquals(2, validated.simProfiles.size)
        assertEquals(1, validated.simAccounts.size)

        // Restore into a fresh database and verify zero duplication & full SIM restoration
        val freshDb = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = FinanceRepository(freshDb)
            freshRepo.applyValidatedBackup(validated).getOrThrow()
            // Apply twice to verify idempotency / zero duplicate profiles
            freshRepo.applyValidatedBackup(validated).getOrThrow()

            val restoredProfiles = freshRepo.allSimProfiles.first()
            assertEquals(2, restoredProfiles.size)
            val restoredGuest = restoredProfiles.first { it.name == "Guest SIM" }
            val restoredTxs = freshRepo.allTransactions.first()
            assertEquals(1, restoredTxs.size)
            assertEquals(restoredGuest.id, restoredTxs.first().transaction.simProfileId)
            val restoredAccounts = freshRepo.allSimAccounts.first()
            assertEquals(1, restoredAccounts.size)
            assertEquals(775.0, restoredAccounts.first().balance, 0.001)
            assertEquals("•••• 6789", restoredAccounts.first().accountDigitsMasked)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun roomMigration8To9_preservesExistingDataUnderMainSimWithoutLoss() {
        val dbName = "migration_8_9_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `iconKey` TEXT NOT NULL, `isDefault` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amount` REAL NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `dateEpochMillis` INTEGER NOT NULL, `note` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT 'MANUAL', `isApproved` INTEGER NOT NULL DEFAULT 1, `createdAt` INTEGER NOT NULL, `counterpartyAccountMasked` TEXT DEFAULT NULL, `isCategoryPinned` INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `yearMonth` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `limitAmount` REAL NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId` ON `budgets` (`yearMonth`, `categoryId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `pending_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `senderName` TEXT NOT NULL, `rawSender` TEXT NOT NULL, `amount` REAL NOT NULL, `dateEpochMillis` INTEGER NOT NULL, `referenceId` TEXT, `dedupeKey` TEXT NOT NULL, `bodyPreview` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `isApproved` INTEGER NOT NULL DEFAULT 0, `detectedReason` TEXT NOT NULL DEFAULT '', `counterpartyAccountMasked` TEXT DEFAULT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notifications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isRead` INTEGER NOT NULL DEFAULT 0, `type` TEXT NOT NULL DEFAULT 'INFO', `dedupeKey` TEXT NOT NULL)")

                        db.execSQL("INSERT INTO `categories` (`id`, `name`, `type`, `colorHex`, `iconKey`, `isDefault`) VALUES (1, 'Coffee', 'EXPENSE', 4290018816, 'coffee', 1)")
                        db.execSQL("INSERT INTO `transactions` (`id`, `title`, `amount`, `type`, `categoryId`, `dateEpochMillis`, `note`, `paymentMethod`, `source`, `isApproved`, `createdAt`) VALUES (10, 'Coffee', 95.0, 'EXPENSE', 1, 1765500000000, 'Coffee', 'CBE', 'SMS', 1, 1765500000000)")
                        db.execSQL("INSERT INTO `budgets` (`id`, `yearMonth`, `categoryId`, `limitAmount`) VALUES (5, '2026-12', -1, 4000.0)")
                        db.execSQL("INSERT INTO `pending_sms` (`id`, `senderName`, `rawSender`, `amount`, `dateEpochMillis`, `dedupeKey`, `bodyPreview`, `createdAt`) VALUES (3, 'Telebirr', '127', 250.0, 1765500000000, 'k1', 'Received 250', 1765500000000)")
                        db.execSQL("INSERT INTO `notifications` (`id`, `title`, `message`, `timestamp`, `isRead`, `type`, `dedupeKey`) VALUES (7, 'Alert', 'msg', 1765500000000, 0, 'SMS', 'n1')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            FinanceDatabase.MIGRATION_8_9.migrate(db)

            db.query("SELECT id, name, isDefault FROM sim_profiles WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Main SIM", c.getString(1))
                assertEquals(1, c.getInt(2))
            }
            db.query("SELECT amount, simProfileId FROM transactions WHERE id = 10").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(95.0, c.getDouble(0), 0.001)
                assertEquals(1L, c.getLong(1))
            }
            db.query("SELECT limitAmount, simProfileId FROM budgets WHERE id = 5").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(4000.0, c.getDouble(0), 0.001)
                assertEquals(1L, c.getLong(1))
            }
            db.query("SELECT simProfileId FROM pending_sms WHERE id = 3").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
            }
            db.query("SELECT simProfileId FROM notifications WHERE id = 7").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1L, c.getLong(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
