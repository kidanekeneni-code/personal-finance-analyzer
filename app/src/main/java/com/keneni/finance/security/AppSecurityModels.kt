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

enum class PopupTemplate(val storageKey: String, val displayName: String) {
    GLASS_MORPHISM("GLASS_MORPHISM", "Glass Morphism"),
    HOLO_GRID("HOLO_GRID", "Holo-Grid"),
    AURORA_RIBBON("AURORA_RIBBON", "Aurora Ribbon"),
    DAYLIGHT_FROST("DAYLIGHT_FROST", "Daylight Frost"),
    CYBER_WIRE("CYBER_WIRE", "Cyber Wire");

    companion object {
        val DEFAULT: PopupTemplate = GLASS_MORPHISM

        fun fromStorageKey(raw: String?): PopupTemplate {
            if (raw.isNullOrBlank()) return DEFAULT
            val normalized = raw.trim().uppercase()
            return entries.firstOrNull {
                it.storageKey == normalized || it.name == normalized
            } ?: DEFAULT
        }
    }
}

