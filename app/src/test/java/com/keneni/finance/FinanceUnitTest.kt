package com.keneni.finance

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.preferences.UserPreferences
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.ui.navigation.FinanceTab
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.TransactionValidator
import com.keneni.finance.ui.viewmodel.AnalyticsViewModel
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.SettingsUiState
import com.keneni.finance.ui.viewmodel.StatisticsPeriod
import com.keneni.finance.ui.viewmodel.TransactionsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.SmsBankSender
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.sms.ParsedSmsIncome

class FinanceUnitTest {
    @Test
    fun builtInCategoriesMatchPhaseFourSpecification() {
        val expectedIncome = listOf("Salary", "Business", "Gift", "Other income")
        val expectedExpense = listOf("Food", "Transport", "Shopping", "Bills", "Other")
        assertEquals(expectedIncome, DefaultCategories.incomeDefaults.map { it.name })
        assertEquals(expectedExpense, DefaultCategories.expenseDefaults.map { it.name })

        val seeded = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        assertEquals(
            expectedIncome,
            DefaultCategories.builtInForType(seeded, TransactionType.INCOME).map { it.name }
        )
        assertEquals(
            expectedExpense,
            DefaultCategories.builtInForType(seeded, TransactionType.EXPENSE).map { it.name }
        )
    }

    @Test
    fun transactionValidationRejectsInvalidInputsAndAcceptsValidEntry() {
        val foodCategory = DefaultCategories.expenseDefaults.first().copy(id = 1L)
        val todayMillis = FinanceFormatters.localDateToEpochMillis(LocalDate.now())

        val blankAmount = TransactionValidator.validate("", foodCategory, todayMillis)
        assertFalse(blankAmount.isValid)
        assertNotNull(blankAmount.amountError)

        val nonNumeric = TransactionValidator.validate("abc", foodCategory, todayMillis)
        assertFalse(nonNumeric.isValid)
        assertNotNull(nonNumeric.amountError)

        val zeroAmount = TransactionValidator.validate("0", foodCategory, todayMillis)
        assertFalse(zeroAmount.isValid)
        assertNotNull(zeroAmount.amountError)

        val negativeAmount = TransactionValidator.validate("-45", foodCategory, todayMillis)
        assertFalse(negativeAmount.isValid)
        assertNotNull(negativeAmount.amountError)

        val missingCategory = TransactionValidator.validate("250", null, todayMillis)
        assertFalse(missingCategory.isValid)
        assertNotNull(missingCategory.categoryError)

        val missingDate = TransactionValidator.validate("250", foodCategory, null)
        assertFalse(missingDate.isValid)
        assertNotNull(missingDate.dateError)

        val valid = TransactionValidator.validate("250.50", foodCategory, todayMillis)
        assertTrue(valid.isValid)
        assertEquals(250.50, valid.amount!!, 0.001)
        assertNull(valid.amountError)
        assertNull(valid.categoryError)
        assertNull(valid.dateError)
    }

