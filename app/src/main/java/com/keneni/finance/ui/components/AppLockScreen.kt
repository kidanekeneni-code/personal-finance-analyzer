package com.keneni.finance.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keneni.finance.security.AppLockSession
import com.keneni.finance.security.BiometricAuthHelper
import com.keneni.finance.security.SecurityCryptoManager
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.findFragmentActivity
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV117Strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen Payno/coal lock screen that shields all app data, balances, and tabs until unlocked.
 * Intercepts hardware Back so lock cannot be dismissed without verifying credentials.
 */
@Composable
fun AppLockScreen(
    securityMethod: SecurityMethod,
    biometricsEnabled: Boolean,
    lockoutUntilEpochMillis: Long,
    isDarkTheme: Boolean,
    onAttemptUnlock: suspend (String) -> Boolean,
    onBiometricUnlocked: () -> Unit,
    onResetAppData: () -> Unit
) {
    BackHandler(enabled = true) { /* Do not allow back-button bypass */ }

    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val v117 = LocalV117Strings.current
    val strings = LocalStrings.current
    val financeColors = LocalFinanceColors.current

    val canUseBiometrics = remember(context, biometricsEnabled) {
        biometricsEnabled && BiometricAuthHelper.canUseBiometricsNow(context)
    }

    var inputSecret by remember(securityMethod) { mutableStateOf("") }
    var showPasswordText by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var remainingCooldownSecs by remember(lockoutUntilEpochMillis) {
        mutableIntStateOf(SecurityCryptoManager.remainingLockoutSeconds(lockoutUntilEpochMillis))
    }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var autoBiometricTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(lockoutUntilEpochMillis) {
        while (true) {
            val secs = SecurityCryptoManager.remainingLockoutSeconds(lockoutUntilEpochMillis)
            remainingCooldownSecs = secs
            if (secs <= 0) break
            delay(1000L)
        }
    }

    fun launchBiometric() {
        if (activity == null || !canUseBiometrics) return
        AppLockSession.beginExternalFlow()
        BiometricAuthHelper.promptBiometricUnlock(
            activity = activity,
            title = v117.lockScreenTitle,
            subtitle = v117.lockScreenSubtitle,
            negativeButtonText = v117.lockUnlockButton,
            allowDeviceCredentialFallback = true,
            onSuccess = {
                errorMessage = null
                onBiometricUnlocked()
            },
            onFallbackOrError = { err ->
                if (!err.isNullOrBlank()) {
                    errorMessage = err
                }
            }
        )
    }

    LaunchedEffect(canUseBiometrics, securityMethod) {
        if (canUseBiometrics && !autoBiometricTriggered && remainingCooldownSecs <= 0) {
            autoBiometricTriggered = true
            launchBiometric()
        }
    }

    suspend fun submitSecret(candidate: String) {
        if (remainingCooldownSecs > 0 || isVerifying) return
        isVerifying = true
        val ok = onAttemptUnlock(candidate)
        isVerifying = false
        if (ok) {
            inputSecret = ""
            errorMessage = null
        } else {
            inputSecret = ""
            errorMessage = v117.lockWrongAttemptError
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(v117.lockForgotTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = v117.lockForgotWarningBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canUseBiometrics) {
                        OutlinedButton(
                            onClick = {
                                showForgotDialog = false
                                launchBiometric()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lock_forgot_biometric_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(v117.lockRecoverWithBiometricsButton)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showForgotDialog = false
                        showResetConfirmDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("lock_forgot_reset_button")
                ) {
                    Text(v117.lockResetAppDataButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text(v117.lockResetConfirmTitle) },
            text = {
                Text(
                    text = v117.lockResetConfirmBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetAppData()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("lock_reset_confirm_button")
                ) {
                    Text(v117.lockResetConfirmButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else MaterialTheme.colorScheme.surface

    PaynoBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .testTag("app_lock_screen"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = v117.lockScreenTitle,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = v117.lockScreenTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = v117.lockScreenSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (remainingCooldownSecs > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_cooldown_banner")
                            ) {
                                Text(
                                    text = v117.lockCooldownWarning(remainingCooldownSecs),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else if (!errorMessage.isNullOrBlank()) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("lock_error_text")
                            )
                        }

                        when (securityMethod) {
                            SecurityMethod.PATTERN -> {
                                Text(
                                    text = v117.setupEnterPatternHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                PatternLockGrid(
                                    enabled = remainingCooldownSecs <= 0 && !isVerifying,
                                    isError = !errorMessage.isNullOrBlank(),
                                    onPatternStart = { errorMessage = null },
                                    onPatternComplete = { pattern ->
                                        scope.launch { submitSecret(pattern) }
                                    }
                                )
                            }
                            SecurityMethod.PIN -> {
                                OutlinedTextField(
                                    value = inputSecret,
                                    onValueChange = { raw ->
                                        errorMessage = null
                                        inputSecret = raw.filter(Char::isDigit).take(6)
                                    },
                                    enabled = remainingCooldownSecs <= 0 && !isVerifying,
                                    label = { Text(v117.securityMethodPin) },
                                    placeholder = { Text(v117.setupEnterPinHint) },
                                    singleLine = true,
                                    visualTransformation = if (showPasswordText) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (inputSecret.length in 4..6) {
                                                scope.launch { submitSecret(inputSecret) }
                                            }
                                        }
                                    ),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showPasswordText = !showPasswordText },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = if (showPasswordText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = financeColors.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lock_pin_input")
                                )
                                Button(
                                    onClick = { scope.launch { submitSecret(inputSecret) } },
                                    enabled = remainingCooldownSecs <= 0 && !isVerifying && inputSecret.length in 4..6,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("lock_unlock_button")
                                ) {
                                    Text(v117.lockUnlockButton)
                                }
                            }
                            SecurityMethod.PASSWORD -> {
                                OutlinedTextField(
                                    value = inputSecret,
                                    onValueChange = { raw ->
                                        errorMessage = null
                                        inputSecret = raw
                                    },
                                    enabled = remainingCooldownSecs <= 0 && !isVerifying,
                                    label = { Text(v117.securityMethodPassword) },
                                    placeholder = { Text(v117.setupEnterPasswordHint) },
                                    singleLine = true,
                                    visualTransformation = if (showPasswordText) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (inputSecret.length >= 6) {
                                                scope.launch { submitSecret(inputSecret) }
                                            }
                                        }
                                    ),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showPasswordText = !showPasswordText },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = if (showPasswordText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = financeColors.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lock_password_input")
                                )
                                Button(
                                    onClick = { scope.launch { submitSecret(inputSecret) } },
                                    enabled = remainingCooldownSecs <= 0 && !isVerifying && inputSecret.length >= 6,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("lock_unlock_button")
                                ) {
                                    Text(v117.lockUnlockButton)
                                }
                            }
                            SecurityMethod.OFF -> Unit
                        }

                        if (canUseBiometrics) {
                            OutlinedButton(
                                onClick = { launchBiometric() },
                                enabled = remainingCooldownSecs <= 0 && !isVerifying,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lock_biometric_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(v117.lockUseBiometricsButton)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = { showForgotDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lock_forgot_button")
                    ) {
                        Text(
                            text = v117.lockForgotButton,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
