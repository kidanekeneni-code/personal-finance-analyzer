package com.keneni.finance

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.data.repository.FinanceRepository.CategoryMutationResult
import com.keneni.finance.ui.util.CategoryValidationError
import com.keneni.finance.ui.util.CategoryValidator
import com.keneni.finance.ui.util.HomeTransactionsMode
import com.keneni.finance.ui.util.LocalizationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.YearMonth

/**
 * Verifies v1.1.1 Editable Categories Manager, Room pinning/migration, backup round-trip,
 * merge & safe delete-move semantics, validation rules, and clean Home tab localizations.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V111CategoriesAndHomeControlsTest {

    private lateinit var database: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FinanceRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun renameCategory_movesAllTransactionsWithZeroOrphansAndSurvivesStartupReseed() = runBlocking {
        repository.ensureDefaultCategories()
        val categories = repository.allCategories.first()
        val coffeeCat = categories.first { it.type == TransactionType.EXPENSE && it.name == "Coffee" }

        val now = 1_765_500_000_000L
        repository.saveTransaction(
            TransactionEntity(
                title = "Coffee",
                amount = 65.0,
                type = TransactionType.EXPENSE,
                categoryId = coffeeCat.id,
                dateEpochMillis = now,
                note = "Coffee",
                paymentMethod = "Telebirr",
                source = TransactionSource.SMS,
                isApproved = true
            )
        )
        repository.saveTransaction(
            TransactionEntity(
                title = "Coffee",
                amount = 135.0,
                type = TransactionType.EXPENSE,
                categoryId = coffeeCat.id,
                dateEpochMillis = now + 3_600_000L,
                note = "Coffee morning",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true
            )
        )

        val result = repository.updateCategoryAndTransactions(
            categoryId = coffeeCat.id,
            newName = "Buna",
            iconKey = "coffee",
            colorHex = coffeeCat.colorHex
        )
        assertTrue(result is CategoryMutationResult.Success)
        assertEquals(2, (result as CategoryMutationResult.Success).affectedTransactions)

        // Calling startup idempotent checks again must NOT re-insert "Coffee" or unpin "Buna"
        repository.ensureDefaultCategories()
        repository.migrateLegacyCategoriesToReasonCategories()

        val updatedCats = repository.allCategories.first()
        assertNull(updatedCats.firstOrNull { it.type == TransactionType.EXPENSE && it.name == "Coffee" })
        val bunaCat = updatedCats.first { it.id == coffeeCat.id }
        assertEquals("Buna", bunaCat.name)

        val txs = repository.allTransactions.first()
        assertEquals(2, txs.size)
        assertTrue(txs.all { it.transaction.categoryId == bunaCat.id })
        assertTrue(txs.all { it.transaction.title == "Buna" })
        assertTrue(txs.all { it.transaction.isCategoryPinned })
        assertEquals(200.0, txs.sumOf { it.transaction.amount }, 0.001)
    }

    @Test
    fun editIconAndColor_updatesClassifierResolutionForBothPinnedAndUnpinnedTransactions() = runBlocking {
        repository.ensureDefaultCategories()
        val categories = repository.allCategories.first()
        val transport = categories.first { it.type == TransactionType.EXPENSE && it.name == "Transport" }

        repository.saveTransaction(
            TransactionEntity(
                title = "Transport",
                amount = 50.0,
                type = TransactionType.EXPENSE,
                categoryId = transport.id,
                dateEpochMillis = 1_765_500_000_000L,
                note = "Taxi to office",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = false
            )
        )

        val newColor = 0xFFEC4899L
        val newIcon = "travel"
        val res = repository.updateCategoryAndTransactions(
            categoryId = transport.id,
            newName = "Transport",
            iconKey = newIcon,
            colorHex = newColor
        )
        assertTrue(res is CategoryMutationResult.Success)

        val txs = repository.allTransactions.first()
        val resolved = ReasonCategoryClassifier.resolveForTransaction(txs.single())
        assertEquals("Transport", resolved.name)
        assertEquals(newIcon, resolved.iconKey)
        assertEquals(newColor, resolved.colorHex)
    }

    @Test
    fun addCustomCategory_andUseInTransaction_reflectsAccuratelyInTotalsAndCounts() = runBlocking {
        repository.ensureDefaultCategories()
        val createResult = repository.createCustomCategory(
            name = "Gym Club",
            type = TransactionType.EXPENSE,
            iconKey = "fitness",
            colorHex = 0xFF8B5CF6L
        )
        assertTrue(createResult is CategoryMutationResult.Success)
        val gymId = (createResult as CategoryMutationResult.Success).categoryId

        repository.saveTransaction(
            TransactionEntity(
                title = "Gym Club",
                amount = 1200.0,
                type = TransactionType.EXPENSE,
                categoryId = gymId,
                dateEpochMillis = 1_765_500_000_000L,
                note = "Gym Club",
                paymentMethod = "CBE",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = true
            )
        )
        // Typing matching custom category name without manual pin also binds to custom category
        repository.saveTransaction(
            TransactionEntity(
                title = "Other",
                amount = 300.0,
                type = TransactionType.EXPENSE,
                categoryId = 0L,
                dateEpochMillis = 1_765_510_000_000L,
                note = "gym club",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true
            )
        )

        val txs = repository.allTransactions.first()
        val gymTxs = txs.filter { it.transaction.categoryId == gymId }
        assertEquals(2, gymTxs.size)
        assertEquals(1500.0, gymTxs.sumOf { it.transaction.amount }, 0.001)
    }

    @Test
    fun deleteCategory_moveToExistingCategoryOrNotFound_preservesAllTransactionData() = runBlocking {
        repository.ensureDefaultCategories()
        val cats = repository.allCategories.first()
        val foodCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Food" }
        val otherCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Other" }
        val shoppingCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Shopping" }
        val notFoundCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Not found" }

        val t1 = 1_765_500_000_000L
        val t2 = 1_765_520_000_000L
        repository.saveTransaction(
            TransactionEntity(
                title = foodCat.name,
                amount = 240.0,
                type = TransactionType.EXPENSE,
                categoryId = foodCat.id,
                dateEpochMillis = t1,
                note = "Lunch",
                paymentMethod = "Telebirr",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = true
            )
        )
        repository.saveTransaction(
            TransactionEntity(
                title = shoppingCat.name,
                amount = 510.0,
                type = TransactionType.EXPENSE,
                categoryId = shoppingCat.id,
                dateEpochMillis = t2,
                note = "Jacket",
                paymentMethod = "CBE",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = true
            )
        )

        // 1. Delete Food -> move to Other
        val moveOtherRes = repository.deleteCategoryAndMoveTransactions(foodCat.id, otherCat.id)
        assertTrue(moveOtherRes.isSuccess)
        assertEquals(1, moveOtherRes.getOrThrow())

        // 2. Delete Shopping -> move to Not found (null target)
        val moveNotFoundRes = repository.deleteCategoryAndMoveTransactions(shoppingCat.id, null)
        assertTrue(moveNotFoundRes.isSuccess)
        assertEquals(1, moveNotFoundRes.getOrThrow())

        val remainingCats = repository.allCategories.first()
        assertNull(remainingCats.firstOrNull { it.id == foodCat.id })
        assertNull(remainingCats.firstOrNull { it.id == shoppingCat.id })

        val txs = repository.allTransactions.first()
        assertEquals(2, txs.size)
        val movedFood = txs.first { it.transaction.note == "Lunch" }.transaction
        assertEquals(otherCat.id, movedFood.categoryId)
        assertEquals("Other", movedFood.title)
        assertEquals(240.0, movedFood.amount, 0.001)
        assertEquals(t1, movedFood.dateEpochMillis)
        assertEquals("Telebirr", movedFood.paymentMethod)
        assertTrue(movedFood.isCategoryPinned)

        val movedShopping = txs.first { it.transaction.note == "Jacket" }.transaction
        assertEquals(notFoundCat.id, movedShopping.categoryId)
        assertEquals("Not found", movedShopping.title)
        assertEquals(510.0, movedShopping.amount, 0.001)
        assertEquals(t2, movedShopping.dateEpochMillis)
        assertEquals("CBE", movedShopping.paymentMethod)
        assertTrue(movedShopping.isCategoryPinned)
    }

    @Test
    fun mergeCategories_transfersTransactionsAndNonConflictingBudgetsWithoutCrash() = runBlocking {
        repository.ensureDefaultCategories()
        val cats = repository.allCategories.first()
        val coffeeCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Coffee" }
        val foodCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Food" }
        val monthKey = YearMonth.of(2026, 12).toString()

        database.budgetDao().upsertBudget(
            BudgetEntity(yearMonth = monthKey, categoryId = coffeeCat.id, limitAmount = 500.0)
        )
        repository.saveTransaction(
            TransactionEntity(
                title = "Coffee",
                amount = 80.0,
                type = TransactionType.EXPENSE,
                categoryId = coffeeCat.id,
                dateEpochMillis = 1_765_500_000_000L,
                note = "Coffee",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true
            )
        )
        repository.saveTransaction(
            TransactionEntity(
                title = "Food",
                amount = 220.0,
                type = TransactionType.EXPENSE,
                categoryId = foodCat.id,
                dateEpochMillis = 1_765_510_000_000L,
                note = "Dinner",
                paymentMethod = "Cash",
                source = TransactionSource.MANUAL,
                isApproved = true,
                isCategoryPinned = true
            )
        )

        val mergeRes = repository.mergeCategories(sourceCategoryId = coffeeCat.id, targetCategoryId = foodCat.id)
        assertTrue(mergeRes.isSuccess)
        assertEquals(1, mergeRes.getOrThrow())

        val afterCats = repository.allCategories.first()
        assertNull(afterCats.firstOrNull { it.id == coffeeCat.id })
        val mergedTxs = repository.allTransactions.first()
        assertEquals(2, mergedTxs.size)
        assertTrue(mergedTxs.all { it.transaction.categoryId == foodCat.id })
        assertEquals(300.0, mergedTxs.sumOf { it.transaction.amount }, 0.001)

        val budgets = database.budgetDao().getAllBudgetsSnapshot()
        assertEquals(1, budgets.size)
        assertEquals(foodCat.id, budgets.single().categoryId)
        assertEquals(500.0, budgets.single().limitAmount, 0.001)
    }

    @Test
    fun categoryValidatorAndRepository_rejectEmptyDuplicateAndProtectedNames() = runBlocking {
        repository.ensureDefaultCategories()
        val cats = repository.allCategories.first()
        val coffeeCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Coffee" }

        val emptyValidation = CategoryValidator.validate("   ", TransactionType.EXPENSE, cats)
        assertFalse(emptyValidation.isValid)
        assertEquals(CategoryValidationError.EMPTY_NAME, emptyValidation.error)

        val dupValidation = CategoryValidator.validate("coffee", TransactionType.EXPENSE, cats)
        assertFalse(dupValidation.isValid)
        assertEquals(CategoryValidationError.DUPLICATE_NAME, dupValidation.error)

        val notFoundCreate = CategoryValidator.validate("Not found", TransactionType.EXPENSE, cats)
        assertFalse(notFoundCreate.isValid)
        assertEquals(CategoryValidationError.DUPLICATE_NAME, notFoundCreate.error)

        val notFoundCat = cats.first { it.type == TransactionType.EXPENSE && it.name == "Not found" }
        val notFoundRename = CategoryValidator.validate(
            nameInput = "Renamed Fallback",
            type = TransactionType.EXPENSE,
            existingCategories = cats,
            editingCategoryId = notFoundCat.id,
            editingExistingCategory = notFoundCat
        )
        assertFalse(notFoundRename.isValid)
        assertEquals(CategoryValidationError.PROTECTED_CATEGORY_NAME, notFoundRename.error)

        // Updating the same category keeping its own name (changing icon/color or casing) must pass
        val sameCatEdit = CategoryValidator.validate(
            nameInput = "Coffee",
            type = TransactionType.EXPENSE,
            existingCategories = cats,
            editingCategoryId = coffeeCat.id,
            editingExistingCategory = coffeeCat
        )
        assertTrue(sameCatEdit.isValid)
        assertNull(sameCatEdit.error)

        // Repository level enforcement
        val dupInsert = repository.createCustomCategory("FOOD", TransactionType.EXPENSE, "food", 0xFF22C55EL)
        assertEquals(CategoryMutationResult.ValidationError(CategoryValidationError.DUPLICATE_NAME), dupInsert)

        val emptyRename = repository.updateCategoryAndTransactions(coffeeCat.id, "  ", "coffee", coffeeCat.colorHex)
        assertEquals(CategoryMutationResult.ValidationError(CategoryValidationError.EMPTY_NAME), emptyRename)
    }

    @Test
    fun backupJsonRoundTrip_preservesCustomCategoriesPinnedFlagAndLegacyCompatibility() {
        val cats = listOf(
            CategoryEntity(id = 1L, name = "Buna", type = TransactionType.EXPENSE, iconKey = "coffee", colorHex = 0xFFEC4899L, isDefault = false),
            CategoryEntity(id = 2L, name = "Salary", type = TransactionType.INCOME, iconKey = "salary", colorHex = 0xFF22C55EL, isDefault = true)
        )
        val txs = listOf(
            TransactionEntity(
                id = 10L,
                title = "Buna",
                amount = 75.0,
                type = TransactionType.EXPENSE,
                categoryId = 1L,
                dateEpochMillis = 1_765_500_000_000L,
                note = "Morning cafe",
                paymentMethod = "Telebirr",
                source = TransactionSource.MANUAL,
                isApproved = true,
                createdAt = 1_765_500_000_000L,
                counterpartyAccountMasked = null,
                isCategoryPinned = true
            )
        )
        val json = BackupExportCodec.encodeJsonBackup(
            categories = cats,
            transactions = txs,
            settings = BackupSettingsSnapshot(smsDetectionEnabled = false, isDarkTheme = true, currencyCode = "ETB"),
            exportedAtEpochMillis = 1_765_600_000_000L
        )
        val parsed = BackupExportCodec.parseAndValidateJsonBackup(json).getOrThrow()
        assertEquals(cats, parsed.categories)
        assertEquals(txs, parsed.transactions)
        assertTrue(parsed.transactions.single().isCategoryPinned)

        // Older v1.1.0 backup JSON missing "isCategoryPinned" must restore cleanly defaulting to false
        val legacyJson = json.replace(",\n      \"isCategoryPinned\": true", "")
        val parsedLegacy = BackupExportCodec.parseAndValidateJsonBackup(legacyJson).getOrThrow()
        assertFalse(parsedLegacy.transactions.single().isCategoryPinned)
    }

    @Test
    fun localizationEnAmOm_containsCategoryManagerAndShortHomeTabLabels() {
        val en = LocalizationProvider.get("en")
        val am = LocalizationProvider.get("am")
        val om = LocalizationProvider.get("om")

        listOf(en, am, om).forEach { s ->
            assertTrue(s.homeTabDaily.isNotBlank())
            assertTrue(s.homeTabTrending.isNotBlank())
            assertTrue(s.settingsCategories.isNotBlank())
            assertTrue(s.categoriesTitle.isNotBlank())
            assertTrue(s.addCategoryButton.isNotBlank())
            assertTrue(s.saveChangesButton.isNotBlank())
            assertTrue(s.deleteCategoryTitle.isNotBlank())
            assertTrue(s.mergeButton.isNotBlank())
            assertTrue(s.errCategoryNameEmpty.isNotBlank())
            assertTrue(s.errCategoryDuplicate.isNotBlank())
            assertTrue(s.deleteCategoryMoveBody("Coffee", 3, "ETB 150").isNotBlank())
        }
        // Keep existing homeModeLabel strings untouched for V110LanguageAndGuideTest
        assertEquals(en.dailyTransactions, en.homeModeLabel(HomeTransactionsMode.DAILY))
        assertEquals(en.trendingTransactions, en.homeModeLabel(HomeTransactionsMode.TRENDING))
        assertEquals("Daily", en.homeTabDaily)
        assertEquals("Trending", en.homeTabTrending)
        assertEquals("Guyyaa", om.homeTabDaily)
        assertEquals("Gurguddoo", om.homeTabTrending)
    }
}
