package com.keneni.finance.sms

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.core.view.WindowCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.FinanceApplication
import com.keneni.finance.MainActivity
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.PopupTemplate
import com.keneni.finance.ui.components.VerifyReasonCardContent
import com.keneni.finance.ui.components.resolvePopupTemplateStyle
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.LocalV121Strings
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.V114Localization
import com.keneni.finance.ui.util.V117Localization
import com.keneni.finance.ui.util.V121Localization
import kotlinx.coroutines.launch

/**
 * Translucent popup dialog activity shown immediately when a live bank/Telebirr transaction
 * arrives (via overlay permission, full-screen intent notification, or tapping the notification).
 * Also supports a safe Test Popup mode (`EXTRA_IS_TEST_POPUP = true`) that never touches Room.
 * Strictly redacts all financial details if App Lock is enabled and locked.
 */
class VerifyReasonPopupActivity : FragmentActivity() {

    private var isTestPopupState = mutableStateOf(false)
    private var balanceExtraState = mutableStateOf<Double?>(null)
    private var templateOverrideState = mutableStateOf<PopupTemplate?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockScreenWindowFlags()
        applyGlassWindowEffectsIfSupported()
        syncFromIntent(intent)

        val app = application as? FinanceApplication
        val repository = app?.container?.financeRepository
            ?: FinanceRepository(FinanceDatabase.getInstance(applicationContext))
        val prefsRepo = app?.container?.userPreferencesRepository
            ?: UserPreferencesRepository(applicationContext)

        setContent {
            val prefs by prefsRepo.userPreferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val isTestPopup by isTestPopupState
            val balanceExtra by balanceExtraState
            val templateOverride by templateOverrideState
            val isAppLocked by AppLockSession.isLocked.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val effectiveTemplate = templateOverride ?: prefs.verifyPopupTemplate
            val previewStyle = remember(effectiveTemplate, prefs.isDarkTheme) {
                resolvePopupTemplateStyle(effectiveTemplate, prefs.isDarkTheme, isIncoming = false)
            }
            LaunchedEffect(previewStyle.enableWindowBlurBehind) {
                applyBlurBehindIfSupported(previewStyle.enableWindowBlurBehind)
            }

            PersonalFinanceTheme(darkTheme = prefs.isDarkTheme) {
                CompositionLocalProvider(
                    LocalStrings provides LocalizationProvider.get(prefs.languageCode),
                    LocalV114Strings provides V114Localization.get(prefs.languageCode),
                    LocalV117Strings provides V117Localization.get(prefs.languageCode),
                    LocalV121Strings provides V121Localization.get(prefs.languageCode)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(previewStyle.scrimColor)
                            .statusBarsPadding()
                            .imePadding()
                            .padding(top = 12.dp, bottom = 12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (isTestPopup) {
                            val sampleItem = remember { buildSampleTestItem() }
                            VerifyReasonCardContent(
                                item = sampleItem,
                                queueIndex = 1,
                                queueTotal = 1,
                                currencyCode = prefs.currencyCode,
                                isDarkTheme = prefs.isDarkTheme,
                                isLockedRedacted = false,
                                accountBalance = SAMPLE_TEST_BALANCE,
                                isTestPreview = true,
                                template = effectiveTemplate,
                                onConfirmReason = { _, _ -> finish() },
                                onLater = { finish() },
                                onUnlockToVerify = { finish() },
                                modifier = Modifier
                                    .fillMaxWidth(0.86f)
                                    .widthIn(max = 380.dp)
                            )
                        } else {
                            val pendingQueue: List<VerifyReasonQueueEntity>? by repository.pendingVerifyReasonQueue.collectAsStateWithLifecycle(initialValue = null)
                            val simAccounts by repository.allSimAccounts.collectAsStateWithLifecycle(initialValue = emptyList())
                            val allPreserved by repository.allPreservedMoney.collectAsStateWithLifecycle(initialValue = emptyList())

                            LaunchedEffect(pendingQueue) {
                                if (pendingQueue != null && pendingQueue!!.isEmpty()) {
                                    finish()
                                }
                            }

                            val loadedQueue = pendingQueue
                            val head = loadedQueue?.firstOrNull()
                            if (loadedQueue == null || head == null) {
                                return@Box
                            }

                            val redacted = AppLockSession.shouldRedactSensitivePopup(
                                securityMethod = prefs.securityMethod,
                                isAppInForegroundUnlocked = !isAppLocked
                            )
                            val resolvedBalance = if (redacted) {
                                null
                            } else {
                                balanceExtra ?: simAccounts.firstOrNull {
                                    it.simProfileId == head.simProfileId &&
                                        it.senderName.equals(head.senderKey, ignoreCase = true)
                                }?.balance
                            }
                            val v121 = LocalV121Strings.current
                            val preservationWarning = if (!redacted && !head.isIncoming) {
                                val simTotalBal = simAccounts
                                    .filter { it.simProfileId == head.simProfileId }
                                    .sumOf { it.balance.coerceAtLeast(0.0) }
                                    .takeIf { it > 0.0 } ?: resolvedBalance
                                val eval = com.keneni.finance.ui.util.PreservationCalculator.evaluateSpendWarning(
                                    expenseAmount = head.amount,
                                    currentBalance = simTotalBal?.plus(head.amount),
                                    allPreservations = allPreserved,
                                    simProfileId = head.simProfileId,
                                    accountKey = head.senderKey
                                )
                                if (eval.shouldWarn) {
                                    val freeLeft = com.keneni.finance.ui.util.FinanceFormatters.formatMoney(
                                        eval.remainingFreeAfterSpend,
                                        prefs.currencyCode
                                    )
                                    val preservedAmt = com.keneni.finance.ui.util.FinanceFormatters.formatMoney(
                                        eval.preservedTotal,
                                        prefs.currencyCode
                                    )
                                    v121.spendWarningMessage(eval.primaryReason, freeLeft, preservedAmt)
                                } else {
                                    null
                                }
                            } else {
                                null
                            }

                            VerifyReasonCardContent(
                                item = head,
                                queueIndex = 1,
                                queueTotal = loadedQueue.size,
                                currencyCode = prefs.currencyCode,
                                isDarkTheme = prefs.isDarkTheme,
                                isLockedRedacted = redacted,
                                accountBalance = resolvedBalance,
                                isTestPreview = false,
                                preservationWarning = preservationWarning,
                                template = effectiveTemplate,
                                onConfirmReason = { reason, applyAlways ->
                                    scope.launch {
                                        runCatching {
                                            repository.confirmVerifyReasonItem(
                                                transactionId = head.transactionId,
                                                userReason = reason,
                                                applyAlways = applyAlways
                                            )
                                        }
                                        VerifyReasonNotificationHelper.cancelVerifyNotification(
                                            this@VerifyReasonPopupActivity,
                                            head.transactionId
                                        )
                                        if (loadedQueue.size <= 1) {
                                            finish()
                                        }
                                    }
                                },
                                onLater = {
                                    scope.launch {
                                        runCatching { repository.markVerifyReasonLater(head.id) }
                                        VerifyReasonNotificationHelper.cancelVerifyNotification(
                                            this@VerifyReasonPopupActivity,
                                            head.transactionId
                                        )
                                        if (loadedQueue.size <= 1) {
                                            finish()
                                        }
                                    }
                                },
                                onUnlockToVerify = {
                                    val openMain = Intent(this@VerifyReasonPopupActivity, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        putExtra(VerifyReasonNotificationHelper.EXTRA_OPEN_VERIFY_REASON_QUEUE, true)
                                        putExtra(VerifyReasonNotificationHelper.EXTRA_VERIFY_TX_ID, head.transactionId)
                                    }
                                    runCatching { startActivity(openMain) }
                                    finish()
                                },
                                modifier = Modifier
                                    .fillMaxWidth(0.86f)
                                    .widthIn(max = 380.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockScreenWindowFlags()
        syncFromIntent(intent)
    }

    private fun syncFromIntent(intent: Intent?) {
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST_POPUP, false) == true
        isTestPopupState.value = isTest
        templateOverrideState.value = intent?.getStringExtra(EXTRA_TEMPLATE_OVERRIDE)
            ?.takeIf { it.isNotBlank() }
            ?.let { PopupTemplate.fromStorageKey(it) }
        balanceExtraState.value = if (intent?.hasExtra(EXTRA_BALANCE_VALUE) == true) {
            intent.getDoubleExtra(EXTRA_BALANCE_VALUE, Double.NaN).takeIf { it.isFinite() }
        } else {
            null
        }
    }

    private fun applyLockScreenWindowFlags() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                )
            }
        }
    }

    private fun applyGlassWindowEffectsIfSupported() {
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            applyBlurBehindIfSupported(enabled = true)
        }
    }

