package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.ReasonHintDialog
import com.keneni.finance.ui.components.SimInlineBadge
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.ActivityDirectionFilter
import com.keneni.finance.ui.util.ActivityFilterEngine
import com.keneni.finance.ui.util.ActivityFilterState
import com.keneni.finance.ui.util.ActivitySortOption
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.viewmodel.TransactionsUiState
import com.keneni.finance.ui.viewmodel.TransactionsViewModel
import java.util.Locale

private val AMOUNT_PRESETS = listOf(100.0, 500.0, 1000.0)

@Composable
fun TransactionsRoute(
    viewModel: TransactionsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TransactionsScreen(
        uiState = uiState,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onMoveTransactionToSim = viewModel::moveTransactionToSim,
        onUpdatePendingReason = viewModel::updatePendingSmsReason,
        onApprovePending = viewModel::approvePendingSms,
        onApprovePendingWithEdits = viewModel::approvePendingWithEdits,
        onRejectPending = viewModel::rejectPendingSms,
        onSearchQueryChange = viewModel::setSearchQuery,
        onCategorySelect = viewModel::setCategoryFilter,
        onSortSelect = viewModel::setSortOption,
        onDirectionSelect = viewModel::setDirectionFilter,
        onMinAmountChange = viewModel::setMinAmount,
        onClearFilters = viewModel::clearFilters,
        onSaveReasonHint = viewModel::saveReasonHintAndPattern,
        onToggleExcludeFromRunway = viewModel::setTransactionExcludeFromRunway
    )
}

