package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun NewAccountDetectedDialog(
    candidate: DetectedAccountCandidateEntity,
    currencyCode: String,
    simProfile: SimProfileEntity?,
    isDarkTheme: Boolean,
    onAddAsMyAccount: () -> Unit,
    onNotMine: () -> Unit,
    onLater: () -> Unit
) {
    val strings = LocalStrings.current
    val financeColors = LocalFinanceColors.current
    val detectionStrings = strings.detection
    val dateStr = remember(candidate.latestSmsDateMillis) {
        DateTimeFormatter.ofPattern("MMM d • HH:mm").format(
            Instant.ofEpochMilli(candidate.latestSmsDateMillis).atZone(ZoneId.systemDefault())
        )
    }

    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = detectionStrings.newAccountDetectedTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (simProfile != null) {
                        SimInlineBadge(profile = simProfile)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = detectionStrings.newAccountDetectedQuestion,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDarkTheme) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = candidate.suggestedName.ifBlank { candidate.rawSender },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = dateStr,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val senderMeta = buildString {
                            append("${detectionStrings.senderLabel}: ${candidate.rawSender}")
                            if (candidate.maskedAccountTail.isNotBlank()) {
                                append(" • ${candidate.maskedAccountTail}")
                            }
                        }
                        Text(
                            text = senderMeta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        candidate.detectedBalance?.let { bal ->
                            Text(
                                text = "${detectionStrings.detectedBalanceLabel}: ${FinanceFormatters.formatMoney(bal, currencyCode)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = financeColors.income
                            )
                        } ?: candidate.detectedAmount?.let { amt ->
                            Text(
                                text = "${detectionStrings.detectedAmountLabel}: ${FinanceFormatters.formatMoney(amt, currencyCode)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (candidate.sampleSnippet.isNotBlank()) {
                            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                            Text(
                                text = candidate.sampleSnippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddAsMyAccount,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("new_account_add_button")
                ) {
                    Text(detectionStrings.addAsMyAccountButton)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNotMine,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("new_account_not_mine_button")
                    ) {
                        Text(
                            text = detectionStrings.notMineButton,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onLater,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("new_account_later_button")
                    ) {
                        Text(
                            text = detectionStrings.laterButton,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        containerColor = if (isDarkTheme) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupCustomAccountDialog(
    candidate: DetectedAccountCandidateEntity,
    isDarkTheme: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveAndImport: (name: String, iconKey: String, colorHex: Long) -> Unit = { _, _, _ -> },
    simProfiles: List<SimProfileEntity> = emptyList(),
    onSaveAndImportWithSim: ((name: String, iconKey: String, colorHex: Long, targetSimProfileId: Long) -> Unit)? = null
) {
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val detectionStrings = strings.detection
    var accountName by remember(candidate.id) {
        mutableStateOf(candidate.suggestedName.ifBlank { candidate.rawSender })
    }
    var selectedIcon by remember(candidate.id) { mutableStateOf("bank") }
    var selectedColor by remember(candidate.id) { mutableLongStateOf(CustomAccountIconCatalog.colorHexes.first()) }
    var selectedSimId by remember(candidate.id) { mutableLongStateOf(candidate.simProfileId) }
    val selectableSims = remember(simProfiles) { simProfiles.filter { !it.isHidden } }

    val trimmed = accountName.trim()
    val isNameValid = trimmed.isNotEmpty() && !ReasonCategoryClassifier.isGreetingCategoryOrReason(trimmed)

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CustomProviderIcon(
                    displayName = trimmed.ifBlank { candidate.rawSender },
                    iconKey = selectedIcon,
                    colorHex = selectedColor,
                    size = 38.dp
                )
                Text(
                    text = detectionStrings.setupNewAccountTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${detectionStrings.senderLabel}: ${candidate.rawSender}" +
                        if (candidate.maskedAccountTail.isNotBlank()) " • ${candidate.maskedAccountTail}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text(detectionStrings.accountNameLabel) },
                    placeholder = { Text(detectionStrings.accountNamePlaceholder) },
                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = financeColors.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_account_name_input")
                )

                Text(
                    text = strings.iconLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomAccountIconCatalog.iconKeys.forEach { key ->
                        val selected = selectedIcon == key
                        val accent = Color(selectedColor)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accent else financeColors.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isSaving) { selectedIcon = key }
                                .testTag("setup_account_icon_$key")
                        ) {
                            Box(
                                modifier = Modifier.padding(10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = CustomAccountIconCatalog.iconFor(key),
                                    contentDescription = key,
                                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = strings.colorLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomAccountIconCatalog.colorHexes.forEach { hex ->
                        val selected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable(enabled = !isSaving) { selectedColor = hex }
                                .testTag("setup_account_color_$hex"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (selectableSims.size > 1) {
                    Text(
                        text = v114.targetSimPickerLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableSims.forEach { sim ->
                            SimProfilePill(
                                profile = sim,
                                isSelected = sim.id == selectedSimId,
                                onClick = { if (!isSaving) selectedSimId = sim.id }
                            )
                        }
                    }
                }

                Text(
                    text = detectionStrings.historyImportHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onSaveAndImportWithSim != null) {
                        onSaveAndImportWithSim(trimmed, selectedIcon, selectedColor, selectedSimId)
                    } else {
                        onSaveAndImport(trimmed, selectedIcon, selectedColor)
                    }
                },
                enabled = isNameValid && !isSaving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("setup_account_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(detectionStrings.saveAndImportButton)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (isDarkTheme) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}
