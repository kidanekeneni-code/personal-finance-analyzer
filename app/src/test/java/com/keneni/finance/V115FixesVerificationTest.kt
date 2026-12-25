package com.keneni.finance

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SimIdentityUtils
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsCategorizer
import com.keneni.finance.ui.util.DailyLimitStatus
import com.keneni.finance.ui.util.SavingsAndRunwayCalculator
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * Comprehensive v1.1.5 verification suite covering:
 * 1) Evidence 1 & Evidence 2 exact screenshot bug shapes (zero false account prompts)
 * 2) Multi-bank parser understanding matrix (Telebirr, CBE, Awash, BOA, Dashen, Co-op/eBirr, Nib, Zemen, Hibret, Enat, Siinqee, Bunna, Wegagen, M-Pesa)
 * 3) Persistent candidate decisions (Import / Not mine / Later) & v1.1.4->v1.1.5 upgrade cleanup
 * 4) Deterministic ledger + snapshot balance reconciliation & Awash received-birr balance fix
 * 5) Saving mode v1.1.5: income-to-savings prompt eligibility/actions & daily spending limit + warnings + manual override
 * 6) Room MIGRATION_11_12 and v1.1.5 / versionCode 16 checks
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V115FixesVerificationTest {

    private lateinit var context: Context
    private lateinit var database: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database)
        runBlocking {
            repository.ensureDefaultCategories()
            repository.ensureMainSimProfile()
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    // =========================================================================
    // 1. EVIDENCE 1 & EVIDENCE 2 — EXACT SCREENSHOT CASES
    // =========================================================================

    @Test
    fun evidence1_telebirr127NightInternetPackagePhoneTail_noPrompt_reasonInternet_balancePreserved() = runBlocking {
        val now = 1_734_500_000_000L // newer Dec 18
        val oldDec3 = 1_733_189_940_000L // older Dec 3

        // Existing Home state: Telebirr 1.19 + CBE 8.88 + Awash 102.19 = 112.26
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.TELEBIRR.name,
                balance = 1.19,
                dateEpochMillis = now,
                explicitBalance = 1.19,
                explicitBalanceDateMillis = now
            )
        )
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.CBE.name,
                balance = 8.88,
                dateEpochMillis = now,
                explicitBalance = 8.88,
                explicitBalanceDateMillis = now
            )
        )
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.AWASH.name,
                balance = 102.19,
                dateEpochMillis = now,
                explicitBalance = 102.19,
                explicitBalanceDateMillis = now
            )
        )

        val body = "Dear Keneni You have paid ETB 3.00 for package Night Internet package 240MB " +
            "purchase made for 2519****4848 on 03/12/2025 01:39:12. Your transaction number is BLX12345. " +
            "Your current E-Money Account balance is ETB 17.19. Thank you for using telebirr."

        // Own-account tail must NOT capture package phone tail 4848
        val ownTail = SimIdentityUtils.extractMaskedAccountFingerprint(SmsBankSender.TELEBIRR, body)
        assertNull("Package phone tail ••••4848 must not become own-account identity", ownTail)

        val scanResult = repository.scanAndImportInbox(
            listOf(
                RawSmsMessage(
                    address = "127",
                    body = body,
                    dateEpochMillis = oldDec3,
                    subscriptionId = 1,
                    simSlotIndex = 0
                )
            ),
            isUserTriggered = true
        )

        // Zero false new-account prompts
        assertTrue("No new-account candidate may be created for known Telebirr 127", scanResult.newlyCreatedCandidates.isEmpty())
        assertTrue(
            "Pending candidates table must stay empty",
            database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty()
        )

        // Imported as 1 expense of 3.00 with clean reason "Internet" (no "Dear", no phone tail)
        val txs = database.transactionDao().getAllTransactionsSnapshot()
        assertEquals(1, txs.size)
        val tx = txs.first()
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(3.00, tx.amount, 0.001)
        assertEquals("Internet", tx.title)
        assertFalse("Reason must not contain Dear", tx.title.contains("Dear", ignoreCase = true))
        assertFalse("Reason must not contain phone tail", tx.title.contains("4848"))

        // Newer Telebirr balance (1.19) must NEVER be overwritten by older Dec 3 balance (17.19)
        val telebirrAcc = database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.TELEBIRR.name)
        assertNotNull(telebirrAcc)
        assertEquals(1.19, telebirrAcc!!.balance, 0.001)
        val total = database.simAccountDao().getAccountsForProfileSnapshot(SimProfileEntity.MAIN_SIM_ID).sumOf { it.balance }
        assertEquals(112.26, total, 0.001)
    }

    @Test
    fun evidence2_telebirr127TransferredToHaftuAreyaMaskedPhone_andMirrorReceivedFrom_noPrompt_nameOnlyReason() = runBlocking {
        val now = 1_734_500_000_000L // newer Dec 18
        val oldNov30 = 1_732_960_000_000L // older Nov 30

        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.TELEBIRR.name,
                balance = 1.19,
                dateEpochMillis = now,
                explicitBalance = 1.19,
                explicitBalanceDateMillis = now
            )
        )

        val transferBody = "Dear Keneni You have transferred ETB 15.00 to Haftu Areya (2519****7002) " +
            "on 30/11/2025 14:10:00. Your transaction number is TXN99881. " +
            "Your current E-Money Account balance is ETB 77.19. Thank you for using telebirr."

        // Counterparty phone tail (7002) must NEVER become own-account tail
        assertNull(
            "Recipient masked phone tail 7002 must never become own account tail",
            SimIdentityUtils.extractMaskedAccountFingerprint(SmsBankSender.TELEBIRR, transferBody)
        )

        val transferScan = repository.scanAndImportInbox(
            listOf(
                RawSmsMessage(
                    address = "127",
                    body = transferBody,
                    dateEpochMillis = oldNov30,
                    subscriptionId = 1,
                    simSlotIndex = 0
                )
            ),
            isUserTriggered = true
        )

        assertTrue("No candidate created for transfer to Haftu Areya", transferScan.newlyCreatedCandidates.isEmpty())
        assertTrue(database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty())

        val txsAfterTransfer = database.transactionDao().getAllTransactionsSnapshot()
        assertEquals(1, txsAfterTransfer.size)
        val transferTx = txsAfterTransfer.first()
        assertEquals(TransactionType.EXPENSE, transferTx.type)
        assertEquals(15.00, transferTx.amount, 0.001)
        assertEquals("Haftu", transferTx.title)
        assertEquals("Haftu Areya", transferTx.note)
        assertFalse("Reason must not contain masked phone", transferTx.note.contains("7002"))
        assertFalse("Category title must not contain masked phone", transferTx.title.contains("7002"))
        assertEquals("•••• 7002", transferTx.counterpartyAccountMasked)

        // Newer balance 1.19 unchanged by old Nov 30 snapshot (77.19)
        val telebirrAfterTransfer = database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.TELEBIRR.name)!!
        assertEquals(1.19, telebirrAfterTransfer.balance, 0.001)

        // Mirror case: received from a named person with masked phone in brackets (also older date)
        val receivedBody = "Dear Keneni You have received ETB 25.00 from Abebe Bikila (2519****8811) " +
            "on 01/12/2025 09:30:00. Your transaction number is TXN99882. " +
            "Your current E-Money Account balance is ETB 102.19. Thank you for using telebirr."

        assertNull(
            "Sender masked phone tail 8811 must never become own account tail",
            SimIdentityUtils.extractMaskedAccountFingerprint(SmsBankSender.TELEBIRR, receivedBody)
        )

        val receivedScan = repository.scanAndImportInbox(
            listOf(
                RawSmsMessage(
                    address = "127",
                    body = receivedBody,
                    dateEpochMillis = oldNov30 + 86_400_000L,
                    subscriptionId = 1,
                    simSlotIndex = 0
                )
            ),
            isUserTriggered = true
        )

        assertTrue("No candidate created for received-from Abebe Bikila", receivedScan.newlyCreatedCandidates.isEmpty())
        assertTrue(database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty())

        val allTxs = database.transactionDao().getAllTransactionsSnapshot()
        assertEquals(2, allTxs.size)
        val receivedTx = allTxs.first { it.type == TransactionType.INCOME }
        assertEquals(25.00, receivedTx.amount, 0.001)
        assertEquals("Abebe", receivedTx.title)
        assertEquals("Abebe Bikila", receivedTx.note)
        assertFalse("Reason must not contain sender masked phone", receivedTx.note.contains("8811"))
        assertFalse("Category title must not contain sender masked phone", receivedTx.title.contains("8811"))
        assertEquals("•••• 8811", receivedTx.counterpartyAccountMasked)

        // Newer Telebirr balance STILL 1.19
        assertEquals(
            1.19,
            database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.TELEBIRR.name)!!.balance,
            0.001
        )
    }

    // =========================================================================
    // 2. MULTI-BANK PARSER UNDERSTANDING VERIFICATION MATRIX
    // =========================================================================

    private data class ParserCase(
        val label: String,
        val sender: String,
        val body: String,
        val expectedAccountKey: String,
        val expectedIncoming: Boolean,
        val expectedAmount: Double,
        val expectedExplicitBalance: Double?,
        val expectedReasonContains: String,
        val expectedOwnTail: String?,
        val forbiddenOwnTailDigits: String? = null
    )

    @Test
    fun multiBankParserUnderstandingMatrix_allBanksAndFormats_noFalsePrompts() = runBlocking {
        val baseTime = 1_735_000_000_000L
        // Pre-seed known accounts on Main SIM so we also assert NO false prompts for known accounts
        val knownKeys = listOf(
            "TELEBIRR", "CBE", "AWASH", "BOA",
            "DASHEN", "COOP", "NIB", "ZEMEN",
            "HIBRET", "ENAT", "SIINQEE", "BUNNA",
            "WEGAGEN", "MPESA"
        )
        knownKeys.forEach { key ->
            database.simAccountDao().upsertSimAccount(
                SimAccountEntity(
                    simProfileId = SimProfileEntity.MAIN_SIM_ID,
                    senderName = key,
                    balance = 100.0,
                    dateEpochMillis = baseTime - 10_000_000L,
                    explicitBalance = 100.0,
                    explicitBalanceDateMillis = baseTime - 10_000_000L
                )
            )
        }

        val cases = listOf(
            ParserCase(
                label = "Telebirr paid internet package (Evidence 1)",
                sender = "127",
                body = "Dear Keneni You have paid ETB 3.00 for package Night Internet package 240MB purchase made for 2519****4848 on 03/12/2025. Your current E-Money Account balance is ETB 17.19.",
                expectedAccountKey = "TELEBIRR",
                expectedIncoming = false,
                expectedAmount = 3.0,
                expectedExplicitBalance = 17.19,
                expectedReasonContains = "Internet",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "4848"
            ),
            ParserCase(
                label = "Telebirr transferred to person with masked phone (Evidence 2)",
                sender = "127",
                body = "Dear Keneni You have transferred ETB 15.00 to Haftu Areya (2519****7002) on 30/11/2025. Your current E-Money Account balance is ETB 77.19.",
                expectedAccountKey = "TELEBIRR",
                expectedIncoming = false,
                expectedAmount = 15.0,
                expectedExplicitBalance = 77.19,
                expectedReasonContains = "Haftu Areya",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "7002"
            ),
            ParserCase(
                label = "Telebirr received from person with masked phone",
                sender = "127",
                body = "Dear Keneni You have received ETB 250.00 from Sara Tadesse (2519****3321) on 10/12/2025. Your current E-Money Account balance is ETB 327.19.",
                expectedAccountKey = "TELEBIRR",
                expectedIncoming = true,
                expectedAmount = 250.0,
                expectedExplicitBalance = 327.19,
                expectedReasonContains = "Sara Tadesse",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "3321"
            ),
            ParserCase(
                label = "Telebirr airtime purchase",
                sender = "127",
                body = "Dear Keneni You have paid ETB 50.00 for airtime recharge made for 2519****4848. Your current balance is ETB 277.19.",
                expectedAccountKey = "TELEBIRR",
                expectedIncoming = false,
                expectedAmount = 50.0,
                expectedExplicitBalance = 277.19,
                expectedReasonContains = "Airtime",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "4848"
            ),
            ParserCase(
                label = "Telebirr own-bank transfer to CBE",
                sender = "127",
                body = "Dear Keneni You have transferred ETB 500.00 to Commercial Bank of Ethiopia account 1000****9102. Your current balance is ETB 120.00.",
                expectedAccountKey = "TELEBIRR",
                expectedIncoming = false,
                expectedAmount = 500.0,
                expectedExplicitBalance = 120.0,
                expectedReasonContains = "CBE",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "9102"
            ),
            ParserCase(
                label = "CBE credited with balance and own account tail",
                sender = "CBE",
                body = "Dear Keneni your Account 1*****4201 has been Credited with ETB 1,250.00 from Dawit Bekele. Your Current Balance is ETB 1,258.88.",
                expectedAccountKey = "CBE",
                expectedIncoming = true,
                expectedAmount = 1250.0,
                expectedExplicitBalance = 1258.88,
                expectedReasonContains = "Dawit Bekele",
                expectedOwnTail = "•••• 4201"
            ),
            ParserCase(
                label = "CBE debited with balance and own account tail",
                sender = "CBE",
                body = "Dear Keneni your Account 1*****4201 has been Debited with ETB 180.00 for Kaldis Coffee. Your Current Balance is ETB 1,078.88.",
                expectedAccountKey = "CBE",
                expectedIncoming = false,
                expectedAmount = 180.0,
                expectedExplicitBalance = 1078.88,
                expectedReasonContains = "Coffee",
                expectedOwnTail = "•••• 4201"
            ),
            ParserCase(
                label = "CBE service fee debit",
                sender = "CBE",
                body = "Dear Customer your Account 1*****4201 has been debited with ETB 5.00 for Service Charge. Your Current Balance is ETB 1,073.88.",
                expectedAccountKey = "CBE",
                expectedIncoming = false,
                expectedAmount = 5.0,
                expectedExplicitBalance = 1073.88,
                expectedReasonContains = "Service",
                expectedOwnTail = "•••• 4201"
            ),
            ParserCase(
                label = "Awash credited amount-only (no balance in SMS)",
                sender = "AwashBank",
                body = "Dear Customer, Your A/C ****6512 is credited with ETB 1.00 from Meron Girma Ref: AW88210.",
                expectedAccountKey = "AWASH",
                expectedIncoming = true,
                expectedAmount = 1.0,
                expectedExplicitBalance = null,
                expectedReasonContains = "Meron Girma",
                expectedOwnTail = "•••• 6512"
            ),
            ParserCase(
                label = "Awash credited with Cur Bal abbreviation",
                sender = "AwashBank",
                body = "Dear Customer, Your A/C ****6512 has been credited by ETB 400.00 from Samuel Tesfaye. Cur Bal: ETB 502.19.",
                expectedAccountKey = "AWASH",
                expectedIncoming = true,
                expectedAmount = 400.0,
                expectedExplicitBalance = 502.19,
                expectedReasonContains = "Samuel Tesfaye",
                expectedOwnTail = "•••• 6512"
            ),
            ParserCase(
                label = "Awash debited with Avail Bal abbreviation",
                sender = "AwashBirr",
                body = "Dear Customer, Your A/C ****6512 has been debited with ETB 85.00 to Hana Alemu. Avail Bal ETB 417.19.",
                expectedAccountKey = "AWASH",
                expectedIncoming = false,
                expectedAmount = 85.0,
                expectedExplicitBalance = 417.19,
                expectedReasonContains = "Hana Alemu",
                expectedOwnTail = "•••• 6512"
            ),
            ParserCase(
                label = "Bank of Abyssinia (BOA) credited with balance",
                sender = "BOA",
                body = "Dear Customer, Your account ****7741 has been credited with ETB 900.00 from Biniam Hailu. Available Balance is ETB 1,900.00.",
                expectedAccountKey = "BOA",
                expectedIncoming = true,
                expectedAmount = 900.0,
                expectedExplicitBalance = 1900.0,
                expectedReasonContains = "Biniam Hailu",
                expectedOwnTail = "•••• 7741"
            ),
            ParserCase(
                label = "Bank of Abyssinia (BOA) debited with balance",
                sender = "Abyssinia",
                body = "Dear Customer, Your account ****7741 has been debited with ETB 120.00 for Shoa Supermarket. Balance is ETB 1,780.00.",
                expectedAccountKey = "BOA",
                expectedIncoming = false,
                expectedAmount = 120.0,
                expectedExplicitBalance = 1780.0,
                expectedReasonContains = "Shoa",
                expectedOwnTail = "•••• 7741"
            ),
            ParserCase(
                label = "Dashen Bank credited with balance",
                sender = "DashenBank",
                body = "Dear Customer, your account ****3104 has been credited with ETB 650.00 from Tigist Bekele. Current Balance: ETB 1,650.00.",
                expectedAccountKey = "DASHEN",
                expectedIncoming = true,
                expectedAmount = 650.0,
                expectedExplicitBalance = 1650.0,
                expectedReasonContains = "Tigist Bekele",
                expectedOwnTail = "•••• 3104"
            ),
            ParserCase(
                label = "Co-op Bank / eBirr debited with balance",
                sender = "CoopBank",
                body = "Dear Customer, your account ****9012 has been debited with ETB 45.00 for airtime. Current Balance is ETB 455.00.",
                expectedAccountKey = "COOP",
                expectedIncoming = false,
                expectedAmount = 45.0,
                expectedExplicitBalance = 455.0,
                expectedReasonContains = "Airtime",
                expectedOwnTail = "•••• 9012"
            ),
            ParserCase(
                label = "Nib Bank credited with Bal.",
                sender = "NibBank",
                body = "Dear Customer, your account ****5519 is credited with ETB 300.00 from Yosef Kebede. Bal. ETB 1,300.00.",
                expectedAccountKey = "NIB",
                expectedIncoming = true,
                expectedAmount = 300.0,
                expectedExplicitBalance = 1300.0,
                expectedReasonContains = "Yosef Kebede",
                expectedOwnTail = "•••• 5519"
            ),
            ParserCase(
                label = "Zemen Bank debited with balance",
                sender = "ZemenBank",
                body = "Dear Customer, your account ****2240 has been debited with ETB 210.00 for lunch at Habesha Restaurant. Avail Bal: ETB 2,790.00.",
                expectedAccountKey = "ZEMEN",
                expectedIncoming = false,
                expectedAmount = 210.0,
                expectedExplicitBalance = 2790.0,
                expectedReasonContains = "Lunch",
                expectedOwnTail = "•••• 2240"
            ),
            ParserCase(
                label = "M-Pesa transferred to person with masked phone",
                sender = "MPESA",
                body = "Dear Customer, You have transferred ETB 75.00 to Chaltu Gemechu (2517****6633). New balance is ETB 425.00.",
                expectedAccountKey = "MPESA",
                expectedIncoming = false,
                expectedAmount = 75.0,
                expectedExplicitBalance = 425.0,
                expectedReasonContains = "Chaltu Gemechu",
                expectedOwnTail = null,
                forbiddenOwnTailDigits = "6633"
            )
        )

        cases.forEachIndexed { idx, tc ->
            val ts = baseTime + idx * 60_000L
            val movement = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                rawSender = tc.sender,
                body = tc.body,
                timestampMillis = ts,
                customAccounts = emptyList()
            )
            assertNotNull("${tc.label}: movement must parse", movement)
            assertEquals("${tc.label}: accountKey", tc.expectedAccountKey, movement!!.canonicalAccountKey)
            assertEquals("${tc.label}: direction", tc.expectedIncoming, movement.isIncoming)
            assertEquals("${tc.label}: amount", tc.expectedAmount, movement.amount, 0.001)

            val bal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                rawSender = tc.sender,
                body = tc.body,
                timestampMillis = ts,
                customAccounts = emptyList()
            )
            if (tc.expectedExplicitBalance != null) {
                assertNotNull("${tc.label}: explicit balance must parse", bal)
                assertEquals("${tc.label}: explicit balance value", tc.expectedExplicitBalance, bal!!.balance, 0.001)
            } else {
                assertNull("${tc.label}: amount-only must not invent explicit balance", bal)
            }

            // Own-account tail check
            val ownTail = SimIdentityUtils.normalizeAccountTail(movement.simFingerprintMasked)
            if (tc.expectedOwnTail != null) {
                assertEquals("${tc.label}: own account tail", tc.expectedOwnTail, ownTail)
            } else {
                assertEquals("${tc.label}: no own account tail expected", "", ownTail)
            }
            if (tc.forbiddenOwnTailDigits != null) {
                assertFalse(
                    "${tc.label}: counterparty/phone digits ${tc.forbiddenOwnTailDigits} must NEVER be own tail",
                    ownTail.contains(tc.forbiddenOwnTailDigits)
                )
            }

            // Name-only display reason check
            val cat = SmsCategorizer.categorize(movement)
            assertTrue(
                "${tc.label}: displayReason '${cat.displayReason}' should contain '${tc.expectedReasonContains}'",
                cat.displayReason.contains(tc.expectedReasonContains, ignoreCase = true)
            )
            assertFalse("${tc.label}: reason must not contain 'Dear'", cat.displayReason.contains("Dear", ignoreCase = true))
            if (tc.forbiddenOwnTailDigits != null) {
                assertFalse(
                    "${tc.label}: reason must not contain masked phone digits",
                    cat.displayReason.contains(tc.forbiddenOwnTailDigits)
                )
            }

            // Full inbox import check: known account must NEVER create a new-account candidate
            val scan = repository.scanAndImportInbox(
                listOf(
                    RawSmsMessage(
                        address = tc.sender,
                        body = tc.body,
                        dateEpochMillis = ts,
                        subscriptionId = 1,
                        simSlotIndex = 0
                    )
                ),
                isUserTriggered = false
            )
            assertTrue("${tc.label}: known account must NEVER prompt", scan.newlyCreatedCandidates.isEmpty())
        }

        assertTrue(
            "Zero false pending candidates across all 18 multi-bank test messages",
            database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty()
        )
    }

    // =========================================================================
    // 3. PERSISTENT CANDIDATE DECISIONS & v1.1.4 UPGRADE CLEANUP
    // =========================================================================

    @Test
    fun candidatePersistence_laterAndNotMineSurviveRescan_andUpgradeCleanupRemovesFalseCandidates() = runBlocking {
        val now = 1_735_100_000_000L

        // Existing Telebirr account on Main SIM
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.TELEBIRR.name,
                balance = 1.19,
                dateEpochMillis = now,
                explicitBalance = 1.19,
                explicitBalanceDateMillis = now
            )
        )

        // Seed stale false v1.1.4 pending candidates for Telebirr (phone tail 4848 & recipient tail 7002)
        database.detectedAccountCandidateDao().upsertCandidate(
            DetectedAccountCandidateEntity(
                senderKey = "TELEBIRR",
                rawSender = "127",
                suggestedName = "Telebirr",
                maskedAccountTail = "••••4848",
                sampleSnippet = "Night Internet package",
                detectedBalance = 17.19,
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                status = DetectedAccountCandidateEntity.STATUS_PENDING
            )
        )
        database.detectedAccountCandidateDao().upsertCandidate(
            DetectedAccountCandidateEntity(
                senderKey = "TELEBIRR",
                rawSender = "127",
                suggestedName = "Telebirr",
                maskedAccountTail = "•••• 7002",
                sampleSnippet = "transferred to Haftu Areya",
                detectedBalance = 77.19,
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                status = DetectedAccountCandidateEntity.STATUS_PENDING
            )
        )

        // Run v1.1.5 upgrade cleanup
        val cleaned = repository.cleanupAndMergeDuplicateCandidatesOnUpgrade()
        assertTrue("Upgrade cleanup must remove stale false Telebirr candidates", cleaned >= 2)
        assertTrue(
            "No false Telebirr pending candidates may remain after cleanup",
            database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty()
        )

        // Truly new unknown bank with own-account tail -> prompts ONCE
        val newBankMsg = RawSmsMessage(
            address = "BunnaBank",
            body = "Dear Customer, Your account ****9910 has been credited with ETB 500.00 from Dawit. Current Balance is ETB 1,500.00.",
            dateEpochMillis = now + 10_000L,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val scan1 = repository.scanAndImportInbox(listOf(newBankMsg), isUserTriggered = true)
        assertEquals("Truly new bank must create 1 candidate", 1, scan1.newlyCreatedCandidates.size)
        val cand = scan1.newlyCreatedCandidates.first()
        assertEquals("•••• 9910", cand.maskedAccountTail)

        // Repeated message for same identity -> must NOT create a second candidate
        val newBankMsg2 = RawSmsMessage(
            address = "BunnaBank",
            body = "Dear Customer, Your account ****9910 has been debited with ETB 50.00 for Coffee. Current Balance is ETB 1,450.00.",
            dateEpochMillis = now + 20_000L,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val scan2 = repository.scanAndImportInbox(listOf(newBankMsg2), isUserTriggered = true)
        assertTrue("Repeated tx for same pending identity must not create duplicate candidate", scan2.newlyCreatedCandidates.isEmpty())
        assertEquals(1, database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().size)

        // Tap "Later" -> persisted in Room as STATUS_LATER; rescanning must NOT re-prompt
        repository.markCandidateLater(cand.id)
        assertTrue(database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty())
        val scan3 = repository.scanAndImportInbox(listOf(newBankMsg, newBankMsg2), isUserTriggered = true)
        assertTrue("STATUS_LATER must persist across rescan", scan3.newlyCreatedCandidates.isEmpty())
        assertTrue(database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty())

        // Truly new bank #2 -> mark "Not mine" -> must NEVER prompt again
        val bank2Msg = RawSmsMessage(
            address = "WegagenBank",
            body = "Dear Customer, Your account ****4411 has been credited with ETB 200.00. Current Balance is ETB 200.00.",
            dateEpochMillis = now + 30_000L,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val scan4 = repository.scanAndImportInbox(listOf(bank2Msg), isUserTriggered = true)
        assertEquals(1, scan4.newlyCreatedCandidates.size)
        repository.ignoreCandidateSender(scan4.newlyCreatedCandidates.first())
        val scan5 = repository.scanAndImportInbox(listOf(bank2Msg), isUserTriggered = true)
        assertTrue("Ignored (Not mine) identity must never prompt again", scan5.newlyCreatedCandidates.isEmpty())
        assertTrue(database.detectedAccountCandidateDao().getPendingCandidatesSnapshot().isEmpty())
    }

    // =========================================================================
    // 4. AWASH BALANCE RECONCILIATION — AMOUNT-ONLY, OUT-OF-ORDER, NO DOUBLE COUNT
    // =========================================================================

    @Test
    fun awashBalanceReconciliation_receivedAmountOnlyAddsOnce_olderNeverOverwritesNewer() = runBlocking {
        val t0 = 1_735_200_000_000L // initial explicit snapshot: 102.19
        val tOld = t0 - 86_400_000L // older snapshot: 500.00 (history only!)
        val t1 = t0 + 60_000L       // received 1.00 birr (amount-only, NO balance line!)
        val t2 = t0 + 120_000L      // received 250.00 birr (amount-only)
        val t3 = t0 + 180_000L      // debited 50.00 birr (amount-only)

        // Seed Awash initial confirmed account with explicit snapshot 102.19
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = SimProfileEntity.MAIN_SIM_ID,
                senderName = SmsBankSender.AWASH.name,
                balance = 102.19,
                dateEpochMillis = t0,
                accountDigitsMasked = "••••6512",
                explicitBalance = 102.19,
                explicitBalanceDateMillis = t0
            )
        )

        val msgReceived1Birr = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, Your A/C ****6512 is credited with ETB 1.00 from Dawit Ref: AW0001.",
            dateEpochMillis = t1,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val msgReceived250 = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, Your A/C ****6512 has been credited by ETB 250.00 from Sara Ref: AW0002.",
            dateEpochMillis = t2,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val msgDebited50 = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, Your A/C ****6512 has been debited with ETB 50.00 for Coffee Ref: AW0003.",
            dateEpochMillis = t3,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        val msgOlderSnapshot = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, Your A/C ****6512 was credited with ETB 10.00 from OldSender Ref: AW0000. Cur Bal: ETB 500.00.",
            dateEpochMillis = tOld,
            subscriptionId = 1,
            simSlotIndex = 0
        )

        // First scan: 1.00 birr received -> balance MUST become 103.19
        repository.scanAndImportInbox(listOf(msgReceived1Birr), isUserTriggered = true)
        assertEquals(
            "Received 1 birr on Awash must add to balance (102.19 + 1.00 = 103.19)",
            103.19,
            database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!.balance,
            0.001
        )

        // Second scan with +250, -50, older snapshot, AND duplicate 1.00 birr -> must be 102.19 + 1 + 250 - 50 = 303.19
        repository.scanAndImportInbox(
            listOf(msgReceived1Birr, msgReceived250, msgDebited50, msgOlderSnapshot),
            isUserTriggered = true
        )
        assertEquals(
            "Reconciled Awash balance must equal 102.19 + 1 + 250 - 50 = 303.19 with zero double-counting",
            303.19,
            database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!.balance,
            0.001
        )

        // Rescanning everything a third time + calling reconcileAllAccountBalances() must stay 303.19
        repository.scanAndImportInbox(
            listOf(msgReceived1Birr, msgReceived250, msgDebited50, msgOlderSnapshot),
            isUserTriggered = true
        )
        repository.reconcileAllAccountBalances()
        assertEquals(
            "Repeated rescan and reconciliation must be idempotent (303.19)",
            303.19,
            database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!.balance,
            0.001
        )

        // Newer explicit snapshot arrives (e.g. 400.00 at t4) -> becomes new trusted anchor
        val t4 = t3 + 60_000L
        val msgNewSnapshot = RawSmsMessage(
            address = "AwashBank",
            body = "Dear Customer, Your A/C ****6512 is credited with ETB 96.81 from Bonus Ref: AW0004. Avail Bal: ETB 400.00.",
            dateEpochMillis = t4,
            subscriptionId = 1,
            simSlotIndex = 0
        )
        repository.scanAndImportInbox(listOf(msgNewSnapshot), isUserTriggered = true)
        assertEquals(
            "Newer explicit snapshot must update anchor cleanly to 400.00",
            400.00,
            database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name)!!.balance,
            0.001
        )
    }

    // =========================================================================
    // 5. SAVING MODE v1.1.5 — INCOME PROMPT & DAILY SPENDING LIMIT
    // =========================================================================

    @Test
    fun savingModeV115_incomePromptEligibility_addAllAddPartNotNow_andNoReNag() = runBlocking {
        val now = System.currentTimeMillis()
        val mainSim = database.simProfileDao().getSimProfileById(SimProfileEntity.MAIN_SIM_ID)!!
        val goalId = repository.createSavingsGoal(
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            name = "Emergency Fund",
            targetAmount = 5_000.0,
            startingAmount = 500.0,
            targetDateEpochMillis = now + 30L * 86_400_000L,
            frequency = SavingsGoalEntity.FREQUENCY_WEEKLY
        )
        val goal = database.savingsGoalDao().getGoalsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).first { it.id == goalId }
        val incomeCatId = database.categoryDao().getAllCategoriesSnapshot().first { it.type == TransactionType.INCOME }.id
        val expenseCatId = database.categoryDao().getAllCategoriesSnapshot().first { it.type == TransactionType.EXPENSE }.id

        // 1. Real received income (500 ETB after goal start) -> ELIGIBLE
        val salaryTxId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Salary",
                amount = 500.0,
                type = TransactionType.INCOME,
                categoryId = incomeCatId,
                dateEpochMillis = now + 5_000L,
                paymentMethod = "CBE",
                source = TransactionSource.SMS,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val salaryTx = database.transactionDao().getAllTransactionsSnapshot().first { it.id == salaryTxId }
        assertTrue(
            "Real received income >= 10 ETB must trigger savings prompt",
            SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(
                tx = salaryTx,
                allApprovedForSim = listOf(TransactionWithCategory(salaryTx, null)),
                ownedAccountShortLabels = setOf("CBE", "Telebirr"),
                activeGoal = goal,
                simProfile = mainSim
            )
        )

        // 2. Own-account transfer (matching EXPENSE on Telebirr within 5 min) -> EXCLUDED
        val transferOutId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "CBE",
                amount = 300.0,
                type = TransactionType.EXPENSE,
                categoryId = expenseCatId,
                dateEpochMillis = now + 10_000L,
                paymentMethod = "Telebirr",
                counterpartyBank = "CBE",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val transferInId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Telebirr",
                amount = 300.0,
                type = TransactionType.INCOME,
                categoryId = incomeCatId,
                dateEpochMillis = now + 15_000L,
                paymentMethod = "CBE",
                counterpartyBank = "Telebirr",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val allTxs = database.transactionDao().getAllTransactionsSnapshot().map { TransactionWithCategory(it, null) }
        val transferInTx = allTxs.first { it.transaction.id == transferInId }.transaction
        assertFalse(
            "Own-account transfer must NOT trigger savings prompt",
            SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(
                tx = transferInTx,
                allApprovedForSim = allTxs,
                ownedAccountShortLabels = setOf("CBE", "Telebirr"),
                activeGoal = goal,
                simProfile = mainSim
            )
        )

        // 3. Tiny amount (< 10 ETB), Interest credit, hidden/friend SIM, removed SIM, paused goal -> ALL EXCLUDED
        val tinyTx = salaryTx.copy(id = 9001L, amount = 3.0)
        val interestTx = salaryTx.copy(id = 9002L, title = "Interest", amount = 25.0)
        assertFalse(SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(tinyTx, allTxs, emptySet(), goal, mainSim))
        assertFalse(SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(interestTx, allTxs, emptySet(), goal, mainSim))
        assertFalse(SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(salaryTx, allTxs, emptySet(), goal.copy(isPaused = true), mainSim))
        assertFalse(SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(salaryTx, allTxs, emptySet(), goal, mainSim.copy(isHidden = true)))
        assertFalse(SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(salaryTx, allTxs, emptySet(), goal, mainSim.copy(isRemovedFromDevice = true)))

        // 4. "Add part" (200 of 500) updates progress and marks transaction so it does NOT re-nag
        val afterPart = repository.applyIncomeToSavingsPlan(salaryTxId, goalId, 200.0, "Part of salary")
        assertNotNull(afterPart)
        assertEquals(700.0, afterPart!!.currentSavedAmount, 0.001)
        val updatedSalaryTx = database.transactionDao().getAllTransactionsSnapshot().first { it.id == salaryTxId }
        assertEquals(TransactionEntity.SAVINGS_PROMPT_ADDED, updatedSalaryTx.savingsPromptStatus)
        assertFalse(
            "Already-added income must not re-nag",
            SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(updatedSalaryTx, allTxs, emptySet(), afterPart, mainSim)
        )

        // 5. "Add all" (1000 ETB) updates progress and marks transaction
        val bonusTxId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Bonus",
                amount = 1_000.0,
                type = TransactionType.INCOME,
                categoryId = incomeCatId,
                dateEpochMillis = now + 20_000L,
                paymentMethod = "Awash",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val afterAll = repository.applyIncomeToSavingsPlan(bonusTxId, goalId, 1_000.0, "Bonus")
        assertEquals(1_700.0, afterAll!!.currentSavedAmount, 0.001)

        // 6. "Not now" remembers dismissal and never re-nags without modifying goal savings
        val giftTxId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Gift",
                amount = 250.0,
                type = TransactionType.INCOME,
                categoryId = incomeCatId,
                dateEpochMillis = now + 25_000L,
                paymentMethod = "Telebirr",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        repository.dismissIncomeSavingsPrompt(giftTxId)
        val dismissedGiftTx = database.transactionDao().getAllTransactionsSnapshot().first { it.id == giftTxId }
        assertEquals(TransactionEntity.SAVINGS_PROMPT_DISMISSED, dismissedGiftTx.savingsPromptStatus)
        assertFalse(
            "Dismissed income ('Not now') must never re-nag",
            SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(dismissedGiftTx, allTxs, emptySet(), afterAll, mainSim)
        )
        assertEquals(
            "Dismissing must not alter saved amount",
            1_700.0,
            database.savingsGoalDao().getGoalsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).first { it.id == goalId }.currentSavedAmount,
            0.001
        )
    }

    @Test
    fun savingModeV115_dailySpendingLimit_calculation_nearOverWarnings_andManualOverride() = runBlocking {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 5, 15)
        val todayMillis = today.atStartOfDay(zone).plusHours(10).toInstant().toEpochMilli()

        val goal = SavingsGoalEntity(
            id = 1L,
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            name = "Laptop",
            targetAmount = 4_000.0,
            startingAmount = 1_000.0,
            currentSavedAmount = 1_000.0,
            targetDateEpochMillis = today.plusDays(10).atStartOfDay(zone).toInstant().toEpochMilli(),
            createdAt = today.minusDays(5).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        // Raw balance 6,000 -> reserved 1,000 -> spendable 5,000; goal remaining 3,000 over 10 days -> budget after goal = 2,000 / 10 = 200/day
        val balances = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.CBE,
                balance = 6_000.0,
                dateEpochMillis = todayMillis
            )
        )

        // 7 prior days routine ~200/day, today spent 50 (SAFE)
        val baseTxs = (1..7).map { daysAgo ->
            TransactionWithCategory(
                TransactionEntity(
                    id = daysAgo.toLong(),
                    title = "Food",
                    amount = 200.0,
                    type = TransactionType.EXPENSE,
                    categoryId = 1L,
                    dateEpochMillis = today.minusDays(daysAgo.toLong()).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
                ),
                null
            )
        }
        val safeTxs = baseTxs + TransactionWithCategory(
            TransactionEntity(
                id = 100L,
                title = "Coffee",
                amount = 50.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = todayMillis
            ),
            null
        )

        val safeSummary = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = safeTxs,
            simBalances = balances,
            activeGoal = goal,
            referenceDate = today,
            zoneId = zone
        )
        assertTrue(safeSummary.hasValidLimit)
        assertFalse(safeSummary.isManualOverride)
        assertEquals(200.0, safeSummary.dailyLimit, 0.01)
        assertEquals(50.0, safeSummary.spentToday, 0.01)
        assertEquals(150.0, safeSummary.remainingToday, 0.01)
        assertEquals(DailyLimitStatus.SAFE, safeSummary.status)

        // Near limit: spent 170 of 200 (85% >= 80%) -> NEAR_LIMIT with 30 remaining
        val nearTxs = baseTxs + TransactionWithCategory(
            TransactionEntity(
                id = 101L,
                title = "Lunch",
                amount = 170.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = todayMillis
            ),
            null
        )
        val nearSummary = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = nearTxs,
            simBalances = balances,
            activeGoal = goal,
            referenceDate = today,
            zoneId = zone
        )
        assertEquals(DailyLimitStatus.NEAR_LIMIT, nearSummary.status)
        assertEquals(30.0, nearSummary.remainingToday, 0.01)

        // Over limit: spent 240 of 200 -> OVER_LIMIT by 40
        val overTxs = baseTxs + TransactionWithCategory(
            TransactionEntity(
                id = 102L,
                title = "Shopping",
                amount = 240.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = todayMillis
            ),
            null
        )
        val overSummary = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = overTxs,
            simBalances = balances,
            activeGoal = goal,
            referenceDate = today,
            zoneId = zone
        )
        assertEquals(DailyLimitStatus.OVER_LIMIT, overSummary.status)
        assertEquals(40.0, overSummary.overByToday, 0.01)
        assertEquals(0.0, overSummary.remainingToday, 0.01)

        // Manual override persisted via repository & reset back to auto
        val persistedGoalId = repository.createSavingsGoal(
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            name = "Manual Limit Goal",
            targetAmount = 4_000.0,
            startingAmount = 1_000.0,
            targetDateEpochMillis = today.plusDays(10).atStartOfDay(zone).toInstant().toEpochMilli(),
            frequency = SavingsGoalEntity.FREQUENCY_DAILY
        )
        repository.updateGoalManualDailyLimit(persistedGoalId, 350.0)
        val goalWithManual = database.savingsGoalDao().getGoalsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).first { it.id == persistedGoalId }
        assertEquals(350.0, goalWithManual.manualDailyLimit!!, 0.001)

        val manualSummary = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = overTxs,
            simBalances = balances,
            activeGoal = goalWithManual,
            referenceDate = today,
            zoneId = zone
        )
        assertTrue(manualSummary.isManualOverride)
        assertEquals(350.0, manualSummary.dailyLimit, 0.01)
        assertEquals(DailyLimitStatus.SAFE, manualSummary.status)
        assertEquals(110.0, manualSummary.remainingToday, 0.01)

        // Reset to automatic
        repository.updateGoalManualDailyLimit(persistedGoalId, null)
        val goalReset = database.savingsGoalDao().getGoalsForSimSnapshot(SimProfileEntity.MAIN_SIM_ID).first { it.id == persistedGoalId }
        assertNull(goalReset.manualDailyLimit)

        // Verify EN / AM / Wellega OM localization strings for new v1.1.5 saving mode features
        val en = V114Localization.get("en")
        val am = V114Localization.get("am")
        val om = V114Localization.get("om")
        listOf(en, am, om).forEach { s ->
            assertTrue(s.incomeSavingsPromptBody("500 ETB").contains("500 ETB"))
            assertTrue(s.dailyLimitStatement("200 ETB").contains("200 ETB"))
            assertTrue(s.addAllButton.isNotBlank() && s.addPartButton.isNotBlank() && s.notNowButton.isNotBlank())
            assertTrue(s.dailyLimitNearWarning("30 ETB").isNotBlank())
            assertTrue(s.dailyLimitOverWarning("40 ETB").isNotBlank())
            assertTrue(s.resetToAutoLimitButton.isNotBlank())
        }
        assertTrue(en.dailyLimitCardTitle != am.dailyLimitCardTitle && en.dailyLimitCardTitle != om.dailyLimitCardTitle)
    }

    // =========================================================================
    // 6. ROOM MIGRATION 11 -> 12 & VERSION BUMP
    // =========================================================================

    @Test
    fun migration11To12_preservesDataAndBackfillsExplicitBalance() {
        val dbName = "test_migration_11_12_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE sim_accounts (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                simProfileId INTEGER NOT NULL DEFAULT 1,
                                senderName TEXT NOT NULL,
                                balance REAL NOT NULL,
                                dateEpochMillis INTEGER NOT NULL,
                                snippetMasked TEXT NOT NULL DEFAULT '',
                                accountDigitsMasked TEXT NOT NULL DEFAULT '',
                                reason TEXT NOT NULL DEFAULT '',
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                title TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                categoryId INTEGER NOT NULL,
                                dateEpochMillis INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE savings_goals (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                targetAmount REAL NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO sim_accounts (id, simProfileId, senderName, balance, dateEpochMillis, updatedAt) VALUES (1, 1, 'AWASH', 102.19, 1735000000000, 1735000000000)")
                        db.execSQL("INSERT INTO transactions (id, title, amount, type, categoryId, dateEpochMillis) VALUES (1, 'Coffee', 45.0, 'EXPENSE', 1, 1735000000000)")
                        db.execSQL("INSERT INTO savings_goals (id, name, targetAmount) VALUES (1, 'Laptop', 5000.0)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            FinanceDatabase.MIGRATION_11_12.migrate(db)

            db.query("SELECT balance, explicitBalance, explicitBalanceDateMillis FROM sim_accounts WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(102.19, c.getDouble(0), 0.001)
                assertEquals(102.19, c.getDouble(1), 0.001)
                assertEquals(1735000000000L, c.getLong(2))
            }
            db.query("SELECT title, accountKey, savingsPromptStatus FROM transactions WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Coffee", c.getString(0))
                assertTrue(c.isNull(1))
                assertEquals("", c.getString(2))
            }
            db.query("SELECT name, manualDailyLimit FROM savings_goals WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Laptop", c.getString(0))
                assertTrue(c.isNull(1))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun darkAndLightTheme_persistsInPreferencesAndBackupJson() = runBlocking {
        val prefs = com.keneni.finance.data.preferences.UserPreferencesRepository(context)
        prefs.setDarkTheme(false)
        assertFalse(prefs.userPreferences.first().isDarkTheme)
        prefs.setDarkTheme(true)
        assertTrue(prefs.userPreferences.first().isDarkTheme)

        val encoded = com.keneni.finance.data.backup.BackupExportCodec.encodeJsonBackup(
            categories = emptyList(),
            transactions = emptyList(),
            settings = com.keneni.finance.data.backup.BackupSettingsSnapshot(
                smsDetectionEnabled = true,
                currencyCode = "ETB",
                isDarkTheme = false
            ),
            exportedAtEpochMillis = 1_735_000_000_000L
        )
        val decoded = com.keneni.finance.data.backup.BackupExportCodec.parseAndValidateJsonBackup(encoded).getOrThrow()
        assertFalse("Light theme must round-trip cleanly through backup JSON", decoded.settings.isDarkTheme)
    }

    @Test
    fun versionBump_is118AndCode19() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.2", BuildConfig.VERSION_NAME)
        assertEquals(23, BuildConfig.VERSION_CODE)
        assertEquals(23, FinanceApplication.CURRENT_APP_VERSION_CODE)
    }
}
