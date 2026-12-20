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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.sms.ReasonPatternLearner
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.V117Localization

/**
 * Modal dialog wrapper used inside Home (`DashboardScreen`) to verify queued transaction reasons.
 */
@Composable
fun VerifyReasonDialog(
    queue: List<VerifyReasonQueueEntity>,
    currencyCode: String,
    isDarkTheme: Boolean,
    onConfirmReason: (transactionId: Long, reason: String, applyAlways: Boolean) -> Unit,
    onLater: (queueId: Long) -> Unit,
    onDismissAll: () -> Unit = {}
) {
    val head = queue.firstOrNull() ?: return
    Dialog(
        onDismissRequest = onDismissAll,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        VerifyReasonCardContent(
            item = head,
            queueIndex = 1,
            queueTotal = queue.size,
            currencyCode = currencyCode,
            isDarkTheme = isDarkTheme,
            isLockedRedacted = false,
            onConfirmReason = { reason, applyAlways ->
                onConfirmReason(head.transactionId, reason, applyAlways)
            },
            onLater = { onLater(head.id) },
            onUnlockToVerify = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerifyReasonCardContent(
    item: VerifyReasonQueueEntity,
    queueIndex: Int,
    queueTotal: Int,
    currencyCode: String,
    isDarkTheme: Boolean,
    isLockedRedacted: Boolean,
    onConfirmReason: (reason: String, applyAlways: Boolean) -> Unit,
    onLater: () -> Unit,
    onUnlockToVerify: () -> Unit,
    modifier: Modifier = Modifier,
    accountBalance: Double? = null,
    isTestPreview: Boolean = false,
    preservationWarning: String? = null
) {
    val v117 = LocalV117Strings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current

    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else MaterialTheme.colorScheme.surface
    val borderColor = financeColors.cardBorder

    if (isLockedRedacted) {
        Surface(
            modifier = modifier.testTag("verify_reason_locked_card"),
            shape = RoundedCornerShape(24.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = v117.verifyPopupLockedTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = v117.verifyPopupLockedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onLater,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("verify_reason_locked_later_button")
                    ) {
                        Text(v117.verifyPopupLaterButton)
                    }
                    Button(
                        onClick = onUnlockToVerify,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("verify_reason_unlock_button")
                    ) {
                        Text(v117.verifyPopupUnlockButton)
                    }
                }
            }
        }
        return
    }

    var reasonInput by remember(item.id) { mutableStateOf(item.detectedReason) }
    var applyAlways by remember(item.id) { mutableStateOf(false) }

    val draft = remember(item.id) {
        ReasonPatternLearner.buildPatternDraft(
            providerKey = item.senderKey,
            rawSender = item.bankDisplayName,
            direction = if (item.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE,
            bodyPreviewOrNote = item.bodyPreview.ifBlank { item.detectedReason },
            amount = item.amount,
            counterpartyMasked = item.counterpartyMasked
        )
    }

    Surface(
        modifier = modifier.testTag("verify_reason_card"),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Queue count + Bank / SIM badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = v117.verifyPopupTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (queueTotal > 1) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = v117.verifyPopupQueueCounter(queueIndex, queueTotal),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (isTestPreview) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("verify_reason_test_badge")
                ) {
                    Text(
                        text = v117.popupTestPreviewBanner,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Bank + SIM pill (distinct warning if friend / secondary SIM)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = item.bankDisplayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (item.isFriendOrSecondarySim) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    } else {
                        financeColors.cardBorder.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.testTag("verify_reason_sim_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = if (item.isFriendOrSecondarySim) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (item.isFriendOrSecondarySim) {
                                v117.verifyPopupFriendSimWarning(item.simName)
                            } else {
                                item.simName
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.isFriendOrSecondarySim) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Amount + Date/Time
            val sign = if (item.isIncoming) "+" else "-"
            val amountColor = if (item.isIncoming) financeColors.income else financeColors.expense
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$sign${FinanceFormatters.formatMoney(item.amount, currencyCode)}",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = amountColor,
                    modifier = Modifier.testTag("verify_reason_amount_text")
                )
                if (accountBalance != null && accountBalance.isFinite()) {
                    Text(
                        text = v117.popupBalanceLabel(FinanceFormatters.formatMoney(accountBalance, currencyCode)),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("verify_reason_balance_text")
                    )
                }
                Text(
                    text = AccountBalanceCalculator.formatBalanceSourceDate(item.dateEpochMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!preservationWarning.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verify_reason_preservation_warning")
                ) {
                    Text(
                        text = preservationWarning,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Editable reason input (pre-filled name-only)
            OutlinedTextField(
                value = reasonInput,
                onValueChange = { reasonInput = it },
                label = { Text(v117.verifyPopupReasonLabel) },
                placeholder = { Text(v114.customReasonPlaceholder) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = borderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verify_reason_input")
            )

            // Quick chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V117Localization.quickVerifyChips.forEach { chipLabel ->
                    val selected = reasonInput.trim().equals(chipLabel, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else borderColor
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { reasonInput = chipLabel }
                            .testTag("verify_chip_${chipLabel.lowercase()}")
                    ) {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Rule choice: Only this one vs Always for similar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (!applyAlways) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (!applyAlways) MaterialTheme.colorScheme.primary else borderColor
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { applyAlways = false }
                        .testTag("verify_rule_this_only")
                ) {
                    Text(
                        text = v114.applyOnlyThisOne,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (!applyAlways) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }

                if (draft.canSaveAsAlwaysRule) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (applyAlways) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (applyAlways) MaterialTheme.colorScheme.primary else borderColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { applyAlways = true }
                            .testTag("verify_rule_always")
                    ) {
                        Text(
                            text = v114.applyAlwaysRule,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (applyAlways) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Actions: Later + Confirm reason
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onLater,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("verify_reason_later_button")
                ) {
                    Text(
                        text = v117.verifyPopupLaterButton,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        val chosen = reasonInput.trim()
                        if (chosen.isNotEmpty()) {
                            onConfirmReason(chosen, applyAlways)
                        }
                    },
                    enabled = reasonInput.trim().isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("verify_reason_confirm_button")
                ) {
                    Text(v117.verifyPopupConfirmButton)
                }
            }
        }
    }
}
