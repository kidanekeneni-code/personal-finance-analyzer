package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.TransactionValidator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    categories: List<CategoryEntity>,
    currencyCode: String,
    existingTransaction: TransactionEntity? = null,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current
    val isEditing = existingTransaction != null

    var selectedType by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.type ?: TransactionType.EXPENSE)
    }
    val typeCategories = remember(categories, selectedType) {
        DefaultCategories.builtInForType(categories, selectedType)
    }
    var selectedCategoryId by remember(existingTransaction, selectedType, typeCategories) {
        val existingMatches = existingTransaction
            ?.takeIf { it.type == selectedType }
            ?.categoryId
            ?.takeIf { id -> typeCategories.any { it.id == id } }
        val initial = existingMatches ?: typeCategories.firstOrNull()?.id ?: 0L
        mutableLongStateOf(initial)
    }
    var amountText by remember(existingTransaction) {
        mutableStateOf(
            existingTransaction?.amount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var noteText by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.note ?: "")
    }
    var dateEpochMillis by remember(existingTransaction) {
        mutableLongStateOf(
            existingTransaction?.dateEpochMillis
                ?: FinanceFormatters.localDateToEpochMillis(LocalDate.now())
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf<String?>(null) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dateEpochMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val pickedDate = Instant.ofEpochMilli(utcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            dateEpochMillis = FinanceFormatters.localDateToEpochMillis(pickedDate)
                            dateError = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && existingTransaction != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?") },
            text = { Text("Remove this transaction from your device? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingTransaction.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense),
                    modifier = Modifier.testTag("tx_delete_confirm_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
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
            Text(
                text = if (isEditing) "Edit Transaction" else "Add Transaction",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Type Toggle (Expense / Income)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TypeToggleButton(
                    label = "Expense",
                    selected = selectedType == TransactionType.EXPENSE,
                    activeColor = financeColors.expense,
                    activeContainer = financeColors.expenseContainer,
                    onClick = {
                        selectedType = TransactionType.EXPENSE
                        categoryError = null
                        DefaultCategories.builtInForType(categories, TransactionType.EXPENSE)
                            .firstOrNull()?.let { selectedCategoryId = it.id }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_type_expense")
                )
                TypeToggleButton(
                    label = "Income",
                    selected = selectedType == TransactionType.INCOME,
                    activeColor = financeColors.income,
                    activeContainer = financeColors.incomeContainer,
                    onClick = {
                        selectedType = TransactionType.INCOME
                        categoryError = null
                        DefaultCategories.builtInForType(categories, TransactionType.INCOME)
                            .firstOrNull()?.let { selectedCategoryId = it.id }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_type_income")
                )
            }

            // 2. Amount Field
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    amountText = input
                    amountError = null
                },
                label = { Text("Amount ($currencyCode)") },
                placeholder = { Text("0.00") },
                isError = amountError != null,
                supportingText = amountError?.let { err -> { Text(err) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                    unfocusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            )

            // 3. Built-in Category Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    typeCategories.forEach { cat ->
                        val catColor = Color(cat.colorHex)
                        RichPathCategoryChip(
                            label = cat.name,
                            selected = cat.id == selectedCategoryId,
                            onClick = {
                                selectedCategoryId = cat.id
                                categoryError = null
                            },
                            accentColor = catColor,
                            icon = CategoryIcons.iconFor(cat.iconKey)
                        )
                    }
                }
                if (categoryError != null) {
                    Text(
                        text = categoryError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // 4. Date Field (defaults to Today)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (dateError != null) MaterialTheme.colorScheme.error else financeColors.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_date_picker_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FinanceFormatters.formatDate(dateEpochMillis),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (dateError != null) {
                    Text(
                        text = dateError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // 5. Optional Reason / Note Field
            val isSmsTransaction = existingTransaction?.source == TransactionSource.SMS
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = {
                    Text(if (isSmsTransaction) "Reason" else "Note / Reason (optional)")
                },
                placeholder = {
                    Text(
                        if (isSmsTransaction) "Type the reason (optional)"
                        else "Add a short note or reason..."
                    )
                },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent,
                    unfocusedContainerColor = if (financeColors.isDark) RichPathCardElevated else Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_note_input")
            )

            // Primary Action: 1 Save button (plus 1 Delete button when editing)
            Button(
                onClick = {
                    val chosenCategory = typeCategories.firstOrNull { it.id == selectedCategoryId }
                    val validation = TransactionValidator.validate(
                        amountInput = amountText,
                        selectedCategory = chosenCategory,
                        dateEpochMillis = dateEpochMillis
                    )
                    amountError = validation.amountError
                    categoryError = validation.categoryError
                    dateError = validation.dateError

                    if (!validation.isValid || validation.amount == null || chosenCategory == null) {
                        return@Button
                    }

                    onSave(
                        TransactionEntity(
                            id = existingTransaction?.id ?: 0L,
                            title = chosenCategory.name,
                            amount = validation.amount,
                            type = selectedType,
                            categoryId = chosenCategory.id,
                            dateEpochMillis = dateEpochMillis,
                            note = noteText.trim(),
                            paymentMethod = existingTransaction?.paymentMethod ?: "Cash",
                            source = existingTransaction?.source ?: TransactionSource.MANUAL,
                            isApproved = existingTransaction?.isApproved ?: true,
                            createdAt = existingTransaction?.createdAt ?: System.currentTimeMillis()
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
                    .testTag("tx_save_button")
            ) {
                Text(
                    text = "Save",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (isEditing && onDelete != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = financeColors.expense),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tx_edit_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun TypeToggleButton(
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
        else if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) activeColor else financeColors.cardBorder
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    item: TransactionWithCategory,
    currencyCode: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tx = item.transaction
    val cat = item.category
    val isIncome = tx.type == TransactionType.INCOME
    val amountColor = if (isIncome) financeColors.income else financeColors.expense

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIconBadge(
                    iconKey = cat?.iconKey,
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    size = 52.dp,
                    iconSize = 26.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cat?.name ?: tx.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isIncome) "Income" else "Expense",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isIncome) financeColors.incomeContainer else financeColors.expenseContainer)
                    .padding(vertical = 16.dp, horizontal = 20.dp)
            ) {
                Text(
                    text = FinanceFormatters.formatMoney(
                        if (isIncome) tx.amount else -tx.amount,
                        currencyCode,
                        showSign = true
                    ),
                    style = MaterialTheme.typography.displaySmall,
                    color = amountColor
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DetailRow(
                    icon = Icons.Rounded.CalendarToday,
                    label = "Date",
                    value = FinanceFormatters.formatDate(tx.dateEpochMillis)
                )
                HorizontalDivider(color = financeColors.cardBorder)
                DetailRow(
                    icon = Icons.Rounded.Tag,
                    label = "Source",
                    value = tx.source.label
                )
                HorizontalDivider(color = financeColors.cardBorder)
                val isSms = tx.source == TransactionSource.SMS
                DetailRow(
                    icon = Icons.Rounded.Notes,
                    label = if (isSms) "Reason" else "Note / Reason",
                    value = tx.note.ifBlank { if (isSms) "Not found" else "—" }
                )
            }

            // Exactly 1 Edit button on Details view (plus system back / sheet close)
            Button(
                onClick = onEdit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("tx_detail_edit_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Edit",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
