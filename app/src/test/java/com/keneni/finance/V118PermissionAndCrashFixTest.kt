package com.keneni.finance

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.fragment.app.FragmentActivity
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.BiometricAuthHelper
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.security.findFragmentActivity
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.VerifyDeliveryChannel
import com.keneni.finance.sms.VerifyReasonNotificationHelper
import com.keneni.finance.sms.VerifyReasonTriggerEvaluator
import com.keneni.finance.ui.components.AccountCardFormatter
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.V117Localization
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

/**
 * PocketNest v1.1.8 regression & crash-fix verification suite:
 * 1. SMS Allow & incremental/rescan ViewModel methods never throw uncaught background/context exceptions.
 * 2. Per-message inbox scan isolation & extreme-epoch DateTimeException guards.
 * 3. StartupPromptGate never re-triggers the SMS permission dialog in a loop after Allow or Deny.
 * 4. Overlay vs heads-up notification fallback and API 33+ notification permission safety.
 * 5. AppLockSession external-flow grace (permission/Settings/Biometrics/SAF return) + ContextWrapper.findFragmentActivity().
 * 6. v1.1.8 / versionCode 19 metadata & EN/Amharic/Wellega Afaan Oromoo localization checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V118PermissionAndCrashFixTest {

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
        val dsFile = File(tempFolder.newFolder(), "v118_test_prefs.preferences_pb")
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
    // 1. SMS ALLOW, INCREMENTAL SCAN & VIEWMODEL SAFETY
    // -------------------------------------------------------------------------

    @Test
    fun smsAllowCallback_updatesPreferencesAndCompletesBackgroundScanSafely() = runBlocking {
        val dashboardVm = DashboardViewModel(repo, prefsRepo)
        Shadows.shadowOf(context as android.app.Application).grantPermissions(
            android.Manifest.permission.READ_SMS,
            android.Manifest.permission.RECEIVE_SMS
        )
        val wrappedContext = ContextWrapper(context)

        dashboardVm.onSmsPermissionGranted(wrappedContext)
        // Wait briefly for the Main + IO coroutines launched by onSmsPermissionGranted to settle.
        var attempts = 0
        while (attempts < 60) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val current = prefsRepo.userPreferences.first()
            if (current.hasPromptedSmsPermissions && current.smsDetectionEnabled) break
            delay(25)
            attempts++
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val prefs = prefsRepo.userPreferences.first()
        assertTrue(prefs.hasPromptedSmsPermissions)
        assertTrue(prefs.smsDetectionEnabled)

        // Calling refreshIncrementalOnEnter immediately with force=true must also remain safe.
        dashboardVm.refreshIncrementalOnEnter(wrappedContext, force = true)
        delay(100)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun appSettingsRescanInboxSafely_returnsResultWithoutThrowing() = runBlocking {
        val settingsVm = AppSettingsViewModel(repo, prefsRepo)
        val result = settingsVm.rescanInboxMessagesSafely(ContextWrapper(context))
        assertTrue("Expected rescanInboxMessagesSafely to succeed cleanly on empty/test inbox", result.isSuccess)
    }

    // -------------------------------------------------------------------------
    // 2. EXTREME TIMESTAMPS & INBOX PER-MESSAGE EXCEPTION ISOLATION
    // -------------------------------------------------------------------------

    @Test
    fun dateFormattingAndDedupeKey_handleExtremeOrCorruptedTimestampsSafely() {
        val extremeTimestamps = listOf(Long.MIN_VALUE, -1L, 0L, 1_000_000_000_000_000L, Long.MAX_VALUE)
        for (ts in extremeTimestamps) {
            val dedupe = LocalSmsTransactionParser.buildAccountDedupeKey(
                accountKey = "CBE",
                amount = 500.0,
                timestampMillis = ts,
                referenceId = null
            )
            assertTrue(dedupe.startsWith("HASH:"))

            val cardDate = AccountCardFormatter.formatCardDateMmYy(ts)
            assertNotNull(cardDate)

            val balDate = AccountBalanceCalculator.formatBalanceSourceDate(ts)
            assertNotNull(balDate)
        }
    }

    @Test
    fun scanAndImportInbox_isolatesCorruptedSmsRowsAndStillImportsValidMessages() = runBlocking {
        val validDate = 1_740_000_000_000L
        val messages = listOf(
            // Corrupted / extreme epoch rows
            RawSmsMessage(
                address = "CBE",
                body = "Dear Customer, your account 1****5678 has been credited with ETB 250.00. Your current balance is ETB 1250.00.",
                dateEpochMillis = Long.MAX_VALUE
            ),
            RawSmsMessage(
                address = null,
                body = null,
                dateEpochMillis = Long.MIN_VALUE
            ),
            // Valid CBE & Awash SMS rows
            RawSmsMessage(
                address = "CBE",
                body = "Dear Customer, your account 1****5678 has been credited with ETB 3,500.00 on 20/02/2025. Your current balance is ETB 8,500.00.",
                dateEpochMillis = validDate
            ),
            RawSmsMessage(
                address = "AwashBank",
                body = "Dear Customer, your account 0132****4411 has been debited with ETB 400.00. Available Balance: ETB 2,100.00.",
                dateEpochMillis = validDate - 60_000L
            )
        )

        val result = repo.scanAndImportInbox(
            messages = messages,
            isUserTriggered = true,
            isAuthoritativeFullScan = true
        )

        assertTrue("Valid bank messages should still be imported", result.importedCount >= 2)
        val txs = db.transactionDao().getAllTransactionsForBackupSnapshot()
        assertTrue(txs.any { it.amount == 3500.0 })
        assertTrue(txs.any { it.amount == 400.0 })
    }

    // -------------------------------------------------------------------------
    // 3. NO SMS PERMISSION FLASH LOOP ON ALLOW OR DENY
    // -------------------------------------------------------------------------

    @Test
    fun startupPromptGate_doesNotLoopSmsDialogAfterAllowOrDeny() = runBlocking {
        val dashboardVm = DashboardViewModel(repo, prefsRepo)

        // Initially eligible once onboarding prerequisites are done
        assertTrue(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = false
            )
        )

        // Deny / dismiss path -> must stop showing immediately
        dashboardVm.dismissSmsPermissionPrompt()
        var tries = 0
        while (tries < 30 && !prefsRepo.userPreferences.first().hasPromptedSmsPermissions) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(20)
            tries++
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val afterDeny = prefsRepo.userPreferences.first()
        assertTrue(afterDeny.hasPromptedSmsPermissions)
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = false,
                hasPromptedSmsPermissions = afterDeny.hasPromptedSmsPermissions
            )
        )

        // Allow path -> must also never re-show dialog
        assertFalse(
            StartupPromptGate.shouldShowSmsPermissionDialog(
                isPreferencesLoaded = true,
                hasSmsPermission = true,
                hasPromptedSmsPermissions = true
            )
        )
    }

    // -------------------------------------------------------------------------
    // 4. OVERLAY FALLBACK & NOTIFICATION SAFETY
    // -------------------------------------------------------------------------

    @Test
    fun verifyReasonEvaluator_fallsBackToHeadsUpWhenOverlayDeniedAndNotificationHelperIsSafeWhenDenied() {
        val movement = ParsedSmsMovement(
            sender = SmsBankSender.CBE,
            rawSender = "CBE",
            amount = 450.0,
            isIncoming = false,
            dateEpochMillis = 1_740_000_000_000L,
            referenceId = "FT2501",
            dedupeKey = "CBE|OUT|450|1",
            bodyPreview = "Transfer",
            reason = "",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_NONE
        )
        val sim = SimProfileEntity(id = 1L, name = "Main SIM", isDefault = true, isHidden = false)

        val overlayDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = true,
            importedCount = 1,
            movement = movement,
            simProfile = sim,
            securityMethod = SecurityMethod.OFF
        )
        assertTrue(overlayDecision.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.OVERLAY, overlayDecision.deliveryChannel)

        val fallbackDecision = VerifyReasonTriggerEvaluator.evaluate(
            verifyPopupEnabled = true,
            verifyPopupMode = VerifyPopupMode.EVERY_TRANSACTION,
            verifyPopupOverlayEnabled = true,
            canDrawOverlays = false,
            importedCount = 1,
            movement = movement,
            simProfile = sim,
            securityMethod = SecurityMethod.OFF,
            canUseFullScreenIntent = false
        )
        assertTrue(fallbackDecision.shouldTrigger)
        assertEquals(VerifyDeliveryChannel.HEADS_UP_NOTIFICATION, fallbackDecision.deliveryChannel)

        // Without POST_NOTIFICATIONS on SDK 35, postVerifyNotification & cancelVerifyNotification must safely no-op.
        val queueItem = VerifyReasonQueueEntity(
            id = 1L,
            transactionId = 99L,
            dedupeKey = "CBE|OUT|450|1",
            senderKey = "CBE",
            bankDisplayName = "CBE",
            amount = 450.0,
            isIncoming = false,
            dateEpochMillis = 1_740_000_000_000L,
            detectedReason = "",
            reasonConfidence = TransactionEntity.REASON_CONFIDENCE_NONE,
            bodyPreview = "Transfer",
            counterpartyMasked = null,
            simProfileId = 1L,
            simName = "Main SIM",
            isFriendOrSecondarySim = false
        )
        VerifyReasonNotificationHelper.postVerifyNotification(
            context = context,
            item = queueItem,
            currencyCode = "ETB",
            languageCode = "en",
            redactDetails = false
        )
        VerifyReasonNotificationHelper.cancelVerifyNotification(context, 99L)
    }

    // -------------------------------------------------------------------------
    // 5. APPLOCK EXTERNAL FLOW GRACE & BIOMETRIC ACTIVITY UNWRAPPING
    // -------------------------------------------------------------------------

    @Test
    fun appLockSession_externalFlowPreventsFalseImmediateRelockWhilePreservingColdAndNormalLocks() {
        val t0 = 1_000_000L

        // Cold start always locks when securityMethod != OFF
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.IMMEDIATELY, nowMillis = t0)
        assertTrue(AppLockSession.isLocked.value)

        AppLockSession.markUnlocked()
        assertFalse(AppLockSession.isLocked.value)

        // Opening Android SMS permission / Overlay Settings / Biometrics / SAF marks external flow
        AppLockSession.beginExternalFlow(nowMillis = t0 + 1_000L)
        AppLockSession.onAppBackgrounded(nowMillis = t0 + 2_000L)
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.IMMEDIATELY, nowMillis = t0 + 5_000L)
        assertFalse(
            "Returning from an intentional permission/Settings flow must not re-lock immediately",
            AppLockSession.isLocked.value
        )

        // Subsequent normal backgrounding without external flow MUST still lock under IMMEDIATELY
        AppLockSession.onAppBackgrounded(nowMillis = t0 + 10_000L)
        AppLockSession.syncOnLaunchOrResume(SecurityMethod.PIN, LockTimeout.IMMEDIATELY, nowMillis = t0 + 12_000L)
        assertTrue(
            "Normal backgrounding after external flow window must still lock when timeout is IMMEDIATELY",
            AppLockSession.isLocked.value
        )
    }

    @Test
    fun contextFindFragmentActivity_unwrapsNestedContextWrappersAndBiometricEnrollIntentIsValid() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        val nested = ContextWrapper(ContextWrapper(activity))

        assertEquals(activity, nested.findFragmentActivity())
        assertNull(context.findFragmentActivity())

        val enrollIntent = BiometricAuthHelper.createBiometricEnrollIntent()
        val expectedAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Settings.ACTION_BIOMETRIC_ENROLL
        } else {
            Settings.ACTION_SECURITY_SETTINGS
        }
        assertEquals(expectedAction, enrollIntent.action)
    }

    // -------------------------------------------------------------------------
    // 6. VERSION BUMP & LOCALIZATION CHECKS
    // -------------------------------------------------------------------------

    @Test
    fun version118MetadataAndLocalizationStringsAreComplete() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.0", BuildConfig.VERSION_NAME)
        assertEquals(21, BuildConfig.VERSION_CODE)
        assertEquals(21, FinanceApplication.CURRENT_APP_VERSION_CODE)

        val en = V117Localization.get("en")
        val am = V117Localization.get("am")
        val om = V117Localization.get("om")

        listOf(en, am, om).forEach { loc ->
            assertTrue(loc.verifyPopupNotificationMissing.isNotBlank())
            assertTrue(loc.verifyPopupNotificationAllowButton.isNotBlank())
            assertTrue(loc.verifyPopupNotificationDeniedNotice.isNotBlank())
            assertTrue(loc.securityBiometricsEnrollSettingsButton.isNotBlank())
        }
        assertFalse(en.verifyPopupNotificationAllowButton == am.verifyPopupNotificationAllowButton)
        assertFalse(en.verifyPopupNotificationAllowButton == om.verifyPopupNotificationAllowButton)
    }
}


class V119SmsPermissionStateMachineTest {
    private fun status(read: Boolean, receive: Boolean, prompted: Boolean, rationale: Boolean) =
        com.keneni.finance.sms.SmsPermissionHelper.resolveSmsPermissionStatus(read, receive, prompted, rationale)

    @org.junit.Test fun grantBothCanReadInbox() {
        val s = status(true, true, true, false)
        org.junit.Assert.assertEquals(com.keneni.finance.sms.SmsPermissionStatus.GRANTED, s)
        org.junit.Assert.assertTrue(s.canReadInbox)
    }
    @org.junit.Test fun partialReadOnlyStillScansExistingInbox() {
        val s = status(true, false, true, true)
        org.junit.Assert.assertEquals(com.keneni.finance.sms.SmsPermissionStatus.PARTIAL_READ_ONLY, s)
        org.junit.Assert.assertTrue(s.canReadInbox)
    }
    @org.junit.Test fun notRequestedBeforeFirstPrompt() {
        val s = status(false, false, false, false)
        org.junit.Assert.assertEquals(com.keneni.finance.sms.SmsPermissionStatus.NOT_REQUESTED, s)
        org.junit.Assert.assertFalse(s.canReadInbox)
    }
    @org.junit.Test fun denyWithRationaleCanRetry() {
        val s = status(false, false, true, true)
        org.junit.Assert.assertEquals(com.keneni.finance.sms.SmsPermissionStatus.DENIED_CAN_RETRY, s)
        org.junit.Assert.assertFalse(s.canReadInbox)
    }
    @org.junit.Test fun permanentDenyOrRestrictedShowsSettingsGuidanceState() {
        val s = status(false, false, true, false)
        org.junit.Assert.assertEquals(com.keneni.finance.sms.SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED, s)
        org.junit.Assert.assertFalse(s.canReadInbox)
    }
    @org.junit.Test fun resumeRefreshAfterSettingsGrantReadsInbox() {
        org.junit.Assert.assertFalse(status(false, false, true, false).canReadInbox)
        org.junit.Assert.assertTrue(status(true, true, true, false).canReadInbox)
    }
    @org.junit.Test fun diagnosticsDefaultIsHonestNotGranted() {
        val d = com.keneni.finance.sms.SmsScanDiagnostics()
        org.junit.Assert.assertFalse(d.permissionGranted)
        org.junit.Assert.assertEquals(0L, d.lastScanEpochMillis)
        org.junit.Assert.assertEquals(0, d.scannedCount)
        org.junit.Assert.assertTrue(d.countsByProvider.isEmpty())
    }
}
