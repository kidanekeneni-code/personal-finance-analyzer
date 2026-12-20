package com.keneni.finance.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.keneni.finance.FinanceApplication
import com.keneni.finance.MainActivity
import com.keneni.finance.data.local.FinanceDatabase
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.SecurityMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Local-only SMS BroadcastReceiver protected by BROADCAST_SMS permission.
 * Resolves the receiving SIM subscription/slot/masked fingerprint strictly so
 * secondary or borrowed SIM traffic never mixes into Main SIM, supports
 * user-registered custom bank senders, and flags unknown financial SMS candidates.
 */
class SmsTransactionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val appContext = context.applicationContext ?: context

        val hasPermission = SmsPermissionHelper.hasReceiveSmsPermission(appContext)
        if (!hasPermission) return

        val smsMessages = runCatching {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        }.getOrNull()
        if (smsMessages.isNullOrEmpty()) return

        val subId = runCatching { SimIdentityUtils.resolveSubscriptionIdFromIntent(intent) }.getOrNull()
        val slotIndex = runCatching { SimIdentityUtils.resolveSlotIndexFromIntent(intent) }.getOrNull()
        val groupedBySender = smsMessages.groupBy { it.originatingAddress.orEmpty() }
        val pendingResult = goAsync()
        val receiverExceptionHandler = CoroutineExceptionHandler { _, _ -> }

        CoroutineScope(SupervisorJob() + Dispatchers.IO + receiverExceptionHandler).launch {
            try {
                val app = appContext as? FinanceApplication
                val prefsRepo = app?.container?.userPreferencesRepository
                    ?: UserPreferencesRepository(appContext)
                val prefs = prefsRepo.userPreferences.first()
                if (!prefs.smsDetectionEnabled) {
                    val firstSender = groupedBySender.keys.firstOrNull().orEmpty()
                    runCatching {
                        prefsRepo.recordLiveSmsDiagnostic(
                            timestampMillis = System.currentTimeMillis(),
                            sender = firstSender,
                            classification = "SKIPPED",
                            popupShown = false,
                            reason = "SMS detection is off"
                        )
                    }
                    return@launch
                }

                val repository = app?.container?.financeRepository
                    ?: FinanceRepository(FinanceDatabase.getInstance(appContext))

                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
                val matchedSub = subId?.let { id -> activeSubs.firstOrNull { it.subscriptionId == id } }
                val customSpecs = repository.getRegisteredCustomAccountSpecs()

                for ((sender, rawParts) in groupedBySender) {
                    val smsParts = rawParts.map { part ->
                        SmsPart(
                            body = part.messageBody.orEmpty(),
                            timestampMillis = part.timestampMillis,
                            indexOnIcc = runCatching { part.indexOnIcc }.getOrDefault(-1)
                        )
                    }
                    val (fullBody, timestampMillis) = assembleMultipartSms(
                        parts = smsParts,
                        fallbackTimestampMillis = System.currentTimeMillis()
                    )
                    val resolvedSlot = slotIndex ?: matchedSub?.slotIndex

                    val classified = classifyLiveSms(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis,
                        customAccounts = customSpecs,
                        subscriptionId = subId,
                        simSlotIndex = resolvedSlot
                    )

                    val parsedMovement = classified.movement
                    val parsedBalance = classified.balanceAlert

                    if (parsedMovement == null && parsedBalance == null) {
                        runCatching {
                            prefsRepo.recordLiveSmsDiagnostic(
                                timestampMillis = timestampMillis,
                                sender = classified.displaySender,
                                classification = classified.classification.name,
                                popupShown = false,
                                reason = classified.detailReason
                            )
                        }
                        continue
                    }

                    val accountKey = parsedBalance?.canonicalAccountKey ?: parsedMovement!!.canonicalAccountKey
                    val displayName = parsedBalance?.accountDisplayName ?: parsedMovement!!.accountDisplayName
                    val fingerprint = SimIdentityUtils.normalizeAccountTail(
                        parsedBalance?.simFingerprintMasked ?: parsedMovement?.simFingerprintMasked
                    )

                    val simProfile = repository.resolveSimProfileForSms(
                        subscriptionId = subId,
                        slotIndex = resolvedSlot,
                        carrierName = matchedSub?.carrierName,
                        maskedNumber = matchedSub?.maskedNumber,
                        smsFingerprintMasked = fingerprint.ifBlank { null }
                    )

                    if (repository.isSenderIgnoredForSim(accountKey, simProfile.id, fingerprint)) {
                        runCatching {
                            prefsRepo.recordLiveSmsDiagnostic(
                                timestampMillis = timestampMillis,
                                sender = displayName,
                                classification = classified.classification.name,
                                popupShown = false,
                                reason = "Sender ignored for SIM"
                            )
                        }
                        continue
                    }

                    val isConfirmed = repository.isAccountConfirmedOnSim(
                        simProfileId = simProfile.id,
                        accountKey = accountKey,
                        displayName = displayName,
                        maskedTail = fingerprint
                    )
                    if (!isConfirmed) {
                        val candidate = if (classified.classification == LiveSmsClassification.GENERIC_BANK_TX) {
                            repository.recordUnknownBankCandidateIfQualified(
                                rawSender = sender,
                                body = fullBody,
                                timestampMillis = timestampMillis,
                                subscriptionId = subId,
                                simSlotIndex = resolvedSlot,
                                carrierName = matchedSub?.carrierName,
                                maskedNumber = matchedSub?.maskedNumber
                            )
                        } else {
                            repository.recordCandidateForUnconfirmedAccount(
                                senderKey = accountKey,
                                rawSender = sender.trim().ifBlank { displayName },
                                suggestedName = displayName,
                                maskedAccountTail = fingerprint,
                                cleanSnippet = SimIdentityUtils.scrubRawNumbers(fullBody.take(160)),
                                detectedBalance = parsedBalance?.balance,
                                detectedAmount = parsedMovement?.amount,
                                isIncoming = parsedMovement?.isIncoming,
                                confidenceScore = 100,
                                timestampMillis = timestampMillis,
                                simProfileId = simProfile.id
                            )?.takeIf { it.isNewlyDiscovered }?.candidate
                        }
                        if (candidate != null && !simProfile.isHidden) {
                            postNewAccountDetectedNotification(appContext, candidate, simProfile)
                        }
                    }

                    if (parsedBalance != null && isConfirmed) {
                        repository.saveSimAccountBalance(
                            simProfileId = simProfile.id,
                            detected = parsedBalance.copy(simProfileId = simProfile.id)
                        )
                    }

                    if (parsedMovement == null) {
                        runCatching {
                            prefsRepo.recordLiveSmsDiagnostic(
                                timestampMillis = timestampMillis,
                                sender = displayName,
                                classification = classified.classification.name,
                                popupShown = false,
                                reason = "Balance-only alert (no transaction)"
                            )
                        }
                        continue
                    }

                    // v1.2.0: Save every classified bank/Telebirr/generic transaction even if account
                    // was not previously confirmed so the immediate popup works end-to-end.
                    val imported = repository.importSmsMovements(
                        movements = listOf(parsedMovement),
                        isLiveSms = true,
                        explicitSimProfileId = simProfile.id
                    )

                    val existingTx = repository.findImportedTransactionForMovement(simProfile.id, parsedMovement)
                    val existingQueue = existingTx?.let { repository.findVerifyReasonByTransactionId(it.id) }
                    val isDuplicateUnverified = imported == 0 &&
                        existingTx != null &&
                        !existingTx.isNoteUserEdited &&
                        existingQueue?.status != com.keneni.finance.data.local.entity.VerifyReasonQueueEntity.STATUS_CONFIRMED &&
                        existingQueue?.status != com.keneni.finance.data.local.entity.VerifyReasonQueueEntity.STATUS_DISMISSED

                    val queuedItem = if (imported > 0 || isDuplicateUnverified) {
                        repository.enqueueVerifyReasonForMovement(simProfile, parsedMovement)
                    } else {
                        null
                    }

                    val accountBalance = parsedMovement.reportedBalance
                        ?: parsedBalance?.balance
                        ?: runCatching { repository.findLatestAccountBalance(simProfile.id, accountKey) }.getOrNull()

                    val canOverlay = SmsPermissionHelper.canDrawOverlays(appContext)
                    val canFullScreen = SmsPermissionHelper.canUseFullScreenIntent(appContext)
                    val hasNotifPerm = SmsPermissionHelper.hasNotificationPermission(appContext)
                    val alreadyPopped = queuedItem != null &&
                        VerifyReasonTriggerEvaluator.hasPoppedForTransaction(queuedItem.transactionId)

                    val decision = VerifyReasonTriggerEvaluator.evaluate(
                        verifyPopupEnabled = prefs.verifyPopupEnabled,
                        verifyPopupMode = prefs.verifyPopupMode,
                        verifyPopupOverlayEnabled = prefs.verifyPopupOverlayEnabled,
                        canDrawOverlays = canOverlay,
                        importedCount = imported,
                        movement = parsedMovement,
                        simProfile = simProfile,
                        queuedItem = queuedItem,
                        securityMethod = prefs.securityMethod,
                        canUseFullScreenIntent = canFullScreen,
                        hasNotificationPermission = hasNotifPerm,
                        isDuplicateUnverified = isDuplicateUnverified,
                        hasAlreadyPoppedForTx = alreadyPopped
                    )

                    var popupShown = false
                    var finalReason = decision.diagnosticReason

                    if (decision.shouldTrigger && queuedItem != null) {
                        VerifyReasonTriggerEvaluator.markPoppedForTransaction(queuedItem.transactionId)

                        // (a) Overlay popup activity immediately when granted
                        var startedOverlay = false
                        if (decision.shouldLaunchOverlayActivity) {
                            startedOverlay = runCatching {
                                appContext.startActivity(
                                    VerifyReasonPopupActivity.createIntent(
                                        context = appContext,
                                        balance = if (decision.redactDetails) null else accountBalance
                                    )
                                )
                            }.isSuccess
                            if (startedOverlay) {
                                popupShown = true
                            }
                        }

                        // (b) ALWAYS also post HIGH-importance heads-up RemoteInput notification
                        // (with fullScreenIntent attached when usable) so even if overlay is blocked
                        // by OEM background limits, the user still gets an immediate prompt.
                        if (decision.shouldPostHeadsUpNotification) {
                            VerifyReasonNotificationHelper.postVerifyNotification(
                                context = appContext,
                                item = queuedItem,
                                currencyCode = prefs.currencyCode,
                                languageCode = prefs.languageCode,
                                redactDetails = decision.redactDetails,
                                canUseFullScreenIntent = decision.shouldAttachFullScreenIntent,
                                accountBalance = accountBalance
                            )
                            popupShown = true
                        }

                        if (decision.shouldLaunchOverlayActivity && !startedOverlay) {
                            finalReason = if (decision.shouldPostHeadsUpNotification) {
                                "Overlay launch blocked by OS; heads-up/full-screen posted"
                            } else {
                                "Overlay launch blocked by OS; notification permission missing"
                            }
                        }
                    } else if (imported > 0 && !simProfile.isHidden) {
                        val redactRegular = AppLockSession.shouldRedactSensitivePopup(prefs.securityMethod)
                        postSystemNotification(
                            context = appContext,
                            movement = parsedMovement,
                            simProfile = simProfile,
                            redactDetails = redactRegular
                        )
                    }

                    runCatching {
                        prefsRepo.recordLiveSmsDiagnostic(
                            timestampMillis = timestampMillis,
                            sender = displayName,
                            classification = classified.classification.name,
                            popupShown = popupShown,
                            reason = finalReason
                        )
                    }

                    if (imported > 0 && !parsedMovement.isIncoming && !simProfile.isHidden && !simProfile.isRemovedFromDevice) {
                        val activePreserved = runCatching {
                            repository.getActivePreservedMoneyForSimSnapshot(simProfile.id)
                        }.getOrDefault(emptyList())
                        if (activePreserved.isNotEmpty() && !AppLockSession.shouldRedactSensitivePopup(prefs.securityMethod)) {
                            val warning = com.keneni.finance.ui.util.PreservationCalculator.evaluateSpendWarning(
                                expenseAmount = parsedMovement.amount,
                                currentBalance = accountBalance?.plus(parsedMovement.amount),
                                allPreservations = activePreserved,
                                simProfileId = simProfile.id,
                                accountKey = accountKey
                            )
                            if (warning.shouldWarn) {
                                postPreservationSpendWarningNotification(
                                    context = appContext,
                                    reason = warning.primaryReason,
                                    remainingFree = warning.remainingFreeAfterSpend,
                                    preservedTotal = warning.preservedTotal,
                                    currencyCode = prefs.currencyCode
                                )
                            }
                        }
                    }

                    if (imported > 0 && parsedMovement.isIncoming && !simProfile.isHidden && !simProfile.isRemovedFromDevice) {
                        val eligiblePair = repository.findEligibleIncomeForSavingsPromptAfterImport(
                            simProfileId = simProfile.id,
                            importedMovement = parsedMovement
                        )
                        if (eligiblePair != null) {
                            val (tx, goal) = eligiblePair
                            val currency = prefs.currencyCode
                            if (!AppLockSession.shouldRedactSensitivePopup(prefs.securityMethod)) {
                                postIncomeSavingsPromptNotification(
                                    context = appContext,
                                    transactionId = tx.id,
                                    amount = tx.amount,
                                    goalName = goal.name,
                                    currencyCode = currency
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep live SMS broadcast handling crash-safe on OEM devices
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private fun ensureChannel(context: Context): NotificationManager {
        val channelId = CHANNEL_ID
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "PocketNest Bank Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "PocketNest notifications for detected accounts and money movements."
            }
            notificationManager.createNotificationChannel(channel)
        }
        return notificationManager
    }

    private fun postSystemNotification(
        context: Context,
        movement: ParsedSmsMovement,
        simProfile: SimProfileEntity,
        redactDetails: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val notificationManager = ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (redactDetails) {
            builder
                .setContentTitle("PocketNest · New bank message")
                .setContentText("Unlock PocketNest to view details.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        } else {
            val sign = if (movement.isIncoming) "+" else "-"
            val amtStr = String.format(java.util.Locale.US, "%.2f", movement.amount)
            val simTag = SimIdentityUtils.scrubRawNumbers(simProfile.name)
            val maskedHint = SimIdentityUtils.maskDigitsOnly(simProfile.maskedNumber)
                ?.let { " ($it)" }
                .orEmpty()
            val reasonPart = movement.reason.takeIf { it.isNotBlank() }
                ?.let { " · ${SimIdentityUtils.scrubRawNumbers(it)}" }
                .orEmpty()
            builder
                .setContentTitle("PocketNest · [$simTag] New ${movement.accountDisplayName} movement")
                .setContentText("${sign}ETB $amtStr$reasonPart · $simTag$maskedHint")
        }

        runCatching {
            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
        }
    }

    companion object {
        const val CHANNEL_ID = "finance_sms_channel"
        const val EXTRA_OPEN_ACCOUNT_CANDIDATES = "extra_open_account_candidates"
        const val EXTRA_OPEN_SAVINGS_GOAL_ID = "extra_open_savings_goal_id"
        const val EXTRA_OPEN_SAVINGS_INCOME_TX_ID = "extra_open_savings_income_tx_id"
        const val EXTRA_OPEN_PRESERVATION = "extra_open_preservation"

        data class SmsPart(
            val body: String,
            val timestampMillis: Long,
            val indexOnIcc: Int = -1
        )

        enum class LiveSmsClassification {
            KNOWN_BANK_TX,
            GENERIC_BANK_TX,
            BALANCE_ONLY,
            OTP_OR_PROMO,
            FAILURE_OR_REVERSAL,
            PERSONAL_OR_NON_TX
        }

        data class LiveSmsClassificationResult(
            val classification: LiveSmsClassification,
            val movement: ParsedSmsMovement?,
            val balanceAlert: DetectedAccountBalance?,
            val unknownDetection: UnknownBankDetectionResult?,
            val displaySender: String,
            val detailReason: String
        )

        /**
         * Joins multipart SMS segments in deterministic order (by ICC slot index when available,
         * otherwise preserving telephony delivery order) without dropping or scrambling text.
         */
        fun assembleMultipartSms(
            parts: List<SmsPart>,
            fallbackTimestampMillis: Long = System.currentTimeMillis()
        ): Pair<String, Long> {
            if (parts.isEmpty()) return "" to fallbackTimestampMillis
            val hasValidIndices = parts.size > 1 && parts.all { it.indexOnIcc >= 0 } &&
                parts.map { it.indexOnIcc }.distinct().size == parts.size
            val ordered = if (hasValidIndices) {
                parts.sortedBy { it.indexOnIcc }
            } else {
                parts
            }
            val joinedBody = ordered.joinToString(separator = "") { it.body }
            val timestamp = ordered.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
                ?: fallbackTimestampMillis
            return joinedBody to timestamp
        }

        /**
         * Classifies any incoming SMS message for the live receiver pipeline:
         * 1. Known/registered banks & Telebirr via LocalSmsTransactionParser (exact existing behavior).
         * 2. Balance-only alerts from known/registered banks.
         * 3. Unknown/new bank-like senders via UnknownBankDetector (strictly rejecting OTP, promo,
         *    personal chats, and failures/reversals).
         */
        fun classifyLiveSms(
            rawSender: String,
            body: String,
            timestampMillis: Long,
            customAccounts: List<CustomAccountMatchSpec> = emptyList(),
            subscriptionId: Int? = null,
            simSlotIndex: Int? = null
        ): LiveSmsClassificationResult {
            val cleanSender = rawSender.trim().ifBlank { "Unknown" }
            val parsedMovement = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                rawSender = rawSender,
                body = body,
                timestampMillis = timestampMillis,
                customAccounts = customAccounts,
                subscriptionId = subscriptionId,
                simSlotIndex = simSlotIndex
            )
            val parsedBalance = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                rawSender = rawSender,
                body = body,
                timestampMillis = timestampMillis,
                customAccounts = customAccounts,
                subscriptionId = subscriptionId,
                simSlotIndex = simSlotIndex
            )

            if (parsedMovement != null) {
                return LiveSmsClassificationResult(
                    classification = LiveSmsClassification.KNOWN_BANK_TX,
                    movement = parsedMovement,
                    balanceAlert = parsedBalance,
                    unknownDetection = null,
                    displaySender = parsedMovement.accountDisplayName,
                    detailReason = "Recognized ${parsedMovement.accountDisplayName} transaction"
                )
            }

            if (parsedBalance != null) {
                return LiveSmsClassificationResult(
                    classification = LiveSmsClassification.BALANCE_ONLY,
                    movement = null,
                    balanceAlert = parsedBalance,
                    unknownDetection = null,
                    displaySender = parsedBalance.accountDisplayName,
                    detailReason = "Balance-only alert (no transaction)"
                )
            }

            val lowerBody = body.lowercase(java.util.Locale.US)
            val isExplicitFailure = listOf(
                "reversed", "reversal", "failed", "unsuccessful", "cancelled", "canceled",
                "declined", "rejected", "could not be completed", "not credited"
            ).any { lowerBody.contains(it) }
            val isExplicitOtpOrPromo = listOf(
                "otp", "verification code", "verify code", "one time password", "one-time password",
                "security code", "auth code", "login code", "passcode", "2fa",
                "promo", "promotion", "discount", "% off", "special offer", "limited offer",
                "lottery", "raffle", "jackpot", "loan offer", "win ", "winner"
            ).any { lowerBody.contains(it) }

            val detection = UnknownBankDetector.inspect(rawSender = rawSender, body = body)
            if (detection.qualifies &&
                detection.detectedAmount != null &&
                detection.detectedAmount > 0.0 &&
                detection.isIncoming != null
            ) {
                val genericMovement = buildGenericMovementFromDetection(
                    detection = detection,
                    body = body,
                    timestampMillis = timestampMillis,
                    subscriptionId = subscriptionId,
                    simSlotIndex = simSlotIndex
                )
                return LiveSmsClassificationResult(
                    classification = LiveSmsClassification.GENERIC_BANK_TX,
                    movement = genericMovement,
                    balanceAlert = null,
                    unknownDetection = detection,
                    displaySender = genericMovement.accountDisplayName,
                    detailReason = "Detected bank-like transaction (${genericMovement.accountDisplayName})"
                )
            }

            val exclusion = detection.exclusionReason.orEmpty()
            val exclLower = exclusion.lowercase(java.util.Locale.US)
            val classification = when {
                isExplicitFailure || exclLower.contains("failure") || exclLower.contains("reversal") ->
                    LiveSmsClassification.FAILURE_OR_REVERSAL
                isExplicitOtpOrPromo || exclLower.contains("otp") || exclLower.contains("promo") ||
                    exclLower.contains("marketing") || exclLower.contains("airtime") ->
                    LiveSmsClassification.OTP_OR_PROMO
                else ->
                    LiveSmsClassification.PERSONAL_OR_NON_TX
            }
            return LiveSmsClassificationResult(
                classification = classification,
                movement = null,
                balanceAlert = null,
                unknownDetection = detection,
                displaySender = cleanSender,
                detailReason = exclusion.ifBlank { "Not a transaction" }
            )
        }

        private fun buildGenericMovementFromDetection(
            detection: UnknownBankDetectionResult,
            body: String,
            timestampMillis: Long,
            subscriptionId: Int?,
            simSlotIndex: Int?
        ): ParsedSmsMovement {
            val isIncoming = detection.isIncoming == true
            val amount = detection.detectedAmount ?: 0.0
            val refOrTime = detection.referenceId?.takeIf { it.isNotBlank() }
                ?: (timestampMillis / 60_000L).toString()
            val rawDedupe = "${detection.senderKey}|$isIncoming|${String.format(java.util.Locale.US, "%.2f", amount)}|$refOrTime"
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(rawDedupe.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(24)

            val safeDisplay = detection.suggestedDisplayName.trim()
                .ifBlank { detection.rawSender.trim().ifBlank { "Bank" } }
            val preview = SimIdentityUtils.scrubRawNumbers(body.replace(Regex("\\s+"), " ").trim().take(180))

            return ParsedSmsMovement(
                sender = SmsBankSender.CBE,
                rawSender = detection.rawSender,
                amount = amount,
                isIncoming = isIncoming,
                dateEpochMillis = timestampMillis,
                referenceId = detection.referenceId,
                dedupeKey = "GEN:$digest",
                reason = "",
                bodyPreview = preview,
                counterpartyAccountMasked = null,
                counterpartyBank = null,
                reasonConfidence = com.keneni.finance.data.local.entity.TransactionEntity.REASON_CONFIDENCE_LOW,
                subscriptionId = subscriptionId,
                simSlotIndex = simSlotIndex,
                simFingerprintMasked = detection.maskedAccountTail.ifBlank { null },
                customAccountKey = detection.senderKey,
                customDisplayName = safeDisplay,
                customIconKey = "bank",
                customColorHex = 0xFF0EA5E9L,
                reportedBalance = detection.detectedBalance
            )
        }

        fun postNewAccountDetectedNotification(
            context: Context,
            candidate: DetectedAccountCandidateEntity,
            simProfile: SimProfileEntity?
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PocketNest Bank Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "PocketNest notifications for detected accounts and money movements."
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_ACCOUNT_CANDIDATES, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("acct_" + candidate.simProfileId + "_" + candidate.senderKey).hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val simTag = simProfile?.name?.let { SimIdentityUtils.scrubRawNumbers(it) }
                ?.takeIf { it.isNotBlank() }
                ?: SimProfileEntity.MAIN_SIM_DEFAULT_NAME
            val tailPart = candidate.maskedAccountTail.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("New account detected: ${candidate.suggestedName} — tap to import")
                .setContentText("${candidate.suggestedName}$tailPart · [$simTag]")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                notificationManager.notify(("acct_" + candidate.simProfileId + "_" + candidate.senderKey + "_" + candidate.maskedAccountTail).hashCode(), notification)
            }
        }

        fun postSavingsOutcomeNotification(
            context: Context,
            goalId: Long,
            goalName: String,
            savedAmount: Double,
            targetAmount: Double
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PocketNest Bank Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_SAVINGS_GOAL_ID, goalId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("goal_$goalId").hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val achieved = savedAmount >= targetAmount
            val title = if (achieved) {
                "Congratulations, you saved ${String.format(java.util.Locale.US, "%,.0f", savedAmount)} ETB"
            } else {
                "Saving goal result ready: $goalName"
            }
            val body = if (achieved) {
                "$goalName target reached. Tap to view your saving summary."
            } else {
                "You reached ${String.format(java.util.Locale.US, "%,.0f", savedAmount)} of ${String.format(java.util.Locale.US, "%,.0f", targetAmount)} ETB. Tap to review."
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            runCatching {
                notificationManager.notify(("goal_$goalId").hashCode(), notification)
            }
        }

        fun postIncomeSavingsPromptNotification(
            context: Context,
            transactionId: Long,
            amount: Double,
            goalName: String,
            currencyCode: String = "ETB"
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PocketNest Bank Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_SAVINGS_INCOME_TX_ID, transactionId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("income_save_$transactionId").hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val amtText = "${String.format(java.util.Locale.US, "%,.2f", amount)} $currencyCode"
            val title = "Add to $goalName?"
            val body = "Money came in $amtText. Add some to your saving plan?"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            runCatching {
                notificationManager.notify(("income_save_$transactionId").hashCode(), notification)
            }
        }

        fun postPreservationReminderNotification(
            context: Context,
            preservationId: Long,
            reason: String,
            amount: Double,
            currencyCode: String = "ETB"
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PocketNest Bank Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_PRESERVATION, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("preserve_due_$preservationId").hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val amtText = "${String.format(java.util.Locale.US, "%,.0f", amount)} $currencyCode"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Pay day reminder: $reason")
                .setContentText("Your preserved $amtText for $reason is due. Tap to mark paid.")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            runCatching {
                notificationManager.notify(("preserve_due_$preservationId").hashCode(), notification)
            }
        }

        fun postPreservationSpendWarningNotification(
            context: Context,
            reason: String,
            remainingFree: Double,
            preservedTotal: Double,
            currencyCode: String = "ETB"
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "PocketNest Bank Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_PRESERVATION, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("preserve_warn_${reason.lowercase()}").hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val freeStr = "${String.format(java.util.Locale.US, "%,.0f", remainingFree)} $currencyCode"
            val preservedStr = "${String.format(java.util.Locale.US, "%,.0f", preservedTotal)} $currencyCode"
            val label = if (reason.isNotBlank()) "preserved $reason money" else "preserved money"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Preserved money alert")
                .setContentText("Careful: this touches your $label. Free money left $freeStr, preserved $preservedStr.")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            runCatching {
                notificationManager.notify(("preserve_warn_${reason.lowercase()}").hashCode(), notification)
            }
        }
    }
}