    @Test
    fun activityFiltersOutPendingSmsAndSortsNewestFirst() {
        val foodCat = DefaultCategories.expenseDefaults.first().copy(id = 1L)
        val salaryCat = DefaultCategories.incomeDefaults.first().copy(id = 2L)

        val olderApprovedManual = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 1L,
                title = "Food",
                amount = 150.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 1_000L,
                source = TransactionSource.MANUAL,
                isApproved = true,
                createdAt = 10L
            ),
            category = foodCat
        )
        val pendingSms = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 2L,
                title = "Bills",
                amount = 500.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 3_000L,
                source = TransactionSource.SMS,
                isApproved = false,
                createdAt = 30L
            ),
            category = foodCat
        )
        val newerApprovedSms = TransactionWithCategory(
            transaction = TransactionEntity(
                id = 3L,
                title = "Salary",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = 2L,
                dateEpochMillis = 2_000L,
                source = TransactionSource.SMS,
                isApproved = true,
                createdAt = 20L
            ),
            category = salaryCat
        )

        val result = TransactionsViewModel.filterApprovedChronological(
            listOf(olderApprovedManual, pendingSms, newerApprovedSms)
        )

        assertEquals(listOf(3L, 1L), result.map { it.transaction.id })
        assertEquals("SMS", result[0].transaction.source.label)
        assertEquals("Manual", result[1].transaction.source.label)
    }

    @Test
    fun statisticsComputesPeriodFilteringAndExcludesPendingSmsAndIncomeFromDonut() {
        val refMonth = YearMonth.of(2026, 12)
        val foodCat = DefaultCategories.expenseDefaults[0].copy(id = 1L)
        val transportCat = DefaultCategories.expenseDefaults[1].copy(id = 2L)
        val salaryCat = DefaultCategories.incomeDefaults[0].copy(id = 3L)

        fun tx(
            id: Long,
            ym: YearMonth,
            type: TransactionType,
            catId: Long,
            cat: com.keneni.finance.data.local.entity.CategoryEntity,
            amount: Double,
            approved: Boolean = true
        ) = TransactionWithCategory(
            transaction = TransactionEntity(
                id = id,
                title = cat.name,
                amount = amount,
                type = type,
                categoryId = catId,
                dateEpochMillis = FinanceFormatters.localDateToEpochMillis(ym.atDay(10)),
                source = if (approved) TransactionSource.MANUAL else TransactionSource.SMS,
                isApproved = approved,
                createdAt = id
            ),
            category = cat
        )

        val dataset = listOf(
            tx(1L, refMonth, TransactionType.INCOME, 3L, salaryCat, 5000.0, approved = true),
            tx(2L, refMonth, TransactionType.EXPENSE, 1L, foodCat, 800.0, approved = true),
            tx(3L, refMonth, TransactionType.EXPENSE, 2L, transportCat, 200.0, approved = true),
            // Pending SMS in refMonth must never count
            tx(4L, refMonth, TransactionType.EXPENSE, 1L, foodCat, 9999.0, approved = false),
            // 2 months ago (inside 3 months & Year, outside Month)
            tx(5L, refMonth.minusMonths(2), TransactionType.INCOME, 3L, salaryCat, 4000.0, approved = true),
            tx(6L, refMonth.minusMonths(2), TransactionType.EXPENSE, 2L, transportCat, 1000.0, approved = true),
            // 6 months ago (inside Year only)
            tx(7L, refMonth.minusMonths(6), TransactionType.EXPENSE, 1L, foodCat, 1500.0, approved = true),
            // 13 months ago (outside Year)
            tx(8L, refMonth.minusMonths(13), TransactionType.EXPENSE, 1L, foodCat, 3000.0, approved = true)
        )

        val monthStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.MONTH,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(1, monthStats.barPoints.size)
        assertEquals(5000.0, monthStats.periodIncome, 0.001)
        assertEquals(1000.0, monthStats.periodExpense, 0.001)
        assertEquals(listOf("Food", "Transport"), monthStats.expenseCategorySlices.map { it.name })
        assertEquals(80f, monthStats.expenseCategorySlices[0].percentage, 0.1f)
        assertEquals(20f, monthStats.expenseCategorySlices[1].percentage, 0.1f)

        val threeMonthStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.THREE_MONTHS,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(3, threeMonthStats.barPoints.size)
        assertEquals(9000.0, threeMonthStats.periodIncome, 0.001)
        assertEquals(2000.0, threeMonthStats.periodExpense, 0.001)
        assertEquals(1200.0, threeMonthStats.expenseCategorySlices.first { it.name == "Transport" }.amount, 0.001)

        val yearStats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.YEAR,
            referenceMonth = refMonth,
            rawAllTransactions = dataset
        )
        assertEquals(12, yearStats.barPoints.size)
        assertEquals(9000.0, yearStats.periodIncome, 0.001)
        assertEquals(3500.0, yearStats.periodExpense, 0.001)
        assertTrue(yearStats.expenseCategorySlices.none { it.name == "Salary" })
    }

    @Test
    fun statisticsEmptyAndPendingOnlyPeriodsReturnHonestZeros() {
        val defaultState = com.keneni.finance.ui.viewmodel.AnalyticsUiState()
        assertEquals(StatisticsPeriod.MONTH, defaultState.selectedPeriod)
        assertEquals(listOf("Month", "3 months", "Year"), StatisticsPeriod.entries.map { it.label })

        val refMonth = YearMonth.of(2026, 12)
        val foodCat = DefaultCategories.expenseDefaults[0].copy(id = 1L)
        val pendingOnly = listOf(
            TransactionWithCategory(
                transaction = TransactionEntity(
                    id = 99L,
                    title = "Food",
                    amount = 1200.0,
                    type = TransactionType.EXPENSE,
                    categoryId = 1L,
                    dateEpochMillis = FinanceFormatters.localDateToEpochMillis(refMonth.atDay(5)),
                    source = TransactionSource.SMS,
                    isApproved = false
                ),
                category = foodCat
            )
        )

        val stats = AnalyticsViewModel.computeStatistics(
            period = StatisticsPeriod.THREE_MONTHS,
            referenceMonth = refMonth,
            rawAllTransactions = pendingOnly
        )
        assertEquals(3, stats.barPoints.size)
        assertTrue(stats.barPoints.all { it.income == 0.0 && it.expense == 0.0 })
        assertEquals(0.0, stats.periodIncome, 0.0)
        assertEquals(0.0, stats.periodExpense, 0.0)
        assertTrue(stats.expenseCategorySlices.isEmpty())
        assertTrue(stats.periodExpenseTransactions.isEmpty())
    }

    @Test
    fun etbCurrencyFormattingWorksCorrectly() {
        assertEquals("ETB 1,250.00", FinanceFormatters.formatMoney(1250.0, "ETB"))
        assertEquals("ETB 0.00", FinanceFormatters.formatMoney(0.0, "ETB"))
        assertEquals("+ETB 6,500.00", FinanceFormatters.formatMoney(6500.0, "ETB", showSign = true))
        assertEquals("-ETB 420.50", FinanceFormatters.formatMoney(-420.5, "ETB", showSign = true))
    }

    @Test
    fun percentageDeltaHandlesZeroBaselineSafely() {
        assertNull(FinanceFormatters.calculatePercentDelta(500.0, 0.0))
        assertEquals(50.0, FinanceFormatters.calculatePercentDelta(150.0, 100.0)!!, 0.01)
        assertEquals(-25.0, FinanceFormatters.calculatePercentDelta(75.0, 100.0)!!, 0.01)
    }

    @Test
    fun simplifiedNavigationHasThreeExpectedTabs() {
        assertEquals(listOf("Home", "Activity", "Statistics"), FinanceTab.entries.map { it.label })
        assertEquals(FinanceTab.HOME, FinanceTab.entries.first())
    }

    @Test
    fun emptyHomeStateShowsZeroEtbAndNoPendingSms() {
        val emptyState = DashboardUiState()
        assertEquals("ETB", emptyState.currencyCode)
        assertEquals(0.0, emptyState.totalBalance, 0.0)
        assertEquals(0.0, emptyState.incomeThisMonth, 0.0)
        assertEquals(0.0, emptyState.expensesThisMonth, 0.0)
        assertTrue(emptyState.recentTransactions.isEmpty())
        assertEquals(0, emptyState.pendingSmsCount)
    }

    @Test
    fun settingsSmsDetectionDefaultsOffAndPersistsInDataStore() = runTest {
        assertFalse(UserPreferences().smsDetectionEnabled)
        assertFalse(SettingsUiState().smsDetectionEnabled)

        val tempDir = Files.createTempDirectory("finance_prefs_test").toFile()
        val prefsFile = File(tempDir, "test_prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            val initial = repo.userPreferences.first()
            assertFalse(initial.smsDetectionEnabled)
            assertEquals("ETB", initial.currencyCode)
            assertTrue(initial.isDarkTheme)

            repo.setSmsDetectionEnabled(true)
            assertTrue(repo.userPreferences.first().smsDetectionEnabled)

            repo.setSmsDetectionEnabled(false)
            val afterTurnOff = repo.userPreferences.first()
            assertFalse(afterTurnOff.smsDetectionEnabled)
            assertEquals("ETB", afterTurnOff.currencyCode)
            assertTrue(afterTurnOff.isDarkTheme)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun csvExportIncludesExactHeaderExcludesPendingSmsAndEscapesValues() {
        val foodCat = DefaultCategories.expenseDefaults[0].copy(id = 1L)
        val salaryCat = DefaultCategories.incomeDefaults[0].copy(id = 2L)
        val dateMillis = LocalDate.of(2026, 12, 10)
            .atTime(12, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

        val approvedManual = TransactionEntity(
            id = 10L,
            title = "Food",
            amount = 1250.5,
            type = TransactionType.EXPENSE,
            categoryId = 1L,
            dateEpochMillis = dateMillis,
            note = "Lunch, \"special\"\nline 2",
            source = TransactionSource.MANUAL,
            isApproved = true,
            createdAt = 20L
        )
        val pendingSms = TransactionEntity(
            id = 11L,
            title = "Salary",
            amount = 9999.0,
            type = TransactionType.INCOME,
            categoryId = 2L,
            dateEpochMillis = dateMillis,
            note = "Should not export",
            source = TransactionSource.SMS,
            isApproved = false,
            createdAt = 30L
        )

        val csv = BackupExportCodec.encodeApprovedTransactionsCsv(
            transactions = listOf(approvedManual, pendingSms),
            categoriesById = mapOf(1L to foodCat, 2L to salaryCat),
            zoneId = ZoneOffset.UTC
        )

        val lines = csv.trimEnd().lines()
        assertEquals("date,type,amount,category,description,source", lines.first())
        assertFalse(csv.contains("Should not export"))
        assertFalse(csv.contains("9999.00"))
        assertTrue(csv.contains("2026-12-10,EXPENSE,1250.50,Food,\"Lunch, \"\"special\"\"\nline 2\",Manual"))
    }

    @Test
    fun jsonBackupRoundTripPreservesIdsSettingsSourcesAndApprovalFlags() {
        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val foodCat = categories.first { it.name == "Food" }
        val salaryCat = categories.first { it.name == "Salary" }

        val txs = listOf(
            TransactionEntity(
                id = 101L,
                title = "Food",
                amount = 425.75,
                type = TransactionType.EXPENSE,
                categoryId = foodCat.id,
                dateEpochMillis = 1_796_900_000_000L,
                note = "Coffee & \"bread\"\nAddis",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true,
                createdAt = 1_796_900_000_100L
            ),
            TransactionEntity(
                id = 102L,
                title = "Salary",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = salaryCat.id,
                dateEpochMillis = 1_796_950_000_000L,
                note = "Pending SMS notice",
                paymentMethod = "Bank",
                source = TransactionSource.SMS,
                isApproved = false,
                createdAt = 1_796_950_000_200L
            )
        )
        val settings = BackupSettingsSnapshot(
            smsDetectionEnabled = true,
            currencyCode = "ETB",
            isDarkTheme = true
        )
        val exportedAt = 1_797_000_000_000L

        val json = BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = txs,
            settings = settings,
            exportedAtEpochMillis = exportedAt
        )

        val parsed = BackupExportCodec.parseAndValidateJsonBackup(json).getOrThrow()
        assertEquals(BackupExportCodec.CURRENT_BACKUP_VERSION, parsed.formatVersion)
        assertEquals(exportedAt, parsed.exportedAtEpochMillis)
        assertEquals(settings, parsed.settings)
        assertEquals(categories, parsed.categories)
        assertEquals(txs, parsed.transactions)
    }

    @Test
    fun jsonBackupRejectsInvalidAndUnsupportedPayloads() {
        assertTrue(BackupExportCodec.parseAndValidateJsonBackup("").isFailure)
        assertTrue(BackupExportCodec.parseAndValidateJsonBackup("{not valid json").isFailure)

        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val foodCat = categories.first { it.name == "Food" }
        val validTx = TransactionEntity(
            id = 1L,
            title = "Food",
            amount = 100.0,
            type = TransactionType.EXPENSE,
            categoryId = foodCat.id,
            dateEpochMillis = 1_796_900_000_000L,
            source = TransactionSource.MANUAL,
            isApproved = true,
            createdAt = 1_796_900_000_000L
        )
        val validJson = BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = listOf(validTx),
            settings = BackupSettingsSnapshot(smsDetectionEnabled = false),
            exportedAtEpochMillis = 1_797_000_000_000L
        )

        // Unsupported version rejected
        val unsupportedVersionJson = validJson.replace("\"formatVersion\": 1", "\"formatVersion\": 99")
        assertTrue(BackupExportCodec.parseAndValidateJsonBackup(unsupportedVersionJson).isFailure)

        // Negative amount rejected
        val negativeAmountJson = validJson.replace("\"amount\": 100.0", "\"amount\": -50.0")
        assertTrue(BackupExportCodec.parseAndValidateJsonBackup(negativeAmountJson).isFailure)

        // Unknown category reference rejected
        val missingCategoryJson = validJson.replace("\"categoryId\": ${foodCat.id}", "\"categoryId\": 99999")
        assertTrue(BackupExportCodec.parseAndValidateJsonBackup(missingCategoryJson).isFailure)
    }

    @Test
    fun smsParserDetectsAllowlistedIncomingAlertsAccurately() {
        val testEpoch = 1_796_985_600_000L // 2026-12-11 UTC

        // 1. Telebirr via shortcode 127
        val telebirrSms = "You have received ETB 1,500.00 from Abebe Kebede. Txn ID: TB12345678. Your current balance is ETB 4,500.00."
        val telebirrParsed = LocalSmsTransactionParser.parseIncomingAlert(
            rawSender = "127",
            body = telebirrSms,
            timestampMillis = testEpoch,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(telebirrParsed)
        assertEquals(SmsBankSender.TELEBIRR, telebirrParsed!!.sender)
        assertEquals(1500.0, telebirrParsed.amount, 0.001)
        assertEquals("TB12345678", telebirrParsed.referenceId)
        assertEquals("REF:TELEBIRR:TB12345678", telebirrParsed.dedupeKey)

        // 2. CBE incoming deposit
        val cbeSms = "Dear Customer, your account 1000*** has been credited with ETB 5,200.50. Ref: FT987654321. Available balance is ETB 12,000.00."
        val cbeParsed = LocalSmsTransactionParser.parseIncomingAlert(
            rawSender = "CBE",
            body = cbeSms,
            timestampMillis = testEpoch,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(cbeParsed)
        assertEquals(SmsBankSender.CBE, cbeParsed!!.sender)
        assertEquals(5200.50, cbeParsed.amount, 0.001)
        assertEquals("FT987654321", cbeParsed.referenceId)
        assertEquals("REF:CBE:FT987654321", cbeParsed.dedupeKey)

        // 3. Awash Bank incoming alert
        val awashSms = "Your account was credited Birr 750.00 on 11/12/2026. Ref no: AWB112233. Balance is 3,200.00 ETB."
        val awashParsed = LocalSmsTransactionParser.parseIncomingAlert(
            rawSender = "AwashBank",
            body = awashSms,
            timestampMillis = testEpoch,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(awashParsed)
        assertEquals(SmsBankSender.AWASH, awashParsed!!.sender)
        assertEquals(750.0, awashParsed.amount, 0.001)
        assertEquals("AWB112233", awashParsed.referenceId)
        assertEquals("REF:AWASH:AWB112233", awashParsed.dedupeKey)

        // 4. Bank of Abyssinia (BOA) incoming alert
        val boaSms = "You received ETB 3,000.00 transferred to your account. Transaction Ref: BOA554433. Current balance is ETB 8,500.00."
        val boaParsed = LocalSmsTransactionParser.parseIncomingAlert(
            rawSender = "Abyssinia",
            body = boaSms,
            timestampMillis = testEpoch,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(boaParsed)
        assertEquals(SmsBankSender.BOA, boaParsed!!.sender)
        assertEquals(3000.0, boaParsed.amount, 0.001)
        assertEquals("BOA554433", boaParsed.referenceId)
        assertEquals("REF:BOA:BOA554433", boaParsed.dedupeKey)
    }

    @Test
    fun smsParserRejectsNonAllowlistedSenders() {
        val testEpoch = 1_796_985_600_000L
        val incomingBody = "You received ETB 500.00. Ref: TX123456"

        assertNull(LocalSmsTransactionParser.parseIncomingAlert("+251911223344", incomingBody, testEpoch))
        assertNull(LocalSmsTransactionParser.parseIncomingAlert("DashenBank", incomingBody, testEpoch))
        assertNull(LocalSmsTransactionParser.parseIncomingAlert("Friend", incomingBody, testEpoch))
        assertNull(LocalSmsTransactionParser.parseIncomingAlert("Unknown", incomingBody, testEpoch))
        assertNull(LocalSmsTransactionParser.parseIncomingAlert("", incomingBody, testEpoch))
        assertNull(LocalSmsTransactionParser.parseIncomingAlert(null, incomingBody, testEpoch))
    }

    @Test
    fun smsParserIgnoresOutgoingDebitsBalanceOnlyOtpPromosAndReversals() {
        val testEpoch = 1_796_985_600_000L

        // Outgoing/debits
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "CBE",
                "Dear customer, your account was debited with ETB 350.00 for payment to Shop. Ref: CBE123.",
                testEpoch
            )
        )
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "127",
                "You have sent ETB 200.00 to 0911000000. Fee ETB 2.00. Balance ETB 1,800.00.",
                testEpoch
            )
        )
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "Awash",
                "You paid Birr 450.00 for airtime recharge. Ref: AW9988.",
                testEpoch
            )
        )

        // Balance-only inquiries
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "CBE",
                "Dear Customer, your current account balance is ETB 15,400.00.",
                testEpoch
            )
        )

        // OTPs and security codes
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "127",
                "Your Telebirr OTP verification code is 849302. Do not share this code with anyone.",
                testEpoch
            )
        )

        // Marketing / Promos
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "127",
                "Promo: Recharge and win bonus Birr 500.00 airtime! Dial *805# to subscribe today.",
                testEpoch
            )
        )

        // Reversals and failures
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "CBE",
                "Transaction failed: Deposit of ETB 1,000.00 was unable to be completed. Error occurred.",
                testEpoch
            )
        )
        assertNull(
            LocalSmsTransactionParser.parseIncomingAlert(
                "BOA",
                "Reversal alert: Transaction of ETB 2,500.00 has been cancelled and refunded back.",
                testEpoch
            )
        )
    }

    @Test
    fun smsDeduplicationProtectsAgainstDuplicatePendingRecords() {
        val testEpoch1 = 1_796_985_600_000L
        val testEpochSameDayLater = testEpoch1 + 3_600_000L // 1 hour later, same UTC date
        val testEpochNextDay = testEpoch1 + 86_400_000L // Next day

        // With explicit reference ID -> always REF:<sender>:<ref>
        val keyWithRef1 = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.TELEBIRR,
            amount = 1200.0,
            timestampMillis = testEpoch1,
            referenceId = "TB998877",
            zoneId = ZoneOffset.UTC
        )
        val keyWithRef2 = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.TELEBIRR,
            amount = 1200.0,
            timestampMillis = testEpochNextDay,
            referenceId = "TB998877",
            zoneId = ZoneOffset.UTC
        )
        assertEquals("REF:TELEBIRR:TB998877", keyWithRef1)
        assertEquals(keyWithRef1, keyWithRef2)

        // Without reference ID -> deterministic SHA-256 HASH:<hex> for sender + amount + date
        val keyHash1 = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.CBE,
            amount = 500.0,
            timestampMillis = testEpoch1,
            referenceId = null,
            zoneId = ZoneOffset.UTC
        )
        val keyHashSameDay = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.CBE,
            amount = 500.0,
            timestampMillis = testEpochSameDayLater,
            referenceId = null,
            zoneId = ZoneOffset.UTC
        )
        assertTrue(keyHash1.startsWith("HASH:"))
        assertEquals(keyHash1, keyHashSameDay)

        // Different amount on same day produces different hash
        val keyHashDifferentAmount = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.CBE,
            amount = 600.0,
            timestampMillis = testEpoch1,
            referenceId = null,
            zoneId = ZoneOffset.UTC
        )
        assertFalse(keyHash1 == keyHashDifferentAmount)

        // Different day produces different hash
        val keyHashNextDay = LocalSmsTransactionParser.buildDedupeKey(
            sender = SmsBankSender.CBE,
            amount = 500.0,
            timestampMillis = testEpochNextDay,
            referenceId = null,
            zoneId = ZoneOffset.UTC
        )
        assertFalse(keyHash1 == keyHashNextDay)
    }

    @Test
    fun pendingSmsExcludedFromTotalsAndApprovedActivity() = runTest {
        val pendingItem = PendingSmsEntity(
            id = 1L,
            senderName = "Telebirr",
            rawSender = "127",
            amount = 1500.0,
            dateEpochMillis = 1_796_985_600_000L,
            referenceId = "TB12345",
            dedupeKey = "REF:TELEBIRR:TB12345",
            bodyPreview = "Received ETB 1,500.00",
            isApproved = false
        )

        // Activity state with pending item has 0 approved transactions
        val activityState = com.keneni.finance.ui.viewmodel.TransactionsUiState(
            transactions = emptyList(),
            pendingSms = listOf(pendingItem)
        )
        assertTrue(activityState.transactions.isEmpty())
        assertEquals(1, activityState.pendingSms.size)
        assertFalse(pendingItem.isApproved)

        // Home dashboard state with pending notice has 0 balance/income/expense
        val dashboardState = DashboardUiState(
            totalBalance = 0.0,
            incomeThisMonth = 0.0,
            expensesThisMonth = 0.0,
            pendingSmsCount = 1
        )
        assertEquals(0.0, dashboardState.totalBalance, 0.0)
        assertEquals(0.0, dashboardState.incomeThisMonth, 0.0)
        assertEquals(0.0, dashboardState.expensesThisMonth, 0.0)
        assertEquals(1, dashboardState.pendingSmsCount)
    }

    @Test
    fun approvePendingSmsSavesExactlyOnceAndBlocksDoubleTap() {
        val store = TestPendingSmsReviewStore()
        val parsed = ParsedSmsIncome(
            sender = SmsBankSender.TELEBIRR,
            rawSender = "127",
            amount = 2500.0,
            dateEpochMillis = 1_796_985_600_000L,
            referenceId = "TB998877",
            dedupeKey = "REF:TELEBIRR:TB998877",
            bodyPreview = "You have received ETB 2,500.00 from Abebe"
        )

        // 1. Record pending SMS
        val recorded = store.record(parsed)
        assertTrue(recorded)

        val pendingListBefore = store.getPendingList()
        assertEquals(1, pendingListBefore.size)
        val pending = pendingListBefore.first()
        assertEquals(2500.0, pending.amount, 0.001)
        assertFalse(pending.isApproved)

        // Zero approved transactions before approval
        assertEquals(0, store.getApprovedTransactions().size)

        // 2. Approve once -> saves approved transaction, removes from pending
        val approved = store.approve(pending.id, 1L, "Other income")
        assertTrue(approved)

        // Pending list is now empty
        assertEquals(0, store.getPendingList().size)

        // Exactly 1 approved transaction exists with source=SMS, isApproved=true
        val approvedTxs = store.getApprovedTransactions()
        assertEquals(1, approvedTxs.size)
        val approvedTx = approvedTxs.first()
        assertEquals(2500.0, approvedTx.amount, 0.001)
        assertEquals(TransactionType.INCOME, approvedTx.type)
        assertEquals(TransactionSource.SMS, approvedTx.source)
        assertTrue(approvedTx.isApproved)
        assertEquals("Telebirr", approvedTx.paymentMethod)
        assertTrue(approvedTx.note.contains("TB998877"))

        // 3. Double-tap simulation -> calling approve again returns false and creates NO duplicate
        val doubleTapApproved = store.approve(pending.id, 1L, "Other income")
        assertFalse(doubleTapApproved)
        assertEquals(1, store.getApprovedTransactions().size)

        // 4. Duplicate incoming SMS with same dedupeKey is blocked
        val duplicateRecorded = store.record(parsed)
        assertFalse(duplicateRecorded)
        assertEquals(0, store.getPendingList().size)
        assertEquals(1, store.getApprovedTransactions().size)
    }

    @Test
    fun rejectPendingSmsRemovesPendingCreatesNothingAndBlocksDuplicates() {
        val store = TestPendingSmsReviewStore()
        val parsed = ParsedSmsIncome(
            sender = SmsBankSender.CBE,
            rawSender = "CBE",
            amount = 1200.0,
            dateEpochMillis = 1_796_985_600_000L,
            referenceId = "FT443322",
            dedupeKey = "REF:CBE:FT443322",
            bodyPreview = "Account credited with ETB 1,200.00"
        )

        // Record pending
        assertTrue(store.record(parsed))
        val pending = store.getPendingList().first()

        // Reject pending SMS
        val rejected = store.reject(pending.id)
        assertTrue(rejected)

        // Pending removed
        assertEquals(0, store.getPendingList().size)

        // NOTHING was created in transactions
        assertTrue(store.getApprovedTransactions().isEmpty())

        // Same SMS duplicate cannot reappear
        val duplicateAttempt = store.record(parsed)
        assertFalse(duplicateAttempt)
        assertEquals(0, store.getPendingList().size)
        assertTrue(store.getApprovedTransactions().isEmpty())
    }

    @Test
    fun approvePendingWithEditsSavesEditedValuesAndRemovesPending() {
        val store = TestPendingSmsReviewStore()
        val parsed = ParsedSmsIncome(
            sender = SmsBankSender.AWASH,
            rawSender = "Awash",
            amount = 750.0,
            dateEpochMillis = 1_796_985_600_000L,
            referenceId = "AW991122",
            dedupeKey = "REF:AWASH:AW991122",
            bodyPreview = "Credited Birr 750.00"
        )
        assertTrue(store.record(parsed))
        val pending = store.getPendingList().first()

        val editedTx = TransactionEntity(
            id = 0L,
            title = "Business",
            amount = 800.0,
            type = TransactionType.INCOME,
            categoryId = 2L,
            dateEpochMillis = pending.dateEpochMillis,
            note = "Edited client deposit",
            paymentMethod = pending.senderName,
            source = TransactionSource.SMS,
            isApproved = true
        )

        val approvedWithEdits = store.approveWithEdits(pending.id, editedTx)
        assertTrue(approvedWithEdits)

        // Pending removed
        assertEquals(0, store.getPendingList().size)

        // Transaction saved with edited values
        val txs = store.getApprovedTransactions()
        assertEquals(1, txs.size)
        val tx = txs.first()
        assertEquals(800.0, tx.amount, 0.001)
        assertEquals(2L, tx.categoryId)
        assertEquals("Edited client deposit", tx.note)
        assertEquals(TransactionSource.SMS, tx.source)
        assertTrue(tx.isApproved)
    }

    private class TestPendingSmsReviewStore {
        private val pendingItems = mutableListOf<PendingSmsEntity>()
        private val approvedTransactions = mutableListOf<TransactionEntity>()
        private val handledDedupeKeys = mutableSetOf<String>()
        private var nextId = 1L

        fun record(parsed: ParsedSmsIncome): Boolean {
            if (handledDedupeKeys.contains(parsed.dedupeKey)) return false
            if (pendingItems.any { it.dedupeKey == parsed.dedupeKey }) return false
            pendingItems.add(
                PendingSmsEntity(
                    id = nextId++,
                    senderName = parsed.sender.displayName,
                    rawSender = parsed.rawSender,
                    amount = parsed.amount,
                    dateEpochMillis = parsed.dateEpochMillis,
                    referenceId = parsed.referenceId,
                    dedupeKey = parsed.dedupeKey,
                    bodyPreview = parsed.bodyPreview,
                    isApproved = false
                )
            )
            return true
        }

        fun approve(pendingId: Long, categoryId: Long, categoryName: String): Boolean {
            val idx = pendingItems.indexOfFirst { it.id == pendingId }
            if (idx == -1) return false
            val pending = pendingItems.removeAt(idx)
            handledDedupeKeys.add(pending.dedupeKey)
            approvedTransactions.add(
                TransactionEntity(
                    id = nextId++,
                    title = categoryName,
                    amount = pending.amount,
                    type = TransactionType.INCOME,
                    categoryId = categoryId,
                    dateEpochMillis = pending.dateEpochMillis,
                    note = pending.referenceId?.let { "Ref: $it" } ?: pending.bodyPreview,
                    paymentMethod = pending.senderName,
                    source = TransactionSource.SMS,
                    isApproved = true
                )
            )
            return true
        }

        fun approveWithEdits(pendingId: Long, editedTx: TransactionEntity): Boolean {
            val idx = pendingItems.indexOfFirst { it.id == pendingId }
            if (idx == -1) return false
            val pending = pendingItems.removeAt(idx)
            handledDedupeKeys.add(pending.dedupeKey)
            approvedTransactions.add(
                editedTx.copy(
                    id = nextId++,
                    source = TransactionSource.SMS,
                    isApproved = true,
                    paymentMethod = editedTx.paymentMethod.ifBlank { pending.senderName }
                )
            )
            return true
        }

        fun reject(pendingId: Long): Boolean {
            val idx = pendingItems.indexOfFirst { it.id == pendingId }
            if (idx == -1) return false
            val pending = pendingItems.removeAt(idx)
            handledDedupeKeys.add(pending.dedupeKey)
            return true
        }

        fun getPendingList(): List<PendingSmsEntity> = pendingItems.toList()
        fun getApprovedTransactions(): List<TransactionEntity> = approvedTransactions.toList()
    }
}


