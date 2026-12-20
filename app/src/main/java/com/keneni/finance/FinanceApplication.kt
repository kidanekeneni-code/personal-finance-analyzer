package com.keneni.finance

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.SimSubscriptionHelper
import com.keneni.finance.sms.SmsInboxScanner
import com.keneni.finance.sms.SmsPermissionHelper
import com.keneni.finance.sms.SmsTransactionReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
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

    private val appExceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + appExceptionHandler)
    private var subscriptionsListener: SubscriptionManager.OnSubscriptionsChangedListener? = null

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerSimChangeListener()
        appScope.launch {
            try {
                container.financeRepository.ensureDefaultCategories()
                container.financeRepository.ensureMainSimProfile()
                val prefs = container.userPreferencesRepository.userPreferences.first()
                if (!prefs.hasMigratedPopupDefaultsV120) {
                    container.userPreferencesRepository.ensureV120PopupDefaults()
                }
                if (prefs.detectedBalances.isNotEmpty()) {
                    container.financeRepository.migrateLegacyBalancesToMainSim(prefs.detectedBalances)
                }
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(this@FinanceApplication)
                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(this@FinanceApplication)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    container.financeRepository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
                container.financeRepository.resetActiveSimToDefault()

                val currentVersionCode = CURRENT_APP_VERSION_CODE
                if (prefs.lastHandledVersionCode < currentVersionCode) {
                    container.financeRepository.cleanGreetingDerivedData()
                    container.financeRepository.recleanAutoReasonsOnUpgrade()
                    container.financeRepository.cleanupAndMergeDuplicateCandidatesOnUpgrade()
                    val hasReadSms = ContextCompat.checkSelfPermission(
                        this@FinanceApplication,
                        Manifest.permission.READ_SMS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasReadSms && prefs.smsDetectionEnabled) {
                        runCatching {
                            val customSpecs = container.financeRepository.getRegisteredCustomAccountSpecs()
                            val rawMsgs = SmsInboxScanner.scanRawInboxMessages(
                                context = this@FinanceApplication,
                                maxMessagesToInspect = SmsInboxScanner.DEFAULT_MAX_MESSAGES_TO_INSPECT,
                                customAccounts = customSpecs,
                                sinceEpochMillis = null
                            )
                            val scanRes = container.financeRepository.scanAndImportInbox(
                                messages = rawMsgs,
                                isUserTriggered = false,
                                isAuthoritativeFullScan = true
                            )
                            val summary = SmsPermissionHelper.formatProviderCountsSummary(
                                foundCountsByProvider = scanRes.foundCountsByProvider,
                                importedCountsByProvider = scanRes.importedCountsByProvider
                            )
                            container.userPreferencesRepository.setLastScanSummary(
                                timestampMillis = System.currentTimeMillis(),
                                providerSummary = summary,
                                scannedCount = rawMsgs.size,
                                importedCount = scanRes.importedCount,
                                status = if (rawMsgs.isEmpty()) "EMPTY_INBOX" else "OK",
                                markFullScanCompleted = true
                            )
                            val profilesById = container.financeRepository.allSimProfiles.first().associateBy { it.id }
                            scanRes.newlyCreatedCandidates.forEach { candidate ->
                                val sim = profilesById[candidate.simProfileId]
                                if (sim?.isHidden != true) {
                                    SmsTransactionReceiver.postNewAccountDetectedNotification(this@FinanceApplication, candidate, sim)
                                }
                            }
                        }.onFailure {
                            runCatching { container.financeRepository.reconcileAllAccountBalances() }
                        }
                    } else {
                        runCatching { container.financeRepository.reconcileAllAccountBalances() }
                    }
                    container.userPreferencesRepository.setLastHandledVersionCode(currentVersionCode)
                }

                val dueGoals = container.financeRepository.checkAndRecordGoalOutcomes()
                dueGoals.forEach { goal ->
                    SmsTransactionReceiver.postSavingsOutcomeNotification(
                        context = this@FinanceApplication,
                        goalId = goal.id,
                        goalName = goal.name,
                        savedAmount = goal.currentSavedAmount,
                        targetAmount = goal.targetAmount
                    )
                }

                val duePreservations = container.financeRepository.checkAndRecordDuePreservations()
                duePreservations.forEach { item ->
                    SmsTransactionReceiver.postPreservationReminderNotification(
                        context = this@FinanceApplication,
                        preservationId = item.id,
                        reason = item.reason,
                        amount = item.amount
                    )
                }
                val allPreservations = container.financeRepository.getAllPreservedMoneySnapshot()
                com.keneni.finance.sms.PreservationReminderScheduler.rescheduleAllActive(
                    context = this@FinanceApplication,
                    items = allPreservations
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Prevent background startup/upgrade tasks from crashing the application process
            }
        }
    }

    private fun registerSimChangeListener() {
        val manager = runCatching {
            getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        }.getOrNull() ?: return

        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                appScope.launch {
                    try {
                        val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(this@FinanceApplication)
                        val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(this@FinanceApplication)
                        if (activeSubs.isNotEmpty() || hasPhoneState) {
                            container.financeRepository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Ignore transient telephony listener failures
                    }
                }
            }
        }
        subscriptionsListener = listener
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.addOnSubscriptionsChangedListener(mainExecutor, listener)
            } else {
                Handler(Looper.getMainLooper()).post {
                    @Suppress("DEPRECATION")
                    manager.addOnSubscriptionsChangedListener(listener)
                }
            }
        }
    }

    companion object {
        const val CURRENT_APP_VERSION_CODE = 22
    }
}
