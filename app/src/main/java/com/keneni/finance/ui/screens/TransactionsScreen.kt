package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.EmptyStateCard
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.DateFilterOption
import com.keneni.finance.ui.viewmodel.TransactionsFilterState
import com.keneni.finance.ui.viewmodel.TransactionsUiState
import com.keneni.finance.ui.viewmodel.TransactionsViewModel

@Composable
fun TransactionsRoute(
    viewModel: TransactionsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TransactionsScreen(
        uiState = uiState,
        onSearchChange = viewModel::updateSearch,
        onTypeFilterChange = viewModel::setTypeFilter,
        onDateFilterChange = viewModel::setDateFilter,
        onCategoryFilterChange = viewModel::setCategoryFilter,
        onClearFilters = viewModel::clearFilters,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction
    )
}

@Composable
fun TransactionsScreen(
    uiState: TransactionsUiState,
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (TransactionType?) -> Unit,
    onDateFilterChange: (DateFilterOption) -> Unit,
    onCategoryFilterChange: (Long?) -> Unit,
    onClearFilters: () -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var showDateDropdown by remember { mutableStateOf(false) }
    var showCategoryDropdown by remember { mutableStateOf(false) }

    val hasActiveFilter = uiState.filter.searchQuery.isNotBlank() ||
        uiState.filter.typeFilter != null ||
        uiState.filter.dateFilter != DateFilterOption.ALL ||
        uiState.filter.categoryIdFilter != null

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
            },
            onDelete = {
                onDeleteTransaction(item.transaction.id)
                selectedDetailItem = null
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("transactions_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_quick_add)
                )
            }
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Title Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Transactions",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${uiState.transactions.size} entries shown",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasActiveFilter) {
                            TextButton(
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("transactions_clear_filters")
                            ) {
                                Text("Reset Filters")
                            }
                        }
                    }
                }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = uiState.filter.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search title, category, method, note...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.cd_search)
                            )
                        },
                        trailingIcon = {
                            if (uiState.filter.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transactions_search_input")
                    )
                }

                // Filter Chips Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = uiState.filter.typeFilter == null,
                            onClick = { onTypeFilterChange(null) },
                            label = { Text("All") },
                            modifier = Modifier.testTag("filter_type_all")
                        )
                        FilterChip(
                            selected = uiState.filter.typeFilter == TransactionType.INCOME,
                            onClick = { onTypeFilterChange(TransactionType.INCOME) },
                            label = { Text("Income") },
                            modifier = Modifier.testTag("filter_type_income")
                        )
                        FilterChip(
                            selected = uiState.filter.typeFilter == TransactionType.EXPENSE,
                            onClick = { onTypeFilterChange(TransactionType.EXPENSE) },
                            label = { Text("Expenses") },
                            modifier = Modifier.testTag("filter_type_expense")
                        )

                        // Date filter dropdown chip
                        Box {
                            FilterChip(
                                selected = uiState.filter.dateFilter != DateFilterOption.ALL,
                                onClick = { showDateDropdown = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.FilterList,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(uiState.filter.dateFilter.label) },
                                modifier = Modifier.testTag("filter_date_chip")
                            )
                            DropdownMenu(
                                expanded = showDateDropdown,
                                onDismissRequest = { showDateDropdown = false }
                            ) {
                                DateFilterOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            onDateFilterChange(option)
                                            showDateDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        // Category filter dropdown chip
                        Box {
                            val selectedCatName = uiState.categories
                                .firstOrNull { it.id == uiState.filter.categoryIdFilter }?.name
                            FilterChip(
                                selected = selectedCatName != null,
                                onClick = { showCategoryDropdown = true },
                                label = { Text(selectedCatName ?: "Category") },
                                modifier = Modifier.testTag("filter_category_chip")
                            )
                            DropdownMenu(
                                expanded = showCategoryDropdown,
                                onDismissRequest = { showCategoryDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Categories") },
                                    onClick = {
                                        onCategoryFilterChange(null)
                                        showCategoryDropdown = false
                                    }
                                )
                                uiState.categories.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text("${cat.name} (${cat.type.name.lowercase()})") },
                                        onClick = {
                                            onCategoryFilterChange(cat.id)
                                            showCategoryDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Filtered Totals Bar
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, financeColors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Income",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FinanceFormatters.formatMoney(
                                        uiState.filteredIncomeTotal,
                                        uiState.currencyCode
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.income
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Expenses",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FinanceFormatters.formatMoney(
                                        uiState.filteredExpenseTotal,
                                        uiState.currencyCode
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.expense
                                )
                            }
                        }
                    }
                }

                // Grouped Transactions List or Empty State
                if (uiState.transactions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.ReceiptLong,
                            title = if (uiState.totalCountInDb == 0) "No Transactions Yet" else "No Matching Transactions",
                            subtitle = if (uiState.totalCountInDb == 0) {
                                "Tap the + button to record your first income or expense in ${uiState.currencyCode}."
                            } else {
                                "Try clearing your search query or adjusting the active filters."
                            },
                            primaryActionLabel = if (uiState.totalCountInDb == 0) "Add Transaction" else "Reset Filters",
                            onPrimaryAction = {
                                if (uiState.totalCountInDb == 0) showAddSheet = true else onClearFilters()
                            }
                        )
                    }
                } else {
                    uiState.groupedTransactions.forEach { (dateLabel, items) ->
                        item(key = "header_$dateLabel") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                                FinanceCard(contentPadding = 12.dp) {
                                    items.forEachIndexed { index, item ->
                                        TransactionRowItem(
                                            item = item,
                                            currencyCode = uiState.currencyCode,
                                            onClick = { selectedDetailItem = item }
                                        )
                                        if (index < items.lastIndex) {
                                            HorizontalDivider(
                                                color = financeColors.cardBorder.copy(alpha = 0.6f)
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
}

@Preview(showBackground = true)
@Composable
private fun TransactionsScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        TransactionsScreen(
            uiState = TransactionsUiState(
                filter = TransactionsFilterState(),
                currencyCode = "ETB",
                transactions = SamplePreviewData.transactions,
                groupedTransactions = mapOf("Dec 03, 2026" to SamplePreviewData.transactions),
                filteredIncomeTotal = 6500.0,
                filteredExpenseTotal = 2420.0,
                categories = SamplePreviewData.categories,
                totalCountInDb = 4
            ),
            onSearchChange = {},
            onTypeFilterChange = {},
            onDateFilterChange = {},
            onCategoryFilterChange = {},
            onClearFilters = {},
            onSaveTransaction = {},
            onDeleteTransaction = {}
        )
    }
}
