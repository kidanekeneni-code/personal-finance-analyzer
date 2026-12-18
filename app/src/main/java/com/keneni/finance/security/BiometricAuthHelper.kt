package com.keneni.finance.security

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Safe wrapper over AndroidX BiometricPrompt and BiometricManager.
 * Handles missing hardware, unenrolled fingerprints, API level differences, and fallback cleanly.
 */
object BiometricAuthHelper {

    fun checkAvailability(context: Context): BiometricAvailability {
        return runCatching {
            val manager = BiometricManager.from(context)
            val authenticators = allowedAuthenticatorsForCheck()
            when (manager.canAuthenticate(authenticators)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricAvailability.NO_HARDWARE
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricAvailability.HARDWARE_UNAVAILABLE
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
                else -> BiometricAvailability.UNAVAILABLE
            }
        }.getOrDefault(BiometricAvailability.UNAVAILABLE)
    }

    fun canUseBiometricsNow(context: Context): Boolean =
        checkAvailability(context) == BiometricAvailability.AVAILABLE

    fun promptBiometricUnlock(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        allowDeviceCredentialFallback: Boolean = true,
        onSuccess: () -> Unit,
        onFallbackOrError: (String?) -> Unit
    ) {
        val availability = checkAvailability(activity)
        if (availability != BiometricAvailability.AVAILABLE) {
            onFallbackOrError(null)
            return
        }

        runCatching {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        val isCancel = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_CANCELED
                        onFallbackOrError(if (isCancel) null else errString.toString())
                    }
                }
            )

            val builder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setConfirmationRequired(false)

            if (allowDeviceCredentialFallback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val manager = BiometricManager.from(activity)
                val combo = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                if (manager.canAuthenticate(combo) == BiometricManager.BIOMETRIC_SUCCESS) {
                    builder.setAllowedAuthenticators(combo)
                } else {
                    builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    builder.setNegativeButtonText(negativeButtonText)
                }
            } else {
                builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                builder.setNegativeButtonText(negativeButtonText)
            }

            prompt.authenticate(builder.build())
        }.onFailure {
            onFallbackOrError(null)
        }
    }

    private fun allowedAuthenticatorsForCheck(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.BIOMETRIC_STRONG
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
    }

    fun createBiometricEnrollIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
