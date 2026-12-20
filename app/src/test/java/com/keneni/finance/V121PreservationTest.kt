package com.keneni.finance

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.ui.util.PreservationCalculator
import com.keneni.finance.ui.util.SavingsAndRunwayCalculator
import com.keneni.finance.ui.util.V121Localization
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V121PreservationTest {

    private lateinit var context: Context
    private lateinit var database: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database)
        runBlocking {
            repository.ensureDefaultCategories()
            repository.ensureMainSimProfile()
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun expenseTx(id: Long, amount: Double, daysAgo: Long, zone: ZoneId = ZoneId.systemDefault()): TransactionWithCategory {
        val dateMillis = LocalDate.of(2026, 5, 15).minusDays(daysAgo)
            .atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val cat = CategoryEntity(id = 1L, name = "Food", type = TransactionType.EXPENSE, iconKey = "food", colorHex = 0xFFE67E22L)
        return TransactionWithCategory(
            transaction = TransactionEntity(
                id = id,
                title = "Meal",
                amount = amount,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = dateMillis,
                source = TransactionSource.MANUAL,
                isApproved = true,
                simProfileId = SimProfileEntity.MAIN_SIM_ID
            ),
            category = cat
        )
    }

    @Test
    fun summaryMaths_freeToSpendShortfallAndAccountScoping() {
        val laundry = PreservedMoneyEntity(
            id = 1L,
            simProfileId = 1L,
            reason = "Laundry",
            amount = 300.0,
            accountKey = "TELEBIRR"
        )
        val rent = PreservedMoneyEntity(
            id = 2L,
            simProfileId = 1L,
            reason = "Rent",
            amount = 700.0,
            accountKey = null
        )
        val otherSim = PreservedMoneyEntity(
            id = 3L,
            simProfileId = 2L,
            reason = "Friend bill",
            amount = 500.0
        )
        val paidOld = PreservedMoneyEntity(
            id = 4L,
            simProfileId = 1L,
            reason = "Old bill",
            amount = 200.0,
            status = PreservedMoneyEntity.STATUS_PAID
        )

        val list = listOf(laundry, rent, otherSim, paidOld)

        // Total SIM 1: 1500 balance - (300 + 700) = 500 free
        val totalSummary = PreservationCalculator.summarize(
            totalBalance = 1500.0,
            hasValidBalance = true,
            allPreservations = list,
            simProfileId = 1L
        )
        assertEquals(1500.0, totalSummary.totalBalance, 0.001)
        assertEquals(1000.0, totalSummary.preservedTotal, 0.001)
        assertEquals(500.0, totalSummary.freeToSpend, 0.001)
        assertFalse(totalSummary.isShortfall)
        assertEquals(0.0, totalSummary.shortfallAmount, 0.001)

        // Account scope TELEBIRR only sees 300 preserved
        val telebirrOnly = PreservationCalculator.totalPreservedAmount(list, simProfileId = 1L, accountKey = "TELEBIRR")
        assertEquals(300.0, telebirrOnly, 0.001)

        // Shortfall: 600 balance < 1000 preserved -> shortfall 400, free 0
        val shortfall = PreservationCalculator.summarize(
            totalBalance = 600.0,
            hasValidBalance = true,
            allPreservations = list,
            simProfileId = 1L
        )
        assertTrue(shortfall.isShortfall)
        assertEquals(400.0, shortfall.shortfallAmount, 0.001)
        assertEquals(0.0, shortfall.freeToSpend, 0.001)
        // Total bank balance is NEVER altered by preserving
        assertEquals(600.0, shortfall.totalBalance, 0.001)
    }

    @Test
    fun spendWarning_triggersOnlyWhenDippingIntoPreservedOrShortfall() {
        val laundry = PreservedMoneyEntity(
            id = 1L,
            simProfileId = 1L,
            reason = "Laundry",
            amount = 400.0
        )
        // Balance 1000, preserved 400 -> free 600. Spending 500 leaves 100 free -> NO warning
        val ok = PreservationCalculator.evaluateSpendWarning(
            expenseAmount = 500.0,
            currentBalance = 1000.0,
            allPreservations = listOf(laundry),
            simProfileId = 1L
        )
        assertFalse(ok.shouldWarn)
        assertEquals(100.0, ok.remainingFreeAfterSpend, 0.001)

        // Spending 700 dips 100 into Laundry -> WARNING
        val warn = PreservationCalculator.evaluateSpendWarning(
            expenseAmount = 700.0,
            currentBalance = 1000.0,
            allPreservations = listOf(laundry),
            simProfileId = 1L
        )
        assertTrue(warn.shouldWarn)
        assertEquals("Laundry", warn.primaryReason)
        assertEquals(0.0, warn.remainingFreeAfterSpend, 0.001)
        assertEquals(100.0, warn.shortfallAmount, 0.001)
        assertEquals(400.0, warn.preservedTotal, 0.001)
    }

    @Test
    fun prediction_daysAndDate_andHonestInsufficientDataAndZeroSpend() {
        val refDate = LocalDate.of(2026, 5, 15)
        val zone = ZoneId.systemDefault()
        val payDate = refDate.plusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()
        val laundry = PreservedMoneyEntity(
            id = 1L,
            simProfileId = 1L,
            reason = "Laundry",
            amount = 300.0,
            payDateEpochMillis = payDate
        )

        // 5 days span, 100 ETB/day -> 500 total spent; free = 1000 -> ~10 days
        val txs = listOf(
            expenseTx(1L, 100.0, 4, zone),
            expenseTx(2L, 100.0, 3, zone),
            expenseTx(3L, 100.0, 2, zone),
            expenseTx(4L, 100.0, 1, zone),
            expenseTx(5L, 100.0, 0, zone)
        )
        val predSummary = PreservationCalculator.summarize(
            totalBalance = 1300.0,
            hasValidBalance = true,
            allPreservations = listOf(laundry),
            simProfileId = 1L,
            simApprovedTransactions = txs,
            referenceDate = refDate,
            zoneId = zone
        )
        assertTrue(predSummary.prediction.hasEnoughData)
        assertFalse(predSummary.prediction.isZeroSpend)
        assertEquals(100.0, predSummary.prediction.dailyAverageSpend, 0.01)
        assertEquals(10, predSummary.prediction.daysUntilEmpty)
        assertEquals(refDate.plusDays(10), predSummary.prediction.predictedEmptyDate)
        assertTrue(predSummary.prediction.plannedDeclinePoints.size >= 2)
        assertTrue(predSummary.prediction.actualTrendPoints.size >= 2)

        // No expenses -> honest insufficient data
        val noData = PreservationCalculator.summarize(
            totalBalance = 1300.0,
            hasValidBalance = true,
            allPreservations = listOf(laundry),
            simProfileId = 1L,
            simApprovedTransactions = emptyList(),
            referenceDate = refDate,
            zoneId = zone
        )
        assertFalse(noData.prediction.hasEnoughData)
        assertNull(noData.prediction.daysUntilEmpty)
        assertNull(noData.prediction.predictedEmptyDate)

        // Zero spend transaction -> honest zero-spend flag
        val zeroSpend = PreservationCalculator.summarize(
            totalBalance = 1300.0,
            hasValidBalance = true,
            allPreservations = listOf(laundry),
            simProfileId = 1L,
            simApprovedTransactions = listOf(expenseTx(10L, 0.0, 1, zone)),
            referenceDate = refDate,
            zoneId = zone
        )
        assertTrue(zeroSpend.prediction.isZeroSpend)
        assertNull(zeroSpend.prediction.predictedEmptyDate)
    }

    @Test
    fun dailyLimitAndRunway_subtractPreservedMoney() {
        val refDate = LocalDate.of(2026, 5, 15)
        val zone = ZoneId.systemDefault()
        val balances = listOf(
            DetectedAccountBalance(
                sender = SmsBankSender.TELEBIRR,
                balance = 2000.0,
                dateEpochMillis = refDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                snippet = "bal",
                simProfileId = 1L
            )
        )
        val txs = listOf(
            expenseTx(1L, 100.0, 2, zone),
            expenseTx(2L, 100.0, 1, zone),
            expenseTx(3L, 100.0, 0, zone)
        )

        val runwayWithout = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = txs,
            simBalances = balances,
            activeGoals = emptyList(),
            referenceDate = refDate,
            zoneId = zone,
            preservedAmount = 0.0
        )
        val runwayWith = SavingsAndRunwayCalculator.computeMoneyRunway(
            simTransactions = txs,
            simBalances = balances,
            activeGoals = emptyList(),
            referenceDate = refDate,
            zoneId = zone,
            preservedAmount = 800.0
        )
        assertEquals(2000.0, runwayWithout.spendableBalance, 0.001)
        assertEquals(1200.0, runwayWith.spendableBalance, 0.001)

        val limitWithout = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = txs,
            simBalances = balances,
            activeGoal = null,
            referenceDate = refDate,
            zoneId = zone,
            preservedAmount = 0.0
        )
        val limitWith = SavingsAndRunwayCalculator.computeDailySpendingLimit(
            simTransactions = txs,
            simBalances = balances,
            activeGoal = null,
            referenceDate = refDate,
            zoneId = zone,
            preservedAmount = 800.0
        )
        assertTrue(limitWith.dailyLimit <= limitWithout.dailyLimit)
    }

    @Test
    fun repository_markPaidWithAndWithoutExpense_andCancel_noDoubleCount() = runBlocking {
        // Seed TELEBIRR account balance 1000
        database.simAccountDao().upsertSimAccount(
            SimAccountEntity(
                simProfileId = 1L,
                senderName = "TELEBIRR",
                balance = 1000.0,
                dateEpochMillis = System.currentTimeMillis(),
                explicitBalance = 1000.0,
                explicitBalanceDateMillis = System.currentTimeMillis()
            )
        )

        // 1. Add Laundry 300 on TELEBIRR -> free = 700, balance still 1000
        val laundryId = repository.addPreservedMoney(
            reason = "Laundry",
            amount = 300.0,
            simProfileId = 1L,
            accountKey = "TELEBIRR"
        )
        val balAfterAdd = database.simAccountDao().getAccount(1L, "TELEBIRR")!!.balance
        assertEquals(1000.0, balAfterAdd, 0.001)

        // 2. Mark Paid WITH expense recorded -> balance drops once to 700, preservation PAID, free stays 700!
        val txId = repository.markPreservedMoneyPaid(id = laundryId, recordExpense = true)
        assertNotNull(txId)
        val balAfterPaid = database.simAccountDao().getAccount(1L, "TELEBIRR")!!.balance
        assertEquals(700.0, balAfterPaid, 0.001)
        val activeAfterPaid = repository.getActivePreservedMoneyForSimSnapshot(1L)
        assertTrue(activeAfterPaid.isEmpty())
        val laundryRecord = database.preservedMoneyDao().getById(laundryId)!!
        assertEquals(PreservedMoneyEntity.STATUS_PAID, laundryRecord.status)
        assertEquals(txId, laundryRecord.paidExpenseTxId)

        val txCountAfterFirst = database.transactionDao().getAllTransactionsForBackupSnapshot().size
        assertEquals(1, txCountAfterFirst)
        assertEquals("Laundry", database.transactionDao().getAllTransactionsForBackupSnapshot().first().title)

        // 3. Mark Paid WITHOUT expense -> balance unchanged, no new transaction
        val haircutId = repository.addPreservedMoney(reason = "Haircut", amount = 150.0, simProfileId = 1L, accountKey = "TELEBIRR")
        val noTxId = repository.markPreservedMoneyPaid(id = haircutId, recordExpense = false)
        assertNull(noTxId)
        assertEquals(700.0, database.simAccountDao().getAccount(1L, "TELEBIRR")!!.balance, 0.001)
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().size)

        // 4. Cancel preserve -> releases with no expense
        val cancelId = repository.addPreservedMoney(reason = "Books", amount = 200.0, simProfileId = 1L)
        repository.cancelPreservedMoney(cancelId)
        assertEquals(PreservedMoneyEntity.STATUS_CANCELLED, database.preservedMoneyDao().getById(cancelId)!!.status)
        assertEquals(1, database.transactionDao().getAllTransactionsForBackupSnapshot().size)
    }

    @Test
    fun payDateReminder_firesOnceAndIsIdempotent() = runBlocking {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 5, 15)
        val todayMillis = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val futureMillis = today.plusDays(3).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        val dueId = repository.addPreservedMoney(
            reason = "Laundry",
            amount = 300.0,
            payDateEpochMillis = todayMillis
        )
        val futureId = repository.addPreservedMoney(
            reason = "Rent",
            amount = 1500.0,
            payDateEpochMillis = futureMillis
        )

        val firstDue = repository.checkAndRecordDuePreservations(nowEpochMillis = todayMillis, zoneId = zone)
        assertEquals(listOf(dueId), firstDue.map { it.id })
        assertNotNull(database.preservedMoneyDao().getById(dueId)!!.reminderNotifiedAt)
        assertNull(database.preservedMoneyDao().getById(futureId)!!.reminderNotifiedAt)

        // Calling again on the same day must NOT re-notify
        val secondDue = repository.checkAndRecordDuePreservations(nowEpochMillis = todayMillis, zoneId = zone)
        assertTrue(secondDue.isEmpty())

        val notifications = repository.allNotifications.first()
        assertEquals(1, notifications.count { it.type == "PRESERVATION" })
    }

    @Test
    fun backupRestore_roundTripsPreservations_andAcceptsLegacyBackups() = runBlocking {
        repository.addPreservedMoney(
            reason = "Laundry",
            amount = 350.0,
            note = "Collect Saturday",
            accountKey = "TELEBIRR"
        )
        val settings = BackupSettingsSnapshot(smsDetectionEnabled = true, currencyCode = "ETB", isDarkTheme = true)
        val json = repository.generateJsonBackup(settings)
        assertTrue(json.contains("\"preservations\""))
        assertTrue(json.contains("Laundry"))

        val parsed = repository.validateJsonBackup(json).getOrThrow()
        assertEquals(1, parsed.preservations.size)
        assertEquals("Laundry", parsed.preservations.first().reason)
        assertEquals(350.0, parsed.preservations.first().amount, 0.001)

        // Wipe and restore
        repository.clearAllUserData()
        assertTrue(repository.getAllPreservedMoneySnapshot().isEmpty())
        repository.applyValidatedBackup(parsed).getOrThrow()
        val restored = repository.getAllPreservedMoneySnapshot()
        assertEquals(1, restored.size)
        assertEquals("Laundry", restored.first().reason)
        assertEquals("TELEBIRR", restored.first().accountKey)

        // Legacy backup WITHOUT "preservations" key must still restore cleanly
        val legacyJson = BackupExportCodec.encodeJsonBackup(
            categories = database.categoryDao().getAllCategoriesSnapshot(),
            transactions = emptyList(),
            settings = settings,
            preservations = emptyList()
        )
        assertFalse(legacyJson.contains("\"preservations\""))
        val legacyParsed = repository.validateJsonBackup(legacyJson).getOrThrow()
        assertTrue(legacyParsed.preservations.isEmpty())
    }

    @Test
    fun migration14To15_createsPreservedMoneyTableCleanly() {
        val dbFile = File.createTempFile("migration_14_15_", ".db")
        try {
            val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            raw.version = 14
            raw.execSQL("CREATE TABLE IF NOT EXISTS `dummy_keep` (`id` INTEGER PRIMARY KEY NOT NULL)")
            raw.execSQL("INSERT INTO `dummy_keep` (`id`) VALUES (42)")
            raw.close()

            val helper = FrameworkSQLiteOpenHelperFactory().create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbFile.absolutePath)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(15) {
                        override fun onCreate(db: SupportSQLiteDatabase) {}
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                            FinanceDatabase.MIGRATION_14_15.migrate(db)
                        }
                    })
                    .build()
            )
            val upgraded = helper.writableDatabase
            upgraded.query("SELECT id FROM dummy_keep").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(42, c.getInt(0))
            }
            upgraded.execSQL(
                "INSERT INTO preserved_money (simProfileId, reason, amount, note, status, createdAt, updatedAt) VALUES (1, 'Laundry', 250.0, '', 'ACTIVE', 1000, 1000)"
            )
            upgraded.query("SELECT reason, amount FROM preserved_money").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Laundry", c.getString(0))
                assertEquals(250.0, c.getDouble(1), 0.001)
            }
            helper.close()
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun localizationAndVersion_v121AreComplete() {
        val en = V121Localization.get("en")
        val am = V121Localization.get("am")
        val om = V121Localization.get("om")

        assertTrue(en.preservedMoneyTitle.isNotBlank())
        assertTrue(am.preservedMoneyTitle.isNotBlank())
        assertTrue(om.preservedMoneyTitle.isNotBlank())
        assertNotEquals(en.preservedMoneyTitle, am.preservedMoneyTitle)
        assertNotEquals(en.preservedMoneyTitle, om.preservedMoneyTitle)
        assertTrue(en.spendWarningMessage("Laundry", "0 ETB", "300 ETB").contains("Laundry"))
        assertTrue(en.predictionWithPreserved(5, "May 20", "Laundry", "300 ETB", "May 25").contains("Laundry"))

        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.1", BuildConfig.VERSION_NAME)
        assertEquals(22, BuildConfig.VERSION_CODE)
        assertEquals(22, FinanceApplication.CURRENT_APP_VERSION_CODE)
    }

    @Test
    fun reminderScheduler_schedulesCancelsAndReschedulesCleanly() {
        val zone = ZoneId.systemDefault()
        val nowDate = LocalDate.of(2026, 5, 15)
        val nowMillis = nowDate.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val futurePayMillis = nowDate.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli()
        val pastPayMillis = nowDate.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Future pay date computes 9:00 AM local trigger in future
        val expectedTrigger = nowDate.plusDays(3).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(
            expectedTrigger,
            com.keneni.finance.sms.PreservationReminderScheduler.computeTriggerMillis(futurePayMillis, nowMillis, zone)
        )
        // Null or past pay date returns null (handled immediately by due check instead)
        assertNull(com.keneni.finance.sms.PreservationReminderScheduler.computeTriggerMillis(null, nowMillis, zone))
        assertNull(com.keneni.finance.sms.PreservationReminderScheduler.computeTriggerMillis(pastPayMillis, nowMillis, zone))

        val activeFuture = PreservedMoneyEntity(id = 10L, reason = "Laundry", amount = 300.0, payDateEpochMillis = futurePayMillis)
        val paidFuture = activeFuture.copy(id = 11L, status = PreservedMoneyEntity.STATUS_PAID)
        val alreadyNotified = activeFuture.copy(id = 12L, reminderNotifiedAt = nowMillis)
        assertTrue(com.keneni.finance.sms.PreservationReminderScheduler.shouldScheduleAlarm(activeFuture, nowMillis, zone))
        assertFalse(com.keneni.finance.sms.PreservationReminderScheduler.shouldScheduleAlarm(paidFuture, nowMillis, zone))
        assertFalse(com.keneni.finance.sms.PreservationReminderScheduler.shouldScheduleAlarm(alreadyNotified, nowMillis, zone))

        // Verify scheduleReminder registers and cancelReminder removes an AlarmManager alarm
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarm = org.robolectric.Shadows.shadowOf(alarmManager)
        val scheduled = com.keneni.finance.sms.PreservationReminderScheduler.scheduleReminder(
            context = context,
            preservationId = 10L,
            reason = "Laundry",
            amount = 300.0,
            payDateEpochMillis = futurePayMillis,
            nowEpochMillis = nowMillis,
            zoneId = zone
        )
        assertTrue(scheduled)
        assertEquals(1, shadowAlarm.scheduledAlarms.size)

        com.keneni.finance.sms.PreservationReminderScheduler.cancelReminder(context, 10L)
        assertEquals(0, shadowAlarm.scheduledAlarms.size)

        // rescheduleAllActive only schedules eligible active future items
        val count = com.keneni.finance.sms.PreservationReminderScheduler.rescheduleAllActive(
            context = context,
            items = listOf(activeFuture, paidFuture, alreadyNotified),
            nowEpochMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(1, count)
        assertEquals(1, shadowAlarm.scheduledAlarms.size)
    }

    @Test
    fun updatePayDate_resetsReminderNotifiedAtSoNewDateNotifies() = runBlocking {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 5, 15)
        val todayMillis = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val newPayMillis = today.plusDays(4).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        val id = repository.addPreservedMoney(reason = "Laundry", amount = 300.0, payDateEpochMillis = todayMillis)
        repository.checkAndRecordDuePreservations(nowEpochMillis = todayMillis, zoneId = zone)
        val notified = database.preservedMoneyDao().getById(id)!!
        assertNotNull(notified.reminderNotifiedAt)

        // Edit pay date to a new date -> clears reminderNotifiedAt
        repository.updatePreservedMoney(notified.copy(payDateEpochMillis = newPayMillis))
        val updated = database.preservedMoneyDao().getById(id)!!
        assertNull(updated.reminderNotifiedAt)
        assertEquals(newPayMillis, updated.payDateEpochMillis)
    }
}

