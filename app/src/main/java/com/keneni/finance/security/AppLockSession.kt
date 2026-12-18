package com.keneni.finance.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped lock state holder shared safely between MainActivity and VerifyReasonPopupActivity.
 * When SecurityMethod != OFF, cold start always starts locked (isUnlockedInSession = false).
 */
object AppLockSession {
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    @Volatile
    private var hasInitializedForProcess = false

    @Volatile
    private var lastBackgroundedAtMillis: Long = 0L

    fun syncOnLaunchOrResume(
        securityMethod: SecurityMethod,
        timeout: LockTimeout,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (securityMethod == SecurityMethod.OFF) {
            hasInitializedForProcess = true
            lastBackgroundedAtMillis = 0L
            _isLocked.value = false
            return
        }
        val isColdStart = !hasInitializedForProcess
        hasInitializedForProcess = true
        if (SecurityCryptoManager.shouldLockOnResume(
                securityMethod = securityMethod,
                timeout = timeout,
                lastBackgroundedAtMillis = lastBackgroundedAtMillis,
                nowMillis = nowMillis,
                isColdStart = isColdStart
            )
        ) {
            _isLocked.value = true
        }
        lastBackgroundedAtMillis = 0L
    }

    fun onAppBackgrounded(nowMillis: Long = System.currentTimeMillis()) {
        lastBackgroundedAtMillis = nowMillis
    }

    fun markUnlocked() {
        lastBackgroundedAtMillis = 0L
        hasInitializedForProcess = true
        _isLocked.value = false
    }

    fun markLockedNow() {
        _isLocked.value = true
    }

    fun shouldRedactSensitivePopup(
        securityMethod: SecurityMethod,
        isAppInForegroundUnlocked: Boolean = !isLocked.value && hasInitializedForProcess
    ): Boolean {
        if (securityMethod == SecurityMethod.OFF) return false
        return !isAppInForegroundUnlocked
    }

    fun resetForTest() {
        hasInitializedForProcess = false
        lastBackgroundedAtMillis = 0L
        _isLocked.value = false
    }
}
