package com.keneni.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.CategoryDetailOverlay
import com.keneni.finance.ui.components.PaynoOvalPillToggle
import com.keneni.finance.ui.components.ReasonCategoryLeaderboard
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.RankedTrendingReasonItem
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import java.time.LocalDate

/**
 * Full Ranked Trending Reason Categories screen opened from "View all" when Home's unified
 * container is in Trending transactions mode.
 *
 * Supports Daily / Weekly (Mon–Sun) / Monthly periods and Expenses / Incomes separation.
 * Tapping any ranked reason category opens CategoryDetailOverlay with its transactions one by one.
 */
@Composable
fun TrendingListScreen(
    allTransactions: List<TransactionWithCategory>,
    categories: List<CategoryEntity>,
    currencyCode: String,
    isDarkTheme: Boolean,
    initialPeriod: HomeTransactionsPeriod = HomeTransactionsPeriod.DAILY,
    initialFilter: DailyFilterType = DailyFilterType.EXPENSES,
    onNavigateBack: () -> Unit,
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    onEditCategory: (String, TransactionType) -> Unit = { _, _ -> }
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val today = remember { LocalDate.now() }

    var selectedPeriodName by rememberSaveable(initialPeriod.name) {
        mutableStateOf(initialPeriod.name)
    }
    val initialType = if (initialFilter == DailyFilterType.INCOMES) TransactionType.INCOME else TransactionType.EXPENSE
    var selectedTypeName by rememberSaveable(initialType.name) {
        mutableStateOf(initialType.name)
    }

    var selectedReasonItem by remember { mutableStateOf<RankedTrendingReasonItem?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    val selectedPeriod = remember(selectedPeriodName) {
        runCatching { HomeTransactionsPeriod.valueOf(selectedPeriodName) }.getOrDefault(HomeTransactionsPeriod.DAILY)
    }
    val selectedType = remember(selectedTypeName) {
        runCatching { TransactionType.valueOf(selectedTypeName) }.getOrDefault(TransactionType.EXPENSE)
    }

    val summary = remember(allTransactions, selectedPeriod, today) {
        DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = allTransactions,
            period = selectedPeriod,
            today = today
        )
    }
    val rankedItems = remember(summary, selectedType) {
        summary.allTrendingForType(selectedType)
    }
    val activeTotal = summary.totalAmountForType(selectedType)
    val totalTxCount = remember(rankedItems) { rankedItems.sumOf { it.transactionCount } }

    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)

    editingTransaction?.let { existing ->
        TransactionEditorSheet(
            categories = categories,
            currencyCode = currencyCode,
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

    selectedDetailItem?.let { item ->
        TransactionDetailSheet(
            item = item,
            currencyCode = currencyCode,
            allTransactions = allTransactions,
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

    // Recompute live matching transactions if edited/deleted/renamed while detail is open
    val activeReasonDetail = remember(selectedReasonItem, rankedItems, activeTotal) {
        val chosen = selectedReasonItem ?: return@remember null
        val chosenCategoryId = chosen.matchingTransactions.firstOrNull()?.transaction?.categoryId
        val liveMatch = rankedItems.firstOrNull {
            it.reasonCategoryName.equals(chosen.reasonCategoryName, ignoreCase = true)
        } ?: chosenCategoryId?.let { id ->
            rankedItems.firstOrNull { candidate ->
                candidate.matchingTransactions.any { it.transaction.categoryId == id }
            }
        } ?: return@remember null
        liveMatch to StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
            title = liveMatch.reasonCategoryName,
            isReasonFilter = true,
            matchingTransactions = liveMatch.matchingTransactions,
            totalPeriodExpenses = activeTotal,
            iconKey = liveMatch.iconKey,
            colorHex = liveMatch.colorHex,
            providerSender = liveMatch.providerSender
        )
    }

    if (activeReasonDetail != null) {
        val (liveItem, detailSummary) = activeReasonDetail
        val periodHeader = "${strings.localizePeriodTitle(summary.periodTitle)} • ${summary.periodSubtitle}"
        CategoryDetailOverlay(
            detail = detailSummary,
            periodLabel = periodHeader,
            currencyCode = currencyCode,
            onNavigateBack = { selectedReasonItem = null },
            onTransactionClick = { tx -> selectedDetailItem = tx },
            onEditCategory = { onEditCategory(liveItem.reasonCategoryName, liveItem.type) }
        )
        return
    }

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
                    .navigationBarsPadding()
                    .testTag("trending_list_screen"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Top bar
                item(key = "trending_top_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("trending_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column {
                            Text(
                                text = strings.trendingTransactions,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${strings.localizePeriodTitle(summary.periodTitle)} • ${summary.periodSubtitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("trending_period_subtitle")
                            )
                        }
                    }
                }

                // 2. Period + Type Oval Pill Toggles
                item(key = "trending_toggles") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PaynoOvalPillToggle(
                            options = HomeTransactionsPeriod.entries.map { strings.homePeriodLabel(it) },
                            selectedIndex = HomeTransactionsPeriod.entries.indexOf(selectedPeriod),
                            onSelect = { idx ->
                                selectedPeriodName = HomeTransactionsPeriod.entries[idx].name
                            },
                            isDarkTheme = isDarkTheme,
                            height = 40.dp,
                            optionTagPrefix = "trending_full_period_pill",
                            modifier = Modifier.testTag("trending_full_period_toggle")
                        )

                        PaynoOvalPillToggle(
                            options = listOf(strings.expenses, strings.incomes),
                            selectedIndex = if (selectedType == TransactionType.INCOME) 1 else 0,
                            onSelect = { idx ->
                                selectedTypeName = if (idx == 1) TransactionType.INCOME.name else TransactionType.EXPENSE.name
                            },
                            isDarkTheme = isDarkTheme,
                            height = 38.dp,
                            optionTagPrefix = "trending_full_type_pill",
                            modifier = Modifier.testTag("trending_full_type_toggle")
                        )
                    }
                }

                // 3. Summary Totals Card
                item(key = "trending_summary_card") {
                    val isIncome = selectedType == TransactionType.INCOME
                    val valueColor = if (isIncome) financeColors.income else financeColors.expense
                    val signedTotal = if (isIncome) activeTotal else -activeTotal
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (summary.isShowingYesterdayFallback) {
                                Text(
                                    text = strings.yesterdayNotice,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = strings.totalForPeriodLabel(isIncome, summary.periodTitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (activeTotal > 0.0) {
                                            FinanceFormatters.formatMoney(
                                                signedTotal,
                                                currencyCode,
                                                showSign = true
                                            )
                                        } else {
                                            FinanceFormatters.formatMoney(
                                                0.0,
                                                currencyCode
                                            )
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        ),
                                        color = if (activeTotal > 0.0) valueColor else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = strings.reasonsCountText(rankedItems.size),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = strings.entriesCountText(totalTxCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Ranked Reason Categories List (or Honest Empty State)
                if (rankedItems.isEmpty()) {
                    item(key = "trending_empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("trending_full_empty_state"),
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val emptyHeadline = strings.emptyReasonText(
                                    isIncome = selectedType == TransactionType.INCOME,
                                    period = selectedPeriod,
                                    isYesterdayFallback = summary.isShowingYesterdayFallback,
                                    isPeriodCompletelyEmpty = summary.isPeriodCompletelyEmpty,
                                    periodTitle = summary.periodTitle
                                )
                                Text(
                                    text = emptyHeadline,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Switch period or Expenses / Incomes above to explore other activity.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    item(key = "trending_ranked_list") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            shadowElevation = 2.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                ReasonCategoryLeaderboard(
                                    rankedItems = rankedItems,
                                    currencyCode = currencyCode,
                                    isDarkTheme = isDarkTheme,
                                    showSharePercent = true,
                                    onItemClick = { selectedReasonItem = it },
                                    testTagPrefix = "trending_full_leaderboard"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
