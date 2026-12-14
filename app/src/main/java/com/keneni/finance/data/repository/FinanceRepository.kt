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
import com.keneni.finance.data.local.entity.NotificationEntity
import com.keneni.finance.data.local.entity.PendingSmsEntity
import com.keneni.finance.data.local.entity.RegisteredAccountEntity
import com.keneni.finance.data.local.entity.SimAccountEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.CustomAccountMatchSpec
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.LocalSmsTransactionParser
import com.keneni.finance.sms.ParsedSmsIncome
import com.keneni.finance.sms.ParsedSmsMovement
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SimBadgePalette
import com.keneni.finance.sms.SimDeviceSubscription
import com.keneni.finance.sms.SimIdentityUtils
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsCategorizer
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

    private val _activeSimProfileId = MutableStateFlow(SimProfileEntity.MAIN_SIM_ID)
    val activeSimProfileId: StateFlow<Long> = _activeSimProfileId.asStateFlow()

    private val _dismissedCandidateIdsInSession = MutableStateFlow<Set<Long>>(emptySet())
    val dismissedCandidateIdsInSession: StateFlow<Set<Long>> =
        _dismissedCandidateIdsInSession.asStateFlow()

    fun dismissCandidateForSession(candidateId: Long) {
        _dismissedCandidateIdsInSession.value = _dismissedCandidateIdsInSession.value + candidateId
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
        defaultSmsSubId: Int? = null
    ): List<SimProfileEntity> = withContext(Dispatchers.IO) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            var main = ensureMainSimInTx()
            val allProfiles = simProfileDao.getAllSimProfilesSnapshot().toMutableList()

            if (activeSubs.isEmpty()) {
                return@withTransaction allProfiles
            }

            // Bind Main SIM cleanly if it has no subscriptionId yet
            if (main.subscriptionId == null) {
                val primarySub = activeSubs.firstOrNull { it.slotIndex == 0 }
                    ?: activeSubs.firstOrNull { it.subscriptionId == defaultSmsSubId }
                    ?: if (activeSubs.size == 1) activeSubs.first() else null

                if (primarySub != null && allProfiles.none { it.subscriptionId == primarySub.subscriptionId }) {
                    val updatedMain = main.copy(
                        subscriptionId = primarySub.subscriptionId,
                        slotIndex = primarySub.slotIndex,
                        carrierName = primarySub.carrierName.ifBlank { main.carrierName },
                        maskedNumber = primarySub.maskedNumber ?: main.maskedNumber,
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
                        lastSeenAt = now
                    )
                    if (refreshed != existing) {
                        simProfileDao.updateSimProfile(refreshed)
                        val idx = allProfiles.indexOfFirst { it.id == refreshed.id }
                        if (idx >= 0) allProfiles[idx] = refreshed
                    }
                } else {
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
                        createdAt = now,
                        lastSeenAt = now
                    )
                    val newId = simProfileDao.insertSimProfile(newProfile)
                    allProfiles.add(newProfile.copy(id = newId))
                }
            }

            simProfileDao.getAllSimProfilesSnapshot()
        }
    }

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
        smsFingerprintMasked: String?
    ): SimProfileEntity {
        val now = System.currentTimeMillis()
        val safeMaskedNum = SimIdentityUtils.maskDigitsOnly(maskedNumber)
        val safeCarrier = carrierName?.let { SimIdentityUtils.formatCarrierOrLabel(it) }?.takeIf { it.isNotBlank() }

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
                return updated
            }

            val all = simProfileDao.getAllSimProfilesSnapshot()
            val main = ensureMainSimInTx()
            val anyBoundNonUnknown = all.any { !it.isUnknownBucket && it.subscriptionId != null }
            val canBindToMain = main.subscriptionId == null &&
                !anyBoundNonUnknown &&
                (slotIndex == null || slotIndex == 0)

            if (canBindToMain) {
                val bound = main.copy(
                    subscriptionId = subscriptionId,
                    slotIndex = slotIndex ?: main.slotIndex ?: 0,
                    carrierName = safeCarrier ?: main.carrierName,
                    maskedNumber = safeMaskedNum ?: main.maskedNumber,
                    lastSeenAt = now
                )
                simProfileDao.updateSimProfile(bound)
                return bound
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
                createdAt = now,
                lastSeenAt = now
            )
            val newId = simProfileDao.insertSimProfile(created)
            return created.copy(id = newId)
        }

        // Fallback 1: Unique masked phone number match on existing non-unknown profiles
        val cleanFp = SimIdentityUtils.maskDigitsOnly(smsFingerprintMasked)
        if (cleanFp != null) {
            val allNonUnknown = simProfileDao.getAllSimProfilesSnapshot().filter { !it.isUnknownBucket }
            val phoneMatched = allNonUnknown.filter { it.maskedNumber == cleanFp }
            if (phoneMatched.size == 1) {
                val matched = phoneMatched.first()
                simProfileDao.updateSimProfile(matched.copy(lastSeenAt = now))
                return matched
            }
            val accountsWithFp = simAccountDao.getAllSimAccountsSnapshot()
                .filter { it.accountDigitsMasked == cleanFp }
                .map { it.simProfileId }
                .distinct()
            if (accountsWithFp.size == 1) {
                val matched = allNonUnknown.firstOrNull { it.id == accountsWithFp.first() }
                if (matched != null) return matched
            }
        }

        // Fallback 2: Cannot determine SIM safely -> honest "Unknown SIM" bucket (never silently assume Main!)
        return getOrCreateUnknownBucketInTx()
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
        detected: DetectedAccountBalance
    ) {
        val accountKey = detected.canonicalAccountKey
        val existing = simAccountDao.getAccount(simProfileId, accountKey)
        val shouldUpdateBalance = existing == null || detected.dateEpochMillis >= existing.dateEpochMillis
        val cleanDetectedReason = ReasonCategoryClassifier.sanitizeReasonInput(
            SimIdentityUtils.scrubRawNumbers(detected.reason)
        )
        val cleanExistingReason = existing?.reason?.let {
            ReasonCategoryClassifier.sanitizeReasonInput(it)
        }.orEmpty()
        val mergedReason = when {
            cleanDetectedReason.isNotBlank() && shouldUpdateBalance -> cleanDetectedReason
            cleanExistingReason.isNotBlank() -> cleanExistingReason
            else -> cleanDetectedReason
        }
        val mergedDigits = SimIdentityUtils.maskDigitsOnly(detected.simFingerprintMasked)
            ?: existing?.accountDigitsMasked.orEmpty()

        if (shouldUpdateBalance) {
            simAccountDao.upsertSimAccount(
                SimAccountEntity(
                    id = existing?.id ?: 0L,
                    simProfileId = simProfileId,
                    senderName = accountKey,
                    balance = detected.balance,
                    dateEpochMillis = detected.dateEpochMillis,
                    snippetMasked = SimIdentityUtils.scrubRawNumbers(detected.snippet),
                    accountDigitsMasked = mergedDigits,
                    reason = mergedReason,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else if (existing != null && mergedDigits.isNotEmpty() && existing.accountDigitsMasked.isEmpty()) {
            simAccountDao.upsertSimAccount(existing.copy(accountDigitsMasked = mergedDigits))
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

    data class RegisteredAccountImportResult(
        val account: RegisteredAccountEntity,
        val importedMovementsCount: Int
    )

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
        if (ignoredSenderDao.isSenderIgnored(inspection.senderKey)) return@withContext null

        database.withTransaction {
            val simProfile = explicitSimProfileId?.let { simProfileDao.getSimProfileById(it) }
                ?: resolveSimProfileForSmsInTx(
                    subscriptionId = subscriptionId,
                    slotIndex = simSlotIndex,
                    carrierName = carrierName,
                    maskedNumber = maskedNumber,
                    smsFingerprintMasked = inspection.maskedAccountTail
                )

            val existing = detectedAccountCandidateDao.findCandidate(
                senderKey = inspection.senderKey,
                maskedAccountTail = inspection.maskedAccountTail,
                simProfileId = simProfile.id
            )
            val now = System.currentTimeMillis()
            val candidateToSave = if (existing == null) {
                DetectedAccountCandidateEntity(
                    senderKey = inspection.senderKey,
                    rawSender = inspection.rawSender,
                    suggestedName = inspection.suggestedDisplayName,
                    maskedAccountTail = inspection.maskedAccountTail,
                    sampleSnippet = inspection.cleanSnippet,
                    detectedBalance = inspection.detectedBalance,
                    detectedAmount = inspection.detectedAmount,
                    isIncoming = inspection.isIncoming,
                    confidenceScore = inspection.confidenceScore,
                    latestSmsDateMillis = timestampMillis,
                    simProfileId = simProfile.id,
                    status = DetectedAccountCandidateEntity.STATUS_PENDING,
                    createdAt = now,
                    updatedAt = now
                )
            } else {
                val useIncomingDate = timestampMillis >= existing.latestSmsDateMillis
                existing.copy(
                    rawSender = inspection.rawSender.ifBlank { existing.rawSender },
                    suggestedName = existing.suggestedName.ifBlank { inspection.suggestedDisplayName },
                    sampleSnippet = if (useIncomingDate) inspection.cleanSnippet else existing.sampleSnippet,
                    detectedBalance = if (useIncomingDate) (inspection.detectedBalance ?: existing.detectedBalance) else (existing.detectedBalance ?: inspection.detectedBalance),
                    detectedAmount = if (useIncomingDate) (inspection.detectedAmount ?: existing.detectedAmount) else (existing.detectedAmount ?: inspection.detectedAmount),
                    isIncoming = if (useIncomingDate) (inspection.isIncoming ?: existing.isIncoming) else (existing.isIncoming ?: inspection.isIncoming),
                    confidenceScore = maxOf(existing.confidenceScore, inspection.confidenceScore),
                    latestSmsDateMillis = maxOf(existing.latestSmsDateMillis, timestampMillis),
                    status = DetectedAccountCandidateEntity.STATUS_PENDING,
                    updatedAt = now
                )
            }
            val savedId = detectedAccountCandidateDao.upsertCandidate(candidateToSave)
            candidateToSave.copy(id = existing?.id ?: savedId)
        }
    }

    suspend fun ignoreCandidateSender(candidate: DetectedAccountCandidateEntity) =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                ignoredSenderDao.upsertIgnoredSender(
                    IgnoredSenderEntity(
                        senderKey = candidate.senderKey,
                        rawSender = candidate.rawSender,
                        displayLabel = candidate.suggestedName.ifBlank { candidate.rawSender },
                        maskedAccountTail = candidate.maskedAccountTail,
                        simProfileId = candidate.simProfileId,
                        createdAt = System.currentTimeMillis()
                    )
                )
                detectedAccountCandidateDao.deleteBySenderKey(candidate.senderKey)
            }
        }

    suspend fun allowIgnoredSenderAgain(senderKey: String) = withContext(Dispatchers.IO) {
        ignoredSenderDao.deleteBySenderKey(senderKey)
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
                detectedAccountCandidateDao.deleteBySenderKey(accountKey)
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
                            smsFingerprintMasked = fingerprint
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
                            smsFingerprintMasked = fingerprint
                        )
                    }

                    if (bal != null && !latestBalancesBySim.containsKey(simProfile.id)) {
                        latestBalancesBySim[simProfile.id] = bal.copy(simProfileId = simProfile.id)
                    }
                    if (mov != null) {
                        movementsBySim.getOrPut(simProfile.id) { mutableListOf() }.add(mov)
                    }
                }

                // Ensure the newly added account creates a Home card on the candidate's SIM even if only a movement alert existed
                val targetSimId = fallbackSimProfileId ?: candidate?.simProfileId ?: ensureMainSimInTx().id
                if (latestBalancesBySim.isEmpty() && candidate != null) {
                    val initialBal = candidate.detectedBalance
                        ?: if (candidate.isIncoming == true) (candidate.detectedAmount ?: 0.0) else 0.0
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
                            customColorHex = savedEntity.colorHex
                        )
                    )
                } else {
                    latestBalancesBySim.forEach { (simId, bal) ->
                        upsertSimAccountInTx(simId, bal)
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
    ): Int = withContext(Dispatchers.IO) {
        if (messages.isEmpty()) return@withContext 0
        ensureMainSimProfile()
        ensureDefaultCategories()

        val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        val ignoredKeys = ignoredSenderDao.getAllIgnoredSendersSnapshot().map { it.senderKey }.toSet()
        val groupedMovements = mutableListOf<Pair<Long, ParsedSmsMovement>>()
        val latestBalancesBySimKey = linkedMapOf<Pair<Long, String>, Pair<Long, DetectedAccountBalance>>()
        val candidateCandidates = mutableListOf<Triple<RawSmsMessage, com.keneni.finance.sms.UnknownBankDetectionResult, Long>>()

        // Traverse newest-first so first balance per (sim, accountKey) is latest
        val sortedDesc = messages.sortedByDescending { it.dateEpochMillis }
        database.withTransaction {
            for (msg in sortedDesc) {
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
                        if (inspection.qualifies && inspection.senderKey !in ignoredKeys) {
                            val simProfile = resolveSimProfileForSmsInTx(
                                subscriptionId = msg.subscriptionId,
                                slotIndex = msg.simSlotIndex,
                                carrierName = null,
                                maskedNumber = null,
                                smsFingerprintMasked = inspection.maskedAccountTail
                            )
                            candidateCandidates.add(Triple(msg, inspection, simProfile.id))
                        }
                    }
                    continue
                }

                val fingerprint = detectedBal?.simFingerprintMasked
                    ?: parsedMov?.simFingerprintMasked
                    ?: msg.simFingerprintMasked

                val simProfile = resolveSimProfileForSmsInTx(
                    subscriptionId = msg.subscriptionId,
                    slotIndex = msg.simSlotIndex,
                    carrierName = null,
                    maskedNumber = null,
                    smsFingerprintMasked = fingerprint
                )

                if (detectedBal != null) {
                    val key = simProfile.id to detectedBal.canonicalAccountKey
                    if (!latestBalancesBySimKey.containsKey(key)) {
                        latestBalancesBySimKey[key] = simProfile.id to detectedBal.copy(simProfileId = simProfile.id)
                    }
                }
                if (parsedMov != null) {
                    groupedMovements.add(simProfile.id to parsedMov)
                }
            }

            latestBalancesBySimKey.values.forEach { (simId, bal) ->
                upsertSimAccountInTx(simId, bal)
            }

            // Record newest candidate per (senderKey, maskedAccountTail, simProfileId)
            val seenCandidateKeys = mutableSetOf<Triple<String, String, Long>>()
            val now = System.currentTimeMillis()
            for ((msg, inspection, simId) in candidateCandidates) {
                val dedupe = Triple(inspection.senderKey, inspection.maskedAccountTail, simId)
                if (!seenCandidateKeys.add(dedupe)) continue
                val existing = detectedAccountCandidateDao.findCandidate(
                    senderKey = inspection.senderKey,
                    maskedAccountTail = inspection.maskedAccountTail,
                    simProfileId = simId
                )
                if (existing == null) {
                    detectedAccountCandidateDao.upsertCandidate(
                        DetectedAccountCandidateEntity(
                            senderKey = inspection.senderKey,
                            rawSender = inspection.rawSender,
                            suggestedName = inspection.suggestedDisplayName,
                            maskedAccountTail = inspection.maskedAccountTail,
                            sampleSnippet = inspection.cleanSnippet,
                            detectedBalance = inspection.detectedBalance,
                            detectedAmount = inspection.detectedAmount,
                            isIncoming = inspection.isIncoming,
                            confidenceScore = inspection.confidenceScore,
                            latestSmsDateMillis = msg.dateEpochMillis,
                            simProfileId = simId,
                            status = DetectedAccountCandidateEntity.STATUS_PENDING,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else if (msg.dateEpochMillis > existing.latestSmsDateMillis) {
                    detectedAccountCandidateDao.upsertCandidate(
                        existing.copy(
                            sampleSnippet = inspection.cleanSnippet,
                            detectedBalance = inspection.detectedBalance ?: existing.detectedBalance,
                            detectedAmount = inspection.detectedAmount ?: existing.detectedAmount,
                            isIncoming = inspection.isIncoming ?: existing.isIncoming,
                            confidenceScore = maxOf(existing.confidenceScore, inspection.confidenceScore),
                            latestSmsDateMillis = msg.dateEpochMillis,
                            status = DetectedAccountCandidateEntity.STATUS_PENDING,
                            updatedAt = now
                        )
                    )
                }
            }
        }

        // Import movements grouped by target SIM
        var totalImported = 0
        groupedMovements
            .groupBy({ it.first }, { it.second })
            .forEach { (simId, movs) ->
                totalImported += importSmsMovements(
                    movements = movs,
                    isLiveSms = false,
                    explicitSimProfileId = simId
                )
            }
        totalImported
    }

    data class InboxImportResult(
        val importedCount: Int,
        val historyBySim: Map<Long, com.keneni.finance.sms.ParsedAccountHistory>
    )

    suspend fun scanAndImportInbox(
        messages: List<RawSmsMessage>,
        isUserTriggered: Boolean = false
    ): InboxImportResult = withContext(Dispatchers.IO) {
        if (messages.isEmpty()) return@withContext InboxImportResult(0, emptyMap())
        ensureMainSimProfile()
        ensureDefaultCategories()

        val customSpecs = registeredAccountDao.getAllRegisteredAccountsSnapshot().map { it.toMatchSpec() }
        val ignoredKeys = ignoredSenderDao.getAllIgnoredSendersSnapshot().map { it.senderKey }.toSet()
        val messagesBySim = linkedMapOf<Long, MutableList<RawSmsMessage>>()
        val candidateCandidates = mutableListOf<Triple<RawSmsMessage, com.keneni.finance.sms.UnknownBankDetectionResult, Long>>()

        database.withTransaction {
            for (msg in messages.sortedByDescending { it.dateEpochMillis }) {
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
                        if (inspection.qualifies && inspection.senderKey !in ignoredKeys) {
                            val simProfile = resolveSimProfileForSmsInTx(
                                subscriptionId = msg.subscriptionId,
                                slotIndex = msg.simSlotIndex,
                                carrierName = null,
                                maskedNumber = null,
                                smsFingerprintMasked = inspection.maskedAccountTail
                            )
                            candidateCandidates.add(Triple(msg, inspection, simProfile.id))
                        }
                    }
                    continue
                }

                val fingerprint = detectedBal?.simFingerprintMasked
                    ?: parsedMov?.simFingerprintMasked
                    ?: msg.simFingerprintMasked

                val simProfile = resolveSimProfileForSmsInTx(
                    subscriptionId = msg.subscriptionId,
                    slotIndex = msg.simSlotIndex,
                    carrierName = null,
                    maskedNumber = null,
                    smsFingerprintMasked = fingerprint
                )
                messagesBySim.getOrPut(simProfile.id) { mutableListOf() }.add(msg)
            }

            val seenCandidateKeys = mutableSetOf<Triple<String, String, Long>>()
            val now = System.currentTimeMillis()
            for ((msg, inspection, simId) in candidateCandidates) {
                val dedupe = Triple(inspection.senderKey, inspection.maskedAccountTail, simId)
                if (!seenCandidateKeys.add(dedupe)) continue
                val existing = detectedAccountCandidateDao.findCandidate(
                    senderKey = inspection.senderKey,
                    maskedAccountTail = inspection.maskedAccountTail,
                    simProfileId = simId
                )
                if (existing == null) {
                    detectedAccountCandidateDao.upsertCandidate(
                        DetectedAccountCandidateEntity(
                            senderKey = inspection.senderKey,
                            rawSender = inspection.rawSender,
                            suggestedName = inspection.suggestedDisplayName,
                            maskedAccountTail = inspection.maskedAccountTail,
                            sampleSnippet = inspection.cleanSnippet,
                            detectedBalance = inspection.detectedBalance,
                            detectedAmount = inspection.detectedAmount,
                            isIncoming = inspection.isIncoming,
                            confidenceScore = inspection.confidenceScore,
                            latestSmsDateMillis = msg.dateEpochMillis,
                            simProfileId = simId,
                            status = DetectedAccountCandidateEntity.STATUS_PENDING,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else if (msg.dateEpochMillis > existing.latestSmsDateMillis) {
                    detectedAccountCandidateDao.upsertCandidate(
                        existing.copy(
                            sampleSnippet = inspection.cleanSnippet,
                            detectedBalance = inspection.detectedBalance ?: existing.detectedBalance,
                            detectedAmount = inspection.detectedAmount ?: existing.detectedAmount,
                            isIncoming = inspection.isIncoming ?: existing.isIncoming,
                            confidenceScore = maxOf(existing.confidenceScore, inspection.confidenceScore),
                            latestSmsDateMillis = msg.dateEpochMillis,
                            status = DetectedAccountCandidateEntity.STATUS_PENDING,
                            updatedAt = now
                        )
                    )
                }
            }
        }

        val historyBySim = linkedMapOf<Long, com.keneni.finance.sms.ParsedAccountHistory>()
        var importedCount = 0
        for ((simId, simMessages) in messagesBySim) {
            val parsedHistory = LocalSmsTransactionParser.parseAccountHistory(simMessages, customSpecs)
            val taggedHistory = parsedHistory.copy(
                latestBalances = parsedHistory.latestBalances.map { it.copy(simProfileId = simId) }
            )
            historyBySim[simId] = taggedHistory
            taggedHistory.latestBalances.forEach { bal ->
                saveSimAccountBalance(simId, bal)
            }
            if (taggedHistory.allMovements.isNotEmpty()) {
                importedCount += importSmsMovements(
                    movements = taggedHistory.allMovements,
                    isLiveSms = false,
                    explicitSimProfileId = simId
                )
            }
        }
        InboxImportResult(importedCount = importedCount, historyBySim = historyBySim)
    }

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
            val existingSmsTxs = transactionDao
                .getAllTransactionsForBackupSnapshot()
                .filter { it.source == TransactionSource.SMS }
                .toMutableList()

            val ordered = movements
                .filter { it.amount > 0.0 }
                .sortedBy { it.dateEpochMillis }

            val newlyImported = mutableListOf<Pair<SimProfileEntity, ParsedSmsMovement>>()
            val seenBatchKeys = mutableSetOf<String>()

            for (movement in ordered) {
                val targetProfile = explicitSimProfileId?.let { id ->
                    simProfileDao.getSimProfileById(id)
                } ?: resolveSimProfileForSmsInTx(
                    subscriptionId = movement.subscriptionId,
                    slotIndex = movement.simSlotIndex,
                    carrierName = null,
                    maskedNumber = null,
                    smsFingerprintMasked = movement.simFingerprintMasked
                )
                val targetSimId = targetProfile.id
                val simScopedKey = if (targetSimId == SimProfileEntity.MAIN_SIM_ID) {
                    movement.dedupeKey
                } else {
                    "SIM:$targetSimId:${movement.dedupeKey}"
                }

                if (!seenBatchKeys.add(simScopedKey)) continue
                if (handledSmsKeyDao.hasKey(simScopedKey)) continue

                // Prevent duplicating pre-v1.1.2 already-imported SMS into Unknown SIM during OEM rescans without sub_id
                if (targetProfile.isUnknownBucket && handledSmsKeyDao.hasKey(movement.dedupeKey)) {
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
                    continue
                }

                val targetType = if (movement.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE
                val methodLabel = movement.accountDisplayName
                val alreadyInRoom = existingSmsTxs.any { tx ->
                    tx.simProfileId == targetSimId &&
                        tx.type == targetType &&
                        tx.paymentMethod.equals(methodLabel, ignoreCase = true) &&
                        abs(tx.amount - movement.amount) <= 0.01 &&
                        abs(tx.dateEpochMillis - movement.dateEpochMillis) <= 5_000L
                }
                if (alreadyInRoom) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(simScopedKey))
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
                    note = SimIdentityUtils.scrubRawNumbers(categorized.displayReason),
                    paymentMethod = methodLabel,
                    source = TransactionSource.SMS,
                    isApproved = true,
                    createdAt = movement.dateEpochMillis,
                    counterpartyAccountMasked = SimIdentityUtils.maskDigitsOnly(movement.counterpartyAccountMasked)
                        ?: movement.counterpartyAccountMasked,
                    simProfileId = targetSimId,
                    smsSubscriptionId = movement.subscriptionId
                )
                val insertedId = transactionDao.insertTransaction(txEntity)
                existingSmsTxs.add(txEntity.copy(id = insertedId))
                handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(simScopedKey))
                if (legacyKey != null) {
                    handledSmsKeyDao.insertIgnore(HandledSmsKeyEntity(legacyKey))
                }
                newlyImported.add(targetProfile to movement)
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
        BackupExportCodec.encodeJsonBackup(
            categories = categories,
            transactions = transactions,
            settings = settings,
            simProfiles = simProfiles,
            simAccounts = simAccounts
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
            categoryDao.deleteCustomCategories()
            if (categoryDao.getCategoryCount() == 0) {
                categoryDao.insertAll(DefaultCategories.allDefaults)
            }
            ensureMainSimInTx()
        }
    }
}
