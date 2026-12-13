package com.keneni.finance

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.StatisticsChartPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class V109CleanReasonAndStatsPeriodsTest {

    private val zone = ZoneId.of("Africa/Addis_Ababa")

    private fun epochOn(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    // ----------------- 1. CLEAN REASON DISPLAY — NAME ONLY TESTS -----------------

    @Test
    fun receivedFromAmertiKidaneWithAccount_extractsNameOnlyAndMaskedAccount() {
        val rawInput = "Received from Amerti Kidane 100012345678"
        val party = ReasonCategoryClassifier.extractPartyAndAccount(rawInput, TransactionType.INCOME)

        assertEquals("Amerti", party.displayLabel)
        assertEquals("Amerti Kidane", party.personName)
        assertEquals("••••5678", party.maskedAccount)
        assertEquals("Received from Amerti Kidane", party.cleanReason)
        assertTrue(party.isPersonTransfer)

        val classified = ReasonCategoryClassifier.classify(rawInput, TransactionType.INCOME)
        assertEquals("Amerti", classified.name)
        assertEquals("Amerti Kidane", classified.personName)
        assertEquals("••••5678", classified.maskedAccount)
        assertEquals("Received from Amerti Kidane", classified.fullDetailWording)
        assertEquals("received", classified.iconKey)

        // Ensure zero digits or prefixes in display label
        assertFalse(classified.name.contains("Received", ignoreCase = true))
        assertFalse(classified.name.contains("from", ignoreCase = true))
        assertFalse(classified.name.any { it.isDigit() })
    }

    @Test
    fun transferredToAmertiKidaneWithPhoneInParens_extractsNameOnlyAndMaskedAccount() {
        val rawInput = "Transferred to Amerti Kidane (0911223344)"
        val party = ReasonCategoryClassifier.extractPartyAndAccount(rawInput, TransactionType.EXPENSE)

        assertEquals("Amerti", party.displayLabel)
        assertEquals("Amerti Kidane", party.personName)
        assertEquals("••••3344", party.maskedAccount)
        assertEquals("Transferred to Amerti Kidane", party.cleanReason)
        assertTrue(party.isPersonTransfer)

        val classified = ReasonCategoryClassifier.classify(rawInput, TransactionType.EXPENSE)
        assertEquals("Amerti", classified.name)
        assertEquals("Amerti Kidane", classified.personName)
        assertEquals("••••3344", classified.maskedAccount)
        assertEquals("Transferred to Amerti Kidane", classified.fullDetailWording)
        assertEquals("transfer", classified.iconKey)

        assertFalse(classified.name.contains("Transfer", ignoreCase = true))
        assertFalse(classified.name.contains("to", ignoreCase = true))
        assertFalse(classified.name.any { it.isDigit() })
    }

    @Test
    fun transferWithDigitsBeforeName_extractsNameOnlyAndMaskedAccount() {
        // e.g. Awash format "transferred to 100098765432 AMERTI KIDANE"
        val rawInput = "Transferred to 100098765432 Amerti Kidane"
        val party = ReasonCategoryClassifier.extractPartyAndAccount(rawInput, TransactionType.EXPENSE)

        assertEquals("Amerti", party.displayLabel)
        assertEquals("Amerti Kidane", party.personName)
        assertEquals("••••5432", party.maskedAccount)
        assertEquals("Transferred to Amerti Kidane", party.cleanReason)

        val classified = ReasonCategoryClassifier.classify(rawInput, TransactionType.EXPENSE)
        assertEquals("Amerti", classified.name)
        assertEquals("••••5432", classified.maskedAccount)
        assertFalse(classified.name.any { it.isDigit() })
    }

    @Test
    fun standardReasonsStripAllPrefixesAndShowWordOnly() {
        assertEquals("Internet", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for internet"))
        assertEquals("Coffee", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for coffee"))
        assertEquals("Lunch", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for lunch"))
        assertEquals("Breakfast", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Breakfast"))
        assertEquals("Transport", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Transport"))
        assertEquals("Airtime", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for airtime"))
        assertEquals("Electricity", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for electricity"))
        assertEquals("Water", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Paid for water"))
        assertEquals("Abebe", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Transfer to Abebe"))
        assertEquals("Sara", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Received from Sara"))
        assertEquals("Not found", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits(""))
        assertEquals("Not found", ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits("Not found"))
    }

    @Test
    fun smsParserExtractsCleanReasonAndSeparateMaskedAccount() {
        val testEpoch = epochOn(2026, 12, 11)

        // Telebirr with phone in parens
        val telebirrBody = "You have received ETB 500.00 from AMERTI KIDANE (0911223344) with transaction id TB998877. Current balance is ETB 1,200.00."
        val incoming = LocalSmsTransactionParser.parseIncomingAlert("127", telebirrBody, testEpoch)
        assertNotNull(incoming)
        assertEquals("Received from Amerti Kidane", incoming!!.reason)
        assertEquals("••••3344", incoming.counterpartyAccountMasked)
        assertFalse(incoming.reason.any { it.isDigit() })

        // Awash with account before name
        val awashBody = "Your account has been debited with ETB 300.00 transferred to 100098765432 AMERTI KIDANE. Current balance is ETB 5,000.00. Ref: AW123."
        val movement = LocalSmsTransactionParser.parseMovementAlert("Awash", awashBody, testEpoch)
        assertNotNull(movement)
        assertEquals("Transferred to Amerti Kidane", movement!!.reason)
        assertEquals("••••5432", movement.counterpartyAccountMasked)
        assertFalse(movement.reason.any { it.isDigit() })
    }

    @Test
    fun idempotentUpgradeMigrationCleansNotesAndSeparatesMaskedAccount() {
        val dirtyCategory = CategoryEntity(
            id = 50L,
            name = "Bills",
            type = TransactionType.INCOME,
            iconKey = "bills",
            colorHex = 0xFF10B981
        )
        val dirtyRow = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 1L,
                title = "Bills",
                amount = 1500.0,
                type = TransactionType.INCOME,
                categoryId = 50L,
                dateEpochMillis = epochOn(2026, 12, 10),
                note = "Received from Amerti Kidane 100012345678",
                source = TransactionSource.SMS,
                isApproved = true,
                counterpartyAccountMasked = null
            ),
            category = dirtyCategory
        )

        val updates = ReasonCategoryClassifier.planMigrationUpdates(listOf(dirtyRow))
        assertEquals(1, updates.size)
        val (migratedTx, resolvedCat) = updates.first()

        assertEquals("Amerti", resolvedCat.name)
        assertEquals("Received from Amerti Kidane", migratedTx.note)
        assertEquals("••••5678", migratedTx.counterpartyAccountMasked)
        assertFalse(migratedTx.note.any { it.isDigit() })

        // Simulate saved migrated row
        val cleanCategory = CategoryEntity(
            id = 60L,
            name = "Amerti",
            type = TransactionType.INCOME,
            iconKey = "received",
            colorHex = 0xFF10B981
        )
        val cleanRow = TransactionWithCategory(
            transaction = migratedTx.copy(categoryId = cleanCategory.id, title = cleanCategory.name),
            category = cleanCategory
        )

        // Second pass MUST be 100% idempotent
        val secondPass = ReasonCategoryClassifier.planMigrationUpdates(listOf(cleanRow))
        assertEquals(0, secondPass.size)
    }

    // ----------------- 2. STATISTICS CHART PERIODS TESTS -----------------

    @Test
    fun statisticsPeriodsFilterDailyWeeklyMonthlyAccurately() {
        // Reference: Friday, Dec 11, 2026.
        // Current Week (Mon-Sun): Mon Dec 7, 2026 to Sun Dec 13, 2026.
        // Current Month: Dec 2026.
        val refDate = LocalDate.of(2026, 12, 11)
        val refMonth = YearMonth.of(2026, 12)

        val cat = CategoryEntity(id = 1L, name = "Food", type = TransactionType.EXPENSE, iconKey = "food", colorHex = 0xFF1B2A4A)

        fun createTx(id: Long, year: Int, month: Int, day: Int, amount: Double, note: String): TransactionWithCategory {
            val epoch = epochOn(year, month, day)
            return TransactionWithCategory(
                transaction = TransactionEntity(
                    id = id,
                    title = "Food",
                    amount = amount,
                    type = TransactionType.EXPENSE,
                    categoryId = 1L,
                    dateEpochMillis = epoch,
                    note = note,
                    isApproved = true
                ),
                category = cat
            )
        }

        val allTxs = listOf(
            createTx(1L, 2026, 12, 11, 50.0, "Coffee"), // TODAY (Friday Dec 11)
            createTx(2L, 2026, 12, 9, 80.0, "Lunch"),   // THIS WEEK (Wednesday Dec 9)
            createTx(3L, 2026, 12, 2, 120.0, "Internet"), // THIS MONTH, but PREVIOUS WEEK (Dec 2)
            createTx(4L, 2026, 11, 25, 200.0, "Dinner") // PREVIOUS MONTH (Nov 25)
        )

        // 1. DAILY: Today only (Dec 11)
        val dailyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            transactions = allTxs,
            type = TransactionType.EXPENSE,
            period = StatisticsChartPeriod.DAILY,
            referenceDate = refDate,
            referenceMonth = refMonth
        )
        assertEquals(listOf(1L), dailyExpenses.map { it.transaction.id })
        assertEquals(50.0, dailyExpenses.sumOf { it.transaction.amount }, 0.001)

        val dailySlices = StatisticsAnalyticsCalculator.computeSpendingByReason(dailyExpenses)
        assertEquals(1, dailySlices.size)
        assertEquals("Coffee", dailySlices[0].label)
        assertEquals(100f, dailySlices[0].percentage, 0.1f)

        // 2. WEEKLY: Current Mon-Sun week only (Dec 7 to Dec 13)
        val weeklyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            transactions = allTxs,
            type = TransactionType.EXPENSE,
            period = StatisticsChartPeriod.WEEKLY,
            referenceDate = refDate,
            referenceMonth = refMonth
        )
        assertEquals(listOf(1L, 2L), weeklyExpenses.map { it.transaction.id })
        assertEquals(130.0, weeklyExpenses.sumOf { it.transaction.amount }, 0.001)

        val weeklySlices = StatisticsAnalyticsCalculator.computeSpendingByReason(weeklyExpenses)
        assertEquals(2, weeklySlices.size)
        assertEquals("Lunch", weeklySlices[0].label) // 80 / 130
        assertEquals("Coffee", weeklySlices[1].label) // 50 / 130

        // 3. MONTHLY: Current month only (Dec 2026)
        val monthlyExpenses = StatisticsAnalyticsCalculator.filterTransactionsForChartPeriod(
            transactions = allTxs,
            type = TransactionType.EXPENSE,
            period = StatisticsChartPeriod.MONTHLY,
            referenceDate = refDate,
            referenceMonth = refMonth
        )
        assertEquals(listOf(1L, 2L, 3L), monthlyExpenses.map { it.transaction.id })
        assertEquals(250.0, monthlyExpenses.sumOf { it.transaction.amount }, 0.001)

        val monthlySlices = StatisticsAnalyticsCalculator.computeSpendingByReason(monthlyExpenses)
        assertEquals(3, monthlySlices.size)
        assertEquals("Internet", monthlySlices[0].label) // 120 / 250
        assertEquals("Lunch", monthlySlices[1].label) // 80 / 250
        assertEquals("Coffee", monthlySlices[2].label) // 50 / 250
    }
}
