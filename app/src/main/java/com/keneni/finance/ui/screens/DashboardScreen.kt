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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.components.AccountCreditCard
import com.keneni.finance.ui.components.AccountMissingBalanceCreditCard
import com.keneni.finance.ui.components.CategoryDetailOverlay
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.PaynoOvalPillToggle
import com.keneni.finance.ui.components.PendingSmsNoticeBanner
import com.keneni.finance.ui.components.ReasonCategoryLeaderboard
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.HomeTransactionsMode
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import com.keneni.finance.ui.util.HomeUnifiedPeriodSummary
import com.keneni.finance.ui.util.RankedTrendingReasonItem
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import java.time.LocalDate
import java.time.YearMonth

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
    onOpenDailyTransactions: (LocalDate, HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _, _ -> },
    onOpenTrendingList: (HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _ -> }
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
        onOpenDailyTransactions = onOpenDailyTransactions,
        onOpenTrendingList = onOpenTrendingList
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
    onOpenDailyTransactions: (LocalDate, HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _, _ -> },
    onOpenTrendingList: (HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _ -> }
) {
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var selectedTrendingReason by remember { mutableStateOf<RankedTrendingReasonItem?>(null) }

    // Unified Home Daily / Trending container states (preserved across Back navigation)
    var modeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Daily transactions, 1 = Trending transactions
    var typeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Expenses, 1 = Incomes
    var periodIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Daily, 1 = Weekly, 2 = Monthly

    val selectedMode = HomeTransactionsMode.entries[modeIndex.coerceIn(0, HomeTransactionsMode.entries.lastIndex)]
    val selectedPeriod = HomeTransactionsPeriod.entries[periodIndex.coerceIn(0, HomeTransactionsPeriod.entries.lastIndex)]
    val selectedType = if (typeIndex == 1) TransactionType.INCOME else TransactionType.EXPENSE
    val selectedFilter = if (typeIndex == 1) DailyFilterType.INCOMES else DailyFilterType.EXPENSES

    val today = remember { LocalDate.now() }
    val unifiedSummary = remember(uiState.allApprovedTransactions, selectedPeriod, today) {
        DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = uiState.allApprovedTransactions,
            period = selectedPeriod,
            today = today
        )
    }

    val latestTransactions = remember(uiState.recentTransactions) {
        uiState.recentTransactions.take(4)
    }

    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)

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

    // Inline Reason Category Detail when tapping a Trending row on Home (Back returns to Home preserving toggles)
    val activeTrendingDetail = remember(selectedTrendingReason, unifiedSummary, selectedType) {
        val chosen = selectedTrendingReason ?: return@remember null
        val liveMatch = unifiedSummary.allTrendingForType(selectedType).firstOrNull {
            it.reasonCategoryName.equals(chosen.reasonCategoryName, ignoreCase = true)
        } ?: chosen
        StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
            title = liveMatch.reasonCategoryName,
            isReasonFilter = true,
            matchingTransactions = liveMatch.matchingTransactions,
            totalPeriodExpenses = unifiedSummary.totalAmountForType(selectedType),
            iconKey = liveMatch.iconKey,
            colorHex = liveMatch.colorHex,
            providerSender = liveMatch.providerSender
        )
    }

    if (activeTrendingDetail != null) {
        CategoryDetailOverlay(
            detail = activeTrendingDetail,
            periodLabel = "${unifiedSummary.periodTitle} • ${unifiedSummary.periodSubtitle}",
            currencyCode = uiState.currencyCode,
            onNavigateBack = { selectedTrendingReason = null },
            onTransactionClick = { tx -> selectedDetailItem = tx }
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // TOP ROW: Avatar + Greeting + Keneni + Notification Bell + Theme Toggle
            item(key = "home_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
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

            // 1. AVAILABLE BALANCE HERO CARD (Payno style)
            item(key = "home_available_balance") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onSelectTotal)
                        .testTag("hero_balance_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    shadowElevation = 4.dp,
                    border = BorderStroke(width = 1.dp, color = cardBorder)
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDarkTheme) Color(0xFF26262A) else Color(0xFF10B981).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = when {
                                        uiState.isBalanceFromSms -> "From SMS"
                                        uiState.hasAnyTransactions -> "Manual"
                                        else -> "Ready"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF10B981),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = uiState.balanceBreakdownText.ifBlank { "Latest bank balances" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("hero_balance_breakdown")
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
                                    Text(
                                        "Income",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "+${FinanceFormatters.formatMoney(uiState.incomeThisMonth, uiState.currencyCode)}",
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
                                    Text(
                                        "Expenses",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "-${FinanceFormatters.formatMoney(uiState.expensesThisMonth, uiState.currencyCode)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.expense
                                )
                            }
                        }
                    }
                }
            }

            // 2. MY ACCOUNTS — Horizontal Matte Payno/Coal Credit-Card Style Row
            item(key = "home_my_accounts") {
                MyAccountsCreditCardsSection(
                    hasSmsPermission = hasSmsPermission,
                    uiState = uiState,
                    isDarkTheme = isDarkTheme,
                    onRequestSmsPermission = onRequestSmsPermission,
                    onSelectAccount = onSelectAccount,
                    onViewAll = onSelectTotal
                )
            }

            if (uiState.pendingSmsCount > 0) {
                item(key = "home_pending_sms") {
                    Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                        PendingSmsNoticeBanner(
                            pendingCount = uiState.pendingSmsCount,
                            onClick = onNavigateToActivity
                        )
                    }
                }
            }

            // 3. ONE UNIFIED DAILY / TRENDING CONTAINER
            // Top oval toggle: Daily transactions | Trending transactions
            // Inside: Expenses | Incomes oval toggle + Top 5 with Gold/Silver/Bronze medals + View all
            // Bottom oval toggle: Daily | Weekly | Monthly
            item(key = "home_unified_daily_trending") {
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                    UnifiedDailyTrendingHomeCard(
                        summary = unifiedSummary,
                        selectedMode = selectedMode,
                        selectedType = selectedType,
                        selectedPeriod = selectedPeriod,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        onSelectMode = { modeIndex = it },
                        onSelectType = { typeIndex = it },
                        onSelectPeriod = { periodIndex = it },
                        onClickRankedCategory = { reasonItem -> selectedTrendingReason = reasonItem },
                        onClickViewAll = {
                            if (selectedMode == HomeTransactionsMode.DAILY) {
                                onOpenDailyTransactions(
                                    unifiedSummary.anchorDate,
                                    selectedPeriod,
                                    selectedFilter
                                )
                            } else {
                                onOpenTrendingList(selectedPeriod, selectedFilter)
                            }
                        }
                    )
                }
            }

            // 4. LATEST TRANSACTIONS STANDALONE PAYNO CARD
            item(key = "home_latest_transactions") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .testTag("home_latest_transactions_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    shadowElevation = 4.dp,
                    border = BorderStroke(width = 1.dp, color = cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("home_latest_see_all_button")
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
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                latestTransactions.forEachIndexed { index, item ->
                                    TransactionRowItem(
                                        item = item,
                                        currencyCode = uiState.currencyCode,
                                        onClick = { selectedDetailItem = item }
                                    )
                                    if (index < latestTransactions.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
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

@Composable
private fun MyAccountsCreditCardsSection(
    hasSmsPermission: Boolean,
    uiState: DashboardUiState,
    isDarkTheme: Boolean,
    onRequestSmsPermission: () -> Unit,
    onSelectAccount: (SmsBankSender) -> Unit,
    onViewAll: () -> Unit
) {
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    val hasAccountCards = hasSmsPermission &&
        (uiState.detectedBalances.isNotEmpty() || uiState.accountsWithoutTrueBalance.isNotEmpty())

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.testTag("my_accounts_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My accounts",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (hasAccountCards) {
                TextButton(
                    onClick = onViewAll,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("my_accounts_view_all_button")
                ) {
                    Text(
                        text = "View all",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (!hasSmsPermission) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Allow message reading to see CBE, Awash, BOA & Telebirr cards",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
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
                        Text("Allow", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        } else if (!hasAccountCards) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Text(
                    text = "No bank balance found in messages yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                )
            }
        } else {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("my_accounts_card_row"),
                contentPadding = PaddingValues(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = uiState.detectedBalances,
                    key = { it.sender.name }
                ) { account ->
                    AccountCreditCard(
                        account = account,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        onClick = { onSelectAccount(account.sender) }
                    )
                }
                items(
                    items = uiState.accountsWithoutTrueBalance,
                    key = { "missing_${it.name}" }
                ) { missingSender ->
                    AccountMissingBalanceCreditCard(
                        sender = missingSender,
                        isDarkTheme = isDarkTheme,
                        onClick = { onSelectAccount(missingSender) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedDailyTrendingHomeCard(
    summary: HomeUnifiedPeriodSummary,
    selectedMode: HomeTransactionsMode,
    selectedType: TransactionType,
    selectedPeriod: HomeTransactionsPeriod,
    currencyCode: String,
    isDarkTheme: Boolean,
    onSelectMode: (Int) -> Unit,
    onSelectType: (Int) -> Unit,
    onSelectPeriod: (Int) -> Unit,
    onClickRankedCategory: (RankedTrendingReasonItem) -> Unit,
    onClickViewAll: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    val noticeBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9)

    val topLeaderboardItems = summary.topTrendingForType(selectedType)
    val totalCategoriesCount = summary.allTrendingForType(selectedType).size
    val totalCountForViewAll = if (selectedMode == HomeTransactionsMode.DAILY) {
        summary.totalDailyCountForType(selectedType)
    } else {
        totalCategoriesCount
    }
    val activeTotal = summary.totalAmountForType(selectedType)
    val isIncome = selectedType == TransactionType.INCOME

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_unified_transactions_card"),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        shadowElevation = 4.dp,
        border = BorderStroke(width = 1.dp, color = cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // TOP OVAL PILL TOGGLE: Daily transactions | Trending transactions
            PaynoOvalPillToggle(
                options = HomeTransactionsMode.entries.map { it.label },
                selectedIndex = HomeTransactionsMode.entries.indexOf(selectedMode),
                onSelect = onSelectMode,
                isDarkTheme = isDarkTheme,
                height = 42.dp,
                optionTagPrefix = "home_mode_toggle_pill",
                modifier = Modifier.testTag("home_mode_toggle")
            )

            // Honest Period / Date Header (tappable -> View all)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClickViewAll)
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .testTag("home_unified_period_header"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${summary.periodTitle} • ${summary.periodSubtitle}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (activeTotal > 0.0) {
                            val signedTotal = if (isIncome) activeTotal else -activeTotal
                            Text(
                                text = FinanceFormatters.formatMoney(signedTotal, currencyCode, showSign = true),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isIncome) financeColors.income else financeColors.expense,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open full view",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (selectedPeriod == HomeTransactionsPeriod.DAILY && summary.isShowingYesterdayFallback) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = noticeBg,
                        modifier = Modifier.testTag("home_yesterday_fallback_notice")
                    ) {
                        Text(
                            text = "No transactions today yet • Showing Yesterday",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // INSIDE OVAL PILL TOGGLE: Expenses | Incomes (default Expenses)
            PaynoOvalPillToggle(
                options = listOf("Expenses", "Incomes"),
                selectedIndex = if (isIncome) 1 else 0,
                onSelect = onSelectType,
                isDarkTheme = isDarkTheme,
                height = 36.dp,
                optionTagPrefix = "home_type_toggle_pill",
                modifier = Modifier.testTag("home_type_toggle")
            )

            // LEADERBOARD PODIUM (Top 3: #2 Left Silver, #1 Centre Gold + Crown, #3 Right Bronze)
            // + WIDE PILL ROWS (#4 and #5)
            if (topLeaderboardItems.isEmpty()) {
                val emptyText = when {
                    summary.isPeriodCompletelyEmpty && selectedPeriod == HomeTransactionsPeriod.DAILY ->
                        "No transactions today yet"
                    summary.isPeriodCompletelyEmpty && selectedPeriod == HomeTransactionsPeriod.WEEKLY ->
                        "No transactions this week yet"
                    summary.isPeriodCompletelyEmpty ->
                        "No transactions this month yet"
                    !isIncome && selectedPeriod == HomeTransactionsPeriod.DAILY && summary.isShowingYesterdayFallback ->
                        "No expenses yesterday"
                    isIncome && selectedPeriod == HomeTransactionsPeriod.DAILY && summary.isShowingYesterdayFallback ->
                        "No incomes yesterday"
                    !isIncome && selectedPeriod == HomeTransactionsPeriod.DAILY ->
                        "No expenses today yet"
                    isIncome && selectedPeriod == HomeTransactionsPeriod.DAILY ->
                        "No incomes today yet"
                    !isIncome ->
                        "No expenses in ${summary.periodTitle.lowercase()} yet"
                    else ->
                        "No incomes in ${summary.periodTitle.lowercase()} yet"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                        .testTag("home_unified_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                ReasonCategoryLeaderboard(
                    rankedItems = topLeaderboardItems,
                    currencyCode = currencyCode,
                    isDarkTheme = isDarkTheme,
                    showSharePercent = selectedMode == HomeTransactionsMode.TRENDING,
                    onItemClick = onClickRankedCategory,
                    testTagPrefix = "home_leaderboard"
                )
            }

            // VIEW ALL BUTTON
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = onClickViewAll,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("home_unified_view_all_button")
                ) {
                    val viewAllText = if (totalCountForViewAll > DailyTransactionsRanker.HOME_TOP_LIMIT) {
                        "View all ($totalCountForViewAll)"
                    } else {
                        "View all"
                    }
                    Text(
                        text = viewAllText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // BOTTOM OVAL PILL TOGGLE: Daily | Weekly | Monthly (controls BOTH modes)
            PaynoOvalPillToggle(
                options = HomeTransactionsPeriod.entries.map { it.label },
                selectedIndex = HomeTransactionsPeriod.entries.indexOf(selectedPeriod),
                onSelect = onSelectPeriod,
                isDarkTheme = isDarkTheme,
                height = 38.dp,
                optionTagPrefix = "home_period_toggle_pill",
                modifier = Modifier.testTag("home_period_toggle")
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        val sampleState = DashboardViewModel.computeDashboard(
            month = YearMonth.now(),
            currencyCode = "ETB",
            rawAllTxs = SamplePreviewData.transactions,
            pendingCount = 2,
            allBudgets = emptyList(),
            allCats = SamplePreviewData.categories
        )
        DashboardScreen(uiState = sampleState, hasSmsPermission = true)
    }
}
