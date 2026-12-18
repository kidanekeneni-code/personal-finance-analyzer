package com.keneni.finance

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsCategorizer
import com.keneni.finance.sms.UnknownBankDetector
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.StatisticsAccountScope
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.StatisticsChartPeriod
import java.time.Instant
import java.time.ZoneId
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
import java.time.YearMonth

/**
 * Verifies PocketNest v1.1.3 features end-to-end:
 * 1. Unknown-sender bank SMS detection scoring & hard exclusions (OTP/promo/airtime/chat/reversal/amount-only)
 * 2. "Add as my account" flow: custom registration, historical inbox import, future SMS parsing, Statistics scope, zero duplicates
 * 3. "Not mine" & Settings -> Ignored senders -> "Allow again"
 * 4. "Later" session-only dismissal & re-ask on next app enter
 * 5. "Dear" & greeting stripping across parsers, classifier, categorizer, and startup DB cleanup (leaving user-edited categories untouched)
 * 6. Room MIGRATION_9_10 schema upgrade preserving all v9 data
 * 7. PocketNest app branding, localized EN/AM/Wellega OM taglines, and preserved applicationId com.keneni.finance
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V113NewAccountDetectionAndDearFixTest {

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
    fun unknownBankDetector_qualifiesBankAlertsInEnAmOm_andRejectsExclusions() {
        // 1. Qualifies: English bank SMS with balance + bank keyword
        val dashen = UnknownBankDetector.inspect(
            rawSender = "DashenBank",
            body = "Dear Keneni, your account 1***4589 has been debited with ETB 450.00. Current balance is ETB 8,200.50. Ref FT26049123."
        )
        assertTrue("Dashen bank alert should qualify", dashen.qualifies)
        assertTrue(dashen.confidenceScore >= UnknownBankDetector.CONFIDENCE_THRESHOLD)
        assertEquals(8200.50, dashen.detectedBalance ?: -1.0, 0.01)
        assertEquals(450.0, dashen.detectedAmount ?: -1.0, 0.01)
        assertEquals("Dashen Bank", dashen.suggestedDisplayName)
        assertEquals("•••• 4589", dashen.maskedAccountTail)

        // 2. Qualifies: Afaan Oromoo (Wellega) bank SMS
        val coopOm = UnknownBankDetector.inspect(
            rawSender = "Siinqee",
            body = "Akkam Keneni, herrega 2***7788 irraa qarshii 300.00 baasii ta'eera. Haftee: 4,500.00 Birr."
        )
        assertTrue("Afaan Oromoo bank alert should qualify", coopOm.qualifies)
        assertEquals(4500.0, coopOm.detectedBalance ?: -1.0, 0.01)

        // 3. Qualifies: Amharic bank SMS
        val nibAm = UnknownBankDetector.inspect(
            rawSender = "NibBank",
            body = "ሰላም ደንበኛ፣ በሂሳብዎ ****3321 ብር 1,200.00 ገብቷል። ቀሪ ሂሳብ 9,400.00 ብር።"
        )
        assertTrue("Amharic bank alert should qualify", nibAm.qualifies)
        assertEquals(9400.0, nibAm.detectedBalance ?: -1.0, 0.01)

        // 4. Hard exclusions:
        val otp = UnknownBankDetector.inspect(
            rawSender = "DashenBank",
            body = "Your OTP verification code is 482910. Do not share with anyone."
        )
        assertFalse("OTP must be rejected", otp.qualifies)
        assertEquals(0, otp.confidenceScore)

        val promo = UnknownBankDetector.inspect(
            rawSender = "8899",
            body = "Congratulations! You are a lucky winner of 50,000 Birr jackpot. Dial *999# to claim your special offer."
        )
        assertFalse("Promo/lottery must be rejected", promo.qualifies)

        val airtimePromo = UnknownBankDetector.inspect(
            rawSender = "EthioPromo",
            body = "Get 100 Birr airtime and internet package bonus when you recharge today!"
        )
        assertFalse("Airtime promo without bank tx+balance/ref must be rejected", airtimePromo.qualifies)

        val personalChat = UnknownBankDetector.inspect(
            rawSender = "+251911223344",
            body = "Hey, can you please send 500 Birr for lunch? Call me when done."
        )
        assertFalse("Personal chat must be rejected", personalChat.qualifies)

        val reversal = UnknownBankDetector.inspect(
            rawSender = "ZemenBank",
            body = "Your transaction of ETB 1,000.00 has failed and was reversed. Balance ETB 3,000.00."
        )
        assertFalse("Reversal/failed notice must be rejected", reversal.qualifies)

        val amountOnly = UnknownBankDetector.inspect(
            rawSender = "INFO",
            body = "The ticket price is 250.00 ETB."
        )
        assertFalse("Amount-only without balance or credit/debit verb must be rejected", amountOnly.qualifies)
    }

    @Test
    fun addAsMyAccount_importsPastInboxParsesFutureAndFiltersStatisticsWithoutDuplicates() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        val t1 = 1_765_500_000_000L
        val t2 = 1_765_600_000_000L
        val rawInbox = listOf(
            RawSmsMessage(
                address = "ZemenBank",
                body = "Dear Keneni, your account 1***5544 was credited with ETB 3,000.00 from Salary Office. Current balance is ETB 12,000.00. Ref ZMN112233.",
                dateEpochMillis = t1,
                subscriptionId = 101,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "ZemenBank",
                body = "Dear Keneni, you paid ETB 450.00 at Tomoca Coffee from account 1***5544. Available balance is ETB 11,550.00. Ref ZMN112244.",
                dateEpochMillis = t2,
                subscriptionId = 101,
                simSlotIndex = 0
            )
        )

        // Initial scan before registering -> creates candidate, imports 0 transactions
        val firstScan = repository.scanAndImportInbox(rawInbox, isUserTriggered = false)
        assertEquals(0, firstScan.importedCount)
        val candidates = repository.pendingAccountCandidates.first()
        assertEquals(1, candidates.size)
        val zemenCandidate = candidates.first()
        assertTrue(
            "Expected Zemen key (ZEMEN or CUSTOM_ZEMENBANK), got ${zemenCandidate.senderKey}",
            zemenCandidate.senderKey in setOf("ZEMEN", "CUSTOM_ZEMENBANK")
        )

        // User taps "Add as my account" with custom name, icon, color
        val importRes = repository.registerCustomAccountAndImport(
            candidate = zemenCandidate,
            customName = "Zemen Bank",
            rawSender = zemenCandidate.rawSender,
            iconKey = "wallet",
            colorHex = 0xFF10B981L,
            inboxMessages = rawInbox,
            fallbackSimProfileId = SimProfileEntity.MAIN_SIM_ID
        ).getOrThrow()

        assertEquals(2, importRes.importedMovementsCount)
        assertTrue(repository.pendingAccountCandidates.first().isEmpty())

        // Re-scanning same inbox should create 0 duplicates
        val secondScan = repository.scanAndImportInbox(rawInbox, isUserTriggered = false)
        assertEquals(0, secondScan.importedCount)

        // Future SMS from ZemenBank now parses directly as registered custom account
        val specs = repository.getRegisteredCustomAccountSpecs()
        assertEquals(1, specs.size)
        val futureBody = "Dear Keneni, debited ETB 150.00 for Internet from account 1***5544. Current balance is ETB 11,400.00. Ref ZMN112255."
        val futureMovement = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "ZemenBank",
            body = futureBody,
            timestampMillis = t2 + 60_000L,
            customAccounts = specs
        )
        assertNotNull(futureMovement)
        assertEquals(zemenCandidate.senderKey, futureMovement?.customAccountKey)
        assertEquals("Zemen Bank", futureMovement?.customDisplayName)
        val futureBalance = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
            rawSender = "ZemenBank",
            body = futureBody,
            timestampMillis = t2 + 60_000L,
            customAccounts = specs
        )
        assertNotNull(futureBalance)
        assertEquals(11400.0, futureBalance?.balance ?: -1.0, 0.01)

        // Home balance calculator includes the custom card cleanly
        val simAccs = repository.allSimAccounts.first()
        assertTrue(simAccs.any { it.senderName == zemenCandidate.senderKey && it.balance == 11550.0 })

        val allTxs = repository.allTransactions.first()
        assertEquals(2, allTxs.size)
        assertTrue(allTxs.all { it.transaction.paymentMethod == "Zemen Bank" })

        val regAccounts = repository.allRegisteredAccounts.first()
        val scopes = StatisticsAnalyticsCalculator.availableAccountScopes(
            transactions = allTxs,
            registeredAccounts = regAccounts
        )
        val customScope = scopes.filterIsInstance<StatisticsAccountScope.CustomAccount>().firstOrNull()
        assertNotNull("Custom account scope should appear in Statistics", customScope)
        assertEquals("Zemen Bank", customScope?.displayName)

        val scopedTxs = StatisticsAnalyticsCalculator.filterTransactionsByAccountScope(
            transactions = allTxs,
            scope = customScope!!
        )
        assertEquals(2, scopedTxs.size)
        val cashflow = StatisticsAnalyticsCalculator.computeCashflowForChartPeriod(
            scopedApprovedTransactions = scopedTxs,
            period = StatisticsChartPeriod.MONTHLY,
            referenceDate = Instant.ofEpochMilli(t2).atZone(ZoneId.systemDefault()).toLocalDate()
        )
        assertEquals(3000.0, cashflow.totalIncome, 0.01)
        assertEquals(450.0, cashflow.totalExpense, 0.01)
    }

    @Test
    fun notMineAndAllowAgain_managesIgnoredSendersCleanly() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        val body = "Dear Customer, your Oromia Bank account 3***9900 was credited ETB 2,000.00. Current balance is ETB 5,000.00. Ref OB7788."
        val candidate = repository.recordUnknownBankCandidateIfQualified(
            rawSender = "OromiaBank",
            body = body,
            timestampMillis = 1_765_500_000_000L,
            subscriptionId = 101,
            simSlotIndex = 0,
            carrierName = "Ethio Telecom",
            maskedNumber = null
        )
        assertNotNull(candidate)

        // Tap "Not mine" -> added to ignored_senders & removed from candidates
        repository.ignoreCandidateSender(candidate!!)
        assertTrue(repository.pendingAccountCandidates.first().isEmpty())
        val ignored = repository.allIgnoredSenders.first()
        assertEquals(1, ignored.size)
        assertEquals("CUSTOM_OROMIABANK", ignored.first().senderKey)

        // New SMS from same ignored sender must NOT create another candidate
        val blocked = repository.recordUnknownBankCandidateIfQualified(
            rawSender = "OromiaBank",
            body = body,
            timestampMillis = 1_765_600_000_000L,
            subscriptionId = 101,
            simSlotIndex = 0,
            carrierName = "Ethio Telecom",
            maskedNumber = null
        )
        assertNull("Ignored sender must remain blocked", blocked)

        // Tap "Allow again" in Settings -> sender can be detected again
        repository.allowIgnoredSenderAgain("CUSTOM_OROMIABANK")
        assertTrue(repository.allIgnoredSenders.first().isEmpty())

        val allowedAgain = repository.recordUnknownBankCandidateIfQualified(
            rawSender = "OromiaBank",
            body = body,
            timestampMillis = 1_765_700_000_000L,
            subscriptionId = 101,
            simSlotIndex = 0,
            carrierName = "Ethio Telecom",
            maskedNumber = null
        )
        assertNotNull("Sender should be detectable again after Allow again", allowedAgain)
    }

    @Test
    fun laterDismissal_hidesInSessionAndReappearsOnNextAppEnter() = runBlocking {
        repository.ensureMainSimProfile()
        val candidate = repository.recordUnknownBankCandidateIfQualified(
            rawSender = "WegagenBank",
            body = "Dear Keneni, account 1***2211 debited ETB 120.00. Available balance ETB 1,880.00. Ref WGN12345.",
            timestampMillis = 1_765_500_000_000L,
            subscriptionId = null,
            simSlotIndex = null,
            carrierName = null,
            maskedNumber = null
        )!!

        // Dismiss with "Later" -> hidden in current session while DB candidate remains
        repository.dismissCandidateForSession(candidate.id)
        assertTrue(candidate.id in repository.dismissedCandidateIdsInSession.first())
        assertEquals(1, repository.pendingAccountCandidates.first().size)

        // Simulated next app enter resets session dismissals -> candidate is surfaced again
        repository.resetSessionDismissedCandidates()
        assertTrue(repository.dismissedCandidateIdsInSession.first().isEmpty())
        assertEquals(1, repository.pendingAccountCandidates.first().size)
    }

    @Test
    fun dearAndGreetingStripping_neverProducesDearCategoryOrReason_andCleansDbSafely() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        // 1. Parser strips "Dear Keneni", "Dear Customer", "Selam", "Akkam"
        val cbeMsg = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "CBE",
            body = "Dear Keneni, your account 1***1234 has been debited with ETB 250.00 for Coffee Shop. Your Current Balance is ETB 4,750.00. Ref FT123456.",
            timestampMillis = 1_765_500_000_000L,
            customAccounts = emptyList()
        )
        assertNotNull(cbeMsg)
        assertFalse(ReasonCategoryClassifier.isGreetingCategoryOrReason(cbeMsg!!.reason))
        assertFalse(cbeMsg.reason.equals("Dear", ignoreCase = true))

        val telebirrMsg = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "127",
            body = "Dear Keneni, you have transferred ETB 300.00 to Abebe Bikila (251911223344) on 12/12/2026. Your current balance is ETB 1,200.00. Transaction number B123456.",
            timestampMillis = 1_765_500_100_000L,
            customAccounts = emptyList()
        )
        assertNotNull(telebirrMsg)
        assertEquals("Transferred to Abebe Bikila", telebirrMsg!!.reason)
        assertEquals("Abebe", SmsCategorizer.categorize(telebirrMsg).categoryName)

        // 2. ReasonCategoryClassifier & SmsCategorizer never classify "Dear" / "Selam" / "Akkam"
        assertTrue(ReasonCategoryClassifier.isGreetingCategoryOrReason("Dear"))
        assertTrue(ReasonCategoryClassifier.isGreetingCategoryOrReason("Dear Keneni"))
        assertTrue(ReasonCategoryClassifier.isGreetingCategoryOrReason("Selam"))
        assertTrue(ReasonCategoryClassifier.isGreetingCategoryOrReason("Akkam"))
        assertEquals("", ReasonCategoryClassifier.sanitizeReasonInput("Dear Keneni,"))
        assertEquals("Lunch", ReasonCategoryClassifier.sanitizeReasonInput("Dear Keneni, Lunch"))

        val catResult = ReasonCategoryClassifier.classify(
            reason = "Dear Keneni",
            type = TransactionType.EXPENSE,
            bodyPreview = "Dear Keneni, you paid ETB 100.00"
        )
        assertFalse(catResult.name.equals("Dear", ignoreCase = true))
        assertEquals("Not found", catResult.name)

        val smsCat = SmsCategorizer.categorize(
            ParsedSmsMovement(
                sender = SmsBankSender.CBE,
                rawSender = "CBE",
                amount = 100.0,
                isIncoming = false,
                dateEpochMillis = 1_765_500_000_000L,
                referenceId = "FT99",
                dedupeKey = "k_dear_test",
                reason = "Dear Keneni",
                bodyPreview = "Dear Customer, your account was debited"
            )
        )
        assertFalse(smsCat.categoryName.equals("Dear", ignoreCase = true))

        // 3. Startup DB cleanup repairs legacy "Dear" category/reasons WITHOUT touching unrelated user-edited data
        val dearCatId = database.categoryDao().insertCategory(
            CategoryEntity(
                name = "Dear",
                type = TransactionType.EXPENSE,
                colorHex = 0xFF64748BL,
                iconKey = "help_outline",
                isDefault = false
            )
        )
        val userCatId = database.categoryDao().insertCategory(
            CategoryEntity(
                name = "My Custom Coffee",
                type = TransactionType.EXPENSE,
                colorHex = 0xFF795548L,
                iconKey = "coffee",
                isDefault = false
            )
        )

        database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Dear",
                amount = 150.0,
                type = TransactionType.EXPENSE,
                categoryId = dearCatId,
                dateEpochMillis = 1_765_500_000_000L,
                note = "Dear Keneni",
                paymentMethod = "CBE",
                source = TransactionSource.SMS,
                isApproved = true
            )
        )
        val customTxId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "My Custom Coffee",
                amount = 85.0,
                type = TransactionType.EXPENSE,
                categoryId = userCatId,
                dateEpochMillis = 1_765_500_050_000L,
                note = "Morning espresso",
                paymentMethod = "CBE",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = true
            )
        )

        repository.cleanGreetingDerivedData()

        val allCatsAfter = database.categoryDao().getAllCategoriesSnapshot()
        assertFalse("Greeting category 'Dear' should be removed", allCatsAfter.any { it.name.equals("Dear", ignoreCase = true) })
        assertTrue("User custom category must stay intact", allCatsAfter.any { it.id == userCatId && it.name == "My Custom Coffee" })

        val allTxsAfter = database.transactionDao().getAllTransactionsForBackupSnapshot()
        val repairedTx = allTxsAfter.first { it.amount == 150.0 }
        assertFalse(repairedTx.title.equals("Dear", ignoreCase = true))
        assertFalse(repairedTx.note.contains("Dear", ignoreCase = true))

        val untouchedUserTx = allTxsAfter.first { it.id == customTxId }
        assertEquals(userCatId, untouchedUserTx.categoryId)
        assertEquals("Morning espresso", untouchedUserTx.note)
    }

    @Test
    fun roomMigration9To10_preservesAllV9DataAndCreatesNewV113Tables() {
        val dbName = "migration_9_10_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `sim_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `subscriptionId` INTEGER DEFAULT NULL, `slotIndex` INTEGER DEFAULT NULL, `name` TEXT NOT NULL, `carrierName` TEXT DEFAULT NULL, `maskedNumber` TEXT DEFAULT NULL, `colorHex` INTEGER NOT NULL, `iconKey` TEXT NOT NULL, `isDefault` INTEGER NOT NULL DEFAULT 0, `isHidden` INTEGER NOT NULL DEFAULT 0, `isUnknownBucket` INTEGER NOT NULL DEFAULT 0, `needsNamingPrompt` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `sim_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `simProfileId` INTEGER NOT NULL DEFAULT 1, `senderName` TEXT NOT NULL, `balance` REAL NOT NULL, `dateEpochMillis` INTEGER NOT NULL, `snippetMasked` TEXT NOT NULL DEFAULT '', `accountDigitsMasked` TEXT NOT NULL DEFAULT '', `reason` TEXT NOT NULL DEFAULT '', `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `iconKey` TEXT NOT NULL, `isDefault` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `amount` REAL NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `dateEpochMillis` INTEGER NOT NULL, `note` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `source` TEXT NOT NULL DEFAULT 'MANUAL', `isApproved` INTEGER NOT NULL DEFAULT 1, `createdAt` INTEGER NOT NULL, `counterpartyAccountMasked` TEXT DEFAULT NULL, `isCategoryPinned` INTEGER NOT NULL DEFAULT 0, `simProfileId` INTEGER NOT NULL DEFAULT 1, `smsSubscriptionId` INTEGER DEFAULT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `yearMonth` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `limitAmount` REAL NOT NULL, `simProfileId` INTEGER NOT NULL DEFAULT 1)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `pending_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `senderName` TEXT NOT NULL, `rawSender` TEXT NOT NULL, `amount` REAL NOT NULL, `dateEpochMillis` INTEGER NOT NULL, `referenceId` TEXT, `dedupeKey` TEXT NOT NULL, `bodyPreview` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `isApproved` INTEGER NOT NULL DEFAULT 0, `detectedReason` TEXT NOT NULL DEFAULT '', `counterpartyAccountMasked` TEXT DEFAULT NULL, `simProfileId` INTEGER NOT NULL DEFAULT 1, `smsSubscriptionId` INTEGER DEFAULT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notifications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `isRead` INTEGER NOT NULL DEFAULT 0, `type` TEXT NOT NULL DEFAULT 'INFO', `dedupeKey` TEXT NOT NULL, `simProfileId` INTEGER NOT NULL DEFAULT 1)")

                        db.execSQL("INSERT INTO `sim_profiles` (`id`, `name`, `colorHex`, `iconKey`, `isDefault`, `createdAt`, `lastSeenAt`) VALUES (1, 'Main SIM', 4280640491, 'sim_1', 1, 1765500000000, 1765500000000)")
                        db.execSQL("INSERT INTO `categories` (`id`, `name`, `type`, `colorHex`, `iconKey`, `isDefault`) VALUES (1, 'Coffee', 'EXPENSE', 4290018816, 'coffee', 1)")
                        db.execSQL("INSERT INTO `transactions` (`id`, `title`, `amount`, `type`, `categoryId`, `dateEpochMillis`, `note`, `paymentMethod`, `source`, `isApproved`, `createdAt`, `simProfileId`) VALUES (10, 'Coffee', 75.0, 'EXPENSE', 1, 1765500000000, 'Coffee', 'CBE', 'SMS', 1, 1765500000000, 1)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            FinanceDatabase.MIGRATION_9_10.migrate(db)

            db.query("SELECT title, amount FROM transactions WHERE id = 10").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Coffee", c.getString(0))
                assertEquals(75.0, c.getDouble(1), 0.001)
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('registered_accounts','detected_account_candidates','ignored_senders')").use { c ->
                val tables = mutableListOf<String>()
                while (c.moveToNext()) tables += c.getString(0)
                assertEquals(3, tables.size)
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun pocketNestBrandingAndTaglines_localizedAndPackageIdUnchanged() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.1.8", BuildConfig.VERSION_NAME)
        assertEquals(19, BuildConfig.VERSION_CODE)
        assertEquals("PocketNest", BackupExportCodec.APP_IDENTIFIER)
        assertEquals("PocketNest", context.getString(R.string.app_name))
        assertEquals("Your money nest in your pocket", context.getString(R.string.app_tagline))

        val en = LocalizationProvider.get("en")
        val am = LocalizationProvider.get("am")
        val om = LocalizationProvider.get("om")
        assertEquals("PocketNest", en.detection.appName)
        assertEquals("PocketNest", am.detection.appName)
        assertEquals("PocketNest", om.detection.appName)
        assertEquals("Your money nest in your pocket", en.detection.appTagline)
        assertEquals("የገንዘብዎ ጎጆ በኪስዎ", am.detection.appTagline)
        assertEquals("Man'ee maallaqa keessanii kiisii keessan keessa", om.detection.appTagline)
    }
}
