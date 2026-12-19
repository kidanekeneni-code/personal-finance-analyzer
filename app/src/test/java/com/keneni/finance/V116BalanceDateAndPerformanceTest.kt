package com.keneni.finance

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsInboxScanner
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.V114Localization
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
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * PocketNest v1.1.6 verification suite:
 * 1. Exact date-aware bank balance rule for Awash, Telebirr, CBE, BOA, Dashen (no double count).
 * 2. Delayed/out-of-order bank SMS ordering by effective bank timestamp inside SMS body.
 * 3. Only amount-only SMS strictly AFTER latest balance message adjust balance.
 * 4. Authoritative upgrade/rescan repair of corrupted stored Awash balance & pre-v1.1.6 null reportedBalance.
 * 5. Home total == sum of account cards; Account Detail & Total Detail source-date labels (EN/AM/Wellega OM).
 * 6. Large-inbox (3,000 SMS) incremental scan performance & zero-duplicate idempotence.
 * 7. Room MIGRATION_12_13 and v1.1.6 / versionCode 17 checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V116BalanceDateAndPerformanceTest {

    private lateinit var context: Context
    private lateinit var db: FinanceDatabase
    private lateinit var repo: FinanceRepository

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FinanceRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedConfirmedAccount(
        senderKey: String,
        initialBalance: Double,
        dateMillis: Long,
        accountDigitsMasked: String = "••••1234"
    ) {
        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()
        db.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = senderKey,
                balance = initialBalance,
                dateEpochMillis = dateMillis,
                snippetMasked = "Seed",
                accountDigitsMasked = accountDigitsMasked,
                reason = "",
                explicitBalance = initialBalance,
                explicitBalanceDateMillis = dateMillis
            )
        )
    }

    // -------------------------------------------------------------------------
    // 1. AWASH RECEIVED SMS WITH WRITTEN BALANCE — NO DOUBLE COUNT
    // -------------------------------------------------------------------------

    @Test
    fun awashReceivedSmsWithWrittenCurrentBalance_neverDoubleCountsReceivedAmount() = runBlocking {
        val t0 = epoch(2026, 12, 10, 9, 0)
        val t1 = epoch(2026, 12, 14, 19, 5)
        seedConfirmedAccount(SmsBankSender.AWASH.name, 52.19, t0)

        val awashCreditWithBalance = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, your account 0132****1234 has been credited with ETB 50.00 on 2026-12-14 19:05 from Abebe Bikila. Your current balance is ETB 102.19.",
            dateEpochMillis = t1 + 15_000L,
            subscriptionId = 1,
            simSlotIndex = 0
        )

        repo.scanAndImportInbox(listOf(awashCreditWithBalance), isUserTriggered = false)

        val awash = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)
        assertNotNull(awash)
        // Must be 102.19 (NOT 102.19 + 50.00 = 152.19!)
        assertEquals(102.19, awash!!.balance, 0.001)
        assertEquals(102.19, awash.explicitBalance!!, 0.001)
        assertEquals(t1, awash.explicitBalanceDateMillis)
        assertEquals(0, awash.postAnchorAdjustmentCount)
        assertEquals(0.0, awash.postAnchorDelta, 0.001)

        val txs = db.transactionDao().getApprovedSmsTransactionsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID)
        assertEquals(1, txs.size)
        assertEquals(50.00, txs.first().amount, 0.001)
        assertEquals(102.19, txs.first().reportedBalance!!, 0.001)
    }

    // -------------------------------------------------------------------------
    // 2. POST-ANCHOR AMOUNT-ONLY CREDIT & DEBIT ADJUST ONCE IN DATE ORDER
    // -------------------------------------------------------------------------

    @Test
    fun awashAmountOnlyAfterLatestBalanceSms_creditAddsAndDebitSubtractsOnce() = runBlocking {
        val t0 = epoch(2026, 12, 10, 9, 0)
        val tAnchor = epoch(2026, 12, 14, 14, 0)
        val tCredit = epoch(2026, 12, 14, 16, 30)
        val tDebit = epoch(2026, 12, 14, 18, 0)
        seedConfirmedAccount(SmsBankSender.AWASH.name, 50.0, t0)

        val msgs = listOf(
            // Deliberately out of order in inbox
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been debited with ETB 25.00 on 2026-12-14 18:00 for Coffee Shop. Ref AW9911.",
                dateEpochMillis = tDebit + 5_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been credited with ETB 100.00 on 2026-12-14 14:00 from Salary. Current amount: ETB 200.00.",
                dateEpochMillis = tAnchor + 5_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been credited with ETB 75.50 on 2026-12-14 16:30 from Hanna Tesfaye. Ref AW9902.",
                dateEpochMillis = tCredit + 5_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            )
        )

        repo.scanAndImportInbox(msgs, isUserTriggered = false)

        val awash = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        // 200.00 (anchor at 14:00) + 75.50 (amount-only at 16:30) - 25.00 (amount-only at 18:00) = 250.50
        assertEquals(250.50, awash.balance, 0.001)
        assertEquals(200.00, awash.explicitBalance!!, 0.001)
        assertEquals(tAnchor, awash.explicitBalanceDateMillis)
        assertEquals(2, awash.postAnchorAdjustmentCount)
        assertEquals(50.50, awash.postAnchorDelta, 0.001)

        // Rescanning again must NOT re-apply post-anchor deltas or create duplicates
        repo.scanAndImportInbox(msgs.reversed(), isUserTriggered = true)
        val awashAfterRescan = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        assertEquals(250.50, awashAfterRescan.balance, 0.001)
        assertEquals(2, awashAfterRescan.postAnchorAdjustmentCount)
        assertEquals(3, db.transactionDao().getApprovedSmsTransactionsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).size)
    }

    // -------------------------------------------------------------------------
    // 3. OLDER & DELAYED BANK SMS NEVER OVERWRITE NEWER BALANCE
    // -------------------------------------------------------------------------

    @Test
    fun delayedOlderAwashBalanceSms_arrivingAfterNewerSms_neverOverwritesNewerBalance() = runBlocking {
        val tSeed = epoch(2026, 12, 1, 8, 0)
        val tOldBank = epoch(2026, 12, 12, 10, 0)
        val tNewBank = epoch(2026, 12, 14, 15, 0)
        // Carrier delivered the older Dec 12 SMS 3 hours AFTER the Dec 14 SMS!
        val tOldCarrierArrival = epoch(2026, 12, 14, 18, 0)
        val tNewCarrierArrival = epoch(2026, 12, 14, 15, 1)
        seedConfirmedAccount(SmsBankSender.AWASH.name, 10.0, tSeed)

        val newerSms = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, your account 0132****1234 has been credited with ETB 40.00 on 2026-12-14 15:00. Your current balance is ETB 340.00.",
            dateEpochMillis = tNewCarrierArrival,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val delayedOlderSms = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, your account 0132****1234 has been debited with ETB 20.00 on 2026-12-12 10:00. Your current balance is ETB 300.00.",
            dateEpochMillis = tOldCarrierArrival,
            subscriptionId = 1,
            simSlotIndex = 0
        )

        // Verify effective bank timestamps extracted from body
        val parsedNew = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
            newerSms.address, newerSms.body, newerSms.dateEpochMillis, emptyList()
        )!!
        val parsedOld = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
            delayedOlderSms.address, delayedOlderSms.body, delayedOlderSms.dateEpochMillis, emptyList()
        )!!
        assertEquals(tNewBank, parsedNew.dateEpochMillis)
        assertEquals(tOldBank, parsedOld.dateEpochMillis)
        assertTrue("Effective date of Dec 14 SMS must be newer than delayed Dec 12 SMS", parsedNew.dateEpochMillis > parsedOld.dateEpochMillis)

        // Scan newer first, then delayed older later (simulating late arrival)
        repo.scanAndImportInbox(listOf(newerSms), isUserTriggered = false)
        repo.scanAndImportInbox(listOf(delayedOlderSms), isUserTriggered = false)

        val awash = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        assertEquals(340.00, awash.balance, 0.001)
        assertEquals(tNewBank, awash.explicitBalanceDateMillis)
        assertEquals(0, awash.postAnchorAdjustmentCount)
        // Both transactions imported as history, older did not corrupt balance
        assertEquals(2, db.transactionDao().getApprovedSmsTransactionsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).size)
    }

    // -------------------------------------------------------------------------
    // 4. SAME-MESSAGE NO DOUBLE COUNT ACROSS TELEBIRR, CBE, BOA, DASHEN
    // -------------------------------------------------------------------------

    @Test
    fun allMajorBanks_writtenBalanceNeverDoubleCountsSameMessageAmount() = runBlocking {
        val tSeed = epoch(2026, 12, 1, 8, 0)
        val tMsg = epoch(2026, 12, 14, 12, 30)
        seedConfirmedAccount(SmsBankSender.TELEBIRR.name, 10.0, tSeed, "••••4848")
        seedConfirmedAccount(SmsBankSender.CBE.name, 10.0, tSeed, "••••5678")
        seedConfirmedAccount(SmsBankSender.BOA.name, 10.0, tSeed, "••••9012")
        seedConfirmedAccount("DASHEN", 10.0, tSeed, "••••3344")

        val msgs = listOf(
            RawSmsMessage(
                address = "127",
                body = "Dear Keneni You have received ETB 250.00 from Dawit Kebede on 2026-12-14 12:30. Your current E-Money Account balance is ETB 351.19.",
                dateEpochMillis = tMsg + 10_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "CBE",
                body = "Dear Customer, your Account 1000****5678 has been Credited with ETB 500.00 on 2026-12-14 12:30. Your Current Balance is ETB 1,208.88.",
                dateEpochMillis = tMsg + 10_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "BOA",
                body = "Dear Customer, your account 1234****9012 is debited with ETB 120.00 on 2026-12-14 12:30. Available balance is ETB 880.00.",
                dateEpochMillis = tMsg + 10_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "DashenBank",
                body = "Dear Customer, your Dashen account 0021****3344 has been credited with ETB 300.00 on 2026-12-14 12:30. Your current balance is ETB 1,500.00.",
                dateEpochMillis = tMsg + 10_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            )
        )

        repo.scanAndImportInbox(msgs, isUserTriggered = false)

        val telebirr = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.TELEBIRR.name)!!
        val cbe = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.CBE.name)!!
        val boa = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.BOA.name)!!
        val dashen = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, "DASHEN")!!

        assertEquals(351.19, telebirr.balance, 0.001)
        assertEquals(1208.88, cbe.balance, 0.001)
        assertEquals(880.00, boa.balance, 0.001)
        assertEquals(1500.00, dashen.balance, 0.001)
        assertEquals(0, telebirr.postAnchorAdjustmentCount)
        assertEquals(0, cbe.postAnchorAdjustmentCount)
        assertEquals(0, boa.postAnchorAdjustmentCount)
        assertEquals(0, dashen.postAnchorAdjustmentCount)
    }

    // -------------------------------------------------------------------------
    // 5. UPGRADE REPAIR OF CORRUPTED AWASH BALANCE & PRE-v1.1.6 NULL reportedBalance
    // -------------------------------------------------------------------------

    @Test
    fun repairAccountBalancesFromInbox_fixesCorruptedAwashBalanceAndLegacyNullReportedBalance() = runBlocking {
        val tRealAnchor = epoch(2026, 12, 14, 19, 5)
        val tCorruptFuture = epoch(2026, 12, 15, 10, 0)
        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()

        // Simulate corrupted v1.1.5 state:
        // 1) Stored Awash balance was double-counted (152.19 instead of 102.19) with a polluted timestamp
        db.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.AWASH.name,
                balance = 152.19,
                dateEpochMillis = tCorruptFuture,
                snippetMasked = "Corrupted v1.1.5 balance",
                accountDigitsMasked = "••••1234",
                reason = "",
                explicitBalance = 152.19,
                explicitBalanceDateMillis = tCorruptFuture
            )
        )
        // 2) Pre-v1.1.6 Room transaction had reportedBalance == null and carrier receipt time slightly after body time
        val catId = db.categoryDao().getAllCategoriesSnapshot().first { it.type == TransactionType.INCOME }.id
        db.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Transfer",
                amount = 50.0,
                type = TransactionType.INCOME,
                categoryId = catId,
                dateEpochMillis = tRealAnchor + 12_000L, // carrier receipt time
                note = "Abebe Bikila",
                paymentMethod = "Awash Bank",
                source = TransactionSource.SMS,
                isApproved = true,
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                accountKey = SmsBankSender.AWASH.name,
                reportedBalance = null // legacy pre-v1.1.6 row
            )
        )

        val inbox = listOf(
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been credited with ETB 50.00 on 2026-12-14 19:05 from Abebe Bikila. Your current balance is ETB 102.19.",
                dateEpochMillis = tRealAnchor + 12_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            )
        )

        // Authoritative repair (as run on v1.1.6 upgrade or manual Settings -> Rescan)
        repo.repairAccountBalancesFromInbox(inbox)
        val repaired = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        assertEquals(102.19, repaired.balance, 0.001)
        assertEquals(102.19, repaired.explicitBalance!!, 0.001)
        assertEquals(tRealAnchor, repaired.explicitBalanceDateMillis)
        assertEquals(0, repaired.postAnchorAdjustmentCount)

        // Second repair/rescan is 100% idempotent with zero duplicate transactions
        repo.repairAccountBalancesFromInbox(inbox)
        val afterSecondRepair = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        assertEquals(102.19, afterSecondRepair.balance, 0.001)
        assertEquals(1, db.transactionDao().getApprovedSmsTransactionsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).size)
    }

    // -------------------------------------------------------------------------
    // 6. HOME TOTAL CONSISTENCY & LOCALIZED BALANCE SOURCE DATE (EN / AM / OM)
    // -------------------------------------------------------------------------

    @Test
    fun homeTotalMatchesSumOfAccounts_andBalanceSourceDateFormattedInAllThreeLanguages() {
        val tAwash = epoch(2026, 12, 14, 19, 5)
        val tTelebirr = epoch(2026, 12, 14, 10, 0)
        val tCbe = epoch(2026, 12, 13, 16, 45)

        val accounts = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.TELEBIRR,
                balance = 1.19,
                dateEpochMillis = tTelebirr,
                balanceMessageDateMillis = tTelebirr
            ),
            DetectedAccountBalance(
                sender = SmsBankSender.CBE,
                balance = 8.88,
                dateEpochMillis = tCbe,
                balanceMessageDateMillis = tCbe
            ),
            DetectedAccountBalance(
                sender = SmsBankSender.AWASH,
                balance = 127.19,
                dateEpochMillis = tAwash + 3_600_000L,
                balanceMessageDateMillis = tAwash,
                postAnchorAdjustmentCount = 1,
                postAnchorDelta = 25.00
            )
        )

        val resolved = AccountBalanceCalculator.resolve(detectedBalances = accounts)
        assertEquals(1.19 + 8.88 + 127.19, resolved.totalAvailableBalance, 0.001)
        assertEquals(3, resolved.latestPerAccount.size)

        val awashAccount = resolved.latestPerAccount.first { it.sender == SmsBankSender.AWASH }
        val en = V114Localization.get("en")
        val am = V114Localization.get("am")
        val om = V114Localization.get("om")

        val enLine = AccountBalanceCalculator.formatBalanceSourceLine(awashAccount, en, zone)
        val amLine = AccountBalanceCalculator.formatBalanceSourceLine(awashAccount, am, zone)
        val omLine = AccountBalanceCalculator.formatBalanceSourceLine(awashAccount, om, zone)

        assertEquals("Balance from Awash message, 14 Dec 2026 19:05", enLine)
        assertTrue(amLine.contains("Awash") && amLine.contains("14 Dec 2026 19:05"))
        assertTrue(omLine.contains("Awash") && omLine.contains("14 Dec 2026 19:05"))

        val enAdj = AccountBalanceCalculator.formatPostAnchorAdjustmentLine(awashAccount, "ETB", en)
        val amAdj = AccountBalanceCalculator.formatPostAnchorAdjustmentLine(awashAccount, "ETB", am)
        val omAdj = AccountBalanceCalculator.formatPostAnchorAdjustmentLine(awashAccount, "ETB", om)
        assertNotNull(enAdj)
        assertNotNull(amAdj)
        assertNotNull(omAdj)
        assertTrue(enAdj!!.contains("+ETB 25.00"))

        val telebirrAccount = resolved.latestPerAccount.first { it.sender == SmsBankSender.TELEBIRR }
        assertNull(AccountBalanceCalculator.formatPostAnchorAdjustmentLine(telebirrAccount, "ETB", en))
    }

    // -------------------------------------------------------------------------
    // 7. LARGE INBOX (3,000 SMS) INCREMENTAL SCAN PERFORMANCE & DEDUPE
    // -------------------------------------------------------------------------

    @Test
    fun largeInbox3000Messages_incrementalEnterParsesOnlyNewMessagesAndStaysFast() = runBlocking {
        val baseTime = epoch(2026, 10, 1, 8, 0)
        seedConfirmedAccount(SmsBankSender.AWASH.name, 100.0, baseTime)
        seedConfirmedAccount(SmsBankSender.CBE.name, 500.0, baseTime)

        val allMessages = ArrayList<RawSmsMessage>(3005)
        // 2,995 noise + older bank SMS spread across 60 days
        for (i in 0 until 2997) {
            val ts = baseTime + i * 60_000L
            if (i % 100 == 0) {
                val bal = 100.0 + (i / 100) * 10.0
                allMessages.add(
                    RawSmsMessage(
                        address = "AwashBank",
                        body = "Dear Customer, your account 0132****1234 has been credited with ETB 10.00. Your current balance is ETB $bal. Ref AW$i.",
                        dateEpochMillis = ts,
                        subscriptionId = 1,
                        simSlotIndex = 0
                    )
                )
            } else {
                allMessages.add(
                    RawSmsMessage(
                        address = "8100",
                        body = "Ethio telecom promo offer #$i: dial *999# to enjoy night bonus.",
                        dateEpochMillis = ts,
                        subscriptionId = 1,
                        simSlotIndex = 0
                    )
                )
            }
        }

        val initialFullStart = System.currentTimeMillis()
        val initialResult = repo.scanAndImportInbox(
            messages = allMessages,
            isUserTriggered = false,
            isAuthoritativeFullScan = true
        )
        val initialElapsedMs = System.currentTimeMillis() - initialFullStart
        assertEquals(2997, initialResult.parsedMessageCount)
        assertTrue("Initial 3,000-SMS scan should complete in reasonable time (<15s), took ${initialElapsedMs}ms", initialElapsedMs < 15_000L)

        val lastScanWatermark = baseTime + 2997 * 60_000L + 10 * 60_000L // 10 minutes after last old message

        // Now 3 new messages arrive AFTER the watermark
        val newMsgs = listOf(
            RawSmsMessage(
                address = "8100",
                body = "Promo notice after watermark",
                dateEpochMillis = lastScanWatermark + 60_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been credited with ETB 50.00. Your current balance is ETB 440.00. Ref AWNEW1.",
                dateEpochMillis = lastScanWatermark + 120_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****1234 has been debited with ETB 15.00 for Taxi. Ref AWNEW2.",
                dateEpochMillis = lastScanWatermark + 180_000L,
                subscriptionId = 1,
                simSlotIndex = 0
            )
        )
        val inboxWithNew = allMessages + newMsgs

        // Incremental app enter uses cutoff = lastScanWatermark - 5 min
        val cutoff = SmsInboxScanner.computeIncrementalCutoffMillis(lastScanWatermark)
        val incStart = System.currentTimeMillis()
        val incResult = repo.scanAndImportInbox(
            messages = inboxWithNew,
            isUserTriggered = false,
            isAuthoritativeFullScan = false,
            sinceEpochMillis = cutoff
        )
        val incElapsedMs = System.currentTimeMillis() - incStart

        // Crucial: incremental enter parsed ONLY the 3 new messages, NOT all 3,000!
        assertEquals(3, incResult.parsedMessageCount)
        assertEquals(2, incResult.importedCount)
        assertTrue("Incremental scan of 3 new messages should be fast (<2s), took ${incElapsedMs}ms", incElapsedMs < 2_000L)

        val awashAfterInc = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        // 440.00 (anchor) - 15.00 (later amount-only debit) = 425.00
        assertEquals(425.00, awashAfterInc.balance, 0.001)
        assertEquals(1, awashAfterInc.postAnchorAdjustmentCount)

        // Manual full rescan produces exact same balance and 0 new duplicates
        val manualFullRescan = repo.scanAndImportInbox(
            messages = inboxWithNew,
            isUserTriggered = true,
            isAuthoritativeFullScan = true
        )
        assertEquals(0, manualFullRescan.importedCount)
        val awashAfterFull = db.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!
        assertEquals(425.00, awashAfterFull.balance, 0.001)
    }

    // -------------------------------------------------------------------------
    // 8. ROOM MIGRATION_12_13 & VERSION 1.1.6 / CODE 17
    // -------------------------------------------------------------------------

    @Test
    fun roomMigration12To13_preservesExistingDataAndAddsV116Columns() {
        val dbName = "v116_migration_12_13_test.db"
        context.deleteDatabase(dbName)
        val legacyHelper = object : SQLiteOpenHelper(context, dbName, null, 12) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        amount REAL NOT NULL,
                        type TEXT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        dateEpochMillis INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        source TEXT NOT NULL,
                        isApproved INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        counterpartyAccountMasked TEXT,
                        simProfileId INTEGER NOT NULL DEFAULT 1,
                        smsSubscriptionId INTEGER,
                        isNoteUserEdited INTEGER NOT NULL DEFAULT 0,
                        isCategoryPinned INTEGER NOT NULL DEFAULT 0,
                        reasonSource TEXT NOT NULL DEFAULT 'AUTO',
                        reasonParserVersion INTEGER NOT NULL DEFAULT 1,
                        reasonConfidence TEXT NOT NULL DEFAULT 'HIGH',
                        counterpartyBank TEXT,
                        simAttributionStatus TEXT NOT NULL DEFAULT 'CONFIRMED',
                        excludeFromRunway INTEGER NOT NULL DEFAULT 0,
                        accountKey TEXT,
                        savingsPromptStatus TEXT NOT NULL DEFAULT 'NONE'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE sim_accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        simProfileId INTEGER NOT NULL,
                        senderName TEXT NOT NULL,
                        balance REAL NOT NULL,
                        dateEpochMillis INTEGER NOT NULL,
                        snippetMasked TEXT NOT NULL DEFAULT '',
                        accountDigitsMasked TEXT NOT NULL DEFAULT '',
                        reason TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL,
                        explicitBalance REAL,
                        explicitBalanceDateMillis INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO sim_accounts (simProfileId, senderName, balance, dateEpochMillis, updatedAt, explicitBalance, explicitBalanceDateMillis)
                    VALUES (1, 'AWASH', 102.19, 1700000000000, 1700000000000, 102.19, 1700000000000)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO transactions (title, amount, type, categoryId, dateEpochMillis, note, paymentMethod, source, isApproved, createdAt)
                    VALUES ('Transfer', 50.0, 'INCOME', 1, 1700000000000, 'Abebe', 'Awash Bank', 'SMS', 1, 1700000000000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        legacyHelper.writableDatabase.close()
        legacyHelper.close()

        val supportHelper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(13) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 12 && newVersion == 13) {
                            FinanceDatabase.MIGRATION_12_13.migrate(db)
                        }
                    }
                })
                .build()
        )
        try {
            val migrated = supportHelper.writableDatabase
            migrated.query("SELECT balance, postAnchorAdjustmentCount, postAnchorDelta FROM sim_accounts WHERE senderName = 'AWASH'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(102.19, c.getDouble(0), 0.001)
                assertEquals(0, c.getInt(1))
                assertEquals(0.0, c.getDouble(2), 0.001)
            }
            migrated.query("SELECT amount, reportedBalance FROM transactions WHERE paymentMethod = 'Awash Bank'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(50.0, c.getDouble(0), 0.001)
                assertTrue(c.isNull(1))
            }
        } finally {
            supportHelper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun versionIs118AndCode19() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.0", BuildConfig.VERSION_NAME)
        assertEquals(21, BuildConfig.VERSION_CODE)
        assertEquals(21, FinanceApplication.CURRENT_APP_VERSION_CODE)
        assertFalse(BuildConfig.VERSION_NAME.isBlank())
    }
}
