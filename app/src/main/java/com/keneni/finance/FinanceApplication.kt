package com.keneni.finance

import android.app.Application
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.SimSubscriptionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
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
            container.financeRepository.ensureMainSimProfile()
            val prefs = container.userPreferencesRepository.userPreferences.first()
            if (prefs.detectedBalances.isNotEmpty()) {
                container.financeRepository.migrateLegacyBalancesToMainSim(prefs.detectedBalances)
            }
            val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(this@FinanceApplication)
            if (activeSubs.isNotEmpty()) {
                container.financeRepository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId)
            }
            container.financeRepository.resetActiveSimToDefault()
        }
    }
}
