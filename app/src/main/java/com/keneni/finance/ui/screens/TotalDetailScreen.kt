package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.components.CustomProviderIcon
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.MovementsTimelineOverlay
import com.keneni.finance.ui.components.ProviderIcon
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.toDisplayTransaction
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.AccountMovementsTimeline
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.MovementFilterMode
import com.keneni.finance.ui.util.TimelineMovementItem

@Composable
fun TotalDetailScreen(
    totalBalance: Double,
    monthlyIncome: Double,
    monthlyExpense: Double,
    currencyCode: String,
    detectedBalances: List<DetectedAccountBalance>,
    balanceBreakdownText: String = "",
    allTransactions: List<TransactionWithCategory> = emptyList(),
    categories: List<CategoryEntity> = emptyList(),
    allSmsMovements: List<AccountMovement> = emptyList(),
    allBalanceHistory: List<AccountBalancePoint> = emptyList(),
    onNavigateBack: () -> Unit,
    onSelectAccount: (DetectedAccountBalance) -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val totalDetected = detectedBalances.sumOf { it.balance }

    var activeFilterMode by remember { mutableStateOf<MovementFilterMode?>(null) }
    var selectedMovement by remember { mutableStateOf<TimelineMovementItem?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    val timelineSummary = remember(allTransactions, allSmsMovements, allBalanceHistory) {
        AccountMovementsTimeline.build(
            transactions = allTransactions,
            smsMovements = allSmsMovements,
            balanceHistory = allBalanceHistory,
            senderFilter = null
        )
    }

    val displayTotalIn = if (timelineSummary.allItems.isNotEmpty()) timelineSummary.totalIn else monthlyIncome
    val displayTotalOut = if (timelineSummary.allItems.isNotEmpty()) timelineSummary.totalOut else monthlyExpense

    editingTransaction?.let { existing ->
        TransactionEditorSheet(
            categories = categories,
            currencyCode = currencyCode,
            existingTransaction = existing,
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

    selectedMovement?.let { movement ->
        val displayItem = remember(movement, categories) {
            movement.toDisplayTransaction(categories)
        }
        val persistedTx = movement.transaction?.transaction
        TransactionDetailSheet(
            item = displayItem,
            currencyCode = currencyCode,
            allTransactions = allTransactions,
            balanceAfter = movement.runningBalanceAfter,
            onDismiss = { selectedMovement = null },
            onEdit = {
                if (persistedTx != null) {
                    editingTransaction = persistedTx
                }
                selectedMovement = null
            },
            onDelete = if (persistedTx != null) {
                { id ->
                    onDeleteTransaction(id)
                    selectedMovement = null
                }
            } else {
                null
            }
        )
    }

    activeFilterMode?.let { mode ->
        MovementsTimelineOverlay(
            mode = mode,
            scopeTitle = strings.allAccounts,
            summary = timelineSummary,
            currencyCode = currencyCode,
            onBack = { activeFilterMode = null },
            onSelectMovement = { item -> selectedMovement = item }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = tokens.spacing.md,
                end = tokens.spacing.md,
                top = tokens.spacing.md,
                bottom = tokens.spacing.bottomFabClearance
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
        ) {
            // Top Bar: Back + Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("total_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = strings.backCd,
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = strings.totalWealthBreakdownLabel(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Big Total Hero Card
            item {
                FinanceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = strings.netAvailableBalanceLabel(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FinanceFormatters.formatMoney(totalBalance, currencyCode),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        val displayBreakdown = balanceBreakdownText.ifBlank {
                            if (detectedBalances.isNotEmpty()) {
                                "Latest true balances across ${detectedBalances.size} SMS accounts."
                            } else {
                                "Net balance from manual entries."
                            }
                        }
                        Text(
                            text = displayBreakdown,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("total_detail_balance_breakdown")
                        )
                    }
                }
            }

            // Tappable Total In / Total Out Summary Cards + Single All movements button
            item {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)
                    ) {
                        FinanceCard(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { activeFilterMode = MovementFilterMode.MONEY_IN }
                                .testTag("total_detail_in_card"),
                            contentPadding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = financeColors.incomeContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TrendingUp,
                                        contentDescription = strings.moneyIn,
                                        tint = financeColors.income,
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.totalInLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FinanceFormatters.formatMoney(displayTotalIn, currencyCode),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = financeColors.income,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = strings.entriesCountText(timelineSummary.inCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        FinanceCard(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { activeFilterMode = MovementFilterMode.MONEY_OUT }
                                .testTag("total_detail_out_card"),
                            contentPadding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = financeColors.expenseContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TrendingDown,
                                        contentDescription = strings.moneyOut,
                                        tint = financeColors.expense,
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.totalOutLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FinanceFormatters.formatMoney(displayTotalOut, currencyCode),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = financeColors.expense,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = strings.entriesCountText(timelineSummary.outCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { activeFilterMode = MovementFilterMode.ALL_MOVEMENTS },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("total_all_movements_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.allMovementsCountText(timelineSummary.allItems.size),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Per-Account Breakdown
            item {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                    Text(
                        text = strings.connectedBankAccountsText(detectedBalances.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (detectedBalances.isEmpty()) {
                        FinanceCard {
                            Text(
                                text = strings.noBankBalanceInSmsYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        FinanceCard(contentPadding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                detectedBalances.forEachIndexed { index, account ->
                                    val share = if (totalDetected > 0.0) (account.balance / totalDetected) * 100.0 else 0.0
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectAccount(account) }
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("total_detail_account_${account.canonicalAccountKey.lowercase()}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val sourceDateLine = AccountBalanceCalculator.formatBalanceSourceLine(account, v114)
                                            .ifBlank { strings.tapToInspectDetailsLabel() }
                                        val adjustmentNote = AccountBalanceCalculator.formatPostAnchorAdjustmentLine(
                                            account = account,
                                            currencyCode = currencyCode,
                                            v114 = v114
                                        )
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (account.isCustomAccount) {
                                                CustomProviderIcon(
                                                    displayName = account.accountDisplayName,
                                                    iconKey = account.customIconKey ?: "bank",
                                                    colorHex = account.customColorHex ?: 0xFF0EA5E9L,
                                                    size = 40.dp
                                                )
                                            } else {
                                                ProviderIcon(
                                                    sender = account.sender,
                                                    size = 40.dp,
                                                    showInitialBadge = true
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                Text(
                                                    text = account.accountDisplayName,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = sourceDateLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag("total_detail_account_date_${account.canonicalAccountKey.lowercase()}")
                                                )
                                                if (adjustmentNote != null) {
                                                    Text(
                                                        text = adjustmentNote,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = FinanceFormatters.formatMoney(account.balance, currencyCode),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = String.format(java.util.Locale.US, "%.1f%% share", share),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (index < detectedBalances.lastIndex) {
                                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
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
