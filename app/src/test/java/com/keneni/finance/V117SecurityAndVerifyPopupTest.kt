package com.keneni.finance

import android.app.Notification
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.BiometricAuthHelper
import com.keneni.finance.security.BiometricAvailability
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.SecretValidationError
import com.keneni.finance.security.SecurityCryptoManager
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.UnknownBankDetector
import com.keneni.finance.sms.VerifyDeliveryChannel
import com.keneni.finance.sms.VerifyReasonNotificationHelper
import com.keneni.finance.sms.VerifyReasonTriggerEvaluator
import com.keneni.finance.ui.util.V117Localization
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
 * PocketNest v1.1.7 verification suite:
 * 1. App Security salted PBKDF2 hash/verify, PIN/Pattern/Password format validation & confirm-twice check.
 * 2. Off by default on install/upgrade, change/disable verification, progressive wrong-attempt backoff (NO data wipe).
 * 3. Lock timeout state machine (IMMEDIATELY / 1 MIN / 5 MIN / cold start) & Biometric fallback + forgot-lock reset.
 * 4. Verify Reason Popup trigger evaluator (Every tx vs Unsure only, OTP/Promo/Hidden SIM exclusion, overlay vs heads-up fallback).
 * 5. Multi-message verify_reason_queue queueing, dedupe, Later reminder status, and Friend/Secondary SIM badge.
 * 6. Lock-screen redaction across popup state & VerifyReasonNotificationHelper notifications.
 * 7. Confirm reason updates transaction note, category, LearnedReasonPattern (Always vs Only this one).
 * 8. EN / Amharic / Wellega Afaan Oromoo localization, Room MIGRATION_13_14, and v1.1.7 / versionCode 18 assertions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V117SecurityAndVerifyPopupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: FinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefsRepo: UserPreferencesRepository

    @Before
    fun setUp() {
        AppLockSession.resetForTest()
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FinanceRepository(db)
        prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dsFile = File(tempFolder.newFolder(), "v117_test_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = prefsScope) { dsFile }
        prefsRepo = UserPreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        AppLockSession.resetForTest()
        prefsScope.cancel()
        db.close()
    }

    // -------------------------------------------------------------------------
    // 1. SALTED PBKDF2 HASHING & FORMAT VALIDATION
    // -------------------------------------------------------------------------

    @Test
    fun pbkdf2Hashing_usesRandomSaltMatchesCorrectSecretAndNeverStoresPlaintext() = runBlocking {
        val h1 = SecurityCryptoManager.hashSecret("2580")
        val h2 = SecurityCryptoManager.hashSecret("2580")
        assertNotEquals(h1.saltBase64, h2.saltBase64)
        assertNotEquals(h1.hashBase64, h2.hashBase64)
        assertFalse(h1.hashBase64.contains("2580"))

        assertTrue(SecurityCryptoManager.verifySecret("2580", h1.hashBase64, h1.saltBase64))
        assertTrue(SecurityCryptoManager.verifySecret("2580", h2.hashBase64, h2.saltBase64))
        assertFalse(SecurityCryptoManager.verifySecret("2581", h1.hashBase64, h1.saltBase64))
        assertFalse(SecurityCryptoManager.verifySecret("", h1.hashBase64, h1.saltBase64))

        prefsRepo.saveAppLockSecret(
            method = SecurityMethod.PIN,
            hashBase64 = h1.hashBase64,
            saltBase64 = h1.saltBase64,
            biometricsEnabled = false
        )
        val saved = prefsRepo.userPreferences.first()
        assertEquals(SecurityMethod.PIN, saved.securityMethod)
        assertEquals(h1.hashBase64, saved.securityHashBase64)
        assertEquals(h1.saltBase64, saved.securitySaltBase64)
        assertFalse(saved.securityHashBase64 == "2580")
    }

    @Test
    fun validationRules_enforcePinPatternPasswordRequirements() {
        // PIN: 4-6 digits only
        assertEquals(SecretValidationError.PIN_INVALID, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PIN, "123"))
        assertEquals(SecretValidationError.PIN_INVALID, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PIN, "1234567"))
        assertEquals(SecretValidationError.PIN_INVALID, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PIN, "12a4"))
        assertNull(SecurityCryptoManager.validateSecretFormat(SecurityMethod.PIN, "4321"))
        assertNull(SecurityCryptoManager.validateSecretFormat(SecurityMethod.PIN, "123456"))

        // Pattern: >= 4 distinct points 0..8
        assertEquals(SecretValidationError.PATTERN_TOO_SHORT, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PATTERN, "0,1,2"))
        assertEquals(SecretValidationError.PATTERN_TOO_SHORT, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PATTERN, "0,1,1,2"))
        assertNull(SecurityCryptoManager.validateSecretFormat(SecurityMethod.PATTERN, "0,1,4,7"))

        // Password: min 6 chars, non-blank
        assertEquals(SecretValidationError.PASSWORD_TOO_SHORT, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PASSWORD, "abc12"))
        assertEquals(SecretValidationError.PASSWORD_TOO_SHORT, SecurityCryptoManager.validateSecretFormat(SecurityMethod.PASSWORD, "      "))
        assertNull(SecurityCryptoManager.validateSecretFormat(SecurityMethod.PASSWORD, "Pocket#1"))
    }

    // -------------------------------------------------------------------------
    // 2. OFF BY DEFAULT, VERIFY BEFORE CHANGE, BACKOFF WITHOUT DATA WIPE
    // -------------------------------------------------------------------------

    @Test
    fun securityIsOffByDefaultAndWrongAttemptsApplyBackoffWithoutWipingData() = runBlocking {
        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()
        val initialTxId = db.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Salary",
                amount = 12_000.0,
                type = TransactionType.INCOME,
                categoryId = 1L,
                dateEpochMillis = 1_700_000_000_000L,
                note = "Monthly pay",
                paymentMethod = "CBE",
                source = TransactionSource.MANUAL,
                isApproved = true,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            )
        )

        val defaultPrefs = prefsRepo.userPreferences.first()
        assertEquals(SecurityMethod.OFF, defaultPrefs.securityMethod)
        assertFalse(defaultPrefs.biometricsEnabled)
        AppLockSession.syncOnLaunchOrResume(defaultPrefs.securityMethod, defaultPrefs.securityTimeout)
        assertFalse(AppLockSession.isLocked.value)

        val vm = AppSettingsViewModel(repo, prefsRepo)
        val hashed = SecurityCryptoManager.hashSecret("9080")
        prefsRepo.saveAppLockSecret(SecurityMethod.PIN, hashed.hashBase64, hashed.saltBase64, biometricsEnabled = false)

        // Verify backoff schedule: <3 -> 0s, 3 -> 15s, 4 -> 30s, 5 -> 60s, 6+ -> 120s
        assertEquals(0L, SecurityCryptoManager.computeLockoutDurationMillis(1))
        assertEquals(0L, SecurityCryptoManager.computeLockoutDurationMillis(2))
        assertEquals(15_000L, SecurityCryptoManager.computeLockoutDurationMillis(3))
        assertEquals(30_000L, SecurityCryptoManager.computeLockoutDurationMillis(4))
        assertEquals(60_000L, SecurityCryptoManager.computeLockoutDurationMillis(5))
        assertEquals(120_000L, SecurityCryptoManager.computeLockoutDurationMillis(6))
        assertEquals(120_000L, SecurityCryptoManager.computeLockoutDurationMillis(9))

        // Attempt 1 & 2 wrong via ViewModel -> no cooldown yet
        assertFalse(vm.attemptUnlock("1111"))
        assertFalse(vm.attemptUnlock("2222"))
        assertEquals(2, prefsRepo.userPreferences.first().failedUnlockAttempts)
        assertEquals(0L, prefsRepo.userPreferences.first().lockoutUntilEpochMillis)

        // Attempt 3 wrong -> triggers 15s cooldown & MUST NOT wipe DB
        assertFalse(vm.attemptUnlock("3333"))
        val afterThree = prefsRepo.userPreferences.first()
        assertEquals(3, afterThree.failedUnlockAttempts)
        assertTrue(afterThree.lockoutUntilEpochMillis > System.currentTimeMillis())
        assertTrue(SecurityCryptoManager.remainingLockoutSeconds(afterThree.lockoutUntilEpochMillis) in 1..15)
        assertNotNull(db.transactionDao().getAllTransactionsSnapshot().firstOrNull { it.id == initialTxId })

        // Wrong secret cannot pass verifyCurrentSecret before changing/disabling lock
        assertFalse(vm.verifyCurrentSecret("9080")) // still inside 15s cooldown!

        // After cooldown expires, correct secret verifies cleanly and resets failure count
        prefsRepo.resetUnlockFailures()
        assertTrue(vm.attemptUnlock("9080"))
        assertEquals(0, prefsRepo.userPreferences.first().failedUnlockAttempts)
        assertFalse(AppLockSession.isLocked.value)
    }

    // -------------------------------------------------------------------------
    // 3. TIMEOUT STATE MACHINE & BIOMETRIC FALLBACK / FORGOT RESET
    // -------------------------------------------------------------------------

    @Test
    fun lockTimeout_behavesAccuratelyOnColdLaunchAndBackgroundResume() = runBlocking {
        // Cold launch with lock OFF never locks
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.OFF, LockTimeout.IMMEDIATELY, nowMillis = 10_000L)
        assertFalse(AppLockSession.isLocked.value)

        // Cold launch with PIN locks immediately
        AppLockSession.resetForTest()
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.FIVE_MINUTES, nowMillis = 10_000L)
        assertTrue(AppLockSession.isLocked.value)

        // Unlock, go to background for 30s with 1-minute timeout -> stays unlocked
        AppLockSession.markUnlocked()
        AppLockSession.onAppBackgrounded(nowMillis = 20_000L)
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.ONE_MINUTE, nowMillis = 50_000L)
        assertFalse(AppLockSession.isLocked.value)

        // Go to background for 61s with 1-minute timeout -> re-locks
        AppLockSession.onAppBackgrounded(nowMillis = 50_000L)
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.ONE_MINUTE, nowMillis = 111_000L)
        assertTrue(AppLockSession.isLocked.value)

        // Immediate timeout locks even after 10ms in background
        AppLockSession.markUnlocked()
        AppLockSession.onAppBackgrounded(nowMillis = 200_000L)
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PATTERN, LockTimeout.IMMEDIATELY, nowMillis = 200_010L)
        assertTrue(AppLockSession.isLocked.value)
    }

    @Test
    fun biometricUnavailableReturnsGracefullyAndForgotResetClearsAllLocalData() = runBlocking {
        val availability = BiometricAuthHelper.checkAvailability(context)
        assertTrue(availability != BiometricAvailability.AVAILABLE || BiometricAuthHelper.canUseBiometricsNow(context))

        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()
        db.transactionDao().insertTransaction(
            TransactionEntity(
                title = "Groceries",
                amount = 450.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 1_700_000_000_000L,
                note = "Market",
                paymentMethod = "Telebirr",
                source = TransactionSource.MANUAL,
                isApproved = true
            )
        )
        val hashed = SecurityCryptoManager.hashSecret("Pass1234")
        prefsRepo.saveAppLockSecret(SecurityMethod.PASSWORD, hashed.hashBase64, hashed.saltBase64, biometricsEnabled = true)

        // Explicit Forgot -> Reset app data erases transactions & clears lock safely
        repo.clearAllUserData()
        prefsRepo.clearAppLockSecurity()
        AppLockSession.markUnlocked()

        assertTrue(db.transactionDao().getAllTransactionsSnapshot().isEmpty())
        val afterPrefs = prefsRepo.userPreferences.first()
        assertEquals(SecurityMethod.OFF, afterPrefs.securityMethod)
        assertFalse(afterPrefs.biometricsEnabled)
        assertEquals("", afterPrefs.securityHashBase64)
        assertFalse(AppLockSession.isLocked.value)
    }

    // -------------------------------------------------------------------------
    // 4. VERIFY REASON POPUP TRIGGER RULES, OVERLAY VS NOTIFICATION & FRIEND SIM
    // -------------------------------------------------------------------------

    @Test
    fun verifyTriggerEvaluator_gatesOtpPromoHiddenSimAndModeCorrectly() {
        val mainSim = SimProfileEntity(id = 1L, name = "Main SIM", isDefault = true, isHidden = false)
        val friendSim = SimProfileEntity(id = 2L, name = "Friend SIM", isDefault = false, isHidden = false)
        val hiddenSim = SimProfileEntity(id = 3L, name = "Hidden SIM", isDefault = false, isHidden = true)

        val clearMovement = ParsedSmsMovement(
            sender = SmsBankSender.TELEBIRR,
            rawSender = "127",
            amount = 150.0,
            isIncoming = false,
            dateEpochMillis = 1_700_000_000_000L,
            reason = "Coffee",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH,
            referenceId = "TX1",
            dedupeKey = "TELEBIRR|OUT|150|TX1"
        )
        val unsureMovement = clearMovement.copy(
            reason = "Not found",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_NONE,
            referenceId = "TX2",
            dedupeKey = "TELEBIRR|OUT|150|TX2"
        )

        // OTP & Promo never parse as movements -> null movement / importedCount == 0 -> never triggers
        val otp = "Your Telebirr OTP verification code is 492018. Never share with anyone."
        assertNull(LocalSmsTransactionParser.parseRegisteredMovementAlert("127", otp, 1_700_000_000_000L, customAccounts = emptyList()))
        assertFalse(UnknownBankDetector.inspect("BankOTP", otp).qualifies)
        assertFalse(
            VerifyReasonTriggerEvaluator.evaluate(
                verifyPopupEnabled = true,
                verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
                verifyPopupOverlayEnabled = true,
                canDrawOverlays = true,
                importedCount = 0,
                movement = null,
                simProfile = mainSim
            ).shouldTrigger
        )

        // Hidden SIM -> suppressed
        assertFalse(
            VerifyReasonTriggerEvaluator.evaluate(
                verifyPopupEnabled = true,
                verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
                verifyPopupOverlayEnabled = false,
                canDrawOverlays = false,
                importedCount = 1,
                movement = clearMovement,
                simProfile = hiddenSim
            ).shouldTrigger
        )

        // Mode UNSURE_ONLY skips clear HIGH-confidence reason, triggers on NONE/LOW
        assertFalse(
            VerifyReasonTriggerEvaluator.evaluate(
                verifyPopupEnabled = true,
                verifyPopupMode = VerifyPopupMode.UNSURE_ONLY,
                verifyPopupOverlayEnabled = false,
                canDrawOverlays = false,
                importedCount = 1,
                movement = clearMovement,
                simProfile = mainSim
            ).shouldTrigger
        )
        val unsureDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.UNSURE_ONLY,
            verifyPopupOverlayEnabled = false,
            canDrawOverlays = false,
            importedCount = 1,
            movement = unsureMovement,
            simProfile = friendSim,
            canUseFullScreenIntent = false
        )
        assertTrue(unsureDecision.shouldTrigger)
        assertTrue(unsureDecision.isUnsureReason)
        assertEquals(VerifyDeliveryChannel.HEADS_UP_NOTIFICATION, unsureDecision.deliveryChannel)

        // Overlay ON + permission refused + no full-screen -> cleanly falls back to HEADS_UP_NOTIFICATION
        val declinedOverlay = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = false,
            importedCount = 1,
            movement = clearMovement,
            simProfile = mainSim,
            canUseFullScreenIntent = false
        )
        assertTrue(declinedOverlay.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.HEADS_UP_NOTIFICATION, declinedOverlay.deliveryChannel)

        // Overlay ON + permission granted -> OVERLAY
        val grantedOverlay = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = clearMovement,
            simProfile = mainSim
        )
        assertTrue(grantedOverlay.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.OVERLAY, grantedOverlay.deliveryChannel)
    }

    // -------------------------------------------------------------------------
    // 5. QUEUEING MULTIPLE MESSAGES, LATER REMINDER & CONFIRM REASON + RULE
    // -------------------------------------------------------------------------

    @Test
    fun multipleLiveTransactions_queueDedupeMarkLaterAndConfirmWithRule() = runBlocking {
        repo.ensureMainSimProfile()
        repo.ensureDefaultCategories()
        val mainSim = db.simProfileDao().getSimProfileById(SimProfileEntity.MAIN_SIM_ID)!!
        val friendSimId = db.simProfileDao().insertSimProfile(
            SimProfileEntity(
                name = "Friend SIM",
                slotIndex = 1,
                isDefault = false,
                isHidden = false
            )
        )
        val friendSim = db.simProfileDao().getSimProfileById(friendSimId)!!

        db.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = mainSim.id,
                senderName = "TELEBIRR",
                balance = 2000.0,
                dateEpochMillis = 1_700_000_000_000L,
                explicitBalance = 2000.0,
                explicitBalanceDateMillis = 1_700_000_000_000L
            )
        )
        db.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = friendSim.id,
                senderName = "AWASH",
                balance = 500.0,
                dateEpochMillis = 1_700_000_000_000L,
                explicitBalance = 500.0,
                explicitBalanceDateMillis = 1_700_000_000_000L
            )
        )

        val m1 = ParsedSmsMovement(
            sender = SmsBankSender.TELEBIRR,
            rawSender = "127",
            amount = 85.0,
            isIncoming = false,
            dateEpochMillis = 1_700_010_000_000L,
            reason = "Tomoca Shop",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_LOW,
            referenceId = "Q1",
            dedupeKey = "TELEBIRR|OUT|85|Q1",
            bodyPreview = "You paid ETB 85.00 to Tomoca Shop."
        )
        val m2 = ParsedSmsMovement(
            sender = SmsBankSender.AWASH,
            rawSender = "AwashBank",
            amount = 300.0,
            isIncoming = true,
            dateEpochMillis = 1_700_020_000_000L,
            reason = "Hanna",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH,
            referenceId = "Q2",
            dedupeKey = "AWASH|IN|300|Q2",
            bodyPreview = "Your account was credited ETB 300.00 from Hanna."
        )

        assertEquals(1, repo.importSmsMovements(listOf(m1), isLiveSms = true, explicitSimProfileId = mainSim.id))
        assertEquals(1, repo.importSmsMovements(listOf(m2), isLiveSms = true, explicitSimProfileId = friendSim.id))

        val q1 = repo.enqueueVerifyReasonForMovement(mainSim, m1)!!
        val q1Dup = repo.enqueueVerifyReasonForMovement(mainSim, m1)!!
        assertEquals(q1.id, q1Dup.id) // deduped

        val q2 = repo.enqueueVerifyReasonForMovement(friendSim, m2)!!
        assertFalse(q1.isFriendOrSecondarySim)
        assertTrue(q2.isFriendOrSecondarySim)
        assertEquals("Friend SIM", q2.simName)

        assertEquals(2, repo.getPendingVerifyQueueSnapshot().size)

        // Tap Later on q1 -> moves to STATUS_LATER, keeps active reminder banner, q2 remains PENDING
        repo.markVerifyReasonLater(q1.id)
        val pendingAfterLater = repo.getPendingVerifyQueueSnapshot()
        assertEquals(1, pendingAfterLater.size)
        assertEquals(q2.id, pendingAfterLater.first().id)
        assertEquals(2, repo.getActiveVerifyQueueSnapshot().size)

        // Confirm reason on q1 with Always rule -> updates transaction note, learns pattern, removes from active queue
        val updatedCount = repo.confirmVerifyReasonItem(
            transactionId = q1.transactionId,
            userReason = "Coffee",
            applyAlways = true
        )
        assertTrue(updatedCount >= 1)
        val savedTx1 = db.transactionDao().getAllTransactionsSnapshot().first { it.id == q1.transactionId }
        assertEquals("Coffee", savedTx1.note)
        assertTrue(savedTx1.isNoteUserEdited)
        assertEquals(1, repo.getActiveVerifyQueueSnapshot().size)
        assertTrue(db.learnedReasonPatternDao().getAllPatternsSnapshot().isNotEmpty())
    }

    // -------------------------------------------------------------------------
    // 6. APP LOCK PRIVACY REDACTION ON POPUP & NOTIFICATIONS
    // -------------------------------------------------------------------------

    @Test
    fun appLockRedaction_hidesBankAmountAndReasonWhenLockedAndShowsWhenUnlocked() {
        val sampleItem = VerifyReasonQueueEntity(
            id = 7L,
            transactionId = 42L,
            dedupeKey = "TELEBIRR|OUT|750|REF9",
            senderKey = "TELEBIRR",
            bankDisplayName = "Telebirr",
            amount = 750.0,
            isIncoming = false,
            dateEpochMillis = 1_700_000_000_000L,
            detectedReason = "Secret Coffee",
            simProfileId = 1L,
            simName = "Main SIM",
            isFriendOrSecondarySim = false
        )

        // Locked session -> must redact details in both evaluator & notification
        AppLockSession.resetForTest()
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.IMMEDIATELY)
        assertTrue(AppLockSession.shouldRedactSensitivePopup(SecurityMethod.PIN))

        val lockedNotification = VerifyReasonNotificationHelper.buildVerifyNotification(
            context = context,
            item = sampleItem,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = true
        )
        val lockedTitle = lockedNotification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val lockedText = lockedNotification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertFalse(lockedTitle.contains("Telebirr"))
        assertFalse(lockedText.contains("750"))
        assertFalse(lockedText.contains("Secret Coffee"))
        assertEquals(0, lockedNotification.actions?.size ?: 0) // no inline actions while locked

        // Unlocked session -> displays full notification & inline reply + Later actions
        AppLockSession.markUnlocked()
        assertFalse(AppLockSession.shouldRedactSensitivePopup(SecurityMethod.PIN))

        val unlockedNotification = VerifyReasonNotificationHelper.buildVerifyNotification(
            context = context,
            item = sampleItem,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = false
        )
        val unlockedTitle = unlockedNotification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val unlockedText = unlockedNotification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertTrue(unlockedTitle.contains("Telebirr"))
        assertTrue(unlockedText.contains("750"))
        assertTrue(unlockedText.contains("Secret Coffee"))
        assertEquals(2, unlockedNotification.actions?.size ?: 0)
    }

    // -------------------------------------------------------------------------
    // 7. LOCALIZATION (EN / AM / WELLEGA OM), MIGRATION 13 -> 14, & VERSION 1.1.7
    // -------------------------------------------------------------------------

    @Test
    fun v117Localization_providesCompleteRespectfulCopyInAllThreeLanguages() {
        val en = V117Localization.get("en")
        val am = V117Localization.get("am")
        val om = V117Localization.get("om")

        listOf(en, am, om).forEach { pack ->
            assertTrue(pack.securitySectionTitle.isNotBlank())
            assertTrue(pack.lockForgotWarningBody.isNotBlank())
            assertTrue(pack.verifyPopupConfirmButton.isNotBlank())
            assertTrue(pack.verifyPopupLaterButton.isNotBlank())
            assertTrue(pack.verifyPopupOverlayFallbackNote.isNotBlank())
            assertTrue(pack.lockCooldownWarning(15).contains("15"))
            assertTrue(pack.verifyPopupFriendSimWarning("Friend SIM").contains("Friend SIM"))
        }
        assertNotEquals(en.lockScreenTitle, am.lockScreenTitle)
        assertNotEquals(en.lockScreenTitle, om.lockScreenTitle)
        assertNotEquals(am.lockScreenTitle, om.lockScreenTitle)
    }

    @Test
    fun roomMigration13To14_createsVerifyReasonQueueAndPreservesV13Data() {
        val dbName = "v117_migration_13_14_test.db"
        context.deleteDatabase(dbName)
        val legacyHelper = object : SQLiteOpenHelper(context, dbName, null, 13) {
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
                        reportedBalance REAL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO transactions (title, amount, type, categoryId, dateEpochMillis, note, paymentMethod, source, isApproved, createdAt, reportedBalance)
                    VALUES ('Transfer', 250.0, 'EXPENSE', 1, 1700000000000, 'Lunch', 'CBE', 'SMS', 1, 1700000000000, 1200.0)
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
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(14) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 13 && newVersion == 14) {
                            FinanceDatabase.MIGRATION_13_14.migrate(db)
                        }
                    }
                })
                .build()
        )
        try {
            val migrated = supportHelper.writableDatabase
            migrated.query("SELECT amount, note, reportedBalance FROM transactions").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(250.0, c.getDouble(0), 0.001)
                assertEquals("Lunch", c.getString(1))
                assertEquals(1200.0, c.getDouble(2), 0.001)
            }
            migrated.execSQL(
                """
                INSERT INTO verify_reason_queue (
                    transactionId, dedupeKey, senderKey, bankDisplayName, amount, isIncoming,
                    dateEpochMillis, detectedReason, reasonConfidence, bodyPreview, counterpartyMasked,
                    simProfileId, simName, isFriendOrSecondarySim, status, createdAt, updatedAt
                ) VALUES (1, 'CBE|OUT|250|1', 'CBE', 'CBE', 250.0, 0, 1700000000000, 'Lunch', 'HIGH', 'Lunch', NULL, 1, 'Main SIM', 0, 'PENDING', 1700000000000, 1700000000000)
                """.trimIndent()
            )
            migrated.query("SELECT COUNT(*) FROM verify_reason_queue WHERE status = 'PENDING'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        } finally {
            supportHelper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun versionIs118AndCode19_applicationIdUnchanged() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.0", BuildConfig.VERSION_NAME)
        assertEquals(21, BuildConfig.VERSION_CODE)
        assertEquals(21, FinanceApplication.CURRENT_APP_VERSION_CODE)
    }
}
