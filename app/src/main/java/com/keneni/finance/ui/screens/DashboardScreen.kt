package com.keneni.finance.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.PendingSmsNoticeBanner
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    unreadNotificationCount: Int = 0,
    isDarkTheme: Boolean = true,
    onNavigateToActivity: () -> Unit,
    onNavigateToStatistics: () -> Unit = {},
    onNavigateToSettings: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectAccount: (SmsBankSender) -> Unit,
    onSelectTotal: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    fun checkReadSmsGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

    // Synchronous permission check on frame 1 so the prompt never flashes if already granted.
    var hasSmsPermission by remember { mutableStateOf(checkReadSmsGranted()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = checkReadSmsGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val readGranted = permissions[Manifest.permission.READ_SMS] == true
        hasSmsPermission = readGranted
        if (readGranted) {
            viewModel.onSmsPermissionGranted(context)
            viewModel.loadAccountHistory(context)
        } else {
            viewModel.dismissSmsPermissionPrompt()
        }
    }

    LaunchedEffect(hasSmsPermission, uiState.isPreferencesLoaded, uiState.hasPromptedSmsPermissions) {
        if (hasSmsPermission) {
            if (uiState.isPreferencesLoaded && !uiState.hasPromptedSmsPermissions) {
                viewModel.dismissSmsPermissionPrompt()
            }
            viewModel.refreshBalances(context)
            viewModel.loadAccountHistory(context)
        }
    }

    DashboardScreen(
        uiState = uiState,
        hasSmsPermission = hasSmsPermission,
        unreadNotificationCount = unreadNotificationCount,
        isDarkTheme = isDarkTheme,
        onRequestSmsPermission = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_SMS,
                    Manifest.permission.RECEIVE_SMS
                )
            )
        },
        onDismissSmsPermissionPrompt = viewModel::dismissSmsPermissionPrompt,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onNavigateToActivity = onNavigateToActivity,
        onNavigateToStatistics = onNavigateToStatistics,
        onNavigateToSettings = onNavigateToSettings,
        onNavigateToNotifications = onNavigateToNotifications,
        onToggleTheme = onToggleTheme,
        onSelectAccount = onSelectAccount,
        onSelectTotal = onSelectTotal
    )
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    hasSmsPermission: Boolean = false,
    unreadNotificationCount: Int = 0,
    isDarkTheme: Boolean = true,
    onRequestSmsPermission: () -> Unit = {},
    onDismissSmsPermissionPrompt: () -> Unit = {},
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    onNavigateToActivity: () -> Unit = {},
    onNavigateToStatistics: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onSelectAccount: (SmsBankSender) -> Unit = {},
    onSelectTotal: () -> Unit = {}
) {
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    val latestTransactions = remember(uiState.recentTransactions) {
        uiState.recentTransactions.take(3)
    }

    // Post-onboarding SMS Explanation Dialog — strictly gated by loaded prefs + real permission state.
    if (
        StartupPromptGate.shouldShowSmsPermissionDialog(
            isPreferencesLoaded = uiState.isPreferencesLoaded,
            hasSmsPermission = hasSmsPermission,
            hasPromptedSmsPermissions = uiState.hasPromptedSmsPermissions
        )
    ) {
        AlertDialog(
            onDismissRequest = onDismissSmsPermissionPrompt,
            title = {
                Text(
                    text = "Read Bank Messages?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Keneni Finance can detect your bank and Telebirr balances automatically from your phone's SMS messages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• Reads CBE, Awash, Bank of Abyssinia, and Telebirr alerts locally\n• 100% offline — zero data uploaded, ever\n• Optional — manual transaction entry always works",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissSmsPermissionPrompt()
                        onRequestSmsPermission()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("sms_dialog_allow_button")
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSmsPermissionPrompt,
                    modifier = Modifier.testTag("sms_dialog_not_now_button")
                ) {
                    Text(
                        "Not now",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            containerColor = if (LocalFinanceColors.current.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (editingTransaction != null) {
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = editingTransaction,
            onDismiss = { editingTransaction = null },
            onSave = { tx ->
                onSaveTransaction(tx)
                editingTransaction = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
                editingTransaction = null
            }
        )
    }

    selectedDetailItem?.let { item ->
        TransactionDetailSheet(
            item = item,
            currencyCode = uiState.currencyCode,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 22.dp,
                    end = 22.dp,
                    top = 16.dp,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                // 1. TOP ROW: Avatar + Greeting + Keneni + Notification Bell + Theme Toggle
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(48.dp),
                                shape = CircleShape,
                                color = if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "K",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDarkTheme) Color(0xFF60A5FA) else Color(0xFF1B2A4A)
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Welcome back",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Keneni",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Notifications Bell with Badge
                            Box {
                                IconButton(
                                    onClick = onNavigateToNotifications,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (isDarkTheme) Color(0xFF1E293B).copy(alpha = 0.6f) else Color(0xFFFFFFFF))
                                        .testTag("home_notifications_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = "Notifications",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (unreadNotificationCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 4.dp, end = 4.dp)
                                            .size(16.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                }
                            }

                            // Theme Toggle (Sun / Moon)
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (isDarkTheme) Color(0xFF1E293B).copy(alpha = 0.6f) else Color(0xFFFFFFFF))
                                    .testTag("home_theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                                    contentDescription = "Toggle theme",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 2. AVAILABLE BALANCE HERO BLOCK (Payno style)
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onSelectTotal)
                            .testTag("hero_balance_card"),
                        shape = RoundedCornerShape(24.dp),
                        color = if (isDarkTheme) Color(0xFF131D38) else Color(0xFFFFFFFF),
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isDarkTheme) Color(0xFF334155) else Color(0xFFE2E8F0)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GlowingIndicatorDot(color = MaterialTheme.colorScheme.primary, size = 6.dp)
                                    Text(
                                        text = "Available Balance",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = CircleShape,
                                    color = Color(0xFF1B2A4A)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "↗",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFFFFFFFF)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = FinanceFormatters.formatMoney(uiState.totalBalance, uiState.currencyCode),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Light
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "+12.4% this month",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFF10B981),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "Updated from messages",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        FinanceFormatters.formatMoney(uiState.incomeThisMonth, uiState.currencyCode),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF10B981)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                                    Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        FinanceFormatters.formatMoney(uiState.expensesThisMonth, uiState.currencyCode),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. QUICK ACTIONS SECTION (4 non-Add actions; centre + in bottom bar is the single Add button)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Quick Actions",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            QuickActionButton(
                                label = "Activity",
                                icon = Icons.Outlined.AccountBalanceWallet,
                                onClick = onNavigateToActivity,
                                isDarkTheme = isDarkTheme,
                                badgeCount = uiState.pendingSmsCount,
                                testTag = "quick_action_activity"
                            )
                            QuickActionButton(
                                label = "Statistics",
                                icon = Icons.Outlined.PieChartOutline,
                                onClick = onNavigateToStatistics,
                                isDarkTheme = isDarkTheme,
                                testTag = "quick_action_statistics"
                            )
                            QuickActionButton(
                                label = "Notifications",
                                icon = Icons.Outlined.Notifications,
                                onClick = onNavigateToNotifications,
                                isDarkTheme = isDarkTheme,
                                badgeCount = unreadNotificationCount,
                                testTag = "quick_action_notifications"
                            )
                            QuickActionButton(
                                label = "Settings",
                                icon = Icons.Outlined.Settings,
                                onClick = onNavigateToSettings,
                                isDarkTheme = isDarkTheme,
                                testTag = "quick_action_settings"
                            )
                        }
                    }
                }

                if (uiState.pendingSmsCount > 0) {
                    item {
                        PendingSmsNoticeBanner(
                            pendingCount = uiState.pendingSmsCount,
                            onClick = onNavigateToActivity
                        )
                    }
                }

                // 4. RECENT TRANSACTIONS + MY ACCOUNTS (THE PAYNO SIGNATURE CARD: Single 28dp radius card)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = if (isDarkTheme) Color(0xFF131D38) else Color(0xFFFFFFFF),
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isDarkTheme) Color(0xFF334155) else Color(0xFFE2E8F0)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "My accounts",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (hasSmsPermission && uiState.detectedBalances.isNotEmpty()) {
                                    val totalDetected = uiState.detectedBalances.sumOf { it.balance }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    ) {
                                        Text(
                                            text = "Total ${FinanceFormatters.formatMoney(totalDetected, uiState.currencyCode)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            if (!hasSmsPermission) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Allow message reading to see CBE / Awash / Telebirr balances",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Button(
                                        onClick = onRequestSmsPermission,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("allow_sms_reading_button")
                                    ) {
                                        Text("Allow", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            } else if (uiState.detectedBalances.isEmpty()) {
                                Text(
                                    text = "No bank balance found in messages yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    uiState.detectedBalances.forEachIndexed { index, account ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSelectAccount(account.sender) }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.keneni.finance.ui.components.ProviderIcon(
                                                sender = account.sender,
                                                size = 38.dp,
                                                showInitialBadge = true
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = account.sender.accountDisplayName(),
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onBackground
                                                )
                                                Text(
                                                    text = if (account.reason.isNotBlank()) "Reason: ${account.reason}" else "Reason: Not found",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = FinanceFormatters.formatMoney(account.balance, uiState.currencyCode),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (index < uiState.detectedBalances.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.label_recent_transactions),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                TextButton(
                                    onClick = onNavigateToActivity,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        text = "See All",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (latestTransactions.isEmpty()) {
                                Text(
                                    text = "No transactions yet. Tap + to add your first entry.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    latestTransactions.forEachIndexed { index, item ->
                                        TransactionRowItem(
                                            item = item,
                                            currencyCode = uiState.currencyCode,
                                            onClick = { selectedDetailItem = item }
                                        )
                                        if (index < latestTransactions.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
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

private fun formatDetectedDate(epochMillis: Long): String {
    val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.year == today.year -> date.format(DateTimeFormatter.ofPattern("MMM d"))
        else -> date.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
}

private fun timeOfDayGreeting(hour: Int = LocalTime.now().hour): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    isDarkTheme: Boolean,
    badgeCount: Int = 0,
    testTag: String = ""
) {
    val circleBg = if (isDarkTheme) Color(0xFF131D38) else Color(0xFFFFFFFF)
    val circleBorder = if (isDarkTheme) Color(0xFF233252) else Color(0xFFE6ECF2)
    val iconTint = if (isDarkTheme) Color(0xFF60A5FA) else Color(0xFF1B2A4A)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = circleBg,
                tonalElevation = 0.dp,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, circleBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenDarkPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        DashboardScreen(
            uiState = DashboardUiState(
                selectedMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                totalBalance = 4080.0,
                incomeThisMonth = 6500.0,
                expensesThisMonth = 2420.0,
                recentTransactions = SamplePreviewData.transactions,
                categories = SamplePreviewData.categories,
                hasAnyTransactions = true,
                pendingSmsCount = 0,
                hasPromptedSmsPermissions = true,
                isPreferencesLoaded = true,
                detectedBalances = listOf(
                    DetectedAccountBalance(SmsBankSender.CBE, 30.0, System.currentTimeMillis()),
                    DetectedAccountBalance(SmsBankSender.AWASH, 40.0, System.currentTimeMillis())
                )
            ),
            hasSmsPermission = true,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
            onNavigateToStatistics = {},
            onNavigateToSettings = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenEmptyPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        DashboardScreen(
            uiState = DashboardUiState(
                currencyCode = "ETB",
                totalBalance = 0.0,
                incomeThisMonth = 0.0,
                expensesThisMonth = 0.0,
                recentTransactions = emptyList(),
                hasAnyTransactions = false,
                pendingSmsCount = 0,
                hasPromptedSmsPermissions = true,
                isPreferencesLoaded = true,
                detectedBalances = emptyList()
            ),
            hasSmsPermission = false,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
            onNavigateToStatistics = {},
            onNavigateToSettings = {}
        )
    }
}
