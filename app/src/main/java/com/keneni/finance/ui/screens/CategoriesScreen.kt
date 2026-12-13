package com.keneni.finance.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.ui.components.CategoryIconBadge
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.PaynoBackground
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.CategoryValidationError
import com.keneni.finance.ui.util.CategoryValidator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.viewmodel.CategoriesUiState
import com.keneni.finance.ui.viewmodel.CategoriesViewModel

@Composable
fun CategoriesRoute(
    viewModel: CategoriesViewModel,
    onNavigateBack: (() -> Unit)? = null,
    initialEditCategoryName: String? = null,
    initialEditCategoryType: TransactionType? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CategoriesScreen(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        initialEditCategoryName = initialEditCategoryName,
        initialEditCategoryType = initialEditCategoryType,
        onSelectType = viewModel::selectType,
        onClearError = viewModel::clearError,
        onCreateCategory = viewModel::createCategory,
        onUpdateCategory = viewModel::updateCategory,
        onDeleteCategoryAndMove = viewModel::deleteCategoryAndMove,
        onMergeCategories = viewModel::mergeCategories
    )
}

@Composable
fun CategoriesScreen(
    uiState: CategoriesUiState,
    onNavigateBack: (() -> Unit)? = null,
    initialEditCategoryName: String? = null,
    initialEditCategoryType: TransactionType? = null,
    onSelectType: (TransactionType) -> Unit = {},
    onClearError: () -> Unit = {},
    onCreateCategory: (name: String, type: TransactionType, iconKey: String, colorHex: Long, onSuccess: () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onUpdateCategory: (categoryId: Long, newName: String, iconKey: String, colorHex: Long, onSuccess: () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onDeleteCategoryAndMove: (sourceCategoryId: Long, targetCategoryId: Long?, onDone: () -> Unit) -> Unit = { _, _, _ -> },
    onMergeCategories: (sourceCategoryId: Long, targetCategoryId: Long, onDone: () -> Unit) -> Unit = { _, _, _ -> }
) {
    if (onNavigateBack != null) {
        BackHandler(onBack = onNavigateBack)
    }

    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current

    var showCreateSheet by remember { mutableStateOf(false) }
    var prefillCreateName by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deletingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var handledInitialEdit by remember(initialEditCategoryName, initialEditCategoryType) {
        mutableStateOf(false)
    }

    LaunchedEffect(
        initialEditCategoryName,
        initialEditCategoryType,
        uiState.expenseCategories,
        uiState.incomeCategories
    ) {
        if (!handledInitialEdit && !initialEditCategoryName.isNullOrBlank()) {
            val allLoaded = uiState.expenseCategories + uiState.incomeCategories
            if (allLoaded.isNotEmpty()) {
                handledInitialEdit = true
                val desiredType = initialEditCategoryType ?: TransactionType.EXPENSE
                onSelectType(desiredType)
                val pool = if (desiredType == TransactionType.INCOME) uiState.incomeCategories else uiState.expenseCategories
                val match = pool.firstOrNull {
                    it.name.equals(initialEditCategoryName.trim(), ignoreCase = true)
                }
                if (match != null && !CategoryValidator.isProtectedNotFound(match)) {
                    editingCategory = match
                } else if (!CategoryValidator.isProtectedNotFoundName(initialEditCategoryName)) {
                    prefillCreateName = initialEditCategoryName.trim()
                    showCreateSheet = true
                }
            }
        }
    }

    if (showCreateSheet || editingCategory != null) {
        val currentEditing = editingCategory
        val activeType = currentEditing?.type ?: uiState.selectedType
        val sameTypePool = if (activeType == TransactionType.INCOME) {
            uiState.incomeCategories
        } else {
            uiState.expenseCategories
        }
        val mergeTargets = if (currentEditing != null && !CategoryValidator.isProtectedNotFound(currentEditing)) {
            sameTypePool.filter {
                it.id != currentEditing.id && !CategoryValidator.isProtectedNotFound(it)
            }
        } else {
            emptyList()
        }

        CategoryEditorSheet(
            initialType = activeType,
            initialPrefillName = prefillCreateName,
            existingCategory = currentEditing,
            allCategories = uiState.expenseCategories + uiState.incomeCategories,
            mergeTargets = mergeTargets,
            sourceTxCount = currentEditing?.let { uiState.transactionCounts[it.id] ?: 0 } ?: 0,
            repositoryError = uiState.pendingEditError,
            onClearError = onClearError,
            onDismiss = {
                showCreateSheet = false
                prefillCreateName = ""
                editingCategory = null
                onClearError()
            },
            onSaveNew = { name, type, iconKey, colorHex ->
                onCreateCategory(name, type, iconKey, colorHex) {
                    showCreateSheet = false
                    prefillCreateName = ""
                    onClearError()
                }
            },
            onSaveEdit = { categoryId, newName, iconKey, colorHex ->
                onUpdateCategory(categoryId, newName, iconKey, colorHex) {
                    editingCategory = null
                    onClearError()
                }
            },
            onMergeInto = { sourceId, targetId ->
                onMergeCategories(sourceId, targetId) {
                    editingCategory = null
                    onClearError()
                }
            }
        )
    }

    deletingCategory?.let { sourceCat ->
        val txCount = uiState.transactionCounts[sourceCat.id] ?: 0
        val totalAmt = uiState.categoryTotals[sourceCat.id] ?: 0.0
        val sameTypeCategories = if (sourceCat.type == TransactionType.INCOME) {
            uiState.incomeCategories
        } else {
            uiState.expenseCategories
        }
        val notFoundCat = sameTypeCategories.firstOrNull { CategoryValidator.isProtectedNotFound(it) }
        val otherTargets = sameTypeCategories.filter {
            it.id != sourceCat.id && !CategoryValidator.isProtectedNotFound(it)
        }

        DeleteCategoryDialog(
            sourceCategory = sourceCat,
            txCount = txCount,
            formattedTotal = FinanceFormatters.formatMoney(totalAmt, uiState.currencyCode),
            notFoundCategory = notFoundCat,
            otherTargets = otherTargets,
            onDismiss = { deletingCategory = null },
            onConfirmDelete = { targetCategoryId ->
                onDeleteCategoryAndMove(sourceCat.id, targetCategoryId) {
                    deletingCategory = null
                }
            }
        )
    }

    PaynoBackground {
        Scaffold(
            containerColor = Color.Transparent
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
                        .widthIn(max = 720.dp)
                        .testTag("categories_screen"),
                    contentPadding = PaddingValues(
                        start = tokens.spacing.md,
                        end = tokens.spacing.md,
                        top = tokens.spacing.md,
                        bottom = 36.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)
                ) {
                    // Header row: Back + Title + Add Button
                    item(key = "categories_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onNavigateBack != null) {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("categories_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = strings.backCd,
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.categoriesTitle,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = strings.categoriesSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    onClearError()
                                    prefillCreateName = ""
                                    showCreateSheet = true
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("categories_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = strings.addCategoryCd
                                )
                            }
                        }
                    }

                    // Segmented Tabs
                    item(key = "categories_tabs") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryTabPill(
                                label = strings.expenseTabCount(uiState.expenseCategories.size),
                                selected = uiState.selectedType == TransactionType.EXPENSE,
                                activeColor = financeColors.expense,
                                activeContainer = financeColors.expenseContainer,
                                onClick = { onSelectType(TransactionType.EXPENSE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("categories_tab_expense")
                            )
                            CategoryTabPill(
                                label = strings.incomeTabCount(uiState.incomeCategories.size),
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
                        val totalAmt = uiState.categoryTotals[category.id] ?: 0.0
                        val isProtected = CategoryValidator.isProtectedNotFound(category)
                        val formattedTotal = FinanceFormatters.formatMoney(totalAmt, uiState.currencyCode)
                        val subtitleLine = "${strings.categoryTxCountText(txCount)} • $formattedTotal"

                        FinanceCard(contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("category_row_${category.id}"),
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
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!category.isDefault) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = strings.categoryCustomBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitleLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isProtected) {
                                        Text(
                                            text = strings.notFoundCategoryProtectedHint,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!isProtected) {
                                    IconButton(
                                        onClick = {
                                            onClearError()
                                            editingCategory = category
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("category_edit_button_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "${strings.editCategoryCd} ${category.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingCategory = category },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("category_delete_button_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "${strings.deleteCategoryCd} ${category.name}",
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
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeleteCategoryDialog(
    sourceCategory: CategoryEntity,
    txCount: Int,
    formattedTotal: String,
    notFoundCategory: CategoryEntity?,
    otherTargets: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onConfirmDelete: (targetCategoryId: Long?) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current

    // null represents "Not found" fallback
    var selectedTargetId by remember(sourceCategory.id) { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = strings.deleteCategoryTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = strings.deleteCategoryMoveBody(sourceCategory.name, txCount, formattedTotal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (txCount > 0 || otherTargets.isNotEmpty()) {
                    Text(
                        text = strings.moveTransactionsToLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val notFoundLabel = notFoundCategory?.name ?: ReasonCategoryClassifier.CATEGORY_NOT_FOUND
                        DeleteMoveTargetRow(
                            label = notFoundLabel,
                            iconKey = notFoundCategory?.iconKey ?: "not_found",
                            colorHex = notFoundCategory?.colorHex ?: 0xFF94A3B8,
                            selected = selectedTargetId == null,
                            onClick = { selectedTargetId = null },
                            modifier = Modifier.testTag("delete_target_not_found")
                        )

                        otherTargets.forEach { target ->
                            DeleteMoveTargetRow(
                                label = target.name,
                                iconKey = target.iconKey,
                                colorHex = target.colorHex,
                                selected = selectedTargetId == target.id,
                                onClick = { selectedTargetId = target.id },
                                modifier = Modifier.testTag("delete_target_${target.id}")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmDelete(selectedTargetId) },
                colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense),
                modifier = Modifier.testTag("category_delete_confirm_button")
            ) {
                Text(strings.deleteLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelLabel)
            }
        }
    )
}

@Composable
private fun DeleteMoveTargetRow(
    label: String,
    iconKey: String,
    colorHex: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else Color.Transparent,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CategoryIconBadge(
                iconKey = iconKey,
                colorHex = colorHex,
                size = 32.dp,
                iconSize = 17.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorSheet(
    initialType: TransactionType,
    initialPrefillName: String = "",
    existingCategory: CategoryEntity?,
    allCategories: List<CategoryEntity>,
    mergeTargets: List<CategoryEntity>,
    sourceTxCount: Int,
    repositoryError: CategoryValidationError?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSaveNew: (name: String, type: TransactionType, iconKey: String, colorHex: Long) -> Unit,
    onSaveEdit: (categoryId: Long, newName: String, iconKey: String, colorHex: Long) -> Unit,
    onMergeInto: (sourceCategoryId: Long, targetCategoryId: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current

    var name by remember(existingCategory, initialPrefillName) {
        mutableStateOf(existingCategory?.name ?: initialPrefillName)
    }
    var type by remember(existingCategory, initialType) {
        mutableStateOf(existingCategory?.type ?: initialType)
    }
    var selectedIconKey by remember(existingCategory) {
        mutableStateOf(
            existingCategory?.iconKey
                ?: if (initialType == TransactionType.INCOME) "salary" else "coffee"
        )
    }
    var selectedColorHex by remember(existingCategory) {
        mutableLongStateOf(
            existingCategory?.colorHex
                ?: if (initialType == TransactionType.INCOME) 0xFF22C55E else 0xFFF97316
        )
    }
    var localError by remember(existingCategory) { mutableStateOf<CategoryValidationError?>(null) }
    var showMergePicker by remember { mutableStateOf(false) }
    var pendingMergeTarget by remember { mutableStateOf<CategoryEntity?>(null) }

    val displayedError = localError ?: repositoryError

    if (showMergePicker && existingCategory != null) {
        AlertDialog(
            onDismissRequest = { showMergePicker = false },
            title = { Text(strings.mergeIntoTitle) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    mergeTargets.forEach { target ->
                        DeleteMoveTargetRow(
                            label = target.name,
                            iconKey = target.iconKey,
                            colorHex = target.colorHex,
                            selected = false,
                            onClick = {
                                showMergePicker = false
                                pendingMergeTarget = target
                            },
                            modifier = Modifier.testTag("merge_target_${target.id}")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMergePicker = false }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    pendingMergeTarget?.let { target ->
        val sourceCat = existingCategory
        if (sourceCat != null) {
            AlertDialog(
                onDismissRequest = { pendingMergeTarget = null },
                title = { Text(strings.mergeCategoryLabel) },
                text = {
                    Text(strings.mergeCategoryBody(sourceCat.name, target.name, sourceTxCount))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingMergeTarget = null
                            onMergeInto(sourceCat.id, target.id)
                        },
                        modifier = Modifier.testTag("category_merge_confirm_button")
                    ) {
                        Text(strings.mergeButton)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingMergeTarget = null }) {
                        Text(strings.cancelLabel)
                    }
                }
            )
        }
    }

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
                        text = if (existingCategory == null) strings.newCategoryTitle else strings.editCategoryTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.categoryTypeSubtitle(isIncome = type == TransactionType.INCOME),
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
                        label = strings.expense,
                        selected = type == TransactionType.EXPENSE,
                        activeColor = financeColors.expense,
                        activeContainer = financeColors.expenseContainer,
                        onClick = {
                            type = TransactionType.EXPENSE
                            localError = null
                            onClearError()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryTabPill(
                        label = strings.income,
                        selected = type == TransactionType.INCOME,
                        activeColor = financeColors.income,
                        activeContainer = financeColors.incomeContainer,
                        onClick = {
                            type = TransactionType.INCOME
                            localError = null
                            onClearError()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    localError = null
                    onClearError()
                },
                label = { Text(strings.categoryNameLabel) },
                placeholder = { Text(strings.categoryNamePlaceholder) },
                isError = displayedError != null,
                supportingText = displayedError?.let { err ->
                    { Text(strings.categoryValidationErrorText(err)) }
                },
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
                    text = strings.colorLabel,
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
                                    contentDescription = strings.selectLabel,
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
                    text = strings.iconLabel,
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
                    val validation = CategoryValidator.validate(
                        nameInput = name,
                        type = type,
                        existingCategories = allCategories,
                        editingCategoryId = existingCategory?.id,
                        editingExistingCategory = existingCategory
                    )
                    if (!validation.isValid) {
                        localError = validation.error
                    } else {
                        if (existingCategory == null) {
                            onSaveNew(validation.normalizedName, type, selectedIconKey, selectedColorHex)
                        } else {
                            onSaveEdit(existingCategory.id, validation.normalizedName, selectedIconKey, selectedColorHex)
                        }
                    }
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
                    text = if (existingCategory == null) strings.addCategoryButton else strings.saveChangesButton,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (existingCategory != null && mergeTargets.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showMergePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("category_merge_open_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MergeType,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.mergeCategoryLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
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
                transactionCounts = mapOf(7L to 3, 8L to 2, 9L to 1),
                categoryTotals = mapOf(7L to 420.0, 8L to 1500.0, 9L to 180.0)
            )
        )
    }
}
