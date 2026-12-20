package com.keneni.finance

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsPermissionHelper
import com.keneni.finance.sms.SmsTransactionReceiver
import com.keneni.finance.sms.SmsTransactionReceiver.Companion.LiveSmsClassification
import com.keneni.finance.sms.SmsTransactionReceiver.Companion.SmsPart
import com.keneni.finance.sms.VerifyDeliveryChannel
import com.keneni.finance.sms.VerifyReasonNotificationHelper
import com.keneni.finance.sms.VerifyReasonPopupActivity
import com.keneni.finance.sms.VerifyReasonTriggerEvaluator
import com.keneni.finance.ui.util.V117Localization
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Comprehensive verification suite for PocketNest v1.2.0 Immediate Popup Fix:
 * 1. Multipart SMS joining in deterministic order.
 * 2. Live SMS classification (bank in, bank out, Telebirr, unknown bank-like sender,
 *    OTP/promo/personal/failure rejected, balance-only).
 * 3. Immediate popup trigger for EVERY transaction incl. confident reasons & duplicate-unverified.
 * 4. Delivery cascade matrix across all permission combinations (overlay / full-screen / heads-up / none).
 * 5. Single-transaction popup dedupe guard & App Lock redaction.
 * 6. Permission-state logic (`resolveCanUseFullScreenIntent` for API < 34 vs API 34+).
 * 7. Test popup mode does not create/modify Room finance transactions.
 * 8. Notification targets VerifyReasonPopupActivity & attaches fullScreenIntent when usable.
 * 9. v1.2.0 defaults, one-time migration from legacy UNSURE_ONLY/overlay=false, diagnostics,
 *    version 1.2.0 / versionCode 21, and EN/AM/OM strings.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V120ImmediatePopupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: FinanceDatabase
    private lateinit var repo: FinanceRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        VerifyReasonTriggerEvaluator.resetDedupeCacheForTesting()
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FinanceRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
        VerifyReasonTriggerEvaluator.resetDedupeCacheForTesting()
    }

    @Test
    fun assembleMultipartSms_ordersByIccIndexOrPreservesDeliveryOrder() {
        val outOfOrder = listOf(
            SmsPart(body = "Ref FT9911.", timestampMillis = 2000L, indexOnIcc = 2),
            SmsPart(body = "Dear Customer, ", timestampMillis = 1000L, indexOnIcc = 0),
            SmsPart(body = "credited with ETB 1,250.00. ", timestampMillis = 1500L, indexOnIcc = 1)
        )
        val (joined, ts) = SmsTransactionReceiver.assembleMultipartSms(outOfOrder, fallbackTimestampMillis = 999L)
        assertEquals("Dear Customer, credited with ETB 1,250.00. Ref FT9911.", joined)
        assertEquals(1000L, ts)

        val noIndices = listOf(
            SmsPart(body = "You have received ETB 500.00 ", timestampMillis = 5000L, indexOnIcc = -1),
            SmsPart(body = "from Abebe. Your balance is ETB 1,500.00.", timestampMillis = 5000L, indexOnIcc = -1)
        )
        val (joined2, ts2) = SmsTransactionReceiver.assembleMultipartSms(noIndices, fallbackTimestampMillis = 999L)
        assertEquals("You have received ETB 500.00 from Abebe. Your balance is ETB 1,500.00.", joined2)
        assertEquals(5000L, ts2)
    }

    @Test
    fun classifyLiveSms_coversKnownBanksTelebirrGenericAndExclusions() {
        val now = 1_740_000_000_000L

        // Known bank incoming (CBE)
        val cbeIn = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "CBE",
            body = "Dear Keneni, your Account 1000****1234 has been credited with ETB 2,500.00 on 14/12/2026. Your Current Balance is ETB 8,900.00. Ref FT2634801",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.KNOWN_BANK_TX, cbeIn.classification)
        val cbeMov = cbeIn.movement
        assertNotNull(cbeMov)
        assertTrue(cbeMov!!.isIncoming)
        assertEquals(2500.0, cbeMov.amount, 0.01)

        // Known bank outgoing (Awash)
        val awashOut = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "AwashBank",
            body = "Your account 0132****4455 has been debited with ETB 420.00. Your available balance is ETB 3,180.00. Ref AW123456",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.KNOWN_BANK_TX, awashOut.classification)
        val awashMov = awashOut.movement
        assertNotNull(awashMov)
        assertFalse(awashMov!!.isIncoming)
        assertEquals(420.0, awashMov.amount, 0.01)

        // Telebirr payment
        val telebirr = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "127",
            body = "Dear Keneni, you have transferred ETB 150.00 to Haftu Areya (2519****7002) on 14/12/2026 10:15:00. Your current telebirr balance is ETB 950.00. Transaction number is CKL998877.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.KNOWN_BANK_TX, telebirr.classification)
        val teleMov = telebirr.movement
        assertNotNull(teleMov)
        assertFalse(teleMov!!.isIncoming)
        assertEquals(150.0, teleMov.amount, 0.01)

        // Registry-known bank (ZemenBank) -> KNOWN_BANK_TX
        val zemen = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "ZemenBank",
            body = "Dear Customer, your account A/C 102***889 has been debited with ETB 600.00. Current Balance: ETB 4,400.00. Ref ZM778899.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.KNOWN_BANK_TX, zemen.classification)
        assertNotNull(zemen.movement)

        // Truly unknown/new bank-like sender -> GENERIC_BANK_TX
        val generic = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "NewMicroBank",
            body = "Dear Customer, your account A/C 102***889 has been debited with ETB 600.00. Current Balance: ETB 4,400.00. Ref NM778899.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.GENERIC_BANK_TX, generic.classification)
        val genMov = generic.movement
        assertNotNull(genMov)
        assertFalse(genMov!!.isIncoming)
        assertEquals(600.0, genMov.amount, 0.01)
        assertEquals(4400.0, genMov.reportedBalance ?: 0.0, 0.01)

        // OTP rejected
        val otp = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "CBE",
            body = "Your OTP verification code is 482910. Do not share this code with anyone.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.OTP_OR_PROMO, otp.classification)
        assertNull(otp.movement)

        // Promo rejected
        val promo = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "AwashBank",
            body = "Congratulations! Win up to ETB 50,000 in our special offer promotion. Apply now for instant loan!",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.OTP_OR_PROMO, promo.classification)
        assertNull(promo.movement)

        // Personal chat rejected
        val personal = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "+251911223344",
            body = "Hey, can you send me 500 birr? Call me when free.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.PERSONAL_OR_NON_TX, personal.classification)
        assertNull(personal.movement)

        // Failure/reversal rejected
        val failed = SmsTransactionReceiver.classifyLiveSms(
            rawSender = "ZemenBank",
            body = "Your transfer of ETB 750.00 has failed and was reversed. Ref ZM112233.",
            timestampMillis = now
        )
        assertEquals(LiveSmsClassification.FAILURE_OR_REVERSAL, failed.classification)
        assertNull(failed.movement)
    }

    @Test
    fun deliveryCascade_coversAllPermissionCombinationsAndDuplicateUnverifiedAndDedupe() {
        val mainSim = SimProfileEntity(id = 1L, name = "Main SIM", isDefault = true, isHidden = false)
        val hiddenSim = SimProfileEntity(id = 2L, name = "Hidden Friend", isDefault = false, isHidden = true)
        val confidentMovement = ParsedSmsMovement(
            sender = SmsBankSender.TELEBIRR,
            rawSender = "127",
            amount = 150.0,
            isIncoming = false,
            dateEpochMillis = 1_740_000_000_000L,
            referenceId = "TX123",
            dedupeKey = "TELEBIRR|TX123",
            reason = "Internet",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH
        )

        // 1. Confident reason STILL triggers in EVERY_TRANSACTION mode
        val allGranted = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = true,
            hasNotificationPermission = true
        )
        assertTrue(allGranted.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.OVERLAY, allGranted.deliveryChannel)
        assertTrue(allGranted.shouldLaunchOverlayActivity)
        assertTrue(allGranted.shouldPostHeadsUpNotification)
        assertTrue(allGranted.shouldAttachFullScreenIntent)

        // 2. Overlay only (no notification permission)
        val overlayOnly = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = false,
            hasNotificationPermission = false
        )
        assertTrue(overlayOnly.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.OVERLAY, overlayOnly.deliveryChannel)
        assertTrue(overlayOnly.shouldLaunchOverlayActivity)
        assertFalse(overlayOnly.shouldPostHeadsUpNotification)
        assertFalse(overlayOnly.shouldAttachFullScreenIntent)

        // 3. No overlay + full-screen + notifications
        val fullScreenFallback = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = false,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = true,
            hasNotificationPermission = true
        )
        assertTrue(fullScreenFallback.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.FULL_SCREEN_NOTIFICATION, fullScreenFallback.deliveryChannel)
        assertFalse(fullScreenFallback.shouldLaunchOverlayActivity)
        assertTrue(fullScreenFallback.shouldPostHeadsUpNotification)
        assertTrue(fullScreenFallback.shouldAttachFullScreenIntent)

        // 4. No overlay + no full-screen + notifications -> heads-up fallback
        val headsUpFallback = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = false,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = false,
            hasNotificationPermission = true
        )
        assertTrue(headsUpFallback.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.HEADS_UP_NOTIFICATION, headsUpFallback.deliveryChannel)
        assertFalse(headsUpFallback.shouldLaunchOverlayActivity)
        assertTrue(headsUpFallback.shouldPostHeadsUpNotification)
        assertFalse(headsUpFallback.shouldAttachFullScreenIntent)

        // 5. No permissions at all -> NONE with clear diagnostic
        val noPerms = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = false,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = false,
            hasNotificationPermission = false
        )
        assertFalse(noPerms.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.NONE, noPerms.deliveryChannel)
        assertTrue(noPerms.diagnosticReason.contains("Permission", ignoreCase = true))

        // 6. Duplicate SMS that is STILL unverified -> triggers once
        val dupUnverified = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 0,
            movement = confidentMovement,
            simProfile = mainSim,
            isDuplicateUnverified = true
        )
        assertTrue(dupUnverified.shouldTrigger)

        // 7. Duplicate SMS already verified -> skipped
        val dupVerified = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 0,
            movement = confidentMovement,
            simProfile = mainSim,
            isDuplicateUnverified = false
        )
        assertFalse(dupVerified.shouldTrigger)
        assertTrue(dupVerified.diagnosticReason.contains("Duplicate", ignoreCase = true))

        // 8. Hidden friend SIM -> suppressed with diagnostic reason
        val hiddenDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = hiddenSim
        )
        assertFalse(hiddenDecision.shouldTrigger)
        assertTrue(hiddenDecision.diagnosticReason.contains("hidden", ignoreCase = true))

        // 9. App Lock enabled & locked -> redacted details
        val lockedDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            securityMethod = SecurityMethod.PIN,
            isAppInForegroundUnlocked = false
        )
        assertTrue(lockedDecision.shouldTrigger)
        assertTrue(lockedDecision.redactDetails)

        // 10. Dedupe guard prevents double popup for the same transaction ID
        assertTrue(VerifyReasonTriggerEvaluator.markPoppedForTransaction(77L))
        assertTrue(VerifyReasonTriggerEvaluator.hasPoppedForTransaction(77L))
        assertFalse(VerifyReasonTriggerEvaluator.markPoppedForTransaction(77L))
        val dedupedDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = confidentMovement,
            simProfile = mainSim,
            hasAlreadyPoppedForTx = true
        )
        assertFalse(dedupedDecision.shouldTrigger)
    }

    @Test
    fun fullScreenIntentPermissionLogic_handlesPre34And34Plus() {
        assertTrue(SmsPermissionHelper.resolveCanUseFullScreenIntent(Build.VERSION_CODES.TIRAMISU) { false })
        assertTrue(SmsPermissionHelper.resolveCanUseFullScreenIntent(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { true })
        assertFalse(SmsPermissionHelper.resolveCanUseFullScreenIntent(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { false })
        assertFalse(SmsPermissionHelper.resolveCanUseFullScreenIntent(Build.VERSION_CODES.VANILLA_ICE_CREAM) { error("boom") })
    }

    @Test
    fun testPopupIntentAndSampleItem_doNotSaveAnyRoomTransaction() = runBlocking {
        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()

        val testIntent = VerifyReasonPopupActivity.createTestIntent(context)
        assertTrue(testIntent.getBooleanExtra(VerifyReasonPopupActivity.EXTRA_IS_TEST_POPUP, false))
        assertEquals(
            VerifyReasonPopupActivity.SAMPLE_TEST_BALANCE,
            testIntent.getDoubleExtra(VerifyReasonPopupActivity.EXTRA_BALANCE_VALUE, 0.0),
            0.01
        )
        val sample = VerifyReasonPopupActivity.buildSampleTestItem()
        assertTrue(sample.id < 0L)
        assertTrue(sample.transactionId < 0L)
        assertTrue(sample.bankDisplayName.contains("Sample", ignoreCase = true))

        // Verify Room remains completely empty
        assertEquals(0, db.transactionDao().getAllTransactionsSnapshot().size)
        assertEquals(0, db.verifyReasonQueueDao().getPendingQueueSnapshot().size)
    }

    @Test
    fun verifyNotification_attachesFullScreenIntentAndRedactsWhenLocked() {
        val sample = VerifyReasonPopupActivity.buildSampleTestItem().copy(id = 10L, transactionId = 55L)
        val notifWithFsi = VerifyReasonNotificationHelper.buildVerifyNotification(
            context = context,
            item = sample,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = false,
            canUseFullScreenIntent = true,
            accountBalance = 2450.0
        )
        assertNotNull(notifWithFsi.contentIntent)
        assertNotNull(notifWithFsi.fullScreenIntent)

        val notifNoFsi = VerifyReasonNotificationHelper.buildVerifyNotification(
            context = context,
            item = sample,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = false,
            canUseFullScreenIntent = false,
            accountBalance = 2450.0
        )
        assertNotNull(notifNoFsi.contentIntent)
        assertNull(notifNoFsi.fullScreenIntent)

        val notifLocked = VerifyReasonNotificationHelper.buildVerifyNotification(
            context = context,
            item = sample,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = true,
            canUseFullScreenIntent = true,
            accountBalance = 2450.0
        )
        val lockedText = notifLocked.extras.getCharSequence("android.text")?.toString().orEmpty()
        assertFalse(lockedText.contains("2,450"))
        assertFalse(lockedText.contains("125"))
    }

    @Test
    fun v120Defaults_oneTimeMigration_diagnostics_versionAndLocalization() = runBlocking {
        // Default UserPreferences has immediate popup + overlay ON
        val defaults = UserPreferences()
        assertTrue(defaults.verifyPopupEnabled)
        assertEquals(VerifyPopupMode.EVERY_TRANSACTION, defaults.verifyPopupMode)
        assertTrue(defaults.verifyPopupOverlayEnabled)

        // One-time migration upgrades legacy UNSURE_ONLY + overlayEnabled=false once,
        // and does not overwrite a user who turns it off afterwards.
        val testScope = TestScope(UnconfinedTestDispatcher())
        val dsFile = File(tempFolder.root, "v120_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = testScope) { dsFile }
        val prefsRepo = UserPreferencesRepository(dataStore)

        prefsRepo.setVerifyPopupEnabled(false)
        prefsRepo.setVerifyPopupMode(VerifyPopupMode.UNSURE_ONLY)
        prefsRepo.setVerifyPopupOverlayEnabled(false)

        prefsRepo.ensureV120PopupDefaults()
        val afterMigration = prefsRepo.userPreferences.first()
        assertTrue(afterMigration.verifyPopupEnabled)
        assertEquals(VerifyPopupMode.EVERY_TRANSACTION, afterMigration.verifyPopupMode)
        assertTrue(afterMigration.verifyPopupOverlayEnabled)
        assertTrue(afterMigration.hasMigratedPopupDefaultsV120)

        // User turns it off -> re-running migration must respect user's choice
        prefsRepo.setVerifyPopupEnabled(false)
        prefsRepo.ensureV120PopupDefaults()
        assertFalse(prefsRepo.userPreferences.first().verifyPopupEnabled)

        // Record & read live SMS diagnostics
        prefsRepo.recordLiveSmsDiagnostic(
            timestampMillis = 1_740_000_123_000L,
            sender = "Telebirr",
            classification = LiveSmsClassification.KNOWN_BANK_TX.name,
            popupShown = true,
            reason = "Shown via overlay + full-screen heads-up"
        )
        val diagPrefs = prefsRepo.userPreferences.first()
        assertEquals(1_740_000_123_000L, diagPrefs.lastLiveSmsEpochMillis)
        assertEquals("Telebirr", diagPrefs.lastLiveSmsSender)
        assertEquals("KNOWN_BANK_TX", diagPrefs.lastLiveSmsClassification)
        assertTrue(diagPrefs.lastLiveSmsPopupShown)
        assertEquals("Shown via overlay + full-screen heads-up", diagPrefs.lastLiveSmsPopupReason)

        // Version & localization checks
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.1", BuildConfig.VERSION_NAME)
        assertEquals(22, BuildConfig.VERSION_CODE)
        assertEquals(22, FinanceApplication.CURRENT_APP_VERSION_CODE)

        listOf("en", "am", "om").forEach { lang ->
            val loc = V117Localization.get(lang)
            assertTrue(loc.popupForEveryTxTitle.isNotBlank())
            assertTrue(loc.popupPermSmsLabel.isNotBlank())
            assertTrue(loc.popupPermNotificationsLabel.isNotBlank())
            assertTrue(loc.popupPermOverlayLabel.isNotBlank())
            assertTrue(loc.popupPermFullScreenLabel.isNotBlank())
            assertTrue(loc.popupTestNowButton.isNotBlank())
            assertTrue(loc.popupLiveDiagHeader.isNotBlank())
        }
    }
}
