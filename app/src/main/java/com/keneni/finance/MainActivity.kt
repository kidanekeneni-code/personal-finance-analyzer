package com.keneni.finance

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.Crossfade
import com.keneni.finance.ui.navigation.FinanceAppShell
import com.keneni.finance.ui.screens.OnboardingScreen
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.FinanceViewModelFactory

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
                Crossfade(
                    targetState = settingsState.hasCompletedOnboarding,
                    label = "onboarding_crossfade"
                ) { completed ->
                    if (!completed) {
                        OnboardingScreen(
                            onContinue = settingsViewModel::completeOnboarding
                        )
                    } else {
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