    private fun applyBlurBehindIfSupported(enabled: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 24
                    }
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 0
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_IS_TEST_POPUP = "extra_is_test_popup"
        const val EXTRA_BALANCE_VALUE = "extra_balance_value"
        const val EXTRA_TEMPLATE_OVERRIDE = "extra_template_override"
        const val SAMPLE_TEST_BALANCE = 2_450.00
        const val SAMPLE_TEST_AMOUNT = 125.00

        fun createIntent(context: Context, balance: Double? = null): Intent =
            Intent(context, VerifyReasonPopupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_IS_TEST_POPUP, false)
                if (balance != null && balance.isFinite()) {
                    putExtra(EXTRA_BALANCE_VALUE, balance)
                }
            }

        fun createTestIntent(context: Context, template: PopupTemplate? = null): Intent =
            Intent(context, VerifyReasonPopupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_IS_TEST_POPUP, true)
                putExtra(EXTRA_BALANCE_VALUE, SAMPLE_TEST_BALANCE)
                if (template != null) {
                    putExtra(EXTRA_TEMPLATE_OVERRIDE, template.storageKey)
                }
            }

        fun buildSampleTestItem(nowMillis: Long = System.currentTimeMillis()): VerifyReasonQueueEntity =
            VerifyReasonQueueEntity(
                id = -1L,
                transactionId = -1L,
                dedupeKey = "TEST_PREVIEW_ONLY",
                senderKey = "TELEBIRR",
                bankDisplayName = "Telebirr (Sample)",
                amount = SAMPLE_TEST_AMOUNT,
                isIncoming = false,
                dateEpochMillis = nowMillis,
                detectedReason = "Coffee",
                reasonConfidence = TransactionEntity.REASON_CONFIDENCE_LOW,
                bodyPreview = "Sample preview — nothing is saved.",
                counterpartyMasked = null,
                simProfileId = 1L,
                simName = "Main SIM",
                isFriendOrSecondarySim = false,
                status = VerifyReasonQueueEntity.STATUS_PENDING,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
    }
}
