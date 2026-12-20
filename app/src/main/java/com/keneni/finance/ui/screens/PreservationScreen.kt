package com.keneni.finance.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.ui.components.PreservationRunwayChart
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalV121Strings
import com.keneni.finance.ui.util.PreservationCalculator
import com.keneni.finance.ui.util.PreservationSummary
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun PreservationScreen(
    summary: PreservationSummary,
    availableAccounts: List<DetectedAccountBalance>,
    currencyCode: String,
    isBalanceHidden: Boolean,
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    onAddPreservation: (reason: String, amount: Double, payDateEpochMillis: Long?, accountKey: String?, note: String) -> Unit,
    onUpdatePreservation: (PreservedMoneyEntity) -> Unit,
    onMarkPaid: (id: Long, recordExpense: Boolean) -> Unit,
    onCancelPreserve: (id: Long) -> Unit,
    onDeletePreservation: (id: Long) -> Unit
) {
    BackHandler(onBack = onNavigateBack)

    val v121 = LocalV121Strings.current
    val financeColors = LocalFinanceColors.current
    val cardBg = if (isDarkTheme) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
    val cardBorder = financeColors.cardBorder

    var editingItem by remember { mutableStateOf<PreservedMoneyEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var markPaidTarget by remember { mutableStateOf<PreservedMoneyEntity?>(null) }
    var cancelTarget by remember { mutableStateOf<PreservedMoneyEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<PreservedMoneyEntity?>(null) }

    fun moneyOrMask(amount: Double): String =
        if (isBalanceHidden) v121.hiddenMask else FinanceFormatters.formatMoney(amount, currencyCode)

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
                    .widthIn(max = 600.dp)
                    .testTag("preservation_screen_list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("preservation_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = v121.closeButton,
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = v121.preservedMoneyTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("preservation_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(v121.addButton)
                        }
                    }
                }

                // Due pay-date reminder banner(s)
                if (summary.dueReminders.isNotEmpty()) {
                    item(key = "due_reminders") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preservation_due_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                summary.dueReminders.forEach { due ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .padding(top = 2.dp)
                                        )
                                        Text(
                                            text = v121.dueReminderBanner(due.reason, moneyOrMask(due.amount)),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Summary card: Total balance / Preserved / Free to spend + shortfall alert
                item(key = "summary_card") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (summary.isShortfall) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else cardBorder
                        ),
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = v121.freeToSpendLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = moneyOrMask(summary.freeToSpend),
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (summary.isShortfall) MaterialTheme.colorScheme.error else financeColors.income,
                                        modifier = Modifier.testTag("preservation_summary_free")
                                    )
                                }
                                Icon(
                                    imageVector = if (summary.isShortfall) Icons.Rounded.WarningAmber else Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (summary.isShortfall) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            HorizontalDivider(color = cardBorder.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = v121.totalBalanceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = moneyOrMask(summary.totalBalance),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("preservation_summary_total")
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = v121.preservedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = moneyOrMask(summary.preservedTotal),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("preservation_summary_preserved")
                                    )
                                }
                            }
                            if (summary.isShortfall) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("preservation_shortfall_banner")
                                ) {
                                    Text(
                                        text = v121.shortfallWarning(moneyOrMask(summary.shortfallAmount)),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Prediction card + Canvas chart
                item(key = "prediction_card") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = v121.predictionCardTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val pred = summary.prediction
                            val message = when {
                                isBalanceHidden -> v121.hiddenMask
                                !pred.hasValidBalance -> v121.predictionNoBalance
                                summary.freeToSpend <= 0.0 && summary.preservedTotal > 0.0 -> v121.predictionAlreadyEmpty
                                pred.isZeroSpend -> v121.predictionZeroSpend
                                !pred.hasEnoughData || pred.daysUntilEmpty == null || pred.predictedEmptyDate == null ->
                                    v121.predictionInsufficientData
                                else -> {
                                    val dateText = PreservationCalculator.formatShortDate(pred.predictedEmptyDate)
                                    val nearest = pred.nearestPayDateItem ?: summary.activeItems.firstOrNull()
                                    if (nearest != null) {
                                        val payText = nearest.payDateEpochMillis?.let {
                                            PreservationCalculator.formatShortDate(it)
                                        }
                                        v121.predictionWithPreserved(
                                            pred.daysUntilEmpty,
                                            dateText,
                                            nearest.reason,
                                            FinanceFormatters.formatMoney(nearest.amount, currencyCode),
                                            payText
                                        )
                                    } else {
                                        v121.predictionNoPreserved(pred.daysUntilEmpty, dateText)
                                    }
                                }
                            }
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("preservation_prediction_text")
                            )
                            PreservationRunwayChart(
                                prediction = pred,
                                currencyCode = currencyCode,
                                isBalanceHidden = isBalanceHidden
                            )
                        }
                    }
                }

                // Active preservations list or empty state
                if (summary.activeItems.isEmpty()) {
                    item(key = "empty_state") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = v121.emptyListTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = v121.emptyListBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(items = summary.activeItems, key = { it.id }) { item ->
                        PreservationItemCard(
                            item = item,
                            isDue = summary.dueReminders.any { it.id == item.id },
                            amountText = moneyOrMask(item.amount),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onEdit = { editingItem = item },
                            onMarkPaid = { markPaidTarget = item },
                            onCancelPreserve = { cancelTarget = item },
                            onDelete = { deleteTarget = item }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditPreservationDialog(
            initial = null,
            availableAccounts = availableAccounts,
            onDismiss = { showAddDialog = false },
            onSave = { reason, amount, payDate, accountKey, note ->
                onAddPreservation(reason, amount, payDate, accountKey, note)
                showAddDialog = false
            }
        )
    }

    editingItem?.let { current ->
        AddEditPreservationDialog(
            initial = current,
            availableAccounts = availableAccounts,
            onDismiss = { editingItem = null },
            onSave = { reason, amount, payDate, accountKey, note ->
                onUpdatePreservation(
                    current.copy(
                        reason = reason,
                        amount = amount,
                        payDateEpochMillis = payDate,
                        accountKey = accountKey,
                        note = note
                    )
                )
                editingItem = null
            }
        )
    }

    markPaidTarget?.let { item ->
        var recordExpense by remember(item.id) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { markPaidTarget = null },
            title = { Text(v121.markPaidDialogTitle(item.reason)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(v121.markPaidDialogBody(moneyOrMask(item.amount)))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = v121.markPaidRecordExpenseToggle(item.reason),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = recordExpense,
                            onCheckedChange = { recordExpense = it },
                            modifier = Modifier.testTag("preservation_mark_paid_expense_toggle")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkPaid(item.id, recordExpense)
                        markPaidTarget = null
                    },
                    modifier = Modifier.testTag("preservation_mark_paid_confirm")
                ) {
                    Text(v121.markPaidConfirmButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { markPaidTarget = null }) {
                    Text(v121.closeButton)
                }
            }
        )
    }

    cancelTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text(v121.cancelPreserveDialogTitle(item.reason)) },
            text = { Text(v121.cancelPreserveDialogBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelPreserve(item.id)
                        cancelTarget = null
                    },
                    modifier = Modifier.testTag("preservation_cancel_confirm")
                ) {
                    Text(v121.cancelPreserveButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) {
                    Text(v121.closeButton)
                }
            }
        )
    }

    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(v121.deleteDialogTitle(item.reason)) },
            text = { Text(v121.deleteDialogBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePreservation(item.id)
                        deleteTarget = null
                    },
                    modifier = Modifier.testTag("preservation_delete_confirm")
                ) {
                    Text(v121.deleteButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(v121.closeButton)
                }
            }
        )
    }
}

