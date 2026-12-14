package com.keneni.finance.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.DailySpendingLimitSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings

/**
 * Respectful v1.1.5 prompt when real income arrives while a saving plan is active:
 * "Money came in X ETB. Add some to your saving plan?"
 * Choices: Add all / Add part (enter amount) / Not now.
 */
@Composable
fun IncomeToSavingsPromptDialog(
    transaction: TransactionEntity,
    goal: SavingsGoalEntity,
    currencyCode: String,
    onAddAll: () -> Unit,
    onAddPart: (Double) -> Unit,
    onNotNow: () -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val formattedIncome = FinanceFormatters.formatMoney(transaction.amount, currencyCode)

    var showPartInput by remember(transaction.id) { mutableStateOf(false) }
    var partAmountText by remember(transaction.id) { mutableStateOf("") }
    val parsedPart = partAmountText.trim().replace(",", "").toDoubleOrNull()
    val isPartValid = parsedPart != null && parsedPart > 0.0 && parsedPart <= transaction.amount + 0.005

    AlertDialog(
        onDismissRequest = onNotNow,
        title = {
            Text(
                text = v114.incomeSavingsPromptTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = v114.incomeSavingsPromptBody(formattedIncome),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = goal.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )

                if (showPartInput) {
                    OutlinedTextField(
                        value = partAmountText,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() || it == '.' }) {
                                partAmountText = input
                            }
                        },
                        label = { Text(v114.enterPartAmountLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("income_savings_part_amount_input")
                    )
                    Button(
                        onClick = {
                            if (isPartValid && parsedPart != null) {
                                onAddPart(parsedPart)
                            }
                        },
                        enabled = isPartValid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("income_savings_confirm_part_btn")
                    ) {
                        Text(v114.confirmAddPartButton)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onAddAll,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("income_savings_add_all_btn")
                        ) {
                            Text(v114.addAllButton)
                        }
                        OutlinedButton(
                            onClick = { showPartInput = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("income_savings_add_part_btn")
                        ) {
                            Text(v114.addPartButton)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onNotNow,
                modifier = Modifier.testTag("income_savings_not_now_btn")
            ) {
                Text(
                    text = v114.notNowButton,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.testTag("income_savings_prompt_dialog")
    )
}

/**
 * Dialog allowing the user to adjust their daily spending limit manually or reset to automatic.
 */
@Composable
fun AdjustDailyLimitDialog(
    summary: DailySpendingLimitSummary,
    currencyCode: String,
    onSaveManualLimit: (Double) -> Unit,
    onResetToAuto: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    var limitText by remember(summary.dailyLimit) {
        mutableStateOf(
            if (summary.dailyLimit > 0.0) {
                String.format(java.util.Locale.US, "%.0f", summary.dailyLimit)
            } else {
                ""
            }
        )
    }
    val parsedLimit = limitText.trim().replace(",", "").toDoubleOrNull()
    val isValid = parsedLimit != null && parsedLimit > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = v114.dailyLimitDialogTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = v114.dailyLimitDialogHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (summary.autoCalculatedLimit > 0.0) {
                    Text(
                        text = "${v114.autoLimitBadge}: ${FinanceFormatters.formatMoney(summary.autoCalculatedLimit, currencyCode)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' }) {
                            limitText = input
                        }
                    },
                    label = { Text(v114.dailyLimitCardTitle) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_limit_manual_input")
                )
                if (summary.isManualOverride) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onResetToAuto,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_limit_reset_auto_btn")
                    ) {
                        Text(v114.resetToAutoLimitButton)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        if (isValid && parsedLimit != null) {
                            onSaveManualLimit(parsedLimit)
                        }
                    },
                    enabled = isValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("daily_limit_save_btn")
                ) {
                    Text(v114.saveLimitButton)
                }
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.testTag("adjust_daily_limit_dialog")
    )
}
