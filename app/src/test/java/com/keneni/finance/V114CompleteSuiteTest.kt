package com.keneni.finance

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.SavingsContributionEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SimDeviceSubscription
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.GoalPaceStatus
import com.keneni.finance.ui.util.SavingsAndRunwayCalculator
import com.keneni.finance.ui.util.V114Localization
import java.time.LocalDate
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

/**
 * Comprehensive v1.1.4 test suite covering:
 * 1. Awash Bank & Ethiopian bank sender variants, eBirr sub-institution, safe body fallback, OTP/promo rejection
 * 2. Rescan inbox import deduplication & honest per-provider counts
 * 3. Reason extraction (Telebirr -> CBE, person name-only without digits, "Not found" fallback)
 * 4. Friend SIM insert -> transaction -> remove lifecycle (no Main SIM contamination, removed flag, reinsertion merge)
 * 5. Delete SIM profile (Delete data vs Move data then delete + Undo) & Delete bank account card (+ Undo)
 * 6. Reason hint learning ("Only this one" vs "Always", safe retroactive updates preserving user-edited txs)
 * 7. Manual SMS import (parse preview, duplicate skip, new-bank gate, reason hint + Always rule)
 * 8. Savings goal progress & winsorised money runway (spike cap, zero-spend days, internal transfers, stale/cold-start)
 * 9. Destination result summary (accomplished vs partial, category deltas) & two-plan side-by-side comparison
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V114CompleteSuiteTest {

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

    // -------------------------------------------------------------------------
    // 1. Awash & Ethiopian Bank Sender Variants + Safe Body Fallback + OTP/Promo Rejection
    // -------------------------------------------------------------------------

    @Test
    fun awashAndEthiopianBankVariants_parseReliably_andRejectOtpPromo() {
        val awashBody = "Dear Customer, your Awash Bank account 01320****4589 has been debited with ETB 750.00 for transfer to Chaltu Bekele. Current balance is ETB 12,450.00. Ref AW20260401."
        val awashSenders = listOf("AwashBank", "AIB", "A.W.A.S.H.", "AwashBirrPro", "AwashB", "AwashInt")

        awashSenders.forEachIndexed { idx, sender ->
            val matched = ProviderRegistry.matchProvider(sender, awashBody)
            assertNotNull("Sender '$sender' must resolve in ProviderRegistry", matched)
            assertEquals("Sender '$sender' should map to Awash", SmsBankSender.AWASH, matched?.spec?.builtInSender)

            val parsed = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                rawSender = sender,
                body = awashBody,
                timestampMillis = 1_750_000_000_000L + idx * 60_000L,
                customAccounts = emptyList()
            )
            val parsedBal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                rawSender = sender,
                body = awashBody,
                timestampMillis = 1_750_000_000_000L + idx * 60_000L,
                customAccounts = emptyList()
            )
            assertNotNull("Movement must parse for sender '$sender'", parsed)
            assertEquals(750.0, parsed!!.amount, 0.01)
            assertEquals(12450.0, parsedBal?.balance ?: -1.0, 0.01)
            assertFalse("Debited should be outgoing", parsed.isIncoming)
        }

        // Country-code prefix normalization: +251889 -> CBE short code 889
        val cbeShortCodeMatch = ProviderRegistry.matchProvider("+251889", null)
        assertEquals(SmsBankSender.CBE, cbeShortCodeMatch?.spec?.builtInSender)

        // Safe body fallback when sender is an unfamiliar short code but body clearly names Awash Bank + financial anchors
        val fallbackParsed = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "88911",
            body = "Awash Bank alert: your account ****4589 is credited with ETB 3,000.00. Available balance is ETB 15,450.00. Ref FT998877.",
            timestampMillis = 1_750_001_000_000L,
            customAccounts = emptyList()
        )
        assertNotNull("Safe body fallback should parse Awash credit alert", fallbackParsed)
        assertEquals(SmsBankSender.AWASH, fallbackParsed!!.sender)
        assertTrue(fallbackParsed.isIncoming)
        assertEquals(3000.0, fallbackParsed.amount, 0.01)

        // eBirr shared platform sub-institution disambiguation (Cooperative Bank of Oromia)
        val ebirrBody = "Cooperative Bank of Oromia eBirr: You paid ETB 220.00 to Abebe. Your current balance is ETB 1,800.00. Ref EB12345."
        val ebirrMatch = ProviderRegistry.matchProvider("eBirr", ebirrBody)
        assertNotNull("eBirr sub-institution must resolve", ebirrMatch)
        assertTrue(
            "Should resolve Cooperative Bank of Oromia or eBirr",
            ebirrMatch!!.spec.shortLabel.contains("Coop", ignoreCase = true) ||
                ebirrMatch.spec.shortLabel.contains("eBirr", ignoreCase = true)
        )

        // Hard rejection: OTP and promo messages must NEVER parse as movements
        val otp = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "AwashBank",
            body = "Your AwashBirr OTP verification code is 491820. Do not share this code with anyone.",
            timestampMillis = 1_750_002_000_000L,
            customAccounts = emptyList()
        )
        assertNull("OTP must be rejected", otp)

        val promo = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "AwashBank",
            body = "Win 100,000 Birr jackpot! Dial *901# to enter the Awash seasonal prize draw today.",
            timestampMillis = 1_750_003_000_000L,
            customAccounts = emptyList()
        )
        assertNull("Promotional lottery SMS must be rejected", promo)
    }

    // -------------------------------------------------------------------------
    // 2. Rescan Inbox Deduplication & Honest Per-Provider Counts
    // -------------------------------------------------------------------------

    @Test
    fun rescanInbox_importsCleanly_deduplicatesOnRescan_andReportsHonestCounts() = runBlocking {
        repository.ensureMainSimProfile()
        repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1111")
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )

        val t0 = 1_750_100_000_000L
        val messages = listOf(
            RawSmsMessage(
                address = "AwashBank",
                body = "Your account 0132****4589 has been debited with ETB 500.00 for Coffee. Current balance is ETB 9,500.00. Ref AW1001.",
                dateEpochMillis = t0,
                subscriptionId = 10,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "CBE",
                body = "Dear Customer, your Account 1000****7788 has been Credited with ETB 4,000.00. Your Current Balance is ETB 14,000.00. Ref FT1002.",
                dateEpochMillis = t0 + 60_000L,
                subscriptionId = 10,
                simSlotIndex = 0
            ),
            RawSmsMessage(
                address = "127",
                body = "You have transferred ETB 150.00 to Hanna Tesfaye (251911223344). Your current Telebirr balance is ETB 850.00. Transaction number TB1003.",
                dateEpochMillis = t0 + 120_000L,
                subscriptionId = 10,
                simSlotIndex = 0
            )
        )

        val firstScan = repository.scanAndImportInbox(messages, isUserTriggered = true)
        assertEquals(3, firstScan.importedCount)
        assertTrue("Found counts should report Awash", firstScan.foundCountsByProvider.keys.any { it.contains("Awash", ignoreCase = true) })
        assertTrue("Found counts should report CBE", firstScan.foundCountsByProvider.keys.any { it.contains("CBE", ignoreCase = true) })
        assertTrue("Found counts should report Telebirr", firstScan.foundCountsByProvider.keys.any { it.contains("Telebirr", ignoreCase = true) })

        val txCountAfterFirst = database.transactionDao().getAllTransactionsForBackupSnapshot().size
        assertEquals(3, txCountAfterFirst)

        // Second rescan with exact same messages must import 0 duplicates while still reporting honest found counts
        val secondScan = repository.scanAndImportInbox(messages, isUserTriggered = true)
        assertEquals("Rescan must skip all duplicates", 0, secondScan.importedCount)
        assertEquals(3, secondScan.foundCountsByProvider.values.sum())
        assertEquals(3, database.transactionDao().getAllTransactionsForBackupSnapshot().size)
    }

    // -------------------------------------------------------------------------
    // 3. Reason Extraction (Telebirr -> CBE, Person Name-Only, "Not found")
    // -------------------------------------------------------------------------

    @Test
    fun reasonExtraction_identifiesBankTransfer_personNameOnly_andNotFound() {
        // Telebirr transfer to CBE bank
        val telebirrToCbe = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "127",
            body = "You have transferred ETB 1,500.00 to Commercial Bank of Ethiopia account 100023456789. Your current Telebirr balance is ETB 3,200.00. Transaction number TB2001.",
            timestampMillis = 1_750_200_000_000L,
            customAccounts = emptyList()
        )
        assertNotNull(telebirrToCbe)
        assertEquals("CBE", telebirrToCbe!!.counterpartyBank)
        assertFalse("Reason must not expose raw account digits", telebirrToCbe.reason.contains("100023456789"))

        // Person name only without action prefix or phone digits
        val personTransfer = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "127",
            body = "You have transferred ETB 250.00 to Abebe Bikila (251911223344). Your current Telebirr balance is ETB 2,950.00. Transaction number TB2002.",
            timestampMillis = 1_750_201_000_000L,
            customAccounts = emptyList()
        )
        assertNotNull(personTransfer)
        val personDisplay = ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits(personTransfer!!.reason, TransactionType.EXPENSE)
        assertEquals("Abebe", personDisplay)
        assertEquals("Abebe Bikila", ReasonCategoryClassifier.extractPartyAndAccount(personTransfer.reason, TransactionType.EXPENSE).personName)
        assertFalse("Reason must never include phone digits", personTransfer.reason.any { it.isDigit() })

        // No clear reason -> blank / Not found
        val unclear = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = "CBE",
            body = "Dear Customer, your Account 1000****7788 has been debited with ETB 400.00. Your Current Balance is ETB 13,600.00. Ref FT2003.",
            timestampMillis = 1_750_202_000_000L,
            customAccounts = emptyList()
        )
        assertNotNull(unclear)
        val classified = ReasonCategoryClassifier.classify(reason = unclear!!.reason, type = TransactionType.EXPENSE, source = TransactionSource.SMS)
        assertTrue(
            "Unclear SMS without reason should fall back to Not found",
            unclear.reason.isBlank() || classified.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)
        )
    }

    // -------------------------------------------------------------------------
    // 4. Friend SIM Insert -> Transaction -> Remove Lifecycle & Reinsertion Merge
    // -------------------------------------------------------------------------

    @Test
    fun friendSimLifecycle_isolatesFromMainSim_marksRemoved_andOffersReinsertionMerge() = runBlocking {
        repository.ensureMainSimProfile()
        // Initial single Main SIM (slot 0, subId 10)
        repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1010")
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )

        // Friend inserts SIM 2 (slot 1, subId 20)
        val afterInsert = repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1010"),
                SimDeviceSubscription(subscriptionId = 20, slotIndex = 1, carrierName = "Safaricom", displayName = "Safaricom", maskedNumber = null)
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )
        val friendProfile = afterInsert.firstOrNull { it.subscriptionId == 20 }
        assertNotNull("Friend SIM profile should be created", friendProfile)
        assertFalse(friendProfile!!.isRemovedFromDevice)

        // Friend receives a CBE SMS on slot 1 / subId 20
        val friendSms = RawSmsMessage(
            address = "CBE",
            body = "Dear Customer, your Account 1000****9999 has been Credited with ETB 2,500.00. Your Current Balance is ETB 2,500.00. Ref FT9001.",
            dateEpochMillis = 1_750_300_000_000L,
            subscriptionId = 20,
            simSlotIndex = 1
        )
        repository.scanAndImportInbox(listOf(friendSms), isUserTriggered = false)

        val allTxs = database.transactionDao().getAllTransactionsForBackupSnapshot()
        assertEquals(1, allTxs.size)
        assertEquals("Friend SMS must belong to Friend SIM", friendProfile.id, allTxs.first().simProfileId)
        assertTrue("Main SIM must have zero friend transactions", allTxs.none { it.simProfileId == SimProfileEntity.MAIN_SIM_ID })

        // Friend removes their SIM (only Main SIM active now)
        val afterRemove = repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1010")
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )
        val removedFriend = afterRemove.first { it.id == friendProfile.id }
        assertTrue("Removed friend SIM must be marked isRemovedFromDevice", removedFriend.isRemovedFromDevice)

        // Slot-less ambiguous SMS arrives later -> MUST NOT leak into Main SIM when multiple SIMs exist
        val ambiguousSms = RawSmsMessage(
            address = "AwashBank",
            body = "Your account 0132****8888 has been debited with ETB 300.00. Current balance is ETB 1,200.00. Ref AW9002.",
            dateEpochMillis = 1_750_305_000_000L,
            subscriptionId = null,
            simSlotIndex = null
        )
        repository.scanAndImportInbox(listOf(ambiguousSms), isUserTriggered = false)
        val mainTxs = database.transactionDao().getAllTransactionsForBackupSnapshot()
            .filter { it.simProfileId == SimProfileEntity.MAIN_SIM_ID }
        assertTrue("Ambiguous slot-less SMS must not contaminate Main SIM", mainTxs.isEmpty())

        // Friend reinserts SIM with a new Android subId (21) and same carrier (number hidden) -> merge prompt offered
        repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1010"),
                SimDeviceSubscription(subscriptionId = 21, slotIndex = 1, carrierName = "Safaricom", displayName = "Safaricom", maskedNumber = null)
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )
        val mergePrompt = repository.pendingSimReinsertionMerge.first()
        assertNotNull("Reinserted removed SIM with matching carrier should offer merge prompt", mergePrompt)
        assertEquals(friendProfile.id, mergePrompt!!.oldProfile.id)
    }

    // -------------------------------------------------------------------------
    // 5. Delete SIM Profile (+ Undo) & Delete Bank Account Card (+ Undo)
    // -------------------------------------------------------------------------

    @Test
    fun deleteSimProfile_andDeleteAccountCard_supportDeleteMoveAndUndo() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        val sim2Profiles = repository.syncDeviceSubscriptions(
            activeSubs = listOf(
                SimDeviceSubscription(subscriptionId = 10, slotIndex = 0, carrierName = "Ethio Telecom", displayName = "Ethio Telecom", maskedNumber = "•••• 1111"),
                SimDeviceSubscription(subscriptionId = 20, slotIndex = 1, carrierName = "Safaricom", displayName = "Safaricom", maskedNumber = "•••• 2222")
            ),
            defaultSmsSubId = 10,
            hasPhoneStatePermission = true
        )
        val sim2Id = sim2Profiles.first { it.subscriptionId == 20 }.id

        // Import one CBE tx on SIM 2 and one Awash tx on Main SIM
        repository.scanAndImportInbox(
            listOf(
                RawSmsMessage(
                    address = "CBE",
                    body = "Your Account 1000****2222 has been Credited with ETB 5,000.00. Your Current Balance is ETB 5,000.00. Ref FT3001.",
                    dateEpochMillis = 1_750_400_000_000L,
                    subscriptionId = 20,
                    simSlotIndex = 1
                ),
                RawSmsMessage(
                    address = "AwashBank",
                    body = "Your account 0132****1111 has been debited with ETB 200.00 for Coffee. Current balance is ETB 4,800.00. Ref AW3002.",
                    dateEpochMillis = 1_750_401_000_000L,
                    subscriptionId = 10,
                    simSlotIndex = 0
                )
            ),
            isUserTriggered = true
        )

        // (A) Delete SIM 2 and its data, then Undo
        val delRes = repository.deleteSimProfileAndData(sim2Id)
        assertTrue(delRes.isSuccess)
        assertNull(database.simProfileDao().getAllSimProfilesSnapshot().firstOrNull { it.id == sim2Id })
        assertTrue(database.transactionDao().getAllTransactionsForBackupSnapshot().none { it.simProfileId == sim2Id })

        val undoSimRes = repository.restoreDeletedSim(delRes.getOrThrow())
        assertTrue(undoSimRes.isSuccess)
        assertNotNull(database.simProfileDao().getAllSimProfilesSnapshot().firstOrNull { it.id == sim2Id })
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().count { it.simProfileId == sim2Id })

        // (B) Move SIM 2 data to Main SIM then delete SIM 2
        val moveDelRes = repository.moveSimDataAndDelete(sourceSimProfileId = sim2Id, targetSimProfileId = SimProfileEntity.MAIN_SIM_ID)
        assertTrue(moveDelRes.isSuccess)
        assertNull(database.simProfileDao().getAllSimProfilesSnapshot().firstOrNull { it.id == sim2Id })
        assertEquals(2, database.transactionDao().getAllTransactionsForBackupSnapshot().count { it.simProfileId == SimProfileEntity.MAIN_SIM_ID })

        // (C) Delete Awash account card WITH transactions, then Undo
        val accDelRes = repository.deleteSimAccountCard(
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            accountKey = SmsBankSender.AWASH.name,
            displayName = SmsBankSender.AWASH.displayName,
            deleteTransactions = true
        )
        assertTrue(accDelRes.isSuccess)
        assertNull(database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name))
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().size)

        val accUndoRes = repository.restoreDeletedAccount(accDelRes.getOrThrow())
        assertTrue(accUndoRes.isSuccess)
        assertNotNull(database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name))
        assertEquals(2, database.transactionDao().getAllTransactionsForBackupSnapshot().size)

        // (D) Delete Awash account card ONLY (keep transactions)
        val cardOnlyRes = repository.deleteSimAccountCard(
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            accountKey = SmsBankSender.AWASH.name,
            displayName = SmsBankSender.AWASH.displayName,
            deleteTransactions = false
        )
        assertTrue(cardOnlyRes.isSuccess)
        assertNull(database.simAccountDao().getAccount(SimProfileEntity.MAIN_SIM_ID, SmsBankSender.AWASH.name))
        assertEquals("Transactions must remain when removing card only", 2, database.transactionDao().getAllTransactionsForBackupSnapshot().size)
    }

    // -------------------------------------------------------------------------
    // 6. Reason Hint Learning ("Only this one" vs "Always", Never Overwrite User Edits)
    // -------------------------------------------------------------------------

    @Test
    fun reasonHintLearning_updatesOnlyThisOneOrAlways_andNeverOverwritesUserEdited() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()
        val notFoundCat = database.categoryDao().getAllCategoriesSnapshot()
            .first { it.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) && it.type == TransactionType.EXPENSE }

        // Insert 3 similar transactions: target, past auto tx, past user-edited tx
        val tx1Id = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = notFoundCat.name,
                amount = 120.0,
                type = TransactionType.EXPENSE,
                categoryId = notFoundCat.id,
                dateEpochMillis = 1_750_500_000_000L,
                note = "Tomoca Bole",
                paymentMethod = "Telebirr",
                source = TransactionSource.SMS,
                counterpartyAccountMasked = "•••• 5544",
                reasonSource = TransactionEntity.REASON_SOURCE_AUTO,
                reasonConfidence = TransactionEntity.REASON_CONFIDENCE_LOW,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val pastAutoId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = notFoundCat.name,
                amount = 125.0,
                type = TransactionType.EXPENSE,
                categoryId = notFoundCat.id,
                dateEpochMillis = 1_750_490_000_000L,
                note = "Tomoca Bole",
                paymentMethod = "Telebirr",
                source = TransactionSource.SMS,
                counterpartyAccountMasked = "•••• 5544",
                reasonSource = TransactionEntity.REASON_SOURCE_AUTO,
                reasonConfidence = TransactionEntity.REASON_CONFIDENCE_LOW,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )
        val pastUserEditedId = database.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Breakfast",
                amount = 130.0,
                type = TransactionType.EXPENSE,
                categoryId = notFoundCat.id,
                dateEpochMillis = 1_750_480_000_000L,
                note = "My special morning meal",
                paymentMethod = "Telebirr",
                source = TransactionSource.SMS,
                counterpartyAccountMasked = "•••• 5544",
                isCategoryPinned = true,
                isNoteUserEdited = true,
                reasonSource = TransactionEntity.REASON_SOURCE_USER_EDITED,
                reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )

        // Apply "Always" rule + update past matching list (including user-edited id to prove guard holds!)
        val updatedCount = repository.saveUserReasonHintAndPattern(
            transactionId = tx1Id,
            userReason = "Coffee",
            applyAlways = true,
            alsoUpdatePastIds = listOf(pastAutoId, pastUserEditedId)
        )
        assertEquals("Should update target + past auto tx only (NOT user-edited)", 2, updatedCount)

        val allAfter = database.transactionDao().getAllTransactionsForBackupSnapshot().associateBy { it.id }
        assertEquals("Coffee", allAfter[tx1Id]?.note)
        assertEquals(TransactionEntity.REASON_SOURCE_USER_EDITED, allAfter[tx1Id]?.reasonSource)
        assertEquals("Coffee", allAfter[pastAutoId]?.note)
        assertEquals(TransactionEntity.REASON_SOURCE_LEARNED, allAfter[pastAutoId]?.reasonSource)
        assertEquals("User-edited note must never be overwritten", "My special morning meal", allAfter[pastUserEditedId]?.note)

        val patterns = database.learnedReasonPatternDao().getAllPatternsSnapshot()
        assertEquals("Always rule should be persisted", 1, patterns.size)
        assertEquals("Coffee", patterns.first().targetReason)

        // Edit & delete learned pattern
        repository.updateLearnedPattern(patterns.first().copy(targetReason = "Cafe"))
        assertEquals("Cafe", database.learnedReasonPatternDao().getAllPatternsSnapshot().first().targetReason)
        repository.deleteLearnedPattern(patterns.first().id)
        assertTrue(database.learnedReasonPatternDao().getAllPatternsSnapshot().isEmpty())
    }

    // -------------------------------------------------------------------------
    // 7. Manual SMS Import (Preview, Dedupe, New-Bank Gate, Reason Hint + Always Rule)
    // -------------------------------------------------------------------------

    @Test
    fun manualSmsImport_previews_gatesNewAccount_dedupes_andLearnsReasonHint() = runBlocking {
        repository.ensureMainSimProfile()
        repository.ensureDefaultCategories()

        val smsBody = "Dear Customer, your Awash Bank account 0132****7766 has been debited with ETB 350.00 to Kaldis Bole. Current balance is ETB 6,650.00. Ref AW7001."
        val ts = 1_750_600_000_000L

        // Preview before Awash exists on Main SIM -> isRecognized = true, isNewAccountOnSim = true
        val preview1 = repository.previewManualSmsImport(
            rawSender = "AwashBank",
            body = smsBody,
            timestampMillis = ts,
            chosenSimProfileId = SimProfileEntity.MAIN_SIM_ID
        )
        assertTrue(preview1.isRecognized)
        assertFalse(preview1.isDuplicate)
        assertTrue("First time seeing Awash on SIM should flag new account", preview1.isNewAccountOnSim)
        assertEquals(350.0, preview1.amount ?: -1.0, 0.01)
        assertEquals(6650.0, preview1.balance ?: -1.0, 0.01)

        // Commit WITHOUT confirming new account -> records candidate instead of silently adding account
        val deferredCommit = repository.commitManualSmsImport(
            preview = preview1,
            chosenSimProfileId = SimProfileEntity.MAIN_SIM_ID,
            confirmAddNewAccount = false
        )
        assertTrue(deferredCommit is FinanceRepository.ManualSmsCommitResult.Imported)
        assertEquals(0, (deferredCommit as FinanceRepository.ManualSmsCommitResult.Imported).txCount)
        assertNotNull("Unconfirmed new bank should create a pending candidate", deferredCommit.newCandidate)

        // Commit WITH confirming new account + reason hint + Always rule
        val confirmedCommit = repository.commitManualSmsImport(
            preview = preview1,
            chosenSimProfileId = SimProfileEntity.MAIN_SIM_ID,
            confirmAddNewAccount = true,
            userReasonHint = "Coffee",
            applyPatternAlways = true
        )
        assertTrue(confirmedCommit is FinanceRepository.ManualSmsCommitResult.Imported)
        assertEquals(1, (confirmedCommit as FinanceRepository.ManualSmsCommitResult.Imported).txCount)
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().size)
        assertEquals("Coffee", database.transactionDao().getAllTransactionsForBackupSnapshot().first().note)
        assertEquals(1, database.learnedReasonPatternDao().getAllPatternsSnapshot().size)

        // Preview same SMS again -> must detect duplicate and skip on commit
        val previewDup = repository.previewManualSmsImport(
            rawSender = "AwashBank",
            body = smsBody,
            timestampMillis = ts,
            chosenSimProfileId = SimProfileEntity.MAIN_SIM_ID
        )
        assertTrue("Duplicate SMS must be flagged in preview", previewDup.isDuplicate)
        val dupCommit = repository.commitManualSmsImport(
            preview = previewDup,
            chosenSimProfileId = SimProfileEntity.MAIN_SIM_ID,
            confirmAddNewAccount = true
        )
        assertTrue(dupCommit is FinanceRepository.ManualSmsCommitResult.DuplicateSkipped)
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().size)
    }

    // -------------------------------------------------------------------------
    // 8. Savings Goal Progress & Winsorised Money Runway Maths
    // -------------------------------------------------------------------------

    @Test
    fun moneyRunway_winsorisesSpikes_includesZeroDays_excludesInternalTransfers_andRespectsStaleAndColdStart() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 6, 30)
        val foodCat = CategoryEntity(id = 1, name = "Food", type = TransactionType.EXPENSE, colorHex = 0xFF000000L, iconKey = "food")
        val transferCat = CategoryEntity(id = 2, name = "Transfer", type = TransactionType.EXPENSE, colorHex = 0xFF000000L, iconKey = "transfer")

        val txs = mutableListOf<TransactionWithCategory>()
        var nextId = 1L

        // 15 spending days over the last 30 days at 200 ETB/day (plus 15 zero-spend calendar days -> base avg = 100 ETB/day)
        for (dayOffset in 1..15) {
            val epoch = today.minusDays((dayOffset * 2 - 1).toLong()).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            txs += TransactionWithCategory(
                transaction = TransactionEntity(
                    id = nextId++,
                    title = "Food",
                    amount = 200.0,
                    type = TransactionType.EXPENSE,
                    categoryId = foodCat.id,
                    dateEpochMillis = epoch,
                    paymentMethod = "Telebirr",
                    simProfileId = SimProfileEntity.MAIN_SIM_ID
                ),
                category = foodCat
            )
        }
        // Add ONE giant 12,000 ETB rent spike day -> must be winsorised (capped at 3x typical non-zero day = 600 ETB), NOT crashing runway to 1 day!
        val spikeEpoch = today.minusDays(4).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        txs += TransactionWithCategory(
            transaction = TransactionEntity(
                id = nextId++,
                title = "Rent",
                amount = 12_000.0,
                type = TransactionType.EXPENSE,
                categoryId = foodCat.id,
                dateEpochMillis = spikeEpoch,
                paymentMethod = "CBE",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            ),
            category = foodCat
        )
        // Add an own-account internal transfer (CBE -> Telebirr within 2 minutes) -> MUST be excluded from burn rate
        val transferEpoch = today.minusDays(2).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()
        txs += TransactionWithCategory(
            transaction = TransactionEntity(
                id = nextId++,
                title = "Telebirr",
                amount = 5_000.0,
                type = TransactionType.EXPENSE,
                categoryId = transferCat.id,
                dateEpochMillis = transferEpoch,
                paymentMethod = "CBE",
                counterpartyBank = "Telebirr",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            ),
            category = transferCat
        )
        txs += TransactionWithCategory(
            transaction = TransactionEntity(
                id = nextId++,
                title = "CBE",
                amount = 5_000.0,
                type = TransactionType.INCOME,
                categoryId = transferCat.id,
                dateEpochMillis = transferEpoch + 120_000L,
                paymentMethod = "Telebirr",
                counterpartyBank = "CBE",
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            ),
            category = transferCat
        )
        // Add an explicitly excluded one-off transaction -> MUST be ignored
        txs += TransactionWithCategory(
            transaction = TransactionEntity(
                id = nextId++,
                title = "Laptop",
                amount = 25_000.0,
                type = TransactionType.EXPENSE,
                categoryId = foodCat.id,
                dateEpochMillis = today.minusDays(6).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
                paymentMethod = "CBE",
                excludeFromRunway = true,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            ),
            category = foodCat
        )

        val freshBalances = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.CBE,
                balance = 4_000.0,
                dateEpochMillis = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
                snippet = "Balance 4000"
            ),
            DetectedAccountBalance(
                sender = SmsBankSender.TELEBIRR,
                balance = 1_000.0,
                dateEpochMillis = today.atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
                snippet = "Balance 1000"
            )
        )
        val activeGoal = SavingsGoalEntity(
            id = 1L,
            name = "Emergency",
            targetAmount = 5_000.0,
            startingAmount = 500.0,
            currentSavedAmount = 1_000.0,
            targetDateEpochMillis = today.plusDays(20).atStartOfDay(zone).toInstant().toEpochMilli(),
            createdAt = today.minusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()
        )

        // With reserveSavings = true: spendable = 5000 - 1000 = 4000
        // Winsorised total over 30d = 15 * 200 + 600 (capped spike) = 3600 -> avg = 120 ETB/day -> ~33 days!
        val runwayReserved = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = txs,
            simBalances = freshBalances,
            activeGoals = listOf(activeGoal),
            reserveSavingsInRunway = true,
            referenceDate = today,
            zoneId = zone
        )
        assertTrue(runwayReserved.hasEnoughData)
        assertTrue(runwayReserved.hasValidBalance)
        assertFalse(runwayReserved.isBalanceStale)
        assertEquals(4_000.0, runwayReserved.spendableBalance, 0.01)
        assertEquals(1, runwayReserved.spikeCappedDaysCount)
        assertTrue("Winsorised daily avg should be ~120 ETB/day, got ${runwayReserved.winsorisedDailyAvg30d}", runwayReserved.winsorisedDailyAvg30d in 115.0..125.0)
        assertTrue("Predicted days should be around 30-35 days, not crashed to 1 day", runwayReserved.predictedDaysPrimary in 30..36)
        assertTrue("Safe-to-spend today should be positive for fresh balance", runwayReserved.safeToSpendToday > 0.0)

        // Stale balance (>7 days old) -> safe-to-spend must NEVER be positive
        val staleBalances = freshBalances.map {
            it.copy(dateEpochMillis = today.minusDays(12).atStartOfDay(zone).toInstant().toEpochMilli())
        }
        val runwayStale = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = txs,
            simBalances = staleBalances,
            activeGoals = emptyList(),
            referenceDate = today,
            zoneId = zone
        )
        assertTrue(runwayStale.isBalanceStale)
        assertEquals("Safe-to-spend must be 0 when balance is stale", 0.0, runwayStale.safeToSpendToday, 0.001)

        // Cold start (only 2 days of history) -> calibrating (hasEnoughData = false)
        val coldStartTxs = txs.take(2).map {
            it.copy(transaction = it.transaction.copy(dateEpochMillis = today.minusDays(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()))
        }
        val runwayCold = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = coldStartTxs,
            simBalances = freshBalances,
            activeGoals = emptyList(),
            referenceDate = today,
            zoneId = zone
        )
        assertFalse("Cold start with <5 days must report calibrating", runwayCold.hasEnoughData)
    }

    // -------------------------------------------------------------------------
    // 9. Destination Result Summary, Category Deltas & Two-Plan Side-by-Side Comparison
    // -------------------------------------------------------------------------

    @Test
    fun savingsResultAndComparison_computesAccomplishedVsPartial_categoryDeltas_andNotification() = runBlocking {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 7, 1)
        val planStart = today.minusDays(30)
        val coffeeCat = CategoryEntity(id = 10, name = "Coffee", type = TransactionType.EXPENSE, colorHex = 0xFF000000L, iconKey = "coffee")
        val transportCat = CategoryEntity(id = 11, name = "Transport", type = TransactionType.EXPENSE, colorHex = 0xFF000000L, iconKey = "transport")

        val txs = mutableListOf<TransactionWithCategory>()
        var id = 1L
        // Pre-plan 30 days: Coffee = 100 ETB every day (3000 total), Transport = 50 ETB every day (1500 total)
        for (d in 1..30) {
            val epoch = planStart.minusDays(d.toLong()).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
            txs += TransactionWithCategory(
                TransactionEntity(id = id++, title = "Coffee", amount = 100.0, type = TransactionType.EXPENSE, categoryId = coffeeCat.id, dateEpochMillis = epoch),
                coffeeCat
            )
            txs += TransactionWithCategory(
                TransactionEntity(id = id++, title = "Transport", amount = 50.0, type = TransactionType.EXPENSE, categoryId = transportCat.id, dateEpochMillis = epoch),
                transportCat
            )
        }
        // During plan 30 days: Coffee reduced by 30% (70 ETB/day), Transport increased by 20% (60 ETB/day)
        for (d in 0 until 30) {
            val epoch = planStart.plusDays(d.toLong()).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
            txs += TransactionWithCategory(
                TransactionEntity(id = id++, title = "Coffee", amount = 70.0, type = TransactionType.EXPENSE, categoryId = coffeeCat.id, dateEpochMillis = epoch),
                coffeeCat
            )
            txs += TransactionWithCategory(
                TransactionEntity(id = id++, title = "Transport", amount = 60.0, type = TransactionType.EXPENSE, categoryId = transportCat.id, dateEpochMillis = epoch),
                transportCat
            )
        }

        val goalA = SavingsGoalEntity(
            id = 100L,
            name = "Phone Fund",
            targetAmount = 3_000.0,
            startingAmount = 0.0,
            currentSavedAmount = 3_000.0,
            targetDateEpochMillis = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            frequency = SavingsGoalEntity.FREQUENCY_WEEKLY,
            completedAt = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            createdAt = planStart.atStartOfDay(zone).toInstant().toEpochMilli()
        )
        val goalB = SavingsGoalEntity(
            id = 101L,
            name = "Trip Fund",
            targetAmount = 5_000.0,
            startingAmount = 500.0,
            currentSavedAmount = 2_500.0,
            targetDateEpochMillis = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            frequency = SavingsGoalEntity.FREQUENCY_WEEKLY,
            createdAt = planStart.atStartOfDay(zone).toInstant().toEpochMilli()
        )
        val contribs = listOf(
            SavingsContributionEntity(id = 1L, goalId = 100L, amount = 1_500.0, dateEpochMillis = planStart.plusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()),
            SavingsContributionEntity(id = 2L, goalId = 100L, amount = 1_500.0, dateEpochMillis = planStart.plusDays(25).atStartOfDay(zone).toInstant().toEpochMilli()),
            SavingsContributionEntity(id = 3L, goalId = 101L, amount = 2_000.0, dateEpochMillis = planStart.plusDays(15).atStartOfDay(zone).toInstant().toEpochMilli())
        )

        // Goal A accomplished + Coffee -30%, Transport +20%
        val resultA = SavingsAndRunwayCalculator.computeGoalResultSummary(goalA, contribs, txs, referenceDate = today, zoneId = zone)
        assertTrue(resultA.accomplished)
        assertEquals(100, resultA.percentReached)
        val coffeeDelta = resultA.categoryDeltas.firstOrNull { it.categoryName == "Coffee" }
        val transportDelta = resultA.categoryDeltas.firstOrNull { it.categoryName == "Transport" }
        assertNotNull(coffeeDelta)
        assertNotNull(transportDelta)
        assertEquals("Coffee should show -30% change", -30, coffeeDelta!!.deltaPercent)
        assertEquals("Transport should show +20% change", 20, transportDelta!!.deltaPercent)

        // Goal B partial (50%)
        val resultB = SavingsAndRunwayCalculator.computeGoalResultSummary(goalB, contribs, txs, referenceDate = today, zoneId = zone)
        assertFalse(resultB.accomplished)
        assertEquals(50, resultB.percentReached)
        assertTrue(resultB.biggestSpendingDays.isNotEmpty())

        // Side-by-side comparison
        val comparison = SavingsAndRunwayCalculator.compareTwoPlans(goalA, goalB, contribs, txs, referenceDate = today, zoneId = zone)
        assertEquals("Phone Fund", comparison.planA.goal.name)
        assertEquals("Trip Fund", comparison.planB.goal.name)
        assertEquals(100, comparison.planA.percentReached)
        assertEquals(50, comparison.planB.percentReached)
        assertTrue(comparison.sharedCategoryNames.contains("Coffee"))

        // Weekly frequency gentle pacing check: missing day 2 must NOT mark Needs Attention
        val freshWeeklyGoal = SavingsGoalEntity(
            id = 102L,
            name = "Weekly Plan",
            targetAmount = 2_000.0,
            startingAmount = 0.0,
            currentSavedAmount = 0.0,
            targetDateEpochMillis = today.plusDays(28).atStartOfDay(zone).toInstant().toEpochMilli(),
            frequency = SavingsGoalEntity.FREQUENCY_WEEKLY,
            createdAt = today.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        val weeklyProgress = SavingsAndRunwayCalculator.computeGoalProgress(freshWeeklyGoal, emptyList(), referenceDate = today, zoneId = zone)
        assertEquals("Weekly plan on day 2 must stay ON_TRACK", GoalPaceStatus.ON_TRACK, weeklyProgress.status)

        // Repository destination-day outcome recording creates notification once (idempotent)
        repository.ensureMainSimProfile()
        val persistedId = repository.createSavingsGoal(
            simProfileId = SimProfileEntity.MAIN_SIM_ID,
            name = "Holiday",
            targetAmount = 1_000.0,
            startingAmount = 200.0,
            targetDateEpochMillis = System.currentTimeMillis() - 10_000L,
            frequency = SavingsGoalEntity.FREQUENCY_DAILY
        )
        repository.addSavingsContribution(persistedId, 800.0, "Final deposit")
        val dueFirst = repository.checkAndRecordGoalOutcomes()
        assertEquals(1, dueFirst.size)
        val dueSecond = repository.checkAndRecordGoalOutcomes()
        assertTrue("Outcome notification must be recorded once", dueSecond.isEmpty())

        // Verify EN / AM / Wellega OM localization strings are non-blank and distinct
        val en = V114Localization.get("en")
        val am = V114Localization.get("am")
        val om = V114Localization.get("om")
        assertTrue(en.savingPlanTitle.isNotBlank() && am.savingPlanTitle.isNotBlank() && om.savingPlanTitle.isNotBlank())
        assertTrue(en.savingPlanTitle != am.savingPlanTitle && en.savingPlanTitle != om.savingPlanTitle)

        // Verify v1.1.7 / versionCode 18
        assertEquals("1.1.7", BuildConfig.VERSION_NAME)
        assertEquals(18, BuildConfig.VERSION_CODE)
    }
}
