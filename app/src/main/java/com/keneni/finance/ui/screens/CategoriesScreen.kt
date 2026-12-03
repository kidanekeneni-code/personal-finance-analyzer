package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.RichPathPrimaryFab
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.viewmodel.CategoriesUiState
import com.keneni.finance.ui.viewmodel.CategoriesViewModel

@Composable
fun CategoriesRoute(
    viewModel: CategoriesViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CategoriesScreen(
        uiState = uiState,
        onSelectType = viewModel::selectType,
        onSaveCategory = viewModel::saveCategory,
        onDeleteCustomCategory = viewModel::deleteCustomCategory
    )
}

@Composable
fun CategoriesScreen(
    uiState: CategoriesUiState,
    onSelectType: (TransactionType) -> Unit,
    onSaveCategory: (CategoryEntity) -> Unit,
    onDeleteCustomCategory: (CategoryEntity) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deletingCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    if (showCreateSheet || editingCategory != null) {
        CategoryEditorSheet(
            initialType = editingCategory?.type ?: uiState.selectedType,
            existingCategory = editingCategory,
            onDismiss = {
                showCreateSheet = false
                editingCategory = null
            },
            onSave = { category ->
                onSaveCategory(category)
                showCreateSheet = false
                editingCategory = null
            }
        )
    }

    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Delete Category?") },
            text = {
                Text("Delete \"${cat.name}\"? Existing transactions under this category will be safely moved to Other.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomCategory(cat)
                        deletingCategory = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            RichPathPrimaryFab(
                onClick = { showCreateSheet = true },
                contentDescription = "Add custom category",
                modifier = Modifier.testTag("categories_add_fab")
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
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                        Text(
                            text = "Categories",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Organize income and expenses with custom icons and colors",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Segmented Tabs
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryTabPill(
                            label = "Expense (${uiState.expenseCategories.size})",
                            selected = uiState.selectedType == TransactionType.EXPENSE,
                            activeColor = financeColors.expense,
                            activeContainer = financeColors.expenseContainer,
                            onClick = { onSelectType(TransactionType.EXPENSE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("categories_tab_expense")
                        )
                        CategoryTabPill(
                            label = "Income (${uiState.incomeCategories.size})",
                            selected = uiState.selectedType == TransactionType.INCOME,
                            activeColor = financeColors.income,
                            activeContainer = financeColors.incomeContainer,
                            onClick = { onSelectType(TransactionType.INCOME) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("categories_tab_income")
                        )
                    }
                }

                items(uiState.activeCategories, key = { it.id }) { category ->
                    val txCount = uiState.transactionCounts[category.id] ?: 0
                    FinanceCard(contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(
                                iconKey = category.iconKey,
                                colorHex = category.colorHex,
                                size = 46.dp,
                                iconSize = 23.dp
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = category.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!category.isDefault) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = "Custom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "$txCount ${if (txCount == 1) "transaction" else "transactions"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { editingCategory = category }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit ${category.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!category.isDefault) {
                                IconButton(onClick = { deletingCategory = category }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${category.name}",
                                        tint = financeColors.expense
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

@Composable
private fun CategoryTabPill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeContainer
        else if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) activeColor else financeColors.cardBorder
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorSheet(
    initialType: TransactionType,
    existingCategory: CategoryEntity?,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current

    var name by remember(existingCategory) { mutableStateOf(existingCategory?.name ?: "") }
    var type by remember(existingCategory, initialType) {
        mutableStateOf(existingCategory?.type ?: initialType)
    }
    var selectedIconKey by remember(existingCategory) {
        mutableStateOf(
            existingCategory?.iconKey
                ?: if (initialType == TransactionType.INCOME) "allowance" else "food"
        )
    }
    var selectedColorHex by remember(existingCategory) {
        mutableLongStateOf(
            existingCategory?.colorHex
                ?: if (initialType == TransactionType.INCOME) 0xFF55D69A else 0xFFFF6B00
        )
    }
    var nameError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CategoryIconBadge(
                    iconKey = selectedIconKey,
                    colorHex = selectedColorHex,
                    size = 48.dp,
                    iconSize = 24.dp
                )
                Column {
                    Text(
                        text = if (existingCategory == null) "New Category" else "Edit Category",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (type == TransactionType.INCOME) "Income category" else "Expense category",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (existingCategory == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryTabPill(
                        label = "Expense",
                        selected = type == TransactionType.EXPENSE,
                        activeColor = financeColors.expense,
                        activeContainer = financeColors.expenseContainer,
                        onClick = { type = TransactionType.EXPENSE },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryTabPill(
                        label = "Income",
                        selected = type == TransactionType.INCOME,
                        activeColor = financeColors.income,
                        activeContainer = financeColors.incomeContainer,
                        onClick = { type = TransactionType.INCOME },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = { Text("Category Name") },
                placeholder = { Text("e.g. Books, Coffee, Scholarship") },
                isError = nameError != null,
                supportingText = nameError?.let { err -> { Text(err) } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                    unfocusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input")
            )

            // Color Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryIcons.paletteHexColors.forEach { hex ->
                        val isSelected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected color",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Icon Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIcons.allOptions.forEach { option ->
                        val isSelected = selectedIconKey == option.key
                        val activeColor = Color(selectedColorHex)
                        Surface(
                            onClick = { selectedIconKey = option.key },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) activeColor.copy(alpha = 0.22f)
                            else if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) activeColor else financeColors.cardBorder
                            ),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = option.label,
                                    tint = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Category name is required"
                        return@Button
                    }
                    onSave(
                        CategoryEntity(
                            id = existingCategory?.id ?: 0L,
                            name = trimmed,
                            type = type,
                            iconKey = selectedIconKey,
                            colorHex = selectedColorHex,
                            isDefault = existingCategory?.isDefault ?: false
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("category_save_button")
            ) {
                Text(
                    text = if (existingCategory == null) "Add Category" else "Save Changes",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CategoriesScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        CategoriesScreen(
            uiState = CategoriesUiState(
                selectedType = TransactionType.EXPENSE,
                incomeCategories = SamplePreviewData.categories.filter { it.type == TransactionType.INCOME },
                expenseCategories = SamplePreviewData.categories.filter { it.type == TransactionType.EXPENSE },
                transactionCounts = mapOf(7L to 3, 8L to 2, 9L to 1)
            ),
            onSelectType = {},
            onSaveCategory = {},
            onDeleteCustomCategory = {}
        )
    }
}
