package com.keneni.finance

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.navigation.FinanceAppShell
import com.keneni.finance.ui.screens.OnboardingScreen
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalizationProvider
import com.keneni.finance.ui.util.StartupPromptGate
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

class MainActivity : ComponentActivity() {
    private var wasStoppedInBackground = false

    override fun onStart() {
        super.onStart()
        if (wasStoppedInBackground) {
            wasStoppedInBackground = false
            (application as? FinanceApplication)?.container?.financeRepository?.resetSessionDismissedCandidates()
        }
    }

    override fun onStop() {
        wasStoppedInBackground = true
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as FinanceApplication).container
        if (savedInstanceState == null) {
            appContainer.financeRepository.resetSessionDismissedCandidates()
        }
        val viewModelFactory = FinanceViewModelFactory(appContainer)

        setContent {
            val settingsViewModel: AppSettingsViewModel = viewModel(factory = viewModelFactory)
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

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
                    LocalStrings provides LocalizationProvider.get(settingsState.languageCode)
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
                                    settingsViewModel = settingsViewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
