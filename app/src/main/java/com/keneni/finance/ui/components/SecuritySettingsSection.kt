package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.BiometricAuthHelper
import com.keneni.finance.security.BiometricAvailability
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.SecretValidationError
import com.keneni.finance.security.SecurityCryptoManager
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.findFragmentActivity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV117Strings
import kotlinx.coroutines.launch

/**
 * Optional App Security Settings card + dialogs (OFF by default, verify-before-change, double-entry setup).
 */
@Composable
fun SecuritySettingsSection(
    securityMethod: SecurityMethod,
    securityTimeout: LockTimeout,
    biometricsEnabled: Boolean,
    hasDismissedSecurityNote: Boolean,
    isDarkTheme: Boolean,
    onDismissNote: () -> Unit,
    onVerifyCurrentSecret: suspend (String) -> Boolean,
    onSetupLock: (method: SecurityMethod, secret: String, enableBiometrics: Boolean) -> Unit,
    onDisableLock: () -> Unit,
    onChangeTimeout: (LockTimeout) -> Unit,
    onToggleBiometrics: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val v117 = LocalV117Strings.current
    val strings = LocalStrings.current
    val financeColors = LocalFinanceColors.current
    val scope = rememberCoroutineScope()

    var bioAvailability by remember(context) {
        mutableStateOf(BiometricAuthHelper.checkAvailability(context))
    }
    val canUseBio = bioAvailability == BiometricAvailability.AVAILABLE

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bioAvailability = BiometricAuthHelper.checkAvailability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val biometricEnrollLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        bioAvailability = BiometricAuthHelper.checkAvailability(context)
    }

    var pendingTargetMethod by remember { mutableStateOf<SecurityMethod?>(null) }
    var pendingPrecheckBio by remember { mutableStateOf(false) }
    var pendingDisableAction by remember { mutableStateOf(false) }
    var pendingVerifyAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var showMethodPickerDialog by remember { mutableStateOf(false) }
    var showNeedsPrimaryForBioDialog by remember { mutableStateOf(false) }

    // Verify Current Lock dialog
    if (pendingVerifyAction != null) {
        var verifyInput by remember { mutableStateOf("") }
        var verifyError by remember { mutableStateOf<String?>(null) }
        var verifying by remember { mutableStateOf(false) }

        fun completeVerify() {
            val action = pendingVerifyAction
            pendingVerifyAction = null
            action?.invoke()
        }

        AlertDialog(
            onDismissRequest = { pendingVerifyAction = null },
            title = { Text(v117.verifyCurrentLockTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = v117.verifyCurrentLockDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!verifyError.isNullOrBlank()) {
                        Text(
                            text = verifyError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    when (securityMethod) {
                        SecurityMethod.PATTERN -> {
                            PatternLockGrid(
                                enabled = !verifying,
                                isError = !verifyError.isNullOrBlank(),
                                onPatternStart = { verifyError = null },
                                onPatternComplete = { pattern ->
                                    scope.launch {
                                        verifying = true
                                        val ok = onVerifyCurrentSecret(pattern)
                                        verifying = false
                                        if (ok) completeVerify() else verifyError = v117.lockWrongAttemptError
                                    }
                                }
                            )
                        }
                        SecurityMethod.PIN -> {
                            OutlinedTextField(
                                value = verifyInput,
                                onValueChange = {
                                    verifyError = null
                                    verifyInput = it.filter(Char::isDigit).take(6)
                                },
                                label = { Text(v117.securityMethodPin) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verify_current_pin_input")
                            )
                        }
                        SecurityMethod.PASSWORD -> {
                            OutlinedTextField(
                                value = verifyInput,
                                onValueChange = {
                                    verifyError = null
                                    verifyInput = it
                                },
                                label = { Text(v117.securityMethodPassword) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verify_current_password_input")
                            )
                        }
                        SecurityMethod.OFF -> Unit
                    }
                    if (biometricsEnabled && canUseBio && activity != null) {
                        OutlinedButton(
                            onClick = {
                                BiometricAuthHelper.promptBiometricUnlock(
                                    activity = activity,
                                    title = v117.verifyCurrentLockTitle,
                                    subtitle = v117.verifyCurrentLockDesc,
                                    negativeButtonText = strings.cancelLabel,
                                    onSuccess = { completeVerify() },
                                    onFallbackOrError = { err ->
                                        if (!err.isNullOrBlank()) verifyError = err
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(v117.lockUseBiometricsButton)
                        }
                    }
                }
            },
            confirmButton = {
                if (securityMethod != SecurityMethod.PATTERN) {
                    Button(
                        enabled = !verifying && verifyInput.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                verifying = true
                                val ok = onVerifyCurrentSecret(verifyInput)
                                verifying = false
                                if (ok) {
                                    completeVerify()
                                } else {
                                    verifyInput = ""
                                    verifyError = v117.lockWrongAttemptError
                                }
                            }
                        },
                        modifier = Modifier.testTag("verify_current_confirm_button")
                    ) {
                        Text(v117.setupContinueButton)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingVerifyAction = null }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    // Two-step Setup & Confirm dialog (Enter + Confirm twice)
    pendingTargetMethod?.let { targetMethod ->
        var stepConfirm by remember(targetMethod) { mutableStateOf(false) }
        var firstSecret by remember(targetMethod) { mutableStateOf("") }
        var confirmSecret by remember(targetMethod) { mutableStateOf("") }
        var setupError by remember(targetMethod) { mutableStateOf<String?>(null) }
        var enableBioChecked by remember(targetMethod, pendingPrecheckBio) {
            mutableStateOf(canUseBio && (pendingPrecheckBio || biometricsEnabled))
        }

        fun validationText(err: SecretValidationError): String = when (err) {
            SecretValidationError.PIN_INVALID -> v117.errorPinInvalid
            SecretValidationError.PATTERN_TOO_SHORT -> v117.errorPatternTooShort
            SecretValidationError.PASSWORD_TOO_SHORT -> v117.errorPasswordTooShort
            SecretValidationError.CONFIRM_MISMATCH -> v117.errorConfirmMismatch
        }

        val methodLabel = when (targetMethod) {
            SecurityMethod.PATTERN -> v117.securityMethodPattern
            SecurityMethod.PIN -> v117.securityMethodPin
            SecurityMethod.PASSWORD -> v117.securityMethodPassword
            SecurityMethod.OFF -> v117.securityMethodOff
        }

        AlertDialog(
            onDismissRequest = {
                pendingTargetMethod = null
                pendingPrecheckBio = false
            },
            title = { Text(v117.setupSecurityTitle(methodLabel)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (stepConfirm) v117.setupStepConfirm else v117.setupStepEnter,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!setupError.isNullOrBlank()) {
                        Text(
                            text = setupError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("setup_security_error")
                        )
                    }

                    when (targetMethod) {
                        SecurityMethod.PATTERN -> {
                            Text(
                                text = if (stepConfirm) v117.setupConfirmPatternHint else v117.setupEnterPatternHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PatternLockGrid(
                                isError = !setupError.isNullOrBlank(),
                                onPatternStart = { setupError = null },
                                onPatternComplete = { pattern ->
                                    if (!stepConfirm) {
                                        val err = SecurityCryptoManager.validateSecretFormat(SecurityMethod.PATTERN, pattern)
                                        if (err != null) {
                                            setupError = validationText(err)
                                        } else {
                                            firstSecret = pattern
                                            stepConfirm = true
                                        }
                                    } else {
                                        if (pattern == firstSecret) {
                                            onSetupLock(SecurityMethod.PATTERN, pattern, enableBioChecked)
                                            pendingTargetMethod = null
                                            pendingPrecheckBio = false
                                        } else {
                                            setupError = v117.errorConfirmMismatch
                                        }
                                    }
                                }
                            )
                        }
                        SecurityMethod.PIN -> {
                            OutlinedTextField(
                                value = if (stepConfirm) confirmSecret else firstSecret,
                                onValueChange = { raw ->
                                    setupError = null
                                    val filtered = raw.filter(Char::isDigit).take(6)
                                    if (stepConfirm) confirmSecret = filtered else firstSecret = filtered
                                },
                                label = { Text(if (stepConfirm) v117.setupConfirmPinHint else v117.setupEnterPinHint) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(if (stepConfirm) "setup_confirm_pin_input" else "setup_enter_pin_input")
                            )
                        }
                        SecurityMethod.PASSWORD -> {
                            OutlinedTextField(
                                value = if (stepConfirm) confirmSecret else firstSecret,
                                onValueChange = { raw ->
                                    setupError = null
                                    if (stepConfirm) confirmSecret = raw else firstSecret = raw
                                },
                                label = { Text(if (stepConfirm) v117.setupConfirmPasswordHint else v117.setupEnterPasswordHint) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(if (stepConfirm) "setup_confirm_password_input" else "setup_enter_password_input")
                            )
                        }
                        SecurityMethod.OFF -> Unit
                    }

                    if (canUseBio) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { enableBioChecked = !enableBioChecked }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = enableBioChecked,
                                onCheckedChange = { enableBioChecked = it }
                            )
                            Text(
                                text = v117.enableBiometricsAlongsideTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (targetMethod != SecurityMethod.PATTERN) {
                    Button(
                        onClick = {
                            if (!stepConfirm) {
                                val err = SecurityCryptoManager.validateSecretFormat(targetMethod, firstSecret)
                                if (err != null) {
                                    setupError = validationText(err)
                                } else {
                                    stepConfirm = true
                                }
                            } else {
                                if (confirmSecret == firstSecret) {
                                    onSetupLock(targetMethod, confirmSecret, enableBioChecked)
                                    pendingTargetMethod = null
                                    pendingPrecheckBio = false
                                } else {
                                    confirmSecret = ""
                                    setupError = v117.errorConfirmMismatch
                                }
                            }
                        },
                        modifier = Modifier.testTag("setup_security_next_button")
                    ) {
                        Text(if (stepConfirm) v117.setupConfirmSaveButton else v117.setupContinueButton)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingTargetMethod = null
                        pendingPrecheckBio = false
                    }
                ) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    if (showNeedsPrimaryForBioDialog) {
        AlertDialog(
            onDismissRequest = { showNeedsPrimaryForBioDialog = false },
            title = { Text(v117.securityBiometricsTitle) },
            text = { Text(v117.securityBiometricsNeedsPrimaryNote) },
            confirmButton = {
                Button(
                    onClick = {
                        showNeedsPrimaryForBioDialog = false
                        pendingPrecheckBio = true
                        pendingTargetMethod = SecurityMethod.PIN
                    }
                ) {
                    Text("${v117.securityConfigureButton} ${v117.securityMethodPin}")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNeedsPrimaryForBioDialog = false }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    if (showMethodPickerDialog) {
        fun selectMethod(target: SecurityMethod) {
            showMethodPickerDialog = false
            if (target == SecurityMethod.OFF) {
                if (securityMethod != SecurityMethod.OFF) {
                    pendingVerifyAction = { onDisableLock() }
                }
                return
            }
            if (securityMethod != SecurityMethod.OFF) {
                pendingVerifyAction = { pendingTargetMethod = target }
            } else {
                pendingTargetMethod = target
            }
        }

        AlertDialog(
            onDismissRequest = { showMethodPickerDialog = false },
            title = { Text(v117.securitySectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SecurityMethod.OFF to v117.securityMethodOff,
                        SecurityMethod.PIN to v117.securityMethodPin,
                        SecurityMethod.PATTERN to v117.securityMethodPattern,
                        SecurityMethod.PASSWORD to v117.securityMethodPassword
                    ).forEach { (method, label) ->
                        val selected = method == securityMethod
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectMethod(method) }
                                .testTag("security_option_${method.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMethodPickerDialog = false }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Gentle one-time privacy note (never blocks or forces lock)
        if (securityMethod == SecurityMethod.OFF && !hasDismissedSecurityNote) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("security_one_time_note_banner")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = v117.securityOneTimeNoteTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = v117.securityOneTimeNoteBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onDismissNote()
                                showMethodPickerDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("security_note_setup_button")
                        ) {
                            Text(v117.securityConfigureButton)
                        }
                        TextButton(
                            onClick = onDismissNote,
                            modifier = Modifier.testTag("security_note_dismiss_button")
                        ) {
                            Text(v117.securityDismissNoteButton)
                        }
                    }
                }
            }
        }

        // Main Security Card
        FinanceCard(contentPadding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showMethodPickerDialog = true }
                        .padding(vertical = 4.dp)
                        .testTag("settings_security_method_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = v117.securitySectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val statusLabel = when (securityMethod) {
                            SecurityMethod.OFF -> v117.securityStatusOff
                            SecurityMethod.PATTERN -> v117.securityMethodPattern
                            SecurityMethod.PIN -> v117.securityMethodPin
                            SecurityMethod.PASSWORD -> v117.securityMethodPassword
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (securityMethod == SecurityMethod.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.testTag("settings_security_status_text")
                        )
                    }
                }

                // Biometric toggle row
                HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = v117.securityBiometricsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val bioSubtext = when (bioAvailability) {
                            BiometricAvailability.AVAILABLE -> v117.securityBiometricsDesc
                            BiometricAvailability.NOT_ENROLLED -> v117.securityBiometricsNotEnrolled
                            else -> v117.securityBiometricsUnavailable
                        }
                        Text(
                            text = bioSubtext,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = biometricsEnabled && securityMethod != SecurityMethod.OFF && canUseBio,
                        enabled = canUseBio,
                        onCheckedChange = { wantEnabled ->
                            if (securityMethod == SecurityMethod.OFF) {
                                if (wantEnabled) showNeedsPrimaryForBioDialog = true
                            } else if (wantEnabled) {
                                onToggleBiometrics(true)
                            } else {
                                pendingVerifyAction = { onToggleBiometrics(false) }
                            }
                        },
                        modifier = Modifier.testTag("settings_security_biometrics_switch")
                    )
                }

                if (bioAvailability == BiometricAvailability.NOT_ENROLLED) {
                    OutlinedButton(
                        onClick = {
                            AppLockSession.beginExternalFlow()
                            val launched = runCatching {
                                biometricEnrollLauncher.launch(BiometricAuthHelper.createBiometricEnrollIntent())
                            }.isSuccess
                            if (!launched) {
                                runCatching {
                                    biometricEnrollLauncher.launch(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_biometric_enroll_button")
                    ) {
                        Text(v117.securityBiometricsEnrollSettingsButton)
                    }
                }

                if (securityMethod != SecurityMethod.OFF) {
                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.6f))
                    Text(
                        text = v117.securityTimeoutTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            LockTimeout.IMMEDIATELY to v117.securityTimeoutImmediate,
                            LockTimeout.ONE_MINUTE to v117.securityTimeoutOneMin,
                            LockTimeout.FIVE_MINUTES to v117.securityTimeoutFiveMin
                        ).forEach { (timeoutOption, label) ->
                            val selected = timeoutOption == securityTimeout
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onChangeTimeout(timeoutOption) }
                                    .testTag("security_timeout_${timeoutOption.name.lowercase()}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = v117.securityRecentsHiddenNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TextButton(
                        onClick = {
                            pendingVerifyAction = { onDisableLock() }
                        },
                        modifier = Modifier.testTag("security_turn_off_button")
                    ) {
                        Text(
                            text = v117.securityTurnOffButton,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
