package com.keneni.finance.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.sp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import androidx.compose.ui.draw.clip
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.GlowingHeroBalanceCard
import com.keneni.finance.ui.components.PendingSmsNoticeBanner
import com.keneni.finance.ui.components.RichPathPrimaryFab
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.FinanceFormatters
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
    onNavigateToSettings: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectAccount: (SmsBankSender) -> Unit,
    onSelectTotal: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
        )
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

    LaunchedEffect(hasSmsPermission) {
        if (hasSmsPermission) {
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
    onNavigateToSettings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onSelectAccount: (SmsBankSender) -> Unit = {},
    onSelectTotal: () -> Unit = {}
) {
    val tokens = LocalRichPathTokens.current
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    val greeting = remember { timeOfDayGreeting() }
    val latestTransactions = remember(uiState.recentTransactions) {
        uiState.recentTransactions.take(3)
    }

    // Post-onboarding SMS Explanation Dialog (one-time choice, no nagging loops)
    if (!uiState.hasPromptedSmsPermissions) {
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
                    onClick = onRequestSmsPermission,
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

    if (showAddSheet || editingTransaction != null) {
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = editingTransaction,
            onDismiss = {
                showAddSheet = false
                editingTransaction = null
            },
            onSave = { tx ->
                onSaveTransaction(tx)
                showAddSheet = false
                editingTransaction = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
                showAddSheet = false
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            RichPathPrimaryFab(
                onClick = { showAddSheet = true },
                contentDescription = stringResource(R.string.cd_quick_add),
                modifier = Modifier.testTag("dashboard_quick_add_fab")
            )
        }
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
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = tokens.spacing.bottomFabClearance
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                // Header: Home + Greeting + Notifications + Theme Toggle + Settings
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_home),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Notifications Bell with Badge
                            Box {
                                IconButton(
                                    onClick = onNavigateToNotifications,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_notifications_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = "Notifications",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (unreadNotificationCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 8.dp, end = 8.dp)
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
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                                    contentDescription = "Toggle theme",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Settings
                            IconButton(
                                onClick = onNavigateToSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Hero Card: Available Balance (largest number) + Income & Expenses totals from Room
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onSelectTotal)
                            .testTag("hero_balance_card")
                    ) {
                        GlowingHeroBalanceCard(
                            totalBalance = uiState.totalBalance,
                            monthlyIncome = uiState.incomeThisMonth,
                            monthlyExpense = uiState.expensesThisMonth,
                            currencyCode = uiState.currencyCode
                        )
                    }
                }

                // Dedicated Section: "My accounts" (detected from SMS inbox)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "My accounts",
                                style = MaterialTheme.typography.titleLarge,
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
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (!hasSmsPermission) {
                            FinanceCard(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Allow message reading to see CBE / Awash / Telebirr balances",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Button(
                                        onClick = onRequestSmsPermission,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("allow_sms_reading_button")
                                    ) {
                                        Text("Allow", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        } else if (uiState.detectedBalances.isEmpty()) {
                            FinanceCard {
                                Text(
                                    text = "No bank balance found in messages yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            FinanceCard(contentPadding = 12.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    uiState.detectedBalances.forEachIndexed { index, account ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onSelectAccount(account.sender) }
                                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                                .testTag("account_item_${account.sender.name.lowercase()}"),
                                            horizontalArrangement = Arrangement.Start,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.keneni.finance.ui.components.ProviderIcon(
                                                sender = account.sender,
                                                size = 38.dp,
                                                showInitialBadge = true
                                            )
                                            androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(12.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = account.sender.accountDisplayName(),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "from messages, ${formatDetectedDate(account.dateEpochMillis)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = if (account.reason.isNotBlank()) {
                                                        "Reason: ${account.reason}"
                                                    } else {
                                                        "Reason: Not found"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (account.reason.isNotBlank()) {
                                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag("account_reason_${account.sender.name.lowercase()}")
                                                )
                                            }
                                            Text(
                                                text = FinanceFormatters.formatMoney(account.balance, uiState.currencyCode),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (index < uiState.detectedBalances.lastIndex) {
                                            HorizontalDivider(
                                                color = LocalFinanceColors.current.cardBorder.copy(alpha = 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pending SMS Notice (strictly hidden when pendingSmsCount == 0)
                if (uiState.pendingSmsCount > 0) {
                    item {
                        PendingSmsNoticeBanner(
                            pendingCount = uiState.pendingSmsCount,
                            onClick = onNavigateToActivity
                        )
                    }
                }

                // Latest 3 Transactions Only (tap opens Details view; no extra buttons)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                        Text(
                            text = stringResource(R.string.label_recent_transactions),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        if (latestTransactions.isEmpty()) {
                            FinanceCard {
                                Text(
                                    text = "No transactions yet. Tap + to add your first entry.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            FinanceCard(contentPadding = 12.dp) {
                                latestTransactions.forEachIndexed { index, item ->
                                    TransactionRowItem(
                                        item = item,
                                        currencyCode = uiState.currencyCode,
                                        onClick = { selectedDetailItem = item }
                                    )
                                    if (index < latestTransactions.lastIndex) {
                                        HorizontalDivider(
                                            color = LocalFinanceColors.current.cardBorder.copy(alpha = 0.7f)
                                        )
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
                detectedBalances = listOf(
                    DetectedAccountBalance(SmsBankSender.CBE, 30.0, System.currentTimeMillis()),
                    DetectedAccountBalance(SmsBankSender.AWASH, 40.0, System.currentTimeMillis())
                )
            ),
            hasSmsPermission = true,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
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
                detectedBalances = emptyList()
            ),
            hasSmsPermission = false,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {},
            onNavigateToSettings = {}
        )
    }
}
