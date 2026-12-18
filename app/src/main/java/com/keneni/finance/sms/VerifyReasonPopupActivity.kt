package com.keneni.finance.sms

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.FinanceApplication
import com.keneni.finance.MainActivity
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.ui.components.VerifyReasonCardContent
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.V114Localization
import com.keneni.finance.ui.util.V117Localization
import kotlinx.coroutines.launch

/**
 * Translucent popup dialog activity shown ONLY when user explicitly enabled overlay popup
 * and granted SYSTEM_ALERT_WINDOW permission. Falls back to heads-up notifications otherwise.
 * Redacts all financial details if App Lock is enabled and locked.
 */
class VerifyReasonPopupActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as? FinanceApplication
        val repository = app?.container?.financeRepository
            ?: FinanceRepository(FinanceDatabase.getInstance(applicationContext))
        val prefsRepo = app?.container?.userPreferencesRepository
            ?: UserPreferencesRepository(applicationContext)

        setContent {
            val prefs by prefsRepo.userPreferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val pendingQueue: List<com.keneni.finance.data.local.entity.VerifyReasonQueueEntity>? by repository.pendingVerifyReasonQueue.collectAsStateWithLifecycle(initialValue = null)
            val isAppLocked by AppLockSession.isLocked.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            LaunchedEffect(pendingQueue) {
                if (pendingQueue != null && pendingQueue!!.isEmpty()) {
                    finish()
                }
            }

            val loadedQueue = pendingQueue
            if (loadedQueue == null) {
                Box(modifier = Modifier.fillMaxSize())
                return@setContent
            }

            val head = loadedQueue.firstOrNull()
            if (head == null) {
                return@setContent
            }

            val redacted = AppLockSession.shouldRedactSensitivePopup(
                securityMethod = prefs.securityMethod,
                isAppInForegroundUnlocked = !isAppLocked
            )

            PersonalFinanceTheme(darkTheme = prefs.isDarkTheme) {
                CompositionLocalProvider(
                    LocalStrings provides LocalizationProvider.get(prefs.languageCode),
                    LocalV114Strings provides V114Localization.get(prefs.languageCode),
                    LocalV117Strings provides V117Localization.get(prefs.languageCode)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        VerifyReasonCardContent(
                            item = head,
                            queueIndex = 1,
                            queueTotal = loadedQueue.size,
                            currencyCode = prefs.currencyCode,
                            isDarkTheme = prefs.isDarkTheme,
                            isLockedRedacted = redacted,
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
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, VerifyReasonPopupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
    }
}
