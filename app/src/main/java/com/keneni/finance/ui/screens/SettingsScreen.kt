package com.keneni.finance.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.BuildConfig
import com.keneni.finance.R
import com.keneni.finance.data.backup.ValidatedBackupData
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsRoute(
    viewModel: AppSettingsViewModel,
    onNavigateBack: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingRestoreData by remember { mutableStateOf<ValidatedBackupData?>(null) }

    fun checkReceiveSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED

    var hasSmsPermission by remember { mutableStateOf(checkReceiveSmsPermission()) }
    var smsStatusNotice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = checkReceiveSmsPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val receiveSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSmsPermission = granted
        if (granted) {
            smsStatusNotice = null
            viewModel.setSmsDetectionEnabled(true)
        } else {
            viewModel.setSmsDetectionEnabled(false)
            smsStatusNotice = "SMS permission denied or unavailable. Manual entry always works."
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val csv = viewModel.generateCsvExport()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open destination file.")
                    }
                }
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) "Transactions exported to CSV."
                    else "Export failed: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    val jsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val json = viewModel.generateJsonBackup()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open destination file.")
                    }
                }
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) "Local backup saved as JSON."
                    else "Backup failed: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    val jsonRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val contentResult = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Unable to read backup file.")
                    }
                }
                contentResult.fold(
                    onSuccess = { jsonText ->
                        val validatedResult = withContext(Dispatchers.Default) {
                            viewModel.validateBackupJson(jsonText)
                        }
                        validatedResult.fold(
                            onSuccess = { validated ->
                                pendingRestoreData = validated
                            },
                            onFailure = { err ->
                                snackbarHostState.showSnackbar(
                                    err.localizedMessage ?: "Invalid or unsupported backup file."
                                )
                            }
                        )
                    },
                    onFailure = {
                        snackbarHostState.showSnackbar("Could not read selected backup file.")
                    }
                )
            }
        }
    }

    pendingRestoreData?.let { validated ->
        AlertDialog(
            onDismissRequest = { pendingRestoreData = null },
            title = { Text("Restore from backup?") },
            text = {
                Text(
                    "This replaces all current transactions, categories, and settings with " +
                        "${validated.transactions.size} transactions and ${validated.categories.size} categories from this backup. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestoreData = null
                        scope.launch {
                            val result = viewModel.applyValidatedRestore(validated)
                            snackbarHostState.showSnackbar(
                                result.fold(
                                    onSuccess = { count -> "Backup restored ($count transactions)." },
                                    onFailure = { "Restore failed. Current data was kept." }
                                )
                            )
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("settings_restore_confirm_button")
                ) {
                    Text("Replace & Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreData = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val effectiveSmsChecked = uiState.smsDetectionEnabled && hasSmsPermission
    val effectiveNotice = when {
        uiState.smsDetectionEnabled && !hasSmsPermission ->
            "SMS permission revoked or unavailable. Manual entry always works."
        else -> smsStatusNotice
    }

    SettingsScreen(
        uiState = uiState,
        effectiveSmsEnabled = effectiveSmsChecked,
        smsStatusNotice = effectiveNotice,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onToggleTheme = viewModel::setDarkTheme,
        onToggleSmsDetection = { desiredEnabled ->
            if (!desiredEnabled) {
                smsStatusNotice = null
                viewModel.setSmsDetectionEnabled(false)
            } else {
                hasSmsPermission = checkReceiveSmsPermission()
                if (hasSmsPermission) {
                    smsStatusNotice = null
                    viewModel.setSmsDetectionEnabled(true)
                } else {
                    receiveSmsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                }
            }
        },
        onExportCsv = {
            csvExportLauncher.launch("finance_transactions_${LocalDate.now()}.csv")
        },
        onBackupJson = {
            jsonBackupLauncher.launch("finance_backup_${LocalDate.now()}.json")
        },
        onRestoreJson = {
            jsonRestoreLauncher.launch(
                arrayOf("application/json", "text/plain", "application/octet-stream")
            )
        }
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    effectiveSmsEnabled: Boolean = uiState.smsDetectionEnabled,
    smsStatusNotice: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: (() -> Unit)? = null,
    onToggleTheme: (Boolean) -> Unit = {},
    onToggleSmsDetection: (Boolean) -> Unit,
    onExportCsv: () -> Unit = {},
    onBackupJson: () -> Unit = {},
    onRestoreJson: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("settings_screen"),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                // Header with back button
                item(key = "settings_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onNavigateBack != null) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_navigate_back),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Theme Toggle Switch card
                item(key = "settings_theme_switch") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleTheme(!uiState.isDarkTheme) }
                                .padding(vertical = 4.dp)
                                .testTag("settings_theme_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (uiState.isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.WbSunny,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dark theme",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (uiState.isDarkTheme) "Dark mode enabled" else "Light mode enabled (Payno clean light)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = uiState.isDarkTheme,
                                onCheckedChange = onToggleTheme,
                                modifier = Modifier.testTag("settings_dark_theme_switch")
                            )
                        }
                    }
                }

                // 1. SMS Detection Switch (default OFF; opt-in runtime RECEIVE_SMS gate)
                item(key = "settings_sms_switch") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleSmsDetection(!effectiveSmsEnabled) }
                                .padding(vertical = 4.dp)
                                .testTag("settings_sms_detection_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sms,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SMS detection",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        smsStatusNotice != null -> smsStatusNotice
                                        effectiveSmsEnabled ->
                                            "Active on this device (Telebirr, CBE, Awash, BOA incoming alerts saved as pending)."
                                        else ->
                                            "Off by default. Turning off stops detection immediately and keeps saved data."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (smsStatusNotice != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = effectiveSmsEnabled,
                                onCheckedChange = onToggleSmsDetection,
                                modifier = Modifier.testTag("settings_sms_detection_switch")
                            )
                        }
                    }
                }

                // 2. Export & Backup Actions (exactly 3 buttons: Export CSV, Backup (JSON), Restore (JSON))
                item(key = "settings_backup_export") {
                    FinanceCard(contentPadding = 16.dp) {
                        Text(
                            text = "Export & backup",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Offline file export and local restore via your device file picker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsActionButton(
                                icon = Icons.Rounded.Download,
                                label = "Export CSV",
                                borderColor = financeColors.cardBorder,
                                onClick = onExportCsv,
                                modifier = Modifier.testTag("settings_export_csv_button")
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.Backup,
                                label = "Backup (JSON)",
                                borderColor = financeColors.cardBorder,
                                onClick = onBackupJson,
                                modifier = Modifier.testTag("settings_backup_json_button")
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.Restore,
                                label = "Restore (JSON)",
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                onClick = onRestoreJson,
                                modifier = Modifier.testTag("settings_restore_json_button")
                            )
                        }
                    }
                }

                // 3. Permission Explanation
                item(key = "settings_permission_info") {
                    InfoSectionCard(
                        icon = Icons.Rounded.Info,
                        title = "About SMS permission",
                        body = "SMS permissions are optional and used only locally on your phone to show detected balances and transaction reasons from allowlisted senders (Telebirr, CBE, Awash, BOA) and to queue incoming credit alerts for your approval. This direct APK build does not claim Google Play SMS approval. Manual transaction entry always works without SMS permission."
                    )
                }

                // 4. Plain-language Privacy Explanation
                item(key = "settings_privacy_info") {
                    InfoSectionCard(
                        icon = Icons.Rounded.Lock,
                        title = "Privacy & offline storage",
                        body = "All transactions, categories, balances, reasons, and pending alerts stay strictly on your device in local storage. This app has no internet permission and works 100% offline with no cloud upload, no AI/cloud scanning, no analytics, and no bank login."
                    )
                }

                // 5. App Version (read from BuildConfig, not hard-coded)
                item(key = "settings_version") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF080808)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.app_tagline),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("settings_app_version")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionButton(
    icon: ImageVector,
    label: String,
    borderColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun InfoSectionCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    FinanceCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        SettingsScreen(
            uiState = SettingsUiState(
                smsDetectionEnabled = false,
                currencyCode = "ETB",
                isDarkTheme = true
            ),
            onNavigateBack = {},
            onToggleSmsDetection = {}
        )
    }
}
