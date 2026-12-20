package com.keneni.finance

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.sms.SmsTransactionReceiver
import com.keneni.finance.sms.VerifyReasonNotificationHelper
import com.keneni.finance.ui.components.AppLockScreen
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.navigation.FinanceAppShell
import com.keneni.finance.ui.screens.OnboardingScreen
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.LocalV121Strings
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.V114Localization
import com.keneni.finance.ui.util.V117Localization
import com.keneni.finance.ui.util.V121Localization
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory

private enum class AppRootRoute {
    LOADING,
    WELCOME_LANGUAGE,
    ONBOARDING,
    WELCOME_NAME,
    HOW_TO_USE_GUIDE,
    MAIN
}

class MainActivity : FragmentActivity() {
    private var wasStoppedInBackground = false
    private var pendingOpenAccountCandidates by mutableStateOf(false)
    private var pendingOpenSavingsGoalId by mutableStateOf<Long?>(null)
    private var pendingOpenVerifyReasonQueue by mutableStateOf(false)
    private var pendingOpenPreservation by mutableStateOf(false)
    private var latestSecurityMethod: SecurityMethod = SecurityMethod.OFF
    private var latestSecurityTimeout = com.keneni.finance.security.LockTimeout.IMMEDIATELY

    private fun extractDeepLinkExtras(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(SmsTransactionReceiver.EXTRA_OPEN_ACCOUNT_CANDIDATES, false)) {
            pendingOpenAccountCandidates = true
        }
        val goalId = intent.getLongExtra(SmsTransactionReceiver.EXTRA_OPEN_SAVINGS_GOAL_ID, -1L)
        if (goalId > 0L) {
            pendingOpenSavingsGoalId = goalId
        }
        val incomeTxId = intent.getLongExtra(SmsTransactionReceiver.EXTRA_OPEN_SAVINGS_INCOME_TX_ID, -1L)
        if (incomeTxId > 0L) {
            // Opening Home automatically shows the pending income-to-savings dialog for this transaction
            pendingOpenSavingsGoalId = null
        }
        if (intent.getBooleanExtra(VerifyReasonNotificationHelper.EXTRA_OPEN_VERIFY_REASON_QUEUE, false)) {
            pendingOpenVerifyReasonQueue = true
        }
        if (intent.getBooleanExtra(SmsTransactionReceiver.EXTRA_OPEN_PRESERVATION, false)) {
            pendingOpenPreservation = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkExtras(intent)
    }

    override fun onStart() {
        super.onStart()
        if (wasStoppedInBackground) {
            wasStoppedInBackground = false
            (application as? FinanceApplication)?.container?.financeRepository?.resetSessionDismissedCandidates()
            AppLockSession.syncOnLaunchOrResume(latestSecurityMethod, latestSecurityTimeout)
        }
    }

    override fun onStop() {
        wasStoppedInBackground = true
        AppLockSession.onAppBackgrounded()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLinkExtras(intent)

        val appContainer = (application as FinanceApplication).container
        if (savedInstanceState == null) {
            appContainer.financeRepository.resetSessionDismissedCandidates()
        }
        val viewModelFactory = FinanceViewModelFactory(appContainer)

        setContent {
            val settingsViewModel: AppSettingsViewModel = viewModel(factory = viewModelFactory)
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val isAppLocked by AppLockSession.isLocked.collectAsStateWithLifecycle()

            LaunchedEffect(settingsState.isPreferencesLoaded, settingsState.securityMethod, settingsState.securityTimeout) {
                if (settingsState.isPreferencesLoaded) {
                    latestSecurityMethod = settingsState.securityMethod
                    latestSecurityTimeout = settingsState.securityTimeout
                    AppLockSession.syncOnLaunchOrResume(
                        securityMethod = settingsState.securityMethod,
                        timeout = settingsState.securityTimeout
                    )
                    if (settingsState.securityMethod != SecurityMethod.OFF) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }

            LaunchedEffect(settingsState.isDarkTheme) {
                runCatching {
                    if (settingsState.isDarkTheme) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
                        )
                    } else {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        )
                    }
                }
            }

