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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.components.CategoryDetailOverlay
import com.keneni.finance.ui.components.DailyRankedTransactionRow
import com.keneni.finance.ui.components.PaynoOvalPillToggle
import com.keneni.finance.ui.components.ReasonCategoryLeaderboard
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailySortMode
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.RankedTrendingReasonItem
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import java.time.LocalDate

@Composable
fun DailyTransactionsScreen(
    allTransactions: List<TransactionWithCategory>,
    categories: List<CategoryEntity>,
    currencyCode: String,
    isDarkTheme: Boolean,
    initialDate: LocalDate = LocalDate.now(),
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
    val clampedInitial = remember(initialDate, today) {
        if (initialDate.isAfter(today)) today else initialDate
    }

    var selectedPeriodName by rememberSaveable(initialPeriod.name) {
        mutableStateOf(initialPeriod.name)
    }
    var selectedEpochDay by rememberSaveable(clampedInitial.toEpochDay()) {
        mutableLongStateOf(clampedInitial.toEpochDay())
    }
    var selectedFilterName by rememberSaveable(initialFilter.name) {
        mutableStateOf(initialFilter.name)
    }
    var selectedSortName by rememberSaveable {
        mutableStateOf(DailySortMode.RANKED.name)
    }

    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var selectedCategoryItem by remember { mutableStateOf<RankedTrendingReasonItem?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    val selectedPeriod = remember(selectedPeriodName) {
        runCatching { HomeTransactionsPeriod.valueOf(selectedPeriodName) }.getOrDefault(HomeTransactionsPeriod.DAILY)
    }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    val filterType = remember(selectedFilterName) {
        runCatching { DailyFilterType.valueOf(selectedFilterName) }.getOrDefault(DailyFilterType.EXPENSES)
    }
    val sortMode = remember(selectedSortName) {
        runCatching { DailySortMode.valueOf(selectedSortName) }.getOrDefault(DailySortMode.RANKED)
    }

    val summary = remember(allTransactions, selectedPeriod, selectedDate, filterType, sortMode, today) {
        DailyTransactionsRanker.computeFullPeriodSummary(
            allTransactions = allTransactions,
            period = selectedPeriod,
            anchorDate = selectedDate,
            filterType = filterType,
            sortMode = sortMode,
            today = today
        )
    }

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

    // Recompute live Reason Category Detail when tapping any podium item or pill row in Ranked mode
    val activeCategoryDetail = remember(selectedCategoryItem, summary) {
        val chosen = selectedCategoryItem ?: return@remember null
        val chosenCategoryId = chosen.matchingTransactions.firstOrNull()?.transaction?.categoryId
        val liveMatch = summary.rankedCategories.firstOrNull {
            it.type == chosen.type && it.reasonCategoryName.equals(chosen.reasonCategoryName, ignoreCase = true)
        } ?: chosenCategoryId?.let { id ->
            summary.rankedCategories.firstOrNull { candidate ->
                candidate.type == chosen.type && candidate.matchingTransactions.any { it.transaction.categoryId == id }
            }
        } ?: return@remember null
        val denominator = if (liveMatch.isIncome) summary.totalMoneyIn else summary.totalMoneyOut
        liveMatch to StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
            title = liveMatch.reasonCategoryName,
            isReasonFilter = true,
            matchingTransactions = liveMatch.matchingTransactions,
            totalPeriodExpenses = denominator,
            iconKey = liveMatch.iconKey,
            colorHex = liveMatch.colorHex,
            providerSender = liveMatch.providerSender
        )
    }

    if (activeCategoryDetail != null) {
        val (liveItem, detailSummary) = activeCategoryDetail
        CategoryDetailOverlay(
            detail = detailSummary,
            periodLabel = "${strings.localizePeriodTitle(summary.dateLabel)} • ${summary.subtitleDate}",
            currencyCode = currencyCode,
            onNavigateBack = { selectedCategoryItem = null },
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
                    .testTag("daily_transactions_screen"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Top Bar: Back + Title
                item(key = "daily_top_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("daily_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = strings.dailyTransactions,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // 2. Period Oval Pill Toggle (Daily | Weekly | Monthly)
                item(key = "daily_period_toggle") {
                    PaynoOvalPillToggle(
                        options = HomeTransactionsPeriod.entries.map { strings.homePeriodLabel(it) },
                        selectedIndex = HomeTransactionsPeriod.entries.indexOf(selectedPeriod),
                        onSelect = { idx ->
                            selectedPeriodName = HomeTransactionsPeriod.entries[idx].name
                        },
                        isDarkTheme = isDarkTheme,
                        height = 38.dp,
                        optionTagPrefix = "daily_full_period_pill",
                        modifier = Modifier.testTag("daily_full_period_toggle")
                    )
                }

                // 3. Date / Period Navigator (< Today / This week / This month >)
                item(key = "daily_date_navigator") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_date_bar"),
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    val prev = when (selectedPeriod) {
                                        HomeTransactionsPeriod.DAILY -> summary.selectedDate.minusDays(1)
                                        HomeTransactionsPeriod.WEEKLY -> summary.selectedDate.minusWeeks(1)
                                        HomeTransactionsPeriod.MONTHLY -> summary.selectedDate.minusMonths(1)
                                    }
                                    selectedEpochDay = prev.toEpochDay()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("daily_prev_day_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronLeft,
                                            contentDescription = "Previous period",
                                            tint = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = strings.localizePeriodTitle(summary.dateLabel),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("daily_date_label")
                                )
                                Text(
                                    text = summary.subtitleDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (summary.canGoNext) {
                                        val next = when (selectedPeriod) {
                                            HomeTransactionsPeriod.DAILY -> summary.selectedDate.plusDays(1)
                                            HomeTransactionsPeriod.WEEKLY -> summary.selectedDate.plusWeeks(1)
                                            HomeTransactionsPeriod.MONTHLY -> summary.selectedDate.plusMonths(1)
                                        }
                                        val clamped = if (next.isAfter(today)) today else next
                                        selectedEpochDay = clamped.toEpochDay()
                                    }
                                },
                                enabled = summary.canGoNext,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("daily_next_day_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = "Next period",
                                            tint = if (summary.canGoNext) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Selected Period Totals Card: Money In / Money Out / Net
                item(key = "daily_totals_card") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_totals_card"),
                        shape = RoundedCornerShape(22.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DailyTotalStatColumn(
                                label = strings.moneyIn,
                                amountText = FinanceFormatters.formatSignedMoney(
                                    amount = summary.totalMoneyIn,
                                    currencyCode = currencyCode,
                                    isPositive = true
                                ),
                                valueColor = financeColors.income,
                                alignment = Alignment.Start,
                                modifier = Modifier.weight(1f)
                            )
                            DailyTotalStatColumn(
                                label = strings.moneyOut,
                                amountText = FinanceFormatters.formatSignedMoney(
                                    amount = summary.totalMoneyOut,
                                    currencyCode = currencyCode,
                                    isPositive = false
                                ),
                                valueColor = financeColors.expense,
                                alignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            )
                            val netColor = when {
                                summary.netAmount > 0.0 -> financeColors.income
                                summary.netAmount < 0.0 -> financeColors.expense
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            DailyTotalStatColumn(
                                label = strings.netLabel,
                                amountText = FinanceFormatters.formatMoney(
                                    summary.netAmount,
                                    currencyCode,
                                    showSign = summary.netAmount != 0.0
                                ),
                                valueColor = netColor,
                                alignment = Alignment.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 5. Oval Pill Filter Toggle (Expenses | Incomes | All) + Oval Pill Sort Toggle (Ranked | Newest)
                item(key = "daily_toggles") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PaynoOvalPillToggle(
                            options = DailyFilterType.entries.map { strings.dailyFilterLabel(it) },
                            selectedIndex = DailyFilterType.entries.indexOf(filterType),
                            onSelect = { idx ->
                                selectedFilterName = DailyFilterType.entries[idx].name
                            },
                            isDarkTheme = isDarkTheme,
                            height = 42.dp,
                            optionTagPrefix = "daily_filter_pill",
                            modifier = Modifier.testTag("daily_filter_toggle")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val countText = if (sortMode == DailySortMode.RANKED) {
                                strings.rankedCategorySummaryText(summary.rankedCategories.size, summary.items.size)
                            } else {
                                strings.entriesCountText(summary.items.size)
                            }
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(modifier = Modifier.widthIn(min = 168.dp, max = 200.dp)) {
                                PaynoOvalPillToggle(
                                    options = DailySortMode.entries.map { strings.dailySortLabel(it) },
                                    selectedIndex = DailySortMode.entries.indexOf(sortMode),
                                    onSelect = { idx ->
                                        selectedSortName = DailySortMode.entries[idx].name
                                    },
                                    isDarkTheme = isDarkTheme,
                                    height = 36.dp,
                                    optionTagPrefix = "daily_sort_pill",
                                    modifier = Modifier.testTag("daily_sort_toggle")
                                )
                            }
                        }
                    }
                }

                // 6. Ranked Leaderboard Podium + Pill Rows (Ranked) OR Chronological List (Newest)
                val isEmptyForCurrentMode = if (sortMode == DailySortMode.RANKED) {
                    summary.rankedCategories.isEmpty()
                } else {
                    summary.items.isEmpty()
                }
                if (isEmptyForCurrentMode) {
                    item(key = "daily_empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("daily_empty_state"),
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
                                val emptyHeadline = when {
                                    !summary.hasAnyOnDay && selectedPeriod == HomeTransactionsPeriod.DAILY -> strings.emptyToday
                                    !summary.hasAnyOnDay && selectedPeriod == HomeTransactionsPeriod.WEEKLY -> strings.emptyWeek
                                    !summary.hasAnyOnDay -> strings.emptyMonth
                                    filterType == DailyFilterType.EXPENSES ->
                                        strings.emptyReasonText(false, selectedPeriod, false, false, summary.dateLabel)
                                    filterType == DailyFilterType.INCOMES ->
                                        strings.emptyReasonText(true, selectedPeriod, false, false, summary.dateLabel)
                                    else -> strings.emptyToday
                                }
                                Text(
                                    text = emptyHeadline,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (!summary.hasAnyOnDay) {
                                        "Use the arrows above to browse earlier dates."
                                    } else {
                                        "Switch the toggle above to view other transactions from ${summary.dateLabel.lowercase()}."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else if (sortMode == DailySortMode.RANKED) {
                    item(key = "daily_leaderboard_card") {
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
                                    rankedItems = summary.rankedCategories,
                                    currencyCode = currencyCode,
                                    isDarkTheme = isDarkTheme,
                                    showSharePercent = false,
                                    onItemClick = { selectedCategoryItem = it },
                                    testTagPrefix = "daily_full_leaderboard"
                                )
                            }
                        }
                    }
                } else {
                    item(key = "daily_list_card") {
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
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                summary.items.forEachIndexed { index, rankedItem ->
                                    DailyRankedTransactionRow(
                                        rankedItem = rankedItem,
                                        currencyCode = currencyCode,
                                        isDarkTheme = isDarkTheme,
                                        showRankBadge = false,
                                        onClick = { selectedDetailItem = rankedItem.item },
                                        modifier = Modifier.testTag("daily_full_row_$index")
                                    )
                                    if (index < summary.items.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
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
private fun DailyTotalStatColumn(
    label: String,
    amountText: String,
    valueColor: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
