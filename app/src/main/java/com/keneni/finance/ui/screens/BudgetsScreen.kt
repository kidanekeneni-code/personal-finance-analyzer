package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.EmptyStateCard
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.MonthSelectorBar
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.BudgetsUiState
import com.keneni.finance.ui.viewmodel.BudgetsViewModel
import com.keneni.finance.ui.viewmodel.CategoryBudgetProgress
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun BudgetsRoute(
    viewModel: BudgetsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetsScreen(
        uiState = uiState,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onSaveBudget = viewModel::saveBudget,
        onDeleteBudget = viewModel::deleteBudget
    )
}

private data class BudgetEditTarget(
    val categoryId: Long,
    val initialLimit: Double?
)

@Composable
fun BudgetsScreen(
    uiState: BudgetsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveBudget: (categoryId: Long, limitAmount: Double) -> Unit,
    onDeleteBudget: (budgetId: Long) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var editTarget by remember { mutableStateOf<BudgetEditTarget?>(null) }
    var budgetToDelete by remember { mutableStateOf<Pair<Long, String>?>(null) }

    editTarget?.let { target ->
        BudgetEditorSheet(
            expenseCategories = uiState.expenseCategories,
            currencyCode = uiState.currencyCode,
            initialCategoryId = target.categoryId,
            initialLimit = target.initialLimit,
            onDismiss = { editTarget = null },
            onSave = { catId, amount ->
                onSaveBudget(catId, amount)
                editTarget = null
            }
        )
    }

    budgetToDelete?.let { (id, label) ->
        AlertDialog(
            onDismissRequest = { budgetToDelete = null },
            title = { Text("Remove Budget?") },
            text = { Text("Delete the monthly limit for $label?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBudget(id)
                        budgetToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { budgetToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val defaultCat = uiState.expenseCategories.firstOrNull()?.id
                        ?: BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
                    editTarget = BudgetEditTarget(defaultCat, null)
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("budgets_add_fab")
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = "Create budget")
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Budgets",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Set monthly spending caps and monitor every category",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    MonthSelectorBar(
                        selectedMonth = uiState.selectedMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth
                    )
                }

                // Total Monthly Budget Overview Card
                item {
                    OverallBudgetCard(
                        uiState = uiState,
                        onSetOrEditOverall = {
                            editTarget = BudgetEditTarget(
                                categoryId = BudgetEntity.OVERALL_BUDGET_CATEGORY_ID,
                                initialLimit = uiState.overallBudget?.limitAmount
                            )
                        }
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Category Budgets",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(
                            onClick = {
                                val firstCatId = uiState.expenseCategories.firstOrNull()?.id
                                    ?: BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
                                editTarget = BudgetEditTarget(firstCatId, null)
                            },
                            modifier = Modifier.testTag("budgets_add_category_button")
                        ) {
                            Text("+ Add Limit")
                        }
                    }
                }

                if (uiState.categoryBudgets.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Savings,
                            title = "No Category Budgets Yet",
                            subtitle = "Assign limits to Food, Transport, Education, or other categories to stay on track this month.",
                            primaryActionLabel = "Create Category Budget",
                            onPrimaryAction = {
                                val firstCatId = uiState.expenseCategories.firstOrNull()?.id
                                    ?: BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
                                editTarget = BudgetEditTarget(firstCatId, null)
                            }
                        )
                    }
                } else {
                    items(uiState.categoryBudgets, key = { it.budgetId }) { item ->
                        CategoryBudgetCard(
                            item = item,
                            currencyCode = uiState.currencyCode,
                            onEdit = {
                                editTarget = BudgetEditTarget(
                                    categoryId = item.category.id,
                                    initialLimit = item.limitAmount
                                )
                            },
                            onDelete = {
                                budgetToDelete = item.budgetId to item.category.name
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverallBudgetCard(
    uiState: BudgetsUiState,
    onSetOrEditOverall: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val hasOverall = uiState.overallLimit > 0.0
    val isOver = hasOverall && uiState.totalSpentThisMonth > uiState.overallLimit
    val statusColor = when {
        !hasOverall -> MaterialTheme.colorScheme.primary
        isOver -> financeColors.expense
        uiState.overallPercentageInt >= 80 -> financeColors.warning
        else -> financeColors.income
    }

    FinanceCard(contentPadding = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Total Monthly Budget",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (hasOverall) {
                        FinanceFormatters.formatMoney(uiState.overallLimit, uiState.currencyCode)
                    } else {
                        "Not Set"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            OutlinedButton(
                onClick = onSetOrEditOverall,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("budgets_edit_overall_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (hasOverall) "Edit" else "Set")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LinearProgressIndicator(
            progress = { uiState.overallProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp)),
            color = statusColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Spent",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FinanceFormatters.formatMoney(uiState.totalSpentThisMonth, uiState.currencyCode),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = financeColors.expense
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Used",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (hasOverall) "${uiState.overallPercentageInt}%" else "—",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = statusColor
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isOver) "Over Budget" else "Remaining",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (hasOverall) {
                        FinanceFormatters.formatMoney(abs(uiState.overallRemaining), uiState.currencyCode)
                    } else {
                        "—"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isOver) financeColors.expense else financeColors.income
                )
            }
        }
    }
}

@Composable
private fun CategoryBudgetCard(
    item: CategoryBudgetProgress,
    currencyCode: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val barColor = when {
        item.isOverBudget -> financeColors.expense
        item.percentageInt >= 80 -> financeColors.warning
        else -> Color(item.category.colorHex)
    }

    FinanceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                iconKey = item.category.iconKey,
                colorHex = item.category.colorHex
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.category.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (item.isOverBudget) {
                        "Over by ${FinanceFormatters.formatMoney(abs(item.remainingAmount), currencyCode)}"
                    } else {
                        "${FinanceFormatters.formatMoney(item.remainingAmount, currencyCode)} left"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.isOverBudget) financeColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit ${item.category.name} budget",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${item.category.name} budget",
                    tint = financeColors.expense
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LinearProgressIndicator(
            progress = { item.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${FinanceFormatters.formatMoney(item.spentAmount, currencyCode)} spent",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${item.percentageInt}% of ${FinanceFormatters.formatMoney(item.limitAmount, currencyCode)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = barColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BudgetEditorSheet(
    expenseCategories: List<CategoryEntity>,
    currencyCode: String,
    initialCategoryId: Long,
    initialLimit: Double?,
    onDismiss: () -> Unit,
    onSave: (Long, Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current

    var selectedCategoryId by remember(initialCategoryId) { mutableLongStateOf(initialCategoryId) }
    var limitText by remember(initialLimit) {
        mutableStateOf(
            initialLimit?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (initialLimit == null) "Create Monthly Budget" else "Edit Monthly Budget",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Budget Scope",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isOverallSelected = selectedCategoryId == BudgetEntity.OVERALL_BUDGET_CATEGORY_ID
                    Surface(
                        onClick = { selectedCategoryId = BudgetEntity.OVERALL_BUDGET_CATEGORY_ID },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isOverallSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isOverallSelected) 1.5.dp else 1.dp,
                            color = if (isOverallSelected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                        )
                    ) {
                        Text(
                            text = "Total Monthly Budget",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }

                    expenseCategories.forEach { cat ->
                        val isSelected = selectedCategoryId == cat.id
                        val catColor = Color(cat.colorHex)
                        Surface(
                            onClick = { selectedCategoryId = cat.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) catColor.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) catColor else financeColors.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = CategoryIcons.iconFor(cat.iconKey),
                                    contentDescription = null,
                                    tint = catColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = limitText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        limitText = input
                        errorText = null
                    }
                },
                label = { Text("Monthly Limit ($currencyCode)") },
                placeholder = { Text("e.g. 2500") },
                isError = errorText != null,
                supportingText = errorText?.let { err -> { Text(err) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_limit_input")
            )

            Button(
                onClick = {
                    val amount = limitText.toDoubleOrNull()
                    if (amount == null || amount <= 0.0) {
                        errorText = "Enter a valid budget limit greater than 0"
                        return@Button
                    }
                    onSave(selectedCategoryId, amount)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("budget_save_button")
            ) {
                Text("Save Budget", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BudgetsScreenPreview() {
    val cats = SamplePreviewData.categories.filter { it.type == com.keneni.finance.data.local.entity.TransactionType.EXPENSE }
    PersonalFinanceTheme(darkTheme = true) {
        BudgetsScreen(
            uiState = BudgetsUiState(
                selectedMonth = YearMonth.of(2026, 12),
                currencyCode = "ETB",
                overallBudget = SamplePreviewData.budgets.first(),
                totalSpentThisMonth = 2420.0,
                categoryBudgets = listOf(
                    CategoryBudgetProgress(2L, cats[0], 2000.0, 850.0),
                    CategoryBudgetProgress(3L, cats[1], 800.0, 420.0),
                    CategoryBudgetProgress(4L, cats[2], 1500.0, 1150.0)
                ),
                expenseCategories = cats
            ),
            onPreviousMonth = {},
            onNextMonth = {},
            onSaveBudget = { _, _ -> },
            onDeleteBudget = {}
        )
    }
}