@Composable
private fun PreservationItemCard(
    item: PreservedMoneyEntity,
    isDue: Boolean,
    amountText: String,
    cardBg: Color,
    cardBorder: Color,
    onEdit: () -> Unit,
    onMarkPaid: () -> Unit,
    onCancelPreserve: () -> Unit,
    onDelete: () -> Unit
) {
    val v121 = LocalV121Strings.current
    val accountLabel = item.accountKey?.let { key ->
        ProviderRegistry.findByKey(key)?.shortLabel ?: key.removePrefix("CUSTOM_")
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(1.dp, if (isDue) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else cardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preservation_item_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = item.reason,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaParts = buildList {
                        item.payDateEpochMillis?.let {
                            add(v121.payDatePrefix(PreservationCalculator.formatShortDate(it)))
                        }
                        if (!accountLabel.isNullOrBlank()) add(accountLabel)
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.note.isNotBlank()) {
                        Text(
                            text = item.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onMarkPaid,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("preservation_paid_btn_${item.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(v121.markPaidButton, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCancelPreserve,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("preservation_cancel_btn_${item.id}")
                ) {
                    Text(v121.cancelPreserveButton, maxLines = 1)
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("preservation_edit_btn_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = v121.editButton,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("preservation_delete_btn_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = v121.deleteButton,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditPreservationDialog(
    initial: PreservedMoneyEntity?,
    availableAccounts: List<DetectedAccountBalance>,
    onDismiss: () -> Unit,
    onSave: (reason: String, amount: Double, payDateEpochMillis: Long?, accountKey: String?, note: String) -> Unit
) {
    val v121 = LocalV121Strings.current
    var reason by remember(initial) { mutableStateOf(initial?.reason.orEmpty()) }
    var amountText by remember(initial) {
        mutableStateOf(
            initial?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty()
        )
    }
    var payDateMillis by remember(initial) { mutableStateOf(initial?.payDateEpochMillis) }
    var selectedAccountKey by remember(initial) { mutableStateOf(initial?.accountKey) }
    var note by remember(initial) { mutableStateOf(initial?.note.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) v121.preservedMoneyTitle else v121.editButton,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        errorText = null
                    },
                    label = { Text(v121.reasonLabel) },
                    placeholder = { Text(v121.reasonPlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preservation_reason_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorText = null
                    },
                    label = { Text(v121.amountLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preservation_amount_input")
                )
                // Optional pay date
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = v121.payDateOptionalLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = payDateMillis?.let { PreservationCalculator.formatShortDate(it) }
                                    ?: v121.pickDateButton
                            )
                        }
                        if (payDateMillis != null) {
                            TextButton(onClick = { payDateMillis = null }) {
                                Text(v121.clearDateButton)
                            }
                        }
                    }
                }
                // Optional account selector
                if (availableAccounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = v121.accountOptionalLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedAccountKey == null,
                                onClick = { selectedAccountKey = null },
                                label = { Text(v121.allAccountsOption, maxLines = 1) }
                            )
                            availableAccounts.forEach { acc ->
                                val key = acc.canonicalAccountKey
                                FilterChip(
                                    selected = selectedAccountKey.equals(key, ignoreCase = true),
                                    onClick = { selectedAccountKey = key },
                                    label = { Text(acc.accountDisplayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(v121.noteOptionalLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preservation_note_input")
                )
                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedReason = reason.trim()
                    val parsedAmount = amountText.replace(",", "").trim().toDoubleOrNull()
                    when {
                        trimmedReason.isBlank() -> errorText = v121.validationReasonRequired
                        parsedAmount == null || !parsedAmount.isFinite() || parsedAmount <= 0.0 ->
                            errorText = v121.validationAmountPositive
                        else -> onSave(trimmedReason, parsedAmount, payDateMillis, selectedAccountKey, note.trim())
                    }
                },
                modifier = Modifier.testTag("preservation_save_button")
            ) {
                Text(v121.saveButton)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(v121.closeButton)
            }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = payDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            val localDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            payDateMillis = localDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(v121.saveButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(v121.closeButton)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
