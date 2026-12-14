package com.keneni.finance.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.sms.SimBadgePalette
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings

object SimIconMapper {
    fun iconFor(iconKey: String?): ImageVector = when (iconKey) {
        "person" -> Icons.Rounded.Person
        "work" -> Icons.Rounded.Work
        "shield" -> Icons.Rounded.Shield
        "phone" -> Icons.Rounded.PhoneAndroid
        else -> Icons.Rounded.SimCard
    }
}

fun formatSimDisplaySubtitle(profile: SimProfileEntity): String {
    val parts = buildList {
        profile.carrierName?.takeIf { it.isNotBlank() }?.let { add(it) }
        profile.maskedNumber?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    return parts.joinToString(" • ")
}

@Composable
fun SimProfilePill(
    profile: SimProfileEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val accent = Color(profile.colorHex)
    val selectedBg = if (financeColors.isDark) Color(0xFF26262A) else accent.copy(alpha = 0.14f)
    val unselectedBg = if (financeColors.isDark) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val borderColor = if (isSelected) accent else financeColors.cardBorder

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) selectedBg else unselectedBg,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isSelected && !financeColors.isDark) 2.dp else 0.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("sim_chip_${profile.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Icon(
                imageVector = SimIconMapper.iconFor(profile.iconKey),
                contentDescription = null,
                tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = profile.name,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            profile.maskedNumber?.takeIf { it.isNotBlank() }?.let { masked ->
                Text(
                    text = masked,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun SimInlineBadge(
    profile: SimProfileEntity,
    modifier: Modifier = Modifier
) {
    val accent = Color(profile.colorHex)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = SimIconMapper.iconFor(profile.iconKey),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = profile.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MoveToSimDialog(
    title: String,
    profiles: List<SimProfileEntity>,
    currentSimProfileId: Long,
    onDismiss: () -> Unit,
    onSelectSim: (Long) -> Unit
) {
    val strings = LocalStrings.current
    val financeColors = LocalFinanceColors.current
    val targets = remember(profiles, currentSimProfileId) {
        profiles.filter { it.id != currentSimProfileId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.sim.chooseTargetSim,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                targets.forEach { sim ->
                    val accent = Color(sim.colorHex)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectSim(sim.id)
                                onDismiss()
                            }
                            .testTag("move_to_sim_option_${sim.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, financeColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.16f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = SimIconMapper.iconFor(sim.iconKey),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sim.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val subtitle = formatSimDisplaySubtitle(sim)
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (sim.isHidden) {
                                Text(
                                    text = strings.sim.hiddenBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelLabel)
            }
        },
        containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
fun NewSimDetectedDialog(
    profile: SimProfileEntity,
    isDarkTheme: Boolean,
    onSaveName: (String) -> Unit,
    onSkip: () -> Unit
) {
    val strings = LocalStrings.current
    var nameInput by remember(profile.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onSkip,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val accent = Color(profile.colorHex)
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = SimIconMapper.iconFor(profile.iconKey),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = strings.sim.newSimDetectedTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.sim.newSimDetectedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val infoLine = formatSimDisplaySubtitle(profile)
                if (infoLine.isNotBlank()) {
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(strings.sim.nameThisSimLabel) },
                    placeholder = { Text(profile.name) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_sim_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveName(nameInput.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("new_sim_save_button")
            ) {
                Text(strings.sim.keepSeparateButton)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.testTag("new_sim_skip_button")
            ) {
                Text(strings.skipLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = if (isDarkTheme) RichPathSurface else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimManagerOverlay(
    profiles: List<SimProfileEntity>,
    accountCounts: Map<Long, Int>,
    transactionCounts: Map<Long, Int>,
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    onUpdateSimProfile: (Long, String, Long, String) -> Unit,
    onSetSimHidden: (Long, Boolean) -> Unit,
    onSetDefaultSim: (Long) -> Unit,
    onDeleteSimAndData: ((Long) -> Unit)? = null,
    onMoveSimDataAndDelete: ((Long, Long) -> Unit)? = null
) {
    BackHandler { onNavigateBack() }

    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val tokens = LocalRichPathTokens.current
    val financeColors = LocalFinanceColors.current
    var editingProfile by remember { mutableStateOf<SimProfileEntity?>(null) }
    var deletingProfile by remember { mutableStateOf<SimProfileEntity?>(null) }

    deletingProfile?.let { target ->
        DeleteSimConfirmationDialog(
            profile = target,
            allProfiles = profiles,
            onDismiss = { deletingProfile = null },
            onDeleteData = {
                deletingProfile = null
                onDeleteSimAndData?.invoke(target.id)
            },
            onMoveDataThenDelete = { destinationSimId ->
                deletingProfile = null
                onMoveSimDataAndDelete?.invoke(target.id, destinationSimId)
            }
        )
    }

    editingProfile?.let { profile ->
        var nameInput by remember(profile.id) { mutableStateOf(profile.name) }
        var selectedColor by remember(profile.id) { mutableLongStateOf(profile.colorHex) }
        var selectedIcon by remember(profile.id) { mutableStateOf(profile.iconKey) }
        var isHidden by remember(profile.id) { mutableStateOf(profile.isHidden) }

        AlertDialog(
            onDismissRequest = { editingProfile = null },
            title = {
                Text(
                    text = strings.sim.editSimTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(strings.sim.simNameLabel) },
                        placeholder = { Text(strings.sim.simNamePlaceholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_sim_name_input")
                    )

                    Text(
                        text = strings.colorLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimBadgePalette.colors.forEach { hex ->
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
                                    .clickable { selectedColor = hex }
                                    .testTag("sim_color_$hex"),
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

                    Text(
                        text = strings.iconLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimBadgePalette.iconKeys.forEach { key ->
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
                                    .clickable { selectedIcon = key }
                                    .testTag("sim_icon_$key")
                            ) {
                                Box(
                                    modifier = Modifier.padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = SimIconMapper.iconFor(key),
                                        contentDescription = key,
                                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!profile.isDefault) {
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.sim.hideFromHomeSwitch,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.sim.hideFromHomeDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isHidden,
                                onCheckedChange = { isHidden = it },
                                modifier = Modifier.testTag("sim_hidden_switch")
                            )
                        }

                        if (!profile.isUnknownBucket) {
                            OutlinedButton(
                                onClick = {
                                    onSetDefaultSim(profile.id)
                                    editingProfile = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sim_set_main_button")
                            ) {
                                Text(strings.sim.setAsMainSim)
                            }
                        }
                    }

                    if (profiles.size > 1 && onDeleteSimAndData != null && onMoveSimDataAndDelete != null) {
                        OutlinedButton(
                            onClick = {
                                editingProfile = null
                                deletingProfile = profile
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_delete_profile_button")
                        ) {
                            Text(v114.deleteSimButton, color = financeColors.expense)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = nameInput.trim().ifBlank { profile.name }
                        onUpdateSimProfile(profile.id, trimmed, selectedColor, selectedIcon)
                        if (!profile.isDefault && isHidden != profile.isHidden) {
                            onSetSimHidden(profile.id, isHidden)
                        }
                        editingProfile = null
                    },
                    modifier = Modifier.testTag("edit_sim_save_button")
                ) {
                    Text(strings.saveLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }) {
                    Text(strings.cancelLabel)
                }
            },
            containerColor = if (isDarkTheme) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("sim_manager_screen"),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                item(key = "sim_manager_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sim_manager_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.sim.manageSimTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = strings.sim.manageSimSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(profiles, key = { it.id }) { profile ->
                    val accent = Color(profile.colorHex)
                    val accCount = accountCounts[profile.id] ?: 0
                    val txCount = transactionCounts[profile.id] ?: 0
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { editingProfile = profile }
                                .testTag("sim_manager_row_${profile.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.16f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = SimIconMapper.iconFor(profile.iconKey),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (profile.isDefault) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = strings.sim.mainBadge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (profile.isRemovedFromDevice) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = financeColors.warningContainer
                                        ) {
                                            Text(
                                                text = v114.simRemovedBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = financeColors.warning,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (profile.isHidden) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.VisibilityOff,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = strings.sim.hiddenBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                val sub = formatSimDisplaySubtitle(profile)
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$accCount ${strings.myAccounts.lowercase()} • ${strings.entriesCountText(txCount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.editLabel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                item(key = "sim_manager_limits_note") {
                    FinanceCard(contentPadding = 16.dp) {
                        Text(
                            text = strings.sim.simPermissionHonestyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