@Composable
fun TransactionsScreen(
    uiState: TransactionsUiState,
    onSaveTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onMoveTransactionToSim: (Long, Long) -> Unit = { _, _ -> },
    onUpdatePendingReason: (Long, String) -> Unit = { _, _ -> },
    onApprovePending: (Long, Long?, String?) -> Unit = { _, _, _ -> },
    onApprovePendingWithEdits: (Long, TransactionEntity) -> Unit = { _, _ -> },
    onRejectPending: (Long) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onCategorySelect: (String?) -> Unit = {},
    onSortSelect: (ActivitySortOption) -> Unit = {},
    onDirectionSelect: (ActivityDirectionFilter) -> Unit = {},
    onMinAmountChange: (Double?) -> Unit = {},
    onClearFilters: () -> Unit = {},
    onSaveReasonHint: (Long, String, Boolean, List<Long>) -> Unit = { _, _, _, _ -> },
    onToggleExcludeFromRunway: (Long, Boolean) -> Unit = { _, _ -> }
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingPendingItem by remember { mutableStateOf<Pair<PendingSmsEntity, String>?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var reasonHintTarget by remember { mutableStateOf<TransactionWithCategory?>(null) }

    var showSortMenu by remember { mutableStateOf(false) }
    var showFiltersPanel by rememberSaveable { mutableStateOf(false) }
    var customMinAmountText by rememberSaveable {
        mutableStateOf(
            uiState.filterState.minAmount
                ?.takeIf { it !in AMOUNT_PRESETS }
                ?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
                ?: ""
        )
    }

    // Fallback computation for preview states where filteredResult wasn't pre-populated
    val effectiveResult = remember(uiState.transactions, uiState.filteredResult, uiState.filterState) {
        if (uiState.filteredResult.items.isNotEmpty() || uiState.filterState.hasActiveFilterCriteria) {
            uiState.filteredResult
        } else {
            ActivityFilterEngine.apply(uiState.transactions, uiState.filterState)
        }
    }
    val availableCategories = remember(uiState.transactions, uiState.availableReasonCategories) {
        if (uiState.availableReasonCategories.isNotEmpty()) {
            uiState.availableReasonCategories
        } else {
            ActivityFilterEngine.availableReasonCategories(uiState.transactions)
        }
    }
    val displayedItems = effectiveResult.items

    // Transaction Editor Sheet for editing approved transactions
    editingTransaction?.let { existing ->
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = existing,
            simProfiles = uiState.allSimProfiles,
            activeSimProfileId = uiState.activeSimProfileId,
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

    // Transaction Editor Sheet pre-filled for editing a pending SMS before approve
    editingPendingItem?.let { (pending, draftReason) ->
        val defaultIncomeCat = uiState.categories.firstOrNull { it.type == TransactionType.INCOME }
            ?: DefaultCategories.incomeDefaults.first()
        val prefilledTx = remember(pending, draftReason) {
            TransactionEntity(
                id = 0L,
                title = defaultIncomeCat.name,
                amount = pending.amount,
                type = TransactionType.INCOME,
                categoryId = defaultIncomeCat.id,
                dateEpochMillis = pending.dateEpochMillis,
                note = draftReason.trim(),
                paymentMethod = pending.senderName,
                source = TransactionSource.SMS,
                isApproved = true,
                createdAt = pending.createdAt,
                simProfileId = pending.simProfileId,
                smsSubscriptionId = pending.smsSubscriptionId
            )
        }
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = prefilledTx,
            simProfiles = uiState.allSimProfiles,
            activeSimProfileId = pending.simProfileId,
            onDismiss = { editingPendingItem = null },
            onSave = { editedTx ->
                onApprovePendingWithEdits(pending.id, editedTx)
                editingPendingItem = null
            },
            onDelete = null
        )
    }

    reasonHintTarget?.let { target ->
        ReasonHintDialog(
            item = target,
            allTransactions = uiState.transactions,
            onDismiss = { reasonHintTarget = null },
            onSave = { reason, applyAlways, pastIds ->
                onSaveReasonHint(target.transaction.id, reason, applyAlways, pastIds)
                reasonHintTarget = null
            }
        )
    }

    // Transaction Details Sheet (closing preserves all active Activity filters!)
    selectedDetailItem?.let { item ->
        TransactionDetailSheet(
            item = item,
            currencyCode = uiState.currencyCode,
            allTransactions = uiState.transactions,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
                selectedDetailItem = null
            },
            simProfiles = uiState.allSimProfiles,
            onMoveToSim = { txId, targetSimId ->
                onMoveTransactionToSim(txId, targetSimId)
                selectedDetailItem = null
            },
            onAskReasonHint = {
                reasonHintTarget = item
                selectedDetailItem = null
            },
            onToggleExcludeFromRunway = onToggleExcludeFromRunway
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("activity_list"),
            contentPadding = PaddingValues(
                start = tokens.spacing.md,
                end = tokens.spacing.md,
                top = tokens.spacing.md,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)
        ) {
            // 1. Header
            item(key = "activity_header") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.navActivity,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val activeSim = uiState.activeSimProfile
                        if (activeSim != null && uiState.allSimProfiles.size > 1) {
                            SimInlineBadge(profile = activeSim)
                        }
                    }
                    Text(
                        text = if (uiState.transactions.isEmpty()) {
                            strings.activityEmptySubtitle
                        } else {
                            strings.approvedCountText(uiState.transactions.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Pending Section at top (ONLY when pending SMS items exist)
            if (uiState.pendingSms.isNotEmpty()) {
                item(key = "activity_pending_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlowingIndicatorDot(color = MaterialTheme.colorScheme.primary, size = 8.dp)
                            Text(
                                text = strings.pendingReview,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = strings.pendingCountBadgeText(uiState.pendingSms.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = uiState.pendingSms,
                    key = { _, item -> "pending_${item.id}" }
                ) { _, item ->
                    val incomeCat = uiState.categories.firstOrNull { it.type == TransactionType.INCOME }
                        ?: DefaultCategories.incomeDefaults.first()
                    PendingSmsCard(
                        item = item,
                        currencyCode = uiState.currencyCode,
                        categoryName = incomeCat.name,
                        onReasonChange = { newReason -> onUpdatePendingReason(item.id, newReason) },
                        onApprove = { reason -> onApprovePending(item.id, incomeCat.id, reason) },
                        onReject = { onRejectPending(item.id) },
                        onEdit = { reason -> editingPendingItem = item to reason }
                    )
                }

                item(key = "activity_pending_divider") {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        HorizontalDivider(
                            color = financeColors.cardBorder.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.approvedHistory,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. Compact Payno Activity Find Tools (Search + Sort + Filter Panel + Reason-Category Chips)
            if (uiState.transactions.isNotEmpty()) {
                item(key = "activity_find_tools") {
                    ActivityFindToolsBar(
                        filterState = uiState.filterState,
                        availableCategories = availableCategories,
                        resultCount = effectiveResult.count,
                        resultTotal = effectiveResult.totalAmount,
                        currencyCode = uiState.currencyCode,
                        showSortMenu = showSortMenu,
                        onToggleSortMenu = { showSortMenu = it },
                        showFiltersPanel = showFiltersPanel,
                        onToggleFiltersPanel = { showFiltersPanel = !showFiltersPanel },
                        customMinAmountText = customMinAmountText,
                        onCustomMinAmountTextChange = { raw ->
                            customMinAmountText = raw
                            val parsed = raw.trim().toDoubleOrNull()
                            if (raw.isBlank()) {
                                onMinAmountChange(null)
                            } else if (parsed != null && parsed > 0.0) {
                                onMinAmountChange(parsed)
                            }
                        },
                        onSearchQueryChange = onSearchQueryChange,
                        onCategorySelect = onCategorySelect,
                        onSortSelect = { option ->
                            showSortMenu = false
                            onSortSelect(option)
                        },
                        onDirectionSelect = onDirectionSelect,
                        onPresetMinAmountSelect = { preset ->
                            customMinAmountText = ""
                            onMinAmountChange(preset)
                        },
                        onClearFilters = {
                            customMinAmountText = ""
                            showFiltersPanel = false
                            onClearFilters()
                        }
                    )
                }
            }

            // 4. Approved Transactions List
            if (uiState.transactions.isEmpty()) {
                item(key = "activity_empty") {
                    FinanceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.empty_state),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(140.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = strings.activityEmptyCard,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (displayedItems.isEmpty()) {
                item(key = "activity_no_match") {
                    FinanceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_no_match_empty"),
                        contentPadding = 20.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.noTransactionsMatch,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = strings.tryAnotherFilter,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (uiState.filterState.isFiltered) {
                                TextButton(
                                    onClick = {
                                        customMinAmountText = ""
                                        showFiltersPanel = false
                                        onClearFilters()
                                    },
                                    modifier = Modifier.testTag("activity_no_match_clear_button")
                                ) {
                                    Text(
                                        text = strings.clearFilters,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = displayedItems,
                    key = { _, item -> item.transaction.id }
                ) { index, item ->
                    TransactionRowItem(
                        item = item,
                        currencyCode = uiState.currencyCode,
                        showSourceLabel = true,
                        onClick = { selectedDetailItem = item }
                    )
                    if (index < displayedItems.lastIndex) {
                        HorizontalDivider(
                            color = financeColors.cardBorder.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityFindToolsBar(
    filterState: ActivityFilterState,
    availableCategories: List<String>,
    resultCount: Int,
    resultTotal: Double,
    currencyCode: String,
    showSortMenu: Boolean,
    onToggleSortMenu: (Boolean) -> Unit,
    showFiltersPanel: Boolean,
    onToggleFiltersPanel: () -> Unit,
    customMinAmountText: String,
    onCustomMinAmountTextChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (String?) -> Unit,
    onSortSelect: (ActivitySortOption) -> Unit,
    onDirectionSelect: (ActivityDirectionFilter) -> Unit,
    onPresetMinAmountSelect: (Double?) -> Unit,
    onClearFilters: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val chipSurfaceBg = if (financeColors.isDark) RichPathCardPrimary else Color(0xFFFFFFFF)
    val selectedChipBg = MaterialTheme.colorScheme.primary
    val selectedChipFg = MaterialTheme.colorScheme.onPrimary
    val advancedFilterCount = (if (filterState.direction != ActivityDirectionFilter.ALL) 1 else 0) +
        (if (filterState.minAmount != null && filterState.minAmount > 0.0) 1 else 0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_find_tools"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: Compact Search Box
        OutlinedTextField(
            value = filterState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = strings.searchPlaceholder,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = strings.searchCd,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (filterState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("activity_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.clearSearchCd,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = chipSurfaceBg,
                unfocusedContainerColor = chipSurfaceBg,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = financeColors.cardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("activity_search_input")
        )

        // Row 2: Compact Sort + Filter Toggle + Clear Filters
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Sort Menu Pill
            Box {
                CompactToolPill(
                    label = strings.activitySortLabel(filterState.sortOption),
                    selected = filterState.sortOption != ActivitySortOption.NEWEST,
                    leadingIcon = Icons.Rounded.SwapVert,
                    onClick = { onToggleSortMenu(true) },
                    modifier = Modifier.testTag("activity_sort_button")
                )
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { onToggleSortMenu(false) }
                ) {
                    ActivitySortOption.entries.forEach { option ->
                        val isSelected = option == filterState.sortOption
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.activitySortLabel(option),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            onClick = { onSortSelect(option) },
                            modifier = Modifier.testTag("activity_sort_option_${option.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // Amount & In/Out Filter Panel Toggle Pill
            val filterLabel = strings.filterCountLabel(advancedFilterCount)
            CompactToolPill(
                label = filterLabel,
                selected = showFiltersPanel || advancedFilterCount > 0,
                leadingIcon = Icons.Rounded.Tune,
                onClick = onToggleFiltersPanel,
                modifier = Modifier.testTag("activity_filter_toggle")
            )

            Spacer(modifier = Modifier.weight(1f))

            if (filterState.isFiltered) {
                TextButton(
                    onClick = onClearFilters,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("activity_clear_filters_button")
                ) {
                    Text(
                        text = strings.clearFilters,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Row 3: Expandable Compact Filter Panel (In/Out/All + Amount >100 / >500 / >1000 / custom)
        if (showFiltersPanel) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = chipSurfaceBg,
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("activity_filters_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Direction: All / In / Out
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(46.dp)
                        )
                        ActivityDirectionFilter.entries.forEach { dir ->
                            CompactChip(
                                label = strings.activityDirectionLabel(dir),
                                selected = filterState.direction == dir,
                                onClick = { onDirectionSelect(dir) },
                                modifier = Modifier.testTag("activity_dir_${dir.name.lowercase(Locale.US)}")
                            )
                        }
                    }

                    // Amount threshold presets: All / >100 / >500 / >1000
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.amountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(46.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                CompactChip(
                                    label = strings.allLabel,
                                    selected = filterState.minAmount == null,
                                    onClick = { onPresetMinAmountSelect(null) },
                                    modifier = Modifier.testTag("activity_amount_all")
                                )
                            }
                            items(AMOUNT_PRESETS) { preset ->
                                val label = ">${preset.toInt()}"
                                CompactChip(
                                    label = label,
                                    selected = filterState.minAmount == preset && customMinAmountText.isBlank(),
                                    onClick = { onPresetMinAmountSelect(preset) },
                                    modifier = Modifier.testTag("activity_amount_${preset.toInt()}")
                                )
                            }
                        }
                    }

                    // Custom greater-than ETB input
                    OutlinedTextField(
                        value = customMinAmountText,
                        onValueChange = onCustomMinAmountTextChange,
                        label = { Text("${strings.customGreaterThan} ($currencyCode)") },
                        placeholder = { Text("e.g. 250") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                            unfocusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = financeColors.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_custom_min_amount")
                    )
                }
            }
        }

        // Row 4: Horizontal Scrollable Reason-Category Chips (ONLY categories actually present)
        if (availableCategories.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("activity_category_chips_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "cat_all") {
                    val isAll = filterState.selectedCategory == null
                    Surface(
                        onClick = { onCategorySelect(null) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (isAll) selectedChipBg else chipSurfaceBg,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isAll) selectedChipBg else financeColors.cardBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("activity_category_chip_all")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = strings.allLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isAll) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isAll) selectedChipFg else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                items(availableCategories, key = { "cat_$it" }) { catName ->
                    val isSelected = filterState.selectedCategory.equals(catName, ignoreCase = true)
                    val safeTag = catName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                    Surface(
                        onClick = {
                            onCategorySelect(if (isSelected) null else catName)
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) selectedChipBg else chipSurfaceBg,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) selectedChipBg else financeColors.cardBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("activity_category_chip_$safeTag")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = catName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) selectedChipFg else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Row 5: Filtered Result Count + Total
        if (filterState.isFiltered) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
                    .testTag("activity_filtered_summary"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.resultCountText(resultCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = strings.totalLabelWithMoney(
                        FinanceFormatters.formatMoney(resultTotal, currencyCode)
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun CompactToolPill(
    label: String,
    selected: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = if (financeColors.isDark) 0.22f else 0.12f)
    } else if (financeColors.isDark) {
        RichPathCardPrimary
    } else {
        Color(0xFFFFFFFF)
    }
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
        ),
        modifier = modifier.heightIn(min = 38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
        ),
        modifier = modifier.heightIn(min = 32.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * RichPath Pending SMS Card with exactly 3 actions:
 * 1) Approve (1 tap)
 * 2) Edit before approve (opens reusable form pre-filled; Save approves)
 * 3) Reject (1 tap)
 */
@Composable
fun PendingSmsCard(
    item: PendingSmsEntity,
    currencyCode: String,
    categoryName: String,
    onReasonChange: (String) -> Unit = {},
    onApprove: (String) -> Unit,
    onReject: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    var reasonText by remember(item.id) { mutableStateOf(item.detectedReason) }

    FinanceCard(
        modifier = modifier.testTag("pending_sms_card_${item.id}"),
        glowAccent = true,
        contentPadding = 14.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Sender Pill + Date + Glowing Pending Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = item.senderName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = FinanceFormatters.formatDate(item.dateEpochMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // "Pending" Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("pending_badge_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GlowingIndicatorDot(color = MaterialTheme.colorScheme.primary, size = 5.dp)
                        Text(
                            text = strings.pendingBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Middle: Amount ETB + Category
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = FinanceFormatters.formatSignedMoney(
                        amount = item.amount,
                        currencyCode = currencyCode,
                        isPositive = true
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = financeColors.income,
                    modifier = Modifier.testTag("pending_amount_${item.id}")
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = categoryName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Detected Reason status + inline editable Reason field
            Text(
                text = strings.reasonWithValueText(reasonText),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (reasonText.isNotBlank()) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (reasonText.isNotBlank()) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("pending_reason_status_${item.id}")
            )

            OutlinedTextField(
                value = reasonText,
                onValueChange = { updated ->
                    reasonText = updated
                    onReasonChange(updated)
                },
                label = { Text(strings.reasonLabel) },
                placeholder = { Text(strings.typeReasonPlaceholder) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                    unfocusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_reason_input_${item.id}")
            )

            // Reference ID metadata if present (kept separate from reason)
            if (!item.referenceId.isNullOrBlank()) {
                Text(
                    text = strings.refLabelText(item.referenceId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("pending_ref_${item.id}")
                )
            }

            // Exactly 3 Actions: Approve (1 tap), Edit, Reject (1 tap)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Approve (1 tap)
                Button(
                    onClick = { onApprove(reasonText.trim()) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("pending_approve_button_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.approveLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                // 2. Edit before approve
                OutlinedButton(
                    onClick = { onEdit(reasonText.trim()) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("pending_edit_button_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.editLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 3. Reject (1 tap)
                TextButton(
                    onClick = onReject,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("pending_reject_button_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = strings.rejectLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TransactionsScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        TransactionsScreen(
            uiState = TransactionsUiState(
                currencyCode = "ETB",
                transactions = SamplePreviewData.transactions,
                categories = SamplePreviewData.categories,
                pendingSms = listOf(
                    PendingSmsEntity(
                        id = 1L,
                        senderName = "Telebirr",
                        rawSender = "127",
                        amount = 1500.0,
                        dateEpochMillis = System.currentTimeMillis(),
                        referenceId = "TB12345678",
                        dedupeKey = "REF:TELEBIRR:TB12345678",
                        bodyPreview = "You have received ETB 1,500.00 from Abebe Kebede."
                    )
                )
            ),
            onSaveTransaction = {},
            onDeleteTransaction = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TransactionsScreenEmptyPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        TransactionsScreen(
            uiState = TransactionsUiState(
                currencyCode = "ETB",
                transactions = emptyList(),
                categories = SamplePreviewData.categories,
                pendingSms = emptyList()
            ),
            onSaveTransaction = {},
            onDeleteTransaction = {}
        )
    }
}
