package com.keneni.finance.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class HashedSecret(
    val hashBase64: String,
    val saltBase64: String
)

/**
 * Pure salted PBKDF2 key-derivation & app-lock policy helper.
 * Never stores plaintext secrets, never logs secrets, and uses constant-time comparison.
 */
object SecurityCryptoManager {
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val FALLBACK_ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val secureRandom = SecureRandom()

    fun generateSaltBase64(): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return Base64.getEncoder().encodeToString(salt)
    }

    fun hashSecret(
        secret: String,
        saltBase64: String = generateSaltBase64()
    ): HashedSecret {
        val saltBytes = Base64.getDecoder().decode(saltBase64)
        val derived = deriveKeyBytes(secret.toCharArray(), saltBytes)
        return HashedSecret(
            hashBase64 = Base64.getEncoder().encodeToString(derived),
            saltBase64 = saltBase64
        )
    }

    fun verifySecret(
        candidate: String,
        storedHashBase64: String,
        storedSaltBase64: String
    ): Boolean {
        if (candidate.isEmpty() || storedHashBase64.isBlank() || storedSaltBase64.isBlank()) {
            return false
        }
        return runCatching {
            val saltBytes = Base64.getDecoder().decode(storedSaltBase64)
            val expectedBytes = Base64.getDecoder().decode(storedHashBase64)
            val actualBytes = deriveKeyBytes(candidate.toCharArray(), saltBytes)
            MessageDigest.isEqual(actualBytes, expectedBytes)
        }.getOrDefault(false)
    }

    private fun deriveKeyBytes(chars: CharArray, salt: ByteArray): ByteArray {
        val factory = runCatching { SecretKeyFactory.getInstance(PBKDF2_ALGORITHM) }
            .getOrElse { SecretKeyFactory.getInstance(FALLBACK_ALGORITHM) }
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun validateSecretFormat(method: SecurityMethod, rawSecret: String): SecretValidationError? {
        return when (method) {
            SecurityMethod.OFF -> null
            SecurityMethod.PIN -> {
                val valid = rawSecret.length in 4..6 && rawSecret.all { it.isDigit() }
                if (valid) null else SecretValidationError.PIN_INVALID
            }
            SecurityMethod.PATTERN -> {
                val points = parsePatternPoints(rawSecret)
                if (points.size >= 4 && points.distinct().size == points.size) {
                    null
                } else {
                    SecretValidationError.PATTERN_TOO_SHORT
                }
            }
            SecurityMethod.PASSWORD -> {
                if (rawSecret.length >= 6 && rawSecret.isNotBlank()) {
                    null
                } else {
                    SecretValidationError.PASSWORD_TOO_SHORT
                }
            }
        }
    }

    fun parsePatternPoints(rawPattern: String): List<Int> {
        if (rawPattern.isBlank()) return emptyList()
        return rawPattern.split(',')
            .mapNotNull { token -> token.trim().toIntOrNull()?.takeIf { it in 0..8 } }
    }

    fun normalizePattern(points: List<Int>): String =
        points.filter { it in 0..8 }.distinct().joinToString(",")

    /**
     * Progressive backoff delay on consecutive wrong unlock attempts.
     * Never wipes user data.
     * - 1–2 wrong attempts: 0 ms
     * - 3 wrong attempts: 15 seconds
     * - 4 wrong attempts: 30 seconds
     * - 5 wrong attempts: 60 seconds
     * - 6+ wrong attempts: 120 seconds (capped)
     */
    fun computeLockoutDurationMillis(failedAttemptsAfterFailure: Int): Long {
        return when {
            failedAttemptsAfterFailure < 3 -> 0L
            failedAttemptsAfterFailure == 3 -> 15_000L
            failedAttemptsAfterFailure == 4 -> 30_000L
            failedAttemptsAfterFailure == 5 -> 60_000L
            else -> 120_000L
        }
    }

    fun remainingLockoutSeconds(lockoutUntilEpochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = lockoutUntilEpochMillis - nowMillis
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    fun shouldLockOnResume(
        securityMethod: SecurityMethod,
        timeout: LockTimeout,
        lastBackgroundedAtMillis: Long,
        nowMillis: Long,
        isColdStart: Boolean
    ): Boolean {
        if (securityMethod == SecurityMethod.OFF) return false
        if (isColdStart) return true
        if (lastBackgroundedAtMillis <= 0L) return false
        val elapsed = (nowMillis - lastBackgroundedAtMillis).coerceAtLeast(0L)
        return elapsed >= timeout.durationMillis
    }
}
