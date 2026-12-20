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
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.sms.AccountBalancePoint
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.CustomAccountMatchSpec
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedAccountHistory
import com.keneni.finance.sms.ParsedSmsIncome
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.ProviderRegistry
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.ReasonPatternDraft
import com.keneni.finance.sms.ReasonPatternLearner
import com.keneni.finance.sms.SmsInboxScanner
import com.keneni.finance.sms.SimBadgePalette
import com.keneni.finance.sms.SimDeviceSubscription
import com.keneni.finance.sms.SimIdentityUtils
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsCategorizer
import com.keneni.finance.sms.UnknownBankDetectionResult
import com.keneni.finance.sms.UnknownBankDetector
import com.keneni.finance.ui.util.CategoryValidationError
import com.keneni.finance.ui.util.CategoryValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

class FinanceRepository(
    private val database: FinanceDatabase
) {
    private val simProfileDao = database.simProfileDao()
    private val simAccountDao = database.simAccountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val budgetDao = database.budgetDao()
    private val pendingSmsDao = database.pendingSmsDao()
    private val handledSmsKeyDao = database.handledSmsKeyDao()
    private val notificationDao = database.notificationDao()
    private val registeredAccountDao = database.registeredAccountDao()
    private val detectedAccountCandidateDao = database.detectedAccountCandidateDao()
    private val ignoredSenderDao = database.ignoredSenderDao()
    private val learnedReasonPatternDao = database.learnedReasonPatternDao()
    private val savingsGoalDao = database.savingsGoalDao()
    private val savingsContributionDao = database.savingsContributionDao()
    private val verifyReasonQueueDao = database.verifyReasonQueueDao()
    private val preservedMoneyDao = database.preservedMoneyDao()

    val allSimProfiles: Flow<List<SimProfileEntity>> = simProfileDao.observeAllSimProfiles()
    val allSimAccounts: Flow<List<SimAccountEntity>> = simAccountDao.observeAllSimAccounts()
    val allCategories: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    val allTransactions: Flow<List<TransactionWithCategory>> =
        transactionDao.observeAllTransactionsWithCategory()
    val allBudgets: Flow<List<BudgetEntity>> = budgetDao.observeAllBudgets()
    val pendingSmsCount: Flow<Int> = pendingSmsDao.observePendingCount()
    val allPendingSms: Flow<List<PendingSmsEntity>> = pendingSmsDao.observeAllPendingSms()
    val allNotifications: Flow<List<NotificationEntity>> = notificationDao.observeAllNotifications()
    val unreadNotificationCount: Flow<Int> = notificationDao.observeUnreadCount()
    val allRegisteredAccounts: Flow<List<RegisteredAccountEntity>> =
        registeredAccountDao.observeAllRegisteredAccounts()
    val pendingAccountCandidates: Flow<List<DetectedAccountCandidateEntity>> =
        detectedAccountCandidateDao.observePendingCandidates()
    val allIgnoredSenders: Flow<List<IgnoredSenderEntity>> =
        ignoredSenderDao.observeAllIgnoredSenders()
    val allLearnedPatterns: Flow<List<LearnedReasonPatternEntity>> =
        learnedReasonPatternDao.observeAllPatterns()
    val allSavingsGoals: Flow<List<SavingsGoalEntity>> =
        savingsGoalDao.observeAllGoals()
    val allSavingsContributions: Flow<List<SavingsContributionEntity>> =
        savingsContributionDao.observeAllContributions()
    val activeVerifyReasonQueue: Flow<List<VerifyReasonQueueEntity>> =
        verifyReasonQueueDao.observeActiveQueue()
    val pendingVerifyReasonQueue: Flow<List<VerifyReasonQueueEntity>> =
        verifyReasonQueueDao.observePendingQueue()
    val allPreservedMoney: Flow<List<PreservedMoneyEntity>> =
        preservedMoneyDao.observeAll()

    private val _activeSimProfileId = MutableStateFlow(SimProfileEntity.MAIN_SIM_ID)
    val activeSimProfileId: StateFlow<Long> = _activeSimProfileId.asStateFlow()

    private val _dismissedCandidateIdsInSession = MutableStateFlow<Set<Long>>(emptySet())
    val dismissedCandidateIdsInSession: StateFlow<Set<Long>> =
        _dismissedCandidateIdsInSession.asStateFlow()

    data class PendingSimReinsertionMerge(
        val oldProfile: SimProfileEntity,
        val newProfile: SimProfileEntity
    )

    private val _pendingSimReinsertionMerge = MutableStateFlow<PendingSimReinsertionMerge?>(null)
    val pendingSimReinsertionMerge: StateFlow<PendingSimReinsertionMerge?> =
        _pendingSimReinsertionMerge.asStateFlow()

    fun dismissSimReinsertionMerge() {
        _pendingSimReinsertionMerge.value = null
    }

    fun dismissCandidateForSession(candidateId: Long) {
        _dismissedCandidateIdsInSession.value = _dismissedCandidateIdsInSession.value + candidateId
    }

    suspend fun markCandidateLater(candidateId: Long) = withContext(Dispatchers.IO) {
        _dismissedCandidateIdsInSession.value = _dismissedCandidateIdsInSession.value + candidateId
        detectedAccountCandidateDao.updateStatus(
            id = candidateId,
            status = DetectedAccountCandidateEntity.STATUS_LATER,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun resetSessionDismissedCandidates() {
        _dismissedCandidateIdsInSession.value = emptySet()
    }

    fun setActiveSimProfile(simProfileId: Long) {
        _activeSimProfileId.value = simProfileId
    }

    suspend fun resetActiveSimToDefault(): SimProfileEntity = withContext(Dispatchers.IO) {
        val main = ensureMainSimProfile()
        _activeSimProfileId.value = main.id
        main
    }

    fun observeTransactionById(id: Long): Flow<TransactionWithCategory?> =
        transactionDao.observeTransactionById(id)

    sealed class CategoryMutationResult {
        data class Success(val categoryId: Long, val affectedTransactions: Int = 0) : CategoryMutationResult()
        data class ValidationError(val error: CategoryValidationError) : CategoryMutationResult()
    }

    // -------------------------------------------------------------------------
    // Dual SIM Profiles & Per-SIM Accounts
    // -------------------------------------------------------------------------

    suspend fun ensureMainSimProfile(): SimProfileEntity = withContext(Dispatchers.IO) {
        database.withTransaction {
            ensureMainSimInTx()
        }
    }

    private suspend fun ensureMainSimInTx(): SimProfileEntity {
        val defaultExisting = simProfileDao.getDefaultSimProfile()
        if (defaultExisting != null) {
            if (defaultExisting.isHidden) {
                val unhidden = defaultExisting.copy(isHidden = false)
                simProfileDao.updateSimProfile(unhidden)
                return unhidden
            }
            return defaultExisting
        }
        val all = simProfileDao.getAllSimProfilesSnapshot()
        val firstNonUnknown = all.firstOrNull { !it.isUnknownBucket }
        if (firstNonUnknown != null) {
            val promoted = firstNonUnknown.copy(isDefault = true, isHidden = false)
            simProfileDao.updateSimProfile(promoted)
            return promoted
        }
        val now = System.currentTimeMillis()
        val main = SimProfileEntity(
            id = SimProfileEntity.MAIN_SIM_ID,
            subscriptionId = null,
            slotIndex = 0,
            name = SimProfileEntity.MAIN_SIM_DEFAULT_NAME,
            colorHex = SimBadgePalette.colors[0],
            iconKey = "sim_1",
            isDefault = true,
            isHidden = false,
            isUnknownBucket = false,
            needsNamingPrompt = false,
            createdAt = now,
            lastSeenAt = now
        )
        val insertedId = simProfileDao.insertSimProfile(main)
        return main.copy(id = insertedId)
    }

    private suspend fun getOrCreateUnknownBucketInTx(): SimProfileEntity {
        val existing = simProfileDao.findUnknownBucket()
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val bucket = SimProfileEntity(
            subscriptionId = null,
            slotIndex = null,
            name = SimProfileEntity.UNKNOWN_SIM_DEFAULT_NAME,
            colorHex = 0xFF475569L,
            iconKey = "shield",
            isDefault = false,
            isHidden = false,
            isUnknownBucket = true,
            needsNamingPrompt = false,
            createdAt = now,
            lastSeenAt = now
        )
        val id = simProfileDao.insertSimProfile(bucket)
        return bucket.copy(id = id)
    }

    suspend fun migrateLegacyBalancesToMainSim(legacyBalances: List<DetectedAccountBalance>) =
        withContext(Dispatchers.IO) {
            if (legacyBalances.isEmpty()) return@withContext
            database.withTransaction {
                val main = ensureMainSimInTx()
                val existingAccounts = simAccountDao.getAccountsForProfileSnapshot(main.id)
                val existingSenders = existingAccounts.map { it.senderName.uppercase(Locale.US) }.toSet()
                val now = System.currentTimeMillis()
                for (bal in legacyBalances) {
                    if (bal.sender.name.uppercase(Locale.US) in existingSenders) continue
                    simAccountDao.upsertSimAccount(
                        SimAccountEntity(
                            simProfileId = main.id,
                            senderName = bal.sender.name,
                            balance = bal.balance,
                            dateEpochMillis = bal.dateEpochMillis,
                            snippetMasked = SimIdentityUtils.scrubRawNumbers(bal.snippet),
                            accountDigitsMasked = SimIdentityUtils.maskDigitsOnly(bal.simFingerprintMasked).orEmpty(),
                            reason = SimIdentityUtils.scrubRawNumbers(bal.reason),
                            updatedAt = now
                        )
                    )
                }
            }
        }

    suspend fun syncDeviceSubscriptions(
        activeSubs: List<SimDeviceSubscription>,
        defaultSmsSubId: Int? = null,
        hasPhoneStatePermission: Boolean = false
    ): List<SimProfileEntity> = withContext(Dispatchers.IO) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            var main = ensureMainSimInTx()
            val allProfiles = simProfileDao.getAllSimProfilesSnapshot().toMutableList()
            val activeSubIds = activeSubs.map { it.subscriptionId }.toSet()

            // Mark non-unknown profiles as removed when telephony reports active hardware state without them
            if (activeSubs.isNotEmpty() || hasPhoneStatePermission) {
                allProfiles.forEachIndexed { idx, profile ->
                    if (!profile.isUnknownBucket && profile.subscriptionId != null) {
                        val isRemoved = profile.subscriptionId !in activeSubIds
                        if (profile.isRemovedFromDevice != isRemoved) {
                            val updated = profile.copy(isRemovedFromDevice = isRemoved)
                            simProfileDao.updateSimProfile(updated)
                            allProfiles[idx] = updated
                            if (updated.id == main.id) main = updated
                        }
                    }
                }
            }

            if (activeSubs.isEmpty()) {
                return@withTransaction allProfiles
            }

            // Bind Main SIM only on clean initial setup (slot 0 or sole SIM) when numbers don't conflict
            if (main.subscriptionId == null) {
                val primarySub = activeSubs.firstOrNull { it.slotIndex == 0 }
                    ?: activeSubs.firstOrNull { it.subscriptionId == defaultSmsSubId }
                    ?: if (activeSubs.size == 1) activeSubs.first() else null

                val conflictsWithStoredNumber = primarySub?.maskedNumber != null &&
                    !main.maskedNumber.isNullOrBlank() &&
                    primarySub.maskedNumber != main.maskedNumber

                if (primarySub != null && !conflictsWithStoredNumber &&
                    allProfiles.none { it.subscriptionId == primarySub.subscriptionId }
                ) {
                    val updatedMain = main.copy(
                        subscriptionId = primarySub.subscriptionId,
                        slotIndex = primarySub.slotIndex,
                        carrierName = primarySub.carrierName.ifBlank { main.carrierName },
                        maskedNumber = primarySub.maskedNumber ?: main.maskedNumber,
                        isRemovedFromDevice = false,
                        lastSeenAt = now
                    )
                    simProfileDao.updateSimProfile(updatedMain)
                    main = updatedMain
                    val idx = allProfiles.indexOfFirst { it.id == updatedMain.id }
                    if (idx >= 0) allProfiles[idx] = updatedMain
                }
            }

            for (sub in activeSubs) {
                val existing = allProfiles.firstOrNull { it.subscriptionId == sub.subscriptionId }
                if (existing != null) {
                    val refreshed = existing.copy(
                        slotIndex = sub.slotIndex,
                        carrierName = sub.carrierName.ifBlank { existing.carrierName },
                        maskedNumber = sub.maskedNumber ?: existing.maskedNumber,
                        isRemovedFromDevice = false,
                        lastSeenAt = now
                    )
                    if (refreshed != existing) {
                        simProfileDao.updateSimProfile(refreshed)
                        val idx = allProfiles.indexOfFirst { it.id == refreshed.id }
                        if (idx >= 0) allProfiles[idx] = refreshed
                    }
                    continue
                }

                // Reconnection: check if an existing removed/unbound profile uniquely matches this masked number
                val removedNumberMatch = sub.maskedNumber?.let { subNum ->
                    allProfiles.filter {
                        !it.isUnknownBucket &&
                            it.maskedNumber == subNum &&
                            (it.subscriptionId == null || it.isRemovedFromDevice)
                    }
                }.orEmpty()

                if (removedNumberMatch.size == 1) {
                    val reconnected = removedNumberMatch.first().copy(
                        subscriptionId = sub.subscriptionId,
                        slotIndex = sub.slotIndex,
                        carrierName = sub.carrierName.ifBlank { removedNumberMatch.first().carrierName },
                        isRemovedFromDevice = false,
                        lastSeenAt = now
                    )
                    simProfileDao.updateSimProfile(reconnected)
                    val idx = allProfiles.indexOfFirst { it.id == reconnected.id }
                    if (idx >= 0) allProfiles[idx] = reconnected
                    continue
                }

                val slotNum = (sub.slotIndex + 1).coerceAtLeast(1)
                val nonUnknownCount = allProfiles.count { !it.isUnknownBucket }
                val newProfile = SimProfileEntity(
                    subscriptionId = sub.subscriptionId,
                    slotIndex = sub.slotIndex,
                    name = "SIM $slotNum",
                    carrierName = sub.carrierName.takeIf { it.isNotBlank() },
                    maskedNumber = sub.maskedNumber,
                    colorHex = SimBadgePalette.nextAccentColor(nonUnknownCount),
                    iconKey = SimBadgePalette.defaultIconForSlot(sub.slotIndex),
                    isDefault = false,
                    isHidden = false,
                    isUnknownBucket = false,
                    needsNamingPrompt = true,
                    isRemovedFromDevice = false,
                    createdAt = now,
                    lastSeenAt = now
                )
                val newId = simProfileDao.insertSimProfile(newProfile)
                val insertedProfile = newProfile.copy(id = newId)
                allProfiles.add(insertedProfile)

                // If carrier name matches a removed profile uniquely when number wasn't exposed, offer merge prompt
                val removedSameCarrier = allProfiles.firstOrNull {
                    it.id != newId &&
                        !it.isUnknownBucket &&
                        it.isRemovedFromDevice &&
                        !sub.carrierName.isBlank() &&
                        it.carrierName.equals(sub.carrierName, ignoreCase = true)
                }
                if (removedSameCarrier != null && _pendingSimReinsertionMerge.value == null) {
                    _pendingSimReinsertionMerge.value = PendingSimReinsertionMerge(
                        oldProfile = removedSameCarrier,
                        newProfile = insertedProfile
                    )
                }
            }

            simProfileDao.getAllSimProfilesSnapshot()
        }
    }

    data class SimAttributionResolution(
        val profile: SimProfileEntity,
        val status: String
    )

    suspend fun resolveSimProfileForSms(
        subscriptionId: Int?,
        slotIndex: Int? = null,
        carrierName: String? = null,
        maskedNumber: String? = null,
        smsFingerprintMasked: String? = null
    ): SimProfileEntity = withContext(Dispatchers.IO) {
        database.withTransaction {
            resolveSimProfileForSmsInTx(
                subscriptionId = subscriptionId,
                slotIndex = slotIndex,
                carrierName = carrierName,
                maskedNumber = maskedNumber,
                smsFingerprintMasked = smsFingerprintMasked
            )
        }
    }

    private suspend fun resolveSimProfileForSmsInTx(
        subscriptionId: Int?,
        slotIndex: Int?,
        carrierName: String?,
        maskedNumber: String?,
        smsFingerprintMasked: String?,
        accountKey: String? = null
    ): SimProfileEntity = resolveSimAttributionForSmsInTx(
        subscriptionId = subscriptionId,
        slotIndex = slotIndex,
        carrierName = carrierName,
        maskedNumber = maskedNumber,
        smsFingerprintMasked = smsFingerprintMasked,
        accountKey = accountKey
    ).profile

    private suspend fun resolveSimAttributionForSmsInTx(
        subscriptionId: Int?,
        slotIndex: Int?,
        carrierName: String?,
        maskedNumber: String?,
        smsFingerprintMasked: String?,
        accountKey: String? = null
    ): SimAttributionResolution {
        val now = System.currentTimeMillis()
        val safeMaskedNum = SimIdentityUtils.normalizeAccountTail(maskedNumber).ifBlank { null }
        val safeCarrier = carrierName?.let { SimIdentityUtils.formatCarrierOrLabel(it) }?.takeIf { it.isNotBlank() }
        val cleanFp = SimIdentityUtils.normalizeAccountTail(smsFingerprintMasked).ifBlank { null }

        if (subscriptionId != null && subscriptionId >= 0) {
            val exact = simProfileDao.findBySubscriptionId(subscriptionId)
            if (exact != null) {
                val updated = exact.copy(
                    slotIndex = slotIndex ?: exact.slotIndex,
                    carrierName = safeCarrier ?: exact.carrierName,
                    maskedNumber = safeMaskedNum ?: exact.maskedNumber,
                    lastSeenAt = now
                )
                if (updated != exact) simProfileDao.updateSimProfile(updated)
                return SimAttributionResolution(updated, TransactionEntity.SIM_ATTRIBUTION_CONFIRMED)
            }

            val all = simProfileDao.getAllSimProfilesSnapshot()
            val main = ensureMainSimInTx()
            val anyBoundNonUnknown = all.any { !it.isUnknownBucket && it.subscriptionId != null }
            val existingMainAccounts = simAccountDao.getAccountsForProfileSnapshot(main.id)
            val hasAccountTailConflict = cleanFp != null && accountKey != null &&
                existingMainAccounts.any { acc ->
                    val existingTail = SimIdentityUtils.normalizeAccountTail(acc.accountDigitsMasked)
                    acc.senderName.equals(accountKey, ignoreCase = true) &&
                        existingTail.isNotBlank() &&
                        existingTail != cleanFp
                }
            val mainNormNumber = SimIdentityUtils.normalizeAccountTail(main.maskedNumber)
            val hasNumberConflict = safeMaskedNum != null &&
                mainNormNumber.isNotBlank() &&
                safeMaskedNum != mainNormNumber

            // Never silently auto-bind an unknown/removed/slot-less or conflicting SIM onto Main SIM
            val canBindToMain = main.subscriptionId == null &&
                !main.isRemovedFromDevice &&
                !anyBoundNonUnknown &&
                slotIndex == 0 &&
                !hasAccountTailConflict &&
                !hasNumberConflict

            if (canBindToMain) {
                val bound = main.copy(
                    subscriptionId = subscriptionId,
                    slotIndex = 0,
                    carrierName = safeCarrier ?: main.carrierName,
                    maskedNumber = safeMaskedNum ?: main.maskedNumber,
                    isRemovedFromDevice = false,
                    lastSeenAt = now
                )
                simProfileDao.updateSimProfile(bound)
                return SimAttributionResolution(bound, TransactionEntity.SIM_ATTRIBUTION_CONFIRMED)
            }

            val nonUnknownCount = all.count { !it.isUnknownBucket }
            val displaySlot = (slotIndex ?: nonUnknownCount) + 1
            val created = SimProfileEntity(
                subscriptionId = subscriptionId,
                slotIndex = slotIndex,
                name = "SIM $displaySlot",
                carrierName = safeCarrier,
                maskedNumber = safeMaskedNum,
                colorHex = SimBadgePalette.nextAccentColor(nonUnknownCount),
                iconKey = SimBadgePalette.defaultIconForSlot(slotIndex),
                isDefault = false,
                isHidden = false,
                isUnknownBucket = false,
                needsNamingPrompt = true,
                isRemovedFromDevice = false,
                createdAt = now,
                lastSeenAt = now
            )
            val newId = simProfileDao.insertSimProfile(created)
            return SimAttributionResolution(
                profile = created.copy(id = newId),
                status = if (slotIndex != null) TransactionEntity.SIM_ATTRIBUTION_CONFIRMED else TransactionEntity.SIM_ATTRIBUTION_PROBABLE
            )
        }

        // Fallback 1: Unique masked phone/account fingerprint match on existing non-unknown profiles
        if (cleanFp != null) {
            val allNonUnknown = simProfileDao.getAllSimProfilesSnapshot().filter { !it.isUnknownBucket }
            val phoneMatched = allNonUnknown.filter {
                SimIdentityUtils.normalizeAccountTail(it.maskedNumber) == cleanFp
            }
            if (phoneMatched.size == 1) {
                val matched = phoneMatched.first()
                simProfileDao.updateSimProfile(matched.copy(lastSeenAt = now))
                return SimAttributionResolution(matched, TransactionEntity.SIM_ATTRIBUTION_PROBABLE)
            }
            val accountsWithFp = simAccountDao.getAllSimAccountsSnapshot()
                .filter { SimIdentityUtils.normalizeAccountTail(it.accountDigitsMasked) == cleanFp }
                .map { it.simProfileId }
                .distinct()
            if (accountsWithFp.size == 1) {
                val matched = allNonUnknown.firstOrNull { it.id == accountsWithFp.first() }
                if (matched != null) {
                    return SimAttributionResolution(matched, TransactionEntity.SIM_ATTRIBUTION_PROBABLE)
                }
            }
        }

        // Fallback 2: Unique slotIndex match only if a non-removed profile owns that exact slot
        if (slotIndex != null && slotIndex >= 0) {
            val slotMatched = simProfileDao.getAllSimProfilesSnapshot()
                .filter { !it.isUnknownBucket && !it.isRemovedFromDevice && it.slotIndex == slotIndex }
            if (slotMatched.size == 1) {
                val candidate = slotMatched.first()
                val existingAccounts = simAccountDao.getAccountsForProfileSnapshot(candidate.id)
                val conflict = cleanFp != null && accountKey != null && existingAccounts.any {
                    val existingTail = SimIdentityUtils.normalizeAccountTail(it.accountDigitsMasked)
                    it.senderName.equals(accountKey, ignoreCase = true) &&
                        existingTail.isNotBlank() &&
                        existingTail != cleanFp
                }
                if (!conflict) {
                    return SimAttributionResolution(candidate, TransactionEntity.SIM_ATTRIBUTION_PROBABLE)
                }
            }
        }

        // Fallback 3: Cannot determine SIM safely -> honest "Unknown SIM" bucket (never silently assume Main!)
        return SimAttributionResolution(getOrCreateUnknownBucketInTx(), TransactionEntity.SIM_ATTRIBUTION_UNKNOWN)
    }

    suspend fun saveSimAccountBalance(
        simProfileId: Long,
        detected: DetectedAccountBalance
    ) = withContext(Dispatchers.IO) {
        database.withTransaction {
            upsertSimAccountInTx(simProfileId, detected)
        }
    }

    private suspend fun upsertSimAccountInTx(
        simProfileId: Long,
        detected: DetectedAccountBalance,
        isExplicitBalance: Boolean = true,
        forceReplaceAnchor: Boolean = false,
        prefetchedSmsTxs: List<TransactionEntity>? = null
    ) {
        val accountKey = detected.canonicalAccountKey
        val existing = simAccountDao.getAccount(simProfileId, accountKey)
        val cleanDetectedReason = ReasonCategoryClassifier.sanitizeReasonInput(
            SimIdentityUtils.scrubRawNumbers(detected.reason)
        )
        val cleanExistingReason = existing?.reason?.let {
            ReasonCategoryClassifier.sanitizeReasonInput(it)
        }.orEmpty()
        val normDetectedDigits = SimIdentityUtils.normalizeAccountTail(detected.simFingerprintMasked)
        val normExistingDigits = SimIdentityUtils.normalizeAccountTail(existing?.accountDigitsMasked)
        val mergedDigits = normDetectedDigits.ifBlank { normExistingDigits }

        if (!isExplicitBalance) {
            if (existing == null) {
                simAccountDao.upsertSimAccount(
                    SimAccountEntity(
                        id = 0L,
                        simProfileId = simProfileId,
                        senderName = accountKey,
                        balance = detected.balance,
                        dateEpochMillis = detected.dateEpochMillis,
                        snippetMasked = SimIdentityUtils.scrubRawNumbers(detected.snippet),
                        accountDigitsMasked = mergedDigits,
                        reason = cleanDetectedReason,
                        updatedAt = System.currentTimeMillis(),
                        explicitBalance = null,
                        explicitBalanceDateMillis = 0L,
                        postAnchorAdjustmentCount = 0,
                        postAnchorDelta = 0.0
                    )
                )
            } else if (mergedDigits.isNotEmpty() && existing.accountDigitsMasked.isBlank()) {
                simAccountDao.upsertSimAccount(existing.copy(accountDigitsMasked = mergedDigits))
            }
            return
        }

        val existingExplicitDate = existing?.let {
            if (it.explicitBalance != null) it.explicitBalanceDateMillis else Long.MIN_VALUE
        } ?: Long.MIN_VALUE
        val effectiveBalanceDate = detected.balanceMessageDateMillis.takeIf { it > 0L } ?: detected.dateEpochMillis
        val shouldUpdateExplicit = forceReplaceAnchor ||
            existing == null ||
            existing.explicitBalance == null ||
            effectiveBalanceDate >= existingExplicitDate

        val mergedReason = when {
            cleanDetectedReason.isNotBlank() && shouldUpdateExplicit -> cleanDetectedReason
            cleanExistingReason.isNotBlank() -> cleanExistingReason
            else -> cleanDetectedReason
        }

        if (shouldUpdateExplicit) {
            simAccountDao.upsertSimAccount(
                SimAccountEntity(
                    id = existing?.id ?: 0L,
                    simProfileId = simProfileId,
                    senderName = accountKey,
                    balance = detected.balance,
                    dateEpochMillis = effectiveBalanceDate,
                    snippetMasked = SimIdentityUtils.scrubRawNumbers(detected.snippet),
                    accountDigitsMasked = mergedDigits,
                    reason = mergedReason,
                    updatedAt = System.currentTimeMillis(),
                    explicitBalance = detected.balance,
                    explicitBalanceDateMillis = effectiveBalanceDate,
                    postAnchorAdjustmentCount = 0,
                    postAnchorDelta = 0.0
                )
            )
            reconcileAccountBalanceInTx(
                simProfileId = simProfileId,
                accountKey = accountKey,
                prefetchedSmsTxs = prefetchedSmsTxs,
                forceTrustAccountAnchor = forceReplaceAnchor
            )
        } else if (existing != null) {
            if (mergedDigits.isNotEmpty() && existing.accountDigitsMasked.isBlank()) {
                simAccountDao.upsertSimAccount(existing.copy(accountDigitsMasked = mergedDigits))
            }
        }
    }

    private fun transactionMatchesAccountKey(
        tx: TransactionEntity,
        accountKey: String,
        builtInDisplayName: String?,
        regDisplayName: String?
    ): Boolean {
        val storedKey = tx.accountKey?.trim()
        if (!storedKey.isNullOrEmpty()) {
            return storedKey.equals(accountKey, ignoreCase = true)
        }
        if (tx.paymentMethod.equals(accountKey, ignoreCase = true)) return true
        if (!builtInDisplayName.isNullOrBlank() && tx.paymentMethod.equals(builtInDisplayName, ignoreCase = true)) return true
        if (!regDisplayName.isNullOrBlank() && tx.paymentMethod.equals(regDisplayName, ignoreCase = true)) return true
        val inferred = ProviderRegistry.inferByPaymentMethod(tx.paymentMethod)?.accountKey
        return inferred != null && inferred.equals(accountKey, ignoreCase = true)
    }

    /**
     * v1.1.6 Balance-Date Rule (Awash, Telebirr, CBE, and every bank/wallet):
     * 1. The current/available balance written inside a bank SMS is the truth at that message's date/time.
     * 2. Account balance = written balance from the LATEST dated bank message carrying a balance.
     * 3. Never double-count the balance-carrying message's own received/debited amount.
     * 4. ONLY amount-only SMS transactions (`reportedBalance == null`) strictly AFTER that latest
     *    balance message adjust the balance (credit adds, debit subtracts), in chronological order.
     */
    private suspend fun reconcileAccountBalanceInTx(
        simProfileId: Long,
        accountKey: String,
        prefetchedSmsTxs: List<TransactionEntity>? = null,
        forceTrustAccountAnchor: Boolean = false
    ) {
        val account = simAccountDao.getAccount(simProfileId, accountKey) ?: return
        val builtInDisplayName = ProviderRegistry.findByKey(accountKey)?.shortLabel
            ?: SmsBankSender.entries.firstOrNull { it.name.equals(accountKey, ignoreCase = true) }?.displayName
        val regDisplayName = registeredAccountDao.findByAccountKey(accountKey)?.displayName

        val simSmsTxs = prefetchedSmsTxs
            ?: transactionDao.getApprovedSmsTransactionsForSimSnapshot(simProfileId)
        val matchingSmsTxs = simSmsTxs.filter { tx ->
            tx.isApproved &&
                tx.source == TransactionSource.SMS &&
                tx.simProfileId == simProfileId &&
                transactionMatchesAccountKey(tx, accountKey, builtInDisplayName, regDisplayName)
        }

        var anchorBalance: Double? = account.explicitBalance
        var anchorTime: Long = if (account.explicitBalance != null) {
            account.explicitBalanceDateMillis
        } else {
            0L
        }

        if (!forceTrustAccountAnchor) {
            val latestReportedTx = matchingSmsTxs
                .filter { it.reportedBalance != null }
                .maxWithOrNull(compareBy<TransactionEntity>({ it.dateEpochMillis }, { it.id }))
            val reportedBal = latestReportedTx?.reportedBalance
            if (latestReportedTx != null && reportedBal != null) {
                val isSameAnchorSnapshot = anchorBalance != null &&
                    abs(reportedBal - anchorBalance) <= 0.01 &&
                    abs(latestReportedTx.dateEpochMillis - anchorTime) <= 30L * 60_000L
                if (!isSameAnchorSnapshot && (anchorBalance == null || latestReportedTx.dateEpochMillis > anchorTime)) {
                    anchorBalance = reportedBal
                    anchorTime = latestReportedTx.dateEpochMillis
                }
            }
        }

        val postAnchorTxs: List<TransactionEntity>
        val reconciledBalance: Double
        val postDelta: Double
        val latestDate: Long

        val resolvedAnchor = anchorBalance
        if (resolvedAnchor != null) {
            postAnchorTxs = matchingSmsTxs
                .filter { tx ->
                    tx.reportedBalance == null &&
                        tx.dateEpochMillis > anchorTime
                }
                .sortedWith(compareBy<TransactionEntity>({ it.dateEpochMillis }, { it.id }))

            var running: Double = resolvedAnchor
            var newest = anchorTime
            for (tx in postAnchorTxs) {
                running = when (tx.type) {
                    TransactionType.INCOME -> running + tx.amount
                    TransactionType.EXPENSE -> (running - tx.amount).coerceAtLeast(0.0)
                }
                if (tx.dateEpochMillis > newest) {
                    newest = tx.dateEpochMillis
                }
            }
            reconciledBalance = kotlin.math.round(running * 100.0) / 100.0
            postDelta = kotlin.math.round((reconciledBalance - resolvedAnchor) * 100.0) / 100.0
            latestDate = newest
        } else {
            // No balance-carrying SMS exists yet for this account: accumulate amount-only SMS cleanly
            postAnchorTxs = matchingSmsTxs
                .filter { it.reportedBalance == null }
                .sortedWith(compareBy<TransactionEntity>({ it.dateEpochMillis }, { it.id }))
            if (postAnchorTxs.isEmpty()) return

            var running = 0.0
            var newest = account.dateEpochMillis
            for (tx in postAnchorTxs) {
                running = when (tx.type) {
                    TransactionType.INCOME -> running + tx.amount
                    TransactionType.EXPENSE -> (running - tx.amount).coerceAtLeast(0.0)
                }
                if (tx.dateEpochMillis > newest) {
                    newest = tx.dateEpochMillis
                }
            }
            reconciledBalance = kotlin.math.round(running * 100.0) / 100.0
            postDelta = reconciledBalance
            latestDate = newest
        }

        val needsUpdate = abs(account.balance - reconciledBalance) > 0.001 ||
            account.dateEpochMillis != latestDate ||
            account.explicitBalance != anchorBalance ||
            account.explicitBalanceDateMillis != anchorTime ||
            account.postAnchorAdjustmentCount != postAnchorTxs.size ||
            abs(account.postAnchorDelta - postDelta) > 0.001

        if (needsUpdate) {
            simAccountDao.upsertSimAccount(
                account.copy(
                    balance = reconciledBalance,
                    dateEpochMillis = latestDate,
                    explicitBalance = anchorBalance,
                    explicitBalanceDateMillis = anchorTime,
                    postAnchorAdjustmentCount = postAnchorTxs.size,
                    postAnchorDelta = postDelta,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun reconcileAllAccountBalances() = withContext(Dispatchers.IO) {
        database.withTransaction {
            val allAccounts = simAccountDao.getAllSimAccountsSnapshot()
            if (allAccounts.isEmpty()) return@withTransaction
            val smsBySim = transactionDao.getApprovedSmsTransactionsSnapshot().groupBy { it.simProfileId }
            for (acc in allAccounts) {
                reconcileAccountBalanceInTx(
                    simProfileId = acc.simProfileId,
                    accountKey = acc.senderName,
                    prefetchedSmsTxs = smsBySim[acc.simProfileId].orEmpty()
                )
            }
        }
    }

    suspend fun updateSimAccountReason(
        simProfileId: Long,
        sender: SmsBankSender,
        newReason: String
    ) = updateSimAccountReasonByKey(simProfileId, sender.name, newReason)

    suspend fun updateSimAccountReasonByKey(
        simProfileId: Long,
        accountKey: String,
        newReason: String
    ) = withContext(Dispatchers.IO) {
        val clean = ReasonCategoryClassifier.sanitizeReasonInput(
            SimIdentityUtils.scrubRawNumbers(newReason.trim())
        )
        simAccountDao.updateAccountReason(simProfileId, accountKey, clean)
    }

    suspend fun getRegisteredCustomAccountSpecs(): List<CustomAccountMatchSpec> =
        withContext(Dispatchers.IO) {
            registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        }

    private suspend fun isAccountConfirmedOnSimInTx(
        simProfileId: Long,
        accountKey: String,
        displayName: String,
        maskedTail: String,
        accountsCache: List<SimAccountEntity>,
        txsCache: List<TransactionEntity>,
        autoAllowCoreBuiltIns: Boolean = true
    ): Boolean {
        val normTail = SimIdentityUtils.normalizeAccountTail(maskedTail)
        val existingAccount = accountsCache.firstOrNull {
            it.simProfileId == simProfileId && it.senderName.equals(accountKey, ignoreCase = true)
        }
        val isMobileWallet = accountKey.equals(SmsBankSender.TELEBIRR.name, ignoreCase = true) ||
            ProviderRegistry.findByKey(accountKey)?.iconKey == "wallet"

        if (existingAccount != null) {
            // Mobile wallets (e.g. Telebirr / 127) have one wallet per SIM: once present, never prompt again.
            if (isMobileWallet) return true
            val existingTail = SimIdentityUtils.normalizeAccountTail(existingAccount.accountDigitsMasked)
            if (normTail.isBlank() || existingTail.isBlank() || existingTail == normTail) {
                return true
            }
            val candidates = detectedAccountCandidateDao.findCandidatesForSenderAndSim(accountKey, simProfileId)
            return candidates.any { cand ->
                cand.status == DetectedAccountCandidateEntity.STATUS_ADDED &&
                    (SimIdentityUtils.normalizeAccountTail(cand.maskedAccountTail) == normTail ||
                        cand.maskedAccountTail.isBlank())
            }
        }
        val candidates = detectedAccountCandidateDao.findCandidatesForSenderAndSim(accountKey, simProfileId)
        if (candidates.any { cand ->
                cand.status == DetectedAccountCandidateEntity.STATUS_ADDED &&
                    (normTail.isBlank() ||
                        cand.maskedAccountTail.isBlank() ||
                        SimIdentityUtils.normalizeAccountTail(cand.maskedAccountTail) == normTail)
            }
        ) {
            return true
        }
        if (autoAllowCoreBuiltIns && SmsBankSender.entries.any { it.name.equals(accountKey, ignoreCase = true) }) {
            return true
        }
        return txsCache.any { tx ->
            tx.simProfileId == simProfileId &&
                tx.source == TransactionSource.SMS &&
                (tx.accountKey.equals(accountKey, ignoreCase = true) ||
                    tx.paymentMethod.equals(displayName, ignoreCase = true) ||
                    tx.paymentMethod.equals(accountKey, ignoreCase = true))
        }
    }

    suspend fun isAccountConfirmedOnSim(
        simProfileId: Long,
        accountKey: String,
        displayName: String,
        maskedTail: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val accounts = simAccountDao.getAccountsForProfileSnapshot(simProfileId)
        val txs = transactionDao.getAllTransactionsForBackupSnapshot()
        isAccountConfirmedOnSimInTx(
            simProfileId = simProfileId,
            accountKey = accountKey,
            displayName = displayName,
            maskedTail = SimIdentityUtils.normalizeAccountTail(maskedTail),
            accountsCache = accounts,
            txsCache = txs
        )
    }

    suspend fun isSenderIgnoredForSim(
        senderKey: String,
        simProfileId: Long,
        maskedAccountTail: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val normTail = SimIdentityUtils.normalizeAccountTail(maskedAccountTail)
        ignoredSenderDao.isSenderIgnoredForSim(senderKey, simProfileId, normTail)
    }

    data class RegisteredAccountImportResult(
        val account: RegisteredAccountEntity,
        val importedMovementsCount: Int
    )

    data class RecordedCandidateResult(
        val candidate: DetectedAccountCandidateEntity,
        val isNewlyDiscovered: Boolean
    )

    suspend fun recordCandidateForUnconfirmedAccount(
        senderKey: String,
        rawSender: String,
        suggestedName: String,
        maskedAccountTail: String,
        cleanSnippet: String,
        detectedBalance: Double?,
        detectedAmount: Double?,
        isIncoming: Boolean?,
        confidenceScore: Int,
        timestampMillis: Long,
        simProfileId: Long
    ): RecordedCandidateResult? = withContext(Dispatchers.IO) {
        database.withTransaction {
            recordCandidateInTx(
                senderKey = senderKey,
                rawSender = rawSender,
                suggestedName = suggestedName,
                maskedAccountTail = maskedAccountTail,
                cleanSnippet = cleanSnippet,
                detectedBalance = detectedBalance,
                detectedAmount = detectedAmount,
                isIncoming = isIncoming,
                confidenceScore = confidenceScore,
                timestampMillis = timestampMillis,
                simProfileId = simProfileId
            )
        }
    }

    private suspend fun recordCandidateInTx(
        senderKey: String,
        rawSender: String,
        suggestedName: String,
        maskedAccountTail: String,
        cleanSnippet: String,
        detectedBalance: Double?,
        detectedAmount: Double?,
        isIncoming: Boolean?,
        confidenceScore: Int,
        timestampMillis: Long,
        simProfileId: Long
    ): RecordedCandidateResult? {
        val normTail = SimIdentityUtils.normalizeAccountTail(maskedAccountTail)
        if (ignoredSenderDao.isSenderIgnoredForSim(senderKey, simProfileId, normTail)) {
            return null
        }
        val candidatesForSender = detectedAccountCandidateDao.findCandidatesForSenderAndSim(
            senderKey = senderKey,
            simProfileId = simProfileId
        )
        val existing = candidatesForSender.firstOrNull {
            SimIdentityUtils.normalizeAccountTail(it.maskedAccountTail) == normTail
        } ?: if (normTail.isBlank()) {
            candidatesForSender.firstOrNull()
        } else {
            candidatesForSender.firstOrNull { it.maskedAccountTail.isBlank() }
        }

        if (existing?.status == DetectedAccountCandidateEntity.STATUS_ADDED ||
            existing?.status == DetectedAccountCandidateEntity.STATUS_IGNORED ||
            existing?.status == DetectedAccountCandidateEntity.STATUS_LATER
        ) {
            return null
        }
        val now = System.currentTimeMillis()
        return if (existing == null) {
            val toInsert = DetectedAccountCandidateEntity(
                senderKey = senderKey,
                rawSender = rawSender.ifBlank { senderKey },
                suggestedName = suggestedName.ifBlank { senderKey },
                maskedAccountTail = normTail,
                sampleSnippet = cleanSnippet,
                detectedBalance = detectedBalance,
                detectedAmount = detectedAmount,
                isIncoming = isIncoming,
                confidenceScore = confidenceScore,
                latestSmsDateMillis = timestampMillis,
                simProfileId = simProfileId,
                status = DetectedAccountCandidateEntity.STATUS_PENDING,
                createdAt = now,
                updatedAt = now
            )
            val savedId = detectedAccountCandidateDao.upsertCandidate(toInsert)
            RecordedCandidateResult(toInsert.copy(id = savedId), isNewlyDiscovered = true)
        } else {
            val useIncomingDate = timestampMillis >= existing.latestSmsDateMillis
            val existingNormTail = SimIdentityUtils.normalizeAccountTail(existing.maskedAccountTail)
            val mergedTail = existingNormTail.ifBlank { normTail }
            val updated = existing.copy(
                rawSender = rawSender.ifBlank { existing.rawSender },
                suggestedName = existing.suggestedName.ifBlank { suggestedName },
                maskedAccountTail = mergedTail,
                sampleSnippet = if (useIncomingDate && cleanSnippet.isNotBlank()) cleanSnippet else existing.sampleSnippet,
                detectedBalance = if (useIncomingDate) (detectedBalance ?: existing.detectedBalance) else (existing.detectedBalance ?: detectedBalance),
                detectedAmount = if (useIncomingDate) (detectedAmount ?: existing.detectedAmount) else (existing.detectedAmount ?: detectedAmount),
                isIncoming = if (useIncomingDate) (isIncoming ?: existing.isIncoming) else (existing.isIncoming ?: isIncoming),
                confidenceScore = maxOf(existing.confidenceScore, confidenceScore),
                latestSmsDateMillis = maxOf(existing.latestSmsDateMillis, timestampMillis),
                status = DetectedAccountCandidateEntity.STATUS_PENDING,
                updatedAt = now
            )
            detectedAccountCandidateDao.upsertCandidate(updated)
            RecordedCandidateResult(updated, isNewlyDiscovered = false)
        }
    }

    /**
     * Cleans up stale/false pending account candidates from earlier versions (e.g. v1.1.4 candidates
     * created from recipient/package phone tails on already-imported Telebirr/CBE/Awash accounts),
     * normalizes stored tails, and merges duplicate pending candidates per (senderKey, tail, SIM).
     */
    suspend fun cleanupAndMergeDuplicateCandidatesOnUpgrade(): Int = withContext(Dispatchers.IO) {
        database.withTransaction {
            var removedCount = 0
            val allAccounts = simAccountDao.getAllSimAccountsSnapshot()
            for (acc in allAccounts) {
                val norm = SimIdentityUtils.normalizeAccountTail(acc.accountDigitsMasked)
                if (norm != acc.accountDigitsMasked) {
                    simAccountDao.upsertSimAccount(acc.copy(accountDigitsMasked = norm))
                }
            }
            val refreshedAccounts = simAccountDao.getAllSimAccountsSnapshot()
            val allCandidates = detectedAccountCandidateDao.getAllCandidatesSnapshot()
            val seenPendingByKey = linkedMapOf<Triple<String, String, Long>, DetectedAccountCandidateEntity>()

            for (cand in allCandidates) {
                val normTail = SimIdentityUtils.normalizeAccountTail(cand.maskedAccountTail)
                if (cand.status != DetectedAccountCandidateEntity.STATUS_PENDING) {
                    if (normTail != cand.maskedAccountTail) {
                        val collision = detectedAccountCandidateDao.findCandidate(cand.senderKey, normTail, cand.simProfileId)
                        if (collision != null && collision.id != cand.id) {
                            detectedAccountCandidateDao.deleteById(cand.id)
                            removedCount++
                        } else {
                            detectedAccountCandidateDao.upsertCandidate(cand.copy(maskedAccountTail = normTail))
                        }
                    }
                    continue
                }

                if (ignoredSenderDao.isSenderIgnoredForSim(cand.senderKey, cand.simProfileId, normTail)) {
                    detectedAccountCandidateDao.deleteById(cand.id)
                    removedCount++
                    continue
                }

                val existingAcc = refreshedAccounts.firstOrNull {
                    it.simProfileId == cand.simProfileId && it.senderName.equals(cand.senderKey, ignoreCase = true)
                }
                val builtIn = SmsBankSender.entries.firstOrNull { it.name.equals(cand.senderKey, ignoreCase = true) }
                val isMobileWallet = builtIn == SmsBankSender.TELEBIRR ||
                    ProviderRegistry.findByKey(cand.senderKey)?.iconKey == "wallet"

                val isFalseCandidate = when {
                    existingAcc != null && isMobileWallet -> true
                    existingAcc != null -> {
                        val accTail = SimIdentityUtils.normalizeAccountTail(existingAcc.accountDigitsMasked)
                        val realTailFromSnippet = SimIdentityUtils.normalizeAccountTail(
                            SimIdentityUtils.extractMaskedAccountFingerprint(builtIn, cand.sampleSnippet)
                        )
                        normTail.isBlank() ||
                            accTail.isBlank() ||
                            normTail == accTail ||
                            realTailFromSnippet.isBlank()
                    }
                    else -> false
                }

                if (isFalseCandidate) {
                    detectedAccountCandidateDao.deleteById(cand.id)
                    removedCount++
                    continue
                }

                val dedupeKey = Triple(cand.senderKey.uppercase(Locale.US), normTail, cand.simProfileId)
                val kept = seenPendingByKey[dedupeKey]
                if (kept != null) {
                    detectedAccountCandidateDao.deleteById(cand.id)
                    removedCount++
                } else {
                    val normalizedCand = if (normTail != cand.maskedAccountTail) {
                        cand.copy(maskedAccountTail = normTail).also {
                            detectedAccountCandidateDao.upsertCandidate(it)
                        }
                    } else {
                        cand
                    }
                    seenPendingByKey[dedupeKey] = normalizedCand
                }
            }
            removedCount
        }
    }

    suspend fun recordUnknownBankCandidateIfQualified(
        rawSender: String?,
        body: String?,
        timestampMillis: Long,
        explicitSimProfileId: Long? = null,
        subscriptionId: Int? = null,
        simSlotIndex: Int? = null,
        carrierName: String? = null,
        maskedNumber: String? = null
    ): DetectedAccountCandidateEntity? = withContext(Dispatchers.IO) {
        if (LocalSmsTransactionParser.matchAllowlistedSender(rawSender) != null) return@withContext null
        val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        if (LocalSmsTransactionParser.matchRegisteredCustomSender(rawSender, customSpecs) != null) {
            return@withContext null
        }
        val inspection = UnknownBankDetector.inspect(rawSender, body)
        if (!inspection.qualifies) return@withContext null

        database.withTransaction {
            val simProfile = explicitSimProfileId?.let { simProfileDao.getSimProfileById(it) }
                ?: resolveSimProfileForSmsInTx(
                    subscriptionId = subscriptionId,
                    slotIndex = simSlotIndex,
                    carrierName = carrierName,
                    maskedNumber = maskedNumber,
                    smsFingerprintMasked = inspection.maskedAccountTail,
                    accountKey = inspection.senderKey
                )

            val normTail = SimIdentityUtils.normalizeAccountTail(inspection.maskedAccountTail)
            if (ignoredSenderDao.isSenderIgnoredForSim(inspection.senderKey, simProfile.id, normTail)) {
                return@withTransaction null
            }

            recordCandidateInTx(
                senderKey = inspection.senderKey,
                rawSender = inspection.rawSender,
                suggestedName = inspection.suggestedDisplayName,
                maskedAccountTail = normTail,
                cleanSnippet = inspection.cleanSnippet,
                detectedBalance = inspection.detectedBalance,
                detectedAmount = inspection.detectedAmount,
                isIncoming = inspection.isIncoming,
                confidenceScore = inspection.confidenceScore,
                timestampMillis = timestampMillis,
                simProfileId = simProfile.id
            )?.candidate
        }
    }

    suspend fun ignoreCandidateSender(candidate: DetectedAccountCandidateEntity) =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val normTail = SimIdentityUtils.normalizeAccountTail(candidate.maskedAccountTail)
                ignoredSenderDao.upsertIgnoredSender(
                    IgnoredSenderEntity(
                        senderKey = candidate.senderKey,
                        rawSender = candidate.rawSender,
                        displayLabel = candidate.suggestedName.ifBlank { candidate.rawSender },
                        maskedAccountTail = normTail,
                        simProfileId = candidate.simProfileId,
                        createdAt = System.currentTimeMillis()
                    )
                )
                detectedAccountCandidateDao.deleteForSimAndSenderKey(candidate.simProfileId, candidate.senderKey)
            }
        }

    suspend fun allowIgnoredSenderAgain(senderKey: String) = withContext(Dispatchers.IO) {
        ignoredSenderDao.deleteBySenderKey(senderKey)
    }

    suspend fun allowIgnoredSenderAgainById(id: Long) = withContext(Dispatchers.IO) {
        ignoredSenderDao.deleteById(id)
    }

    suspend fun importDetectedAccountCandidate(
        candidate: DetectedAccountCandidateEntity,
        customName: String,
        iconKey: String,
        colorHex: Long,
        inboxMessages: List<RawSmsMessage>,
        targetSimProfileId: Long? = null
    ): Result<RegisteredAccountImportResult> = withContext(Dispatchers.IO) {
        val isBuiltInOrRegistry = ProviderRegistry.findByKey(candidate.senderKey) != null ||
            runCatching { SmsBankSender.valueOf(candidate.senderKey) }.getOrNull() != null
        if (!isBuiltInOrRegistry) {
            return@withContext registerCustomAccountAndImport(
                candidate = candidate,
                customName = customName,
                rawSender = candidate.rawSender,
                iconKey = iconKey,
                colorHex = colorHex,
                inboxMessages = inboxMessages,
                fallbackSimProfileId = targetSimProfileId ?: candidate.simProfileId
            )
        }

        runCatching {
            ensureMainSimProfile()
            ensureDefaultCategories()

            val effectiveSimId = targetSimProfileId ?: candidate.simProfileId
            val displayLabel = SimIdentityUtils.scrubRawNumbers(customName).trim()
                .ifBlank { candidate.suggestedName }
                .ifBlank { ProviderRegistry.findByKey(candidate.senderKey)?.shortLabel ?: candidate.senderKey }
            val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }

            database.withTransaction {
                ignoredSenderDao.deleteBySenderKey(candidate.senderKey)
                val now = System.currentTimeMillis()
                val existingOnTarget = detectedAccountCandidateDao.findCandidate(
                    senderKey = candidate.senderKey,
                    maskedAccountTail = candidate.maskedAccountTail,
                    simProfileId = effectiveSimId
                )
                detectedAccountCandidateDao.upsertCandidate(
                    (existingOnTarget ?: candidate).copy(
                        id = existingOnTarget?.id ?: if (effectiveSimId == candidate.simProfileId) candidate.id else 0L,
                        simProfileId = effectiveSimId,
                        suggestedName = displayLabel,
                        status = DetectedAccountCandidateEntity.STATUS_ADDED,
                        updatedAt = now
                    )
                )
                if (effectiveSimId != candidate.simProfileId) {
                    detectedAccountCandidateDao.deleteForSimAndSenderKey(candidate.simProfileId, candidate.senderKey)
                }
            }

            val movementsToImport = mutableListOf<ParsedSmsMovement>()
            var latestBal: DetectedAccountBalance? = null

            for (msg in inboxMessages.sortedByDescending { it.dateEpochMillis }) {
                val bal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                    rawSender = msg.address,
                    body = msg.body,
                    timestampMillis = msg.dateEpochMillis,
                    customAccounts = customSpecs,
                    subscriptionId = msg.subscriptionId,
                    simSlotIndex = msg.simSlotIndex
                )
                val mov = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                    rawSender = msg.address,
                    body = msg.body,
                    timestampMillis = msg.dateEpochMillis,
                    customAccounts = customSpecs,
                    subscriptionId = msg.subscriptionId,
                    simSlotIndex = msg.simSlotIndex
                )
                val matchedKey = bal?.canonicalAccountKey ?: mov?.canonicalAccountKey ?: continue
                if (!matchedKey.equals(candidate.senderKey, ignoreCase = true)) continue

                val msgFp = bal?.simFingerprintMasked ?: mov?.simFingerprintMasked ?: msg.simFingerprintMasked
                val tailOk = candidate.maskedAccountTail.isBlank() ||
                    msgFp.isNullOrBlank() ||
                    msgFp == candidate.maskedAccountTail
                if (!tailOk) continue

                val resolvedProfile = resolveSimProfileForSms(
                    subscriptionId = msg.subscriptionId,
                    slotIndex = msg.simSlotIndex,
                    smsFingerprintMasked = msgFp
                )
                val simMatches = resolvedProfile.id == effectiveSimId ||
                    (msg.subscriptionId == null && resolvedProfile.isUnknownBucket)
                if (!simMatches && targetSimProfileId == null) continue

                if (bal != null && (latestBal == null || bal.dateEpochMillis > latestBal!!.dateEpochMillis)) {
                    latestBal = bal.copy(simProfileId = effectiveSimId)
                }
                if (mov != null) {
                    movementsToImport.add(mov)
                }
            }

            database.withTransaction {
                val hasExplicit = latestBal != null || candidate.detectedBalance != null
                val balToSave = latestBal ?: run {
                    val regSpec = ProviderRegistry.findByKey(candidate.senderKey)
                    val initialBal = candidate.detectedBalance ?: 0.0
                    DetectedAccountBalance(
                        sender = regSpec?.builtInSender ?: SmsBankSender.CBE,
                        balance = initialBal,
                        dateEpochMillis = candidate.latestSmsDateMillis,
                        snippet = candidate.sampleSnippet,
                        reason = "",
                        simProfileId = effectiveSimId,
                        simFingerprintMasked = candidate.maskedAccountTail.takeIf { it.isNotBlank() },
                        customAccountKey = if (regSpec?.builtInSender == null) candidate.senderKey else null,
                        customDisplayName = if (regSpec?.builtInSender == null) displayLabel else null,
                        customIconKey = regSpec?.iconKey ?: iconKey,
                        customColorHex = regSpec?.colorHex ?: colorHex,
                        balanceMessageDateMillis = candidate.latestSmsDateMillis
                    )
                }
                upsertSimAccountInTx(
                    simProfileId = effectiveSimId,
                    detected = balToSave,
                    isExplicitBalance = hasExplicit
                )
            }

            val importedCount = importSmsMovements(
                movements = movementsToImport,
                isLiveSms = false,
                explicitSimProfileId = effectiveSimId
            )

            RegisteredAccountImportResult(
                account = RegisteredAccountEntity(
                    accountKey = candidate.senderKey,
                    displayName = displayLabel,
                    senderPatterns = candidate.rawSender,
                    iconKey = iconKey,
                    colorHex = colorHex
                ),
                importedMovementsCount = importedCount
            )
        }
    }

    suspend fun registerCustomAccountAndImport(
        candidate: DetectedAccountCandidateEntity?,
        customName: String,
        rawSender: String,
        iconKey: String,
        colorHex: Long,
        inboxMessages: List<RawSmsMessage>,
        fallbackSimProfileId: Long? = null
    ): Result<RegisteredAccountImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureMainSimProfile()
            ensureDefaultCategories()

            val effectiveRawSender = (candidate?.rawSender ?: rawSender).trim()
            val cleanDisplayName = SimIdentityUtils.scrubRawNumbers(customName)
                .trim()
                .takeIf { it.isNotEmpty() && !ReasonCategoryClassifier.isGreetingCategoryOrReason(it) }
                ?: candidate?.suggestedName?.takeIf { it.isNotBlank() }
                ?: UnknownBankDetector.suggestDisplayName(effectiveRawSender)
            val accountKey = candidate?.senderKey?.takeIf { it.isNotBlank() }
                ?: UnknownBankDetector.normalizeSenderKey(effectiveRawSender)
            require(accountKey.isNotEmpty()) { "Account sender key cannot be empty." }

            val patternTokens = linkedSetOf<String>()
            if (effectiveRawSender.isNotBlank()) patternTokens.add(effectiveRawSender)
            val normPat = UnknownBankDetector.normalizeRawSenderPattern(effectiveRawSender)
            if (normPat.isNotBlank()) patternTokens.add(normPat)
            val patternsJoined = patternTokens.joinToString("|")

            val savedEntity = database.withTransaction {
                val existing = registeredAccountDao.findByAccountKey(accountKey)
                val mergedPatterns = buildSet {
                    existing?.patternsList()?.forEach { add(it) }
                    addAll(patternTokens)
                }.joinToString("|")
                val toSave = RegisteredAccountEntity(
                    id = existing?.id ?: 0L,
                    accountKey = accountKey,
                    displayName = cleanDisplayName,
                    senderPatterns = mergedPatterns.ifBlank { patternsJoined.ifBlank { cleanDisplayName } },
                    iconKey = iconKey.ifBlank { existing?.iconKey ?: "bank" },
                    colorHex = colorHex,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                val insertedId = registeredAccountDao.upsertRegisteredAccount(toSave)
                ignoredSenderDao.deleteBySenderKey(accountKey)
                if (candidate != null) {
                    detectedAccountCandidateDao.upsertCandidate(
                        candidate.copy(
                            status = DetectedAccountCandidateEntity.STATUS_ADDED,
                            simProfileId = fallbackSimProfileId ?: candidate.simProfileId,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    detectedAccountCandidateDao.deleteBySenderKey(accountKey)
                }
                toSave.copy(id = existing?.id ?: insertedId)
            }

            val specList = listOf(savedEntity.toMatchSpec())
            val matchingMsgs = inboxMessages.filter { msg ->
                LocalSmsTransactionParser.matchRegisteredCustomSender(msg.address, specList) != null
            }

            val movementsBySim = linkedMapOf<Long, MutableList<ParsedSmsMovement>>()
            val latestBalancesBySim = linkedMapOf<Long, DetectedAccountBalance>()
            val sortedDesc = matchingMsgs.sortedByDescending { it.dateEpochMillis }

            database.withTransaction {
                for (msg in sortedDesc) {
                    val bal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                        rawSender = msg.address,
                        body = msg.body,
                        timestampMillis = msg.dateEpochMillis,
                        customAccounts = specList,
                        subscriptionId = msg.subscriptionId,
                        simSlotIndex = msg.simSlotIndex
                    )
                    val mov = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                        rawSender = msg.address,
                        body = msg.body,
                        timestampMillis = msg.dateEpochMillis,
                        customAccounts = specList,
                        subscriptionId = msg.subscriptionId,
                        simSlotIndex = msg.simSlotIndex
                    )
                    if (bal == null && mov == null) continue

                    val fingerprint = bal?.simFingerprintMasked ?: mov?.simFingerprintMasked ?: msg.simFingerprintMasked
                    val simProfile = if (msg.subscriptionId == null && fallbackSimProfileId != null) {
                        val resolved = resolveSimProfileForSmsInTx(
                            subscriptionId = null,
                            slotIndex = msg.simSlotIndex,
                            carrierName = null,
                            maskedNumber = null,
                            smsFingerprintMasked = fingerprint,
                            accountKey = accountKey
                        )
                        if (resolved.isUnknownBucket) {
                            simProfileDao.getSimProfileById(fallbackSimProfileId) ?: resolved
                        } else {
                            resolved
                        }
                    } else {
                        resolveSimProfileForSmsInTx(
                            subscriptionId = msg.subscriptionId,
                            slotIndex = msg.simSlotIndex,
                            carrierName = null,
                            maskedNumber = null,
                            smsFingerprintMasked = fingerprint,
                            accountKey = accountKey
                        )
                    }

                    val prevBal = latestBalancesBySim[simProfile.id]
                    if (bal != null && (prevBal == null || bal.dateEpochMillis > prevBal.dateEpochMillis)) {
                        latestBalancesBySim[simProfile.id] = bal.copy(simProfileId = simProfile.id)
                    }
                    if (mov != null) {
                        movementsBySim.getOrPut(simProfile.id) { mutableListOf() }.add(mov)
                    }
                }

                // Ensure the newly added account creates a Home card on the candidate's SIM even if only a movement alert existed
                val targetSimId = fallbackSimProfileId ?: candidate?.simProfileId ?: ensureMainSimInTx().id
                if (latestBalancesBySim.isEmpty() && candidate != null) {
                    val initialBal = candidate.detectedBalance ?: 0.0
                    upsertSimAccountInTx(
                        simProfileId = targetSimId,
                        detected = DetectedAccountBalance(
                            sender = SmsBankSender.CBE,
                            balance = initialBal,
                            dateEpochMillis = candidate.latestSmsDateMillis,
                            snippet = candidate.sampleSnippet,
                            reason = "",
                            simProfileId = targetSimId,
                            simFingerprintMasked = candidate.maskedAccountTail.takeIf { it.isNotBlank() },
                            customAccountKey = savedEntity.accountKey,
                            customDisplayName = savedEntity.displayName,
                            customIconKey = savedEntity.iconKey,
                            customColorHex = savedEntity.colorHex,
                            balanceMessageDateMillis = candidate.latestSmsDateMillis
                        ),
                        isExplicitBalance = candidate.detectedBalance != null
                    )
                } else {
                    latestBalancesBySim.forEach { (simId, bal) ->
                        upsertSimAccountInTx(simId, bal, isExplicitBalance = true)
                    }
                }
            }

            var importedCount = 0
            movementsBySim.forEach { (simId, movs) ->
                importedCount += importSmsMovements(
                    movements = movs,
                    isLiveSms = false,
                    explicitSimProfileId = simId
                )
            }
            RegisteredAccountImportResult(
                account = savedEntity,
                importedMovementsCount = importedCount
            )
        }
    }

    suspend fun importInboxScanResults(
        messages: List<RawSmsMessage>,
        isUserTriggered: Boolean = false
    ): Int = scanAndImportInbox(messages, isUserTriggered).importedCount

    data class InboxImportResult(
        val importedCount: Int,
        val historyBySim: Map<Long, ParsedAccountHistory>,
        val foundCountsByProvider: Map<String, Int> = emptyMap(),
        val importedCountsByProvider: Map<String, Int> = emptyMap(),
        val newlyCreatedCandidates: List<DetectedAccountCandidateEntity> = emptyList(),
        val parsedMessageCount: Int = 0,
        val scanError: String? = null
    )

    suspend fun repairAccountBalancesFromInbox(
        messages: List<RawSmsMessage>
    ): InboxImportResult = scanAndImportInbox(
        messages = messages,
        isUserTriggered = true,
        isAuthoritativeFullScan = true,
        sinceEpochMillis = null
    )

    suspend fun scanAndImportInbox(
        messages: List<RawSmsMessage>,
        isUserTriggered: Boolean = false,
        isAuthoritativeFullScan: Boolean = false,
        sinceEpochMillis: Long? = null
    ): InboxImportResult = withContext(Dispatchers.IO) {
        val messagesToProcess = if (sinceEpochMillis != null && sinceEpochMillis > 0L) {
            messages.filter { it.dateEpochMillis >= sinceEpochMillis }
        } else {
            messages
        }
        if (messagesToProcess.isEmpty()) {
            return@withContext InboxImportResult(
                importedCount = 0,
                historyBySim = emptyMap(),
                parsedMessageCount = 0
            )
        }
        ensureMainSimProfile()
        ensureDefaultCategories()

        val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        val confirmedSimIds = linkedSetOf<Long>()
        val confirmedMovementsBySim = linkedMapOf<Long, MutableList<ParsedSmsMovement>>()
        val balancePointsBySim = linkedMapOf<Long, MutableList<AccountBalancePoint>>()
        val latestBalancesBySimKey = linkedMapOf<Pair<Long, String>, Pair<Long, DetectedAccountBalance>>()
        val foundCountsByProvider = linkedMapOf<String, Int>()
        val importedCountsByProvider = linkedMapOf<String, Int>()
        val newlyCreatedCandidates = mutableListOf<DetectedAccountCandidateEntity>()

        data class PendingCandidateDraft(
            val senderKey: String,
            val rawSender: String,
            val suggestedName: String,
            val maskedTail: String,
            val cleanSnippet: String,
            val balance: Double?,
            val amount: Double?,
            val isIncoming: Boolean?,
            val confidence: Int,
            val dateEpochMillis: Long,
            val simId: Long
        )
        val pendingDrafts = mutableListOf<PendingCandidateDraft>()

        database.withTransaction {
            val existingAccounts = simAccountDao.getAllSimAccountsSnapshot()
            val existingTxs = transactionDao.getAllTransactionsForBackupSnapshot()

            for (msg in messagesToProcess.sortedByDescending { it.dateEpochMillis }) {
                try {
                    val detectedBal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                        rawSender = msg.address,
                        body = msg.body,
                        timestampMillis = msg.dateEpochMillis,
                        customAccounts = customSpecs,
                        subscriptionId = msg.subscriptionId,
                        simSlotIndex = msg.simSlotIndex
                    )
                    val parsedMov = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                        rawSender = msg.address,
                        body = msg.body,
                        timestampMillis = msg.dateEpochMillis,
                        customAccounts = customSpecs,
                        subscriptionId = msg.subscriptionId,
                        simSlotIndex = msg.simSlotIndex
                    )

                    if (detectedBal == null && parsedMov == null) {
                        if (LocalSmsTransactionParser.matchAllowlistedSender(msg.address) == null &&
                            LocalSmsTransactionParser.matchRegisteredCustomSender(msg.address, customSpecs) == null
                        ) {
                            val inspection = UnknownBankDetector.inspect(msg.address, msg.body)
                            if (inspection.qualifies) {
                                val simProfile = resolveSimProfileForSmsInTx(
                                    subscriptionId = msg.subscriptionId,
                                    slotIndex = msg.simSlotIndex,
                                    carrierName = null,
                                    maskedNumber = null,
                                    smsFingerprintMasked = inspection.maskedAccountTail,
                                    accountKey = inspection.senderKey
                                )
                                if (!ignoredSenderDao.isSenderIgnoredForSim(inspection.senderKey, simProfile.id, inspection.maskedAccountTail)) {
                                    foundCountsByProvider[inspection.suggestedDisplayName] =
                                        (foundCountsByProvider[inspection.suggestedDisplayName] ?: 0) + 1
                                    pendingDrafts.add(
                                        PendingCandidateDraft(
                                            senderKey = inspection.senderKey,
                                            rawSender = inspection.rawSender,
                                            suggestedName = inspection.suggestedDisplayName,
                                            maskedTail = inspection.maskedAccountTail,
                                            cleanSnippet = inspection.cleanSnippet,
                                            balance = inspection.detectedBalance,
                                            amount = inspection.detectedAmount,
                                            isIncoming = inspection.isIncoming,
                                            confidence = inspection.confidenceScore,
                                            dateEpochMillis = msg.dateEpochMillis,
                                            simId = simProfile.id
                                        )
                                    )
                                }
                            }
                        }
                        continue
                    }

                    val accountKey = detectedBal?.canonicalAccountKey ?: parsedMov!!.canonicalAccountKey
                    val displayName = detectedBal?.accountDisplayName ?: parsedMov!!.accountDisplayName
                    val fingerprint = SimIdentityUtils.normalizeAccountTail(
                        detectedBal?.simFingerprintMasked
                            ?: parsedMov?.simFingerprintMasked
                            ?: msg.simFingerprintMasked
                    )

                    val simProfile = resolveSimProfileForSmsInTx(
                        subscriptionId = msg.subscriptionId,
                        slotIndex = msg.simSlotIndex,
                        carrierName = null,
                        maskedNumber = null,
                        smsFingerprintMasked = fingerprint.ifBlank { null },
                        accountKey = accountKey
                    )

                    if (ignoredSenderDao.isSenderIgnoredForSim(accountKey, simProfile.id, fingerprint)) {
                        continue
                    }

                    foundCountsByProvider[displayName] = (foundCountsByProvider[displayName] ?: 0) + 1

                    val isConfirmed = isAccountConfirmedOnSimInTx(
                        simProfileId = simProfile.id,
                        accountKey = accountKey,
                        displayName = displayName,
                        maskedTail = fingerprint,
                        accountsCache = existingAccounts,
                        txsCache = existingTxs
                    )

                    if (!isConfirmed) {
                        val snippet = SimIdentityUtils.scrubRawNumbers(msg.body?.take(140) ?: "")
                        val effectiveDate = detectedBal?.dateEpochMillis
                            ?: parsedMov?.dateEpochMillis
                            ?: msg.dateEpochMillis
                        pendingDrafts.add(
                            PendingCandidateDraft(
                                senderKey = accountKey,
                                rawSender = msg.address?.trim().orEmpty().ifBlank { displayName },
                                suggestedName = displayName,
                                maskedTail = fingerprint,
                                cleanSnippet = snippet,
                                balance = detectedBal?.balance,
                                amount = parsedMov?.amount,
                                isIncoming = parsedMov?.isIncoming,
                                confidence = 100,
                                dateEpochMillis = effectiveDate,
                                simId = simProfile.id
                            )
                        )
                        continue
                    }

                    confirmedSimIds.add(simProfile.id)
                    if (detectedBal != null) {
                        val key = simProfile.id to detectedBal.canonicalAccountKey
                        val prev = latestBalancesBySimKey[key]?.second
                        if (prev == null || detectedBal.dateEpochMillis > prev.dateEpochMillis) {
                            latestBalancesBySimKey[key] = simProfile.id to detectedBal.copy(simProfileId = simProfile.id)
                        }
                        balancePointsBySim.getOrPut(simProfile.id) { mutableListOf() }.add(
                            AccountBalancePoint(
                                sender = detectedBal.sender,
                                balance = detectedBal.balance,
                                dateEpochMillis = detectedBal.dateEpochMillis,
                                reason = detectedBal.reason,
                                subscriptionId = detectedBal.subscriptionId,
                                simSlotIndex = detectedBal.simSlotIndex,
                                simFingerprintMasked = detectedBal.simFingerprintMasked,
                                customAccountKey = detectedBal.customAccountKey,
                                customDisplayName = detectedBal.customDisplayName
                            )
                        )
                    }
                    if (parsedMov != null) {
                        confirmedMovementsBySim.getOrPut(simProfile.id) { mutableListOf() }.add(parsedMov)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Isolate unexpected malformed SMS row so valid inbox messages still import safely
                }
            }

            if (latestBalancesBySimKey.isNotEmpty()) {
                val approvedSmsBySim = existingTxs
                    .filter { it.isApproved && it.source == TransactionSource.SMS }
                    .groupBy { it.simProfileId }
                latestBalancesBySimKey.values.forEach { (simId, bal) ->
                    upsertSimAccountInTx(
                        simProfileId = simId,
                        detected = bal,
                        isExplicitBalance = true,
                        forceReplaceAnchor = isAuthoritativeFullScan,
                        prefetchedSmsTxs = approvedSmsBySim[simId].orEmpty()
                    )
                }
            }

            val seenCandidateKeys = mutableSetOf<Triple<String, String, Long>>()
            for (draft in pendingDrafts) {
                val normDraftTail = SimIdentityUtils.normalizeAccountTail(draft.maskedTail)
                val dedupe = Triple(draft.senderKey.uppercase(Locale.US), normDraftTail, draft.simId)
                if (!seenCandidateKeys.add(dedupe)) continue
                val recorded = recordCandidateInTx(
                    senderKey = draft.senderKey,
                    rawSender = draft.rawSender,
                    suggestedName = draft.suggestedName,
                    maskedAccountTail = normDraftTail,
                    cleanSnippet = draft.cleanSnippet,
                    detectedBalance = draft.balance,
                    detectedAmount = draft.amount,
                    isIncoming = draft.isIncoming,
                    confidenceScore = draft.confidence,
                    timestampMillis = draft.dateEpochMillis,
                    simProfileId = draft.simId
                )
                if (recorded != null && recorded.isNewlyDiscovered) {
                    newlyCreatedCandidates.add(recorded.candidate)
                    val simProfile = simProfileDao.getSimProfileById(draft.simId)
                    val simTag = SimIdentityUtils.scrubRawNumbers(simProfile?.name ?: "SIM")
                    notificationDao.insertNotification(
                        NotificationEntity(
                            title = "New account detected: ${draft.suggestedName}",
                            message = "[$simTag] Tap to import ${draft.suggestedName}${normDraftTail.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}.",
                            type = "ACCOUNT",
                            dedupeKey = "new_acct_${draft.simId}_${draft.senderKey}_${normDraftTail}",
                            timestamp = System.currentTimeMillis(),
                            simProfileId = draft.simId
                        )
                    )
                }
            }
        }

        // Assemble per-SIM history directly from the single pass above (no redundant re-parse!)
        val historyBySim = linkedMapOf<Long, ParsedAccountHistory>()
        var importedCount = 0
        for (simId in confirmedSimIds) {
            val simLatest = latestBalancesBySimKey.entries
                .filter { it.key.first == simId }
                .map { it.value.second }
            val simPoints = balancePointsBySim[simId].orEmpty().sortedBy { it.dateEpochMillis }
            val builtInHistory = simPoints.filter { it.customAccountKey == null }.groupBy { it.sender }
            val customHistory = simPoints.filter { it.customAccountKey != null }.groupBy { it.canonicalAccountKey }
            val movsForSim = confirmedMovementsBySim[simId].orEmpty().sortedByDescending { it.dateEpochMillis }
            val builtInMovs = movsForSim.filter { it.customAccountKey == null }.groupBy { it.sender }.mapValues { (_, list) ->
                list.map {
                    AccountMovement(
                        sender = it.sender,
                        amount = it.amount,
                        isIncoming = it.isIncoming,
                        dateEpochMillis = it.dateEpochMillis,
                        reason = it.reason,
                        referenceId = it.referenceId,
                        dedupeKey = it.dedupeKey,
                        subscriptionId = it.subscriptionId,
                        simSlotIndex = it.simSlotIndex,
                        simFingerprintMasked = it.simFingerprintMasked,
                        counterpartyBank = it.counterpartyBank,
                        customAccountKey = it.customAccountKey,
                        customDisplayName = it.customDisplayName
                    )
                }
            }
            val customMovs = movsForSim.filter { it.customAccountKey != null }.groupBy { it.canonicalAccountKey }.mapValues { (_, list) ->
                list.map {
                    AccountMovement(
                        sender = it.sender,
                        amount = it.amount,
                        isIncoming = it.isIncoming,
                        dateEpochMillis = it.dateEpochMillis,
                        reason = it.reason,
                        referenceId = it.referenceId,
                        dedupeKey = it.dedupeKey,
                        subscriptionId = it.subscriptionId,
                        simSlotIndex = it.simSlotIndex,
                        simFingerprintMasked = it.simFingerprintMasked,
                        counterpartyBank = it.counterpartyBank,
                        customAccountKey = it.customAccountKey,
                        customDisplayName = it.customDisplayName
                    )
                }
            }
            historyBySim[simId] = ParsedAccountHistory(
                latestBalances = simLatest,
                balanceHistory = builtInHistory,
                recentMovements = builtInMovs,
                allMovements = movsForSim,
                customBalanceHistory = customHistory,
                customRecentMovements = customMovs
            )
            if (movsForSim.isNotEmpty()) {
                val perSimImported = importSmsMovements(
                    movements = movsForSim,
                    isLiveSms = false,
                    explicitSimProfileId = simId
                )
                importedCount += perSimImported
                if (perSimImported > 0) {
                    movsForSim.groupBy { it.accountDisplayName }.forEach { (providerName, list) ->
                        importedCountsByProvider[providerName] =
                            (importedCountsByProvider[providerName] ?: 0) + list.size
                    }
                }
            }
        }
        if (isAuthoritativeFullScan || latestBalancesBySimKey.isNotEmpty() || importedCount > 0) {
            reconcileAllAccountBalances()
        }
        InboxImportResult(
            importedCount = importedCount,
            historyBySim = historyBySim,
            foundCountsByProvider = foundCountsByProvider,
            importedCountsByProvider = importedCountsByProvider,
            newlyCreatedCandidates = newlyCreatedCandidates,
            parsedMessageCount = messagesToProcess.size
        )
    }

    suspend fun deleteSimProfileAndData(simProfileId: Long): Result<DeletedSimUndoSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                database.withTransaction {
                    val all = simProfileDao.getAllSimProfilesSnapshot()
                    val target = all.firstOrNull { it.id == simProfileId }
                        ?: throw IllegalArgumentException("SIM profile not found.")
                    val remainingVisible = all.filter { it.id != simProfileId && !it.isHidden && !it.isUnknownBucket }
                    if (!target.isUnknownBucket && remainingVisible.isEmpty()) {
                        throw IllegalArgumentException("At least one SIM profile must remain.")
                    }

                    val snapshot = DeletedSimUndoSnapshot(
                        profile = target,
                        accounts = simAccountDao.getAccountsForProfileSnapshot(simProfileId),
                        transactions = transactionDao.getAllTransactionsForBackupSnapshot()
                            .filter { it.simProfileId == simProfileId },
                        budgets = budgetDao.getAllBudgetsSnapshot().filter { it.simProfileId == simProfileId },
                        pendingSms = pendingSmsDao.getPendingForSimSnapshot(simProfileId),
                        notifications = notificationDao.getNotificationsForSimSnapshot(simProfileId),
                        savingsGoals = savingsGoalDao.getGoalsForSimSnapshot(simProfileId),
                        savingsContributions = savingsContributionDao.getAllContributionsSnapshot()
                            .filter { it.simProfileId == simProfileId },
                        movedToSimId = null
                    )

                    simAccountDao.deleteAccountsForSim(simProfileId)
                    transactionDao.deleteTransactionsForSim(simProfileId)
                    budgetDao.deleteBudgetsForSim(simProfileId)
                    pendingSmsDao.deletePendingForSim(simProfileId)
                    notificationDao.deleteNotificationsForSim(simProfileId)
                    detectedAccountCandidateDao.deleteForSim(simProfileId)
                    ignoredSenderDao.deleteForSim(simProfileId)
                    savingsContributionDao.deleteForSim(simProfileId)
                    savingsGoalDao.deleteGoalsForSim(simProfileId)
                    verifyReasonQueueDao.deleteForSim(simProfileId)
                    preservedMoneyDao.deleteForSim(simProfileId)
                    simProfileDao.deleteSimProfileById(simProfileId)

                    val fallback = remainingVisible.firstOrNull()
                        ?: all.firstOrNull { it.id != simProfileId }
                    if (target.isDefault && fallback != null && !fallback.isUnknownBucket) {
                        simProfileDao.clearDefaultFlag()
                        simProfileDao.setDefaultFlag(fallback.id)
                    }
                    if (_activeSimProfileId.value == simProfileId && fallback != null) {
                        _activeSimProfileId.value = fallback.id
                    }
                    snapshot
                }
            }
        }

    suspend fun moveSimDataAndDelete(
        sourceSimProfileId: Long,
        targetSimProfileId: Long
    ): Result<DeletedSimUndoSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceSimProfileId != targetSimProfileId) { "Choose a different destination SIM." }
            database.withTransaction {
                val all = simProfileDao.getAllSimProfilesSnapshot()
                val source = all.firstOrNull { it.id == sourceSimProfileId }
                    ?: throw IllegalArgumentException("Source SIM not found.")
                val target = all.firstOrNull { it.id == targetSimProfileId }
                    ?: throw IllegalArgumentException("Target SIM not found.")

                val snapshot = DeletedSimUndoSnapshot(
                    profile = source,
                    accounts = simAccountDao.getAccountsForProfileSnapshot(sourceSimProfileId),
                    transactions = transactionDao.getAllTransactionsForBackupSnapshot()
                        .filter { it.simProfileId == sourceSimProfileId },
                    budgets = budgetDao.getAllBudgetsSnapshot().filter { it.simProfileId == sourceSimProfileId },
                    pendingSms = pendingSmsDao.getPendingForSimSnapshot(sourceSimProfileId),
                    notifications = notificationDao.getNotificationsForSimSnapshot(sourceSimProfileId),
                    savingsGoals = savingsGoalDao.getGoalsForSimSnapshot(sourceSimProfileId),
                    savingsContributions = savingsContributionDao.getAllContributionsSnapshot()
                        .filter { it.simProfileId == sourceSimProfileId },
                    movedToSimId = targetSimProfileId
                )

                for (acc in snapshot.accounts) {
                    val existingTarget = simAccountDao.getAccount(targetSimProfileId, acc.senderName)
                    if (existingTarget == null || acc.dateEpochMillis >= existingTarget.dateEpochMillis) {
                        simAccountDao.upsertSimAccount(
                            acc.copy(
                                id = existingTarget?.id ?: 0L,
                                simProfileId = targetSimProfileId,
                                reason = acc.reason.ifBlank { existingTarget?.reason.orEmpty() },
                                accountDigitsMasked = acc.accountDigitsMasked.ifBlank { existingTarget?.accountDigitsMasked.orEmpty() },
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                simAccountDao.deleteAccountsForSim(sourceSimProfileId)
                transactionDao.moveAllTransactionsToSim(sourceSimProfileId, targetSimProfileId)
                pendingSmsDao.moveAllPendingToSim(sourceSimProfileId, targetSimProfileId)
                notificationDao.moveAllNotificationsToSim(sourceSimProfileId, targetSimProfileId)
                detectedAccountCandidateDao.moveForSim(sourceSimProfileId, targetSimProfileId)
                savingsGoalDao.moveGoalsToSim(sourceSimProfileId, targetSimProfileId)
                savingsContributionDao.moveContributionsToSim(sourceSimProfileId, targetSimProfileId)

                val existingTargetBudgetKeys = budgetDao.getAllBudgetsSnapshot()
                    .filter { it.simProfileId == targetSimProfileId }
                    .map { it.yearMonth to it.categoryId }
                    .toSet()
                for (b in snapshot.budgets) {
                    if ((b.yearMonth to b.categoryId) !in existingTargetBudgetKeys) {
                        budgetDao.upsertBudget(b.copy(id = 0L, simProfileId = targetSimProfileId))
                    }
                }
                budgetDao.deleteBudgetsForSim(sourceSimProfileId)
                ignoredSenderDao.deleteForSim(sourceSimProfileId)
                verifyReasonQueueDao.moveForSim(
                    sourceSimProfileId = sourceSimProfileId,
                    targetSimProfileId = targetSimProfileId,
                    targetSimName = SimIdentityUtils.scrubRawNumbers(target.name),
                    isFriendOrSecondary = !target.isDefault
                )
                preservedMoneyDao.moveForSim(sourceSimProfileId, targetSimProfileId)
                simProfileDao.deleteSimProfileById(sourceSimProfileId)

                if (source.isDefault && !target.isUnknownBucket) {
                    simProfileDao.clearDefaultFlag()
                    simProfileDao.setDefaultFlag(target.id)
                }
                if (_activeSimProfileId.value == sourceSimProfileId) {
                    _activeSimProfileId.value = target.id
                }
                snapshot
            }
        }
    }

    suspend fun restoreDeletedSim(snapshot: DeletedSimUndoSnapshot): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                database.withTransaction {
                    simProfileDao.insertSimProfile(snapshot.profile)
                    if (snapshot.accounts.isNotEmpty()) {
                        simAccountDao.insertAll(snapshot.accounts)
                    }
                    if (snapshot.movedToSimId != null) {
                        for (tx in snapshot.transactions) {
                            transactionDao.moveTransactionToSim(tx.id, snapshot.profile.id)
                        }
                        if (snapshot.goalsMovedBackRequired()) {
                            for (g in snapshot.savingsGoals) {
                                savingsGoalDao.upsertGoal(g)
                            }
                            for (c in snapshot.savingsContributions) {
                                savingsContributionDao.insertContribution(c)
                            }
                        }
                    } else {
                        if (snapshot.transactions.isNotEmpty()) transactionDao.insertAll(snapshot.transactions)
                        if (snapshot.budgets.isNotEmpty()) budgetDao.insertAll(snapshot.budgets)
                        for (p in snapshot.pendingSms) pendingSmsDao.insertIgnoreDuplicate(p)
                        for (n in snapshot.notifications) notificationDao.insertNotification(n)
                        if (snapshot.savingsGoals.isNotEmpty()) savingsGoalDao.insertAll(snapshot.savingsGoals)
                        for (c in snapshot.savingsContributions) savingsContributionDao.insertContribution(c)
                    }
                    if (snapshot.profile.isDefault) {
                        simProfileDao.clearDefaultFlag()
                        simProfileDao.setDefaultFlag(snapshot.profile.id)
                    }
                }
            }
        }

    suspend fun deleteSimAccountCard(
        simProfileId: Long,
        accountKey: String,
        displayName: String,
        deleteTransactions: Boolean
    ): Result<DeletedAccountUndoSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            database.withTransaction {
                val account = simAccountDao.getAccount(simProfileId, accountKey)
                val matchingTxs = if (deleteTransactions) {
                    transactionDao.getAllTransactionsForBackupSnapshot().filter {
                        it.simProfileId == simProfileId &&
                            (it.paymentMethod.equals(displayName, ignoreCase = true) ||
                                it.paymentMethod.equals(accountKey, ignoreCase = true))
                    }
                } else {
                    emptyList()
                }
                val matchingPending = if (deleteTransactions) {
                    pendingSmsDao.getPendingForSimSnapshot(simProfileId).filter {
                        it.senderName.equals(displayName, ignoreCase = true) ||
                            it.senderName.equals(accountKey, ignoreCase = true)
                    }
                } else {
                    emptyList()
                }

                simAccountDao.deleteAccount(simProfileId, accountKey)
                detectedAccountCandidateDao.deleteForSimAndSenderKey(simProfileId, accountKey)
                if (deleteTransactions) {
                    transactionDao.deleteTransactionsForAccount(simProfileId, displayName, accountKey)
                    pendingSmsDao.deletePendingForAccount(simProfileId, displayName, accountKey)
                }

                DeletedAccountUndoSnapshot(
                    simProfileId = simProfileId,
                    account = account,
                    transactions = matchingTxs,
                    pendingSms = matchingPending
                )
            }
        }
    }

    suspend fun restoreDeletedAccount(snapshot: DeletedAccountUndoSnapshot): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                database.withTransaction {
                    snapshot.account?.let { simAccountDao.upsertSimAccount(it) }
                    if (snapshot.transactions.isNotEmpty()) {
                        transactionDao.insertAll(snapshot.transactions)
                    }
                    for (p in snapshot.pendingSms) {
                        pendingSmsDao.insertIgnoreDuplicate(p)
                    }
                }
            }
        }

    suspend fun bulkMoveAccountMessagesBySender(
        sourceSimProfileId: Long,
        accountKey: String,
        displayName: String,
        targetSimProfileId: Long
    ): Int = moveAccountKeyToSim(
        sourceSimProfileId = sourceSimProfileId,
        accountKey = accountKey,
        displayName = displayName,
        targetSimProfileId = targetSimProfileId
    )

    suspend fun updateSimProfileConfig(
        profileId: Long,
        name: String,
        colorHex: Long,
        iconKey: String
    ) = withContext(Dispatchers.IO) {
        val existing = simProfileDao.getSimProfileById(profileId) ?: return@withContext
        val cleanName = SimIdentityUtils.scrubRawNumbers(name).ifBlank { existing.name }.take(28)
        simProfileDao.updateSimProfile(
            existing.copy(
                name = cleanName,
                colorHex = colorHex,
                iconKey = iconKey.ifBlank { existing.iconKey },
                needsNamingPrompt = false
            )
        )
    }

    suspend fun setSimProfileHidden(profileId: Long, hidden: Boolean) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val target = simProfileDao.getSimProfileById(profileId) ?: return@withTransaction
            val all = simProfileDao.getAllSimProfilesSnapshot()
            // Always keep at least one visible non-unknown profile so the user is never locked out
            if (hidden) {
                val otherVisible = all.firstOrNull { it.id != profileId && !it.isHidden && !it.isUnknownBucket }
                    ?: all.firstOrNull { it.id != profileId && !it.isHidden }
                    ?: return@withTransaction
                if (target.isDefault) {
                    simProfileDao.clearDefaultFlag()
                    simProfileDao.setDefaultFlag(otherVisible.id)
                }
                simProfileDao.updateSimProfile(target.copy(isHidden = true, isDefault = false))
                if (_activeSimProfileId.value == profileId) {
                    _activeSimProfileId.value = otherVisible.id
                }
            } else {
                simProfileDao.updateSimProfile(target.copy(isHidden = false))
            }
        }
    }

    suspend fun setDefaultSimProfile(profileId: Long) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val target = simProfileDao.getSimProfileById(profileId) ?: return@withTransaction
            if (target.isUnknownBucket) return@withTransaction
            simProfileDao.clearDefaultFlag()
            simProfileDao.setDefaultFlag(profileId)
        }
    }

    suspend fun confirmNewSimPrompt(profileId: Long, customName: String? = null) =
        withContext(Dispatchers.IO) {
            val existing = simProfileDao.getSimProfileById(profileId) ?: return@withContext
            val clean = customName?.let { SimIdentityUtils.scrubRawNumbers(it) }?.takeIf { it.isNotBlank() }?.take(28)
            simProfileDao.updateSimProfile(
                existing.copy(
                    name = clean ?: existing.name,
                    needsNamingPrompt = false
                )
            )
        }

    suspend fun moveTransactionToSim(transactionId: Long, targetSimProfileId: Long): Boolean =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                simProfileDao.getSimProfileById(targetSimProfileId) ?: return@withTransaction false
                transactionDao.moveTransactionToSim(transactionId, targetSimProfileId) > 0
            }
        }

    suspend fun moveAccountToSim(
        sourceSimProfileId: Long,
        sender: SmsBankSender,
        targetSimProfileId: Long
    ): Int = moveAccountKeyToSim(
        sourceSimProfileId = sourceSimProfileId,
        accountKey = sender.name,
        displayName = sender.displayName,
        targetSimProfileId = targetSimProfileId
    )

    suspend fun moveAccountKeyToSim(
        sourceSimProfileId: Long,
        accountKey: String,
        displayName: String,
        targetSimProfileId: Long
    ): Int = withContext(Dispatchers.IO) {
        if (sourceSimProfileId == targetSimProfileId) return@withContext 0
        database.withTransaction {
            simProfileDao.getSimProfileById(targetSimProfileId) ?: return@withTransaction 0
            val sourceAccount = simAccountDao.getAccount(sourceSimProfileId, accountKey)
            if (sourceAccount != null) {
                val existingTarget = simAccountDao.getAccount(targetSimProfileId, accountKey)
                if (existingTarget == null || sourceAccount.dateEpochMillis >= existingTarget.dateEpochMillis) {
                    simAccountDao.upsertSimAccount(
                        sourceAccount.copy(
                            id = existingTarget?.id ?: 0L,
                            simProfileId = targetSimProfileId,
                            reason = sourceAccount.reason.ifBlank { existingTarget?.reason.orEmpty() },
                            accountDigitsMasked = sourceAccount.accountDigitsMasked.ifBlank { existingTarget?.accountDigitsMasked.orEmpty() },
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                simAccountDao.deleteAccount(sourceSimProfileId, accountKey)
            }
            val movedTxs = transactionDao.moveAccountTransactionsToSim(
                sourceSimProfileId = sourceSimProfileId,
                paymentMethod = displayName,
                targetSimProfileId = targetSimProfileId
            )
            pendingSmsDao.movePendingAccountToSim(
                sourceSimProfileId = sourceSimProfileId,
                senderName = displayName,
                targetSimProfileId = targetSimProfileId
            )
            notificationDao.moveAccountNotificationsToSim(
                sourceSimProfileId = sourceSimProfileId,
                targetSimProfileId = targetSimProfileId,
                senderToken = displayName
            )
            movedTxs
        }
    }

    // -------------------------------------------------------------------------
    // Categories
    // -------------------------------------------------------------------------

    suspend fun ensureDefaultCategories() = withContext(Dispatchers.IO) {
        val existing = categoryDao.getAllCategoriesSnapshot()
        if (existing.isEmpty()) {
            categoryDao.insertAll(DefaultCategories.allDefaults)
            return@withContext
        }
        val existingKeys = existing.map { it.name.lowercase() to it.type }.toSet()
        val hasNotFoundExpense = (ReasonCategoryClassifier.CATEGORY_NOT_FOUND.lowercase() to TransactionType.EXPENSE) in existingKeys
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

                val allBudgets = budgetDao.getAllBudgetsSnapshot()
                val targetKeys = allBudgets
                    .filter { it.categoryId == target.id }
                    .map { it.yearMonth to it.simProfileId }
                    .toSet()
                allBudgets
                    .filter { it.categoryId == source.id && (it.yearMonth to it.simProfileId) !in targetKeys }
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
                transactionDao.updateTransaction(
                    tx.copy(
                        categoryId = targetCat.id,
                        title = targetCat.name
                    )
                )
            }
            plannedUpdates.size
        }
    }

    /**
     * Cleans any greeting-derived ("Dear", "Dear Keneni", "Akkam", "Selam", etc.) categories,
     * transaction notes/titles, sim_accounts reasons, or pending SMS detected reasons while
     * leaving unrelated user-edited categories and reasons completely untouched.
     */
    suspend fun cleanGreetingDerivedData(): Int = withContext(Dispatchers.IO) {
        var cleanedCount = migrateLegacyCategoriesToReasonCategories()
        database.withTransaction {
            val allCats = categoryDao.getAllCategoriesSnapshot()
            val allTxs = transactionDao.getAllTransactionsForBackupSnapshot()
            val catById = allCats.associateBy { it.id }

            // Ensure no greeting category remains referenced or present in categories table
            val greetingCats = allCats.filter { ReasonCategoryClassifier.isGreetingCategoryOrReason(it.name) }
            if (greetingCats.isNotEmpty()) {
                val categoriesCache = allCats.filterNot { ReasonCategoryClassifier.isGreetingCategoryOrReason(it.name) }.toMutableList()
                for (gCat in greetingCats) {
                    val linkedTxs = allTxs.filter { it.categoryId == gCat.id }
                    for (tx in linkedTxs) {
                        val resolved = ReasonCategoryClassifier.classify(
                            reason = ReasonCategoryClassifier.sanitizeReasonInput(tx.note),
                            type = tx.type,
                            fallbackCategoryName = null,
                            source = tx.source
                        )
                        val targetCat = findOrCreateReasonCategoryInTx(resolved, categoriesCache)
                        val cleanNote = ReasonCategoryClassifier.sanitizeReasonInput(tx.note)
                        transactionDao.updateTransaction(
                            tx.copy(
                                categoryId = targetCat.id,
                                title = targetCat.name,
                                note = cleanNote,
                                isCategoryPinned = false
                            )
                        )
                        cleanedCount++
                    }
                    if (!gCat.isDefault) {
                        budgetDao.deleteBudgetsByCategory(gCat.id)
                        categoryDao.deleteCategory(gCat)
                        cleanedCount++
                    }
                }
            }

            // Clean any greeting-polluted sim_accounts.reason entries
            for (acc in simAccountDao.getAllSimAccountsSnapshot()) {
                if (acc.reason.isNotBlank()) {
                    val sanitized = ReasonCategoryClassifier.sanitizeReasonInput(acc.reason)
                    val shouldUpdate = ReasonCategoryClassifier.isGreetingCategoryOrReason(acc.reason) ||
                        (sanitized != acc.reason.trim() && sanitized.isNotEmpty())
                    if (shouldUpdate) {
                        simAccountDao.updateAccountReason(acc.simProfileId, acc.senderName, sanitized)
                        cleanedCount++
                    }
                }
            }

            // Clean any greeting-polluted pending_sms.detectedReason entries
            val pendingList = pendingSmsDao.observeAllPendingSms().first()
            for (pending in pendingList) {
                if (pending.detectedReason.isNotBlank()) {
                    val sanitized = ReasonCategoryClassifier.sanitizeReasonInput(pending.detectedReason)
                    if (ReasonCategoryClassifier.isGreetingCategoryOrReason(pending.detectedReason) ||
                        sanitized != pending.detectedReason.trim()
                    ) {
                        pendingSmsDao.updateDetectedReason(pending.id, sanitized)
                        cleanedCount++
                    }
                }
            }

            // Clean any remaining unpinned greeting notes on transactions without greeting categories
            for (tx in allTxs) {
                val cat = catById[tx.categoryId]
                if (!tx.isCategoryPinned && tx.note.isNotBlank() && ReasonCategoryClassifier.isGreetingCategoryOrReason(tx.note)) {
                    transactionDao.updateTransaction(tx.copy(note = ""))
                    cleanedCount++
                } else if (cat != null && !ReasonCategoryClassifier.isGreetingCategoryOrReason(cat.name)) {
                    // User-edited non-greeting categories & reasons remain preserved
                }
            }
        }
        cleanedCount
    }

    // -------------------------------------------------------------------------
    // Transactions
    // -------------------------------------------------------------------------

    suspend fun saveTransaction(transaction: TransactionEntity): Long = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        ensureMainSimProfile()
        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val cleanNote = SimIdentityUtils.scrubRawNumbers(
                ReasonCategoryClassifier.sanitizeReasonInput(transaction.note)
            )
            val party = ReasonCategoryClassifier.extractPartyAndAccount(transaction.note, transaction.type)
            val noteToSave = if (party.isPersonTransfer && party.personName != null) {
                party.cleanReason
            } else {
                cleanNote
            }
            val accountToSave = SimIdentityUtils.maskDigitsOnly(
                party.maskedAccount ?: transaction.counterpartyAccountMasked
            ) ?: (party.maskedAccount ?: transaction.counterpartyAccountMasked)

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

    suspend fun importSmsMovements(
        movements: List<ParsedSmsMovement>,
        isLiveSms: Boolean = false,
        explicitSimProfileId: Long? = null
    ): Int = withContext(Dispatchers.IO) {
        if (movements.isEmpty()) return@withContext 0
        ensureDefaultCategories()
        ensureMainSimProfile()

        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val learnedPatterns = learnedReasonPatternDao.getAllPatternsSnapshot()
            val existingSmsTxs = transactionDao
                .getAllTransactionsForBackupSnapshot()
                .filter { it.source == TransactionSource.SMS }
                .toMutableList()

            val ordered = movements
                .filter { it.amount > 0.0 }
                .sortedBy { it.dateEpochMillis }

            val newlyImported = mutableListOf<Pair<SimProfileEntity, ParsedSmsMovement>>()
            val seenBatchKeys = mutableSetOf<String>()
            val touchedSimAccountKeys = linkedSetOf<Pair<Long, String>>()

            for (movement in ordered) {
                val attribution = explicitSimProfileId?.let { id ->
                    simProfileDao.getSimProfileById(id)?.let {
                        SimAttributionResolution(it, TransactionEntity.SIM_ATTRIBUTION_CONFIRMED)
                    }
                } ?: resolveSimAttributionForSmsInTx(
                    subscriptionId = movement.subscriptionId,
                    slotIndex = movement.simSlotIndex,
                    carrierName = null,
                    maskedNumber = null,
                    smsFingerprintMasked = movement.simFingerprintMasked,
                    accountKey = movement.canonicalAccountKey
                )
                val targetProfile = attribution.profile
                val targetSimId = targetProfile.id
                // Track account for deterministic balance reconciliation even if movement was already deduplicated
                touchedSimAccountKeys.add(targetSimId to movement.canonicalAccountKey)

                val simScopedKey = if (targetSimId == SimProfileEntity.MAIN_SIM_ID) {
                    movement.dedupeKey
                } else {
                    "SIM:$targetSimId:${movement.dedupeKey}"
                }

                val targetType = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
                val methodLabel = movement.accountDisplayName

                suspend fun backfillExistingReportedBalanceIfNeeded() {
                    val repBal = movement.reportedBalance ?: return
                    val matchIdx = existingSmsTxs.indexOfFirst { tx ->
                        tx.simProfileId == targetSimId &&
                            tx.type == targetType &&
                            (tx.accountKey.equals(movement.canonicalAccountKey, ignoreCase = true) ||
                                tx.paymentMethod.equals(methodLabel, ignoreCase = true)) &&
                            abs(tx.amount - movement.amount) <= 0.01 &&
                            abs(tx.dateEpochMillis - movement.dateEpochMillis) <= 30L * 60_000L &&
                            tx.reportedBalance == null
                    }
                    if (matchIdx >= 0) {
                        val matched = existingSmsTxs[matchIdx]
                        transactionDao.updateTransactionReportedBalance(
                            transactionId = matched.id,
                            reportedBalance = repBal,
                            accountKey = matched.accountKey ?: movement.canonicalAccountKey
                        )
                        existingSmsTxs[matchIdx] = matched.copy(
                            reportedBalance = repBal,
                            accountKey = matched.accountKey ?: movement.canonicalAccountKey
                        )
                    }
                }

                if (!seenBatchKeys.add(simScopedKey)) continue
                if (handledSmsKeyDao.hasKey(simScopedKey)) {
                    backfillExistingReportedBalanceIfNeeded()
                    continue
                }

                // Prevent duplicating pre-v1.1.2 already-imported SMS into Unknown SIM during OEM rescans without sub_id
                if (targetProfile.isUnknownBucket && handledSmsKeyDao.hasKey(movement.dedupeKey)) {
                    backfillExistingReportedBalanceIfNeeded()
                    continue
                }

                val legacyKey = if (movement.isIncoming && targetSimId == SimProfileEntity.MAIN_SIM_ID) {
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
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(simScopedKey))
                    backfillExistingReportedBalanceIfNeeded()
                    continue
                }

                val alreadyInRoom = existingSmsTxs.any { tx ->
                    val sameAccount = tx.accountKey.equals(movement.canonicalAccountKey, ignoreCase = true) ||
                        tx.paymentMethod.equals(methodLabel, ignoreCase = true)
                    val deltaMs = abs(tx.dateEpochMillis - movement.dateEpochMillis)
                    val timeMatches = deltaMs <= 5_000L ||
                        (tx.reportedBalance == null && movement.reportedBalance != null && deltaMs <= 10L * 60_000L)
                    tx.simProfileId == targetSimId &&
                        tx.type == targetType &&
                        sameAccount &&
                        abs(tx.amount - movement.amount) <= 0.01 &&
                        timeMatches
                }
                if (alreadyInRoom) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(simScopedKey))
                    if (legacyKey != null) {
                        handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(legacyKey))
                    }
                    backfillExistingReportedBalanceIfNeeded()
                    continue
                }

                val maskedCounterparty = SimIdentityUtils.maskDigitsOnly(movement.counterpartyAccountMasked)
                    ?: movement.counterpartyAccountMasked
                val categorized = SmsCategorizer.categorize(movement)
                val needsLearnedFallback = categorized.categoryName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                    categorized.confidence == TransactionEntity.REASON_CONFIDENCE_NONE ||
                    categorized.confidence == TransactionEntity.REASON_CONFIDENCE_LOW

                val matchedLearned = if (needsLearnedFallback) {
                    ReasonPatternLearner.findBestMatch(
                        providerKey = movement.canonicalAccountKey.ifBlank { methodLabel },
                        direction = categorized.type,
                        bodyPreviewOrNote = movement.bodyPreview.ifBlank { movement.reason },
                        amount = movement.amount,
                        counterpartyMasked = maskedCounterparty,
                        patterns = learnedPatterns
                    )
                } else {
                    null
                }

                val chosenCategory = if (matchedLearned != null) {
                    learnedReasonPatternDao.incrementMatchCount(matchedLearned.id)
                    val classifiedLearned = ReasonCategoryClassifier.classify(
                        reason = matchedLearned.targetReason,
                        type = categorized.type,
                        fallbackCategoryName = matchedLearned.targetCategoryName.ifBlank { null },
                        source = TransactionSource.SMS
                    )
                    findOrCreateReasonCategoryInTx(
                        ReasonCategoryResult(
                            name = matchedLearned.targetCategoryName.ifBlank { classifiedLearned.name },
                            type = categorized.type,
                            iconKey = classifiedLearned.iconKey,
                            colorHex = classifiedLearned.colorHex,
                            isCustom = DefaultCategories.allDefaults.none {
                                it.type == categorized.type && it.name.equals(
                                    matchedLearned.targetCategoryName.ifBlank { classifiedLearned.name },
                                    ignoreCase = true
                                )
                            }
                        ),
                        categories
                    )
                } else {
                    findOrCreateReasonCategoryInTx(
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
                }

                val finalNote = if (matchedLearned != null) {
                    SimIdentityUtils.scrubRawNumbers(matchedLearned.targetReason)
                } else {
                    SimIdentityUtils.scrubRawNumbers(categorized.displayReason)
                }
                val finalReasonSource = if (matchedLearned != null) {
                    TransactionEntity.REASON_SOURCE_LEARNED
                } else {
                    TransactionEntity.REASON_SOURCE_AUTO
                }
                val finalConfidence = if (matchedLearned != null) {
                    TransactionEntity.REASON_CONFIDENCE_HIGH
                } else {
                    categorized.confidence
                }

                val txEntity = TransactionEntity(
                    title = chosenCategory.name,
                    amount = movement.amount,
                    type = categorized.type,
                    categoryId = chosenCategory.id,
                    dateEpochMillis = movement.dateEpochMillis,
                    note = finalNote,
                    paymentMethod = methodLabel,
                    source = TransactionSource.SMS,
                    isApproved = true,
                    createdAt = movement.dateEpochMillis,
                    counterpartyAccountMasked = maskedCounterparty,
                    simProfileId = targetSimId,
                    smsSubscriptionId = movement.subscriptionId,
                    isNoteUserEdited = false,
                    reasonSource = finalReasonSource,
                    reasonParserVersion = 2,
                    reasonConfidence = finalConfidence,
                    counterpartyBank = categorized.counterpartyBank,
                    simAttributionStatus = attribution.status,
                    excludeFromRunway = false,
                    accountKey = movement.canonicalAccountKey,
                    reportedBalance = movement.reportedBalance
                )
                val insertedId = transactionDao.insertTransaction(txEntity)
                existingSmsTxs.add(txEntity.copy(id = insertedId))
                handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(simScopedKey))
                if (legacyKey != null) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(legacyKey))
                }
                newlyImported.add(targetProfile to movement)
            }

            if (touchedSimAccountKeys.isNotEmpty()) {
                val approvedSmsBySim = existingSmsTxs
                    .filter { it.isApproved }
                    .groupBy { it.simProfileId }
                touchedSimAccountKeys.forEach { (simId, accKey) ->
                    reconcileAccountBalanceInTx(
                        simProfileId = simId,
                        accountKey = accKey,
                        prefetchedSmsTxs = approvedSmsBySim[simId].orEmpty()
                    )
                }
            }

            if (newlyImported.isNotEmpty()) {
                if (isLiveSms) {
                    newlyImported.forEach { (simProfile, m) ->
                        val sign = if (m.isIncoming) "+" else "-"
                        val amtStr = String.format(Locale.US, "%.2f", m.amount)
                        val simTag = SimIdentityUtils.scrubRawNumbers(simProfile.name)
                        notificationDao.insertNotification(
                            NotificationEntity(
                                title = "[$simTag] New ${m.accountDisplayName} movement added",
                                message = "${sign}ETB $amtStr · $simTag",
                                type = "SMS",
                                dedupeKey = "notif_${simProfile.id}_${m.dedupeKey}",
                                timestamp = System.currentTimeMillis(),
                                simProfileId = simProfile.id
                            )
                        )
                    }
                } else {
                    newlyImported.groupBy({ it.first }, { it.second }).forEach { (simProfile, items) ->
                        val count = items.size
                        val plural = if (count == 1) "movement" else "movements"
                        val simTag = SimIdentityUtils.scrubRawNumbers(simProfile.name)
                        notificationDao.insertNotification(
                            NotificationEntity(
                                title = "[$simTag] Messages Imported",
                                message = "Imported $count $plural for $simTag",
                                type = "SMS",
                                dedupeKey = "sms_import_${simProfile.id}_${items.last().dedupeKey}",
                                timestamp = System.currentTimeMillis(),
                                simProfileId = simProfile.id
                            )
                        )
                    }
                }
            }

            newlyImported.size
        }
    }

    // Pending SMS
    suspend fun recordDetectedPendingSms(
        parsed: ParsedSmsIncome,
        simProfileId: Long = SimProfileEntity.MAIN_SIM_ID,
        subscriptionId: Int? = null
    ): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            val simScopedKey = if (simProfileId == SimProfileEntity.MAIN_SIM_ID) {
                parsed.dedupeKey
            } else {
                "SIM:$simProfileId:${parsed.dedupeKey}"
            }
            if (handledSmsKeyDao.hasKey(simScopedKey)) {
                return@withTransaction false
            }
            val simProfile = simProfileDao.getSimProfileById(simProfileId) ?: ensureMainSimInTx()
            val insertedId = pendingSmsDao.insertIgnoreDuplicate(
                PendingSmsEntity(
                    senderName = parsed.sender.displayName,
                    rawSender = parsed.rawSender,
                    amount = parsed.amount,
                    dateEpochMillis = parsed.dateEpochMillis,
                    referenceId = parsed.referenceId,
                    dedupeKey = simScopedKey,
                    bodyPreview = SimIdentityUtils.scrubRawNumbers(parsed.bodyPreview),
                    detectedReason = SimIdentityUtils.scrubRawNumbers(parsed.reason),
                    isApproved = false,
                    counterpartyAccountMasked = SimIdentityUtils.maskDigitsOnly(parsed.counterpartyAccountMasked)
                        ?: parsed.counterpartyAccountMasked,
                    simProfileId = simProfile.id,
                    smsSubscriptionId = subscriptionId
                )
            )
            val success = insertedId != -1L
            if (success) {
                val simTag = SimIdentityUtils.scrubRawNumbers(simProfile.name)
                notificationDao.insertNotification(
                    NotificationEntity(
                        title = "[$simTag] New Bank SMS Detected",
                        message = "${parsed.sender.displayName}: Received ${parsed.amount} ETB ($simTag).",
                        type = "SMS",
                        dedupeKey = "notif_${simProfile.id}_${parsed.dedupeKey}",
                        timestamp = System.currentTimeMillis(),
                        simProfileId = simProfile.id
                    )
                )
            }
            success
        }
    }

    suspend fun markAllNotificationsRead(simProfileId: Long? = null) = withContext(Dispatchers.IO) {
        if (simProfileId != null) {
            notificationDao.markAllAsReadForSim(simProfileId)
        } else {
            notificationDao.markAllAsRead()
        }
    }

    suspend fun markNotificationRead(id: Long) = withContext(Dispatchers.IO) {
        notificationDao.markAsRead(id)
    }

    suspend fun pushNotification(
        title: String,
        message: String,
        type: String = "INFO",
        dedupeKey: String,
        simProfileId: Long = SimProfileEntity.MAIN_SIM_ID
    ) = withContext(Dispatchers.IO) {
        notificationDao.insertNotification(
            NotificationEntity(
                title = title,
                message = SimIdentityUtils.scrubRawNumbers(message),
                type = type,
                dedupeKey = dedupeKey,
                timestamp = System.currentTimeMillis(),
                simProfileId = simProfileId
            )
        )
    }

    suspend fun updatePendingSmsReason(pendingId: Long, reason: String) = withContext(Dispatchers.IO) {
        pendingSmsDao.updateDetectedReason(pendingId, SimIdentityUtils.scrubRawNumbers(reason.trim()))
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

            val cleanReason = SimIdentityUtils.scrubRawNumbers((reasonOverride ?: pending.detectedReason).trim())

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
                    counterpartyAccountMasked = pending.counterpartyAccountMasked,
                    simProfileId = pending.simProfileId,
                    smsSubscriptionId = pending.smsSubscriptionId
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
                counterpartyAccountMasked = editedTx.counterpartyAccountMasked ?: pending.counterpartyAccountMasked,
                simProfileId = if (editedTx.simProfileId > 0L) editedTx.simProfileId else pending.simProfileId,
                smsSubscriptionId = pending.smsSubscriptionId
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

    // Budgets (scoped per SIM)
    suspend fun upsertBudget(
        yearMonth: String,
        categoryId: Long,
        limitAmount: Double,
        simProfileId: Long = SimProfileEntity.MAIN_SIM_ID
    ) = withContext(Dispatchers.IO) {
        budgetDao.upsertBudget(
            BudgetEntity(
                yearMonth = yearMonth,
                categoryId = categoryId,
                limitAmount = limitAmount,
                simProfileId = simProfileId
            )
        )
    }

    suspend fun deleteBudget(id: Long) = withContext(Dispatchers.IO) {
        budgetDao.deleteBudgetById(id)
    }

    // Export CSV (approved transactions only, includes SIM profile + masked identifier)
    suspend fun generateCsvExport(): String = withContext(Dispatchers.IO) {
        val categoriesById = categoryDao.getAllCategoriesSnapshot().associateBy { it.id }
        val approvedTransactions = transactionDao.getAllTransactionsSnapshot()
        val simProfilesById = simProfileDao.getAllSimProfilesSnapshot().associateBy { it.id }
        BackupExportCodec.encodeApprovedTransactionsCsv(
            transactions = approvedTransactions,
            categoriesById = categoriesById,
            simProfilesById = simProfilesById
        )
    }

    // Backup to JSON (includes SIM profiles, SIM accounts, categories, transactions, settings)
    suspend fun generateJsonBackup(settings: BackupSettingsSnapshot): String = withContext(Dispatchers.IO) {
        val categories = categoryDao.getAllCategoriesSnapshot()
        val transactions = transactionDao.getAllTransactionsForBackupSnapshot()
        val simProfiles = simProfileDao.getAllSimProfilesSnapshot()
        val simAccounts = simAccountDao.getAllSimAccountsSnapshot()
        val preservations = preservedMoneyDao.getAllSnapshot()
        BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = transactions,
            settings = settings,
            simProfiles = simProfiles,
            simAccounts = simAccounts,
            preservations = preservations
        )
    }

    fun validateJsonBackup(jsonString: String): Result<ValidatedBackupData> =
        BackupExportCodec.parseAndValidateJsonBackup(jsonString)

    // Atomic all-or-nothing Room restore with clean SIM matching and zero duplicates
    suspend fun applyValidatedBackup(validated: ValidatedBackupData): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            database.withTransaction {
                val main = ensureMainSimInTx()
                val existingProfiles = simProfileDao.getAllSimProfilesSnapshot().toMutableList()
                val simIdRemap = mutableMapOf<Long, Long>()

                if (validated.simProfiles.isNotEmpty()) {
                    for (bp in validated.simProfiles) {
                        val matched = existingProfiles.firstOrNull { existing ->
                            (bp.isUnknownBucket && existing.isUnknownBucket) ||
                                (bp.isDefault && !bp.isUnknownBucket && existing.isDefault && !existing.isUnknownBucket) ||
                                (!bp.maskedNumber.isNullOrBlank() && existing.maskedNumber == bp.maskedNumber) ||
                                (!bp.isUnknownBucket && !existing.isUnknownBucket && existing.name.equals(bp.name, ignoreCase = true))
                        }
                        if (matched != null) {
                            simIdRemap[bp.id] = matched.id
                        } else {
                            val insertedId = simProfileDao.insertSimProfile(
                                bp.copy(
                                    id = 0L,
                                    subscriptionId = null,
                                    isDefault = false,
                                    needsNamingPrompt = false
                                )
                            )
                            val inserted = bp.copy(id = insertedId, subscriptionId = null, isDefault = false)
                            existingProfiles.add(inserted)
                            simIdRemap[bp.id] = insertedId
                        }
                    }
                }

                budgetDao.deleteAllBudgets()
                transactionDao.deleteAllTransactions()
                categoryDao.deleteAllCategories()
                simAccountDao.deleteAllSimAccounts()
                verifyReasonQueueDao.deleteAll()
                preservedMoneyDao.deleteAll()

                if (validated.categories.isNotEmpty()) {
                    categoryDao.insertAll(validated.categories)
                } else {
                    categoryDao.insertAll(DefaultCategories.allDefaults)
                }

                if (validated.simAccounts.isNotEmpty()) {
                    val remappedAccounts = validated.simAccounts
                        .map { acc ->
                            acc.copy(
                                id = 0L,
                                simProfileId = simIdRemap[acc.simProfileId] ?: main.id
                            )
                        }
                        .groupBy { it.simProfileId to it.senderName.uppercase(Locale.US) }
                        .values
                        .map { group -> group.maxBy { it.dateEpochMillis } }
                    simAccountDao.insertAll(remappedAccounts)
                }

                if (validated.transactions.isNotEmpty()) {
                    val remappedTransactions = validated.transactions.map { tx ->
                        tx.copy(
                            simProfileId = simIdRemap[tx.simProfileId] ?: main.id
                        )
                    }
                    transactionDao.insertAll(remappedTransactions)
                }

                if (validated.preservations.isNotEmpty()) {
                    val remappedPreservations = validated.preservations.map { p ->
                        p.copy(
                            id = 0L,
                            simProfileId = simIdRemap[p.simProfileId] ?: main.id
                        )
                    }
                    preservedMoneyDao.insertAll(remappedPreservations)
                }
            }
            validated.transactions.size
        }
    }

    // User-triggered optional Student Demo Dataset (clearly labeled sample data)
    suspend fun loadStudentDemoData(simProfileId: Long = _activeSimProfileId.value) = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        ensureMainSimProfile()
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
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, 1),
                note = "Demo sample allowance for month",
                paymentMethod = "Bank Transfer",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Peer Tutoring Session [Sample]",
                amount = 1800.0,
                type = TransactionType.INCOME,
                categoryId = catId("Freelance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo sample part-time study tutoring",
                paymentMethod = "Telebirr",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Campus Cafeteria & Shiro [Sample]",
                amount = 850.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo weekly meal budget sample",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Minibus & Bajaj Commute [Sample]",
                amount = 420.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 2)),
                note = "Demo campus commute sample",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Textbooks & Lecture Prints [Sample]",
                amount = 1150.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 3)),
                note = "Demo study handouts and notebooks",
                paymentMethod = "Telebirr",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Mobile Data & Study Bundle [Sample]",
                amount = 350.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(currentYm, minOf(today.dayOfMonth, 1)),
                note = "Demo monthly internet bundle",
                paymentMethod = "Telebirr",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6500.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(prevYm, 2),
                note = "Previous month demo allowance",
                paymentMethod = "Bank Transfer",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Cafeteria & Groceries [Sample]",
                amount = 2100.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 12),
                note = "Previous month demo food costs",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "City Bus & Minibus [Sample]",
                amount = 760.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 15),
                note = "Previous month demo transport",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Lab Manual & Printing [Sample]",
                amount = 980.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 19),
                note = "Previous month study materials",
                paymentMethod = "Telebirr",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Dormitory Supplies [Sample]",
                amount = 900.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Accommodation", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(prevYm, 8),
                note = "Previous month demo accommodation",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Monthly Student Allowance [Sample]",
                amount = 6000.0,
                type = TransactionType.INCOME,
                categoryId = catId("Allowance", TransactionType.INCOME),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 1),
                note = "Demo allowance",
                paymentMethod = "Bank Transfer",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Food & Coffee [Sample]",
                amount = 1950.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Food", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 14),
                note = "Demo meals",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Transport Pass [Sample]",
                amount = 680.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 18),
                note = "Demo transport",
                paymentMethod = "Cash",
                simProfileId = simProfileId
            ),
            TransactionEntity(
                title = "Course Reference Books [Sample]",
                amount = 1320.0,
                type = TransactionType.EXPENSE,
                categoryId = catId("Education", TransactionType.EXPENSE),
                dateEpochMillis = dayMillis(twoMonthsAgoYm, 22),
                note = "Demo study costs",
                paymentMethod = "Telebirr",
                simProfileId = simProfileId
            )
        )

        val currentYmStr = currentYm.toString()
        val sampleBudgets = listOf(
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = BudgetEntity.OVERALL_BUDGET_CATEGORY_ID,
                limitAmount = 5500.0,
                simProfileId = simProfileId
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Food", TransactionType.EXPENSE),
                limitAmount = 2200.0,
                simProfileId = simProfileId
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Transport", TransactionType.EXPENSE),
                limitAmount = 800.0,
                simProfileId = simProfileId
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Education", TransactionType.EXPENSE),
                limitAmount = 1500.0,
                simProfileId = simProfileId
            ),
            BudgetEntity(
                yearMonth = currentYmStr,
                categoryId = catId("Utilities", TransactionType.EXPENSE),
                limitAmount = 500.0,
                simProfileId = simProfileId
            )
        )

        database.withTransaction {
            transactionDao.insertAll(sampleTransactions)
            budgetDao.insertAll(sampleBudgets)
        }
    }

    // -------------------------------------------------------------------------
    // Manual Message Import (Settings -> Import messages manually)
    // -------------------------------------------------------------------------

    data class ManualSmsPreviewResult(
        val isRecognized: Boolean,
        val isDuplicate: Boolean,
        val isNewAccountOnSim: Boolean,
        val rawSender: String,
        val senderKey: String,
        val bankDisplayName: String,
        val maskedAccountTail: String,
        val amount: Double?,
        val balance: Double?,
        val isIncoming: Boolean?,
        val reason: String,
        val needsReasonHint: Boolean,
        val categoryName: String,
        val counterpartyBank: String?,
        val counterpartyAccountMasked: String?,
        val dateEpochMillis: Long,
        val chosenSimProfileId: Long,
        val cleanSnippet: String,
        val parsedMovement: ParsedSmsMovement? = null,
        val parsedBalance: DetectedAccountBalance? = null,
        val candidateInspection: UnknownBankDetectionResult? = null,
        val learnedDraft: ReasonPatternDraft? = null
    )

    suspend fun previewManualSmsImport(
        rawSender: String?,
        body: String,
        timestampMillis: Long,
        chosenSimProfileId: Long
    ): ManualSmsPreviewResult = withContext(Dispatchers.IO) {
        ensureMainSimProfile()
        ensureDefaultCategories()

        val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        val learnedPatterns = learnedReasonPatternDao.getAllPatternsSnapshot()
        val accounts = simAccountDao.getAccountsForProfileSnapshot(chosenSimProfileId)
        val txs = transactionDao.getAllTransactionsForBackupSnapshot()

        val parsedMov = LocalSmsTransactionParser.parseRegisteredMovementAlert(
            rawSender = rawSender,
            body = body,
            timestampMillis = timestampMillis,
            customAccounts = customSpecs
        )
        val parsedBal = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
            rawSender = rawSender,
            body = body,
            timestampMillis = timestampMillis,
            customAccounts = customSpecs
        )
        val unknownInspection = if (parsedMov == null && parsedBal == null) {
            UnknownBankDetector.inspect(rawSender, body)
        } else {
            null
        }

        val isRecognized = parsedMov != null || parsedBal != null || (unknownInspection?.qualifies == true)
        val senderKey = parsedBal?.canonicalAccountKey
            ?: parsedMov?.canonicalAccountKey
            ?: unknownInspection?.senderKey.orEmpty()
        val bankDisplayName = parsedBal?.accountDisplayName
            ?: parsedMov?.accountDisplayName
            ?: unknownInspection?.suggestedDisplayName
            ?: SimIdentityUtils.scrubRawNumbers(rawSender?.trim().orEmpty()).ifBlank { "SMS" }
        val maskedTail = SimIdentityUtils.normalizeAccountTail(
            parsedBal?.simFingerprintMasked
                ?: parsedMov?.simFingerprintMasked
                ?: unknownInspection?.maskedAccountTail
        )

        var reason = parsedMov?.reason ?: parsedBal?.reason.orEmpty()
        var categoryName = ReasonCategoryClassifier.CATEGORY_NOT_FOUND
        var confidence = parsedMov?.reasonConfidence ?: TransactionEntity.REASON_CONFIDENCE_NONE
        var counterpartyBank = parsedMov?.counterpartyBank

        if (parsedMov != null) {
            val cat = SmsCategorizer.categorize(parsedMov)
            categoryName = cat.categoryName
            confidence = cat.confidence
            reason = cat.displayReason
            counterpartyBank = counterpartyBank ?: cat.counterpartyBank

            if (categoryName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                confidence == TransactionEntity.REASON_CONFIDENCE_NONE ||
                confidence == TransactionEntity.REASON_CONFIDENCE_LOW
            ) {
                val learned = ReasonPatternLearner.findBestMatch(
                    providerKey = senderKey,
                    direction = cat.type,
                    bodyPreviewOrNote = body,
                    amount = parsedMov.amount,
                    counterpartyMasked = parsedMov.counterpartyAccountMasked,
                    patterns = learnedPatterns
                )
                if (learned != null) {
                    reason = learned.targetReason
                    categoryName = learned.targetCategoryName.ifBlank { learned.targetReason }
                    confidence = TransactionEntity.REASON_CONFIDENCE_HIGH
                }
            }
        }

        val isDuplicate = if (parsedMov != null) {
            val simScopedKey = if (chosenSimProfileId == SimProfileEntity.MAIN_SIM_ID) {
                parsedMov.dedupeKey
            } else {
                "SIM:$chosenSimProfileId:${parsedMov.dedupeKey}"
            }
            val keyExists = handledSmsKeyDao.hasKey(simScopedKey)
            val targetType = if (parsedMov.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
            val txExists = txs.any { tx ->
                tx.simProfileId == chosenSimProfileId &&
                    tx.type == targetType &&
                    tx.paymentMethod.equals(bankDisplayName, ignoreCase = true) &&
                    abs(tx.amount - parsedMov.amount) <= 0.01 &&
                    abs(tx.dateEpochMillis - parsedMov.dateEpochMillis) <= 5_000L
            }
            keyExists || txExists
        } else {
            false
        }

        val isNewAccountOnSim = isRecognized && !isAccountConfirmedOnSimInTx(
            simProfileId = chosenSimProfileId,
            accountKey = senderKey,
            displayName = bankDisplayName,
            maskedTail = maskedTail,
            accountsCache = accounts,
            txsCache = txs,
            autoAllowCoreBuiltIns = false
        )

        val needsReasonHint = parsedMov != null && (
            reason.isBlank() ||
                reason.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                categoryName.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
                confidence == TransactionEntity.REASON_CONFIDENCE_NONE ||
                confidence == TransactionEntity.REASON_CONFIDENCE_LOW
            )

        val direction = if (parsedMov?.isIncoming == true || unknownInspection?.isIncoming == true) {
            TransactionType.INCOME
        } else {
            TransactionType.EXPENSE
        }
        val draft = if (isRecognized && (parsedMov != null || unknownInspection?.detectedAmount != null)) {
            ReasonPatternLearner.buildPatternDraft(
                providerKey = senderKey,
                rawSender = rawSender?.trim().orEmpty(),
                direction = direction,
                bodyPreviewOrNote = body,
                amount = parsedMov?.amount ?: unknownInspection?.detectedAmount ?: 0.0,
                counterpartyMasked = parsedMov?.counterpartyAccountMasked ?: maskedTail
            )
        } else {
            null
        }

        ManualSmsPreviewResult(
            isRecognized = isRecognized,
            isDuplicate = isDuplicate,
            isNewAccountOnSim = isNewAccountOnSim,
            rawSender = SimIdentityUtils.scrubRawNumbers(rawSender?.trim().orEmpty()),
            senderKey = senderKey,
            bankDisplayName = bankDisplayName,
            maskedAccountTail = maskedTail,
            amount = parsedMov?.amount ?: unknownInspection?.detectedAmount,
            balance = parsedBal?.balance ?: unknownInspection?.detectedBalance,
            isIncoming = parsedMov?.isIncoming ?: unknownInspection?.isIncoming,
            reason = if (reason.isBlank()) "" else SimIdentityUtils.scrubRawNumbers(
                ReasonCategoryClassifier.stripReasonLabelPrefixesAndDigits(reason, direction)
            ),
            needsReasonHint = needsReasonHint,
            categoryName = categoryName,
            counterpartyBank = counterpartyBank,
            counterpartyAccountMasked = SimIdentityUtils.maskDigitsOnly(parsedMov?.counterpartyAccountMasked),
            dateEpochMillis = parsedMov?.dateEpochMillis ?: parsedBal?.dateEpochMillis ?: timestampMillis,
            chosenSimProfileId = chosenSimProfileId,
            cleanSnippet = SimIdentityUtils.scrubRawNumbers(body.take(180)),
            parsedMovement = parsedMov,
            parsedBalance = parsedBal,
            candidateInspection = unknownInspection,
            learnedDraft = draft
        )
    }

    sealed class ManualSmsCommitResult {
        data class Imported(val txCount: Int, val newCandidate: DetectedAccountCandidateEntity? = null) : ManualSmsCommitResult()
        data object DuplicateSkipped : ManualSmsCommitResult()
        data object Failed : ManualSmsCommitResult()
    }

    suspend fun commitManualSmsImport(
        preview: ManualSmsPreviewResult,
        chosenSimProfileId: Long,
        confirmAddNewAccount: Boolean,
        userReasonHint: String? = null,
        applyPatternAlways: Boolean = false
    ): ManualSmsCommitResult = withContext(Dispatchers.IO) {
        if (!preview.isRecognized) return@withContext ManualSmsCommitResult.Failed
        if (preview.isDuplicate) return@withContext ManualSmsCommitResult.DuplicateSkipped

        val targetSimId = chosenSimProfileId
        val cleanHint = userReasonHint?.let {
            SimIdentityUtils.scrubRawNumbers(ReasonCategoryClassifier.sanitizeReasonInput(it.trim()))
        }?.takeIf { it.isNotBlank() }

        if (preview.isNewAccountOnSim && !confirmAddNewAccount) {
            val recorded = recordCandidateForUnconfirmedAccount(
                senderKey = preview.senderKey,
                rawSender = preview.rawSender,
                suggestedName = preview.bankDisplayName,
                maskedAccountTail = preview.maskedAccountTail,
                cleanSnippet = preview.cleanSnippet,
                detectedBalance = preview.balance,
                detectedAmount = preview.amount,
                isIncoming = preview.isIncoming,
                confidenceScore = preview.candidateInspection?.confidenceScore ?: 100,
                timestampMillis = preview.dateEpochMillis,
                simProfileId = targetSimId
            )
            return@withContext ManualSmsCommitResult.Imported(txCount = 0, newCandidate = recorded?.candidate)
        }

        // Confirm account on SIM if new and approved
        if (preview.isNewAccountOnSim && confirmAddNewAccount) {
            val inspection = preview.candidateInspection
            if (inspection != null && preview.parsedMovement == null && preview.parsedBalance == null) {
                val res = registerCustomAccountAndImport(
                    candidate = DetectedAccountCandidateEntity(
                        senderKey = preview.senderKey,
                        rawSender = preview.rawSender,
                        suggestedName = preview.bankDisplayName,
                        maskedAccountTail = preview.maskedAccountTail,
                        sampleSnippet = preview.cleanSnippet,
                        detectedBalance = preview.balance,
                        detectedAmount = preview.amount,
                        isIncoming = preview.isIncoming,
                        confidenceScore = inspection.confidenceScore,
                        latestSmsDateMillis = preview.dateEpochMillis,
                        simProfileId = targetSimId
                    ),
                    customName = preview.bankDisplayName,
                    rawSender = preview.rawSender,
                    iconKey = "bank",
                    colorHex = 0xFF0EA5E9L,
                    inboxMessages = listOf(
                        RawSmsMessage(
                            address = preview.rawSender,
                            body = preview.cleanSnippet,
                            dateEpochMillis = preview.dateEpochMillis
                        )
                    ),
                    fallbackSimProfileId = targetSimId
                )
                return@withContext ManualSmsCommitResult.Imported(res.getOrNull()?.importedMovementsCount ?: 0)
            } else {
                database.withTransaction {
                    val regSpec = ProviderRegistry.findByKey(preview.senderKey)
                    detectedAccountCandidateDao.upsertCandidate(
                        DetectedAccountCandidateEntity(
                            senderKey = preview.senderKey,
                            rawSender = preview.rawSender.ifBlank { preview.bankDisplayName },
                            suggestedName = preview.bankDisplayName,
                            maskedAccountTail = preview.maskedAccountTail,
                            sampleSnippet = preview.cleanSnippet,
                            detectedBalance = preview.balance,
                            detectedAmount = preview.amount,
                            isIncoming = preview.isIncoming,
                            confidenceScore = 100,
                            latestSmsDateMillis = preview.dateEpochMillis,
                            simProfileId = targetSimId,
                            status = DetectedAccountCandidateEntity.STATUS_ADDED
                        )
                    )
                    if (preview.parsedBalance != null) {
                        upsertSimAccountInTx(
                            simProfileId = targetSimId,
                            detected = preview.parsedBalance.copy(simProfileId = targetSimId),
                            isExplicitBalance = true
                        )
                    } else {
                        upsertSimAccountInTx(
                            simProfileId = targetSimId,
                            detected = DetectedAccountBalance(
                                sender = regSpec?.builtInSender ?: SmsBankSender.CBE,
                                balance = preview.balance ?: 0.0,
                                dateEpochMillis = preview.dateEpochMillis,
                                snippet = preview.cleanSnippet,
                                reason = cleanHint ?: preview.reason,
                                simProfileId = targetSimId,
                                simFingerprintMasked = preview.maskedAccountTail.takeIf { it.isNotBlank() },
                                customAccountKey = if (regSpec?.builtInSender == null) preview.senderKey else null,
                                customDisplayName = if (regSpec?.builtInSender == null) preview.bankDisplayName else null,
                                customIconKey = regSpec?.iconKey ?: "bank",
                                customColorHex = regSpec?.colorHex ?: 0xFF0EA5E9L,
                                balanceMessageDateMillis = preview.dateEpochMillis
                            ),
                            isExplicitBalance = preview.balance != null
                        )
                    }
                }
            }
        } else if (preview.parsedBalance != null) {
            saveSimAccountBalance(targetSimId, preview.parsedBalance.copy(simProfileId = targetSimId))
        }

        if (cleanHint != null && applyPatternAlways && preview.learnedDraft?.canSaveAsAlwaysRule == true) {
            val type = if (preview.isIncoming == true) TransactionType.INCOME else TransactionType.EXPENSE
            val classified = ReasonCategoryClassifier.classify(reason = cleanHint, type = type, source = TransactionSource.SMS)
            learnedReasonPatternDao.upsertPattern(
                ReasonPatternLearner.toEntity(
                    draft = preview.learnedDraft,
                    userReason = cleanHint,
                    targetCategoryName = classified.name
                )
            )
        }

        val importedCount = if (preview.parsedMovement != null) {
            val patchedMovement = if (cleanHint != null) {
                preview.parsedMovement.copy(
                    reason = cleanHint,
                    reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH
                )
            } else {
                preview.parsedMovement
            }
            importSmsMovements(
                movements = listOf(patchedMovement),
                isLiveSms = false,
                explicitSimProfileId = targetSimId
            )
        } else if (preview.parsedBalance != null) {
            1
        } else {
            0
        }
        ManualSmsCommitResult.Imported(importedCount)
    }

    // -------------------------------------------------------------------------
    // Reason Pattern Learning & Upgrade Cleanup
    // -------------------------------------------------------------------------

    suspend fun saveUserReasonHintAndPattern(
        transactionId: Long,
        userReason: String,
        categoryIdOverride: Long? = null,
        applyAlways: Boolean = false,
        alsoUpdatePastIds: List<Long> = emptyList()
    ): Int = withContext(Dispatchers.IO) {
        ensureDefaultCategories()
        database.withTransaction {
            val allTxs = transactionDao.getAllTransactionsForBackupSnapshot()
            val target = allTxs.firstOrNull { it.id == transactionId } ?: return@withTransaction 0
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val cleanReason = SimIdentityUtils.scrubRawNumbers(
                ReasonCategoryClassifier.sanitizeReasonInput(userReason.trim())
            )
            if (cleanReason.isBlank()) return@withTransaction 0

            val chosenCat = categoryIdOverride?.let { cid -> categories.firstOrNull { it.id == cid } }
                ?: run {
                    val exact = categories.firstOrNull {
                        it.type == target.type && it.name.equals(cleanReason, ignoreCase = true)
                    }
                    exact ?: findOrCreateReasonCategoryInTx(
                        ReasonCategoryClassifier.classify(
                            reason = cleanReason,
                            type = target.type,
                            source = target.source
                        ),
                        categories
                    )
                }

            transactionDao.updateTransaction(
                target.copy(
                    categoryId = chosenCat.id,
                    title = chosenCat.name,
                    note = cleanReason,
                    isCategoryPinned = true,
                    isNoteUserEdited = true,
                    reasonSource = TransactionEntity.REASON_SOURCE_USER_EDITED,
                    reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH
                )
            )

            var updatedCount = 1
            if (applyAlways) {
                val draft = ReasonPatternLearner.buildPatternDraft(
                    providerKey = target.paymentMethod,
                    rawSender = target.paymentMethod,
                    direction = target.type,
                    bodyPreviewOrNote = target.note.ifBlank { target.title },
                    amount = target.amount,
                    counterpartyMasked = target.counterpartyAccountMasked
                )
                if (draft.canSaveAsAlwaysRule) {
                    learnedReasonPatternDao.upsertPattern(
                        ReasonPatternLearner.toEntity(
                            draft = draft,
                            userReason = cleanReason,
                            targetCategoryName = chosenCat.name
                        )
                    )
                }
            }

            if (alsoUpdatePastIds.isNotEmpty()) {
                val pastSet = alsoUpdatePastIds.toSet()
                for (tx in allTxs) {
                    if (tx.id in pastSet &&
                        !tx.isCategoryPinned &&
                        !tx.isNoteUserEdited &&
                        tx.reasonSource != TransactionEntity.REASON_SOURCE_USER_EDITED
                    ) {
                        transactionDao.updateTransaction(
                            tx.copy(
                                categoryId = chosenCat.id,
                                title = chosenCat.name,
                                note = cleanReason,
                                reasonSource = TransactionEntity.REASON_SOURCE_LEARNED,
                                reasonConfidence = TransactionEntity.REASON_CONFIDENCE_HIGH
                            )
                        )
                        updatedCount++
                    }
                }
            }
            updatedCount
        }
    }

    suspend fun updateLearnedPattern(pattern: LearnedReasonPatternEntity) = withContext(Dispatchers.IO) {
        learnedReasonPatternDao.updatePattern(pattern.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteLearnedPattern(id: Long) = withContext(Dispatchers.IO) {
        learnedReasonPatternDao.deleteById(id)
    }

    suspend fun setTransactionExcludeFromRunway(transactionId: Long, exclude: Boolean) =
        withContext(Dispatchers.IO) {
            transactionDao.setExcludeFromRunway(transactionId, exclude)
        }

    suspend fun recleanAutoReasonsOnUpgrade(): Int = withContext(Dispatchers.IO) {
        var cleaned = cleanGreetingDerivedData()
        database.withTransaction {
            val categories = categoryDao.getAllCategoriesSnapshot().toMutableList()
            val allTxs = transactionDao.getAllTransactionsForBackupSnapshot()
            for (tx in allTxs) {
                if (tx.source != TransactionSource.SMS) continue
                if (tx.isCategoryPinned || tx.isNoteUserEdited) continue
                if (tx.reasonSource == TransactionEntity.REASON_SOURCE_USER_EDITED ||
                    tx.reasonSource == TransactionEntity.REASON_SOURCE_LEARNED
                ) continue
                if (tx.reasonParserVersion >= 2) continue

                val party = ReasonCategoryClassifier.extractPartyAndAccount(tx.note, tx.type)
                val cleanNote = if (party.cleanReason.isNotBlank()) {
                    SimIdentityUtils.scrubRawNumbers(party.cleanReason)
                } else {
                    SimIdentityUtils.scrubRawNumbers(ReasonCategoryClassifier.sanitizeReasonInput(tx.note))
                }
                val classified = ReasonCategoryClassifier.classify(
                    reason = cleanNote,
                    type = tx.type,
                    source = tx.source
                )
                val targetCat = findOrCreateReasonCategoryInTx(classified, categories)
                transactionDao.updateTransaction(
                    tx.copy(
                        categoryId = targetCat.id,
                        title = targetCat.name,
                        note = cleanNote,
                        counterpartyBank = tx.counterpartyBank ?: party.counterpartyBank ?: classified.counterpartyBank,
                        reasonParserVersion = 2
                    )
                )
                cleaned++
            }
        }
        cleaned
    }

    // -------------------------------------------------------------------------
    // Savings Goals, Contributions & Outcomes
    // -------------------------------------------------------------------------

    suspend fun createSavingsGoal(
        simProfileId: Long,
        name: String,
        targetAmount: Double,
        startingAmount: Double,
        targetDateEpochMillis: Long,
        frequency: String,
        isOpenEnded: Boolean = false,
        linkedAccountKey: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val safeTarget = targetAmount.coerceAtLeast(1.0)
        val safeStart = startingAmount.coerceAtLeast(0.0)
        val completedAt = if (safeStart >= safeTarget) now else null
        savingsGoalDao.upsertGoal(
            SavingsGoalEntity(
                simProfileId = simProfileId,
                name = SimIdentityUtils.scrubRawNumbers(name.trim()).ifBlank { "Saving Goal" },
                targetAmount = safeTarget,
                startingAmount = safeStart,
                currentSavedAmount = safeStart,
                targetDateEpochMillis = targetDateEpochMillis,
                frequency = frequency,
                linkedAccountKey = linkedAccountKey,
                isPaused = false,
                isOpenEnded = isOpenEnded,
                completedAt = completedAt,
                outcomeNotifiedAt = null,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateSavingsGoal(goal: SavingsGoalEntity) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val contributions = savingsContributionDao.getContributionsForGoalSnapshot(goal.id)
        val recomputedSaved = (goal.startingAmount + contributions.sumOf { it.amount }).coerceAtLeast(0.0)
        savingsGoalDao.updateGoal(
            goal.copy(
                name = SimIdentityUtils.scrubRawNumbers(goal.name.trim()).ifBlank { "Saving Goal" },
                currentSavedAmount = recomputedSaved,
                completedAt = goal.completedAt ?: if (recomputedSaved >= goal.targetAmount) now else null,
                updatedAt = now
            )
        )
    }

    suspend fun addSavingsContribution(
        goalId: Long,
        amount: Double,
        note: String = "",
        dateEpochMillis: Long = System.currentTimeMillis()
    ): SavingsGoalEntity? = withContext(Dispatchers.IO) {
        if (amount <= 0.0) return@withContext null
        database.withTransaction {
            val goal = savingsGoalDao.getAllGoalsSnapshot().firstOrNull { it.id == goalId }
                ?: return@withTransaction null
            savingsContributionDao.insertContribution(
                SavingsContributionEntity(
                    goalId = goalId,
                    simProfileId = goal.simProfileId,
                    amount = amount,
                    dateEpochMillis = dateEpochMillis,
                    note = SimIdentityUtils.scrubRawNumbers(note.trim())
                )
            )
            val allContribs = savingsContributionDao.getContributionsForGoalSnapshot(goalId)
            val updatedSaved = goal.startingAmount + allContribs.sumOf { it.amount }
            val now = System.currentTimeMillis()
            val updatedGoal = goal.copy(
                currentSavedAmount = updatedSaved,
                completedAt = goal.completedAt ?: if (updatedSaved >= goal.targetAmount) now else null,
                updatedAt = now
            )
            savingsGoalDao.updateGoal(updatedGoal)
            updatedGoal
        }
    }

    suspend fun toggleSavingsGoalPaused(goalId: Long, paused: Boolean) = withContext(Dispatchers.IO) {
        val goal = savingsGoalDao.getAllGoalsSnapshot().firstOrNull { it.id == goalId } ?: return@withContext
        savingsGoalDao.updateGoal(goal.copy(isPaused = paused, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSavingsGoal(goalId: Long) = withContext(Dispatchers.IO) {
        database.withTransaction {
            savingsContributionDao.deleteForGoal(goalId)
            savingsGoalDao.deleteGoalById(goalId)
        }
    }

    suspend fun checkAndRecordGoalOutcomes(nowEpochMillis: Long = System.currentTimeMillis()): List<SavingsGoalEntity> =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val goals = savingsGoalDao.getAllGoalsSnapshot()
                val due = goals.filter { goal ->
                    goal.outcomeNotifiedAt == null &&
                        (goal.currentSavedAmount >= goal.targetAmount ||
                            (!goal.isOpenEnded && nowEpochMillis >= goal.targetDateEpochMillis))
                }
                for (goal in due) {
                    val accomplished = goal.currentSavedAmount >= goal.targetAmount
                    val updated = goal.copy(
                        completedAt = goal.completedAt ?: nowEpochMillis,
                        outcomeNotifiedAt = nowEpochMillis,
                        updatedAt = nowEpochMillis
                    )
                    savingsGoalDao.updateGoal(updated)
                    val title = if (accomplished) {
                        "Goal reached: ${goal.name}"
                    } else {
                        "Goal day arrived: ${goal.name}"
                    }
                    val message = if (accomplished) {
                        "Congratulations, you saved ${String.format(Locale.US, "%,.0f", goal.currentSavedAmount)} ETB."
                    } else {
                        "You reached ${String.format(Locale.US, "%,.0f", goal.currentSavedAmount)} of ${String.format(Locale.US, "%,.0f", goal.targetAmount)} ETB."
                    }
                    notificationDao.insertNotification(
                        NotificationEntity(
                            title = title,
                            message = message,
                            type = "SAVINGS",
                            dedupeKey = "goal_outcome_${goal.id}",
                            timestamp = nowEpochMillis,
                            simProfileId = goal.simProfileId
                        )
                    )
                }
                due
            }
        }

    suspend fun applyIncomeToSavingsPlan(
        transactionId: Long,
        goalId: Long,
        amountToAdd: Double,
        note: String = ""
    ): SavingsGoalEntity? = withContext(Dispatchers.IO) {
        if (amountToAdd <= 0.0 || !amountToAdd.isFinite()) return@withContext null
        database.withTransaction {
            val goal = savingsGoalDao.getAllGoalsSnapshot().firstOrNull { it.id == goalId }
                ?: return@withTransaction null
            savingsContributionDao.insertContribution(
                SavingsContributionEntity(
                    goalId = goalId,
                    simProfileId = goal.simProfileId,
                    amount = amountToAdd,
                    dateEpochMillis = System.currentTimeMillis(),
                    note = SimIdentityUtils.scrubRawNumbers(note.trim()).ifBlank { "From income" }
                )
            )
            val allContribs = savingsContributionDao.getContributionsForGoalSnapshot(goalId)
            val updatedSaved = goal.startingAmount + allContribs.sumOf { it.amount }
            val now = System.currentTimeMillis()
            val updatedGoal = goal.copy(
                currentSavedAmount = updatedSaved,
                completedAt = goal.completedAt ?: if (updatedSaved >= goal.targetAmount) now else null,
                updatedAt = now
            )
            savingsGoalDao.updateGoal(updatedGoal)
            transactionDao.updateSavingsPromptStatus(
                transactionId = transactionId,
                status = TransactionEntity.SAVINGS_PROMPT_ADDED
            )
            updatedGoal
        }
    }

    suspend fun dismissIncomeSavingsPrompt(transactionId: Long) = withContext(Dispatchers.IO) {
        transactionDao.updateSavingsPromptStatus(
            transactionId = transactionId,
            status = TransactionEntity.SAVINGS_PROMPT_DISMISSED
        )
    }

    suspend fun updateGoalManualDailyLimit(goalId: Long, manualLimit: Double?) = withContext(Dispatchers.IO) {
        val clean = manualLimit?.takeIf { it.isFinite() && it > 0.0 }
        savingsGoalDao.updateManualDailyLimit(
            goalId = goalId,
            limit = clean,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun findEligibleIncomeForSavingsPromptAfterImport(
        simProfileId: Long,
        importedMovement: ParsedSmsMovement
    ): Pair<TransactionEntity, SavingsGoalEntity>? = withContext(Dispatchers.IO) {
        if (!importedMovement.isIncoming) return@withContext null
        val simProfile = simProfileDao.getSimProfileById(simProfileId) ?: return@withContext null
        val simGoals = savingsGoalDao.getGoalsForSimSnapshot(simProfileId)
        val activeGoal = simGoals
            .sortedWith(compareBy<SavingsGoalEntity> { it.completedAt != null }.thenBy { it.isPaused }.thenByDescending { it.updatedAt })
            .firstOrNull { it.completedAt == null && !it.isPaused }
            ?: return@withContext null

        val allApproved = transactionDao.getAllTransactionsSnapshot()
            .filter { it.isApproved && it.simProfileId == simProfileId }
        val tx = allApproved
            .filter {
                it.type == TransactionType.INCOME &&
                    kotlin.math.abs(it.amount - importedMovement.amount) <= 0.01 &&
                    kotlin.math.abs(it.dateEpochMillis - importedMovement.dateEpochMillis) <= 5_000L
            }
            .maxByOrNull { it.id }
            ?: return@withContext null

        val accounts = simAccountDao.getAccountsForProfileSnapshot(simProfileId)
        val ownedLabels = accounts.map { acc ->
            ProviderRegistry.findByKey(acc.senderName)?.shortLabel ?: acc.senderName
        }.toSet()
        val wrapped = allApproved.map { TransactionWithCategory(it, null) }

        val eligible = com.keneni.finance.ui.util.SavingsAndRunwayCalculator.isEligibleIncomeForSavingsPrompt(
            tx = tx,
            allApprovedForSim = wrapped,
            ownedAccountShortLabels = ownedLabels,
            activeGoal = activeGoal,
            simProfile = simProfile
        )
        if (eligible) tx to activeGoal else null
    }

    // Undo snapshots for destructive operations
    data class DeletedSimUndoSnapshot(
        val profile: SimProfileEntity,
        val accounts: List<SimAccountEntity>,
        val transactions: List<TransactionEntity>,
        val budgets: List<BudgetEntity>,
        val pendingSms: List<PendingSmsEntity>,
        val notifications: List<NotificationEntity>,
        val savingsGoals: List<SavingsGoalEntity>,
        val savingsContributions: List<SavingsContributionEntity>,
        val movedToSimId: Long? = null
    ) {
        fun goalsMovedBackRequired(): Boolean = movedToSimId != null
    }

    data class DeletedAccountUndoSnapshot(
        val simProfileId: Long,
        val account: SimAccountEntity?,
        val transactions: List<TransactionEntity>,
        val pendingSms: List<PendingSmsEntity>
    )

    // -------------------------------------------------------------------------
    // Live SMS Verify Reason Queue (v1.1.7)
    // -------------------------------------------------------------------------

    suspend fun findImportedTransactionForMovement(
        simProfileId: Long,
        movement: ParsedSmsMovement
    ): TransactionEntity? = withContext(Dispatchers.IO) {
        val targetType = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
        transactionDao.getAllTransactionsSnapshot()
            .filter { tx ->
                tx.source == TransactionSource.SMS &&
                    tx.simProfileId == simProfileId &&
                    tx.type == targetType &&
                    abs(tx.amount - movement.amount) <= 0.01 &&
                    abs(tx.dateEpochMillis - movement.dateEpochMillis) <= 5_000L &&
                    (tx.accountKey.equals(movement.canonicalAccountKey, ignoreCase = true) ||
                        tx.paymentMethod.equals(movement.accountDisplayName, ignoreCase = true))
            }
            .maxByOrNull { it.id }
    }

    suspend fun enqueueVerifyReasonForMovement(
        simProfile: SimProfileEntity,
        movement: ParsedSmsMovement
    ): VerifyReasonQueueEntity? = withContext(Dispatchers.IO) {
        val tx = findImportedTransactionForMovement(simProfile.id, movement) ?: return@withContext null
        val safeSimName = SimIdentityUtils.scrubRawNumbers(simProfile.name)
            .ifBlank { SimProfileEntity.MAIN_SIM_DEFAULT_NAME }
        val simScopedDedupe = if (simProfile.id == SimProfileEntity.MAIN_SIM_ID) {
            movement.dedupeKey
        } else {
            "SIM:${simProfile.id}:${movement.dedupeKey}"
        }
        val existingByTx = verifyReasonQueueDao.findByTransactionId(tx.id)
        if (existingByTx != null) return@withContext existingByTx
        val existingByDedupe = verifyReasonQueueDao.findByDedupeKey(simScopedDedupe)
        if (existingByDedupe != null) return@withContext existingByDedupe

        val now = System.currentTimeMillis()
        val item = VerifyReasonQueueEntity(
            transactionId = tx.id,
            dedupeKey = simScopedDedupe,
            senderKey = movement.canonicalAccountKey,
            bankDisplayName = movement.accountDisplayName,
            amount = movement.amount,
            isIncoming = movement.isIncoming,
            dateEpochMillis = movement.dateEpochMillis,
            detectedReason = SimIdentityUtils.scrubRawNumbers(tx.note),
            reasonConfidence = tx.reasonConfidence,
            bodyPreview = SimIdentityUtils.scrubRawNumbers(movement.bodyPreview.take(180)),
            counterpartyMasked = tx.counterpartyAccountMasked,
            simProfileId = simProfile.id,
            simName = safeSimName,
            isFriendOrSecondarySim = !simProfile.isDefault || simProfile.isRemovedFromDevice || simProfile.isUnknownBucket,
            status = VerifyReasonQueueEntity.STATUS_PENDING,
            createdAt = now,
            updatedAt = now
        )
        val insertedId = verifyReasonQueueDao.insertIgnore(item)
        if (insertedId > 0L) {
            item.copy(id = insertedId)
        } else {
            verifyReasonQueueDao.findByTransactionId(tx.id)
                ?: verifyReasonQueueDao.findByDedupeKey(simScopedDedupe)
        }
    }

    suspend fun getPendingVerifyQueueSnapshot(): List<VerifyReasonQueueEntity> = withContext(Dispatchers.IO) {
        verifyReasonQueueDao.getPendingQueueSnapshot()
    }

    suspend fun getActiveVerifyQueueSnapshot(): List<VerifyReasonQueueEntity> = withContext(Dispatchers.IO) {
        verifyReasonQueueDao.getActiveQueueSnapshot()
    }

    suspend fun findVerifyReasonByTransactionId(transactionId: Long): VerifyReasonQueueEntity? = withContext(Dispatchers.IO) {
        verifyReasonQueueDao.findByTransactionId(transactionId)
    }

    suspend fun findLatestAccountBalance(simProfileId: Long, accountKey: String): Double? = withContext(Dispatchers.IO) {
        simAccountDao.getAccountsForProfileSnapshot(simProfileId)
            .firstOrNull { it.senderName.equals(accountKey, ignoreCase = true) }
            ?.balance
    }

    suspend fun confirmVerifyReasonItem(
        transactionId: Long,
        userReason: String,
        applyAlways: Boolean = false,
        alsoUpdatePastIds: List<Long> = emptyList()
    ): Int = withContext(Dispatchers.IO) {
        val clean = SimIdentityUtils.scrubRawNumbers(
            ReasonCategoryClassifier.sanitizeReasonInput(userReason.trim())
        )
        if (clean.isBlank()) return@withContext 0
        val updated = saveUserReasonHintAndPattern(
            transactionId = transactionId,
            userReason = clean,
            applyAlways = applyAlways,
            alsoUpdatePastIds = alsoUpdatePastIds
        )
        verifyReasonQueueDao.markConfirmedByTransactionId(
            transactionId = transactionId,
            status = VerifyReasonQueueEntity.STATUS_CONFIRMED,
            confirmedReason = clean,
            updatedAt = System.currentTimeMillis()
        )
        updated
    }

    suspend fun markVerifyReasonLater(queueId: Long) = withContext(Dispatchers.IO) {
        verifyReasonQueueDao.updateStatus(
            id = queueId,
            status = VerifyReasonQueueEntity.STATUS_LATER,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun markVerifyReasonLaterByTransactionId(transactionId: Long) = withContext(Dispatchers.IO) {
        val existing = verifyReasonQueueDao.findByTransactionId(transactionId) ?: return@withContext
        verifyReasonQueueDao.updateStatus(
            id = existing.id,
            status = VerifyReasonQueueEntity.STATUS_LATER,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun markVerifyReasonDismissed(queueId: Long) = withContext(Dispatchers.IO) {
        verifyReasonQueueDao.updateStatus(
            id = queueId,
            status = VerifyReasonQueueEntity.STATUS_DISMISSED,
            updatedAt = System.currentTimeMillis()
        )
    }

    // Clear all user data (preserves default categories and resets SIM accounts cleanly)
    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            budgetDao.deleteAllBudgets()
            transactionDao.deleteAllTransactions()
            simAccountDao.deleteAllSimAccounts()
            pendingSmsDao.deleteAllPending()
            handledSmsKeyDao.deleteAll()
            notificationDao.deleteAllNotifications()
            registeredAccountDao.deleteAllRegisteredAccounts()
            detectedAccountCandidateDao.deleteAllCandidates()
            ignoredSenderDao.deleteAllIgnoredSenders()
            learnedReasonPatternDao.deleteAllPatterns()
            savingsContributionDao.deleteAllContributions()
            savingsGoalDao.deleteAllGoals()
            verifyReasonQueueDao.deleteAll()
            preservedMoneyDao.deleteAll()
            categoryDao.deleteCustomCategories()
            if (categoryDao.getCategoryCount() == 0) {
                categoryDao.insertAll(DefaultCategories.allDefaults)
            }
            ensureMainSimInTx()
        }
    }

    // ---------------- Preserved Money (v1.2.1) ----------------

    fun observeActivePreservedMoneyForSim(simProfileId: Long): Flow<List<PreservedMoneyEntity>> =
        preservedMoneyDao.observeActiveForSim(simProfileId)

    suspend fun getActivePreservedMoneyForSimSnapshot(simProfileId: Long): List<PreservedMoneyEntity> =
        withContext(Dispatchers.IO) { preservedMoneyDao.getActiveForSimSnapshot(simProfileId) }

    suspend fun getAllPreservedMoneySnapshot(): List<PreservedMoneyEntity> =
        withContext(Dispatchers.IO) { preservedMoneyDao.getAllSnapshot() }

    suspend fun addPreservedMoney(
        reason: String,
        amount: Double,
        simProfileId: Long = _activeSimProfileId.value,
        payDateEpochMillis: Long? = null,
        accountKey: String? = null,
        note: String = ""
    ): Long = withContext(Dispatchers.IO) {
        val cleanReason = SimIdentityUtils.scrubRawNumbers(reason.trim())
        require(cleanReason.isNotBlank()) { "Reason is required." }
        require(amount.isFinite() && amount > 0.0) { "Amount must be greater than zero." }
        val now = System.currentTimeMillis()
        preservedMoneyDao.insert(
            PreservedMoneyEntity(
                simProfileId = simProfileId,
                reason = cleanReason,
                amount = amount,
                payDateEpochMillis = payDateEpochMillis,
                accountKey = accountKey?.trim()?.takeIf { it.isNotBlank() },
                note = SimIdentityUtils.scrubRawNumbers(note.trim()),
                status = PreservedMoneyEntity.STATUS_ACTIVE,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updatePreservedMoney(item: PreservedMoneyEntity) = withContext(Dispatchers.IO) {
        val cleanReason = SimIdentityUtils.scrubRawNumbers(item.reason.trim())
        require(cleanReason.isNotBlank()) { "Reason is required." }
        require(item.amount.isFinite() && item.amount > 0.0) { "Amount must be greater than zero." }
        val existing = preservedMoneyDao.getById(item.id)
        val payDateChanged = existing != null && existing.payDateEpochMillis != item.payDateEpochMillis
        preservedMoneyDao.update(
            item.copy(
                reason = cleanReason,
                accountKey = item.accountKey?.trim()?.takeIf { it.isNotBlank() },
                note = SimIdentityUtils.scrubRawNumbers(item.note.trim()),
                reminderNotifiedAt = if (payDateChanged) null else item.reminderNotifiedAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePreservedMoney(id: Long) = withContext(Dispatchers.IO) {
        preservedMoneyDao.deleteById(id)
    }

    suspend fun cancelPreservedMoney(id: Long) = withContext(Dispatchers.IO) {
        preservedMoneyDao.markCancelled(id = id, updatedAt = System.currentTimeMillis())
    }

    /**
     * Marks an active preservation as PAID (releasing the preserved reserve).
     * When [recordExpense] is true, records a matching EXPENSE transaction using the reason name
     * and adjusts the linked account's post-anchor delta so total balance drops once and
     * free-to-spend remains honest with zero double-counting.
     */
    suspend fun markPreservedMoneyPaid(
        id: Long,
        recordExpense: Boolean,
        categoryId: Long? = null,
        paidAtEpochMillis: Long = System.currentTimeMillis()
    ): Long? = withContext(Dispatchers.IO) {
        database.withTransaction {
            val item = preservedMoneyDao.getById(id) ?: return@withTransaction null
            if (item.status != PreservedMoneyEntity.STATUS_ACTIVE) {
                return@withTransaction item.paidExpenseTxId
            }
            val recordedTxId: Long? = if (recordExpense) {
                val resolvedCategoryId = categoryId ?: resolveDefaultExpenseCategoryId()
                val paymentLabel = item.accountKey?.let { key ->
                    ProviderRegistry.findByKey(key)?.shortLabel ?: key.removePrefix("CUSTOM_")
                } ?: "Cash"
                val cleanNote = if (item.note.isNotBlank()) {
                    "${item.reason} — ${item.note}"
                } else {
                    item.reason
                }
                val insertedId = transactionDao.insertTransaction(
                    TransactionEntity(
                        title = item.reason,
                        amount = item.amount,
                        type = TransactionType.EXPENSE,
                        categoryId = resolvedCategoryId,
                        dateEpochMillis = paidAtEpochMillis,
                        note = SimIdentityUtils.scrubRawNumbers(cleanNote),
                        paymentMethod = paymentLabel,
                        source = TransactionSource.MANUAL,
                        isApproved = true,
                        createdAt = paidAtEpochMillis,
                        simProfileId = item.simProfileId,
                        isNoteUserEdited = true,
                        reasonSource = TransactionEntity.REASON_SOURCE_USER_EDITED,
                        accountKey = item.accountKey
                    )
                )
                if (!item.accountKey.isNullOrBlank()) {
                    val account = simAccountDao.getAccount(item.simProfileId, item.accountKey)
                    if (account != null) {
                        val updatedDelta = account.postAnchorDelta - item.amount
                        val updatedCount = account.postAnchorAdjustmentCount + 1
                        simAccountDao.upsertSimAccount(
                            account.copy(
                                balance = (account.balance - item.amount).coerceAtLeast(0.0),
                                postAnchorDelta = updatedDelta,
                                postAnchorAdjustmentCount = updatedCount,
                                updatedAt = paidAtEpochMillis
                            )
                        )
                    }
                }
                insertedId
            } else {
                null
            }
            preservedMoneyDao.markPaid(
                id = id,
                paidExpenseTxId = recordedTxId,
                updatedAt = paidAtEpochMillis
            )
            recordedTxId
        }
    }

    private suspend fun resolveDefaultExpenseCategoryId(): Long {
        val cats = categoryDao.getAllCategoriesSnapshot()
        if (cats.isEmpty()) {
            categoryDao.insertAll(DefaultCategories.allDefaults)
        }
        val refreshed = categoryDao.getAllCategoriesSnapshot()
        return refreshed.firstOrNull {
            it.type == TransactionType.EXPENSE && it.name.equals("Other", ignoreCase = true)
        }?.id ?: refreshed.firstOrNull { it.type == TransactionType.EXPENSE }?.id ?: 1L
    }

    /**
     * Checks active preservations whose optional pay date has arrived (today or overdue)
     * and that have not been notified yet. Marks them notified and inserts an in-app
     * NotificationEntity inside a transaction so duplicate reminders never fire.
     */
    suspend fun checkAndRecordDuePreservations(
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<PreservedMoneyEntity> = withContext(Dispatchers.IO) {
        val today = java.time.Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
        database.withTransaction {
            val all = preservedMoneyDao.getAllSnapshot()
            val due = all.filter { item ->
                if (item.status != PreservedMoneyEntity.STATUS_ACTIVE) return@filter false
                if (item.reminderNotifiedAt != null) return@filter false
                val payMillis = item.payDateEpochMillis ?: return@filter false
                val payDate = java.time.Instant.ofEpochMilli(payMillis).atZone(zoneId).toLocalDate()
                !payDate.isAfter(today)
            }
            for (item in due) {
                preservedMoneyDao.markReminderNotified(item.id, nowEpochMillis, nowEpochMillis)
                notificationDao.insertNotification(
                    NotificationEntity(
                        title = "Pay day reminder: ${item.reason}",
                        message = "Your preserved ${String.format(Locale.US, "%,.0f", item.amount)} ETB for ${item.reason} is due.",
                        type = "PRESERVATION",
                        dedupeKey = "preservation_due_${item.id}",
                        timestamp = nowEpochMillis,
                        simProfileId = item.simProfileId
                    )
                )
            }
            due
        }
    }
}

