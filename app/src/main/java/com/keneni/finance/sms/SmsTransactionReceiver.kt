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

        val hasPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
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
                val smsEnabled = prefsRepo.userPreferences.first().smsDetectionEnabled
                if (!smsEnabled) return@launch

                val repository = app?.container?.financeRepository
                    ?: FinanceRepository(FinanceDatabase.getInstance(appContext))

                val (activeSubs, defaultSmsSubId) = SimSubscriptionHelper.readActiveSubscriptions(appContext)
                val hasPhoneState = SimSubscriptionHelper.hasPhoneStatePermission(appContext)
                if (activeSubs.isNotEmpty() || hasPhoneState) {
                    repository.syncDeviceSubscriptions(activeSubs, defaultSmsSubId, hasPhoneState)
                }
                val matchedSub = subId?.let { id -> activeSubs.firstOrNull { it.subscriptionId == id } }
                val customSpecs = repository.getRegisteredCustomAccountSpecs()

                for ((sender, parts) in groupedBySender) {
                    val fullBody = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
                    val timestampMillis = parts.firstOrNull()?.timestampMillis
                        ?.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    val resolvedSlot = slotIndex ?: matchedSub?.slotIndex

                    val parsedMovement = LocalSmsTransactionParser.parseRegisteredMovementAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis,
                        customAccounts = customSpecs,
                        subscriptionId = subId,
                        simSlotIndex = resolvedSlot
                    )
                    val parsedBalance = LocalSmsTransactionParser.parseRegisteredBalanceAlert(
                        rawSender = sender,
                        body = fullBody,
                        timestampMillis = timestampMillis,
                        customAccounts = customSpecs,
                        subscriptionId = subId,
                        simSlotIndex = resolvedSlot
                    )

                    if (parsedMovement == null && parsedBalance == null) {
                        val isKnownSender = LocalSmsTransactionParser.matchAllowlistedSender(sender) != null ||
                            LocalSmsTransactionParser.matchRegisteredCustomSender(sender, customSpecs) != null
                        if (!isKnownSender) {
                            val candidate = repository.recordUnknownBankCandidateIfQualified(
                                rawSender = sender,
                                body = fullBody,
                                timestampMillis = timestampMillis,
                                subscriptionId = subId,
                                simSlotIndex = resolvedSlot,
                                carrierName = matchedSub?.carrierName,
                                maskedNumber = matchedSub?.maskedNumber
                            )
                            if (candidate != null) {
                                val targetProfile = repository.allSimProfiles.first()
                                    .firstOrNull { it.id == candidate.simProfileId }
                                if (targetProfile?.isHidden != true) {
                                    postNewAccountDetectedNotification(context, candidate, targetProfile)
                                }
                            }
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
                        continue
                    }

                    val isConfirmed = repository.isAccountConfirmedOnSim(
                        simProfileId = simProfile.id,
                        accountKey = accountKey,
                        displayName = displayName,
                        maskedTail = fingerprint
                    )
                    if (!isConfirmed) {
                        val recorded = repository.recordCandidateForUnconfirmedAccount(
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
                        )
                        if (recorded != null && recorded.isNewlyDiscovered && !simProfile.isHidden) {
                            postNewAccountDetectedNotification(context, recorded.candidate, simProfile)
                        }
                        continue
                    }

                    if (parsedBalance != null) {
                        repository.saveSimAccountBalance(
                            simProfileId = simProfile.id,
                            detected = parsedBalance.copy(simProfileId = simProfile.id)
                        )
                    }

                    if (parsedMovement != null) {
                        val imported = repository.importSmsMovements(
                            movements = listOf(parsedMovement),
                            isLiveSms = true,
                            explicitSimProfileId = simProfile.id
                        )
                        if (imported > 0 && !simProfile.isHidden) {
                            val prefs = prefsRepo.userPreferences.first()
                            val queuedItem = repository.enqueueVerifyReasonForMovement(simProfile, parsedMovement)
                            val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
                            val decision = VerifyReasonTriggerEvaluator.evaluate(
                                verifyPopupEnabled = prefs.verifyPopupEnabled,
                                verifyPopupMode = prefs.verifyPopupMode,
                                verifyPopupOverlayEnabled = prefs.verifyPopupOverlayEnabled,
                                canDrawOverlays = canOverlay,
                                importedCount = imported,
                                movement = parsedMovement,
                                simProfile = simProfile,
                                queuedItem = queuedItem,
                                securityMethod = prefs.securityMethod
                            )
                            if (decision.shouldTrigger && queuedItem != null) {
                                when (decision.deliveryChannel) {
                                    VerifyDeliveryChannel.OVERLAY -> {
                                        val startedOverlay = runCatching {
                                            context.startActivity(VerifyReasonPopupActivity.createIntent(context))
                                        }.isSuccess
                                        if (!startedOverlay) {
                                            VerifyReasonNotificationHelper.postVerifyNotification(
                                                context = context,
                                                item = queuedItem,
                                                currencyCode = prefs.currencyCode,
                                                languageCode = prefs.languageCode,
                                                redactDetails = decision.redactDetails
                                            )
                                        }
                                    }
                                    VerifyDeliveryChannel.HEADS_UP_NOTIFICATION -> {
                                        VerifyReasonNotificationHelper.postVerifyNotification(
                                            context = context,
                                            item = queuedItem,
                                            currencyCode = prefs.currencyCode,
                                            languageCode = prefs.languageCode,
                                            redactDetails = decision.redactDetails
                                        )
                                    }
                                    VerifyDeliveryChannel.NONE -> Unit
                                }
                            } else {
                                val redactRegular = AppLockSession.shouldRedactSensitivePopup(prefs.securityMethod)
                                postSystemNotification(
                                    context = context,
                                    movement = parsedMovement,
                                    simProfile = simProfile,
                                    redactDetails = redactRegular
                                )
                            }
                            if (parsedMovement.isIncoming && !simProfile.isRemovedFromDevice) {
                                val eligiblePair = repository.findEligibleIncomeForSavingsPromptAfterImport(
                                    simProfileId = simProfile.id,
                                    importedMovement = parsedMovement
                                )
                                if (eligiblePair != null) {
                                    val (tx, goal) = eligiblePair
                                    val currency = prefs.currencyCode
                                    if (!AppLockSession.shouldRedactSensitivePopup(prefs.securityMethod)) {
                                        postIncomeSavingsPromptNotification(
                                            context = context,
                                            transactionId = tx.id,
                                            amount = tx.amount,
                                            goalName = goal.name,
                                            currencyCode = currency
                                        )
                                    }
                                }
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
    }
}
