package com.keneni.finance.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.util.AccountTimelineSummary
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalHideAmounts
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.MovementFilterMode
import com.keneni.finance.ui.util.TimelineMovementItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MovementsTimelineOverlay(
    mode: MovementFilterMode,
    scopeTitle: String,
    summary: AccountTimelineSummary,
    currencyCode: String,
    onBack: () -> Unit,
    onSelectMovement: (TimelineMovementItem) -> Unit
) {
    BackHandler(onBack = onBack)

    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    val hideAmounts = LocalHideAmounts.current
    val items = summary.filtered(mode)
    val count = summary.filteredCount(mode)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("movements_timeline_${mode.name.lowercase(Locale.US)}"),
            contentPadding = PaddingValues(
                start = tokens.spacing.md,
                end = tokens.spacing.md,
                top = tokens.spacing.md,
                bottom = tokens.spacing.bottomFabClearance
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
        ) {
            // Top bar: Back + Title + Scope subtitle
            item(key = "timeline_topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("movements_timeline_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = strings.backCd,
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val localizedModeTitle = when (mode) {
                            MovementFilterMode.MONEY_IN -> strings.moneyIn
                            MovementFilterMode.MONEY_OUT -> strings.moneyOut
                            MovementFilterMode.ALL_MOVEMENTS -> strings.allMovementsCountText(count)
                        }
                        Text(
                            text = localizedModeTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = scopeTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Header Totals & Count Card
            item(key = "timeline_header_summary") {
                FinanceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("movements_timeline_header_card"),
                    containerColor = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    when (mode) {
                        MovementFilterMode.MONEY_IN -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.totalInLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FinanceFormatters.formatSignedMoney(summary.totalIn, currencyCode, isPositive = true, hideAmounts = hideAmounts),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.income
                                )
                                Text(
                                    text = strings.entriesCountText(count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        MovementFilterMode.MONEY_OUT -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.totalOutLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FinanceFormatters.formatSignedMoney(summary.totalOut, currencyCode, isPositive = false, hideAmounts = hideAmounts),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.expense
                                )
                                Text(
                                    text = strings.entriesCountText(count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        MovementFilterMode.ALL_MOVEMENTS -> {
                            val net = summary.totalIn - summary.totalOut
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.allMovementsCountText(count),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = strings.entriesCountText(count),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${strings.moneyIn} (${summary.inCount})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = FinanceFormatters.formatSignedMoney(summary.totalIn, currencyCode, isPositive = true, hideAmounts = hideAmounts),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = financeColors.income,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            text = "${strings.moneyOut} (${summary.outCount})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = FinanceFormatters.formatSignedMoney(summary.totalOut, currencyCode, isPositive = false, hideAmounts = hideAmounts),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = financeColors.expense,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.netLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FinanceFormatters.formatSignedMoney(kotlin.math.abs(net), currencyCode, isPositive = net >= 0, hideAmounts = hideAmounts),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (net >= 0) financeColors.income else financeColors.expense
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Timeline Rows or Empty State
            if (items.isEmpty()) {
                item(key = "timeline_empty") {
                    FinanceCard {
                        val emptyText = when (mode) {
                            MovementFilterMode.MONEY_IN -> "No incoming transactions recorded yet."
                            MovementFilterMode.MONEY_OUT -> "No outgoing transactions recorded yet."
                            MovementFilterMode.ALL_MOVEMENTS -> "No movements recorded yet."
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "timeline_list_card") {
                    FinanceCard(contentPadding = 12.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items.forEachIndexed { index, movement ->
                                TimelineMovementRow(
                                    movement = movement,
                                    currencyCode = currencyCode,
                                    onClick = { onSelectMovement(movement) }
                                )
                                if (index < items.lastIndex) {
                                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))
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
fun TimelineMovementRow(
    movement: TimelineMovementItem,
    currencyCode: String,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val amountColor = if (movement.isIncoming) financeColors.income else financeColors.expense
    val signStr = if (movement.isIncoming) "+" else "-"
    val dateTimeStr = DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm", Locale.US).format(
        Instant.ofEpochMilli(movement.dateEpochMillis).atZone(ZoneId.systemDefault())
    )
    val subtitle = buildString {
        append(movement.categoryName)
        movement.sender?.let { s ->
            val providerLabel = s.accountDisplayName()
            if (!movement.categoryName.equals(providerLabel, ignoreCase = true)) {
                append(" • ")
                append(providerLabel)
            }
        }
        append(" • ")
        append(dateTimeStr)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("timeline_movement_row_${movement.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (movement.sender != null) {
            ProviderIcon(
                sender = movement.sender,
                size = 38.dp,
                showInitialBadge = false
            )
        } else {
            val txCat = movement.transaction?.category
            if (txCat != null) {
                CategoryIconBadge(
                    iconKey = txCat.iconKey,
                    colorHex = txCat.colorHex,
                    size = 38.dp,
                    iconSize = 19.dp
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (movement.isIncoming) financeColors.incomeContainer else financeColors.expenseContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (movement.isIncoming) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = amountColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = movement.reason,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        val hideAmounts = LocalHideAmounts.current
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = FinanceFormatters.formatSignedMoney(
                    amount = movement.amount,
                    currencyCode = currencyCode,
                    isPositive = movement.isIncoming,
                    hideAmounts = hideAmounts
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = amountColor,
                maxLines = 1
            )
            movement.runningBalanceAfter?.let { bal ->
                Text(
                    text = "Bal ${FinanceFormatters.formatMoney(bal, currencyCode, hideAmounts = hideAmounts)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Converts a [TimelineMovementItem] into a [TransactionWithCategory] for [TransactionDetailSheet],
 * using the real Room record when available or a safe read-only display model otherwise.
 */
fun TimelineMovementItem.toDisplayTransaction(categories: List<CategoryEntity>): TransactionWithCategory {
    transaction?.let { return it }
    val type = if (isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
    val fallbackCategory = categories.firstOrNull { it.type == type }
        ?: if (isIncoming) DefaultCategories.incomeDefaults.first() else DefaultCategories.expenseDefaults.first()
    return TransactionWithCategory(
        transaction = TransactionEntity(
            id = 0L,
            title = categoryName,
            amount = amount,
            type = type,
            categoryId = fallbackCategory.id,
            dateEpochMillis = dateEpochMillis,
            note = reason.takeIf { it != "Reason: Not found" }.orEmpty(),
            paymentMethod = sender?.accountDisplayName() ?: "SMS",
            source = TransactionSource.SMS,
            isApproved = true
        ),
        category = fallbackCategory
    )
}
