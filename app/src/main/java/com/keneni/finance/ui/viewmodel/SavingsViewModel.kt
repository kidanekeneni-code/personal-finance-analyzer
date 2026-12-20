package com.keneni.finance.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keneni.finance.data.local.entity.SavingsContributionEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsTransactionReceiver
import com.keneni.finance.ui.util.DailySpendingLimitSummary
import com.keneni.finance.ui.util.MoneyRunwaySummary
import com.keneni.finance.ui.util.SavingsAndRunwayCalculator
import com.keneni.finance.ui.util.SavingsGoalProgressSummary
import com.keneni.finance.ui.util.SavingsGoalResultSummary
import com.keneni.finance.ui.util.SavingsPlanComparison
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SavingsUiState(
    val currencyCode: String = UserPreferences.DEFAULT_CURRENCY,
    val activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    val activeSimProfile: SimProfileEntity? = null,
    val goals: List<SavingsGoalEntity> = emptyList(),
    val activeGoal: SavingsGoalEntity? = null,
    val activeGoalProgress: SavingsGoalProgressSummary? = null,
    val goalProgressById: Map<Long, SavingsGoalProgressSummary> = emptyMap(),
    val goalResultsById: Map<Long, SavingsGoalResultSummary> = emptyMap(),
    val contributionsByGoalId: Map<Long, List<SavingsContributionEntity>> = emptyMap(),
    val moneyRunway: MoneyRunwaySummary = MoneyRunwaySummary(),
    val dailySpendingLimit: DailySpendingLimitSummary = DailySpendingLimitSummary(),
    val pendingIncomeSavingsPrompt: TransactionEntity? = null,
    val reserveSavingsInRunway: Boolean = true,
    val dismissedTipCategories: Set<String> = emptySet(),
    val simTransactions: List<TransactionWithCategory> = emptyList()
)

