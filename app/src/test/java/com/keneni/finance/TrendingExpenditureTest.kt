package com.keneni.finance

import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.TrendDirection
import com.keneni.finance.ui.util.TrendingExpenditureAggregator
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class TrendingExpenditureTest {

    private val dec2026 = YearMonth.of(2026, 12)
    private val nov2026 = YearMonth.of(2026, 11)

    private val foodCat = CategoryEntity(
        id = 1L, name = "Food", type = TransactionType.EXPENSE, iconKey = "food", colorHex = 0xFF1B2A4A
    )
    private val transportCat = CategoryEntity(
        id = 2L, name = "Transport", type = TransactionType.EXPENSE, iconKey = "transport", colorHex = 0xFF2563EB
    )
    private val billsCat = CategoryEntity(
        id = 3L, name = "Bills", type = TransactionType.EXPENSE, iconKey = "bills", colorHex = 0xFF0D9488
    )
    private val shoppingCat = CategoryEntity(
        id = 4L, name = "Shopping", type = TransactionType.EXPENSE, iconKey = "shopping", colorHex = 0xFF7C3AED
    )
    private val salaryCat = CategoryEntity(
        id = 5L, name = "Salary", type = TransactionType.INCOME, iconKey = "salary", colorHex = 0xFF10B981
    )

    private fun epochOn(ym: YearMonth, day: Int = 10): Long =
        LocalDate.of(ym.year, ym.month, day)
            .atTime(12, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private fun txItem(
        id: Long,
        amount: Double,
        category: CategoryEntity,
        dateMillis: Long,
        note: String = "",
        type: TransactionType = TransactionType.EXPENSE,
        source: TransactionSource = TransactionSource.MANUAL,
        isApproved: Boolean = true
    ): TransactionWithCategory = TransactionWithCategory(
        transaction = TransactionEntity(
            id = id,
            title = category.name,
            amount = amount,
            type = type,
            categoryId = category.id,
            dateEpochMillis = dateMillis,
            note = note,
            source = source,
            isApproved = isApproved
        ),
        category = category
    )

    @Test
    fun groupsByReasonWhenPresentAndFallsBackToCategoryOtherwise() {
        val txs = listOf(
            // Two entries with same reason (different casing) -> grouped together
            txItem(1, 800.0, transportCat, epochOn(dec2026, 2), note = "Ride to office"),
            txItem(2, 400.0, transportCat, epochOn(dec2026, 5), note = "ride to office"),
            // Blank reason -> falls back to category name "Food"
            txItem(3, 500.0, foodCat, epochOn(dec2026, 6), note = ""),
            // "Not found" reason -> falls back to category name "Food"
            txItem(4, 300.0, foodCat, epochOn(dec2026, 7), note = "Not found")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            referenceMonth = dec2026
        )

        assertFalse(summary.isEmpty)
        assertEquals(2000.0, summary.totalExpenditure, 0.001)
        assertEquals(2, summary.topItems.size)

        val greatest = summary.greatestItem!!
        assertEquals("Ride to office", greatest.label)
        assertEquals(1200.0, greatest.amount, 0.001)
        assertEquals(60, greatest.sharePercent)
        assertEquals(2, greatest.transactionCount)
        assertTrue(greatest.isFromReason)

        val second = summary.topItems[1]
        assertEquals("Food", second.label)
        assertEquals(800.0, second.amount, 0.001)
        assertEquals(40, second.sharePercent)
        assertFalse(second.isFromReason)
    }

    @Test
    fun ranksGreatestFirstAndLimitsToTopThreeWithAccurateShares() {
        val txs = listOf(
            txItem(1, 500.0, shoppingCat, epochOn(dec2026, 1), note = "Clothes"),
            txItem(2, 2400.0, transportCat, epochOn(dec2026, 3), note = ""),
            txItem(3, 1500.0, billsCat, epochOn(dec2026, 4), note = "Ethio Telecom"),
            txItem(4, 1900.0, foodCat, epochOn(dec2026, 6), note = "Groceries")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            referenceMonth = dec2026
        )

        // Total = 6300
        assertEquals(6300.0, summary.totalExpenditure, 0.001)
        assertEquals(3, summary.topItems.size)
        assertEquals("Transport", summary.greatestItem?.label)
        assertEquals(listOf("Transport", "Groceries", "Ethio Telecom"), summary.topItems.map { it.label })
        assertEquals(38, summary.topItems[0].sharePercent) // 2400 / 6300 = 38.09%
        assertEquals(30, summary.topItems[1].sharePercent) // 1900 / 6300 = 30.15%
        assertEquals(24, summary.topItems[2].sharePercent) // 1500 / 6300 = 23.80%
    }

    @Test
    fun ignoresIncomeAndUnapprovedTransactionsAndReturnsEmptyStateWhenNoSpending() {
        val txs = listOf(
            txItem(1, 15000.0, salaryCat, epochOn(dec2026, 1), type = TransactionType.INCOME),
            txItem(2, 900.0, foodCat, epochOn(dec2026, 5), isApproved = false)
        )
        val incomingSms = listOf(
            AccountMovement(SmsBankSender.TELEBIRR, 5000.0, isIncoming = true, dateEpochMillis = epochOn(dec2026, 4), reason = "Received from Sara")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            smsMovements = incomingSms,
            referenceMonth = dec2026
        )

        assertTrue(summary.isEmpty)
        assertNull(summary.greatestItem)
        assertTrue(summary.topItems.isEmpty())
        assertEquals(0.0, summary.totalExpenditure, 0.001)
    }

    @Test
    fun previousMonthComparisonShowsUpDownAndHidesArrowWhenNoPreviousData() {
        val txs = listOf(
            // Previous month (Nov 2026)
            txItem(1, 1000.0, transportCat, epochOn(nov2026, 10), note = ""),
            txItem(2, 2000.0, foodCat, epochOn(nov2026, 12), note = "Groceries"),
            // Current month (Dec 2026)
            txItem(3, 1800.0, transportCat, epochOn(dec2026, 10), note = ""), // UP vs 1000
            txItem(4, 1200.0, foodCat, epochOn(dec2026, 12), note = "Groceries"), // DOWN vs 2000
            txItem(5, 600.0, billsCat, epochOn(dec2026, 14), note = "Water bill") // No prev data -> NONE
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            referenceMonth = dec2026
        )

        assertTrue(summary.hasPreviousMonthData)
        assertEquals(3, summary.topItems.size)

        val transport = summary.topItems[0]
        assertEquals("Transport", transport.label)
        assertEquals(TrendDirection.UP, transport.trendDirection)

        val groceries = summary.topItems[1]
        assertEquals("Groceries", groceries.label)
        assertEquals(TrendDirection.DOWN, groceries.trendDirection)

        val waterBill = summary.topItems[2]
        assertEquals("Water bill", waterBill.label)
        assertEquals(TrendDirection.NONE, waterBill.trendDirection)
    }

    @Test
    fun whenNoPreviousMonthExistsAtAll_allTrendDirectionsAreNone() {
        val txs = listOf(
            txItem(1, 1200.0, transportCat, epochOn(dec2026, 5), note = ""),
            txItem(2, 800.0, foodCat, epochOn(dec2026, 6), note = "Lunch")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            referenceMonth = dec2026
        )

        assertFalse(summary.hasPreviousMonthData)
        assertTrue(summary.topItems.all { it.trendDirection == TrendDirection.NONE })
    }

    @Test
    fun combinesOutgoingSmsMovementsAndDeduplicatesMatchingApprovedSmsExpense() {
        val t1 = epochOn(dec2026, 8)
        val txs = listOf(
            txItem(
                id = 1,
                amount = 500.0,
                category = billsCat,
                dateMillis = t1,
                note = "Airtime",
                source = TransactionSource.SMS
            )
        )
        val smsMovements = listOf(
            // Duplicate of approved SMS expense above (same amount & time) -> skipped
            AccountMovement(SmsBankSender.TELEBIRR, 500.0, isIncoming = false, dateEpochMillis = t1 + 10_000L, reason = "Airtime"),
            // Distinct outgoing SMS debit -> included
            AccountMovement(SmsBankSender.CBE, 1500.0, isIncoming = false, dateEpochMillis = epochOn(dec2026, 9), reason = "Transfer to Abebe"),
            // Incoming SMS credit -> ignored (expenditure only)
            AccountMovement(SmsBankSender.AWASH, 4000.0, isIncoming = true, dateEpochMillis = epochOn(dec2026, 9), reason = "Salary")
        )

        val summary = TrendingExpenditureAggregator.aggregate(
            transactions = txs,
            smsMovements = smsMovements,
            referenceMonth = dec2026
        )

        assertEquals(2000.0, summary.totalExpenditure, 0.001)
        assertEquals("Transfer to Abebe", summary.greatestItem?.label)
        assertEquals(SmsBankSender.CBE, summary.greatestItem?.providerSender)
        assertEquals(75, summary.greatestItem?.sharePercent)
        assertEquals(2, summary.topItems.size)
        assertEquals("Airtime", summary.topItems[1].label)
        assertEquals(25, summary.topItems[1].sharePercent)
    }

    @Test
    fun dashboardComputePopulatesTrendingExpenditureForSelectedMonth() {
        val txs = listOf(
            txItem(1, 2400.0, transportCat, epochOn(dec2026, 3), note = ""),
            txItem(2, 600.0, foodCat, epochOn(dec2026, 4), note = "Coffee")
        )

        val state = DashboardViewModel.computeDashboard(
            month = dec2026,
            currencyCode = "ETB",
            rawAllTxs = txs,
            pendingCount = 0
        )

        assertFalse(state.trendingExpenditure.isEmpty)
        assertEquals("Transport", state.trendingExpenditure.greatestItem?.label)
        assertEquals(80, state.trendingExpenditure.greatestItem?.sharePercent)
        assertEquals(2, state.trendingExpenditure.topItems.size)
    }
}
