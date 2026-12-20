package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.components.BalanceHistoryLineChart
import com.keneni.finance.ui.components.CustomProviderIcon
import com.keneni.finance.ui.components.DeleteAccountCardDialog
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.MoveToSimDialog
import com.keneni.finance.ui.components.MovementsTimelineOverlay
import com.keneni.finance.ui.components.ProviderIcon
import com.keneni.finance.ui.components.SimIconMapper
import com.keneni.finance.ui.components.SimInlineBadge
import com.keneni.finance.ui.components.TimelineMovementRow
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.toDisplayTransaction
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.AccountMovementsTimeline
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.MovementFilterMode
import com.keneni.finance.ui.util.TimelineMovementItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AccountDetailScreen(
    sender: SmsBankSender,
    currencyCode: String,
    accountBalance: DetectedAccountBalance?,
    historyPoints: List<AccountBalancePoint>,
    movements: List<AccountMovement>,
    allTransactions: List<TransactionWithCategory> = emptyList(),
    categories: List<CategoryEntity> = emptyList(),
    onNavigateBack: () -> Unit,
    onUpdateReason: (String) -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    allSimProfiles: List<SimProfileEntity> = emptyList(),
    activeSimProfile: SimProfileEntity? = null,
    onMoveAccountToSim: ((Long) -> Unit)? = null,
    onDeleteAccountCard: ((deleteTransactions: Boolean) -> Unit)? = null,
    accountKey: String = sender.name,
    accountDisplayName: String = sender.displayName,
    customIconKey: String? = null,
    customColorHex: Long? = null,
    preservedAmountForAccount: Double = 0.0,
    isBalanceHidden: Boolean = false
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val isCustom = accountKey.startsWith("CUSTOM_", ignoreCase = true)
    var showEditReasonDialog by remember { mutableStateOf(false) }
    var showMoveAccountDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var draftReason by remember(accountBalance?.reason) { mutableStateOf(accountBalance?.reason ?: "") }
    var activeFilterMode by remember(accountKey) { mutableStateOf<MovementFilterMode?>(null) }
    var selectedMovement by remember { mutableStateOf<TimelineMovementItem?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    val timelineSummary = remember(allTransactions, movements, historyPoints, sender, accountKey, accountDisplayName) {
        AccountMovementsTimeline.build(
            transactions = allTransactions,
            smsMovements = movements,
            balanceHistory = historyPoints,
            senderFilter = if (isCustom) null else sender,
            accountKeyFilter = if (isCustom) accountKey else null,
            accountDisplayNameFilter = if (isCustom) accountDisplayName else null
        )
    }

    val currentBalance = accountBalance?.balance ?: historyPoints.lastOrNull()?.balance ?: 0.0
    val balanceSourceLine = accountBalance?.let { acc ->
        AccountBalanceCalculator.formatBalanceSourceLine(acc, v114)
    }?.takeIf { it.isNotBlank() } ?: "No recent message"
    val postAnchorAdjustmentNote = accountBalance?.let { acc ->
        AccountBalanceCalculator.formatPostAnchorAdjustmentLine(acc, currencyCode, v114)
    }

    // Edit transaction modal (for persisted Room transactions)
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

    // Individual Transaction Detail modal (tappable from Recent Movements OR Money In/Out/All timelines)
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

    if (showDeleteAccountDialog && onDeleteAccountCard != null) {
        val canMove = onMoveAccountToSim != null && activeSimProfile != null &&
            allSimProfiles.any { it.id != activeSimProfile.id }
        DeleteAccountCardDialog(
            accountDisplayName = accountDisplayName,
            canMoveToOtherSim = canMove,
            onDismiss = { showDeleteAccountDialog = false },
            onDeleteCardAndData = {
                showDeleteAccountDialog = false
                onDeleteAccountCard(true)
            },
            onRemoveCardKeepData = {
                showDeleteAccountDialog = false
                onDeleteAccountCard(false)
            },
            onMoveAccountToOtherSim = {
                showDeleteAccountDialog = false
                showMoveAccountDialog = true
            }
        )
    }

    if (showMoveAccountDialog && onMoveAccountToSim != null && activeSimProfile != null) {
        MoveToSimDialog(
            title = strings.sim.moveAccountToSim,
            profiles = allSimProfiles,
            currentSimProfileId = activeSimProfile.id,
            onDismiss = { showMoveAccountDialog = false },
            onSelectSim = { targetSimId ->
                onMoveAccountToSim(targetSimId)
                onNavigateBack()
            }
        )
    }

    // Full-screen overlay for Money In / Money Out / All Movements
    activeFilterMode?.let { mode ->
        MovementsTimelineOverlay(
            mode = mode,
            scopeTitle = accountDisplayName,
            summary = timelineSummary,
            currencyCode = currencyCode,
            onBack = { activeFilterMode = null },
            onSelectMovement = { item -> selectedMovement = item }
        )
        return
    }

    if (showEditReasonDialog) {
        AlertDialog(
            onDismissRequest = { showEditReasonDialog = false },
            title = { Text("Edit Account Reason", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Update the description/reason for $accountDisplayName",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draftReason,
                        onValueChange = { draftReason = it },
                        label = { Text(strings.reasonLabel) },
                        placeholder = { Text("e.g., Salary account, Mobile wallet") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_account_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateReason(draftReason.trim())
                        showEditReasonDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("save_account_reason_button")
                ) {
                    Text(strings.saveLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditReasonDialog = false }) {
                    Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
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
            // Top Bar: Back + Provider Display Name
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("account_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (isCustom) {
                            CustomProviderIcon(
                                displayName = accountDisplayName,
                                iconKey = customIconKey ?: "bank",
                                colorHex = customColorHex ?: 0xFF0EA5E9L,
                                size = 36.dp
                            )
                        } else {
                            ProviderIcon(
                                sender = sender,
                                size = 36.dp,
                                showInitialBadge = false
                            )
                        }
                        Text(
                            text = accountDisplayName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    IconButton(
                        onClick = { showEditReasonDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_account_reason_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = strings.editLabel,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Big Balance Hero Card
            item {
                FinanceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.currentBalanceLabel(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (activeSimProfile != null && allSimProfiles.size > 1) {
                                SimInlineBadge(profile = activeSimProfile)
                            }
                        }
                        val v121 = com.keneni.finance.ui.util.LocalV121Strings.current
                        Text(
                            text = if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(currentBalance, currencyCode),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (preservedAmountForAccount > 0.0) {
                            val accFree = (currentBalance - preservedAmountForAccount).coerceAtLeast(0.0)
                            val accShort = (preservedAmountForAccount - currentBalance).coerceAtLeast(0.0)
                            val preservedStr = if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(preservedAmountForAccount, currencyCode)
                            val freeStr = if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(accFree, currencyCode)
                            Text(
                                text = v121.accountPreservedNote(preservedStr, freeStr),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = if (accShort > 0.005) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("account_detail_preserved_note")
                            )
                            if (accShort > 0.005) {
                                val shortStr = if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(accShort, currencyCode)
                                Text(
                                    text = v121.shortfallWarning(shortStr),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("account_detail_shortfall_note")
                                )
                            }
                        }
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (accountBalance?.reason.isNullOrBlank()) strings.reasonNotFound else "${strings.reasonLabel}: ${accountBalance?.reason}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (accountBalance?.reason.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = balanceSourceLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("account_detail_balance_source_date")
                                )
                                if (postAnchorAdjustmentNote != null) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = postAnchorAdjustmentNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                        modifier = Modifier.testTag("account_detail_post_anchor_note")
                                    )
                                }
                            }
                        }
                        if (onMoveAccountToSim != null && activeSimProfile != null &&
                            allSimProfiles.any { it.id != activeSimProfile.id }
                        ) {
                            OutlinedButton(
                                onClick = { showMoveAccountDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, financeColors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_detail_move_sim_button")
                            ) {
                                Icon(
                                    imageVector = SimIconMapper.iconFor(activeSimProfile.iconKey),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.sim.moveAccountToSim,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (onDeleteAccountCard != null) {
                            OutlinedButton(
                                onClick = { showDeleteAccountDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_detail_delete_card_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = financeColors.expense,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = v114.deleteAccountButton,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = financeColors.expense
                                )
                            }
                        }
                    }
                }
            }

            // Balance History Chart Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                    Text(
                        text = strings.balanceHistoryLabel(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    FinanceCard {
                        if (historyPoints.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "More history will appear as new messages come",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            BalanceHistoryLineChart(
                                points = historyPoints,
                                currencyCode = currencyCode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            )
                        }
                    }
                }
            }

            // Cashflow Summary: Tappable Total In / Total Out + single All movements button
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
                                .testTag("account_total_in_card"),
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
                                        text = FinanceFormatters.formatMoney(timelineSummary.totalIn, currencyCode),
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
                                .testTag("account_total_out_card"),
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
                                        text = FinanceFormatters.formatMoney(timelineSummary.totalOut, currencyCode),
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

                    // Single clear "All movements" button showing both in + out in one timeline
                    OutlinedButton(
                        onClick = { activeFilterMode = MovementFilterMode.ALL_MOVEMENTS },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("account_all_movements_button")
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

            // Recent Movements List (every row tappable -> Transaction Detail)
            item {
                val recentItems = remember(timelineSummary) { timelineSummary.allItems.take(20) }
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                    Text(
                        text = strings.recentMovementsLabel(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (recentItems.isEmpty()) {
                        FinanceCard {
                            Text(
                                text = "No recent movements detected for $accountDisplayName.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        FinanceCard(contentPadding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                recentItems.forEachIndexed { index, movement ->
                                    TimelineMovementRow(
                                        movement = movement,
                                        currencyCode = currencyCode,
                                        onClick = { selectedMovement = movement }
                                    )
                                    if (index < recentItems.lastIndex) {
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