class SavingsViewModel(
    private val repository: FinanceRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val dismissedTipCategoriesFlow = MutableStateFlow<Set<String>>(emptySet())

    val uiState: StateFlow<SavingsUiState> = combine(
        combine(
            repository.activeSimProfileId,
            repository.allSimProfiles,
            repository.allSimAccounts,
            repository.allRegisteredAccounts,
            preferencesRepository.userPreferences
        ) { activeSimId, profiles, simAccounts, registeredAccounts, prefs ->
            SavingsSimInputs(activeSimId, profiles, simAccounts, registeredAccounts, prefs)
        },
        repository.allTransactions,
        repository.allSavingsGoals,
        repository.allSavingsContributions,
        combine(
            dismissedTipCategoriesFlow,
            repository.allPreservedMoney
        ) { dismissed, preserved -> dismissed to preserved }
    ) { simInputs, allTxs, allGoals, allContribs, dismissedAndPreserved ->
        val (dismissedTips, allPreservedMoney) = dismissedAndPreserved
        val (activeSimId, profiles, simAccounts, registeredAccounts, prefs) = simInputs
        val activeProfile = profiles.firstOrNull { it.id == activeSimId }
            ?: profiles.firstOrNull { it.isDefault && !it.isHidden }
            ?: profiles.firstOrNull()
        val effectiveSimId = activeProfile?.id ?: activeSimId

        val registeredByKey = registeredAccounts.associateBy { it.accountKey.uppercase(java.util.Locale.US) }
        val simBalances = simAccounts
            .filter { it.simProfileId == effectiveSimId }
            .mapNotNull { acc ->
                val effectiveBalDate = acc.explicitBalanceDateMillis.takeIf { it > 0L } ?: acc.dateEpochMillis
                val builtIn = SmsBankSender.entries.firstOrNull { it.name.equals(acc.senderName, ignoreCase = true) }
                if (builtIn != null) {
                    DetectedAccountBalance(
                        sender = builtIn,
                        balance = acc.balance,
                        dateEpochMillis = acc.dateEpochMillis,
                        snippet = acc.snippetMasked,
                        reason = acc.reason,
                        simProfileId = acc.simProfileId,
                        simFingerprintMasked = acc.accountDigitsMasked.ifBlank { null },
                        balanceMessageDateMillis = effectiveBalDate,
                        postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                        postAnchorDelta = acc.postAnchorDelta
                    )
                } else {
                    val reg = registeredByKey[acc.senderName.uppercase(java.util.Locale.US)]
                    val prov = ProviderRegistry.findByKey(acc.senderName)
                    val display = reg?.displayName ?: prov?.shortLabel ?: acc.senderName.removePrefix("CUSTOM_")
                    DetectedAccountBalance(
                        sender = SmsBankSender.CBE,
                        balance = acc.balance,
                        dateEpochMillis = acc.dateEpochMillis,
                        snippet = acc.snippetMasked,
                        reason = acc.reason,
                        simProfileId = acc.simProfileId,
                        simFingerprintMasked = acc.accountDigitsMasked.ifBlank { null },
                        customAccountKey = reg?.accountKey ?: prov?.accountKey ?: acc.senderName,
                        customDisplayName = display,
                        customIconKey = reg?.iconKey ?: prov?.iconKey ?: "bank",
                        customColorHex = reg?.colorHex ?: prov?.colorHex ?: 0xFF0EA5E9L,
                        balanceMessageDateMillis = effectiveBalDate,
                        postAnchorAdjustmentCount = acc.postAnchorAdjustmentCount,
                        postAnchorDelta = acc.postAnchorDelta
                    )
                }
            }

        val simTxs = allTxs.filter { it.transaction.isApproved && it.transaction.simProfileId == effectiveSimId }
        val simGoals = allGoals
            .filter { it.simProfileId == effectiveSimId }
            .sortedWith(
                compareBy<SavingsGoalEntity> { it.completedAt != null }
                    .thenBy { it.isPaused }
                    .thenByDescending { it.updatedAt }
            )
        val simContribs = allContribs.filter { it.simProfileId == effectiveSimId }
        val contribsByGoal = simContribs.groupBy { it.goalId }

        val progressMap = simGoals.associate { g ->
            g.id to SavingsAndRunwayCalculator.computeGoalProgress(
                goal = g,
                contributions = contribsByGoal[g.id].orEmpty()
            )
        }
        val resultsMap = simGoals.associate { g ->
            g.id to SavingsAndRunwayCalculator.computeGoalResultSummary(
                goal = g,
                contributions = contribsByGoal[g.id].orEmpty(),
                simTransactions = simTxs
            )
        }
        val activeGoal = simGoals.firstOrNull { it.completedAt == null && !it.isPaused }
            ?: simGoals.firstOrNull { it.completedAt == null }
            ?: simGoals.firstOrNull()

        val preservedTotalForSim = com.keneni.finance.ui.util.PreservationCalculator.totalPreservedAmount(
            allPreservations = allPreservedMoney,
            simProfileId = effectiveSimId,
            accountKey = null
        )
        val runway = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = simTxs,
            simBalances = simBalances,
            activeGoals = simGoals,
            reserveSavingsInRunway = prefs.reserveSavingsInRunway,
            preservedAmount = preservedTotalForSim
        )
        val dailyLimit = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = simTxs,
            simBalances = simBalances,
            activeGoal = activeGoal,
            allSimGoals = simGoals,
            reserveSavingsInRunway = prefs.reserveSavingsInRunway,
            preservedAmount = preservedTotalForSim
        )
        val ownedLabels = simBalances
            .map { ProviderRegistry.findByKey(it.canonicalAccountKey)?.shortLabel ?: it.accountDisplayName }
            .toSet()
        val pendingIncomePrompt = simTxs
            .map { it.transaction }
            .sortedByDescending { it.dateEpochMillis }
            .firstOrNull { tx ->
                SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(
                    tx = tx,
                    allApprovedForSim = simTxs,
                    ownedAccountShortLabels = ownedLabels,
                    activeGoal = activeGoal,
                    simProfile = activeProfile
                )
            }

        SavingsUiState(
            currencyCode = prefs.currencyCode,
            activeSimProfileId = effectiveSimId,
            activeSimProfile = activeProfile,
            goals = simGoals,
            activeGoal = activeGoal,
            activeGoalProgress = activeGoal?.let { progressMap[it.id] },
            goalProgressById = progressMap,
            goalResultsById = resultsMap,
            contributionsByGoalId = contribsByGoal,
            moneyRunway = runway,
            dailySpendingLimit = dailyLimit,
            pendingIncomeSavingsPrompt = pendingIncomePrompt,
            reserveSavingsInRunway = prefs.reserveSavingsInRunway,
            dismissedTipCategories = dismissedTips,
            simTransactions = simTxs
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SavingsUiState()
        )

    private data class SavingsSimInputs(
        val activeSimId: Long,
        val profiles: List<SimProfileEntity>,
        val simAccounts: List<com.keneni.finance.data.local.entity.SimAccountEntity>,
        val registeredAccounts: List<com.keneni.finance.data.local.entity.RegisteredAccountEntity>,
        val prefs: UserPreferences
    )

    fun createGoal(
        name: String,
        targetAmount: Double,
        startingAmount: Double,
        targetDateEpochMillis: Long,
        frequency: String,
        isOpenEnded: Boolean,
        onCreated: (Long) -> Unit = {}
    ) {
        val simId = repository.activeSimProfileId.value
        viewModelScope.launch {
            val id = repository.createSavingsGoal(
                simProfileId = simId,
                name = name,
                targetAmount = targetAmount,
                startingAmount = startingAmount,
                targetDateEpochMillis = targetDateEpochMillis,
                frequency = frequency,
                isOpenEnded = isOpenEnded
            )
            onCreated(id)
        }
    }

    fun updateGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch {
            repository.updateSavingsGoal(goal)
        }
    }

    fun addContribution(
        context: Context,
        goalId: Long,
        amount: Double,
        note: String = "",
        onCompletedEarly: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val updated = repository.addSavingsContribution(goalId, amount, note)
            if (updated != null && updated.currentSavedAmount >= updated.targetAmount) {
                val due = repository.checkAndRecordGoalOutcomes()
                due.forEach { g ->
                    SmsTransactionReceiver.postSavingsOutcomeNotification(
                        context = context,
                        goalId = g.id,
                        goalName = g.name,
                        savedAmount = g.currentSavedAmount,
                        targetAmount = g.targetAmount
                    )
                }
                onCompletedEarly(updated.id)
            }
        }
    }

    fun togglePaused(goalId: Long, paused: Boolean) {
        viewModelScope.launch {
            repository.toggleSavingsGoalPaused(goalId, paused)
        }
    }

    fun deleteGoal(goalId: Long) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goalId)
        }
    }

    fun setReserveSavingsInRunway(reserve: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReserveSavingsInRunway(reserve)
        }
    }

    fun dismissRoutineTip(categoryName: String) {
        dismissedTipCategoriesFlow.update { it + categoryName.lowercase(java.util.Locale.US) }
    }

    fun setManualDailyLimit(goalId: Long, manualLimit: Double?) {
        viewModelScope.launch {
            repository.updateGoalManualDailyLimit(goalId, manualLimit)
        }
    }

    fun applyIncomeToSavings(
        context: Context,
        transactionId: Long,
        goalId: Long,
        amountToAdd: Double,
        note: String = ""
    ) {
        viewModelScope.launch {
            val updated = repository.applyIncomeToSavingsPlan(transactionId, goalId, amountToAdd, note)
            if (updated != null && updated.currentSavedAmount >= updated.targetAmount) {
                val due = repository.checkAndRecordGoalOutcomes()
                due.forEach { g ->
                    SmsTransactionReceiver.postSavingsOutcomeNotification(
                        context = context,
                        goalId = g.id,
                        goalName = g.name,
                        savedAmount = g.currentSavedAmount,
                        targetAmount = g.targetAmount
                    )
                }
            }
        }
    }

    fun dismissIncomeSavingsPrompt(transactionId: Long) {
        viewModelScope.launch {
            repository.dismissIncomeSavingsPrompt(transactionId)
        }
    }

    fun checkGoalOutcomes(context: Context) {
        viewModelScope.launch {
            val due = repository.checkAndRecordGoalOutcomes()
            due.forEach { g ->
                SmsTransactionReceiver.postSavingsOutcomeNotification(
                    context = context,
                    goalId = g.id,
                    goalName = g.name,
                    savedAmount = g.currentSavedAmount,
                    targetAmount = g.targetAmount
                )
            }
        }
    }

    fun compareTwoPlans(goalAId: Long, goalBId: Long): SavingsPlanComparison? {
        val state = uiState.value
        val goalA = state.goals.firstOrNull { it.id == goalAId } ?: return null
        val goalB = state.goals.firstOrNull { it.id == goalBId } ?: return null
        val allContribs = state.contributionsByGoalId.values.flatten()
        return SavingsAndRunwayCalculator.compareTwoPlans(
            goalA = goalA,
            goalB = goalB,
            contributions = allContribs,
            simTransactions = state.simTransactions
        )
    }
}
