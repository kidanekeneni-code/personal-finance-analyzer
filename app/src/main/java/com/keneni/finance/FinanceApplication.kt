package com.keneni.finance

import android.app.Application
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val database: FinanceDatabase = FinanceDatabase.getInstance(application)
    val financeRepository: FinanceRepository = FinanceRepository(database)
    val userPreferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)
}

class FinanceApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.financeRepository.ensureDefaultCategories()
            container.financeRepository.migrateLegacyCategoriesToReasonCategories()
        }
    }
}
