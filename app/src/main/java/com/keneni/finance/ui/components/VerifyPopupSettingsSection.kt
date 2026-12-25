package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.security.PopupTemplate
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.sms.VerifyReasonPopupActivity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.LocalV117Strings
import java.text.DateFormat
import java.util.Date

/**
 * Settings "Popup" section for v1.2.0 immediate incoming transaction prompts:
 * - Toggle "Popup for every transaction" (default ON)
 * - Status + Grant buttons for SMS, Notifications, Overlay, and Full-screen intent (Android 14+)
 * - "Test popup now" button opening VerifyReasonPopupActivity in safe non-saving preview mode
 * - Live SMS diagnostics readout
 */
@Composable
fun VerifyPopupSettingsSection(
    verifyPopupEnabled: Boolean,
    verifyPopupMode: VerifyPopupMode,
    verifyPopupOverlayEnabled: Boolean,
    canDrawOverlays: Boolean,
    onToggleVerifyPopupEnabled: (Boolean) -> Unit,
    onSelectVerifyPopupMode: (VerifyPopupMode) -> Unit,
    onToggleOverlayEnabled: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    hasNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    hasSmsPermission: Boolean = false,
    onRequestSmsPermission: () -> Unit = {},
    canUseFullScreenIntent: Boolean = true,
    onOpenFullScreenIntentSettings: () -> Unit = {},
    onTestPopupNow: () -> Unit = {},
    lastLiveSmsEpochMillis: Long = 0L,
    lastLiveSmsSender: String = "",
    lastLiveSmsClassification: String = "",
    lastLiveSmsPopupShown: Boolean = false,
    lastLiveSmsPopupReason: String = "",
    selectedTemplate: PopupTemplate = PopupTemplate.DEFAULT,
    onSelectTemplate: (PopupTemplate) -> Unit = {},
    onTestTemplate: (PopupTemplate) -> Unit = {},
    isDarkTheme: Boolean = true,
    currencyCode: String = "ETB"
) {
    val v117 = LocalV117Strings.current
    val financeColors = LocalFinanceColors.current
    val isEveryTxActive = verifyPopupEnabled && verifyPopupMode == VerifyPopupMode.EVERY_TRANSACTION

    FinanceCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        val turnOn = !isEveryTxActive
                        onToggleVerifyPopupEnabled(turnOn)
                        if (turnOn) {
                            onSelectVerifyPopupMode(VerifyPopupMode.EVERY_TRANSACTION)
                            if (!verifyPopupOverlayEnabled) onToggleOverlayEnabled(true)
                        }
                    }
                    .padding(vertical = 4.dp)
                    .testTag("settings_verify_popup_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = v117.popupForEveryTxTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = v117.popupForEveryTxDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = isEveryTxActive,
                    onCheckedChange = { checked ->
                        onToggleVerifyPopupEnabled(checked)
                        if (checked) {
                            onSelectVerifyPopupMode(VerifyPopupMode.EVERY_TRANSACTION)
                            if (!verifyPopupOverlayEnabled) onToggleOverlayEnabled(true)
                        }
                    },
                    modifier = Modifier.testTag("settings_verify_popup_switch")
                )
            }

            if (verifyPopupEnabled) {
                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                Text(
                    text = v117.verifyPopupModeLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        VerifyPopupMode.EVERY_TRANSACTION to v117.verifyPopupModeEvery,
                        VerifyPopupMode.UNSURE_ONLY to v117.verifyPopupModeUnsure
                    ).forEach { (mode, label) ->
                        val selected = mode == verifyPopupMode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectVerifyPopupMode(mode) }
                                .testTag("verify_popup_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))

            // v1.2.2 Popup Template Selector + Live Mini Preview + Per-Template Test
            PopupTemplateSelectorBlock(
                selectedTemplate = selectedTemplate,
                onSelectTemplate = onSelectTemplate,
                onTestTemplate = onTestTemplate,
                isDarkTheme = isDarkTheme,
                currencyCode = currencyCode
            )

            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))

            Text(
                text = v117.popupPermissionsHeader,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            PopupPermissionStatusRow(
                label = v117.popupPermSmsLabel,
                isGranted = hasSmsPermission,
                grantedText = v117.popupPermGranted,
                missingText = v117.popupPermMissing,
                grantButtonText = v117.popupPermGrantButton,
                onGrant = onRequestSmsPermission,
                rowTag = "popup_perm_sms_row",
                buttonTag = "popup_perm_sms_grant_button"
            )
            PopupPermissionStatusRow(
                label = v117.popupPermNotificationsLabel,
                isGranted = hasNotificationPermission,
                grantedText = v117.popupPermGranted,
                missingText = v117.popupPermMissing,
                grantButtonText = v117.popupPermGrantButton,
                onGrant = onRequestNotificationPermission,
                rowTag = "popup_perm_notif_row",
                buttonTag = "verify_notification_allow_button"
            )
            PopupPermissionStatusRow(
                label = v117.popupPermOverlayLabel,
                isGranted = canDrawOverlays,
                grantedText = v117.popupPermGranted,
                missingText = v117.popupPermMissing,
                grantButtonText = v117.popupPermGrantButton,
                onGrant = onOpenOverlaySettings,
                rowTag = "popup_perm_overlay_row",
                buttonTag = "verify_overlay_open_settings_button"
            )
            PopupPermissionStatusRow(
                label = v117.popupPermFullScreenLabel,
                isGranted = canUseFullScreenIntent,
                grantedText = v117.popupPermGranted,
                missingText = v117.popupPermMissing,
                grantButtonText = v117.popupPermGrantButton,
                onGrant = onOpenFullScreenIntentSettings,
                rowTag = "popup_perm_fullscreen_row",
                buttonTag = "popup_perm_fullscreen_grant_button"
            )
            Text(
                text = v117.popupFullScreenGuide,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onTestPopupNow,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_test_popup_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(v117.popupTestNowButton)
            }

            HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))

            // Live SMS popup diagnostics box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_live_popup_diagnostics_box")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = v117.popupLiveDiagHeader,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (lastLiveSmsEpochMillis <= 0L) {
                        Text(
                            text = v117.popupLiveDiagNone,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val formattedTime = DateFormat.getDateTimeInstance(
                            DateFormat.SHORT,
                            DateFormat.MEDIUM
                        ).format(Date(lastLiveSmsEpochMillis))
                        Text(
                            text = v117.popupLiveDiagLastTime(formattedTime),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = v117.popupLiveDiagSender(lastLiveSmsSender.ifBlank { "—" }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = v117.popupLiveDiagClass(lastLiveSmsClassification.ifBlank { "—" }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = v117.popupLiveDiagShown(lastLiveSmsPopupShown),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (lastLiveSmsPopupShown) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (lastLiveSmsPopupReason.isNotBlank()) {
                            Text(
                                text = v117.popupLiveDiagReason(lastLiveSmsPopupReason),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupPermissionStatusRow(
    label: String,
    isGranted: Boolean,
    grantedText: String,
    missingText: String,
    grantButtonText: String,
    onGrant: () -> Unit,
    rowTag: String,
    buttonTag: String
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(rowTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = if (isGranted) grantedText else missingText,
                tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isGranted) grantedText else missingText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isGranted) {
                OutlinedButton(
                    onClick = onGrant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(buttonTag)
                ) {
                    Text(
                        text = grantButtonText,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun PopupTemplateSelectorBlock(
    selectedTemplate: PopupTemplate,
    onSelectTemplate: (PopupTemplate) -> Unit,
    onTestTemplate: (PopupTemplate) -> Unit,
    isDarkTheme: Boolean,
    currencyCode: String
) {
    val v117 = LocalV117Strings.current
    val financeColors = LocalFinanceColors.current
    val sampleItem = remember { VerifyReasonPopupActivity.buildSampleTestItem() }
    val previewStyle = remember(selectedTemplate, isDarkTheme) {
        resolvePopupTemplateStyle(selectedTemplate, isDarkTheme, isIncoming = sampleItem.isIncoming)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = v117.popupTemplateSectionTitle,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = v117.popupTemplateSectionDesc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PopupTemplate.entries.forEach { template ->
                val isSelected = template == selectedTemplate
                val swatchStyle = remember(template, isDarkTheme) {
                    resolvePopupTemplateStyle(template, isDarkTheme, isIncoming = true)
                }
                val displayLabel = if (template == PopupTemplate.DEFAULT) {
                    "${template.displayName} ${v117.popupTemplateDefaultSuffix}"
                } else {
                    template.displayName
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        Color.Transparent
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else financeColors.cardBorder.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTemplate(template) }
                        .testTag("popup_template_option_${template.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectTemplate(template) }
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(swatchStyle.accent)
                                .border(1.dp, financeColors.cardBorder, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onTestTemplate(template) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("popup_template_test_${template.name.lowercase()}")
                        ) {
                            Text(
                                text = v117.popupTemplateTestShortButton,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        }

        // Live mini preview of the selected template (strictly non-saving)
        val previewBackdrop = when (selectedTemplate) {
            PopupTemplate.GLASS_MORPHISM -> Color(0xFF0A0B14)
            PopupTemplate.CYBER_WIRE -> if (isDarkTheme) Color(0xFF07080D) else Color(0xFFE5E7EB)
            PopupTemplate.HOLO_GRID -> if (isDarkTheme) Color(0xFF0C1219) else Color(0xFFE2E8F0)
            PopupTemplate.AURORA_RIBBON -> if (isDarkTheme) Color(0xFF101018) else Color(0xFFEEF2FF)
            PopupTemplate.DAYLIGHT_FROST -> if (isDarkTheme) Color(0xFF111827) else Color(0xFFE2E8F0)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(previewBackdrop)
                .border(1.dp, financeColors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("popup_template_live_preview"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = v117.popupTemplatePreviewLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selectedTemplate == PopupTemplate.GLASS_MORPHISM || isDarkTheme) {
                    Color(0xFFB8C0D6)
                } else {
                    previewStyle.balanceTextColor
                }
            )
            VerifyReasonCardContent(
                item = sampleItem,
                queueIndex = 1,
                queueTotal = 1,
                currencyCode = currencyCode,
                isDarkTheme = isDarkTheme,
                isLockedRedacted = false,
                accountBalance = VerifyReasonPopupActivity.SAMPLE_TEST_BALANCE,
                isTestPreview = true,
                template = selectedTemplate,
                isInlinePreview = true,
                onConfirmReason = { _, _ -> },
                onLater = {},
                onUnlockToVerify = {},
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


