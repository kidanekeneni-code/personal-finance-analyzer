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
    HEADS_UP_NOTIFICATION
}

data class VerifyPopupDecision(
    val shouldTrigger: Boolean,
    val deliveryChannel: VerifyDeliveryChannel,
    val isUnsureReason: Boolean,
    val redactDetails: Boolean
)

/**
 * Pure deterministic evaluator deciding whether a newly received SMS should open
 * or notify a reason-verification prompt, which delivery channel to use, and whether
 * sensitive values must be redacted due to App Lock.
 */
object VerifyReasonTriggerEvaluator {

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
        isAppInForegroundUnlocked: Boolean = !AppLockSession.isLocked.value
    ): VerifyPopupDecision {
        if (!verifyPopupEnabled || importedCount <= 0 || movement == null) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = securityMethod != SecurityMethod.OFF && !isAppInForegroundUnlocked
            )
        }
        if (simProfile?.isHidden == true) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = securityMethod != SecurityMethod.OFF && !isAppInForegroundUnlocked
            )
        }
        if (movement.amount <= 0.0) {
            return VerifyPopupDecision(
                shouldTrigger = false,
                deliveryChannel = VerifyDeliveryChannel.NONE,
                isUnsureReason = false,
                redactDetails = securityMethod != SecurityMethod.OFF && !isAppInForegroundUnlocked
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
                redactDetails = securityMethod != SecurityMethod.OFF && !isAppInForegroundUnlocked
            )
        }

        val redact = AppLockSession.shouldRedactSensitivePopup(
            securityMethod = securityMethod,
            isAppInForegroundUnlocked = isAppInForegroundUnlocked
        )
        val channel = if (verifyPopupOverlayEnabled && canDrawOverlays) {
            VerifyDeliveryChannel.OVERLAY
        } else {
            VerifyDeliveryChannel.HEADS_UP_NOTIFICATION
        }

        return VerifyPopupDecision(
            shouldTrigger = true,
            deliveryChannel = channel,
            isUnsureReason = unsure,
            redactDetails = redact
        )
    }
}
