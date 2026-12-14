package com.keneni.finance.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.ui.components.AddSavingsContributionDialog
import com.keneni.finance.ui.components.AdjustDailyLimitDialog
import com.keneni.finance.ui.components.CategoryDeltaBarsChart
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.IncomeToSavingsPromptDialog
import com.keneni.finance.ui.components.PlanComparisonGroupedBarChart
import com.keneni.finance.ui.components.PlannedVsActualLineChart
import com.keneni.finance.ui.components.SavingsGoalWizardSheet
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.DailyLimitStatus
import com.keneni.finance.ui.util.DailySpendingLimitSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.GoalPaceStatus
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.MoneyRunwaySummary
import com.keneni.finance.ui.util.SavingsGoalProgressSummary
import com.keneni.finance.ui.util.SavingsGoalResultSummary
import com.keneni.finance.ui.util.SavingsPlanComparison
import com.keneni.finance.ui.viewmodel.SavingsUiState
import com.keneni.finance.ui.viewmodel.SavingsViewModel

private enum class SavingsSubView {
    OVERVIEW,
    RESULT,
    COMPARE
}

@Composable
fun SavingsRoute(
    viewModel: SavingsViewModel,
    initialResultGoalId: Long? = null,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.checkGoalOutcomes(context)
    }

    SavingsScreen(
        uiState = uiState,
        initialResultGoalId = initialResultGoalId,
        onNavigateBack = onNavigateBack,
        onCreateGoal = { name, target, starting, targetDate, freq, openEnded ->
            viewModel.createGoal(name, target, starting, targetDate, freq, openEnded)
        },
        onUpdateGoal = viewModel::updateGoal,
        onAddContribution = { goalId, amount, note, onCompleted ->
            viewModel.addContribution(context, goalId, amount, note, onCompleted)
        },
        onTogglePaused = viewModel::togglePaused,
        onDeleteGoal = viewModel::deleteGoal,
        onToggleReserveSavings = viewModel::setReserveSavingsInRunway,
        onDismissTip = viewModel::dismissRoutineTip,
        onComparePlans = viewModel::compareTwoPlans,
        onSetManualDailyLimit = viewModel::setManualDailyLimit,
        onApplyIncomeToSavings = { txId, goalId, amount, note ->
            viewModel.applyIncomeToSavings(context, txId, goalId, amount, note)
        },
        onDismissIncomeSavingsPrompt = viewModel::dismissIncomeSavingsPrompt
    )
}

