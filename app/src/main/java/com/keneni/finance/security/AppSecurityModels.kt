package com.keneni.finance.security

enum class SecurityMethod {
    OFF,
    PATTERN,
    PIN,
    PASSWORD
}

enum class LockTimeout(val durationMillis: Long) {
    IMMEDIATELY(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L)
}

enum class BiometricAvailability {
    AVAILABLE,
    NO_HARDWARE,
    HARDWARE_UNAVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE
}

enum class SecretValidationError {
    PIN_INVALID,
    PATTERN_TOO_SHORT,
    PASSWORD_TOO_SHORT,
    CONFIRM_MISMATCH
}

enum class VerifyPopupMode {
    EVERY_TRANSACTION,
    UNSURE_ONLY
}
