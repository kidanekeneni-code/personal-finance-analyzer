package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.LocalV117Strings

import android.os.Build

/**
 * Settings section for Live SMS Reason Verification Popup & Android Overlay fallback honesty.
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
    onRequestNotificationPermission: () -> Unit = {}
) {
    val v117 = LocalV117Strings.current
    val financeColors = LocalFinanceColors.current

    FinanceCard(contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleVerifyPopupEnabled(!verifyPopupEnabled) }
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
                        text = v117.verifyPopupEnabledTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = v117.verifyPopupEnabledDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = verifyPopupEnabled,
                    onCheckedChange = onToggleVerifyPopupEnabled,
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

                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleOverlayEnabled(!verifyPopupOverlayEnabled) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = v117.verifyPopupOverlayTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = v117.verifyPopupOverlayDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = verifyPopupOverlayEnabled,
                        onCheckedChange = onToggleOverlayEnabled,
                        modifier = Modifier.testTag("settings_verify_overlay_switch")
                    )
                }

                if (verifyPopupOverlayEnabled) {
                    Text(
                        text = if (canDrawOverlays) {
                            v117.verifyPopupOverlayPermissionGranted
                        } else {
                            v117.verifyPopupOverlayPermissionMissing
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (canDrawOverlays) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("verify_overlay_permission_status")
                    )
                    if (!canDrawOverlays) {
                        Text(
                            text = v117.verifyPopupOverlayFallbackNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenOverlaySettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_overlay_open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(v117.verifyPopupOverlayOpenSettings)
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                    Text(
                        text = v117.verifyPopupNotificationMissing,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("verify_notification_permission_missing")
                    )
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_notification_allow_button")
                    ) {
                        Text(v117.verifyPopupNotificationAllowButton)
                    }
                }
            }
        }
    }
}
