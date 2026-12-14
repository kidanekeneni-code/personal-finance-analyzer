package com.keneni.finance.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.components.SimInlineBadge
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.viewmodel.NotificationsViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun NotificationsRoute(
    viewModel: NotificationsViewModel,
    onNavigateBack: () -> Unit
) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadCount.collectAsStateWithLifecycle()
    val simProfiles by viewModel.simProfiles.collectAsStateWithLifecycle()
    val activeSimId by viewModel.activeSimProfileId.collectAsStateWithLifecycle()

    NotificationsScreen(
        notifications = notifications,
        unreadCount = unreadCount,
        simProfiles = simProfiles,
        activeSimProfileId = activeSimId,
        onNavigateBack = onNavigateBack,
        onMarkAllRead = viewModel::markAllRead,
        onMarkRead = viewModel::markRead
    )
}

@Composable
fun NotificationsScreen(
    notifications: List<NotificationEntity>,
    unreadCount: Int,
    simProfiles: List<SimProfileEntity> = emptyList(),
    activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    onNavigateBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onMarkRead: (Long) -> Unit
) {
    val tokens = LocalRichPathTokens.current
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val isDark = financeColors.isDark
    val dateTimeFormatter = rememberDateTimeFormatter()

    PaynoBackground {
        Scaffold(
            containerColor = Color.Transparent
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .padding(tokens.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
                ) {
                    // Header Row (Plain background, round white back button, bold title)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDark) Color(0xFF202024) else Color(0xFFFFFFFF),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable(onClick = onNavigateBack)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = strings.backCd,
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = strings.notificationsTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val activeSim = remember(simProfiles, activeSimProfileId) {
                                simProfiles.firstOrNull { it.id == activeSimProfileId }
                            }
                            if (activeSim != null && simProfiles.size > 1) {
                                SimInlineBadge(profile = activeSim)
                            }
                            if (unreadCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = unreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (unreadCount > 0) {
                            TextButton(onClick = onMarkAllRead) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.markAllRead,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    if (notifications.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = strings.noNotificationsYet,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.noNotificationsDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                            contentPadding = PaddingValues(bottom = 90.dp)
                        ) {
                            items(notifications, key = { it.id }) { notif ->
                                val notifSim = remember(simProfiles, notif.simProfileId) {
                                    if (simProfiles.size > 1) simProfiles.firstOrNull { it.id == notif.simProfileId } else null
                                }
                                NotificationCard(
                                    notification = notif,
                                    dateTimeFormatter = dateTimeFormatter,
                                    simProfile = notifSim,
                                    onClick = {
                                        if (!notif.isRead) {
                                            onMarkRead(notif.id)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationCard(
    notification: NotificationEntity,
    dateTimeFormatter: DateTimeFormatter,
    simProfile: SimProfileEntity? = null,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val isDark = financeColors.isDark
    val timeStr = remember(notification.timestamp) {
        val instant = Instant.ofEpochMilli(notification.timestamp)
        val zdt = instant.atZone(ZoneId.systemDefault())
        zdt.format(dateTimeFormatter)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = if (notification.isRead) {
            if (isDark) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
        } else {
            if (isDark) Color(0xFF202024) else Color(0xFFEEF3F8)
        },
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = if (notification.type == "SMS") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (notification.type == "SMS") Icons.Rounded.Sms else Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (notification.type == "SMS") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (!notification.isRead) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (simProfile != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    SimInlineBadge(profile = simProfile)
                }
            }

            if (!notification.isRead) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
fun rememberDateTimeFormatter(): DateTimeFormatter {
    return remember {
        DateTimeFormatter.ofPattern("MMM d, HH:mm")
    }
}
