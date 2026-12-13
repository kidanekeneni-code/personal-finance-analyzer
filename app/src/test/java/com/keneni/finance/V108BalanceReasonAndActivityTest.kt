package com.keneni.finance

import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.ActivityDirectionFilter
import com.keneni.finance.ui.util.ActivityFilterEngine
import com.keneni.finance.ui.util.ActivityFilterState
import com.keneni.finance.ui.util.ActivitySortOption
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class V108BalanceReasonAndActivityTest {

    private val zone = ZoneId.of("Africa/Addis_Ababa")
    private val legacyBillsCat = CategoryEntity(
        id = 40L,
        name = "Bills",
        type = TransactionType.EXPENSE,
        iconKey = "receipt",
        colorHex = 0xFF8B5CF6
    )
    private val otherExpenseCat = CategoryEntity(
        id = 41L,
        name = "Other",
        type = TransactionType.EXPENSE,
        iconKey = "other_expense",
        colorHex = 0xFF64748B
    )
    private val coffeeCat = DefaultCategories.expenseDefaults.first { it.name == "Coffee" }.copy(id = 1L)
    private val internetCat = DefaultCategories.expenseDefaults.first { it.name == "Internet" }.copy(id = 2L)
    private val transportCat = DefaultCategories.expenseDefaults.first { it.name == "Transport" }.copy(id = 3L)
    private val salaryCat = DefaultCategories.incomeDefaults.first { it.name == "Salary" }.copy(id = 10L)

    private fun epochAt(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun txItem(
        id: Long,
        amount: Double,
        type: TransactionType = TransactionType.EXPENSE,
        category: CategoryEntity = otherExpenseCat,
        epochMillis: Long = epochAt(2026, 12, 10, 10, 0),
        note: String = "",
        paymentMethod: String = "Telebirr",
        source: TransactionSource = TransactionSource.SMS
    ): TransactionWithCategory = TransactionWithCategory(
        transaction = TransactionEntity(
            id = id,
            title = category.name,
            amount = amount,
            type = type,
            categoryId = category.id,
            dateEpochMillis = epochMillis,
            note = note,
            paymentMethod = paymentMethod,
            source = source,
            isApproved = true,
            createdAt = epochMillis
        ),
        category = category
    )

    // -------------------- 1. BALANCE ACCURACY TESTS --------------------

    @Test
    fun homeBalance_usesLatestTrueSmsBalancesOnly_notSumOfTotalInOr5479() {
        val t1 = epochAt(2026, 12, 1, 9, 0)
        val t2 = epochAt(2026, 12, 2, 10, 0)
        val t3 = epochAt(2026, 12, 5, 14, 0)
        val t4 = epochAt(2026, 12, 10, 18, 0)

        // Realistic inbox: Telebirr received 3,570 + older balance 3,565, latest true balance = 1.19;
        // CBE received 2,000 + older balance 2,000, latest true balance = 30.00.
        // Note: Total In - Total Out of imported transactions would be ~5,479 ETB (the v1.0.7 bug!),
        // whereas TRUE latest balances sum strictly to 1.19 + 30.00 = 31.19 ETB.
        val rawInbox = listOf(
            RawSmsMessage("127", "You have received ETB 3,570.00 from Abebe. Your current balance is ETB 3,570.00. Ref: TB01", t1),
            RawSmsMessage("127", "You have paid ETB 5.00 for internet package. Your current balance is ETB 3,565.00.", t2),
            RawSmsMessage("127", "You have paid ETB 86.00 for coffee. Your current balance is ETB 1.19.", t4),
            RawSmsMessage("CBE", "Your account has been credited with ETB 2,000.00 for Salary. Available balance is ETB 2,000.00. Ref: FT01", t2),
            RawSmsMessage("CBE", "Your account was debited with ETB 100.00. Available balance is ETB 30.00. Ref: FT02", t3)
        )

        val parsedHistory = LocalSmsTransactionParser.parseAccountHistory(rawInbox)
        val latestBalances = parsedHistory.latestBalances

        // Imported Room transactions whose sum(in) - sum(out) = 5570 - 191 = 5379 (NOT 31.19!)
        val importedTxs = listOf(
            txItem(1, 3570.0, TransactionType.INCOME, salaryCat, t1, note = "Received from Abebe", paymentMethod = "Telebirr"),
            txItem(2, 5.0, TransactionType.EXPENSE, internetCat, t2, note = "Internet", paymentMethod = "Telebirr"),
            txItem(3, 86.0, TransactionType.EXPENSE, coffeeCat, t4, note = "Coffee", paymentMethod = "Telebirr"),
            txItem(4, 2000.0, TransactionType.INCOME, salaryCat, t2, note = "Salary", paymentMethod = "CBE"),
            txItem(5, 100.0, TransactionType.EXPENSE, otherExpenseCat, t3, note = "", paymentMethod = "CBE")
        )

        val dashboard = DashboardViewModel.computeDashboard(
            month = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTxs = importedTxs,
            pendingCount = 0,
            detectedBalances = latestBalances,
            smsMovements = parsedHistory.recentMovements.values.flatten(),
            historyLatestBalances = parsedHistory.latestBalances
        )

        assertTrue(dashboard.isBalanceFromSms)
        assertEquals(31.19, dashboard.totalBalance, 0.001)
        assertEquals(31.19, dashboard.detectedBalances.sumOf { it.balance }, 0.001)
        assertTrue(dashboard.balanceBreakdownText.contains("Telebirr 1.19"))
        assertTrue(dashboard.balanceBreakdownText.contains("CBE 30"))
        assertTrue(dashboard.accountsWithoutTrueBalance.isEmpty())
    }

    @Test
    fun homeBalance_rescanProducesZeroChange_andOlderBalanceMessagesAreIgnored() {
        val older = epochAt(2026, 12, 1, 9, 0)
        val newer = epochAt(2026, 12, 10, 17, 0)

        // Intentionally out of order + duplicated entries per provider
        val detected = listOf(
            DetectedAccountBalance(SmsBankSender.TELEBIRR, 1.19, newer, reason = "Coffee"),
            DetectedAccountBalance(SmsBankSender.TELEBIRR, 3570.0, older, reason = "Old credit"),
            DetectedAccountBalance(SmsBankSender.CBE, 2500.0, older, reason = "Old balance"),
            DetectedAccountBalance(SmsBankSender.CBE, 30.0, newer, reason = "Latest balance")
        )
        val historyLatest = listOf(
            DetectedAccountBalance(SmsBankSender.TELEBIRR, 1.19, newer, reason = "Coffee"),
            DetectedAccountBalance(SmsBankSender.CBE, 30.0, newer, reason = "Latest balance")
        )

        val firstScan = AccountBalanceCalculator.resolve(
            detectedBalances = detected,
            historyLatestBalances = historyLatest
        )
        val rescan = AccountBalanceCalculator.resolve(
            detectedBalances = detected.reversed(),
            historyLatestBalances = historyLatest
        )

        assertEquals(31.19, firstScan.totalAvailableBalance, 0.001)
        assertEquals(firstScan.totalAvailableBalance, rescan.totalAvailableBalance, 0.001)
        assertEquals(2, firstScan.latestPerAccount.size)
        assertEquals(1.19, firstScan.latestPerAccount.first { it.sender == SmsBankSender.TELEBIRR }.balance, 0.001)
        assertEquals(30.0, firstScan.latestPerAccount.first { it.sender == SmsBankSender.CBE }.balance, 0.001)
    }

    @Test
    fun homeBalance_excludesAccountWithoutTrueSmsBalanceAndLabelsHonestly() {
        val t = epochAt(2026, 12, 10, 12, 0)
        val snapshot = AccountBalanceCalculator.resolve(
            detectedBalances = listOf(
                DetectedAccountBalance(SmsBankSender.TELEBIRR, 1.19, t)
            ),
            smsMovements = listOf(
                com.keneni.finance.sms.AccountMovement(SmsBankSender.TELEBIRR, 10.0, false, t, "Coffee"),
                com.keneni.finance.sms.AccountMovement(SmsBankSender.AWASH, 500.0, true, t, "Deposit")
            )
        )

        assertEquals(1.19, snapshot.totalAvailableBalance, 0.001)
        assertEquals(listOf(SmsBankSender.AWASH), snapshot.accountsWithoutTrueBalance)
        assertTrue(snapshot.breakdownText.contains("Telebirr 1.19"))
        assertTrue(snapshot.breakdownText.contains("Awash"))
        assertTrue(snapshot.breakdownText.contains("not in SMS"))
    }

    // -------------------- 2. REASON CATEGORY & MIGRATION TESTS --------------------

    @Test
    fun reasonCategories_groupCoffeeInternetTransportTransferCustomAndNotFound() {
        // Paid for internet x12 -> Internet
        val internetRes = ReasonCategoryClassifier.classify("Paid for internet", TransactionType.EXPENSE)
        assertEquals("Internet", internetRes.name)

        // Coffee & Buna -> Coffee
        assertEquals("Coffee", ReasonCategoryClassifier.classify("Coffee", TransactionType.EXPENSE).name)
        assertEquals("Coffee", ReasonCategoryClassifier.classify("Morning buna", TransactionType.EXPENSE).name)

        // Taxi / Ride -> Transport
        assertEquals("Transport", ReasonCategoryClassifier.classify("Ride to office", TransactionType.EXPENSE).name)
        assertEquals("Transport", ReasonCategoryClassifier.classify("Taxi", TransactionType.EXPENSE).name)

        // Person transfer / income source -> name-only display label
        val transferAbebe = ReasonCategoryClassifier.classify("Transfer to Abebe", TransactionType.EXPENSE)
        assertEquals("Abebe", transferAbebe.name)
        assertEquals("Transferred to Abebe", transferAbebe.fullDetailWording)

        val receivedSara = ReasonCategoryClassifier.classify("Received from Sara", TransactionType.INCOME)
        assertEquals("Sara", receivedSara.name)
        assertEquals("Received from Sara", receivedSara.fullDetailWording)

        // User-typed custom reason creates its own title-cased category
        val custom = ReasonCategoryClassifier.classify("gym membership", TransactionType.EXPENSE)
        assertEquals("Gym Membership", custom.name)
        assertTrue(custom.isCustom)

        // Missing SMS reason groups honestly under "Not found" (never "Bills")
        val missingSms = ReasonCategoryClassifier.classify(
            reason = "",
            type = TransactionType.EXPENSE,
            fallbackCategoryName = "Bills",
            source = TransactionSource.SMS
        )
        assertEquals("Not found", missingSms.name)
    }

    @Test
    fun statisticsSpendingByCategory_usesReasonCategoriesAndPercentagesSumTo100() {
        val refMonth = YearMonth.of(2026, 12)
        val txs = buildList {
            // 12 repeated "Paid for internet" rows stored under legacy "Bills" -> all group into "Internet"
            repeat(12) { idx ->
                add(
                    txItem(
                        id = idx + 1L,
                        amount = 5.0,
                        category = legacyBillsCat,
                        epochMillis = epochAt(2026, 12, (idx % 10) + 1, 9, 0),
                        note = "Paid for internet"
                    )
                )
            }
            add(txItem(20L, 40.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 8, 8, 0), note = "Coffee"))
            add(txItem(21L, 50.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 9, 10, 0), note = "gym membership", source = TransactionSource.MANUAL))
            add(txItem(22L, 50.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 10, 12, 0), note = "", source = TransactionSource.SMS))
        }

        val stats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = txs,
            categories = DefaultCategories.allDefaults,
            referenceDate = LocalDate.of(2026, 12, 10),
            selectedDailyReviewDate = LocalDate.of(2026, 12, 10)
        )

        val names = stats.expenseCategorySlices.map { it.name }
        assertFalse(names.contains("Bills"))
        assertTrue(names.containsAll(listOf("Internet", "Coffee", "Gym Membership", "Not found")))

        val internetSlice = stats.expenseCategorySlices.first { it.name == "Internet" }
        assertEquals(60.0, internetSlice.amount, 0.01)
        assertEquals(12, stats.categoryTransactionCounts[internetSlice.categoryId])

        val percentSum = stats.expenseCategorySlices.sumOf { it.percentage.toDouble() }
        assertEquals(100.0, percentSum, 0.5)
    }

    @Test
    fun upgradeMigration_recategorizesLegacyBillsIdempotentlyWithZeroDataLoss() {
        val legacyRows = listOf(
            txItem(1L, 5.0, category = legacyBillsCat, note = "Paid for internet", source = TransactionSource.SMS),
            txItem(2L, 25.0, category = legacyBillsCat, note = "Coffee", source = TransactionSource.MANUAL),
            txItem(3L, 100.0, category = legacyBillsCat, note = "", source = TransactionSource.SMS),
            txItem(4L, 450.0, category = otherExpenseCat, note = "gym membership", source = TransactionSource.MANUAL)
        )

        val firstPass = ReasonCategoryClassifier.planMigrationUpdates(legacyRows)
        assertEquals(4, firstPass.size)
        assertEquals("Internet", firstPass[0].second.name)
        assertEquals("Coffee", firstPass[1].second.name)
        assertEquals("Not found", firstPass[2].second.name)
        assertEquals("Gym Membership", firstPass[3].second.name)

        // Simulate applying updates to Room
        val migratedRows = firstPass.mapIndexed { idx, (tx, resolved) ->
            val newCat = CategoryEntity(
                id = 100L + idx,
                name = resolved.name,
                type = resolved.type,
                iconKey = resolved.iconKey,
                colorHex = resolved.colorHex
            )
            TransactionWithCategory(
                transaction = tx.copy(categoryId = newCat.id, title = resolved.name),
                category = newCat
            )
        }

        // Second pass MUST be 100% idempotent (0 updates, exact same 4 records, zero data loss)
        val secondPass = ReasonCategoryClassifier.planMigrationUpdates(migratedRows)
        assertEquals(0, secondPass.size)
        assertEquals(legacyRows.size, migratedRows.size)
        assertEquals(legacyRows.sumOf { it.transaction.amount }, migratedRows.sumOf { it.transaction.amount }, 0.001)
    }

    // -------------------- 3. COMPACT HOME TRENDING TEST --------------------

    @Test
    fun homeTrending_groupsByReasonCategoryWithRepeatCountTotalAndPercent() {
        val txs = listOf(
            txItem(1, 5.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 1), note = "Paid for internet"),
            txItem(2, 10.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 2), note = "Paid for internet"),
            txItem(3, 15.0, category = legacyBillsCat, epochMillis = epochAt(2026, 12, 3), note = "Paid for internet"),
            txItem(4, 20.0, category = coffeeCat, epochMillis = epochAt(2026, 12, 4), note = "Coffee")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            referenceMonth = YearMonth.of(2026, 12)
        )

        assertEquals(2, summary.topItems.size)
        val top = summary.topItems[0]
        assertEquals("Internet", top.label)
        assertEquals(3, top.transactionCount)
        assertEquals(30.0, top.amount, 0.01)
        assertEquals(60, top.sharePercent)
        assertTrue(top.isFromReason)
    }

    // -------------------- 4. ACTIVITY FIND TOOLS TESTS --------------------

    @Test
    fun activityFilter_greaterThanThresholdExcludesEqualOrSmallerAndIncludesGreater() {
        val txs = listOf(
            txItem(1, 50.0, category = coffeeCat, epochMillis = epochAt(2026, 12, 1), note = "Coffee"),
            txItem(2, 100.0, category = transportCat, epochMillis = epochAt(2026, 12, 2), note = "Taxi"),
            txItem(3, 100.01, category = coffeeCat, epochMillis = epochAt(2026, 12, 3), note = "Coffee beans"),
            txItem(4, 350.0, category = internetCat, epochMillis = epochAt(2026, 12, 4), note = "Internet"),
            txItem(5, 1200.0, type = TransactionType.INCOME, category = salaryCat, epochMillis = epochAt(2026, 12, 5), note = "Salary")
        )

        val over100 = ActivityFilterEngine.apply(txs, ActivityFilterState(minAmount = 100.0))
        assertEquals(listOf(5L, 4L, 3L), over100.items.map { it.transaction.id })
        assertEquals(3, over100.count)
        assertEquals(1650.01, over100.totalAmount, 0.001)

        val over500 = ActivityFilterEngine.apply(txs, ActivityFilterState(minAmount = 500.0))
        assertEquals(listOf(5L), over500.items.map { it.transaction.id })

        val customOver250 = ActivityFilterEngine.apply(txs, ActivityFilterState(minAmount = 250.0))
        assertEquals(listOf(5L, 4L), customOver250.items.map { it.transaction.id })
    }

    @Test
    fun activityFilter_combinesCategorySearchDirectionAmountAndAllFourSortOrders() {
        val t1 = epochAt(2026, 12, 1, 9, 0)
        val t2 = epochAt(2026, 12, 2, 9, 0)
        val t3 = epochAt(2026, 12, 3, 9, 0)
        val t4 = epochAt(2026, 12, 4, 9, 0)

        val txs = listOf(
            txItem(1, 45.0, TransactionType.EXPENSE, coffeeCat, t1, note = "Coffee", paymentMethod = "Telebirr"),
            txItem(2, 180.0, TransactionType.EXPENSE, coffeeCat, t2, note = "Coffee beans", paymentMethod = "Telebirr"),
            txItem(3, 220.0, TransactionType.EXPENSE, coffeeCat, t3, note = "Coffee house", paymentMethod = "CBE"),
            txItem(4, 500.0, TransactionType.INCOME, salaryCat, t4, note = "Salary", paymentMethod = "Telebirr")
        )

        // Combined: Category = Coffee + Search = "telebirr" + Direction = OUT + Amount > 100
        val combined = ActivityFilterEngine.apply(
            transactions = txs,
            state = ActivityFilterState(
                selectedCategory = "Coffee",
                searchQuery = "telebirr",
                direction = ActivityDirectionFilter.OUT,
                minAmount = 100.0
            )
        )
        assertEquals(listOf(2L), combined.items.map { it.transaction.id })
        assertEquals(180.0, combined.totalAmount, 0.001)

        // All 4 sort orders
        assertEquals(
            listOf(4L, 3L, 2L, 1L),
            ActivityFilterEngine.apply(txs, ActivityFilterState(sortOption = ActivitySortOption.NEWEST)).items.map { it.transaction.id }
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            ActivityFilterEngine.apply(txs, ActivityFilterState(sortOption = ActivitySortOption.OLDEST)).items.map { it.transaction.id }
        )
        assertEquals(
            listOf(4L, 3L, 2L, 1L),
            ActivityFilterEngine.apply(txs, ActivityFilterState(sortOption = ActivitySortOption.HIGHEST_AMOUNT)).items.map { it.transaction.id }
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            ActivityFilterEngine.apply(txs, ActivityFilterState(sortOption = ActivitySortOption.LOWEST_AMOUNT)).items.map { it.transaction.id }
        )

        // Present categories only (Coffee x3, Salary x1 — Transport/Internet NOT included)
        val present = ActivityFilterEngine.availableReasonCategories(txs)
        assertEquals(listOf("Coffee", "Salary"), present)

        // Honest empty match
        val noMatch = ActivityFilterEngine.apply(txs, ActivityFilterState(minAmount = 10000.0))
        assertEquals(0, noMatch.count)
        assertTrue(noMatch.items.isEmpty())
        assertEquals(0.0, noMatch.totalAmount, 0.001)
    }
}
