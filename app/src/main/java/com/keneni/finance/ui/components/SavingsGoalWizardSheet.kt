package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max

/**
 * Calm, one-screen-at-a-time 3-step Savings Goal wizard (also supports editing an existing goal).
 * Step 1: Goal name + Goal amount
 * Step 2: Target date (presets or date picker) or Open-ended + Frequency (Daily / Weekly / Monthly)
 * Step 3: Starting amount + live suggested pace preview
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalWizardSheet(
    currencyCode: String,
    existingGoal: SavingsGoalEntity? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        targetAmount: Double,
        startingAmount: Double,
        targetDateEpochMillis: Long,
        frequency: String,
        isOpenEnded: Boolean
    ) -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var step by remember { mutableIntStateOf(1) }
    var name by remember(existingGoal?.id) { mutableStateOf(existingGoal?.name ?: "") }
    var targetAmountInput by remember(existingGoal?.id) {
        mutableStateOf(
            existingGoal?.targetAmount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
        )
    }
    var isOpenEnded by remember(existingGoal?.id) { mutableStateOf(existingGoal?.isOpenEnded ?: false) }
    var targetDateMillis by remember(existingGoal?.id) {
        mutableLongStateOf(
            existingGoal?.targetDateEpochMillis
                ?: FinanceFormatters.localDateToEpochMillis(LocalDate.now().plusDays(60))
        )
    }
    var frequency by remember(existingGoal?.id) {
        mutableStateOf(existingGoal?.frequency ?: SavingsGoalEntity.FREQUENCY_WEEKLY)
    }
    var startingAmountInput by remember(existingGoal?.id) {
        mutableStateOf(
            existingGoal?.startingAmount?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedTarget = targetAmountInput.replace(",", "").trim().toDoubleOrNull() ?: 0.0
    val parsedStarting = startingAmountInput.replace(",", "").trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val today = remember { LocalDate.now() }
    val targetDate = remember(targetDateMillis) {
        Instant.ofEpochMilli(targetDateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val daysCount = ChronoUnit.DAYS.between(today, targetDate).toInt().coerceAtLeast(1)
    val toSave = (parsedTarget - parsedStarting).coerceAtLeast(0.0)

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = targetDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            val tomorrowMillis = FinanceFormatters.localDateToEpochMillis(today.plusDays(1))
                            targetDateMillis = max(picked, tomorrowMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text(strings.saveLabel) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancelLabel) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp)
                .testTag("savings_goal_wizard_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingGoal != null) v114.editPlanTitle else v114.savingPlanTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = v114.wizardStepOf(step, 3),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Quiet 3-segment step bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 1..3) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = if (i <= step) MaterialTheme.colorScheme.primary else financeColors.chartGrid,
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                    ) {}
                }
            }

            when (step) {
                1 -> {
                    Text(
                        text = v114.wizardStep1Title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(v114.goalNameLabel) },
                        placeholder = { Text(v114.goalNamePlaceholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wizard_goal_name_input")
                    )
                    OutlinedTextField(
                        value = targetAmountInput,
                        onValueChange = { targetAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(v114.goalAmountLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wizard_goal_amount_input")
                    )
                }

                2 -> {
                    Text(
                        text = v114.wizardStep2Title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v114.openEndedToggleLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = v114.openEndedToggleDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isOpenEnded,
                            onCheckedChange = { isOpenEnded = it },
                            modifier = Modifier.testTag("wizard_open_ended_switch")
                        )
                    }

                    if (!isOpenEnded) {
                        Text(
                            text = v114.targetDateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(30L to "30d", 60L to "60d", 90L to "90d", 180L to "6m").forEach { (days, label) ->
                                val presetDate = today.plusDays(days)
                                val selected = absDaysDiff(targetDate, presetDate) <= 1
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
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
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            targetDateMillis = FinanceFormatters.localDateToEpochMillis(presetDate)
                                        }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, financeColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wizard_pick_date_button")
                        ) {
                            Text(
                                text = "${FinanceFormatters.formatDate(targetDateMillis)} (${v114.daysLeftLabel(daysCount)})",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = v114.howOftenSaveLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val freqs = listOf(
                            SavingsGoalEntity.FREQUENCY_DAILY to v114.freqDaily,
                            SavingsGoalEntity.FREQUENCY_WEEKLY to v114.freqWeekly,
                            SavingsGoalEntity.FREQUENCY_MONTHLY to v114.freqMonthly
                        )
                        freqs.forEach { (key, label) ->
                            val selected = frequency == key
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
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { frequency = key }
                                    .testTag("wizard_freq_$key")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }

                3 -> {
                    Text(
                        text = v114.wizardStep3Title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = startingAmountInput,
                        onValueChange = { startingAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(v114.startingAmountLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wizard_starting_amount_input")
                    )

                    if (!isOpenEnded && parsedTarget > 0.0) {
                        val perDay = toSave / daysCount.toDouble()
                        val perWeek = toSave / max(1.0, daysCount / 7.0)
                        val perMonth = toSave / max(1.0, daysCount / 30.0)
                        val suggestedMain = when (frequency) {
                            SavingsGoalEntity.FREQUENCY_DAILY ->
                                "${FinanceFormatters.formatMoney(perDay, currencyCode)} ${v114.perDaySuffix}"
                            SavingsGoalEntity.FREQUENCY_MONTHLY ->
                                "${FinanceFormatters.formatMoney(perMonth, currencyCode)} ${v114.perMonthSuffix}"
                            else ->
                                "${FinanceFormatters.formatMoney(perWeek, currencyCode)} ${v114.perWeekSuffix}"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, financeColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = v114.suggestedPaceLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = suggestedMain,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                                Text(
                                    text = "${FinanceFormatters.formatCompactMoney(perDay, currencyCode)} ${v114.perDaySuffix}  •  " +
                                        "${FinanceFormatters.formatCompactMoney(perWeek, currencyCode)} ${v114.perWeekSuffix}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (step > 1) step-- else onDismiss() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(if (step > 1) strings.backCd else strings.cancelLabel)
                }

                val canAdvance = when (step) {
                    1 -> name.trim().isNotEmpty() && parsedTarget > 0.0
                    else -> true
                }
                Button(
                    onClick = {
                        if (step < 3) {
                            step++
                        } else {
                            onSave(
                                name.trim(),
                                parsedTarget,
                                parsedStarting,
                                targetDateMillis,
                                frequency,
                                isOpenEnded
                            )
                        }
                    },
                    enabled = canAdvance,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("wizard_next_or_save_button")
                ) {
                    Text(
                        when {
                            step < 3 -> strings.continueLabel
                            existingGoal != null -> v114.updatePlanButton
                            else -> v114.createPlanButton
                        }
                    )
                }
            }
        }
    }
}

private fun absDaysDiff(a: LocalDate, b: LocalDate): Long =
    kotlin.math.abs(ChronoUnit.DAYS.between(a, b))

/**
 * Simple dialog for logging a saving contribution separately from bank SMS transactions.
 */
@Composable
fun AddSavingsContributionDialog(
    goalName: String,
    currencyCode: String,
    onDismiss: () -> Unit,
    onAdd: (amount: Double, note: String) -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    val parsedAmount = amountInput.replace(",", "").trim().toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = v114.addSavingTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = goalName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text(v114.savingAmountLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_saving_amount_input")
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text(v114.savingNoteOptionalLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_saving_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedAmount > 0.0) {
                        onAdd(parsedAmount, noteInput.trim())
                    }
                },
                enabled = parsedAmount > 0.0,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_saving_confirm_button")
            ) {
                Text(strings.saveLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}