            PersonalFinanceTheme(darkTheme = settingsState.isDarkTheme) {
                CompositionLocalProvider(
                    LocalStrings provides LocalizationProvider.get(settingsState.languageCode),
                    LocalV114Strings provides V114Localization.get(settingsState.languageCode),
                    LocalV117Strings provides V117Localization.get(settingsState.languageCode),
                    LocalV121Strings provides V121Localization.get(settingsState.languageCode)
                ) {
                    val rootRoute = when {
                        !settingsState.isPreferencesLoaded -> AppRootRoute.LOADING
                        StartupPromptGate.shouldShowLanguagePrompt(
                            isPreferencesLoaded = settingsState.isPreferencesLoaded,
                            hasChosenLanguage = settingsState.hasChosenLanguage
                        ) -> AppRootRoute.WELCOME_LANGUAGE
                        StartupPromptGate.shouldShowOnboarding(
                            isPreferencesLoaded = settingsState.isPreferencesLoaded,
                            hasCompletedOnboarding = settingsState.hasCompletedOnboarding
                        ) -> AppRootRoute.ONBOARDING
                        StartupPromptGate.shouldShowNamePrompt(
                            isPreferencesLoaded = settingsState.isPreferencesLoaded,
                            hasChosenLanguage = settingsState.hasChosenLanguage,
                            hasCompletedNamePrompt = settingsState.hasCompletedNamePrompt,
                            userName = settingsState.userName
                        ) -> AppRootRoute.WELCOME_NAME
                        StartupPromptGate.shouldShowHowToUseGuide(
                            isPreferencesLoaded = settingsState.isPreferencesLoaded,
                            hasChosenLanguage = settingsState.hasChosenLanguage,
                            hasCompletedNamePrompt = settingsState.hasCompletedNamePrompt,
                            hasCompletedHowToUseGuide = settingsState.hasCompletedHowToUseGuide,
                            userName = settingsState.userName
                        ) -> AppRootRoute.HOW_TO_USE_GUIDE
                        else -> AppRootRoute.MAIN
                    }

                    val showLockOverlay = settingsState.isPreferencesLoaded &&
                        settingsState.securityMethod != SecurityMethod.OFF &&
                        isAppLocked

                    Box(modifier = Modifier.fillMaxSize()) {
                        Crossfade(
                            targetState = rootRoute,
                            label = "root_route_crossfade"
                        ) { route ->
                            when (route) {
                                AppRootRoute.LOADING -> {
                                    PaynoBackground {}
                                }
                                AppRootRoute.WELCOME_LANGUAGE -> {
                                    com.keneni.finance.ui.screens.WelcomeLanguageScreen(
                                        onSelectLanguage = settingsViewModel::setLanguageCode,
                                        isDarkTheme = settingsState.isDarkTheme
                                    )
                                }
                                AppRootRoute.ONBOARDING -> {
                                    OnboardingScreen(
                                        onContinue = settingsViewModel::completeOnboarding
                                    )
                                }
                                AppRootRoute.WELCOME_NAME -> {
                                    com.keneni.finance.ui.screens.WelcomeNameScreen(
                                        onSaveName = settingsViewModel::setUserName,
                                        onSkip = settingsViewModel::skipNamePrompt,
                                        isDarkTheme = settingsState.isDarkTheme
                                    )
                                }
                                AppRootRoute.HOW_TO_USE_GUIDE -> {
                                    com.keneni.finance.ui.screens.HowToUseGuideScreen(
                                        languageCode = settingsState.languageCode,
                                        onFinish = { settingsViewModel.setHowToUseGuideCompleted(true) },
                                        onSkip = { settingsViewModel.setHowToUseGuideCompleted(true) },
                                        isDarkTheme = settingsState.isDarkTheme
                                    )
                                }
                                AppRootRoute.MAIN -> {
                                    FinanceAppShell(
                                        viewModelFactory = viewModelFactory,
                                        settingsViewModel = settingsViewModel,
                                        pendingOpenAccountCandidates = pendingOpenAccountCandidates,
                                        pendingOpenSavingsGoalId = pendingOpenSavingsGoalId,
                                        pendingOpenVerifyReasonQueue = pendingOpenVerifyReasonQueue,
                                        pendingOpenPreservation = pendingOpenPreservation,
                                        onConsumeDeepLinks = {
                                            pendingOpenAccountCandidates = false
                                            pendingOpenSavingsGoalId = null
                                            pendingOpenVerifyReasonQueue = false
                                            pendingOpenPreservation = false
                                        }
                                    )
                                }
                            }
                        }

                        if (showLockOverlay) {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = androidx.compose.material3.MaterialTheme.colorScheme.background
                            ) {
                                AppLockScreen(
                                    securityMethod = settingsState.securityMethod,
                                    biometricsEnabled = settingsState.biometricsEnabled,
                                    lockoutUntilEpochMillis = settingsState.lockoutUntilEpochMillis,
                                    isDarkTheme = settingsState.isDarkTheme,
                                    onAttemptUnlock = settingsViewModel::attemptUnlock,
                                    onBiometricUnlocked = settingsViewModel::unlockWithBiometrics,
                                    onResetAppData = settingsViewModel::resetAllDataDueToForgotLock
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

