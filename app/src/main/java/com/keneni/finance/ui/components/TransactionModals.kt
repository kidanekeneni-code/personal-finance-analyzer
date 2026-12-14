package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Switch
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
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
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
    simProfiles: List<SimProfileEntity> = emptyList(),
    activeSimProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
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
    var userPickedCategoryManually by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.isCategoryPinned ?: false)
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
    var selectedSimProfileId by remember(existingTransaction, activeSimProfileId) {
        mutableLongStateOf(existingTransaction?.simProfileId ?: activeSimProfileId)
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
                    Text(strings.selectLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(strings.cancelLabel)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && existingTransaction != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteTransactionTitle) },
            text = { Text(strings.deleteTransactionConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingTransaction.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense),
                    modifier = Modifier.testTag("tx_delete_confirm_button")
                ) {
                    Text(strings.deleteLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.cancelLabel)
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
                text = if (isEditing) strings.editTransactionTitle else strings.addTransactionTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Type Toggle (Expense / Income)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TypeToggleButton(
                    label = strings.expense,
                    selected = selectedType == TransactionType.EXPENSE,
                    activeColor = financeColors.expense,
                    activeContainer = financeColors.expenseContainer,
                    onClick = {
                        selectedType = TransactionType.EXPENSE
                        categoryError = null
                        userPickedCategoryManually = false
                        DefaultCategories.builtInForType(categories, TransactionType.EXPENSE)
                            .firstOrNull()?.let { selectedCategoryId = it.id }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_type_expense")
                )
                TypeToggleButton(
                    label = strings.income,
                    selected = selectedType == TransactionType.INCOME,
                    activeColor = financeColors.income,
                    activeContainer = financeColors.incomeContainer,
                    onClick = {
                        selectedType = TransactionType.INCOME
                        categoryError = null
                        userPickedCategoryManually = false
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
                label = { Text("${strings.amountLabel} ($currencyCode)") },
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
                    text = strings.categoryLabel,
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
                                userPickedCategoryManually = true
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
                                text = strings.dateLabel,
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

            // 5. Optional Reason / Note Field (typing a reason auto-categorizes or matches custom categories)
            val isSmsTransaction = existingTransaction?.source == TransactionSource.SMS
            val autoCategoryPreview = remember(noteText, selectedType, typeCategories, userPickedCategoryManually, selectedCategoryId) {
                val trimmed = noteText.trim()
                when {
                    userPickedCategoryManually -> {
                        typeCategories.firstOrNull { it.id == selectedCategoryId }?.name
                    }
                    trimmed.isNotBlank() -> {
                        typeCategories.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.name
                            ?: ReasonCategoryClassifier.classify(trimmed, selectedType).name
                    }
                    else -> null
                }
            }
            val reasonSuggestions = remember(noteText, typeCategories) {
                val query = noteText.trim().lowercase()
                val eligible = typeCategories.filter {
                    !com.keneni.finance.ui.util.CategoryValidator.isProtectedNotFound(it)
                }
                val prioritized = eligible.sortedWith(
                    compareBy<CategoryEntity> { it.isDefault }.thenBy { it.name.lowercase() }
                )
                if (query.isEmpty()) {
                    prioritized.take(6)
                } else {
                    prioritized.filter {
                        it.name.lowercase().contains(query) && !it.name.equals(query, ignoreCase = true)
                    }.take(6)
                }
            }
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = {
                    Text(if (isSmsTransaction) strings.reasonLabel else strings.reasonNoteOptional)
                },
                placeholder = {
                    Text("e.g. Coffee, Internet, Gym membership...")
                },
                supportingText = {
                    Text(
                        text = if (autoCategoryPreview != null) {
                            strings.categoryOnSaveText(autoCategoryPreview)
                        } else {
                            strings.autoCategoryDefaultHint
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoCategoryPreview != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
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
            if (reasonSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reasonSuggestions.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, financeColors.cardBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    noteText = cat.name
                                    selectedCategoryId = cat.id
                                    categoryError = null
                                    userPickedCategoryManually = !cat.isDefault
                                }
                                .testTag("tx_reason_suggestion_${cat.id}")
                        ) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            val selectableSims = remember(simProfiles) {
                simProfiles.filter { !it.isHidden && !it.isUnknownBucket }
            }
            if (selectableSims.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.sim.simProfileLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableSims.forEach { sim ->
                            SimProfilePill(
                                profile = sim,
                                isSelected = sim.id == selectedSimProfileId,
                                onClick = { selectedSimProfileId = sim.id }
                            )
                        }
                    }
                }
            }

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

                    val party = com.keneni.finance.data.local.ReasonCategoryClassifier.extractPartyAndAccount(noteText.trim(), selectedType)
                    val noteToSave = if (party.isPersonTransfer && party.personName != null) {
                        party.cleanReason
                    } else {
                        noteText.trim()
                    }
                    val accountToSave = party.maskedAccount ?: existingTransaction?.counterpartyAccountMasked

                    onSave(
                        TransactionEntity(
                            id = existingTransaction?.id ?: 0L,
                            title = chosenCategory.name,
                            amount = validation.amount,
                            type = selectedType,
                            categoryId = chosenCategory.id,
                            dateEpochMillis = dateEpochMillis,
                            note = noteToSave,
                            paymentMethod = existingTransaction?.paymentMethod ?: "Cash",
                            source = existingTransaction?.source ?: TransactionSource.MANUAL,
                            isApproved = existingTransaction?.isApproved ?: true,
                            createdAt = existingTransaction?.createdAt ?: System.currentTimeMillis(),
                            counterpartyAccountMasked = accountToSave,
                            isCategoryPinned = userPickedCategoryManually,
                            simProfileId = selectedSimProfileId,
                            smsSubscriptionId = existingTransaction?.smsSubscriptionId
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
                    text = strings.saveLabel,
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
                    Text(strings.deleteLabel)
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
    onEdit: () -> Unit,
    allTransactions: List<TransactionWithCategory> = emptyList(),
    balanceAfter: Double? = null,
    maskedReference: String? = null,
    onDelete: ((Long) -> Unit)? = null,
    simProfiles: List<SimProfileEntity> = emptyList(),
    onMoveToSim: ((Long, Long) -> Unit)? = null,
    onAskReasonHint: (() -> Unit)? = null,
    onToggleExcludeFromRunway: ((Long, Boolean) -> Unit)? = null
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    var excludeFromRunwayChecked by remember(item.transaction.id, item.transaction.excludeFromRunway) {
        mutableStateOf(item.transaction.excludeFromRunway)
    }
    val resolvedCategory = remember(item) {
        ReasonCategoryClassifier.resolveForTransaction(item)
    }
    val tx = item.transaction
    val isIncome = tx.type == TransactionType.INCOME
    val isSms = tx.source == TransactionSource.SMS
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val txSimProfile = remember(simProfiles, tx.simProfileId) {
        simProfiles.firstOrNull { it.id == tx.simProfileId }
    }
    val providerSender = remember(tx.paymentMethod, tx.source) {
        com.keneni.finance.ui.util.StatisticsAnalyticsCalculator.inferSender(tx.paymentMethod, tx.source)
    }
    val detailContext = remember(item, allTransactions) {
        if (allTransactions.isNotEmpty()) {
            com.keneni.finance.ui.util.StatisticsAnalyticsCalculator.computeTransactionDetailContext(
                target = item,
                allApprovedTransactions = allTransactions
            )
        } else {
            null
        }
    }
    val dateTimeStr = remember(tx.dateEpochMillis) {
        java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm", java.util.Locale.US).format(
            java.time.Instant.ofEpochMilli(tx.dateEpochMillis).atZone(java.time.ZoneId.systemDefault())
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMoveToSimDialog by remember { mutableStateOf(false) }

    if (showMoveToSimDialog && onMoveToSim != null && tx.id > 0L) {
        MoveToSimDialog(
            title = strings.sim.moveTransactionToSim,
            profiles = simProfiles,
            currentSimProfileId = tx.simProfileId,
            onDismiss = { showMoveToSimDialog = false },
            onSelectSim = { targetSimId ->
                onMoveToSim(tx.id, targetSimId)
                onDismiss()
            }
        )
    }

    if (showDeleteConfirm && onDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteTransactionTitle, style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = strings.deleteAmountConfirmText(
                        FinanceFormatters.formatMoney(tx.amount, currencyCode)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(tx.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = financeColors.expense,
                        contentColor = Color(0xFFFFFFFF)
                    ),
                    modifier = Modifier.testTag("tx_detail_confirm_delete")
                ) {
                    Text(strings.deleteLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .testTag("tx_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: Provider or Category Icon + Prominent Reason + Category/Type
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (providerSender != null) {
                    ProviderIcon(
                        sender = providerSender,
                        size = 52.dp,
                        showInitialBadge = true
                    )
                } else {
                    CategoryIconBadge(
                        iconKey = resolvedCategory.iconKey,
                        colorHex = resolvedCategory.colorHex,
                        size = 52.dp,
                        iconSize = 26.dp
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val headlineReason = when {
                        resolvedCategory.personName != null && isIncome -> strings.receivedFromText(resolvedCategory.personName)
                        resolvedCategory.personName != null && !isIncome -> strings.transferredToText(resolvedCategory.personName)
                        tx.note.isNotBlank() -> tx.note
                        else -> resolvedCategory.name
                    }
                    Text(
                        text = headlineReason,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                    Text(
                        text = "${resolvedCategory.name} • ${if (isIncome) strings.income else strings.expense}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Big Signed Amount Banner (Green Income / Red Expense in both light & dark)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isIncome) financeColors.incomeContainer else financeColors.expenseContainer)
                    .padding(vertical = 16.dp, horizontal = 20.dp)
            ) {
                Text(
                    text = FinanceFormatters.formatSignedMoney(
                        amount = tx.amount,
                        currencyCode = currencyCode,
                        isPositive = isIncome
                    ),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = amountColor
                )
            }

            // Core Metadata Rows
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                DetailRow(
                    icon = Icons.Rounded.CalendarToday,
                    label = strings.dateAndTimeLabel,
                    value = dateTimeStr
                )
                HorizontalDivider(color = financeColors.cardBorder)
                val fullReasonText = when {
                    resolvedCategory.personName != null && isIncome -> strings.receivedFromText(resolvedCategory.personName)
                    resolvedCategory.personName != null && !isIncome -> strings.transferredToText(resolvedCategory.personName)
                    tx.note.isNotBlank() -> tx.note
                    isSms -> strings.reasonNotFound
                    else -> "—"
                }
                DetailRow(
                    icon = Icons.Rounded.Notes,
                    label = if (isSms) strings.reasonTapEditLabel else strings.reasonNoteLabel,
                    value = fullReasonText
                )
                HorizontalDivider(color = financeColors.cardBorder)
                DetailRow(
                    icon = Icons.Rounded.Tag,
                    label = strings.categoryLabel,
                    value = resolvedCategory.name
                )
                HorizontalDivider(color = financeColors.cardBorder)
                DetailRow(
                    icon = Icons.Rounded.Tag,
                    label = strings.accountAndSourceLabel,
                    value = if (tx.paymentMethod.isNotBlank()) "${tx.paymentMethod} (${tx.source.label})" else tx.source.label
                )
                if (txSimProfile != null && simProfiles.size > 1) {
                    HorizontalDivider(color = financeColors.cardBorder)
                    DetailRow(
                        icon = SimIconMapper.iconFor(txSimProfile.iconKey),
                        label = strings.sim.simProfileLabel,
                        value = listOfNotNull(txSimProfile.name, txSimProfile.maskedNumber).joinToString(" • ")
                    )
                }
                val counterparty = tx.counterpartyAccountMasked?.takeIf { it.isNotBlank() }
                if (counterparty != null) {
                    HorizontalDivider(color = financeColors.cardBorder)
                    DetailRow(
                        icon = Icons.Rounded.Tag,
                        label = strings.accountLabel,
                        value = counterparty
                    )
                }
                if (balanceAfter != null) {
                    HorizontalDivider(color = financeColors.cardBorder)
                    DetailRow(
                        icon = Icons.Rounded.Tag,
                        label = strings.balanceAfterLabel,
                        value = FinanceFormatters.formatMoney(balanceAfter, currencyCode)
                    )
                }
                if (!maskedReference.isNullOrBlank()) {
                    HorizontalDivider(color = financeColors.cardBorder)
                    DetailRow(
                        icon = Icons.Rounded.Tag,
                        label = strings.referenceLabel,
                        value = maskedReference
                    )
                }
            }

            // Rich Context Card (Category share %, Month share %, Repeated reason count + total)
            if (detailContext != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_detail_context_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.contextAndInsightsLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        detailContext.categorySharePercent?.let { catShare ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.shareOfCategoryMonthText(detailContext.categoryName),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = String.format(java.util.Locale.US, "%.1f%%", catShare),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { (catShare / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = amountColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            }
                        }

                        detailContext.monthTypeSharePercent?.let { monthShare ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isIncome) strings.shareOfMonthIncome else strings.shareOfMonthSpending,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(java.util.Locale.US, "%.1f%%", monthShare),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.repeatedCountText(detailContext.reasonLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${detailContext.sameReasonCount}× • ${FinanceFormatters.formatMoney(detailContext.sameReasonTotal, currencyCode)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (onAskReasonHint != null && tx.id > 0L) {
                OutlinedButton(
                    onClick = onAskReasonHint,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tx_detail_reason_hint_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = v114.whatWasThisForTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (onToggleExcludeFromRunway != null && tx.id > 0L && tx.type == TransactionType.EXPENSE) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v114.excludeFromRunwayLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = v114.excludeFromRunwayDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = excludeFromRunwayChecked,
                            onCheckedChange = { checked ->
                                excludeFromRunwayChecked = checked
                                onToggleExcludeFromRunway(tx.id, checked)
                            },
                            modifier = Modifier.testTag("tx_detail_exclude_runway_switch")
                        )
                    }
                }
            }

            if (onMoveToSim != null && tx.id > 0L && simProfiles.count { it.id != tx.simProfileId } > 0) {
                OutlinedButton(
                    onClick = { showMoveToSimDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tx_detail_move_sim_button")
                ) {
                    Icon(
                        imageVector = SimIconMapper.iconFor(txSimProfile?.iconKey),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.sim.moveTransactionToSim,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Action Buttons: Edit (+ optional Delete)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onDelete != null) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, financeColors.expense.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp)
                            .testTag("tx_detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = financeColors.expense,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.deleteLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = financeColors.expense
                        )
                    }
                }
                Button(
                    onClick = onEdit,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(if (onDelete != null) 0.58f else 1f)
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
                        text = strings.editLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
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
