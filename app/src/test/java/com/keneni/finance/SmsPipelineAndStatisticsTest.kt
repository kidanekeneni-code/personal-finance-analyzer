package com.keneni.finance

import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsCategorizer
import com.keneni.finance.ui.util.AccountMovementsTimeline
import com.keneni.finance.ui.util.MovementFilterMode
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class SmsPipelineAndStatisticsTest {

    private val zone = ZoneId.of("Africa/Addis_Ababa")
    private val billsCat = CategoryEntity(id = 4L, name = "Bills", iconKey = "receipt", colorHex = 0xFF8B5CF6, type = TransactionType.EXPENSE, isDefault = true)
    private val foodCat = CategoryEntity(id = 1L, name = "Food", iconKey = "restaurant", colorHex = 0xFFEF4444, type = TransactionType.EXPENSE, isDefault = true)
    private val transportCat = CategoryEntity(id = 2L, name = "Transport", iconKey = "directions_car", colorHex = 0xFF3B82F6, type = TransactionType.EXPENSE, isDefault = true)
    private val otherIncomeCat = CategoryEntity(id = 9L, name = "Other income", iconKey = "attach_money", colorHex = 0xFF10B981, type = TransactionType.INCOME, isDefault = true)
    private val salaryCat = CategoryEntity(id = 6L, name = "Salary", iconKey = "payments", colorHex = 0xFF10B981, type = TransactionType.INCOME, isDefault = true)

    private fun epochAt(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0, second: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        id: Long,
        amount: Double,
        type: TransactionType,
        category: CategoryEntity,
        epochMillis: Long,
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

    @Test
    fun smsParser_extractsBothIncomingAndOutgoingMovementsAndCategorizesInternet() {
        val t1 = epochAt(2026, 12, 10, 9, 0, 0)
        val t2 = epochAt(2026, 12, 10, 10, 15, 0)
        val t3 = epochAt(2026, 12, 10, 14, 20, 0)
        val t4 = epochAt(2026, 12, 10, 18, 45, 0)

        val messages = listOf(
            RawSmsMessage(
                address = "127",
                body = "Dear customer, you have received ETB 3,570.00 from Abebe Kebede. Your current balance is ETB 3,570.00. Ref: TB1001",
                dateEpochMillis = t1
            ),
            RawSmsMessage(
                address = "127",
                body = "You have paid ETB 3.00 for internet package. Your current balance is ETB 3,567.00.",
                dateEpochMillis = t2
            ),
            RawSmsMessage(
                address = "127",
                body = "You have paid ETB 5.00 for internet package. Your current balance is ETB 3,562.00.",
                dateEpochMillis = t3
            ),
            RawSmsMessage(
                address = "127",
                body = "You have paid ETB 5.00 for internet package. Your current balance is ETB 3,557.00.",
                dateEpochMillis = t4
            )
        )

        val history = LocalSmsTransactionParser.parseAccountHistory(messages)
        assertEquals(4, history.allMovements.size)

        val incoming = history.allMovements.filter { it.isIncoming }
        val outgoing = history.allMovements.filter { !it.isIncoming }
        assertEquals(1, incoming.size)
        assertEquals(3, outgoing.size)
        assertEquals(3570.0, incoming.first().amount, 0.01)
        assertEquals(13.0, outgoing.sumOf { it.amount }, 0.01)

        // Two same-day 5 ETB internet payments at different timestamps must get distinct dedupe keys
        val fiveBirrKeys = outgoing.filter { it.amount == 5.0 }.map { it.dedupeKey }
        assertEquals(2, fiveBirrKeys.size)
        assertNotEquals(fiveBirrKeys[0], fiveBirrKeys[1])

        // Categorizer maps internet spending directly to the "Internet" reason category
        outgoing.forEach { m ->
            val cat = SmsCategorizer.categorize(m)
            assertEquals("Internet", cat.categoryName)
            assertTrue(cat.displayReason.contains("internet", ignoreCase = true))
            assertEquals(TransactionType.EXPENSE, cat.type)
        }
    }

    @Test
    fun smsParser_liveMovementAlert_parsesBothOutgoingAndIncoming() {
        val outAlert = LocalSmsTransactionParser.parseMovementAlert(
            rawSender = "127",
            body = "You have paid ETB 25.00 for internet bundle. Your current balance is ETB 120.00.",
            timestampMillis = epochAt(2026, 12, 11, 11, 0)
        )
        assertNotNull(outAlert)
        assertFalse(outAlert!!.isIncoming)
        assertEquals(25.0, outAlert.amount, 0.01)
        assertEquals(SmsBankSender.TELEBIRR, outAlert.sender)

        val inAlert = LocalSmsTransactionParser.parseMovementAlert(
            rawSender = "CBE",
            body = "Your account has been credited with ETB 1,200.00 for Salary. Available balance ETB 5,200.00. Ref: FT998877",
            timestampMillis = epochAt(2026, 12, 11, 12, 0)
        )
        assertNotNull(inAlert)
        assertTrue(inAlert!!.isIncoming)
        assertEquals(1200.0, inAlert.amount, 0.01)
        assertEquals(SmsBankSender.CBE, inAlert.sender)
        assertEquals("Salary", SmsCategorizer.categorize(inAlert).categoryName)
    }

    @Test
    fun spendingByReason_andCategoryDetail_groupsRepeatedReasonsAccurately() {
        val expenses = listOf(
            tx(1, 3.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 8, 9, 0), note = "Internet"),
            tx(2, 5.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 9, 14, 0), note = "Internet"),
            tx(3, 5.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 10, 18, 0), note = "Internet"),
            tx(4, 80.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 10, 13, 0), note = "Lunch")
        )

        val reasons = StatisticsAnalyticsCalculator.computeSpendingByReason(expenses)
        assertEquals(2, reasons.size)
        assertEquals("Food", reasons[0].label)
        assertEquals(80.0, reasons[0].amount, 0.01)
        assertEquals(1, reasons[0].transactionCount)

        val internetSlice = reasons[1]
        assertEquals("Internet", internetSlice.label)
        assertEquals(13.0, internetSlice.amount, 0.01)
        assertEquals(3, internetSlice.transactionCount)
        assertEquals((13.0 / 93.0 * 100.0).toFloat(), internetSlice.percentage, 0.2f)

        val detail = StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
            title = "Internet",
            isReasonFilter = true,
            matchingTransactions = internetSlice.transactions,
            totalPeriodExpenses = 93.0,
            categoryId = billsCat.id,
            iconKey = billsCat.iconKey,
            colorHex = billsCat.colorHex,
            zoneId = zone
        )
        assertEquals(3, detail.transactionCount)
        assertEquals(13.0, detail.totalAmount, 0.01)
        assertEquals(13.0 / 3.0, detail.averageAmount, 0.01)
        assertEquals(5.0, detail.mostExpensive!!.transaction.amount, 0.01)
        assertEquals(3.0, detail.leastExpensive!!.transaction.amount, 0.01)
        // Sorted newest first
        assertEquals(3L, detail.transactions[0].transaction.id)
        assertEquals(2L, detail.transactions[1].transaction.id)
        assertEquals(1L, detail.transactions[2].transaction.id)
        assertEquals(3, detail.timelinePoints.size)
    }

    @Test
    fun expenseExtremes_identifiesBiggestSingleSmallestSingleAndBiggestReasonTotal() {
        val expenses = listOf(
            tx(1, 3.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 1), note = "Internet"),
            tx(2, 25.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 2), note = "Internet"),
            tx(3, 25.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 3), note = "Internet"),
            tx(4, 40.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 4), note = "Coffee")
        )

        val extremes = StatisticsAnalyticsCalculator.computeExpenseExtremes(expenses)
        assertTrue(extremes.hasData)
        assertEquals(40.0, extremes.biggestSingleExpense!!.transaction.amount, 0.01)
        assertEquals("Coffee", extremes.biggestSingleExpense!!.transaction.note)
        assertEquals(3.0, extremes.smallestSingleExpense!!.transaction.amount, 0.01)
        assertEquals("Internet", extremes.biggestReasonTotal!!.label)
        assertEquals(53.0, extremes.biggestReasonTotal!!.amount, 0.01)
        assertTrue(extremes.showReasonTotalSeparately)

        val empty = StatisticsAnalyticsCalculator.computeExpenseExtremes(emptyList())
        assertFalse(empty.hasData)
        assertNull(empty.biggestSingleExpense)
        assertNull(empty.smallestSingleExpense)
    }

    @Test
    fun incomeSources_groupsByReasonOrProviderAndSumsTo100Percent() {
        val incomes = listOf(
            tx(1, 3000.0, TransactionType.INCOME, salaryCat, epochAt(2026, 12, 1), note = "Salary", paymentMethod = "CBE"),
            tx(2, 1000.0, TransactionType.INCOME, otherIncomeCat, epochAt(2026, 12, 5), note = "Received from Abebe", paymentMethod = "Telebirr")
        )

        val sources = StatisticsAnalyticsCalculator.computeIncomeSources(incomes)
        assertEquals(2, sources.size)
        assertEquals("Salary", sources[0].label)
        assertEquals(75f, sources[0].percentage, 0.2f)
        assertEquals("Received from Abebe", sources[1].label)
        assertEquals(25f, sources[1].percentage, 0.2f)
        assertEquals(100f, sources.sumOf { it.percentage.toDouble() }.toFloat(), 0.2f)
    }

    @Test
    fun weeklyReview_aggregatesThisWeekVsLastWeekAndMonToSunBars() {
        // 2026-12-10 is Thursday -> this week is Mon 2026-12-07..Sun 2026-12-13
        // Last week is Mon 2026-11-30..Sun 2026-12-06
        val refDate = LocalDate.of(2026, 12, 10)
        val txs = listOf(
            // Last week: 400 ETB spent
            tx(1, 400.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 2, 12, 0), note = "Internet"),
            // This week: 320 ETB spent (200 Mon + 120 Thu), 1000 received
            tx(2, 200.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 7, 9, 0), note = "Internet"),
            tx(3, 120.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 10, 14, 0), note = "Lunch"),
            tx(4, 1000.0, TransactionType.INCOME, otherIncomeCat, epochAt(2026, 12, 8, 10, 0), note = "Client")
        )

        val review = StatisticsAnalyticsCalculator.computeWeeklyReview(
            approvedTransactions = txs,
            currencyCode = "ETB",
            referenceDate = refDate,
            zoneId = zone
        )

        assertTrue(review.hasThisWeekActivity)
        assertEquals(320.0, review.thisWeekSpent, 0.01)
        assertEquals(1000.0, review.thisWeekReceived, 0.01)
        assertEquals(680.0, review.thisWeekNet, 0.01)
        assertEquals(3, review.thisWeekTransactionCount)
        assertEquals("Internet", review.biggestReasonThisWeek)
        assertTrue(review.hasLastWeekSpending)
        assertEquals(-20, review.percentChangeVsLastWeek)
        assertEquals(7, review.dailySpending.size)
        assertEquals(DayOfWeek.MONDAY, review.dailySpending[0].dayOfWeek)
        assertEquals(200.0, review.dailySpending[0].amount, 0.01)
        assertEquals(DayOfWeek.THURSDAY, review.dailySpending[3].dayOfWeek)
        assertEquals(120.0, review.dailySpending[3].amount, 0.01)
        assertTrue(review.dailySpending[3].isToday)
        assertTrue(review.summarySentence.contains("Internet"))
        assertTrue(review.summarySentence.contains("20% less"))

        // Honest empty / no-last-week state
        val noLastWeek = StatisticsAnalyticsCalculator.computeWeeklyReview(
            approvedTransactions = txs.drop(1),
            currencyCode = "ETB",
            referenceDate = refDate,
            zoneId = zone
        )
        assertFalse(noLastWeek.hasLastWeekSpending)
        assertNull(noLastWeek.percentChangeVsLastWeek)

        val empty = StatisticsAnalyticsCalculator.computeWeeklyReview(
            approvedTransactions = emptyList(),
            currencyCode = "ETB",
            referenceDate = refDate,
            zoneId = zone
        )
        assertFalse(empty.hasThisWeekActivity)
        assertEquals(0.0, empty.thisWeekSpent, 0.01)
        assertEquals(0, empty.thisWeekTransactionCount)
    }

    @Test
    fun dailyReview_computesTodayVsYesterdaySelectedDayAndHourlyBuckets() {
        val today = LocalDate.of(2026, 12, 10)
        val txs = listOf(
            // Yesterday (Dec 9): 100 ETB spent
            tx(1, 100.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 9, 13, 0), note = "Lunch"),
            // Today (Dec 10): 50 ETB at 09:00 + 30 ETB at 17:00 = 80 ETB spent (-20% vs yesterday), 500 received
            tx(2, 50.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 12, 10, 9, 30), note = "Internet"),
            tx(3, 30.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 10, 17, 15), note = "Coffee"),
            tx(4, 500.0, TransactionType.INCOME, otherIncomeCat, epochAt(2026, 12, 10, 11, 0), note = "Freelance")
        )

        val todayReview = StatisticsAnalyticsCalculator.computeDailyReview(
            approvedTransactions = txs,
            selectedDate = today,
            today = today,
            currencyCode = "ETB",
            zoneId = zone
        )
        assertTrue(todayReview.hasActivity)
        assertTrue(todayReview.isToday)
        assertFalse(todayReview.canGoNext)
        assertEquals(80.0, todayReview.daySpent, 0.01)
        assertEquals(500.0, todayReview.dayReceived, 0.01)
        assertEquals(420.0, todayReview.dayNet, 0.01)
        assertEquals(3, todayReview.dayTransactionCount)
        assertEquals(-20, todayReview.percentChangeVsPreviousDay)
        assertEquals("Internet", todayReview.biggestReason)
        assertEquals(6, todayReview.hourlyBuckets.size)
        // 08h bucket has 50 ETB, 16h bucket has 30 ETB
        assertEquals(50.0, todayReview.hourlyBuckets.first { it.startHour == 8 }.amount, 0.01)
        assertEquals(30.0, todayReview.hourlyBuckets.first { it.startHour == 16 }.amount, 0.01)

        // Selecting yesterday allows going next and has no day-before data -> null percent
        val yesterdayReview = StatisticsAnalyticsCalculator.computeDailyReview(
            approvedTransactions = txs,
            selectedDate = today.minusDays(1),
            today = today,
            currencyCode = "ETB",
            zoneId = zone
        )
        assertFalse(yesterdayReview.isToday)
        assertTrue(yesterdayReview.canGoNext)
        assertEquals(100.0, yesterdayReview.daySpent, 0.01)
        assertNull(yesterdayReview.percentChangeVsPreviousDay)

        // Empty day
        val emptyDay = StatisticsAnalyticsCalculator.computeDailyReview(
            approvedTransactions = txs,
            selectedDate = today.minusDays(3),
            today = today,
            currencyCode = "ETB",
            zoneId = zone
        )
        assertFalse(emptyDay.hasActivity)
        assertTrue(emptyDay.hourlyBuckets.isEmpty())
    }

    @Test
    fun transactionDetailContext_computesSharePercentAndRepeatedReasonTotals() {
        val coffee1 = tx(1, 20.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 8, 9, 0), note = "Coffee", paymentMethod = "Cash", source = TransactionSource.MANUAL)
        val coffee2 = tx(2, 20.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 9, 9, 0), note = "Coffee", paymentMethod = "Cash", source = TransactionSource.MANUAL)
        val coffee3 = tx(3, 20.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 10, 9, 0), note = "Coffee", paymentMethod = "Cash", source = TransactionSource.MANUAL)
        val dinner = tx(4, 40.0, TransactionType.EXPENSE, foodCat, epochAt(2026, 12, 10, 20, 0), note = "Dinner", paymentMethod = "Cash", source = TransactionSource.MANUAL)
        val bus = tx(5, 100.0, TransactionType.EXPENSE, transportCat, epochAt(2026, 12, 10, 8, 0), note = "Bus", paymentMethod = "Cash", source = TransactionSource.MANUAL)

        val ctx = StatisticsAnalyticsCalculator.computeTransactionDetailContext(
            target = coffee3,
            allApprovedTransactions = listOf(coffee1, coffee2, coffee3, dinner, bus)
        )

        assertEquals("Coffee", ctx.reasonLabel)
        assertEquals("Food", ctx.categoryName)
        assertEquals(3, ctx.sameReasonCount)
        assertEquals(60.0, ctx.sameReasonTotal, 0.01)
        // Food total this month = 100, so 20 ETB is 20% of Food
        assertEquals(20f, ctx.categorySharePercent!!, 0.1f)
        // Month total expenses = 200, so 20 ETB is 10% of month
        assertEquals(10f, ctx.monthTypeSharePercent!!, 0.1f)
    }

    @Test
    fun accountMovementsTimeline_filtersInOutAndCombinedNewestFirstAndReconcilesTotals() {
        val t1 = epochAt(2026, 12, 8, 8, 0)
        val t2 = epochAt(2026, 12, 9, 12, 0)
        val t3 = epochAt(2026, 12, 10, 15, 30)
        val t4 = epochAt(2026, 12, 10, 18, 0)

        val txs = listOf(
            tx(1, 3570.0, TransactionType.INCOME, otherIncomeCat, t1, note = "Received from Abebe", paymentMethod = "Telebirr"),
            tx(2, 3.0, TransactionType.EXPENSE, billsCat, t2, note = "Internet", paymentMethod = "Telebirr"),
            tx(3, 5.0, TransactionType.EXPENSE, billsCat, t3, note = "Internet", paymentMethod = "Telebirr"),
            tx(4, 200.0, TransactionType.EXPENSE, foodCat, t4, note = "Dinner", paymentMethod = "CBE")
        )
        val balancePoints = listOf(
            AccountBalancePoint(SmsBankSender.TELEBIRR, 3570.0, t1),
            AccountBalancePoint(SmsBankSender.TELEBIRR, 3567.0, t2),
            AccountBalancePoint(SmsBankSender.TELEBIRR, 3562.0, t3)
        )

        // Single account (Telebirr)
        val telebirrSummary = AccountMovementsTimeline.build(
            transactions = txs,
            balanceHistory = balancePoints,
            senderFilter = SmsBankSender.TELEBIRR
        )
        assertEquals(3570.0, telebirrSummary.totalIn, 0.01)
        assertEquals(8.0, telebirrSummary.totalOut, 0.01)
        assertEquals(1, telebirrSummary.inCount)
        assertEquals(2, telebirrSummary.outCount)

        val moneyIn = telebirrSummary.filtered(MovementFilterMode.MONEY_IN)
        assertEquals(1, moneyIn.size)
        assertTrue(moneyIn.all { it.isIncoming })

        val moneyOut = telebirrSummary.filtered(MovementFilterMode.MONEY_OUT)
        assertEquals(2, moneyOut.size)
        assertTrue(moneyOut.all { !it.isIncoming })
        // Newest first: t3 (5 ETB) before t2 (3 ETB)
        assertEquals(5.0, moneyOut[0].amount, 0.01)
        assertEquals(3562.0, moneyOut[0].runningBalanceAfter!!, 0.01)
        assertEquals(3.0, moneyOut[1].amount, 0.01)

        // All movements combined across all accounts (Total Detail)
        val allAccounts = AccountMovementsTimeline.build(
            transactions = txs,
            balanceHistory = balancePoints,
            senderFilter = null
        )
        val combined = allAccounts.filtered(MovementFilterMode.ALL_MOVEMENTS)
        assertEquals(4, combined.size)
        // Strict newest-first order: t4 -> t3 -> t2 -> t1
        assertEquals(listOf(t4, t3, t2, t1), combined.map { it.dateEpochMillis })
        assertEquals(3570.0, allAccounts.totalIn, 0.01)
        assertEquals(208.0, allAccounts.totalOut, 0.01)
    }

    @Test
    fun analyticsViewModel_smartFallbackSwitchesToLatestMonthWithDataWhenCurrentMonthEmpty() {
        val octTx = tx(1, 50.0, TransactionType.EXPENSE, billsCat, epochAt(2026, 10, 15, 10, 0), note = "Internet")
        val state = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = YearMonth.of(2026, 12),
            currencyCode = "ETB",
            rawAllTransactions = listOf(octTx),
            categories = DefaultCategories.allDefaults,
            referenceDate = LocalDate.of(2026, 12, 10),
            selectedDailyReviewDate = LocalDate.of(2026, 12, 10)
        )

        assertTrue(state.isShowingFallbackMonth)
        assertEquals(YearMonth.of(2026, 10), state.effectiveReferenceMonth)
        assertEquals(50.0, state.periodExpense, 0.01)
        assertEquals(1, state.expenseCategorySlices.size)
    }

    @Test
    fun trendingAggregator_dedupesImportedSmsAgainstInboxMovements() {
        val t = epochAt(2026, 12, 10, 14, 0)
        val importedTx = tx(1, 5.0, TransactionType.EXPENSE, billsCat, t, note = "Internet", paymentMethod = "Telebirr")
        val rawSmsMovement = AccountMovement(
            sender = SmsBankSender.TELEBIRR,
            amount = 5.0,
            isIncoming = false,
            reason = "Paid for internet",
            dateEpochMillis = t
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = listOf(importedTx),
            smsMovements = listOf(rawSmsMovement),
            referenceMonth = YearMonth.of(2026, 12)
        )
        assertEquals(5.0, summary.totalExpenditure, 0.01)
        assertEquals(1, summary.greatestItem?.transactionCount)
    }

    @Test
    fun smsDedupeKeys_areDeterministicAcrossRescansAndUniqueForDistinctSameDayPayments() {
        val t1 = epochAt(2026, 12, 10, 9, 0, 0)
        val t2 = epochAt(2026, 12, 10, 10, 0, 0)
        val t3 = epochAt(2026, 12, 10, 15, 0, 0)

        val raw = listOf(
            RawSmsMessage("127", "You have received ETB 3,570.00 from Abebe. Balance ETB 3,570.00. Ref: TB555", t1),
            RawSmsMessage("127", "You have paid ETB 5.00 for internet. Balance ETB 3,565.00.", t2),
            RawSmsMessage("127", "You have paid ETB 5.00 for internet. Balance ETB 3,560.00.", t3)
        )

        val firstScan = LocalSmsTransactionParser.parseAccountHistory(raw).allMovements
        val secondScan = LocalSmsTransactionParser.parseAccountHistory(raw).allMovements

        assertEquals(3, firstScan.size)
        // Exact same dedupe keys on rescan -> 0 new inserts when filtered by handled keys
        val handledKeys = firstScan.map { it.dedupeKey }.toMutableSet()
        val newlyDetectedOnRescan = secondScan.filter { handledKeys.add(it.dedupeKey) }
        assertTrue(newlyDetectedOnRescan.isEmpty())

        // Both same-day 5 ETB payments kept separate
        assertEquals(3, handledKeys.size)

        // Category mapping covers specific reason categories like Coffee, Internet, Transport, Shopping, and Income
        val liveCoffee = LocalSmsTransactionParser.parseMovementAlert(
            rawSender = "127",
            body = "You have paid ETB 20.00 for coffee shop. Balance ETB 3,540.00.",
            timestampMillis = epochAt(2026, 12, 11, 8, 30)
        )!!
        assertEquals("Coffee", SmsCategorizer.categorize(liveCoffee).categoryName)
        assertTrue(handledKeys.add(liveCoffee.dedupeKey))
    }
}
