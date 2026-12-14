package com.keneni.finance.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings

@Composable
fun LearnedPatternsOverlay(
    patterns: List<LearnedReasonPatternEntity>,
    onNavigateBack: () -> Unit,
    onUpdatePattern: (LearnedReasonPatternEntity) -> Unit,
    onDeletePattern: (Long) -> Unit
) {
    BackHandler { onNavigateBack() }

    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    var editingPattern by remember { mutableStateOf<LearnedReasonPatternEntity?>(null) }
    var deletingPattern by remember { mutableStateOf<LearnedReasonPatternEntity?>(null) }

    editingPattern?.let { pattern ->
        var reasonText by remember(pattern.id) { mutableStateOf(pattern.targetReason) }
        var categoryText by remember(pattern.id) { mutableStateOf(pattern.targetCategoryName) }
        AlertDialog(
            onDismissRequest = { editingPattern = null },
            title = { Text(v114.editPatternTitle, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${pattern.providerKey} • ${pattern.signatureTokens.replace("|", ", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text(strings.reasonLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_pattern_reason_input")
                    )
                    OutlinedTextField(
                        value = categoryText,
                        onValueChange = { categoryText = it },
                        label = { Text(strings.categoryLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_pattern_category_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanReason = reasonText.trim()
                        if (cleanReason.isNotEmpty()) {
                            onUpdatePattern(
                                pattern.copy(
                                    targetReason = cleanReason,
                                    targetCategoryName = categoryText.trim().ifBlank { cleanReason }
                                )
                            )
                            editingPattern = null
                        }
                    },
                    enabled = reasonText.trim().isNotEmpty(),
                    modifier = Modifier.testTag("edit_pattern_save_button")
                ) {
                    Text(strings.saveLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPattern = null }) {
                    Text(strings.cancelLabel)
                }
            },
            containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    deletingPattern?.let { pattern ->
        AlertDialog(
            onDismissRequest = { deletingPattern = null },
            title = { Text(strings.deleteLabel, style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = v114.deletePatternConfirm,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePattern(pattern.id)
                        deletingPattern = null
                    },
                    modifier = Modifier.testTag("delete_pattern_confirm_button")
                ) {
                    Text(strings.deleteLabel, color = financeColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPattern = null }) {
                    Text(strings.cancelLabel)
                }
            },
            containerColor = if (financeColors.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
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
                    .testTag("learned_patterns_screen"),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)
            ) {
                item(key = "learned_patterns_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("learned_patterns_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v114.learnedPatternsTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = v114.learnedPatternsDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (patterns.isEmpty()) {
                    item(key = "learned_patterns_empty") {
                        FinanceCard(contentPadding = 18.dp) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = v114.noLearnedPatternsYet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(patterns, key = { it.id }) { pattern ->
                        FinanceCard(contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("learned_pattern_row_${pattern.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = pattern.targetReason,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (pattern.direction == TransactionType.INCOME) {
                                                financeColors.incomeContainer
                                            } else {
                                                financeColors.expenseContainer
                                            }
                                        ) {
                                            Text(
                                                text = pattern.providerKey,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pattern.direction == TransactionType.INCOME) {
                                                    financeColors.income
                                                } else {
                                                    financeColors.expense
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = pattern.signatureTokens.replace("|", " · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pattern.targetCategoryName} • ${v114.matchedTimesLabel(pattern.matchCount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { editingPattern = pattern },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("edit_pattern_button_${pattern.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = strings.editLabel,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletingPattern = pattern },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_pattern_button_${pattern.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.deleteLabel,
                                        tint = financeColors.expense,
                                        modifier = Modifier.size(18.dp)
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
