package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.preview.SamplePreviewData
import androidx.compose.ui.graphics.Color
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.viewmodel.TransactionsUiState
import com.keneni.finance.ui.viewmodel.TransactionsViewModel

@Composable
fun TransactionsRoute(
    viewModel: TransactionsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TransactionsScreen(
        uiState = uiState,
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onUpdatePendingReason = viewModel::updatePendingSmsReason,
        onApprovePending = viewModel::approvePendingSms,
        onApprovePendingWithEdits = viewModel::approvePendingWithEdits,
        onRejectPending = viewModel::rejectPendingSms
    )
}

@Composable
fun TransactionsScreen(
    uiState: TransactionsUiState,
    onSaveTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onUpdatePendingReason: (Long, String) -> Unit = { _, _ -> },
    onApprovePending: (Long, Long?, String?) -> Unit = { _, _, _ -> },
    onApprovePendingWithEdits: (Long, TransactionEntity) -> Unit = { _, _ -> },
    onRejectPending: (Long) -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingPendingItem by remember { mutableStateOf<Pair<PendingSmsEntity, String>?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }

    // Phase 4 Transaction Editor Sheet for editing approved transactions
    editingTransaction?.let { existing ->
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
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

    // Reusable Phase 4 Transaction Editor Sheet pre-filled for editing a pending SMS before approve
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
                createdAt = pending.createdAt
            )
        }
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = prefilledTx,
            onDismiss = { editingPendingItem = null },
            onSave = { editedTx ->
                onApprovePendingWithEdits(pending.id, editedTx)
                editingPendingItem = null
            },
            onDelete = null
        )
    }

    // Transaction Details Sheet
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
            }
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
            // Simple Header (no buttons, no search, no filters)
            item(key = "activity_header") {
                Column(
                    modifier = Modifier.padding(bottom = tokens.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)
                ) {
                    Text(
                        text = stringResource(R.string.nav_activity),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (uiState.transactions.isEmpty()) {
                            "Chronological history of approved transactions"
                        } else {
                            "${uiState.transactions.size} approved"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Pending Section at top (ONLY when pending SMS items exist)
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
                                text = "Pending Review",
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
                                text = "${uiState.pendingSms.size} pending",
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
                            text = "Approved History",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Approved Transactions List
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
                                text = "No approved activity yet. Add transactions from Home.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.transactions,
                    key = { _, item -> item.transaction.id }
                ) { index, item ->
                    TransactionRowItem(
                        item = item,
                        currencyCode = uiState.currencyCode,
                        showSourceLabel = true,
                        onClick = { selectedDetailItem = item }
                    )
                    if (index < uiState.transactions.lastIndex) {
                        HorizontalDivider(
                            color = financeColors.cardBorder.copy(alpha = 0.7f)
                        )
                    }
                }
            }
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
                            text = "Pending",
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
                    text = "+${FinanceFormatters.formatMoney(item.amount, currencyCode)}",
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
                text = if (reasonText.isNotBlank()) "Reason: ${reasonText.trim()}" else "Reason: Not found",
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
                label = { Text("Reason") },
                placeholder = { Text("Type the reason (optional)") },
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
                    text = "Ref: ${item.referenceId}",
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
                        text = "Approve",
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
                        text = "Edit",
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
                        text = "Reject",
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
