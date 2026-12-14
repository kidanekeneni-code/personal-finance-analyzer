package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.ReasonPatternLearner
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.V114Localization

/**
 * Respectful "What was this for?" dialog allowing quick chips or custom label,
 * with "Only this one" / "Always for similar" toggle and optional past match update.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReasonHintDialog(
    item: TransactionWithCategory,
    allTransactions: List<TransactionWithCategory>,
    onDismiss: () -> Unit,
    onSave: (userReason: String, applyAlways: Boolean, alsoUpdatePastIds: List<Long>) -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val tx = item.transaction

    var reasonInput by remember(tx.id) {
        mutableStateOf(
            tx.note.takeUnless {
                it.equals("Not found", ignoreCase = true) || it.isBlank()
            }.orEmpty()
        )
    }
    val draft = remember(tx.id, tx.note, tx.title, tx.paymentMethod, tx.amount, tx.counterpartyAccountMasked) {
        ReasonPatternLearner.buildPatternDraft(
            providerKey = tx.paymentMethod,
            rawSender = tx.paymentMethod,
            direction = tx.type,
            bodyPreviewOrNote = tx.note.ifBlank { tx.title },
            amount = tx.amount,
            counterpartyMasked = tx.counterpartyAccountMasked
        )
    }
    var applyAlways by remember(tx.id) { mutableStateOf(false) }

    val matchingPast = remember(draft, allTransactions, tx.id) {
        if (!draft.canSaveAsAlwaysRule) {
            emptyList()
        } else {
            val previewEntity = ReasonPatternLearner.toEntity(draft, "preview", "preview")
            ReasonPatternLearner.findMatchingPastLowConfidenceTransactions(
                pattern = previewEntity,
                transactions = allTransactions,
                excludeTransactionId = tx.id
            )
        }
    }
    var alsoUpdatePast by remember(tx.id, matchingPast.size) {
        mutableStateOf(matchingPast.isNotEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = v114.whatWasThisForTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = v114.whatWasThisForSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = v114.quickReasonChipsLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    V114Localization.quickReasonChips.forEach { chip ->
                        val selected = reasonInput.trim().equals(chip, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else if (financeColors.isDark) {
                                RichPathCardElevated
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { reasonInput = chip }
                                .testTag("reason_hint_chip_${chip.lowercase()}")
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    placeholder = { Text(v114.customReasonPlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = financeColors.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reason_hint_input")
                )

                // Only this one vs Always toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScopeChoicePill(
                        label = v114.applyOnlyThisOne,
                        selected = !applyAlways,
                        enabled = true,
                        onClick = { applyAlways = false },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reason_hint_only_this")
                    )
                    ScopeChoicePill(
                        label = v114.applyAlwaysRule,
                        selected = applyAlways,
                        enabled = draft.canSaveAsAlwaysRule,
                        onClick = { if (draft.canSaveAsAlwaysRule) applyAlways = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reason_hint_always")
                    )
                }

                if (!draft.canSaveAsAlwaysRule) {
                    Text(
                        text = v114.alwaysRuleNeedsDetailsNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (applyAlways && matchingPast.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { alsoUpdatePast = !alsoUpdatePast }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoUpdatePast,
                            onCheckedChange = { alsoUpdatePast = it },
                            modifier = Modifier.testTag("reason_hint_update_past_checkbox")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = v114.alsoUpdatePastTxsLabel(matchingPast.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = reasonInput.trim()
                    if (trimmed.isNotEmpty()) {
                        val pastIds = if (applyAlways && alsoUpdatePast) {
                            matchingPast.map { it.transaction.id }
                        } else {
                            emptyList()
                        }
                        onSave(trimmed, applyAlways && draft.canSaveAsAlwaysRule, pastIds)
                    }
                },
                enabled = reasonInput.trim().isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("reason_hint_save_button")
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

@Composable
private fun ScopeChoicePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            !enabled -> Color.Transparent
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            financeColors.isDark -> RichPathCardElevated
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = if (selected && enabled) 1.5.dp else 1.dp,
            color = if (selected && enabled) MaterialTheme.colorScheme.primary else financeColors.cardBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
}

/**
 * Destructive options dialog for deleting a SIM profile:
 * Delete data / Move data then delete (choose target SIM) / Cancel.
 */
@Composable
fun DeleteSimConfirmationDialog(
    profile: SimProfileEntity,
    allProfiles: List<SimProfileEntity>,
    onDismiss: () -> Unit,
    onDeleteData: () -> Unit,
    onMoveDataThenDelete: (targetSimId: Long) -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val moveTargets = remember(allProfiles, profile.id) {
        allProfiles.filter { it.id != profile.id }
    }
    var pickingTarget by remember { mutableStateOf(false) }

    if (pickingTarget) {
        MoveToSimDialog(
            title = v114.moveDataThenDeleteButton,
            profiles = allProfiles,
            currentSimProfileId = profile.id,
            onDismiss = { pickingTarget = false },
            onSelectSim = { targetId ->
                pickingTarget = false
                onMoveDataThenDelete(targetId)
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = financeColors.expense,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "${v114.deleteSimTitle} (${profile.name})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = v114.deleteSimBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (moveTargets.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { pickingTarget = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_sim_move_then_delete_button")
                    ) {
                        Text(
                            text = v114.moveDataThenDeleteButton,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Button(
                    onClick = onDeleteData,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = financeColors.expense,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_sim_delete_data_button")
                ) {
                    Text(v114.deleteDataOnlyButton)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

/**
 * Destructive options dialog for deleting a bank account card:
 * Delete card & data / Remove card only / Move to another SIM / Cancel.
 */
@Composable
fun DeleteAccountCardDialog(
    accountDisplayName: String,
    canMoveToOtherSim: Boolean,
    onDismiss: () -> Unit,
    onDeleteCardAndData: () -> Unit,
    onRemoveCardKeepData: () -> Unit,
    onMoveAccountToOtherSim: () -> Unit
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${v114.deleteAccountTitle} ($accountDisplayName)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = v114.deleteAccountBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (canMoveToOtherSim) {
                    OutlinedButton(
                        onClick = onMoveAccountToOtherSim,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_move_sim_button")
                    ) {
                        Text(strings.sim.moveAccountToSim, color = MaterialTheme.colorScheme.primary)
                    }
                }
                OutlinedButton(
                    onClick = onRemoveCardKeepData,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_account_keep_data_button")
                ) {
                    Text(v114.removeCardKeepTxsButton, color = MaterialTheme.colorScheme.onSurface)
                }
                Button(
                    onClick = onDeleteCardAndData,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = financeColors.expense,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_account_delete_all_button")
                ) {
                    Text(v114.deleteCardAndTxsButton)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
fun SimReinsertionMergeDialog(
    oldProfile: SimProfileEntity,
    newProfile: SimProfileEntity,
    onMerge: () -> Unit,
    onKeepSeparate: () -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    AlertDialog(
        onDismissRequest = onKeepSeparate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SimCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = v114.simReinsertedTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = v114.simReinsertedBody(oldProfile.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                Text(
                    text = "${oldProfile.name} ← ${newProfile.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onMerge,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("sim_reinsertion_merge_button")
            ) {
                Text(v114.mergeIntoPreviousSimButton)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepSeparate,
                modifier = Modifier.testTag("sim_reinsertion_separate_button")
            ) {
                Text(v114.keepAsSeparateSimButton, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}
