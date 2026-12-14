package com.keneni.finance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.keneni.finance.AppContainer

class FinanceViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AppSettingsViewModel::class.java) ->
                AppSettingsViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
                DashboardViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(TransactionsViewModel::class.java) ->
                TransactionsViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(AnalyticsViewModel::class.java) ->
                AnalyticsViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(BudgetsViewModel::class.java) ->
                BudgetsViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(CategoriesViewModel::class.java) ->
                CategoriesViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            modelClass.isAssignableFrom(NotificationsViewModel::class.java) ->
                NotificationsViewModel(
                    repository = container.financeRepository
                ) as T

            modelClass.isAssignableFrom(SavingsViewModel::class.java) ->
                SavingsViewModel(
                    repository = container.financeRepository,
                    preferencesRepository = container.userPreferencesRepository
                ) as T

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
