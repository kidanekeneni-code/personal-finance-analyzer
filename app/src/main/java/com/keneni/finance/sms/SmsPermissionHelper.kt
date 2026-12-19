package com.keneni.finance.sms

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Deterministic SMS permission state machine supporting full grant, partial READ_SMS grant,
 * retryable denial, and permanent denial / Android sideloaded Restricted Settings detection.
 */
enum class SmsPermissionStatus {
    NOT_REQUESTED,
    PARTIAL_READ_ONLY,
    GRANTED,
    DENIED_CAN_RETRY,
    PERMANENTLY_DENIED_OR_RESTRICTED;

    val canReadInbox: Boolean
        get() = this == GRANTED || this == PARTIAL_READ_ONLY
}

data class SmsScanDiagnostics(
    val permissionGranted: Boolean = false,
    val lastScanEpochMillis: Long = 0L,
    val scannedCount: Int = 0,
    val importedCount: Int = 0,
    val countsByProvider: Map<String, Int> = emptyMap()
)

object SmsPermissionHelper {

    fun hasReadSmsPermission(context: Context): Boolean =
        runCatching {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun hasReceiveSmsPermission(context: Context): Boolean =
        runCatching {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            true
        }

    fun canDrawOverlays(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        } else {
            true
        }

    fun canUseFullScreenIntent(context: Context): Boolean =
        resolveCanUseFullScreenIntent(
            sdkInt = Build.VERSION.SDK_INT,
            managerAllows = {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    manager?.canUseFullScreenIntent() == true
                } else {
                    true
                }
            }
        )

    fun resolveCanUseFullScreenIntent(
        sdkInt: Int,
        managerAllows: () -> Boolean
    ): Boolean = if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        runCatching { managerAllows() }.getOrDefault(false)
    } else {
        true
    }

    fun shouldShowReadSmsRationale(context: Context): Boolean {
        val activity = context.findActivity() ?: return false
        return runCatching {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_SMS)
        }.getOrDefault(false)
    }

    fun resolveSmsPermissionStatus(
        hasReadSms: Boolean,
        hasReceiveSms: Boolean,
        hasPromptedBefore: Boolean,
        shouldShowRationale: Boolean
    ): SmsPermissionStatus = when {
        hasReadSms && hasReceiveSms -> SmsPermissionStatus.GRANTED
        hasReadSms && !hasReceiveSms -> SmsPermissionStatus.PARTIAL_READ_ONLY
        !hasPromptedBefore && !shouldShowRationale -> SmsPermissionStatus.NOT_REQUESTED
        shouldShowRationale -> SmsPermissionStatus.DENIED_CAN_RETRY
        else -> SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED
    }

    fun evaluate(context: Context, hasPromptedBefore: Boolean): SmsPermissionStatus =
        resolveSmsPermissionStatus(
            hasReadSms = hasReadSmsPermission(context),
            hasReceiveSms = hasReceiveSmsPermission(context),
            hasPromptedBefore = hasPromptedBefore,
            shouldShowRationale = shouldShowReadSmsRationale(context)
        )

    fun createAppDetailsSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )

    fun createOverlaySettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", context.packageName, null)
            )
        } else {
            createAppDetailsSettingsIntent(context)
        }

    fun createAppNotificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.fromParts("package", context.packageName, null)
            )
        } else {
            createAppNotificationSettingsIntent(context)
        }

    fun formatProviderCountsSummary(
        foundCountsByProvider: Map<String, Int>,
        importedCountsByProvider: Map<String, Int> = emptyMap()
    ): String {
        if (foundCountsByProvider.isEmpty()) return ""
        return foundCountsByProvider.entries
            .sortedByDescending { it.value }
            .joinToString(" • ") { (provider, found) ->
                val imp = importedCountsByProvider[provider] ?: 0
                if (imp > 0) "$provider: $found (+$imp)" else "$provider: $found"
            }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
