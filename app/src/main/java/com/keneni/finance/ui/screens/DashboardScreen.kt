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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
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
import com.keneni.finance.ui.components.ProviderIcon
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.TrendDirection
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.util.TrendingExpenditureItem
import com.keneni.finance.ui.util.TrendingExpenditureSummary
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
    onNavigateToNotifications: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectAccount: (SmsBankSender) -> Unit,
    onSelectTotal: () -> Unit,
    onSelectTrendingItem: (TrendingExpenditureItem) -> Unit = {}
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
        onNavigateToNotifications = onNavigateToNotifications,
        onToggleTheme = onToggleTheme,
        onSelectAccount = onSelectAccount,
        onSelectTotal = onSelectTotal,
        onSelectTrendingItem = onSelectTrendingItem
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
    onNavigateToNotifications: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onSelectAccount: (SmsBankSender) -> Unit = {},
    onSelectTotal: () -> Unit = {},
    onSelectTrendingItem: (TrendingExpenditureItem) -> Unit = {}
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
            allTransactions = uiState.allApprovedTransactions,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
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
                                color = if (isDarkTheme) Color(0xFF202024) else Color(0xFFE2E8F0)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "K",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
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
                                        .background(if (isDarkTheme) Color(0xFF202024) else Color(0xFFFFFFFF))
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
                                    .background(if (isDarkTheme) Color(0xFF202024) else Color(0xFFFFFFFF))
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
                        color = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF),
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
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
                                    color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "↗",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isDarkTheme) Color(0xFF121214) else Color(0xFFFFFFFF)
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
                                    color = if (isDarkTheme) Color(0xFF26262A) else Color(0xFF10B981).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (uiState.hasAnyTransactions) "This month" else "Ready",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF10B981),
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

                            val financeColors = LocalFinanceColors.current
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDownward,
                                            contentDescription = null,
                                            tint = financeColors.income,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = if (isDarkTheme) "+${FinanceFormatters.formatMoney(uiState.incomeThisMonth, uiState.currencyCode)}"
                                        else FinanceFormatters.formatMoney(uiState.incomeThisMonth, uiState.currencyCode),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = financeColors.income
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = null,
                                            tint = financeColors.expense,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = if (isDarkTheme) "-${FinanceFormatters.formatMoney(uiState.expensesThisMonth, uiState.currencyCode)}"
                                        else FinanceFormatters.formatMoney(uiState.expensesThisMonth, uiState.currencyCode),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = financeColors.expense
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. TRENDING TRANSACTIONS SECTION
                item {
                    TrendingTransactionsSection(
                        summary = uiState.trendingExpenditure,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        onSelectItem = onSelectTrendingItem
                    )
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
                        color = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF),
                        shadowElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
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
private fun TrendingTransactionsSection(
    summary: TrendingExpenditureSummary,
    currencyCode: String,
    isDarkTheme: Boolean,
    onSelectItem: (TrendingExpenditureItem) -> Unit
) {
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    val highlightBg = if (isDarkTheme) Color(0xFF202024) else Color(0xFFF4F7FA)
    val navyBarColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val barTrackColor = if (isDarkTheme) Color(0xFF2E2E32) else Color(0xFFE6ECF2)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("trending_transactions_section")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Trending transactions",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!summary.isEmpty) {
                Text(
                    text = "This month",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = cardBg,
            tonalElevation = 0.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(width = 1.dp, color = cardBorder)
        ) {
            if (summary.isEmpty) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .testTag("trending_empty_state"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = highlightBg
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = navyBarColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "No spending yet this month. Your trending reasons will show here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Highlighted Greatest Expenditure Row
                    summary.greatestItem?.let { greatest ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelectItem(greatest) }
                                .testTag("trending_greatest_row"),
                            shape = RoundedCornerShape(18.dp),
                            color = highlightBg
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TrendingItemIconCircle(
                                    item = greatest,
                                    isDarkTheme = isDarkTheme,
                                    size = 42.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Greatest expenditure",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = navyBarColor
                                    )
                                    val greatestCountSuffix = if (greatest.transactionCount > 1) " ×${greatest.transactionCount}" else ""
                                    Text(
                                        text = "${greatest.label}$greatestCountSuffix",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${FinanceFormatters.formatMoney(greatest.amount, currencyCode)} · ${greatest.sharePercent}% of spending",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TrendDirectionArrow(direction = greatest.trendDirection)
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "View spending details",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // 2. Top 3 Trending Reasons / Categories Ranked Greatest First
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        summary.topItems.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectItem(item) }
                                    .padding(vertical = 4.dp)
                                    .testTag("trending_item_row_$index"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TrendingItemIconCircle(
                                    item = item,
                                    isDarkTheme = isDarkTheme,
                                    size = 38.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val itemCountSuffix = if (item.transactionCount > 1) " ×${item.transactionCount}" else ""
                                    Text(
                                        text = "${item.label}$itemCountSuffix",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(barTrackColor)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(item.shareFraction.coerceIn(0.06f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(navyBarColor)
                                        )
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = FinanceFormatters.formatMoney(item.amount, currencyCode),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "${item.sharePercent}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TrendDirectionArrow(direction = item.trendDirection)
                                    }
                                }
                            }
                            if (index < summary.topItems.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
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
private fun TrendingItemIconCircle(
    item: TrendingExpenditureItem,
    isDarkTheme: Boolean,
    size: Dp
) {
    if (item.providerSender != null && item.categoryIconKey == null) {
        ProviderIcon(
            sender = item.providerSender,
            size = size,
            showInitialBadge = false
        )
    } else {
        val circleBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFEEF3F8)
        val iconTint = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = circleBg
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = CategoryIcons.iconFor(item.categoryIconKey),
                    contentDescription = item.label,
                    tint = iconTint,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
    }
}

@Composable
private fun TrendDirectionArrow(direction: TrendDirection) {
    val financeColors = LocalFinanceColors.current
    when (direction) {
        TrendDirection.UP -> Icon(
            imageVector = Icons.Rounded.ArrowUpward,
            contentDescription = "Higher than last month",
            tint = financeColors.expense,
            modifier = Modifier.size(14.dp)
        )
        TrendDirection.DOWN -> Icon(
            imageVector = Icons.Rounded.ArrowDownward,
            contentDescription = "Lower than last month",
            tint = financeColors.income,
            modifier = Modifier.size(14.dp)
        )
        TrendDirection.NONE -> Unit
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
                ),
                trendingExpenditure = TrendingExpenditureAggregator.aggregate(
                    transactions = SamplePreviewData.transactions,
                    referenceMonth = YearMonth.now()
                )
            ),
            hasSmsPermission = true,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {}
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
                detectedBalances = emptyList(),
                trendingExpenditure = TrendingExpenditureSummary()
            ),
            hasSmsPermission = false,
            onSaveTransaction = {},
            onDeleteTransaction = {},
            onNavigateToActivity = {}
        )
    }
}
