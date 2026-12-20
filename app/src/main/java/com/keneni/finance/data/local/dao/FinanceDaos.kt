package com.keneni.finance.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.keneni.finance.data.local.entity.BudgetEntity
import com.keneni.finance.data.local.entity.CategoryEntity
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.HandledSmsKeyEntity
import com.keneni.finance.data.local.entity.IgnoredSenderEntity
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.PreservedMoneyEntity
import com.keneni.finance.data.local.entity.RegisteredAccountEntity
import com.keneni.finance.data.local.entity.SavingsContributionEntity
import com.keneni.finance.data.local.entity.SavingsGoalEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SimProfileDao {
    @Query("SELECT * FROM sim_profiles ORDER BY isDefault DESC, isUnknownBucket ASC, slotIndex ASC, id ASC")
    fun observeAllSimProfiles(): Flow<List<SimProfileEntity>>

    @Query("SELECT * FROM sim_profiles ORDER BY isDefault DESC, isUnknownBucket ASC, slotIndex ASC, id ASC")
    suspend fun getAllSimProfilesSnapshot(): List<SimProfileEntity>

    @Query("SELECT * FROM sim_profiles WHERE id = :id LIMIT 1")
    suspend fun getSimProfileById(id: Long): SimProfileEntity?

    @Query("SELECT * FROM sim_profiles WHERE subscriptionId = :subId LIMIT 1")
    suspend fun findBySubscriptionId(subId: Int): SimProfileEntity?

    @Query("SELECT * FROM sim_profiles WHERE isUnknownBucket = 1 LIMIT 1")
    suspend fun findUnknownBucket(): SimProfileEntity?

    @Query("SELECT * FROM sim_profiles WHERE isDefault = 1 AND isUnknownBucket = 0 LIMIT 1")
    suspend fun getDefaultSimProfile(): SimProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSimProfile(profile: SimProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<SimProfileEntity>)

    @Update
    suspend fun updateSimProfile(profile: SimProfileEntity)

    @Query("UPDATE sim_profiles SET isDefault = 0")
    suspend fun clearDefaultFlag()

    @Query("UPDATE sim_profiles SET isDefault = 1, isHidden = 0 WHERE id = :id")
    suspend fun setDefaultFlag(id: Long)

    @Query("DELETE FROM sim_profiles WHERE id = :id")
    suspend fun deleteSimProfileById(id: Long): Int

    @Query("DELETE FROM sim_profiles")
    suspend fun deleteAllSimProfiles()
}

@Dao
interface SimAccountDao {
    @Query("SELECT * FROM sim_accounts ORDER BY simProfileId ASC, dateEpochMillis DESC")
    fun observeAllSimAccounts(): Flow<List<SimAccountEntity>>

    @Query("SELECT * FROM sim_accounts WHERE simProfileId = :simProfileId ORDER BY dateEpochMillis DESC")
    fun observeSimAccountsForProfile(simProfileId: Long): Flow<List<SimAccountEntity>>

    @Query("SELECT * FROM sim_accounts ORDER BY simProfileId ASC, dateEpochMillis DESC")
    suspend fun getAllSimAccountsSnapshot(): List<SimAccountEntity>

    @Query("SELECT * FROM sim_accounts WHERE simProfileId = :simProfileId ORDER BY dateEpochMillis DESC")
    suspend fun getAccountsForProfileSnapshot(simProfileId: Long): List<SimAccountEntity>

    @Query("SELECT * FROM sim_accounts WHERE simProfileId = :simProfileId AND senderName = :senderName LIMIT 1")
    suspend fun getAccount(simProfileId: Long, senderName: String): SimAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSimAccount(account: SimAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<SimAccountEntity>)

    @Query("UPDATE sim_accounts SET reason = :reason WHERE simProfileId = :simProfileId AND senderName = :senderName")
    suspend fun updateAccountReason(simProfileId: Long, senderName: String, reason: String)

    @Query("DELETE FROM sim_accounts WHERE simProfileId = :simProfileId AND senderName = :senderName")
    suspend fun deleteAccount(simProfileId: Long, senderName: String)

