package com.keneni.finance

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.navigation.FinanceAppShell
import com.keneni.finance.ui.screens.OnboardingScreen
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory

private enum class AppRootRoute {
    LOADING,
    ONBOARDING,
    MAIN
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as FinanceApplication).container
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
                val rootRoute = when {
                    !settingsState.isPreferencesLoaded -> AppRootRoute.LOADING
                    StartupPromptGate.shouldShowOnboarding(
                        isPreferencesLoaded = settingsState.isPreferencesLoaded,
                        hasCompletedOnboarding = settingsState.hasCompletedOnboarding
                    ) -> AppRootRoute.ONBOARDING
                    else -> AppRootRoute.MAIN
                }

                Crossfade(
                    targetState = rootRoute,
                    label = "root_route_crossfade"
                ) { route ->
                    when (route) {
                        AppRootRoute.LOADING -> {
                            // Neutral themed backdrop while DataStore loads — never flash onboarding or dialogs.
                            PaynoBackground {}
                        }
                        AppRootRoute.ONBOARDING -> {
                            OnboardingScreen(
                                onContinue = settingsViewModel::completeOnboarding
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
