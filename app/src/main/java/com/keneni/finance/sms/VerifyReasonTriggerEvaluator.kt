package com.keneni.finance.sms

import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode

enum class VerifyDeliveryChannel {
    NONE,
    OVERLAY,
    FULL_SCREEN_NOTIFICATION,
    HEADS_UP_NOTIFICATION
}

data class VerifyPopupDecision(
    val shouldTrigger: Boolean,
    val deliveryChannel: VerifyDeliveryChannel,
    val isUnsureReason: Boolean,
    val redactDetails: Boolean,
    val shouldLaunchOverlayActivity: Boolean = false,
    val shouldPostHeadsUpNotification: Boolean = false,
    val shouldAttachFullScreenIntent: Boolean = false,
    val diagnosticReason: String = ""
)

/**
 * Pure deterministic evaluator deciding whether a newly received SMS should open
 * or notify a reason-verification prompt, which immediate delivery cascade steps
 * should run (overlay activity, high-importance heads-up notification, full-screen
 * intent), and whether sensitive values must be redacted due to App Lock.
 */
object VerifyReasonTriggerEvaluator {

    private val poppedTransactionIds = LinkedHashSet<Long>()
    private const val MAX_DEDUPE_ENTRIES = 256

    @Synchronized
    fun hasPoppedForTransaction(transactionId: Long): Boolean =
        transactionId > 0L && transactionId in poppedTransactionIds

    @Synchronized
    fun markPoppedForTransaction(transactionId: Long): Boolean {
        if (transactionId <= 0L) return false
        if (transactionId in poppedTransactionIds) return false
        poppedTransactionIds.add(transactionId)
        while (poppedTransactionIds.size > MAX_DEDUPE_ENTRIES) {
            val first = poppedTransactionIds.iterator().next()
            poppedTransactionIds.remove(first)
        }
        return true
    }

    @Synchronized
    fun resetDedupeCacheForTesting() {
        poppedTransactionIds.clear()
    }

    fun isUnsureReason(
        reasonConfidence: String,
        detectedReason: String
    ): Boolean {
        if (reasonConfidence == TransactionEntity.REASON_CONFIDENCE_NONE ||
            reasonConfidence == TransactionEntity.REASON_CONFIDENCE_LOW
        ) {
            return true
        }
        val clean = detectedReason.trim()
        return clean.isBlank() ||
            clean.equals(ReasonCategoryClassifier.CATEGORY_NOT_FOUND, ignoreCase = true) ||
            clean.equals("Unknown", ignoreCase = true)
    }

    fun evaluate(
        verifyPopupEnabled: Boolean,
        verifyPopupMode: VerifyPopupMode,
        verifyPopupOverlayEnabled: Boolean,
        canDrawOverlays: Boolean,
        importedCount: Int,
        movement: ParsedSmsMovement?,
        simProfile: SimProfileEntity?,
        queuedItem: VerifyReasonQueueEntity? = null,
        securityMethod: SecurityMethod = SecurityMethod.OFF,
        isAppInForegroundUnlocked: Boolean = !AppLockSession.isLocked.value,
        canUseFullScreenIntent: Boolean = true,
        hasNotificationPermission: Boolean = true,
        isDuplicateUnverified: Boolean = false,
        hasAlreadyPoppedForTx: Boolean = false
    ): VerifyPopupDecision {
        val redactedWhenLocked = AppLockSession.shouldRedactSensitivePopup(
            securityMethod = securityMethod,
            isAppInForegroundUnlocked = isAppInForegroundUnlocked
        )
        if (!verifyPopupEnabled) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Popup toggle is off"
            )
        }
        if (movement == null) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Not a transaction"
            )
        }
        if (simProfile?.isHidden == true) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Friend SIM hidden"
            )
        }
        if (movement.amount <= 0.0) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Zero or invalid amount"
            )
        }
        if (importedCount <= 0 && !isDuplicateUnverified) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Duplicate already verified"
            )
        }
        if (hasAlreadyPoppedForTx) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Popup already shown for this transaction"
            )
        }

        val confidence = queuedItem?.reasonConfidence ?: movement.reasonConfidence
        val reason = queuedItem?.detectedReason ?: movement.reason
        val unsure = isUnsureReason(confidence, reason)

        if (verifyPopupMode == VerifyPopupMode.UNSURE_ONLY && !unsure) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = redactedWhenLocked,
                diagnosticReason = "Confident reason skipped (Unsure-only mode)"
            )
        }

        val launchOverlay = verifyPopupOverlayEnabled && canDrawOverlays
        val postHeadsUp = hasNotificationPermission
        val attachFullScreen = postHeadsUp && canUseFullScreenIntent

        val primaryChannel = when {
            launchOverlay -> VerifyDeliveryChannel.OVERLAY
            attachFullScreen -> VerifyDeliveryChannel.FULL_SCREEN_NOTIFICATION
            postHeadsUp -> VerifyDeliveryChannel.HEADS_UP_NOTIFICATION
            else -> VerifyDeliveryChannel.NONE
        }

        val diagnostic = when {
            redactedWhenLocked && primaryChannel != VerifyDeliveryChannel.NONE ->
                "App locked — redacted (${primaryChannel.name})"
            primaryChannel == VerifyDeliveryChannel.OVERLAY && attachFullScreen ->
                "Shown via overlay + full-screen heads-up"
            primaryChannel == VerifyDeliveryChannel.OVERLAY && postHeadsUp ->
                "Shown via overlay + heads-up notification"
            primaryChannel == VerifyDeliveryChannel.OVERLAY ->
                "Shown via overlay popup"
            primaryChannel == VerifyDeliveryChannel.FULL_SCREEN_NOTIFICATION ->
                "Shown via full-screen notification (overlay not granted)"
            primaryChannel == VerifyDeliveryChannel.HEADS_UP_NOTIFICATION ->
                "Shown via heads-up notification (overlay & full-screen not granted)"
            else ->
                "Permission missing (no overlay or notifications)"
        }

        return VerifyPopupDecision(
            shouldTrigger = primaryChannel != VerifyDeliveryChannel.NONE,
            deliveryChannel = primaryChannel,
            isUnsureReason = unsure,
            redactDetails = redactedWhenLocked,
            shouldLaunchOverlayActivity = launchOverlay,
            shouldPostHeadsUpNotification = postHeadsUp,
            shouldAttachFullScreenIntent = attachFullScreen,
            diagnosticReason = diagnostic
        )
    }
}