@Composable
fun SavingsScreen(
    uiState: SavingsUiState,
    initialResultGoalId: Long? = null,
    onNavigateBack: () -> Unit,
    onCreateGoal: (String, Double, Double, Long, String, Boolean) -> Unit,
    onUpdateGoal: (SavingsGoalEntity) -> Unit,
    onAddContribution: (Long, Double, String, (Long) -> Unit) -> Unit,
    onTogglePaused: (Long, Boolean) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onToggleReserveSavings: (Boolean) -> Unit,
    onDismissTip: (String) -> Unit,
    onComparePlans: (Long, Long) -> SavingsPlanComparison?,
    onSetManualDailyLimit: (Long, Double?) -> Unit = { _, _ -> },
    onApplyIncomeToSavings: (Long, Long, Double, String) -> Unit = { _, _, _, _ -> },
    onDismissIncomeSavingsPrompt: (Long) -> Unit = {}
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    var subView by remember(initialResultGoalId) {
        mutableStateOf(if (initialResultGoalId != null) SavingsSubView.RESULT else SavingsSubView.OVERVIEW)
    }
    var selectedGoalId by remember(uiState.activeGoal?.id, initialResultGoalId) {
        mutableLongStateOf(initialResultGoalId ?: uiState.activeGoal?.id ?: 0L)
    }
    var resultGoalId by remember(initialResultGoalId) {
        mutableLongStateOf(initialResultGoalId ?: 0L)
    }
    var showWizard by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var contributingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var deletingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var showAdjustDailyLimitDialog by remember { mutableStateOf(false) }

    val activeDisplayGoal = remember(uiState.goals, selectedGoalId, uiState.activeGoal) {
        uiState.goals.firstOrNull { it.id == selectedGoalId } ?: uiState.activeGoal
    }

    BackHandler {
        if (subView != SavingsSubView.OVERVIEW) {
            subView = SavingsSubView.OVERVIEW
        } else {
            onNavigateBack()
        }
    }

    if (showWizard || editingGoal != null) {
        val currentEdit = editingGoal
        SavingsGoalWizardSheet(
            currencyCode = uiState.currencyCode,
            existingGoal = currentEdit,
            onDismiss = {
                showWizard = false
                editingGoal = null
            },
            onSave = { name, target, starting, targetDate, freq, openEnded ->
                if (currentEdit != null) {
                    onUpdateGoal(
                        currentEdit.copy(
                            name = name,
                            targetAmount = target,
                            startingAmount = starting,
                            targetDateEpochMillis = targetDate,
                            frequency = freq,
                            isOpenEnded = openEnded
                        )
                    )
                } else {
                    onCreateGoal(name, target, starting, targetDate, freq, openEnded)
                }
                showWizard = false
                editingGoal = null
            }
        )
    }

    contributingGoal?.let { goal ->
        AddSavingsContributionDialog(
            goalName = goal.name,
            currencyCode = uiState.currencyCode,
            onDismiss = { contributingGoal = null },
            onAdd = { amount, note ->
                contributingGoal = null
                onAddContribution(goal.id, amount, note) { completedId ->
                    resultGoalId = completedId
                    subView = SavingsSubView.RESULT
                }
            }
        )
    }

    deletingGoal?.let { goal ->
        AlertDialog(
            onDismissRequest = { deletingGoal = null },
            title = { Text(v114.deletePlanButton, style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = v114.deletePlanConfirmBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGoal(goal.id)
                        deletingGoal = null
                    },
                    modifier = Modifier.testTag("confirm_delete_savings_plan")
                ) {
                    Text(v114.deletePlanButton, color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGoal = null }) {
                    Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showAdjustDailyLimitDialog && uiState.activeGoal != null) {
        val targetGoal = uiState.activeGoal
        AdjustDailyLimitDialog(
            summary = uiState.dailySpendingLimit,
            currencyCode = uiState.currencyCode,
            onSaveManualLimit = { limit ->
                onSetManualDailyLimit(targetGoal.id, limit)
                showAdjustDailyLimitDialog = false
            },
            onResetToAuto = {
                onSetManualDailyLimit(targetGoal.id, null)
                showAdjustDailyLimitDialog = false
            },
            onDismiss = { showAdjustDailyLimitDialog = false }
        )
    }

    if (
        !showWizard &&
        editingGoal == null &&
        contributingGoal == null &&
        deletingGoal == null &&
        !showAdjustDailyLimitDialog &&
        uiState.pendingIncomeSavingsPrompt != null &&
        uiState.activeGoal != null
    ) {
        val incomeTx = uiState.pendingIncomeSavingsPrompt
        val goal = uiState.activeGoal
        IncomeToSavingsPromptDialog(
            transaction = incomeTx,
            goal = goal,
            currencyCode = uiState.currencyCode,
            onAddAll = { onApplyIncomeToSavings(incomeTx.id, goal.id, incomeTx.amount, incomeTx.title) },
            onAddPart = { part -> onApplyIncomeToSavings(incomeTx.id, goal.id, part, incomeTx.title) },
            onNotNow = { onDismissIncomeSavingsPrompt(incomeTx.id) }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (subView) {
                SavingsSubView.RESULT -> {
                    val summary = uiState.goalResultsById[resultGoalId]
                        ?: activeDisplayGoal?.let { uiState.goalResultsById[it.id] }
                    if (summary != null) {
                        SavingsResultContent(
                            summary = summary,
                            currencyCode = uiState.currencyCode,
                            onBack = { subView = SavingsSubView.OVERVIEW },
                            onStartNewPlan = {
                                subView = SavingsSubView.OVERVIEW
                                showWizard = true
                            }
                        )
                    } else {
                        subView = SavingsSubView.OVERVIEW
                    }
                }

                SavingsSubView.COMPARE -> {
                    SavingsCompareContent(
                        goals = uiState.goals,
                        currencyCode = uiState.currencyCode,
                        onComparePlans = onComparePlans,
                        onBack = { subView = SavingsSubView.OVERVIEW }
                    )
                }

                SavingsSubView.OVERVIEW -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("savings_panel_screen"),
                        contentPadding = PaddingValues(
                            start = tokens.spacing.md,
                            end = tokens.spacing.md,
                            top = tokens.spacing.md,
                            bottom = 36.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
                    ) {
                        // Header
                        item(key = "savings_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("savings_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = strings.backCd,
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = v114.savingPlanTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    uiState.activeSimProfile?.let { sim ->
                                        Text(
                                            text = sim.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (uiState.goals.size >= 2) {
                                    IconButton(
                                        onClick = { subView = SavingsSubView.COMPARE },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("savings_open_compare_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CompareArrows,
                                            contentDescription = v114.comparePlansButton,
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                                if (uiState.goals.isNotEmpty()) {
                                    IconButton(
                                        onClick = { showWizard = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("savings_new_plan_icon_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = v114.newPlanButton,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        // Stage 2: Explain-on-enter when user has not started any saving plan yet
                        if (uiState.goals.isEmpty()) {
                            item(key = "savings_intro_card") {
                                FinanceCard(
                                    contentPadding = 20.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("savings_intro_card")
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = v114.introHeadline,
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = v114.introBody,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                                        Text(v114.introStep1, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(v114.introStep2, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(v114.introStep3, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Button(
                                            onClick = { showWizard = true },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("start_saving_plan_button")
                                        ) {
                                            Text(v114.startSavingPlanButton, style = MaterialTheme.typography.titleSmall)
                                        }
                                    }
                                }
                            }
                        } else {
                            // 1. Active goal progress + planned-vs-actual chart + actions
                            activeDisplayGoal?.let { goal ->
                                val progress = uiState.goalProgressById[goal.id]
                                val result = uiState.goalResultsById[goal.id]
                                if (progress != null) {
                                    item(key = "active_goal_progress_${goal.id}") {
                                        ActiveGoalProgressCard(
                                            progress = progress,
                                            currencyCode = uiState.currencyCode,
                                            showResultButton = result?.isEndedOrCompleted == true || progress.percentComplete > 0,
                                            onAddSaving = { contributingGoal = goal },
                                            onEdit = { editingGoal = goal },
                                            onTogglePaused = { onTogglePaused(goal.id, !goal.isPaused) },
                                            onViewResult = {
                                                resultGoalId = goal.id
                                                subView = SavingsSubView.RESULT
                                            },
                                            onDelete = { deletingGoal = goal }
                                        )
                                    }
                                }
                            }

                            // 1b. Daily spending limit (full card with manual override + gentle near/over warning)
                            if (uiState.dailySpendingLimit.hasValidLimit || uiState.activeGoal != null) {
                                item(key = "daily_spending_limit_card") {
                                    DailySpendingLimitCard(
                                        summary = uiState.dailySpendingLimit,
                                        currencyCode = uiState.currencyCode,
                                        canAdjust = uiState.activeGoal != null,
                                        onAdjustClick = { showAdjustDailyLimitDialog = true },
                                        onResetAutoClick = {
                                            uiState.activeGoal?.let { onSetManualDailyLimit(it.id, null) }
                                        }
                                    )
                                }
                            }

                            // 2. Money runway & daily routine prediction (NO battery bar)
                            item(key = "money_runway_card") {
                                MoneyRunwayPredictionCard(
                                    runway = uiState.moneyRunway,
                                    currencyCode = uiState.currencyCode,
                                    reserveSavingsInRunway = uiState.reserveSavingsInRunway,
                                    onToggleReserve = onToggleReserveSavings
                                )
                            }

                            // 3. One dismissible routine tip (only when enough real history)
                            val tip = uiState.moneyRunway.topRoutineTip
                            if (tip != null && !uiState.dismissedTipCategories.contains(tip.categoryName.lowercase())) {
                                item(key = "routine_tip_card") {
                                    FinanceCard(
                                        contentPadding = 16.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("savings_routine_tip_card")
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = v114.routineTipTitle,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                TextButton(
                                                    onClick = { onDismissTip(tip.categoryName) },
                                                    modifier = Modifier.testTag("dismiss_routine_tip_button")
                                                ) {
                                                    Text(
                                                        text = v114.dismissTipButton,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = v114.routineTipBody(
                                                    tip.categoryName,
                                                    tip.suggestedCutPercent,
                                                    FinanceFormatters.formatCompactMoney(tip.estimatedMonthlyGain, uiState.currencyCode),
                                                    tip.estimatedExtraRunwayDays
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Past & other saving plans + Compare action
                            item(key = "plans_list_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = v114.pastAndOtherPlansTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (uiState.goals.size >= 2) {
                                            TextButton(
                                                onClick = { subView = SavingsSubView.COMPARE },
                                                modifier = Modifier.testTag("compare_plans_text_button")
                                            ) {
                                                Text(v114.comparePlansButton)
                                            }
                                        }
                                        TextButton(
                                            onClick = { showWizard = true },
                                            modifier = Modifier.testTag("new_plan_text_button")
                                        ) {
                                            Text(v114.newPlanButton)
                                        }
                                    }
                                }
                            }

                            items(uiState.goals, key = { it.id }) { goal ->
                                val p = uiState.goalProgressById[goal.id]
                                val isCurrent = activeDisplayGoal?.id == goal.id
                                FinanceCard(
                                    contentPadding = 14.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { selectedGoalId = goal.id }
                                        .testTag("savings_goal_list_item_${goal.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = goal.name,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                                                ),
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = v114.savedOfTargetText(
                                                    FinanceFormatters.formatCompactMoney(goal.currentSavedAmount, uiState.currencyCode),
                                                    FinanceFormatters.formatCompactMoney(goal.targetAmount, uiState.currencyCode)
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "${p?.percentComplete ?: 0}%",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            TextButton(
                                                onClick = {
                                                    resultGoalId = goal.id
                                                    subView = SavingsSubView.RESULT
                                                }
                                            ) {
                                                Text(v114.viewResultButton, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySpendingLimitCard(
    summary: DailySpendingLimitSummary,
    currencyCode: String,
    canAdjust: Boolean,
    onAdjustClick: () -> Unit,
    onResetAutoClick: () -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    val limitStr = FinanceFormatters.formatMoney(summary.dailyLimit, currencyCode)
    val spentStr = FinanceFormatters.formatMoney(summary.spentToday, currencyCode)
    val remainingStr = FinanceFormatters.formatMoney(summary.remainingToday, currencyCode)
    val overStr = FinanceFormatters.formatMoney(summary.overByToday, currencyCode)
    val barProgress = summary.usageRatio.toFloat().coerceIn(0f, 1f)
    val barColor = when (summary.status) {
        DailyLimitStatus.OVER_LIMIT -> financeColors.expense
        DailyLimitStatus.NEAR_LIMIT -> financeColors.warning
        DailyLimitStatus.SAFE -> MaterialTheme.colorScheme.primary
    }

    FinanceCard(
        contentPadding = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("savings_daily_limit_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = v114.dailyLimitCardTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (summary.isManualOverride) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            financeColors.chartGrid
                        }
                    ) {
                        Text(
                            text = if (summary.isManualOverride) v114.manualLimitBadge else v114.autoLimitBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (summary.isManualOverride) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (canAdjust) {
                    TextButton(
                        onClick = onAdjustClick,
                        modifier = Modifier.testTag("savings_adjust_daily_limit_button")
                    ) {
                        Text(v114.adjustDailyLimitButton, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (summary.hasValidLimit) {
                Text(
                    text = v114.dailyLimitStatement(limitStr),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("savings_daily_limit_statement")
                )

                LinearProgressIndicator(
                    progress = { barProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = barColor,
                    trackColor = financeColors.chartGrid,
                    strokeCap = StrokeCap.Round
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = v114.dailyLimitSpentOfToday(spentStr, limitStr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary.status != DailyLimitStatus.OVER_LIMIT) {
                        Text(
                            text = v114.dailyLimitRemainingToday(remainingStr),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = barColor
                        )
                    }
                }

                if (summary.status == DailyLimitStatus.NEAR_LIMIT || summary.status == DailyLimitStatus.OVER_LIMIT) {
                    val bannerBg = if (summary.status == DailyLimitStatus.OVER_LIMIT) {
                        financeColors.expense.copy(alpha = 0.12f)
                    } else {
                        financeColors.warningContainer
                    }
                    val bannerFg = if (summary.status == DailyLimitStatus.OVER_LIMIT) {
                        financeColors.expense
                    } else {
                        financeColors.warning
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_daily_limit_warning_banner")
                    ) {
                        Text(
                            text = if (summary.status == DailyLimitStatus.OVER_LIMIT) {
                                v114.dailyLimitOverWarning(overStr)
                            } else {
                                v114.dailyLimitNearWarning(remainingStr)
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = bannerFg,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                if (summary.isManualOverride) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onResetAutoClick,
                            modifier = Modifier.testTag("savings_reset_auto_limit_inline_button")
                        ) {
                            Text(
                                text = v114.resetToAutoLimitButton,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = v114.runwayCalibratingBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActiveGoalProgressCard(
    progress: SavingsGoalProgressSummary,
    currencyCode: String,
    showResultButton: Boolean,
    onAddSaving: () -> Unit,
    onEdit: () -> Unit,
    onTogglePaused: () -> Unit,
    onViewResult: () -> Unit,
    onDelete: () -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val goal = progress.goal

    val (statusLabel, statusColor, statusBg) = when (progress.status) {
        GoalPaceStatus.ACHIEVED -> Triple(v114.statusAchieved, financeColors.income, financeColors.incomeContainer)
        GoalPaceStatus.AHEAD -> Triple(v114.statusAhead, financeColors.income, financeColors.incomeContainer)
        GoalPaceStatus.ON_TRACK -> Triple(v114.statusOnTrack, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        GoalPaceStatus.NEEDS_ATTENTION -> Triple(v114.statusNeedsAttention, financeColors.warning, financeColors.warningContainer)
        GoalPaceStatus.PAUSED -> Triple(v114.statusPaused, MaterialTheme.colorScheme.onSurfaceVariant, financeColors.chartGrid)
    }

    FinanceCard(
        contentPadding = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_goal_progress_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (goal.isOpenEnded) v114.openEndedLabel else v114.daysLeftLabel(progress.daysRemaining),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusBg
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = FinanceFormatters.formatMoney(goal.currentSavedAmount, currencyCode),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = v114.savedOfTargetText(
                            "${progress.percentComplete}%",
                            FinanceFormatters.formatMoney(goal.targetAmount, currencyCode)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = v114.remainingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FinanceFormatters.formatCompactMoney(progress.remainingAmount, currencyCode),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Quiet linear progress bar (no battery bar)
            LinearProgressIndicator(
                progress = { (progress.percentComplete / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = financeColors.chartGrid,
                strokeCap = StrokeCap.Round
            )

            // Catch-up / routine pace line
            if (!goal.isOpenEnded && progress.remainingAmount > 0.0) {
                val paceText = when (goal.frequency) {
                    SavingsGoalEntity.FREQUENCY_DAILY ->
                        "${FinanceFormatters.formatCompactMoney(progress.catchUpPerDay, currencyCode)} ${v114.perDaySuffix}"
                    SavingsGoalEntity.FREQUENCY_MONTHLY ->
                        "${FinanceFormatters.formatCompactMoney(progress.catchUpPerMonth, currencyCode)} ${v114.perMonthSuffix}"
                    else ->
                        "${FinanceFormatters.formatCompactMoney(progress.catchUpPerWeek, currencyCode)} ${v114.perWeekSuffix}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = v114.catchUpRateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = paceText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))

            Text(
                text = v114.plannedVsActualTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            PlannedVsActualLineChart(
                planned = progress.plannedLinePoints,
                actual = progress.actualLinePoints,
                currencyCode = currencyCode
            )

            // Primary action: Add saving
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddSaving,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_saving_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(v114.addSavingButton)
                }
                if (showResultButton) {
                    OutlinedButton(
                        onClick = onViewResult,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("view_goal_result_button")
                    ) {
                        Text(v114.viewResultButton, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            // Quiet management row: Edit / Pause-Resume / Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_goal_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(LocalStrings.current.editLabel)
                }
                TextButton(
                    onClick = onTogglePaused,
                    modifier = Modifier.testTag("pause_resume_goal_button")
                ) {
                    Icon(
                        imageVector = if (goal.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (goal.isPaused) v114.resumePlanButton else v114.pausePlanButton)
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_goal_button")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = financeColors.expense,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(v114.deletePlanButton, color = financeColors.expense)
                }
            }
        }
    }
}

@Composable
private fun MoneyRunwayPredictionCard(
    runway: MoneyRunwaySummary,
    currencyCode: String,
    reserveSavingsInRunway: Boolean,
    onToggleReserve: (Boolean) -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    FinanceCard(
        contentPadding = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("money_runway_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = v114.moneyRunwayTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!runway.hasValidBalance || !runway.hasEnoughData) {
                Text(
                    text = v114.runwayCalibratingBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val rangeHeadline = if (runway.predictedDaysMin == runway.predictedDaysMax) {
                    v114.runwayMayLastSingle(runway.predictedDaysPrimary)
                } else {
                    v114.runwayExplainRange(runway.predictedDaysMin, runway.predictedDaysMax)
                }
                Text(
                    text = rangeHeadline,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (runway.isBalanceStale) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = financeColors.warningContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = v114.runwayStaleBalanceNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = financeColors.warning,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))

                MetricRow(
                    label = v114.usualDailySpendLabel,
                    value = FinanceFormatters.formatMoney(runway.winsorisedDailyAvg30d, currencyCode)
                )
                MetricRow(
                    label = v114.last7DaysAvgLabel,
                    value = FinanceFormatters.formatMoney(runway.dailyAvg7d, currencyCode)
                )
                if (!runway.isBalanceStale && runway.safeToSpendToday > 0.0) {
                    MetricRow(
                        label = v114.safeToSpendTodayLabel,
                        value = FinanceFormatters.formatMoney(runway.safeToSpendToday, currencyCode),
                        highlight = true
                    )
                }
            }

            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = v114.reserveSavingsToggleLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = v114.reserveSavingsToggleDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = reserveSavingsInRunway,
                    onCheckedChange = onToggleReserve,
                    modifier = Modifier.testTag("reserve_savings_runway_switch")
                )
            }
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    val financeColors = LocalFinanceColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlight) financeColors.income else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SavingsResultContent(
    summary: SavingsGoalResultSummary,
    currencyCode: String,
    onBack: () -> Unit,
    onStartNewPlan: () -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val tokens = LocalRichPathTokens.current
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .testTag("savings_result_screen"),
        contentPadding = PaddingValues(
            start = tokens.spacing.md,
            end = tokens.spacing.md,
            top = tokens.spacing.md,
            bottom = 36.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
    ) {
        item(key = "result_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backCd,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = summary.goal.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Outcome Headline + Planned vs Actual line graph
        item(key = "result_hero") {
            FinanceCard(contentPadding = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (summary.accomplished) {
                            v114.resultCongratsHeadline(FinanceFormatters.formatMoney(summary.savedAmount, currencyCode))
                        } else {
                            v114.resultProgressHeadline(summary.percentReached)
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (summary.accomplished) financeColors.income else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = v114.resultSubSummary(
                            FinanceFormatters.formatCompactMoney(summary.savedAmount, currencyCode),
                            FinanceFormatters.formatCompactMoney(summary.targetAmount, currencyCode),
                            summary.elapsedDays
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                    PlannedVsActualLineChart(
                        planned = summary.plannedLinePoints,
                        actual = summary.actualLinePoints,
                        currencyCode = currencyCode
                    )
                }
            }
        }

        // Category spending change vs pre-plan 30d routine
        if (summary.categoryDeltas.isNotEmpty()) {
            item(key = "result_category_deltas") {
                FinanceCard(contentPadding = 18.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (summary.accomplished) v114.whatHelpedTitle else v114.whatChangedTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = v114.categoryDeltaSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CategoryDeltaBarsChart(
                            deltas = summary.categoryDeltas,
                            currencyCode = currencyCode
                        )
                    }
                }
            }
        }

        // Highlights: best saving days, biggest spending days, top expenses, missed periods, kind next tip
        item(key = "result_details") {
            FinanceCard(contentPadding = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = v114.missedPeriodsLabel(summary.missedContributionPeriods),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary.bestSavingDays.isNotEmpty()) {
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        Text(
                            text = v114.bestSavingDaysTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = summary.bestSavingDays.joinToString("  •  ") { FinanceFormatters.formatShortDate(it) },
                            style = MaterialTheme.typography.bodySmall,
                            color = financeColors.income
                        )
                    }
                    if (summary.biggestSpendingDays.isNotEmpty()) {
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        Text(
                            text = v114.biggestSpendingDaysTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        summary.biggestSpendingDays.forEach { day ->
                            MetricRow(
                                label = FinanceFormatters.formatShortDate(day.date),
                                value = FinanceFormatters.formatMoney(day.totalSpent, currencyCode)
                            )
                        }
                    }
                    if (summary.topExpensesDuringPlan.isNotEmpty()) {
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        Text(
                            text = v114.topExpensesDuringPlanTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        summary.topExpensesDuringPlan.forEach { item ->
                            MetricRow(
                                label = item.transaction.title.ifBlank { item.category?.name.orEmpty() },
                                value = FinanceFormatters.formatMoney(item.transaction.amount, currencyCode)
                            )
                        }
                    }
                    if (!summary.accomplished) {
                        val topOverspent = summary.categoryDeltas.firstOrNull { it.deltaPercent > 0 }
                        if (topOverspent != null) {
                            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                            Text(
                                text = v114.gentleNextTipText(topOverspent.categoryName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onStartNewPlan,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(v114.newPlanButton)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsCompareContent(
    goals: List<SavingsGoalEntity>,
    currencyCode: String,
    onComparePlans: (Long, Long) -> SavingsPlanComparison?,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val tokens = LocalRichPathTokens.current
    val financeColors = LocalFinanceColors.current

    var planAId by remember(goals) { mutableLongStateOf(goals.getOrNull(0)?.id ?: 0L) }
    var planBId by remember(goals) { mutableLongStateOf(goals.getOrNull(1)?.id ?: goals.getOrNull(0)?.id ?: 0L) }

    val comparison = remember(planAId, planBId, goals) {
        if (goals.size >= 2 && planAId != 0L && planBId != 0L) {
            onComparePlans(planAId, planBId)
        } else {
            null
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .testTag("savings_compare_screen"),
        contentPadding = PaddingValues(
            start = tokens.spacing.md,
            end = tokens.spacing.md,
            top = tokens.spacing.md,
            bottom = 36.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
    ) {
        item(key = "compare_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backCd,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = v114.compareTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (goals.size < 2) {
            item(key = "compare_need_two") {
                FinanceCard(contentPadding = 18.dp) {
                    Text(
                        text = v114.needTwoPlansNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item(key = "compare_selectors") {
                FinanceCard(contentPadding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(v114.selectPlanALabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            goals.forEach { g ->
                                PlanSelectChip(
                                    name = g.name,
                                    selected = g.id == planAId,
                                    onClick = { planAId = g.id }
                                )
                            }
                        }
                        Text(v114.selectPlanBLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            goals.forEach { g ->
                                PlanSelectChip(
                                    name = g.name,
                                    selected = g.id == planBId,
                                    onClick = { planBId = g.id }
                                )
                            }
                        }
                    }
                }
            }

            comparison?.let { comp ->
                item(key = "compare_grouped_bars") {
                    FinanceCard(contentPadding = 18.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = v114.compareMetricsChartTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PlanComparisonGroupedBarChart(
                                comparison = comp,
                                currencyCode = currencyCode
                            )
                            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${comp.planA.goal.name}: ${comp.planA.percentReached}% (${comp.planA.elapsedDays}d)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${comp.planB.goal.name}: ${comp.planB.percentReached}% (${comp.planB.elapsedDays}d)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = financeColors.income
                                )
                            }
                        }
                    }
                }

                if (comp.sharedCategoryNames.isNotEmpty()) {
                    item(key = "compare_categories") {
                        FinanceCard(contentPadding = 18.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = v114.compareCategoryChartTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                comp.sharedCategoryNames.forEach { cat ->
                                    val dA = comp.planA.categoryDeltas.firstOrNull { it.categoryName == cat }?.deltaPercent
                                    val dB = comp.planB.categoryDeltas.firstOrNull { it.categoryName == cat }?.deltaPercent
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cat,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = dA?.let { if (it > 0) "+$it%" else "$it%" } ?: "—",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Text(
                                            text = dB?.let { if (it > 0) "+$it%" else "$it%" } ?: "—",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = financeColors.income
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSelectChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else if (financeColors.isDark) {
            RichPathCardElevated
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
