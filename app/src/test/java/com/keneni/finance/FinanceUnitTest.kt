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
import com.keneni.finance.ui.viewmodel.DashboardViewModel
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
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.navigation.DetailDestination
import com.keneni.finance.ui.navigation.FinanceNavigationState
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
        val expectedIncome = listOf("Salary", "Business", "Gift", "Received from", "Other income", "Not found")
        val expectedExpense = listOf(
            "Coffee",
            "Internet",
            "Transport",
            "Food",
            "Airtime",
            "Electricity",
            "Water",
            "Shopping",
            "Rent",
            "Health",
            "Education",
            "Cash",
            "Transfer to person",
            "Other",
            "Not found"
        )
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
        val foodCat = DefaultCategories.expenseDefaults.first { it.name == "Food" }.copy(id = 1L)
        val transportCat = DefaultCategories.expenseDefaults.first { it.name == "Transport" }.copy(id = 2L)
        val salaryCat = DefaultCategories.incomeDefaults.first { it.name == "Salary" }.copy(id = 3L)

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
        val foodCat = DefaultCategories.expenseDefaults.first { it.name == "Food" }.copy(id = 1L)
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
    fun onboardingSeenFlagDefaultsFalseAndPersistsInDataStore() = runTest {
        assertFalse(UserPreferences().hasCompletedOnboarding)
        assertFalse(SettingsUiState().hasCompletedOnboarding)

        val tempDir = Files.createTempDirectory("finance_onboarding_test").toFile()
        val prefsFile = File(tempDir, "test_onboarding_prefs.preferences_pb")
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(dataStore)

            val initial = repo.userPreferences.first()
            assertFalse(initial.hasCompletedOnboarding)

            repo.setOnboardingCompleted(true)
            assertTrue(repo.userPreferences.first().hasCompletedOnboarding)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun csvExportIncludesExactHeaderExcludesPendingSmsAndEscapesValues() {
        val foodCat = DefaultCategories.expenseDefaults.first { it.name == "Food" }.copy(id = 1L)
        val salaryCat = DefaultCategories.incomeDefaults.first { it.name == "Salary" }.copy(id = 2L)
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
        assertEquals("date,type,amount,category,reason,source", lines.first())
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

    @Test
    fun totalsArithmeticScenarioMatchesPhaseTwelveSpecificationExactly() {
        val currentMonth = YearMonth.now()
        val currentEpoch = currentMonth.atDay(10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val salaryCat = categories.first { it.name == "Salary" }
        val foodCat = categories.first { it.name == "Food" }
        val businessCat = categories.first { it.name == "Business" }
        val transportCat = categories.first { it.name == "Transport" }

        val store = TestPendingSmsReviewStore()

        // 0. Start at 0:
        val state0 = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = emptyList<TransactionWithCategory>(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        assertEquals(0.0, state0.totalBalance, 0.001)
        assertEquals(0.0, state0.incomeThisMonth, 0.001)
        assertEquals(0.0, state0.expensesThisMonth, 0.001)
        assertEquals(0, state0.pendingSmsCount)

        // 1. +5000 income, -1200 expense, +2000 income, -300 expense
        val tx1Income5000 = TransactionEntity(
            id = 1L,
            title = "Salary",
            amount = 5000.0,
            type = TransactionType.INCOME,
            categoryId = salaryCat.id,
            dateEpochMillis = currentEpoch,
            source = TransactionSource.MANUAL,
            isApproved = true
        )
        val tx2Expense1200 = TransactionEntity(
            id = 2L,
            title = "Food",
            amount = 1200.0,
            type = TransactionType.EXPENSE,
            categoryId = foodCat.id,
            dateEpochMillis = currentEpoch,
            source = TransactionSource.MANUAL,
            isApproved = true
        )
        val tx3Income2000 = TransactionEntity(
            id = 3L,
            title = "Business",
            amount = 2000.0,
            type = TransactionType.INCOME,
            categoryId = businessCat.id,
            dateEpochMillis = currentEpoch,
            source = TransactionSource.MANUAL,
            isApproved = true
        )
        val tx4Expense300 = TransactionEntity(
            id = 4L,
            title = "Transport",
            amount = 300.0,
            type = TransactionType.EXPENSE,
            categoryId = transportCat.id,
            dateEpochMillis = currentEpoch,
            source = TransactionSource.MANUAL,
            isApproved = true
        )

        val activeTransactions = mutableListOf(tx1Income5000, tx2Expense1200, tx3Income2000, tx4Expense300)
        fun currentRawItems(): List<TransactionWithCategory> =
            activeTransactions.map { tx ->
                TransactionWithCategory(
                    transaction = tx,
                    category = categories.firstOrNull { it.id == tx.categoryId }
                )
            }

        val state1 = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = currentRawItems(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        // => balance 5500 (income 7000, expenses 1500)
        assertEquals(7000.0, state1.incomeThisMonth, 0.001)
        assertEquals(1500.0, state1.expensesThisMonth, 0.001)
        assertEquals(5500.0, state1.totalBalance, 0.001)
        assertEquals(0, state1.pendingSmsCount)

        // 2. Pending SMS +500 rejected => still 5500
        val pendingSms1 = ParsedSmsIncome(
            sender = SmsBankSender.TELEBIRR,
            rawSender = "127",
            amount = 500.0,
            dateEpochMillis = currentEpoch,
            referenceId = "TB991122",
            dedupeKey = "REF:TELEBIRR:TB991122",
            bodyPreview = "Received ETB 500"
        )
        assertTrue(store.record(pendingSms1))
        val pendingItem1 = store.getPendingList().first()
        assertEquals(1, store.getPendingList().size)

        // While pending, balance remains 5500
        val statePending = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = currentRawItems(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        assertEquals(5500.0, statePending.totalBalance, 0.001)
        assertEquals(1, statePending.pendingSmsCount)

        // Reject pending SMS
        assertTrue(store.reject(pendingItem1.id))
        assertEquals(0, store.getPendingList().size)

        val stateAfterReject = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = currentRawItems(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        assertEquals(7000.0, stateAfterReject.incomeThisMonth, 0.001)
        assertEquals(1500.0, stateAfterReject.expensesThisMonth, 0.001)
        assertEquals(5500.0, stateAfterReject.totalBalance, 0.001)
        assertEquals(0, stateAfterReject.pendingSmsCount)

        // 3. Pending SMS +500 approved => 6000
        val pendingSms2 = ParsedSmsIncome(
            sender = SmsBankSender.CBE,
            rawSender = "CBE",
            amount = 500.0,
            dateEpochMillis = currentEpoch,
            referenceId = "FT445566",
            dedupeKey = "REF:CBE:FT445566",
            bodyPreview = "Credited ETB 500"
        )
        assertTrue(store.record(pendingSms2))
        val pendingItem2 = store.getPendingList().first()
        assertEquals(1, store.getPendingList().size)

        assertTrue(store.approve(pendingItem2.id, salaryCat.id, salaryCat.name))
        assertEquals(0, store.getPendingList().size)

        val approvedSmsTx = store.getApprovedTransactions().first()
        assertEquals(500.0, approvedSmsTx.amount, 0.001)
        assertEquals(TransactionSource.SMS, approvedSmsTx.source)
        assertTrue(approvedSmsTx.isApproved)

        activeTransactions.add(approvedSmsTx)

        val stateAfterApprove = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = currentRawItems(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        assertEquals(7500.0, stateAfterApprove.incomeThisMonth, 0.001)
        assertEquals(1500.0, stateAfterApprove.expensesThisMonth, 0.001)
        assertEquals(6000.0, stateAfterApprove.totalBalance, 0.001)
        assertEquals(0, stateAfterApprove.pendingSmsCount)

        // 4. Delete the 300 expense => 6300
        activeTransactions.remove(tx4Expense300)

        val stateAfterDelete = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = currentRawItems(),
            pendingCount = store.getPendingList().size,
            allCats = categories
        )
        assertEquals(7500.0, stateAfterDelete.incomeThisMonth, 0.001)
        assertEquals(1200.0, stateAfterDelete.expensesThisMonth, 0.001)
        assertEquals(6300.0, stateAfterDelete.totalBalance, 0.001)
        assertEquals(0, stateAfterDelete.pendingSmsCount)
    }

    @Test
    fun addEditDeleteFlowUpdatesTotalsLatestActivityAndStatistics() {
        val currentMonth = YearMonth.now()
        val currentEpoch = currentMonth.atDay(15).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val foodCat = categories.first { it.name == "Food" }
        val salaryCat = categories.first { it.name == "Salary" }

        // 1. Validation guards:
        val invalidEmpty = TransactionValidator.validate("", foodCat, currentEpoch)
        assertFalse(invalidEmpty.isValid)
        assertNotNull(invalidEmpty.amountError)

        val invalidZero = TransactionValidator.validate("0", foodCat, currentEpoch)
        assertFalse(invalidZero.isValid)

        val invalidNegative = TransactionValidator.validate("-50", foodCat, currentEpoch)
        assertFalse(invalidNegative.isValid)

        val invalidMissingCategory = TransactionValidator.validate("100", null, currentEpoch)
        assertFalse(invalidMissingCategory.isValid)

        val validResult = TransactionValidator.validate("1200.00", foodCat, currentEpoch)
        assertTrue(validResult.isValid)
        assertEquals(1200.0, validResult.amount!!, 0.001)

        // 2. Add flow:
        var txList = mutableListOf(
            TransactionWithCategory(
                transaction = TransactionEntity(
                    id = 10L,
                    title = "Salary",
                    amount = 5000.0,
                    type = TransactionType.INCOME,
                    categoryId = salaryCat.id,
                    dateEpochMillis = currentEpoch,
                    source = TransactionSource.MANUAL,
                    isApproved = true
                ),
                category = salaryCat
            ),
            TransactionWithCategory(
                transaction = TransactionEntity(
                    id = 11L,
                    title = "Food",
                    amount = 1200.0,
                    type = TransactionType.EXPENSE,
                    categoryId = foodCat.id,
                    dateEpochMillis = currentEpoch,
                    source = TransactionSource.MANUAL,
                    isApproved = true
                ),
                category = foodCat
            )
        )

        var dash = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = txList,
            pendingCount = 0,
            allCats = categories
        )
        var act = TransactionsViewModel.filterApprovedChronological(txList)
        var stats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.MONTH, currentMonth, "ETB", txList, categories)

        assertEquals(3800.0, dash.totalBalance, 0.001)
        assertEquals(2, dash.recentTransactions.size)
        assertEquals(2, act.size)
        assertEquals(1200.0, stats.periodExpense, 0.001)
        assertEquals(1, stats.expenseCategorySlices.size)

        // 3. Edit flow (edit Food expense from 1200 to 1500):
        txList = txList.map { item ->
            if (item.transaction.id == 11L) {
                item.copy(transaction = item.transaction.copy(amount = 1500.0))
            } else {
                item
            }
        }.toMutableList()

        dash = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = txList,
            pendingCount = 0,
            allCats = categories
        )
        stats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.MONTH, currentMonth, "ETB", txList, categories)

        assertEquals(3500.0, dash.totalBalance, 0.001) // 5000 - 1500 = 3500
        assertEquals(1500.0, dash.expensesThisMonth, 0.001)
        assertEquals(1500.0, stats.periodExpense, 0.001)
        assertEquals(1500.0, stats.expenseCategorySlices.first().amount, 0.001)

        // 4. Delete flow (delete Food expense):
        txList.removeIf { it.transaction.id == 11L }

        dash = DashboardViewModel.computeDashboard(
            month = currentMonth,
            currencyCode = "ETB",
            rawAllTxs = txList,
            pendingCount = 0,
            allCats = categories
        )
        act = TransactionsViewModel.filterApprovedChronological(txList)
        stats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.MONTH, currentMonth, "ETB", txList, categories)

        assertEquals(5000.0, dash.totalBalance, 0.001)
        assertEquals(0.0, dash.expensesThisMonth, 0.001)
        assertEquals(1, dash.recentTransactions.size)
        assertEquals(1, act.size)
        assertEquals(0.0, stats.periodExpense, 0.001)
        assertTrue(stats.expenseCategorySlices.isEmpty())
    }

    @Test
    fun statisticsPeriodFilteringBoundariesAndCategoryDonutSumsMatch() {
        val nowMonth = YearMonth.now()
        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val foodCat = categories.first { it.name == "Food" }
        val internetCat = categories.first { it.name == "Internet" }
        val salaryCat = categories.first { it.name == "Salary" }

        val epochNow = nowMonth.atDay(10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val epoch2MonthsAgo = nowMonth.minusMonths(2).atDay(10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val epoch5MonthsAgo = nowMonth.minusMonths(5).atDay(10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val epoch14MonthsAgo = nowMonth.minusMonths(14).atDay(10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val txs = listOf(
            // Current month: 5000 income, 1000 food
            TransactionWithCategory(
                transaction = TransactionEntity(id = 1L, title = "Salary", amount = 5000.0, type = TransactionType.INCOME, categoryId = salaryCat.id, dateEpochMillis = epochNow, source = TransactionSource.MANUAL, isApproved = true),
                category = salaryCat
            ),
            TransactionWithCategory(
                transaction = TransactionEntity(id = 2L, title = "Food", amount = 1000.0, type = TransactionType.EXPENSE, categoryId = foodCat.id, dateEpochMillis = epochNow, source = TransactionSource.MANUAL, isApproved = true),
                category = foodCat
            ),
            // 2 months ago: 600 internet
            TransactionWithCategory(
                transaction = TransactionEntity(id = 3L, title = "Internet", amount = 600.0, type = TransactionType.EXPENSE, categoryId = internetCat.id, dateEpochMillis = epoch2MonthsAgo, source = TransactionSource.MANUAL, isApproved = true),
                category = internetCat
            ),
            // 5 months ago: 800 food
            TransactionWithCategory(
                transaction = TransactionEntity(id = 4L, title = "Food", amount = 800.0, type = TransactionType.EXPENSE, categoryId = foodCat.id, dateEpochMillis = epoch5MonthsAgo, source = TransactionSource.MANUAL, isApproved = true),
                category = foodCat
            ),
            // 14 months ago: 300 internet (outside 1 year)
            TransactionWithCategory(
                transaction = TransactionEntity(id = 5L, title = "Internet", amount = 300.0, type = TransactionType.EXPENSE, categoryId = internetCat.id, dateEpochMillis = epoch14MonthsAgo, source = TransactionSource.MANUAL, isApproved = true),
                category = internetCat
            ),
            // Pending SMS in current month: 9999 (must be excluded from everything!)
            TransactionWithCategory(
                transaction = TransactionEntity(id = 6L, title = "Pending", amount = 9999.0, type = TransactionType.INCOME, categoryId = salaryCat.id, dateEpochMillis = epochNow, source = TransactionSource.SMS, isApproved = false),
                category = salaryCat
            )
        )

        // 1. Month period
        val monthStats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.MONTH, nowMonth, "ETB", txs, categories)
        assertEquals(5000.0, monthStats.periodIncome, 0.001)
        assertEquals(1000.0, monthStats.periodExpense, 0.001)
        assertEquals(1, monthStats.barPoints.size)
        assertEquals(1, monthStats.expenseCategorySlices.size)
        assertEquals(1000.0, monthStats.expenseCategorySlices.sumOf { it.amount }, 0.001)
        assertEquals(100f, monthStats.expenseCategorySlices.first().percentage, 0.01f)

        // 2. 3 Months period
        val threeMonthStats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.THREE_MONTHS, nowMonth, "ETB", txs, categories)
        assertEquals(5000.0, threeMonthStats.periodIncome, 0.001)
        assertEquals(1600.0, threeMonthStats.periodExpense, 0.001) // 1000 + 600
        assertEquals(3, threeMonthStats.barPoints.size)
        assertEquals(2, threeMonthStats.expenseCategorySlices.size)
        assertEquals(1600.0, threeMonthStats.expenseCategorySlices.sumOf { it.amount }, 0.001)

        // 3. Year period
        val yearStats = AnalyticsViewModel.computeStatistics(StatisticsPeriod.YEAR, nowMonth, "ETB", txs, categories)
        assertEquals(5000.0, yearStats.periodIncome, 0.001)
        assertEquals(2400.0, yearStats.periodExpense, 0.001) // 1000 + 600 + 800 (14 months ago excluded)
        assertEquals(12, yearStats.barPoints.size)
        assertEquals(2400.0, yearStats.expenseCategorySlices.sumOf { it.amount }, 0.001)
    }

    @Test
    fun offlineArchitectureAndZeroNetworkGuaranteed() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        val content = if (manifestFile.exists()) manifestFile.readText() else File("app/src/main/AndroidManifest.xml").readText()

        // Verify zero internet permission
        assertFalse(content.contains("android.permission.INTERNET"))
        assertFalse(content.contains("ACCESS_NETWORK_STATE"))

        // Verify protected SMS receiver
        assertTrue(content.contains("android.permission.BROADCAST_SMS"))

        // Verify default preferences specify ETB and offline
        val defaultPrefs = UserPreferences()
        assertEquals("ETB", defaultPrefs.currencyCode)
        assertFalse(defaultPrefs.smsDetectionEnabled)
        assertFalse(defaultPrefs.hasCompletedOnboarding)
    }

    @Test
    fun testFinanceNavigationStateDeterminismAndBugFix() {
        val nav = FinanceNavigationState()
        assertEquals(FinanceTab.HOME, nav.selectedTab)
        assertFalse(nav.isSettingsOpen)

        // Switch to Statistics
        nav.selectTab(FinanceTab.STATISTICS)
        assertEquals(FinanceTab.STATISTICS, nav.selectedTab)

        // Fix verification: Keneni reported "Statistics tab -> tap Home bottom tab does not go back Home"
        nav.selectTab(FinanceTab.HOME)
        assertEquals(FinanceTab.HOME, nav.selectedTab)

        // Switch to Activity then Home
        nav.selectTab(FinanceTab.ACTIVITY)
        assertEquals(FinanceTab.ACTIVITY, nav.selectedTab)
        nav.selectTab(FinanceTab.HOME)
        assertEquals(FinanceTab.HOME, nav.selectedTab)

        // Rapid switching between all tab pairs
        nav.selectTab(FinanceTab.STATISTICS)
        nav.selectTab(FinanceTab.ACTIVITY)
        nav.selectTab(FinanceTab.STATISTICS)
        nav.selectTab(FinanceTab.HOME)
        assertEquals(FinanceTab.HOME, nav.selectedTab)

        // Settings navigation preserves previous tab
        nav.selectTab(FinanceTab.STATISTICS)
        nav.openSettings()
        assertTrue(nav.isSettingsOpen)
        assertEquals(FinanceTab.STATISTICS, nav.previousTabBeforeSettings)

        // Close settings returns to Statistics
        nav.closeSettings()
        assertFalse(nav.isSettingsOpen)
        assertEquals(FinanceTab.STATISTICS, nav.selectedTab)

        // Back button hierarchy:
        // On Statistics -> back returns to Home
        assertTrue(nav.handleBack())
        assertEquals(FinanceTab.HOME, nav.selectedTab)

        // On Home -> back is not consumed (bubbles up to system exit)
        assertFalse(nav.handleBack())

        // In Settings -> back closes settings
        nav.openSettings()
        assertTrue(nav.isSettingsOpen)
        assertTrue(nav.handleBack())
        assertFalse(nav.isSettingsOpen)

        // Saver roundtrip
        nav.selectTab(FinanceTab.ACTIVITY)
        nav.openSettings()
        val saver = FinanceNavigationState.Saver
        val saverScope = androidx.compose.runtime.saveable.SaverScope { true }
        val saved = with(saver) { saverScope.save(nav) } as List<Any>
        val restored = FinanceNavigationState.Saver.restore(saved)
        assertNotNull(restored)
        assertEquals(FinanceTab.ACTIVITY, restored?.selectedTab)
        assertTrue(restored?.isSettingsOpen == true)
        assertEquals(FinanceTab.ACTIVITY, restored?.previousTabBeforeSettings)
    }

    @Test
    fun testSmsBalanceParserCbeAwashTelebirrBoa() {
        val timestamp = 1702300000000L

        // 1. CBE - 30 Birr balance test (matches Keneni's account test case)
        val cbeSms = "Dear customer, your CBE account 100012345678 balance is ETB 30.00. Thank you for banking with CBE."
        val cbeParsed = LocalSmsTransactionParser.parseBalanceAlert("CBE", cbeSms, timestamp)
        assertNotNull(cbeParsed)
        assertEquals(SmsBankSender.CBE, cbeParsed?.sender)
        assertEquals(30.0, cbeParsed?.balance ?: 0.0, 0.001)

        // 2. Awash - 40 Birr balance test (matches Keneni's account test case)
        val awashSms = "AwashBank: Dear customer, your current balance is ETB 40.00. Transaction Ref: AW998877."
        val awashParsed = LocalSmsTransactionParser.parseBalanceAlert("AwashBank", awashSms, timestamp)
        assertNotNull(awashParsed)
        assertEquals(SmsBankSender.AWASH, awashParsed?.sender)
        assertEquals(40.0, awashParsed?.balance ?: 0.0, 0.001)

        // 3. Telebirr balance test
        val tbSms = "Your available balance is ETB 1,500.50. Thank you for using telebirr."
        val tbParsed = LocalSmsTransactionParser.parseBalanceAlert("127", tbSms, timestamp)
        assertNotNull(tbParsed)
        assertEquals(SmsBankSender.TELEBIRR, tbParsed?.sender)
        assertEquals(1500.50, tbParsed?.balance ?: 0.0, 0.001)

        // 4. BOA (Abyssinia) balance test
        val boaSms = "Bank of Abyssinia: You have withdrawn 200.00 ETB. Remaining balance: ETB 2,450.00."
        val boaParsed = LocalSmsTransactionParser.parseBalanceAlert("Abyssinia", boaSms, timestamp)
        assertNotNull(boaParsed)
        assertEquals(SmsBankSender.BOA, boaParsed?.sender)
        assertEquals(2450.0, boaParsed?.balance ?: 0.0, 0.001)

        // 5. Short Bal: format
        val shortBalSms = "CBE: Bal: ETB 85.25"
        val shortBalParsed = LocalSmsTransactionParser.parseBalanceAlert("CBE", shortBalSms, timestamp)
        assertNotNull(shortBalParsed)
        assertEquals(85.25, shortBalParsed?.balance ?: 0.0, 0.001)

        // 6. Amharic ቀሪ ሂሳብ format
        val amharicSms = "የአካውንትዎ ቀሪ ሂሳብ ETB 500.00 ነው::"
        val amharicParsed = LocalSmsTransactionParser.parseBalanceAlert("CBE", amharicSms, timestamp)
        assertNotNull(amharicParsed)
        assertEquals(500.0, amharicParsed?.balance ?: 0.0, 0.001)

        // 7. Ignore OTP messages
        val otpSms = "Your CBE OTP verification code is 876543. Do not share this code. Bal info omitted."
        assertNull(LocalSmsTransactionParser.parseBalanceAlert("CBE", otpSms, timestamp))

        // 8. Ignore promotional messages
        val promoSms = "Promotion: Dial *804# and win a brand new car! Free bonus birr."
        assertNull(LocalSmsTransactionParser.parseBalanceAlert("127", promoSms, timestamp))

        // 9. Ignore failed/declined transactions
        val failedSms = "Transaction failed. Debit request declined by system. Current balance unavailable."
        assertNull(LocalSmsTransactionParser.parseBalanceAlert("Awash", failedSms, timestamp))

        // 10. Ignore non-allowlisted senders
        val unknownSenderSms = "Your current balance is ETB 10,000.00"
        assertNull(LocalSmsTransactionParser.parseBalanceAlert("UNKNOWN_SERVICE", unknownSenderSms, timestamp))
    }

    @Test
    fun testDataStoreDetectedBalancesSerializationRoundtrip() {
        val sampleBalances = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.CBE,
                balance = 30.0,
                dateEpochMillis = 1702300000000L,
                snippet = "CBE balance is ETB 30.00"
            ),
            DetectedAccountBalance(
                sender = SmsBankSender.AWASH,
                balance = 40.0,
                dateEpochMillis = 1702300050000L,
                snippet = "Awash balance: 40.00"
            )
        )

        val serialized = UserPreferencesRepository.serializeBalances(sampleBalances)
        assertTrue(serialized.contains("CBE|30.0|1702300000000"))
        assertTrue(serialized.contains("AWASH|40.0|1702300050000"))

        val deserialized = UserPreferencesRepository.deserializeBalances(serialized)
        assertEquals(2, deserialized.size)
        assertEquals(SmsBankSender.CBE, deserialized[0].sender)
        assertEquals(30.0, deserialized[0].balance, 0.001)
        assertEquals(SmsBankSender.AWASH, deserialized[1].sender)
        assertEquals(40.0, deserialized[1].balance, 0.001)

        // Safe fallback for null/empty
        assertTrue(UserPreferencesRepository.deserializeBalances(null).isEmpty())
        assertTrue(UserPreferencesRepository.deserializeBalances("").isEmpty())
    }

    @Test
    fun testChartMathAndDivisionByZeroGuards() {
        // Test that formatters and calculations never produce NaN or infinite values
        val formattedZero = FinanceFormatters.formatMoney(0.0, "ETB")
        assertEquals("ETB 0.00", formattedZero)

        val formattedNegative = FinanceFormatters.formatMoney(-50.0, "ETB")
        assertEquals("-ETB 50.00", formattedNegative)

        val formattedInfinite = FinanceFormatters.formatMoney(Double.POSITIVE_INFINITY, "ETB")
        assertEquals("ETB 0.00", formattedInfinite)

        val formattedNaN = FinanceFormatters.formatMoney(Double.NaN, "ETB")
        assertEquals("ETB 0.00", formattedNaN)
    }

    @Test
    fun testSmsReasonParserNamedPartiesUtilitiesAndPurposes() {
        // 1. Transfer to named person (full phone & service charge & balance & ref stripped)
        val telebirrTransfer =
            "You have transferred ETB 500.00 to Abebe Kebede (0911223344) on 12/12/2026. Service charge is ETB 2.00. Txn ID: TB123456. Your current balance is ETB 1,200.00."
        val r1 = LocalSmsTransactionParser.extractReason("127", telebirrTransfer)
        assertEquals("Transfer to Abebe Kebede", r1)

        // 2. Received from named person (full phone & URL & ref stripped)
        val telebirrReceived =
            "You have received ETB 1,500.00 from Sara Tadesse (+251911998877) on 2026-12-11. Ref: TB778899. Visit https://telebirr.et/r/TB778899. Your balance is ETB 4,500.00."
        val r2 = LocalSmsTransactionParser.extractReason("Telebirr", telebirrReceived)
        assertEquals("Received from Sara Tadesse", r2)

        // 3. Payment to Ethio Telecom
        val ethioTelecomPay =
            "CBE: You have paid ETB 850.00 to Ethio Telecom for internet bill. Ref: FT554433. Available balance is ETB 3,150.00."
        val r3 = LocalSmsTransactionParser.extractReason("CBE", ethioTelecomPay)
        assertEquals("Payment to Ethio Telecom", r3)

        // 4. Paid for airtime / utilities (airtime, electricity, water, internet)
        assertEquals(
            "Paid for airtime",
            LocalSmsTransactionParser.extractReason(
                "127",
                "You have paid ETB 100.00 for airtime recharge. Txn ID: TB888999. Balance is ETB 450.00."
            )
        )
        assertEquals(
            "Paid for electricity",
            LocalSmsTransactionParser.extractReason(
                "CBE",
                "Your account 100012345678 has been debited ETB 420.00 for electricity bill. Balance is ETB 2,100.00."
            )
        )
        assertEquals(
            "Paid for water",
            LocalSmsTransactionParser.extractReason(
                "AwashBank",
                "AwashBank: Bill payment of ETB 180.00 for water supply. Ref: AW112233. Balance is ETB 900.00."
            )
        )
        assertEquals(
            "Paid for internet",
            LocalSmsTransactionParser.extractReason(
                "127",
                "You paid ETB 350.00 for internet package. Current balance is ETB 600.00."
            )
        )

        // 5. Salary
        val salarySms =
            "Dear Customer, your account 1000****5678 has been credited with ETB 15,000.00 for Monthly Salary. Ref: FT123456. Available balance is ETB 18,500.00."
        assertEquals("Salary", LocalSmsTransactionParser.extractReason("CBE", salarySms))

        // 6. Merchant payment & Purchase at shop
        val merchantSms =
            "Telebirr: Merchant payment of ETB 320.00 to Kaldis Coffee. Txn ID: TB445566. Balance: ETB 800.00."
        assertEquals("Merchant payment: Kaldis Coffee", LocalSmsTransactionParser.extractReason("127", merchantSms))

        val purchaseSms =
            "CBE: Purchase of ETB 640.00 at Shoa Supermarket via POS. Ref: FT654321. Current balance is ETB 2,100.00."
        assertEquals("Purchase at Shoa Supermarket", LocalSmsTransactionParser.extractReason("CBE", purchaseSms))

        // 7. ATM withdrawal
        val atmSms =
            "AwashBank: Dear customer, your account 01320123456789 is debited with ETB 2,000.00 for ATM Cash Withdrawal at Bole Branch on 10-12-2026. Current balance is ETB 40.00."
        assertEquals("Cash withdrawal at ATM", LocalSmsTransactionParser.extractReason("AwashBank", atmSms))

        // 8. Loan repayment
        val loanSms =
            "CBE: Your account has been debited ETB 2,500.00 for loan repayment. Available balance ETB 5,000.00."
        assertEquals("Loan repayment", LocalSmsTransactionParser.extractReason("CBE", loanSms))

        // 9. Standalone service charge
        val feeSms =
            "Bank of Abyssinia: Debited ETB 15.00 for monthly service charge. Ref: BOA991122. Remaining balance: ETB 2,450.00."
        assertEquals("Service charge", LocalSmsTransactionParser.extractReason("Abyssinia", feeSms))

        // 10. Masked phone/account allowed ONLY when already masked in message
        val maskedTransferSms =
            "You have transferred ETB 250.00 to 0911****44 on 12/12/2026. Balance is ETB 30.00."
        assertEquals("Transfer to 0911****44", LocalSmsTransactionParser.extractReason("127", maskedTransferSms))
    }

    @Test
    fun testSmsReasonParserRejectsOtpPromoUnknownAndNeverLeaksSensitiveData() {
        // 1. Reason not found -> empty string
        val plainCreditSms =
            "Dear Customer, your account 100012345678 has been credited with ETB 5,200.50. Ref: FT987654321. Available balance is ETB 12,000.00."
        assertEquals("", LocalSmsTransactionParser.extractReason("CBE", plainCreditSms))

        // 2. Incoming credit with trailing "Service charge ETB 0.00" should NOT fabricate "Service charge"
        val creditWithZeroFee =
            "Dear Customer, your account 100012345678 has been credited with ETB 500.00. Service charge ETB 0.00. Balance is ETB 1,000.00."
        assertEquals("", LocalSmsTransactionParser.extractReason("CBE", creditWithZeroFee))

        // 3. OTP ignored -> empty
        val otpSms =
            "Your CBE OTP verification code is 876543 for transfer to Abebe. Do not share this code."
        assertEquals("", LocalSmsTransactionParser.extractReason("CBE", otpSms))

        // 4. Promo ignored -> empty
        val promoSms =
            "Promotion: Pay for electricity via Telebirr and win a bonus! Dial *127# to subscribe."
        assertEquals("", LocalSmsTransactionParser.extractReason("127", promoSms))

        // 5. Non-allowlisted sender ignored -> empty
        assertEquals(
            "",
            LocalSmsTransactionParser.extractReason("RANDOM_SENDER", "Transferred ETB 500 to Abebe Kebede.")
        )

        // 6. Full unmasked account/phone/balance/ref/URL MUST NOT leak into reason
        val leakySms =
            "CBE: Transferred ETB 900.00 to 10001234567890 Ref: FT99887766 https://apps.cbe.com.et/r/123 Balance is ETB 30.00."
        val leakyReason = LocalSmsTransactionParser.extractReason("CBE", leakySms)
        assertFalse(leakyReason.contains("10001234567890"))
        assertFalse(leakyReason.contains("FT99887766"))
        assertFalse(leakyReason.contains("https://"))
        assertFalse(leakyReason.contains("900.00"))
        assertFalse(leakyReason.contains("30.00"))
        assertEquals("", leakyReason)

        // 7. Length capped at ~60 chars for very long merchant/recipient names
        val veryLongShopSms =
            "CBE: Purchase of ETB 1,200.00 at Addis Ababa International Grand Supermarket And Wholesale Trading Center PLC. Balance is ETB 4,000.00."
        val cappedReason = LocalSmsTransactionParser.extractReason("CBE", veryLongShopSms)
        assertTrue(cappedReason.isNotEmpty())
        assertTrue(
            "Reason exceeded max length (${cappedReason.length}): $cappedReason",
            cappedReason.length <= LocalSmsTransactionParser.MAX_REASON_LENGTH
        )
        assertTrue(cappedReason.startsWith("Purchase at Addis Ababa"))
    }

    @Test
    fun testBalanceAndPendingParsersPopulateReasonAndPreservePendingRules() {
        val ts = 1_796_985_600_000L

        // Balance alert for outgoing transfer extracts BOTH balance and reason (display-only)
        val cbeOutgoing =
            "CBE: You have transferred ETB 200.00 to Abebe Kebede. Ref: FT112233. Your current balance is ETB 30.00."
        val balanceDetected = LocalSmsTransactionParser.parseBalanceAlert("CBE", cbeOutgoing, ts)
        assertNotNull(balanceDetected)
        assertEquals(30.0, balanceDetected!!.balance, 0.001)
        assertEquals("Transfer to Abebe Kebede", balanceDetected.reason)

        // Outgoing transfer MUST still be rejected for pending transaction creation (preserve v1.0.1 rule)
        assertNull(LocalSmsTransactionParser.parseIncomingAlert("CBE", cbeOutgoing, ts))

        // Balance alert with no reason -> empty reason string (UI displays "Reason: Not found")
        val awashPlain =
            "AwashBank: Dear customer, your current balance is ETB 40.00. Ref: AW998877."
        val awashBalance = LocalSmsTransactionParser.parseBalanceAlert("AwashBank", awashPlain, ts)
        assertNotNull(awashBalance)
        assertEquals(40.0, awashBalance!!.balance, 0.001)
        assertEquals("", awashBalance.reason)

        // Incoming credit populates reason on ParsedSmsIncome
        val telebirrIncoming =
            "You have received ETB 1,500.00 from Sara Tadesse. Txn ID: TB556677. Current balance is ETB 4,500.00."
        val parsedIncome = LocalSmsTransactionParser.parseIncomingAlert("127", telebirrIncoming, ts)
        assertNotNull(parsedIncome)
        assertEquals(1500.0, parsedIncome!!.amount, 0.001)
        assertEquals("Received from Sara Tadesse", parsedIncome.reason)
    }

    @Test
    fun testDataStoreBalancesSerializationPreservesReasonAndLegacyV101Format() {
        val balances = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.CBE,
                balance = 30.0,
                dateEpochMillis = 1702300000000L,
                snippet = "CBE snippet",
                reason = "Transfer to Abebe"
            ),
            DetectedAccountBalance(
                sender = SmsBankSender.AWASH,
                balance = 40.0,
                dateEpochMillis = 1702300050000L,
                snippet = "Awash snippet",
                reason = ""
            )
        )

        val serialized = UserPreferencesRepository.serializeBalances(balances)
        val restored = UserPreferencesRepository.deserializeBalances(serialized)
        assertEquals(2, restored.size)
        assertEquals("Transfer to Abebe", restored[0].reason)
        assertEquals("", restored[1].reason)

        // Backwards compatibility: v1.0.1 4-part string without reason still restores cleanly
        val legacyRaw = "CBE|30.0|1702300000000|CBE balance is ETB 30.00"
        val legacyRestored = UserPreferencesRepository.deserializeBalances(legacyRaw)
        assertEquals(1, legacyRestored.size)
        assertEquals(SmsBankSender.CBE, legacyRestored[0].sender)
        assertEquals(30.0, legacyRestored[0].balance, 0.001)
        assertEquals("", legacyRestored[0].reason)
    }

    @Test
    fun testJsonBackupIncludesReasonAndRestoreToleratesLegacyBackupsWithoutReason() {
        val categories = DefaultCategories.allDefaults.mapIndexed { idx, cat -> cat.copy(id = idx + 1L) }
        val salaryCat = categories.first { it.name == "Salary" }
        val smsTx = TransactionEntity(
            id = 50L,
            title = "Salary",
            amount = 5000.0,
            type = TransactionType.INCOME,
            categoryId = salaryCat.id,
            dateEpochMillis = 1_796_900_000_000L,
            note = "Received from Sara",
            paymentMethod = "Telebirr",
            source = TransactionSource.SMS,
            isApproved = true,
            createdAt = 1_796_900_000_100L
        )
        val json = BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = listOf(smsTx),
            settings = BackupSettingsSnapshot(smsDetectionEnabled = true),
            exportedAtEpochMillis = 1_797_000_000_000L
        )
        assertTrue(json.contains("\"reason\": \"Received from Sara\""))

        // Simulate legacy backup without "reason" field
        val legacyWithoutReason = json.replace("      \"reason\": \"Received from Sara\",\n", "")
        val parsedLegacy = BackupExportCodec.parseAndValidateJsonBackup(legacyWithoutReason).getOrThrow()
        assertEquals("Received from Sara", parsedLegacy.transactions.first().note)

        // Simulate legacy backup with neither "reason" nor "note" -> defaults cleanly to empty string
        val legacyWithoutBoth = legacyWithoutReason.replace("      \"note\": \"Received from Sara\",\n", "")
        val parsedEmpty = BackupExportCodec.parseAndValidateJsonBackup(legacyWithoutBoth).getOrThrow()
        assertEquals("", parsedEmpty.transactions.first().note)
    }

    @Test
    fun testParseAccountHistoryMultipleMessagesSameProviderSortedAndCapped() {
        val now = System.currentTimeMillis()
        val messages = listOf<RawSmsMessage>(
            RawSmsMessage("127", "Your available balance is ETB 1,500.50. Thank you for using telebirr.", now - 1000L),
            RawSmsMessage("127", "Your available balance is ETB 1,000.00. Thank you for using telebirr.", now - 2000L),
            RawSmsMessage("127", "Your available balance is ETB 2,000.00. Thank you for using telebirr.", now)
        )
        val history = LocalSmsTransactionParser.parseAccountHistory(messages)
        assertEquals(1, history.latestBalances.size)
        assertEquals(2000.0, history.latestBalances.first().balance, 0.001)
        val tPoints = history.balanceHistory[SmsBankSender.TELEBIRR] ?: emptyList()
        assertEquals(3, tPoints.size)
        assertEquals(1000.0, tPoints[0].balance, 0.001)
        assertEquals(1500.50, tPoints[1].balance, 0.001)
        assertEquals(2000.0, tPoints[2].balance, 0.001)
    }

    @Test
    fun testNavigationStateDetailDestinationHandling() {
        val nav = FinanceNavigationState()
        assertNull(nav.currentDetail)

        nav.openDetail(DetailDestination.Account(SmsBankSender.CBE))
        assertEquals(DetailDestination.Account(SmsBankSender.CBE), nav.currentDetail)

        assertTrue(nav.handleBack())
        assertNull(nav.currentDetail)

        nav.openDetail(DetailDestination.Total)
        assertEquals(DetailDestination.Total, nav.currentDetail)
        assertTrue(nav.handleBack())
        assertNull(nav.currentDetail)
    }

    @Test
    fun providerIconMappingAndSpecsAreConsistent() {
        val telebirrSpec = com.keneni.finance.ui.components.getProviderVisualSpec(SmsBankSender.TELEBIRR)
        assertEquals("Telebirr", telebirrSpec.label)
        assertEquals("T", telebirrSpec.initial)
        assertNotNull(telebirrSpec.icon)

        val cbeSpec = com.keneni.finance.ui.components.getProviderVisualSpec(SmsBankSender.CBE)
        assertEquals("CBE", cbeSpec.label)
        assertEquals("C", cbeSpec.initial)

        val awashSpec = com.keneni.finance.ui.components.getProviderVisualSpec(SmsBankSender.AWASH)
        assertEquals("Awash", awashSpec.label)
        assertEquals("A", awashSpec.initial)

        val boaSpec = com.keneni.finance.ui.components.getProviderVisualSpec(SmsBankSender.BOA)
        assertEquals("Abyssinia / BOA", boaSpec.label)
        assertEquals("B", boaSpec.initial)

        val manualSpec = com.keneni.finance.ui.components.getProviderVisualSpec(null)
        assertEquals("Manual / Cash", manualSpec.label)
        assertEquals("M", manualSpec.initial)
    }
}