    @Query("DELETE FROM sim_accounts WHERE simProfileId = :simProfileId")
    suspend fun deleteAccountsForSim(simProfileId: Long): Int

    @Query("DELETE FROM sim_accounts")
    suspend fun deleteAllSimAccounts()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY isDefault DESC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY isDefault DESC, name ASC")
    fun observeCategoriesByType(type: TransactionType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE name = :name AND type = :type LIMIT 1")
    suspend fun findCategoryByNameAndType(name: String, type: TransactionType): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE isDefault = 0")
    suspend fun deleteCustomCategories()

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()
}

@Dao
interface TransactionDao {
    @Transaction
    @Query("SELECT * FROM transactions WHERE isApproved = 1 ORDER BY dateEpochMillis DESC, createdAt DESC")
    fun observeAllTransactionsWithCategory(): Flow<List<TransactionWithCategory>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    fun observeTransactionById(id: Long): Flow<TransactionWithCategory?>

    @Query("SELECT * FROM transactions WHERE isApproved = 1 ORDER BY dateEpochMillis DESC, createdAt DESC")
    suspend fun getAllTransactionsSnapshot(): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY dateEpochMillis DESC, createdAt DESC")
    suspend fun getAllTransactionsForBackupSnapshot(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("UPDATE transactions SET categoryId = :replacementCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, replacementCategoryId: Long)

    @Query("UPDATE transactions SET title = :newTitle, isCategoryPinned = 1 WHERE categoryId = :categoryId")
    suspend fun updateTransactionsForRenamedCategory(categoryId: Long, newTitle: String): Int

    @Query("UPDATE transactions SET categoryId = :targetCategoryId, title = :targetTitle, isCategoryPinned = 1 WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategoryWithTitleAndPin(oldCategoryId: Long, targetCategoryId: Long, targetTitle: String): Int

    @Query("UPDATE transactions SET simProfileId = :targetSimProfileId WHERE id = :transactionId")
    suspend fun moveTransactionToSim(transactionId: Long, targetSimProfileId: Long): Int

    @Query("UPDATE transactions SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId AND LOWER(paymentMethod) = LOWER(:paymentMethod)")
    suspend fun moveAccountTransactionsToSim(sourceSimProfileId: Long, paymentMethod: String, targetSimProfileId: Long): Int

    @Query("UPDATE transactions SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveAllTransactionsToSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM transactions WHERE simProfileId = :simProfileId")
    suspend fun deleteTransactionsForSim(simProfileId: Long): Int

    @Query("DELETE FROM transactions WHERE simProfileId = :simProfileId AND (LOWER(paymentMethod) = LOWER(:paymentMethod) OR LOWER(paymentMethod) = LOWER(:accountKey))")
    suspend fun deleteTransactionsForAccount(simProfileId: Long, paymentMethod: String, accountKey: String): Int

    @Query("UPDATE transactions SET excludeFromRunway = :exclude WHERE id = :transactionId")
    suspend fun setExcludeFromRunway(transactionId: Long, exclude: Boolean): Int

    @Query("SELECT * FROM transactions WHERE isApproved = 1 AND source = 'SMS' ORDER BY dateEpochMillis ASC, id ASC")
    suspend fun getApprovedSmsTransactionsSnapshot(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE isApproved = 1 AND source = 'SMS' AND simProfileId = :simProfileId ORDER BY dateEpochMillis ASC, id ASC")
    suspend fun getApprovedSmsTransactionsForSimSnapshot(simProfileId: Long): List<TransactionEntity>

    @Query("UPDATE transactions SET reportedBalance = :reportedBalance, accountKey = COALESCE(:accountKey, accountKey) WHERE id = :transactionId")
    suspend fun updateTransactionReportedBalance(transactionId: Long, reportedBalance: Double, accountKey: String?): Int

    @Query("UPDATE transactions SET savingsPromptStatus = :status WHERE id = :transactionId")
    suspend fun updateSavingsPromptStatus(transactionId: Long, status: String): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, categoryId ASC")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId ASC")
    fun observeBudgetsForMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC")
    suspend fun getAllBudgetsSnapshot(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudgetById(id: Long)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteBudgetsByCategory(categoryId: Long)

    @Query("DELETE FROM budgets WHERE simProfileId = :simProfileId")
    suspend fun deleteBudgetsForSim(simProfileId: Long): Int

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()
}

@Dao
interface PendingSmsDao {
    @Query("SELECT COUNT(*) FROM pending_sms")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_sms ORDER BY dateEpochMillis DESC, createdAt DESC")
    fun observeAllPendingSms(): Flow<List<PendingSmsEntity>>

    @Query("SELECT * FROM pending_sms WHERE simProfileId = :simProfileId")
    suspend fun getPendingForSimSnapshot(simProfileId: Long): List<PendingSmsEntity>

    @Query("SELECT * FROM pending_sms WHERE id = :id LIMIT 1")
    suspend fun getPendingById(id: Long): PendingSmsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicate(item: PendingSmsEntity): Long

    @Query("UPDATE pending_sms SET detectedReason = :reason WHERE id = :id")
    suspend fun updateDetectedReason(id: Long, reason: String)

    @Query("UPDATE pending_sms SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId AND LOWER(senderName) = LOWER(:senderName)")
    suspend fun movePendingAccountToSim(sourceSimProfileId: Long, senderName: String, targetSimProfileId: Long): Int

    @Query("UPDATE pending_sms SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveAllPendingToSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM pending_sms WHERE simProfileId = :simProfileId")
    suspend fun deletePendingForSim(simProfileId: Long): Int

    @Query("DELETE FROM pending_sms WHERE simProfileId = :simProfileId AND (LOWER(senderName) = LOWER(:senderName) OR LOWER(senderName) = LOWER(:accountKey))")
    suspend fun deletePendingForAccount(simProfileId: Long, senderName: String, accountKey: String): Int

    @Query("DELETE FROM pending_sms WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM pending_sms")
    suspend fun deleteAllPending()
}

@Dao
interface HandledSmsKeyDao {
    @Query("SELECT EXISTS(SELECT 1 FROM handled_sms_keys WHERE dedupeKey = :dedupeKey)")
    suspend fun hasKey(dedupeKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(key: HandledSmsKeyEntity): Long

    @Query("DELETE FROM handled_sms_keys")
    suspend fun deleteAll()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun observeAllNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllAsRead()

    @Query("UPDATE notifications SET isRead = 1 WHERE simProfileId = :simProfileId")
    suspend fun markAllAsReadForSim(simProfileId: Long)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: Long)

    @Query("UPDATE notifications SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId AND (title LIKE '%' || :senderToken || '%' OR message LIKE '%' || :senderToken || '%')")
    suspend fun moveAccountNotificationsToSim(sourceSimProfileId: Long, targetSimProfileId: Long, senderToken: String): Int

    @Query("UPDATE notifications SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveAllNotificationsToSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM notifications WHERE simProfileId = :simProfileId")
    suspend fun deleteNotificationsForSim(simProfileId: Long): Int

    @Query("SELECT * FROM notifications WHERE simProfileId = :simProfileId")
    suspend fun getNotificationsForSimSnapshot(simProfileId: Long): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNotification(notification: NotificationEntity): Long

    @Query("DELETE FROM notifications")
    suspend fun deleteAllNotifications()
}

@Dao
interface RegisteredAccountDao {
    @Query("SELECT * FROM registered_accounts ORDER BY createdAt ASC, id ASC")
    fun observeAllRegisteredAccounts(): Flow<List<RegisteredAccountEntity>>

    @Query("SELECT * FROM registered_accounts ORDER BY createdAt ASC, id ASC")
    suspend fun getAllRegisteredAccountsSnapshot(): List<RegisteredAccountEntity>

    @Query("SELECT * FROM registered_accounts WHERE accountKey = :accountKey LIMIT 1")
    suspend fun findByAccountKey(accountKey: String): RegisteredAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRegisteredAccount(account: RegisteredAccountEntity): Long

    @Query("DELETE FROM registered_accounts WHERE accountKey = :accountKey")
    suspend fun deleteByAccountKey(accountKey: String)

    @Query("DELETE FROM registered_accounts")
    suspend fun deleteAllRegisteredAccounts()
}

@Dao
interface DetectedAccountCandidateDao {
    @Query("SELECT * FROM detected_account_candidates WHERE status = 'PENDING' ORDER BY latestSmsDateMillis DESC, id DESC")
    fun observePendingCandidates(): Flow<List<DetectedAccountCandidateEntity>>

    @Query("SELECT * FROM detected_account_candidates WHERE status = 'PENDING' ORDER BY latestSmsDateMillis DESC, id DESC")
    suspend fun getPendingCandidatesSnapshot(): List<DetectedAccountCandidateEntity>

    @Query("SELECT * FROM detected_account_candidates ORDER BY latestSmsDateMillis DESC, id DESC")
    suspend fun getAllCandidatesSnapshot(): List<DetectedAccountCandidateEntity>

    @Query("SELECT * FROM detected_account_candidates WHERE senderKey = :senderKey AND simProfileId = :simProfileId ORDER BY latestSmsDateMillis DESC, id DESC")
    suspend fun findCandidatesForSenderAndSim(senderKey: String, simProfileId: Long): List<DetectedAccountCandidateEntity>

    @Query("SELECT * FROM detected_account_candidates WHERE senderKey = :senderKey AND maskedAccountTail = :maskedAccountTail AND simProfileId = :simProfileId LIMIT 1")
    suspend fun findCandidate(senderKey: String, maskedAccountTail: String, simProfileId: Long): DetectedAccountCandidateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCandidate(candidate: DetectedAccountCandidateEntity): Long

    @Query("UPDATE detected_account_candidates SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM detected_account_candidates WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM detected_account_candidates WHERE senderKey = :senderKey")
    suspend fun deleteBySenderKey(senderKey: String)

    @Query("DELETE FROM detected_account_candidates WHERE simProfileId = :simProfileId")
    suspend fun deleteForSim(simProfileId: Long)

    @Query("UPDATE detected_account_candidates SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveForSim(sourceSimProfileId: Long, targetSimProfileId: Long)

    @Query("DELETE FROM detected_account_candidates WHERE simProfileId = :simProfileId AND senderKey = :senderKey")
    suspend fun deleteForSimAndSenderKey(simProfileId: Long, senderKey: String)

    @Query("DELETE FROM detected_account_candidates")
    suspend fun deleteAllCandidates()
}

@Dao
interface IgnoredSenderDao {
    @Query("SELECT * FROM ignored_senders ORDER BY createdAt DESC, id DESC")
    fun observeAllIgnoredSenders(): Flow<List<IgnoredSenderEntity>>

    @Query("SELECT * FROM ignored_senders ORDER BY createdAt DESC, id DESC")
    suspend fun getAllIgnoredSendersSnapshot(): List<IgnoredSenderEntity>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM ignored_senders
            WHERE senderKey = :senderKey
              AND simProfileId = :simProfileId
              AND (maskedAccountTail = :maskedAccountTail OR maskedAccountTail = '')
        )
        """
    )
    suspend fun isSenderIgnoredForSim(
        senderKey: String,
        simProfileId: Long,
        maskedAccountTail: String
    ): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM ignored_senders WHERE senderKey = :senderKey)")
    suspend fun isSenderIgnored(senderKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIgnoredSender(ignored: IgnoredSenderEntity): Long

    @Query("DELETE FROM ignored_senders WHERE senderKey = :senderKey")
    suspend fun deleteBySenderKey(senderKey: String)

    @Query("DELETE FROM ignored_senders WHERE simProfileId = :simProfileId")
    suspend fun deleteForSim(simProfileId: Long)

    @Query("DELETE FROM ignored_senders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ignored_senders")
    suspend fun deleteAllIgnoredSenders()
}

@Dao
interface LearnedReasonPatternDao {
    @Query("SELECT * FROM learned_reason_patterns ORDER BY updatedAt DESC, id DESC")
    fun observeAllPatterns(): Flow<List<LearnedReasonPatternEntity>>

    @Query("SELECT * FROM learned_reason_patterns ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllPatternsSnapshot(): List<LearnedReasonPatternEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPattern(pattern: LearnedReasonPatternEntity): Long

    @Update
    suspend fun updatePattern(pattern: LearnedReasonPatternEntity)

    @Query("UPDATE learned_reason_patterns SET matchCount = matchCount + 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun incrementMatchCount(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM learned_reason_patterns WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM learned_reason_patterns")
    suspend fun deleteAllPatterns()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY isPaused ASC, createdAt DESC")
    fun observeAllGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE simProfileId = :simProfileId ORDER BY isPaused ASC, createdAt DESC")
    fun observeGoalsForSim(simProfileId: Long): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY createdAt DESC")
    suspend fun getAllGoalsSnapshot(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE simProfileId = :simProfileId ORDER BY createdAt DESC")
    suspend fun getGoalsForSimSnapshot(simProfileId: Long): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<SavingsGoalEntity>)

    @Update
    suspend fun updateGoal(goal: SavingsGoalEntity)

    @Query("UPDATE savings_goals SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveGoalsToSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM savings_goals WHERE simProfileId = :simProfileId")
    suspend fun deleteGoalsForSim(simProfileId: Long): Int

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteGoalById(id: Long): Int

    @Query("UPDATE savings_goals SET manualDailyLimit = :limit, updatedAt = :updatedAt WHERE id = :goalId")
    suspend fun updateManualDailyLimit(
        goalId: Long,
        limit: Double?,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAllGoals()
}

@Dao
interface SavingsContributionDao {
    @Query("SELECT * FROM savings_contributions ORDER BY dateEpochMillis ASC, id ASC")
    fun observeAllContributions(): Flow<List<SavingsContributionEntity>>

    @Query("SELECT * FROM savings_contributions WHERE goalId = :goalId ORDER BY dateEpochMillis ASC, id ASC")
    fun observeContributionsForGoal(goalId: Long): Flow<List<SavingsContributionEntity>>

    @Query("SELECT * FROM savings_contributions ORDER BY dateEpochMillis ASC, id ASC")
    suspend fun getAllContributionsSnapshot(): List<SavingsContributionEntity>

    @Query("SELECT * FROM savings_contributions WHERE goalId = :goalId ORDER BY dateEpochMillis ASC, id ASC")
    suspend fun getContributionsForGoalSnapshot(goalId: Long): List<SavingsContributionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContribution(contribution: SavingsContributionEntity): Long

    @Query("UPDATE savings_contributions SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveContributionsToSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM savings_contributions WHERE goalId = :goalId")
    suspend fun deleteForGoal(goalId: Long): Int

    @Query("DELETE FROM savings_contributions WHERE simProfileId = :simProfileId")
    suspend fun deleteForSim(simProfileId: Long): Int

    @Query("DELETE FROM savings_contributions")
    suspend fun deleteAllContributions()
}

@Dao
interface VerifyReasonQueueDao {
    @Query("SELECT * FROM verify_reason_queue WHERE status IN ('PENDING', 'LATER') ORDER BY createdAt ASC, id ASC")
    fun observeActiveQueue(): Flow<List<VerifyReasonQueueEntity>>

    @Query("SELECT * FROM verify_reason_queue WHERE status = 'PENDING' ORDER BY createdAt ASC, id ASC")
    fun observePendingQueue(): Flow<List<VerifyReasonQueueEntity>>

    @Query("SELECT * FROM verify_reason_queue WHERE status IN ('PENDING', 'LATER') ORDER BY createdAt ASC, id ASC")
    suspend fun getActiveQueueSnapshot(): List<VerifyReasonQueueEntity>

    @Query("SELECT * FROM verify_reason_queue WHERE status = 'PENDING' ORDER BY createdAt ASC, id ASC")
    suspend fun getPendingQueueSnapshot(): List<VerifyReasonQueueEntity>

    @Query("SELECT * FROM verify_reason_queue WHERE transactionId = :transactionId LIMIT 1")
    suspend fun findByTransactionId(transactionId: Long): VerifyReasonQueueEntity?

    @Query("SELECT * FROM verify_reason_queue WHERE dedupeKey = :dedupeKey LIMIT 1")
    suspend fun findByDedupeKey(dedupeKey: String): VerifyReasonQueueEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: VerifyReasonQueueEntity): Long

    @Query("UPDATE verify_reason_queue SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE verify_reason_queue SET status = :status, detectedReason = :confirmedReason, updatedAt = :updatedAt WHERE transactionId = :transactionId")
    suspend fun markConfirmedByTransactionId(
        transactionId: Long,
        status: String = VerifyReasonQueueEntity.STATUS_CONFIRMED,
        confirmedReason: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE verify_reason_queue SET simProfileId = :targetSimProfileId, simName = :targetSimName, isFriendOrSecondarySim = :isFriendOrSecondary WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveForSim(
        sourceSimProfileId: Long,
        targetSimProfileId: Long,
        targetSimName: String,
        isFriendOrSecondary: Boolean
    )

    @Query("DELETE FROM verify_reason_queue WHERE simProfileId = :simProfileId")
    suspend fun deleteForSim(simProfileId: Long)

    @Query("DELETE FROM verify_reason_queue")
    suspend fun deleteAll()
}

@Dao
interface PreservedMoneyDao {
    @Query("SELECT * FROM preserved_money ORDER BY status ASC, COALESCE(payDateEpochMillis, 9223372036854775807) ASC, updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<PreservedMoneyEntity>>

    @Query("SELECT * FROM preserved_money WHERE simProfileId = :simProfileId ORDER BY status ASC, COALESCE(payDateEpochMillis, 9223372036854775807) ASC, updatedAt DESC, id DESC")
    fun observeAllForSim(simProfileId: Long): Flow<List<PreservedMoneyEntity>>

    @Query("SELECT * FROM preserved_money WHERE simProfileId = :simProfileId AND status = 'ACTIVE' ORDER BY COALESCE(payDateEpochMillis, 9223372036854775807) ASC, updatedAt DESC, id DESC")
    fun observeActiveForSim(simProfileId: Long): Flow<List<PreservedMoneyEntity>>

    @Query("SELECT * FROM preserved_money ORDER BY id ASC")
    suspend fun getAllSnapshot(): List<PreservedMoneyEntity>

    @Query("SELECT * FROM preserved_money WHERE simProfileId = :simProfileId ORDER BY id ASC")
    suspend fun getForSimSnapshot(simProfileId: Long): List<PreservedMoneyEntity>

    @Query("SELECT * FROM preserved_money WHERE simProfileId = :simProfileId AND status = 'ACTIVE' ORDER BY COALESCE(payDateEpochMillis, 9223372036854775807) ASC, id ASC")
    suspend fun getActiveForSimSnapshot(simProfileId: Long): List<PreservedMoneyEntity>

    @Query("SELECT * FROM preserved_money WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PreservedMoneyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PreservedMoneyEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PreservedMoneyEntity>)

    @Update
    suspend fun update(item: PreservedMoneyEntity)

    @Query("DELETE FROM preserved_money WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("UPDATE preserved_money SET status = 'PAID', paidExpenseTxId = :paidExpenseTxId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markPaid(id: Long, paidExpenseTxId: Long?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE preserved_money SET status = 'CANCELLED', updatedAt = :updatedAt WHERE id = :id")
    suspend fun markCancelled(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE preserved_money SET reminderNotifiedAt = :notifiedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markReminderNotified(id: Long, notifiedAt: Long, updatedAt: Long = notifiedAt)

    @Query("UPDATE preserved_money SET simProfileId = :targetSimProfileId WHERE simProfileId = :sourceSimProfileId")
    suspend fun moveForSim(sourceSimProfileId: Long, targetSimProfileId: Long): Int

    @Query("DELETE FROM preserved_money WHERE simProfileId = :simProfileId")
    suspend fun deleteForSim(simProfileId: Long): Int

    @Query("DELETE FROM preserved_money")
    suspend fun deleteAll()
}


