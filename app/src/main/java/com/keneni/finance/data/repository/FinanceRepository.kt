package com.keneni.finance.data.repository

import androidx.room.withTransaction
import com.keneni.finance.data.backup.BackupExportCodec
import com.keneni.finance.data.backup.BackupSettingsSnapshot
import com.keneni.finance.data.backup.ValidatedBackupData
import com.keneni.finance.data.local.DefaultCategories
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.ReasonCategoryResult
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.HandledSmsKeyEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedSmsIncome
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.SmsCategorizer
import com.keneni.finance.ui.util.CategoryValidationError
import com.keneni.finance.ui.util.CategoryValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

class FinanceRepository(
    private val database: FinanceDatabase
) {
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val budgetDao = database.budgetDao()
    private val pendingSmsDao = database.pendingSmsDao()
    private val handledSmsKeyDao = database.handledSmsKeyDao()
    private val notificationDao = database.notificationDao()

    val allCategories: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    val allTransactions: Flow<List<TransactionWithCategory>> =
        transactionDao.observeAllTransactionsWithCategory()
    val allBudgets: Flow<List<BudgetEntity>> = budgetDao.observeAllBudgets()
    val pendingSmsCount: Flow<Int> = pendingSmsDao.observePendingCount()
    val allPendingSms: Flow<List<PendingSmsEntity>> = pendingSmsDao.observeAllPendingSms()
    val allNotifications: Flow<List<NotificationEntity>> = notificationDao.observeAllNotifications()
    val unreadNotificationCount: Flow<Int> = notificationDao.observeUnreadCount()

    fun observeTransactionById(id: Long): Flow<TransactionWithCategory?> =
        transactionDao.observeTransactionById(id)

    sealed class CategoryMutationResult {
        data class Success(val categoryId: Long, val affectedTransactions: Int = 0) : CategoryMutationResult()
        data class ValidationError(val error: CategoryValidationError) : CategoryMutationResult()
    }

    suspend fun ensureDefaultCategories() = withContext(Dispatchers.IO) {
        val existing = categoryDao.getAllCategoriesSnapshot()
        if (existing.isEmpty()) {
            categoryDao.insertAll(DefaultCategories.allDefaults)
            return@withContext
        }
        val existingKeys = existing.map { it.name.lowercase() to it.type }.toSet()
        val hasNotFoundExpense = (ReasonCategoryClassifier.CATEGORY_NOT_FOUND.lowercase() to TransactionType.EXPENSE) in existingKeys
        // If upgrading from pre-v1.0.8 DB (missing "Not found"), seed missing defaults once.
        // Otherwise only guarantee system fallback buckets exist so renamed/deleted categories are never re-created.
        val requiredDefaults = if (!hasNotFoundExpense) {
            DefaultCategories.allDefaults
        } else {
            DefaultCategories.allDefaults.filter { def ->
                def.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                    def.name.equals(ReasonCategoryClassifier.CATEGORY_OTHER_EXPENSE, ignoreCase = true) ||
                    def.name.equals(ReasonCategoryClassifier.CATEGORY_OTHER_INCOME, ignoreCase = true)
            }
        }
        val missingDefaults = requiredDefaults.filter { def ->
            (def.name.lowercase() to def.type) !in existingKeys
        }
        if (missingDefaults.isNotEmpty()) {
            categoryDao.insertAll(missingDefaults)
        }
    }

    // Categories CRUD (Add, Rename/Edit icon & color, Delete with Move, Safe Merge)
    suspend fun createCustomCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long
    ): CategoryMutationResult = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        database.withTransaction {
            val existing = categoryDao.getAllCategoriesSnapshot()
            val validation = CategoryValidator.validate(
                nameInput = name,
                type = type,
                existingCategories = existing,
                editingCategoryId = null
            )
            if (!validation.isValid) {
                return@withTransaction CategoryMutationResult.ValidationError(
                    validation.error ?: CategoryValidationError.EMPTY_NAME
                )
            }
            val newId = categoryDao.insertCategory(
                CategoryEntity(
                    name = validation.normalizedName,
                    type = type,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    isDefault = false
                )
            )
            CategoryMutationResult.Success(categoryId = newId)
        }
    }

    suspend fun updateCategoryAndTransactions(
        categoryId: Long,
        newName: String,
        iconKey: String,
        colorHex: Long
    ): CategoryMutationResult = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        database.withTransaction {
            val allCats = categoryDao.getAllCategoriesSnapshot()
            val existing = allCats.firstOrNull { it.id == categoryId }
                ?: return@withTransaction CategoryMutationResult.ValidationError(CategoryValidationError.EMPTY_NAME)

            val validation = CategoryValidator.validate(
                nameInput = newName,
                type = existing.type,
                existingCategories = allCats,
                editingCategoryId = categoryId,
                editingExistingCategory = existing
            )
            if (!validation.isValid) {
                return@withTransaction CategoryMutationResult.ValidationError(
                    validation.error ?: CategoryValidationError.EMPTY_NAME
                )
            }

            val updatedName = if (CategoryValidator.isProtectedNotFound(existing)) {
                ReasonCategoryClassifier.CATEGORY_NOT_FOUND
            } else {
                validation.normalizedName
            }
            val updatedCategory = existing.copy(
                name = updatedName,
                iconKey = iconKey,
                colorHex = colorHex
            )
            categoryDao.updateCategory(updatedCategory)

            var movedCount = 0
            if (existing.name != updatedName) {
                movedCount += transactionDao.updateTransactionsForRenamedCategory(categoryId, updatedName)
                // Also migrate any unpinned rows of the same type whose resolved reason label matched old name
                val catById = allCats.associateBy { it.id }
                val allTxs = transactionDao.getAllTransactionsForBackupSnapshot()
                for (tx in allTxs) {
                    if (tx.type == existing.type && !tx.isCategoryPinned && tx.categoryId != categoryId) {
                        val resolved = ReasonCategoryClassifier.resolveForTransaction(
                            TransactionWithCategory(transaction = tx, category = catById[tx.categoryId])
                        )
                        if (resolved.name.equals(existing.name, ignoreCase = true)) {
                            transactionDao.updateTransaction(
                                tx.copy(
                                    categoryId = categoryId,
                                    title = updatedName,
                                    isCategoryPinned = true
                                )
                            )
                            movedCount++
                        }
                    }
                }
            }
            CategoryMutationResult.Success(categoryId = categoryId, affectedTransactions = movedCount)
        }
    }

    suspend fun deleteCategoryAndMoveTransactions(
        sourceCategoryId: Long,
        targetCategoryId: Long?
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureDefaultCategories()
            database.withTransaction {
                val allCats = categoryDao.getAllCategoriesSnapshot()
                val source = allCats.firstOrNull { it.id == sourceCategoryId }
                    ?: throw IllegalArgumentException("Category not found.")
                if (CategoryValidator.isProtectedNotFound(source)) {
                    throw IllegalArgumentException("System fallback category cannot be deleted.")
                }

                val target = if (targetCategoryId != null) {
                    val chosen = allCats.firstOrNull { it.id == targetCategoryId }
                        ?: throw IllegalArgumentException("Destination category not found.")
                    require(chosen.id != source.id) { "Destination category must be different." }
                    require(chosen.type == source.type) { "Destination category type must match." }
                    chosen
                } else {
                    allCats.firstOrNull {
                        it.type == source.type &&
                            it.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)
                    } ?: run {
                        val def = DefaultCategories.allDefaults.first {
                            it.type == source.type &&
                                it.name.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true)
                        }
                        val insertedId = categoryDao.insertCategory(def)
                        def.copy(id = insertedId)
                    }
                }

                var movedCount = transactionDao.reassignCategoryWithTitleAndPin(
                    oldCategoryId = source.id,
                    targetCategoryId = target.id,
                    targetTitle = target.name
                )

                // Catch any unpinned rows whose resolved reason matched source name under another categoryId
                val catById = allCats.associateBy { it.id }
                val remainingTxs = transactionDao.getAllTransactionsForBackupSnapshot()
                for (tx in remainingTxs) {
                    if (tx.type == source.type && !tx.isCategoryPinned && tx.categoryId != target.id) {
                        val resolved = ReasonCategoryClassifier.resolveForTransaction(
                            TransactionWithCategory(transaction = tx, category = catById[tx.categoryId])
                        )
                        if (resolved.name.equals(source.name, ignoreCase = true)) {
                            transactionDao.updateTransaction(
                                tx.copy(
                                    categoryId = target.id,
                                    title = target.name,
                                    isCategoryPinned = true
                                )
                            )
                            movedCount++
                        }
                    }
                }

                // Safely remove budgets referencing deleted category so unique index stays clean
                budgetDao.deleteBudgetsByCategory(source.id)
                categoryDao.deleteCategory(source)
                movedCount
            }
        }
    }

    suspend fun mergeCategories(
        sourceCategoryId: Long,
        targetCategoryId: Long
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (sourceCategoryId == targetCategoryId) {
            return@withContext Result.failure(IllegalArgumentException("Cannot merge a category into itself."))
        }
        runCatching {
            ensureDefaultCategories()
            database.withTransaction {
                val allCats = categoryDao.getAllCategoriesSnapshot()
                val source = allCats.firstOrNull { it.id == sourceCategoryId }
                    ?: throw IllegalArgumentException("Source category not found.")
                if (CategoryValidator.isProtectedNotFound(source)) {
                    throw IllegalArgumentException("System fallback category cannot be merged away.")
                }
                val target = allCats.firstOrNull { it.id == targetCategoryId }
                    ?: throw IllegalArgumentException("Target category not found.")
                require(target.type == source.type) { "Target category type must match." }

                // Transfer non-conflicting budgets to target before deleting source
                val allBudgets = budgetDao.getAllBudgetsSnapshot()
                val targetMonths = allBudgets.filter { it.categoryId == target.id }.map { it.yearMonth }.toSet()
                allBudgets
                    .filter { it.categoryId == source.id && it.yearMonth !in targetMonths }
                    .forEach { b ->
                        budgetDao.upsertBudget(b.copy(id = 0L, categoryId = target.id))
                    }
                budgetDao.deleteBudgetsByCategory(source.id)

                var movedCount = transactionDao.reassignCategoryWithTitleAndPin(
                    oldCategoryId = source.id,
                    targetCategoryId = target.id,
                    targetTitle = target.name
                )

                val catById = allCats.associateBy { it.id }
                val remainingTxs = transactionDao.getAllTransactionsForBackupSnapshot()
                for (tx in remainingTxs) {
                    if (tx.type == source.type && !tx.isCategoryPinned && tx.categoryId != target.id) {
                        val resolved = ReasonCategoryClassifier.resolveForTransaction(
                            TransactionWithCategory(transaction = tx, category = catById[tx.categoryId])
                        )
                        if (resolved.name.equals(source.name, ignoreCase = true)) {
                            transactionDao.updateTransaction(
                                tx.copy(
                                    categoryId = target.id,
                                    title = target.name,
                                    isCategoryPinned = true
                                )
                            )
                            movedCount++
                        }
                    }
                }

                categoryDao.deleteCategory(source)
                movedCount
            }
        }
    }

    suspend fun saveCategory(category: CategoryEntity): Long = withContext(Dispatchers.IO) {
        if (category.id == 0L) {
            categoryDao.insertCategory(category)
        } else {
            val result = updateCategoryAndTransactions(
                categoryId = category.id,
                newName = category.name,
                iconKey = category.iconKey,
                colorHex = category.colorHex
            )
            when (result) {
                is CategoryMutationResult.Success -> result.categoryId
                is CategoryMutationResult.ValidationError -> category.id
            }
        }
    }

    suspend fun deleteCustomCategory(category: CategoryEntity) = withContext(Dispatchers.IO) {
        if (category.isDefault) return@withContext
        val otherFallbackId = categoryDao.findCategoryByNameAndType(
            if (category.type == TransactionType.INCOME) "Other income" else "Other",
            category.type
        )?.id
        deleteCategoryAndMoveTransactions(category.id, otherFallbackId)
    }

    /**
     * Finds an existing category matching [result.name] + [result.type] (case-insensitive)
     * or inserts a new reason category so custom and dynamic person/source categories persist cleanly.
     */
    private suspend fun findOrCreateReasonCategoryInTx(
        result: ReasonCategoryResult,
        cache: MutableList<CategoryEntity>
    ): CategoryEntity {
        val existing = cache.firstOrNull {
            it.type == result.type && it.name.equals(result.name, ignoreCase = true)
        }
        if (existing != null) return existing

        val newEntity = CategoryEntity(
            name = result.name,
            type = result.type,
            iconKey = result.iconKey,
            colorHex = result.colorHex,
            isDefault = !result.isCustom
        )
        val insertedId = categoryDao.insertCategory(newEntity)
        val created = newEntity.copy(id = insertedId)
        cache.add(created)
        return created
    }

    /**
     * Idempotent upgrade migration (v1.0.8):
     * Ensures all built-in reason categories exist and re-categorizes existing imported SMS
     * and legacy payment-nature ("Bills", etc.) transactions from their stored reason text.
     * Preserves all amounts/dates/notes with zero data loss and zero duplicates.
     */
    suspend fun migrateLegacyCategoriesToReasonCategories(): Int = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val catById = categories.associateBy { it.id }
            val allTxs = transactionDao.getAllTransactionsForBackupSnapshot()
            val withCategories = allTxs.map { tx ->
                TransactionWithCategory(transaction = tx, category = catById[tx.categoryId])
            }
            val plannedUpdates = ReasonCategoryClassifier.planMigrationUpdates(withCategories)
            for ((tx, resolved) in plannedUpdates) {
                val targetCat = findOrCreateReasonCategoryInTx(resolved, categories)
                if (tx.categoryId != targetCat.id || tx.title != targetCat.name) {
                    transactionDao.updateTransaction(
                        tx.copy(
                            categoryId = targetCat.id,
                            title = targetCat.name
                        )
                    )
                }
            }
            plannedUpdates.size
        }
    }

    // Transactions — automatically classifies user-typed reasons into matching or custom reason categories
    suspend fun saveTransaction(transaction: TransactionEntity): Long = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val cleanNote = ReasonCategoryClassifier.sanitizeReasonInput(transaction.note)
            val party = ReasonCategoryClassifier.extractPartyAndAccount(transaction.note, transaction.type)
            val noteToSave = if (party.isPersonTransfer && party.personName != null) {
                party.cleanReason
            } else {
                cleanNote
            }
            val accountToSave = party.maskedAccount ?: transaction.counterpartyAccountMasked

            val exactCategoryMatch = if (cleanNote.isNotEmpty()) {
                categories.firstOrNull {
                    it.type == transaction.type && it.name.equals(cleanNote, ignoreCase = true)
                }
            } else {
                null
            }
            val chosenCat = categories.firstOrNull { it.id == transaction.categoryId }

            val resolvedTx = when {
                transaction.isCategoryPinned && chosenCat != null -> {
                    transaction.copy(
                        categoryId = chosenCat.id,
                        title = chosenCat.name,
                        note = noteToSave,
                        counterpartyAccountMasked = accountToSave,
                        isCategoryPinned = true
                    )
                }
                exactCategoryMatch != null -> {
                    transaction.copy(
                        categoryId = exactCategoryMatch.id,
                        title = exactCategoryMatch.name,
                        note = noteToSave,
                        counterpartyAccountMasked = accountToSave,
                        isCategoryPinned = !exactCategoryMatch.isDefault
                    )
                }
                cleanNote.isNotEmpty() -> {
                    val fallbackCatName = chosenCat?.name ?: transaction.title
                    val classified = ReasonCategoryClassifier.classify(
                        reason = cleanNote,
                        type = transaction.type,
                        fallbackCategoryName = fallbackCatName,
                        source = transaction.source
                    )
                    val targetCat = findOrCreateReasonCategoryInTx(classified, categories)
                    transaction.copy(
                        categoryId = targetCat.id,
                        title = targetCat.name,
                        note = noteToSave,
                        counterpartyAccountMasked = accountToSave
                    )
                }
                else -> {
                    if (chosenCat != null && ReasonCategoryClassifier.isLegacyPaymentNatureCategory(chosenCat.name)) {
                        val notFound = findOrCreateReasonCategoryInTx(
                            ReasonCategoryClassifier.defaultMeta(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, transaction.type),
                            categories
                        )
                        transaction.copy(
                            categoryId = notFound.id,
                            title = notFound.name,
                            counterpartyAccountMasked = accountToSave
                        )
                    } else if (chosenCat != null) {
                        transaction.copy(
                            categoryId = chosenCat.id,
                            title = chosenCat.name,
                            counterpartyAccountMasked = accountToSave
                        )
                    } else {
                        transaction.copy(counterpartyAccountMasked = accountToSave)
                    }
                }
            }

            if (resolvedTx.id == 0L) {
                transactionDao.insertTransaction(resolvedTx)
            } else {
                transactionDao.updateTransaction(resolvedTx)
                resolvedTx.id
            }
        }
    }

    suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
        transactionDao.deleteTransactionById(id)
    }

    /**
     * Imports parsed allowlisted SMS movements (both money in and money out) into Room as
     * auto-approved SMS transactions so Activity, Statistics, Trending, and Account Details
     * immediately stay in sync with messages.
     *
     * Deduplication guarantees zero duplicates across rescans, app restarts, updates, or
     * backup/restore:
     * 1) Checks [handledSmsKeyDao] for both the movement dedupeKey and legacy incoming dedupeKey.
     * 2) Cross-checks existing SMS transactions in Room by provider + type + amount (±0.01) +
     *    timestamp (±5 seconds), recording the handled key if already present.
     * 3) Allows multiple same-day movements with identical amounts (e.g., two -5 ETB internet
     *    payments) as long as their timestamps/references differ.
     */
    suspend fun importSmsMovements(
        movements: List<ParsedSmsMovement>,
        isLiveSms: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        if (movements.isEmpty()) return@withContext 0
        ensureDefaultCategories()

        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val existingSmsTxs = transactionDao
                .getAllTransactionsForBackupSnapshot()
                .filter { it.source == TransactionSource.SMS }
                .toMutableList()

            val ordered = movements
                .filter { it.amount > 0.0 }
                .sortedBy { it.dateEpochMillis }

            val newlyImported = mutableListOf<ParsedSmsMovement>()
            val seenBatchKeys = mutableSetOf<String>()

            for (movement in ordered) {
                if (!seenBatchKeys.add(movement.dedupeKey)) continue
                if (handledSmsKeyDao.hasKey(movement.dedupeKey)) continue

                val legacyKey = if (movement.isIncoming) {
                    LocalSmsTransactionParser.buildDedupeKey(
                        sender = movement.sender,
                        amount = movement.amount,
                        timestampMillis = movement.dateEpochMillis,
                        referenceId = movement.referenceId
                    )
                } else {
                    null
                }
                if (legacyKey != null && handledSmsKeyDao.hasKey(legacyKey)) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(movement.dedupeKey))
                    continue
                }

                val targetType = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
                val alreadyInRoom = existingSmsTxs.any { tx ->
                    tx.type == targetType &&
                        tx.paymentMethod.equals(movement.sender.displayName, ignoreCase = true) &&
                        abs(tx.amount - movement.amount) <= 0.01 &&
                        abs(tx.dateEpochMillis - movement.dateEpochMillis) <= 5_000L
                }
                if (alreadyInRoom) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(movement.dedupeKey))
                    if (legacyKey != null) {
                        handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(legacyKey))
                    }
                    continue
                }

                val categorized = SmsCategorizer.categorize(movement)
                val chosenCategory = findOrCreateReasonCategoryInTx(
                    result = ReasonCategoryResult(
                        name = categorized.categoryName,
                        type = categorized.type,
                        iconKey = categorized.iconKey,
                        colorHex = categorized.colorHex,
                        isCustom = DefaultCategories.allDefaults.none {
                            it.type == categorized.type && it.name.equals(categorized.categoryName, ignoreCase = true)
                        }
                    ),
                    cache = categories
                )

                val txEntity = TransactionEntity(
                    title = chosenCategory.name,
                    amount = movement.amount,
                    type = categorized.type,
                    categoryId = chosenCategory.id,
                    dateEpochMillis = movement.dateEpochMillis,
                    note = categorized.displayReason,
                    paymentMethod = movement.sender.displayName,
                    source = TransactionSource.SMS,
                    isApproved = true,
                    createdAt = movement.dateEpochMillis,
                    counterpartyAccountMasked = movement.counterpartyAccountMasked
                )
                val insertedId = transactionDao.insertTransaction(txEntity)
                existingSmsTxs.add(txEntity.copy(id = insertedId))
                handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(movement.dedupeKey))
                if (legacyKey != null) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(legacyKey))
                }
                newlyImported.add(movement)
            }

            if (newlyImported.isNotEmpty()) {
                if (isLiveSms) {
                    newlyImported.forEach { m ->
                        val sign = if (m.isIncoming) "+" else "-"
                        val amtStr = String.format(Locale.US, "%.2f", m.amount)
                        notificationDao.insertNotification(
                            NotificationEntity(
                                title = "New ${m.sender.displayName} movement added",
                                message = "${sign}ETB $amtStr · Tap to review or edit",
                                type = "SMS",
                                dedupeKey = "notif_${m.dedupeKey}",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                } else {
                    val count = newlyImported.size
                    val plural = if (count == 1) "movement" else "movements"
                    notificationDao.insertNotification(
                        NotificationEntity(
                            title = "Messages Imported",
                            message = "Imported $count $plural from messages",
                            type = "SMS",
                            dedupeKey = "sms_import_${newlyImported.last().dedupeKey}",
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
            }

            newlyImported.size
        }
    }

    // Pending SMS (stored separately; duplicate-safe via unique dedupeKey index & handled keys)
    suspend fun recordDetectedPendingSms(parsed: ParsedSmsIncome): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            if (handledSmsKeyDao.hasKey(parsed.dedupeKey)) {
                return@withTransaction false
            }
            val insertedId = pendingSmsDao.insertIgnoreDuplicate(
                PendingSmsEntity(
                    senderName = parsed.sender.displayName,
                    rawSender = parsed.rawSender,
                    amount = parsed.amount,
                    dateEpochMillis = parsed.dateEpochMillis,
                    referenceId = parsed.referenceId,
                    dedupeKey = parsed.dedupeKey,
                    bodyPreview = parsed.bodyPreview,
                    detectedReason = parsed.reason,
                    isApproved = false,
                    counterpartyAccountMasked = parsed.counterpartyAccountMasked
                )
            )
            val success = insertedId != -1L
            if (success) {
                notificationDao.insertNotification(
                    NotificationEntity(
                        title = "New Bank SMS Detected",
                        message = "${parsed.sender.displayName}: Received ${parsed.amount} ETB. Tap Activity to review.",
                        type = "SMS",
                        dedupeKey = "notif_${parsed.dedupeKey}",
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
            success
        }
    }

    suspend fun markAllNotificationsRead() = withContext(Dispatchers.IO) {
        notificationDao.markAllAsRead()
    }

    suspend fun markNotificationRead(id: Long) = withContext(Dispatchers.IO) {
        notificationDao.markAsRead(id)
    }

    suspend fun pushNotification(title: String, message: String, type: String = "INFO", dedupeKey: String) = withContext(Dispatchers.IO) {
        notificationDao.insertNotification(
            NotificationEntity(
                title = title,
                message = message,
                type = type,
                dedupeKey = dedupeKey,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updatePendingSmsReason(pendingId: Long, reason: String) = withContext(Dispatchers.IO) {
        pendingSmsDao.updateDetectedReason(pendingId, reason.trim())
    }

    suspend fun approvePendingSms(
        pendingId: Long,
        categoryId: Long? = null,
        reasonOverride: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            val pending = pendingSmsDao.getPendingById(pendingId) ?: return@withTransaction false
            val deleted = pendingSmsDao.deleteById(pendingId)
            if (deleted <= 0) return@withTransaction false

            handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(pending.dedupeKey))

            val allCats = categoryDao.getAllCategoriesSnapshot()
            val chosenCat = categoryId?.let { id -> allCats.firstOrNull { it.id == id } }
                ?: allCats.firstOrNull { it.type == TransactionType.INCOME }
                ?: DefaultCategories.incomeDefaults.first()

            val cleanReason = (reasonOverride ?: pending.detectedReason).trim()

            transactionDao.insertTransaction(
                TransactionEntity(
                    title = chosenCat.name,
                    amount = pending.amount,
                    type = TransactionType.INCOME,
                    categoryId = chosenCat.id,
                    dateEpochMillis = pending.dateEpochMillis,
                    note = cleanReason,
                    paymentMethod = pending.senderName,
                    source = TransactionSource.SMS,
                    isApproved = true,
                    createdAt = System.currentTimeMillis(),
                    counterpartyAccountMasked = pending.counterpartyAccountMasked
                )
            )
            true
        }
    }

    suspend fun approvePendingWithEdits(pendingId: Long, editedTx: TransactionEntity): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            val pending = pendingSmsDao.getPendingById(pendingId) ?: return@withTransaction false
            val deleted = pendingSmsDao.deleteById(pendingId)
            if (deleted <= 0) return@withTransaction false

            handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(pending.dedupeKey))

            val approvedTx = editedTx.copy(
                id = 0L,
                source = TransactionSource.SMS,
                isApproved = true,
                paymentMethod = editedTx.paymentMethod.ifBlank { pending.senderName },
                counterpartyAccountMasked = editedTx.counterpartyAccountMasked ?: pending.counterpartyAccountMasked
            )
            transactionDao.insertTransaction(approvedTx)
            true
        }
    }

    suspend fun rejectPendingSms(pendingId: Long): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            val pending = pendingSmsDao.getPendingById(pendingId) ?: return@withTransaction false
            val deleted = pendingSmsDao.deleteById(pendingId)
            if (deleted <= 0) return@withTransaction false

            handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(pending.dedupeKey))
            true
        }
    }

    // Budgets
    suspend fun upsertBudget(yearMonth: String, categoryId: Long, limitAmount: Double) =
        withContext(Dispatchers.IO) {
            budgetDao.upsertBudget(
                BudgetEntity(
                    yearMonth = yearMonth,
                    categoryId = categoryId,
                    limitAmount = limitAmount
                )
            )
        }

    suspend fun deleteBudget(id: Long) = withContext(Dispatchers.IO) {
        budgetDao.deleteBudgetById(id)
    }

    // Export CSV (approved transactions only, UTF-8)
    suspend fun generateCsvExport(): String = withContext(Dispatchers.IO) {
        val categoriesById = categoryDao.getAllCategoriesSnapshot().associateBy { it.id }
        val approvedTransactions = transactionDao.getAllTransactionsSnapshot()
        BackupExportCodec.encodeApprovedTransactionsCsv(
            transactions = approvedTransactions,
            categoriesById = categoriesById
        )
    }

    // Backup to JSON (includes categories, all transactions with IDs/source/approval, settings, version, timestamp)
    suspend fun generateJsonBackup(settings: BackupSettingsSnapshot): String = withContext(Dispatchers.IO) {
        val categories = categoryDao.getAllCategoriesSnapshot()
        val transactions = transactionDao.getAllTransactionsForBackupSnapshot()
        BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = transactions,
            settings = settings
        )
    }

    fun validateJsonBackup(jsonString: String): Result<ValidatedBackupData> =
        BackupExportCodec.parseAndValidateJsonBackup(jsonString)

    // Atomic all-or-nothing Room restore from pre-validated backup
    suspend fun applyValidatedBackup(validated: ValidatedBackupData): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            database.withTransaction {
                budgetDao.deleteAllBudgets()
                transactionDao.deleteAllTransactions()
                categoryDao.deleteAllCategories()

                if (validated.categories.isNotEmpty()) {
                    categoryDao.insertAll(validated.categories)
                } else {
                    categoryDao.insertAll(DefaultCategories.allDefaults)
                }
                if (validated.transactions.isNotEmpty()) {
                    transactionDao.insertAll(validated.transactions)
                }
            }
            validated.transactions.size
        }
    }

    // User-triggered optional Student Demo Dataset (clearly labeled sample data)
    suspend fun loadStudentDemoData() = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        val categories = categoryDao.getAllCategoriesSnapshot()
        fun catId(name: String, type: TransactionType): Long =
            categories.firstOrNull { it.name.equals(name, ignoreCase = true) && it.type == type }?.id
                ?: categories.first { it.type == type }.id

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val currentYm = YearMonth.from(today)
        val prevYm = currentYm.minusMonths(1)
        val twoMonthsAgoYm = currentYm.minusMonths(2)

        fun dayMillis(ym: YearMonth, day: Int): Long {
            val clampedDay = day.coerceIn(1, ym.lengthOfMonth())
            return ym.atDay(clampedDay).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        }

        val sampleTransactions = listOf(
            // Current month — Student-friendly sample records
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, 1),
                note = "Demo sample allowance for month",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Peer Tutoring Session [Sample]",
                amount = 1800.0,
                type = TransactionType.INCOME,
                categoryId = catId("Freelance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo sample part-time study tutoring",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Campus Cafeteria & Shiro [Sample]",
                amount = 850.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo weekly meal budget sample",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Minibus & Bajaj Commute [Sample]",
                amount = 420.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo campus commute sample",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Textbooks & Lecture Prints [Sample]",
                amount = 1150.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo study handouts and notebooks",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Mobile Data & Study Bundle [Sample]",
                amount = 350.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 1)),
                note = "Demo monthly internet bundle",
                paymentMethod = "Telebirr"
            ),
            // Previous month — enables Month Comparison & Trends charts
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(prevYm, 2),
                note = "Previous month demo allowance",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Cafeteria & Groceries [Sample]",
                amount = 2100.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 12),
                note = "Previous month demo food costs",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "City Bus & Minibus [Sample]",
                amount = 760.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 15),
                note = "Previous month demo transport",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Lab Manual & Printing [Sample]",
                amount = 980.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 19),
                note = "Previous month study materials",
                paymentMethod = "Telebirr"
            ),
            TransactionEntity(
                title = "Dormitory Supplies [Sample]",
                amount = 900.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Accommodation", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 8),
                note = "Previous month demo accommodation",
                paymentMethod = "Cash"
            ),
            // Two months ago — richer trend line
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6000.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 1),
                note = "Demo allowance",
                paymentMethod = "Bank Transfer"
            ),
            TransactionEntity(
                title = "Food & Coffee [Sample]",
                amount = 1950.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 14),
                note = "Demo meals",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Transport Pass [Sample]",
                amount = 680.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 18),
                note = "Demo transport",
                paymentMethod = "Cash"
            ),
            TransactionEntity(
                title = "Course Reference Books [Sample]",
                amount = 1320.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 22),
                note = "Demo study costs",
                paymentMethod = "Telebirr"
            )
        )

        val currentYmStr = currentYm.toString()
        val sampleBudgets = listOf(
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = BudgetEntity.OVERALL_BUDGET_CATEGORY_ID,
                limitAmount = 5500.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Food", TransactionType.EXPENSE),
                limitAmount = 2200.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                limitAmount = 800.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Education", TransactionType.EXPENSE),
                limitAmount = 1500.0
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                limitAmount = 500.0
            )
        )

        database.withTransaction {
            transactionDao.insertAll(sampleTransactions)
            budgetDao.insertAll(sampleBudgets)
        }
    }

    // Clear all user data (preserves default categories)
    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            budgetDao.deleteAllBudgets()
            transactionDao.deleteAllTransactions()
            categoryDao.deleteCustomCategories()
            if (categoryDao.getCategoryCount() == 0) {
                categoryDao.insertAll(DefaultCategories.allDefaults)
            }
        }
    }
}
