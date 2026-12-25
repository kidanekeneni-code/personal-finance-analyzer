package com.keneni.finance.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.keneni.finance.data.local.entity.LearnedReasonPatternEntity
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.security.LockTimeout
import com.keneni.finance.security.SecurityMethod
import com.keneni.finance.security.VerifyPopupMode
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SmsPermissionHelper
import com.keneni.finance.sms.SmsPermissionStatus
import com.keneni.finance.ui.components.FinanceCard
import com.keneni.finance.ui.components.LearnedPatternsOverlay
import com.keneni.finance.ui.components.ManualSmsImportOverlay
import com.keneni.finance.ui.components.SecuritySettingsSection
import com.keneni.finance.ui.components.SimManagerOverlay
import com.keneni.finance.ui.components.VerifyPopupSettingsSection
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.UserProfileHelper
import com.keneni.finance.ui.viewmodel.AppSettingsViewModel
import com.keneni.finance.ui.viewmodel.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsRoute(
    viewModel: AppSettingsViewModel,
    onNavigateBack: (() -> Unit)? = null,
    onOpenHowToUseGuide: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    initialOpenManualImport: Boolean = false,
    onConsumeInitialOpenManualImport: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val v117 = LocalV117Strings.current
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingRestoreData by remember { mutableStateOf<ValidatedBackupData?>(null) }
    var isRescanning by remember { mutableStateOf(false) }

    fun checkReceiveSmsPermission(): Boolean = SmsPermissionHelper.hasReceiveSmsPermission(appContext)
    fun checkReadSmsPermission(): Boolean = SmsPermissionHelper.hasReadSmsPermission(appContext)
    fun checkShouldShowSmsRationale(): Boolean = SmsPermissionHelper.shouldShowReadSmsRationale(context)

    fun checkOverlayPermission(): Boolean = SmsPermissionHelper.canDrawOverlays(appContext)
    fun checkNotificationPermission(): Boolean = SmsPermissionHelper.hasNotificationPermission(appContext)
    fun checkFullScreenIntentPermission(): Boolean = SmsPermissionHelper.canUseFullScreenIntent(appContext)

    var hasSmsPermission by remember { mutableStateOf(checkReceiveSmsPermission()) }
    var hasReadSmsPermission by remember { mutableStateOf(checkReadSmsPermission()) }
    var shouldShowSmsRationale by remember { mutableStateOf(checkShouldShowSmsRationale()) }
    var hasPromptedSmsInSession by rememberSaveable { mutableStateOf(false) }
    var canDrawOverlays by remember { mutableStateOf(checkOverlayPermission()) }
    var hasNotificationPermission by remember { mutableStateOf(checkNotificationPermission()) }
    var canUseFullScreenIntent by remember { mutableStateOf(checkFullScreenIntentPermission()) }
    var smsStatusNotice by remember { mutableStateOf<String?>(null) }

    fun triggerRescanInbox() {
        scope.launch {
            isRescanning = true
            val res = try {
                viewModel.rescanInboxMessagesSafely(appContext)
            } finally {
                isRescanning = false
            }
            val msg = res.fold(
                onSuccess = { result ->
                    when {
                        !result.scanError.isNullOrBlank() -> result.scanError
                        result.importedCount > 0 -> v117.smsScanResultBanner(result.parsedMessageCount, result.importedCount)
                        result.foundCountsByProvider.isNotEmpty() ->
                            "${v117.smsScanResultBanner(result.parsedMessageCount, 0)} (${
                                result.foundCountsByProvider.entries.joinToString(" • ") { "${it.key}: ${it.value}" }
                            })"
                        else -> v117.smsScanEmptyHint(result.parsedMessageCount)
                    }
                },
                onFailure = { err ->
                    err.localizedMessage ?: "Unable to scan SMS inbox right now."
                }
            )
            snackbarHostState.showSnackbar(msg)
        }
    }

    val readSmsRescanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPromptedSmsInSession = true
        val readGranted = (permissions[Manifest.permission.READ_SMS] == true) || checkReadSmsPermission()
        val receiveGranted = (permissions[Manifest.permission.RECEIVE_SMS] == true) || checkReceiveSmsPermission()
        hasReadSmsPermission = readGranted
        hasSmsPermission = receiveGranted
        shouldShowSmsRationale = checkShouldShowSmsRationale()
        if (readGranted) {
            viewModel.setSmsDetectionEnabled(true)
            smsStatusNotice = if (!receiveGranted) v117.smsPartialGrantNotice else null
            triggerRescanInbox()
        } else {
            smsStatusNotice = strings.settingsSmsDeniedNotice
        }
    }

    val smsAppSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val wasRead = hasReadSmsPermission
        val nowRead = checkReadSmsPermission()
        val nowReceive = checkReceiveSmsPermission()
        hasReadSmsPermission = nowRead
        hasSmsPermission = nowReceive
        shouldShowSmsRationale = checkShouldShowSmsRationale()
        if (!wasRead && nowRead) {
            viewModel.setSmsDetectionEnabled(true)
            smsStatusNotice = if (!nowReceive) v117.smsPartialGrantNotice else null
            triggerRescanInbox()
        }
    }

    fun openSmsPhoneSettings() {
        com.keneni.finance.security.AppLockSession.beginExternalFlow()
        runCatching {
            smsAppSettingsLauncher.launch(SmsPermissionHelper.createAppDetailsSettingsIntent(appContext))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshSimSubscriptions(appContext)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val wasRead = hasReadSmsPermission
                val nowReceive = checkReceiveSmsPermission()
                val nowRead = checkReadSmsPermission()
                hasSmsPermission = nowReceive
                hasReadSmsPermission = nowRead
                shouldShowSmsRationale = checkShouldShowSmsRationale()
                canDrawOverlays = checkOverlayPermission()
                hasNotificationPermission = checkNotificationPermission()
                canUseFullScreenIntent = checkFullScreenIntentPermission()
                if (!wasRead && nowRead) {
                    viewModel.setSmsDetectionEnabled(true)
                    smsStatusNotice = if (!nowReceive) v117.smsPartialGrantNotice else null
                    triggerRescanInbox()
                } else if (wasRead && !nowRead) {
                    viewModel.setSmsDetectionEnabled(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val receiveSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPromptedSmsInSession = true
        val receiveGranted = (permissions[Manifest.permission.RECEIVE_SMS] == true) || checkReceiveSmsPermission()
        val readGranted = (permissions[Manifest.permission.READ_SMS] == true) || checkReadSmsPermission()
        hasSmsPermission = receiveGranted
        hasReadSmsPermission = readGranted
        shouldShowSmsRationale = checkShouldShowSmsRationale()
        if (readGranted) {
            viewModel.setSmsDetectionEnabled(true)
            smsStatusNotice = if (!receiveGranted) v117.smsPartialGrantNotice else null
            triggerRescanInbox()
        } else if (receiveGranted) {
            smsStatusNotice = strings.settingsSmsDeniedNotice
            viewModel.setSmsDetectionEnabled(true)
        } else {
            viewModel.setSmsDetectionEnabled(false)
            smsStatusNotice = strings.settingsSmsDeniedNotice
        }
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canDrawOverlays = checkOverlayPermission()
    }

    val fullScreenSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canUseFullScreenIntent = checkFullScreenIntentPermission()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || checkNotificationPermission()
        canUseFullScreenIntent = checkFullScreenIntentPermission()
        if (!hasNotificationPermission) {
            scope.launch {
                snackbarHostState.showSnackbar(v117.verifyPopupNotificationDeniedNotice)
            }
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
                    if (result.isSuccess) strings.settingsExportCsvSuccess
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
                    if (result.isSuccess) strings.settingsJsonBackupSuccess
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
            title = { Text(strings.settingsRestoreDialogTitle) },
            text = {
                Text(
                    strings.settingsRestoreBodyText(validated.transactions.size, validated.categories.size)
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
                                    onSuccess = { count -> strings.settingsBackupRestoredText(count) },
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
                    Text(strings.settingsRestoreConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreData = null }) {
                    Text(strings.cancelLabel)
                }
            }
        )
    }

    val smsPermissionStatus = SmsPermissionHelper.resolveSmsPermissionStatus(
        hasReadSms = hasReadSmsPermission,
        hasReceiveSms = hasSmsPermission,
        hasPromptedBefore = hasPromptedSmsInSession || uiState.lastScanStatus.isNotBlank(),
        shouldShowRationale = shouldShowSmsRationale
    )
    val effectiveSmsChecked = uiState.smsDetectionEnabled && smsPermissionStatus.canReadInbox
    val effectiveNotice = when {
        uiState.smsDetectionEnabled && !smsPermissionStatus.canReadInbox ->
            strings.settingsSmsRevokedNotice
        smsPermissionStatus == SmsPermissionStatus.PARTIAL_READ_ONLY && smsStatusNotice == null ->
            v117.smsPartialGrantNotice
        else -> smsStatusNotice
    }

    SettingsScreen(
        uiState = uiState,
        effectiveSmsEnabled = effectiveSmsChecked,
        smsPermissionStatus = smsPermissionStatus,
        smsStatusNotice = effectiveNotice,
        snackbarHostState = snackbarHostState,
        initialOpenManualImport = initialOpenManualImport,
        onConsumeInitialOpenManualImport = onConsumeInitialOpenManualImport,
        onNavigateBack = onNavigateBack,
        onToggleTheme = viewModel::setDarkTheme,
        onShowAllBalances = viewModel::showAllBalances,
        onSelectLanguage = viewModel::setLanguageCode,
        onOpenHowToUseGuide = onOpenHowToUseGuide,
        onOpenCategories = onOpenCategories,
        onOpenSmsPhoneSettings = ::openSmsPhoneSettings,
        onToggleSmsDetection = { desiredEnabled ->
            if (!desiredEnabled) {
                smsStatusNotice = null
                viewModel.setSmsDetectionEnabled(false)
            } else {
                hasSmsPermission = checkReceiveSmsPermission()
                hasReadSmsPermission = checkReadSmsPermission()
                shouldShowSmsRationale = checkShouldShowSmsRationale()
                val statusNow = SmsPermissionHelper.resolveSmsPermissionStatus(
                    hasReadSms = hasReadSmsPermission,
                    hasReceiveSms = hasSmsPermission,
                    hasPromptedBefore = hasPromptedSmsInSession || uiState.lastScanStatus.isNotBlank(),
                    shouldShowRationale = shouldShowSmsRationale
                )
                if (statusNow.canReadInbox) {
                    smsStatusNotice = if (statusNow == SmsPermissionStatus.PARTIAL_READ_ONLY) {
                        v117.smsPartialGrantNotice
                    } else {
                        null
                    }
                    viewModel.setSmsDetectionEnabled(true)
                    triggerRescanInbox()
                } else if (statusNow == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                    openSmsPhoneSettings()
                } else {
                    hasPromptedSmsInSession = true
                    com.keneni.finance.security.AppLockSession.beginExternalFlow()
                    runCatching {
                        receiveSmsPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_SMS,
                                Manifest.permission.RECEIVE_SMS
                            )
                        )
                    }.onFailure {
                        scope.launch { snackbarHostState.showSnackbar(strings.settingsSmsDeniedNotice) }
                    }
                }
            }
        },
        onExportCsv = {
            com.keneni.finance.security.AppLockSession.beginExternalFlow()
            runCatching {
                csvExportLauncher.launch("pocketnest_transactions_${LocalDate.now()}.csv")
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to open file exporter.") }
            }
        },
        onBackupJson = {
            com.keneni.finance.security.AppLockSession.beginExternalFlow()
            runCatching {
                jsonBackupLauncher.launch("pocketnest_backup_${LocalDate.now()}.json")
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to open backup exporter.") }
            }
        },
        onRestoreJson = {
            com.keneni.finance.security.AppLockSession.beginExternalFlow()
            runCatching {
                jsonRestoreLauncher.launch(
                    arrayOf("application/json", "text/plain", "application/octet-stream")
                )
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to open file picker.") }
            }
        },
        onUpdateUserName = viewModel::setUserName,
        onUpdateSimProfile = viewModel::updateSimProfileConfig,
        onSetSimHidden = viewModel::setSimProfileHidden,
        onSetDefaultSim = viewModel::setDefaultSimProfile,
        onAllowIgnoredSenderAgain = viewModel::allowIgnoredSenderAgain,
        isRescanning = isRescanning,
        onRescanNow = {
            hasReadSmsPermission = checkReadSmsPermission()
            shouldShowSmsRationale = checkShouldShowSmsRationale()
            val statusNow = SmsPermissionHelper.resolveSmsPermissionStatus(
                hasReadSms = hasReadSmsPermission,
                hasReceiveSms = checkReceiveSmsPermission(),
                hasPromptedBefore = hasPromptedSmsInSession || uiState.lastScanStatus.isNotBlank(),
                shouldShowRationale = shouldShowSmsRationale
            )
            if (statusNow.canReadInbox) {
                triggerRescanInbox()
            } else if (statusNow == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                openSmsPhoneSettings()
            } else {
                hasPromptedSmsInSession = true
                com.keneni.finance.security.AppLockSession.beginExternalFlow()
                runCatching {
                    readSmsRescanLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_SMS,
                            Manifest.permission.RECEIVE_SMS
                        )
                    )
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar(strings.settingsSmsDeniedNotice) }
                }
            }
        },
        onRescanInboxSuspend = { viewModel.rescanInboxMessages(appContext) },
        onLoadRecentInbox = { viewModel.loadRecentInboxMessages(appContext) },
        onPreviewManualSms = { sender, body, ts, simId ->
            viewModel.previewManualSmsImport(sender, body, ts, simId)
        },
        onCommitManualSms = { preview, simId, confirmAdd, hint, applyAlways ->
            viewModel.commitManualSmsImport(preview, simId, confirmAdd, hint, applyAlways)
        },
        onDeleteSimAndData = { simId ->
            scope.launch {
                val res = viewModel.deleteSimProfileAndData(simId)
                res.onSuccess { snapshot ->
                    val action = snackbarHostState.showSnackbar(
                        message = v114.simDeletedUndoToast,
                        actionLabel = v114.undoLabel,
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        viewModel.restoreDeletedSim(snapshot)
                        snackbarHostState.showSnackbar(v114.simRestoredToast)
                    }
                }
            }
        },
        onMoveSimDataAndDelete = { srcId, dstId ->
            scope.launch {
                val res = viewModel.moveSimDataAndDelete(srcId, dstId)
                res.onSuccess { snapshot ->
                    val action = snackbarHostState.showSnackbar(
                        message = v114.simDeletedUndoToast,
                        actionLabel = v114.undoLabel,
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        viewModel.restoreDeletedSim(snapshot)
                        snackbarHostState.showSnackbar(v114.simRestoredToast)
                    }
                }
            }
        },
        onUpdateLearnedPattern = viewModel::updateLearnedPattern,
        onDeleteLearnedPattern = viewModel::deleteLearnedPattern,
        canDrawOverlays = canDrawOverlays,
        hasNotificationPermission = hasNotificationPermission,
        canUseFullScreenIntent = canUseFullScreenIntent,
        onRequestSmsPermissionForPopup = {
            com.keneni.finance.security.AppLockSession.beginExternalFlow()
            runCatching {
                receiveSmsPermissionLauncher.launch(
                    arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
                )
            }
        },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                com.keneni.finance.security.AppLockSession.beginExternalFlow()
                runCatching {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        },
        onOpenFullScreenIntentSettings = {
            com.keneni.finance.security.AppLockSession.beginExternalFlow()
            val primary = SmsPermissionHelper.createFullScreenIntentSettingsIntent(appContext)
            val openedPrimary = runCatching { fullScreenSettingsLauncher.launch(primary) }.isSuccess
            if (!openedPrimary) {
                val fallback = SmsPermissionHelper.createAppNotificationSettingsIntent(appContext)
                runCatching { fullScreenSettingsLauncher.launch(fallback) }
            }
        },
        onTestPopupNow = {
            runCatching {
                context.startActivity(
                    com.keneni.finance.sms.VerifyReasonPopupActivity.createTestIntent(
                        context = context,
                        template = uiState.verifyPopupTemplate
                    )
                )
            }
        },
        onSelectVerifyPopupTemplate = viewModel::setVerifyPopupTemplate,
        onTestPopupTemplate = { template ->
            runCatching {
                context.startActivity(
                    com.keneni.finance.sms.VerifyReasonPopupActivity.createTestIntent(
                        context = context,
                        template = template
                    )
                )
            }
        },
        onDismissSecurityNote = viewModel::dismissSecurityNote,
        onVerifyCurrentSecret = viewModel::verifyCurrentSecret,
        onSetupAppLock = viewModel::setupAppLock,
        onDisableAppLock = viewModel::disableAppLock,
        onSetSecurityTimeout = viewModel::setSecurityTimeout,
        onToggleBiometrics = viewModel::setBiometricsEnabled,
        onToggleVerifyPopup = viewModel::setVerifyPopupEnabled,
        onSelectVerifyPopupMode = viewModel::setVerifyPopupMode,
        onToggleVerifyOverlay = viewModel::setVerifyPopupOverlayEnabled,
        onOpenOverlaySettings = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                com.keneni.finance.security.AppLockSession.beginExternalFlow()
                val primary = SmsPermissionHelper.createOverlaySettingsIntent(appContext)
                val openedPrimary = runCatching { overlaySettingsLauncher.launch(primary) }.isSuccess
                if (!openedPrimary) {
                    val fallback = SmsPermissionHelper.createAppDetailsSettingsIntent(appContext)
                    val openedFallback = runCatching { overlaySettingsLauncher.launch(fallback) }.isSuccess
                    if (!openedFallback) {
                        scope.launch {
                            snackbarHostState.showSnackbar(v117.verifyPopupOverlayFallbackNote)
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    effectiveSmsEnabled: Boolean = uiState.smsDetectionEnabled,
    smsPermissionStatus: SmsPermissionStatus = if (effectiveSmsEnabled) SmsPermissionStatus.GRANTED else SmsPermissionStatus.NOT_REQUESTED,
    smsStatusNotice: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    initialOpenManualImport: Boolean = false,
    onConsumeInitialOpenManualImport: () -> Unit = {},
    onNavigateBack: (() -> Unit)? = null,
    onToggleTheme: (Boolean) -> Unit = {},
    onShowAllBalances: () -> Unit = {},
    onSelectLanguage: (String) -> Unit = {},
    onOpenHowToUseGuide: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenSmsPhoneSettings: () -> Unit = {},
    onToggleSmsDetection: (Boolean) -> Unit,
    onExportCsv: () -> Unit = {},
    onBackupJson: () -> Unit = {},
    onRestoreJson: () -> Unit = {},
    onUpdateUserName: (String) -> Unit = {},
    onUpdateSimProfile: (Long, String, Long, String) -> Unit = { _, _, _, _ -> },
    onSetSimHidden: (Long, Boolean) -> Unit = { _, _ -> },
    onSetDefaultSim: (Long) -> Unit = {},
    onAllowIgnoredSenderAgain: (String) -> Unit = {},
    isRescanning: Boolean = false,
    onRescanNow: () -> Unit = {},
    onRescanInboxSuspend: suspend () -> FinanceRepository.InboxImportResult = {
        FinanceRepository.InboxImportResult(importedCount = 0, historyBySim = emptyMap())
    },
    onLoadRecentInbox: suspend () -> List<RawSmsMessage> = { emptyList() },
    onPreviewManualSms: suspend (String?, String, Long, Long) -> FinanceRepository.ManualSmsPreviewResult = { _, _, ts, simId ->
        FinanceRepository.ManualSmsPreviewResult(
            isRecognized = false,
            isDuplicate = false,
            isNewAccountOnSim = false,
            rawSender = "",
            senderKey = "",
            bankDisplayName = "",
            maskedAccountTail = "",
            amount = null,
            balance = null,
            isIncoming = null,
            reason = "",
            needsReasonHint = false,
            categoryName = "",
            counterpartyBank = null,
            counterpartyAccountMasked = null,
            dateEpochMillis = ts,
            chosenSimProfileId = simId,
            cleanSnippet = ""
        )
    },
    onCommitManualSms: suspend (
        FinanceRepository.ManualSmsPreviewResult,
        Long,
        Boolean,
        String?,
        Boolean
    ) -> FinanceRepository.ManualSmsCommitResult = { _, _, _, _, _ -> FinanceRepository.ManualSmsCommitResult.Failed },
    onDeleteSimAndData: (Long) -> Unit = {},
    onMoveSimDataAndDelete: (Long, Long) -> Unit = { _, _ -> },
    onUpdateLearnedPattern: (LearnedReasonPatternEntity) -> Unit = {},
    onDeleteLearnedPattern: (Long) -> Unit = {},
    canDrawOverlays: Boolean = false,
    onDismissSecurityNote: () -> Unit = {},
    onVerifyCurrentSecret: suspend (String) -> Boolean = { true },
    onSetupAppLock: (SecurityMethod, String, Boolean) -> Unit = { _, _, _ -> },
    onDisableAppLock: () -> Unit = {},
    onSetSecurityTimeout: (LockTimeout) -> Unit = {},
    onToggleBiometrics: (Boolean) -> Unit = {},
    onToggleVerifyPopup: (Boolean) -> Unit = {},
    onSelectVerifyPopupMode: (VerifyPopupMode) -> Unit = {},
    onToggleVerifyOverlay: (Boolean) -> Unit = {},
    onOpenOverlaySettings: () -> Unit = {},
    hasNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    canUseFullScreenIntent: Boolean = true,
    onRequestSmsPermissionForPopup: () -> Unit = {},
    onOpenFullScreenIntentSettings: () -> Unit = {},
    onTestPopupNow: () -> Unit = {},
    onSelectVerifyPopupTemplate: (com.keneni.finance.security.PopupTemplate) -> Unit = {},
    onTestPopupTemplate: (com.keneni.finance.security.PopupTemplate) -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val v117 = LocalV117Strings.current
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showSimManager by rememberSaveable { mutableStateOf(false) }
    var showManualImport by rememberSaveable { mutableStateOf(false) }
    var showLearnedPatterns by rememberSaveable { mutableStateOf(false) }
    var showIgnoredSendersDialog by remember { mutableStateOf(false) }
    var editNameInput by remember(uiState.userName) { mutableStateOf(uiState.userName) }

    LaunchedEffect(initialOpenManualImport) {
        if (initialOpenManualImport) {
            showManualImport = true
            onConsumeInitialOpenManualImport()
        }
    }

    if (showManualImport) {
        ManualSmsImportOverlay(
            currencyCode = uiState.currencyCode,
            simProfiles = uiState.simProfiles,
            activeSimProfileId = uiState.activeSimProfileId,
            lastScanEpochMillis = uiState.lastScanEpochMillis,
            lastScanProviderSummary = uiState.lastScanProviderSummary,
            onNavigateBack = { showManualImport = false },
            onRescanInbox = onRescanInboxSuspend,
            onLoadRecentInbox = onLoadRecentInbox,
            onPreviewSms = onPreviewManualSms,
            onCommitSms = onCommitManualSms
        )
        return
    }

    if (showLearnedPatterns) {
        LearnedPatternsOverlay(
            patterns = uiState.learnedPatterns,
            onNavigateBack = { showLearnedPatterns = false },
            onUpdatePattern = onUpdateLearnedPattern,
            onDeletePattern = onDeleteLearnedPattern
        )
        return
    }

    if (showSimManager) {
        SimManagerOverlay(
            profiles = uiState.simProfiles,
            accountCounts = uiState.simAccountCounts,
            transactionCounts = uiState.simTransactionCounts,
            isDarkTheme = uiState.isDarkTheme,
            onNavigateBack = { showSimManager = false },
            onUpdateSimProfile = onUpdateSimProfile,
            onSetSimHidden = onSetSimHidden,
            onSetDefaultSim = onSetDefaultSim,
            onDeleteSimAndData = onDeleteSimAndData,
            onMoveSimDataAndDelete = onMoveSimDataAndDelete
        )
        return
    }

    if (showIgnoredSendersDialog) {
        AlertDialog(
            onDismissRequest = { showIgnoredSendersDialog = false },
            title = {
                Text(
                    text = strings.detection.ignoredSendersTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.detection.ignoredSendersDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.ignoredSenders.isEmpty()) {
                        Text(
                            text = strings.detection.noIgnoredSenders,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("settings_no_ignored_senders_text")
                        )
                    } else {
                        uiState.ignoredSenders.forEach { ignored ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, financeColors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ignored.displayLabel.ifBlank { ignored.rawSender },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val detailLine = buildString {
                                            append(ignored.rawSender)
                                            if (ignored.maskedAccountTail.isNotBlank()) {
                                                append(" • ${ignored.maskedAccountTail}")
                                            }
                                        }
                                        Text(
                                            text = detailLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { onAllowIgnoredSenderAgain(ignored.senderKey) },
                                        modifier = Modifier.testTag("allow_ignored_sender_${ignored.senderKey}")
                                    ) {
                                        Text(
                                            text = strings.detection.allowAgainButton,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIgnoredSendersDialog = false }) {
                    Text(strings.cancelLabel)
                }
            },
            containerColor = if (uiState.isDarkTheme) Color(0xFF1B1B1E) else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = {
                Text(
                    text = strings.settingsChooseLanguage,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    supportedLanguages.forEach { lang ->
                        val isSelected = uiState.languageCode.equals(lang.code, ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectLanguage(lang.code)
                                    showLanguageDialog = false
                                }
                                .testTag("lang_picker_${lang.code}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                Color.Transparent
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = lang.nativeLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = lang.englishLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(strings.cancelLabel)
                }
            },
            containerColor = if (uiState.isDarkTheme) Color(0xFF1B1B1E) else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = {
                Text(
                    text = strings.settingsProfileNameEditTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.settingsProfileNameEditDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editNameInput,
                        onValueChange = { editNameInput = it },
                        placeholder = { Text(strings.namePlaceholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = if (uiState.isDarkTheme) Color(0xFF2C2C30) else Color(0xFFCBD5E1)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_edit_name_text_field")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateUserName(editNameInput.trim())
                        showEditNameDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("settings_save_name_button")
                ) {
                    Text(strings.saveLabel)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.userName.isNotBlank()) {
                        TextButton(
                            onClick = {
                                editNameInput = ""
                                onUpdateUserName("")
                                showEditNameDialog = false
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("settings_clear_name_button")
                        ) {
                            Text(strings.clearLabel)
                        }
                    }
                    TextButton(
                        onClick = { showEditNameDialog = false }
                    ) {
                        Text(strings.cancelLabel)
                    }
                }
            }
        )
    }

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
                                    contentDescription = strings.backCd,
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        Text(
                            text = strings.navSettings,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Profile Name row
                item(key = "settings_profile_name") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    editNameInput = uiState.userName
                                    showEditNameDialog = true
                                }
                                .padding(vertical = 4.dp)
                                .testTag("settings_profile_name_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(38.dp),
                                shape = CircleShape,
                                color = if (uiState.isDarkTheme) Color(0xFF202024) else Color(0xFFE2E8F0)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    val initial = UserProfileHelper.deriveAvatarInitial(uiState.userName)
                                    if (initial != null) {
                                        Text(
                                            text = initial,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (uiState.isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = if (uiState.isDarkTheme) Color(0xFF94A3B8) else Color(0xFF64748B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsProfileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val trimmed = uiState.userName.trim()
                                Text(
                                    text = if (trimmed.isNotEmpty()) trimmed else strings.settingsProfileNotSet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (trimmed.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("settings_profile_name_value")
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.editProfileNameCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Language Selector card
                item(key = "settings_language") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showLanguageDialog = true }
                                .padding(vertical = 4.dp)
                                .testTag("settings_language_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsLanguage,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.nativeLanguageName(uiState.languageCode),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("settings_language_value")
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.settingsChooseLanguage,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // How to Use Guide card
                item(key = "settings_how_to_use") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenHowToUseGuide)
                                .padding(vertical = 4.dp)
                                .testTag("settings_how_to_use_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsHowToUse,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.settingsHowToUseDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Categories Manager card
                item(key = "settings_categories") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenCategories)
                                .padding(vertical = 4.dp)
                                .testTag("settings_categories_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Category,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsCategories,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.settingsCategoriesDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // SIM Profiles Manager card
                item(key = "settings_sim_profiles") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showSimManager = true }
                                .padding(vertical = 4.dp)
                                .testTag("settings_sim_profiles_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SimCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.sim.settingsSimProfilesTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val simCount = uiState.simProfiles.size
                                val desc = if (simCount > 0) {
                                    "${strings.sim.settingsSimProfilesDesc} ($simCount)"
                                } else {
                                    strings.sim.settingsSimProfilesDesc
                                }
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Ignored Senders Manager card
                item(key = "settings_ignored_senders") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showIgnoredSendersDialog = true }
                                .padding(vertical = 4.dp)
                                .testTag("settings_ignored_senders_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.detection.ignoredSendersTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val ignoredCount = uiState.ignoredSenders.size
                                val ignoredDesc = if (ignoredCount > 0) {
                                    "${strings.detection.ignoredSendersDesc} ($ignoredCount)"
                                } else {
                                    strings.detection.ignoredSendersDesc
                                }
                                Text(
                                    text = ignoredDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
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
                                    text = strings.settingsDarkTheme,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (uiState.isDarkTheme) strings.settingsDarkEnabled else strings.settingsLightEnabled,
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

                // Per-card Balance Visibility info & Show-all reset
                item(key = "settings_balance_visibility") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("settings_balance_visibility_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsBalanceVisibility,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.settingsBalanceVisibilityDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            if (uiState.hasAnyHiddenBalance) {
                                TextButton(
                                    onClick = onShowAllBalances,
                                    modifier = Modifier.testTag("settings_show_all_balances_button")
                                ) {
                                    Text(
                                        text = strings.settingsShowAllBalances,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                Text(
                                    text = strings.settingsAllBalancesShown,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("settings_all_balances_shown_label")
                                )
                            }
                        }
                    }
                }

                // 1. SMS Detection Switch (honest permission state + automatic full scan + Restricted Settings recovery)
                item(key = "settings_sms_switch") {
                    FinanceCard(contentPadding = 16.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                        text = strings.settingsSmsDetection,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = when {
                                            smsStatusNotice != null -> smsStatusNotice
                                            effectiveSmsEnabled -> strings.settingsSmsActiveDesc
                                            else -> strings.settingsSmsOffDesc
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

                            if (!smsPermissionStatus.canReadInbox &&
                                (smsPermissionStatus == SmsPermissionStatus.DENIED_CAN_RETRY ||
                                    smsPermissionStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_sms_recovery_box")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (smsPermissionStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                                            Text(
                                                text = v117.smsRestrictedStepsTitle,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = v117.smsRestrictedStepsBody,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            Text(
                                                text = v117.smsDeniedRetryBody,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (smsPermissionStatus == SmsPermissionStatus.DENIED_CAN_RETRY) {
                                                Button(
                                                    onClick = { onToggleSmsDetection(true) },
                                                    modifier = Modifier.testTag("settings_sms_retry_allow_button")
                                                ) {
                                                    Text(strings.allowLabel, style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = onOpenSmsPhoneSettings,
                                                modifier = Modifier.testTag("settings_sms_open_settings_button")
                                            ) {
                                                Text(v117.smsOpenPhoneSettingsButton, style = MaterialTheme.typography.labelMedium)
                                            }
                                            OutlinedButton(
                                                onClick = { showManualImport = true },
                                                modifier = Modifier.testTag("settings_sms_manual_fallback_button")
                                            ) {
                                                Text(v117.smsManualImportFallbackButton, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            } else if (smsPermissionStatus == SmsPermissionStatus.PARTIAL_READ_ONLY) {
                                OutlinedButton(
                                    onClick = onOpenSmsPhoneSettings,
                                    modifier = Modifier.testTag("settings_sms_open_settings_button")
                                ) {
                                    Text(v117.smsOpenPhoneSettingsButton, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // 1a. Live SMS Reason Verification Popup & Android Overlay settings
                item(key = "settings_verify_reason_popup") {
                    VerifyPopupSettingsSection(
                        verifyPopupEnabled = uiState.verifyPopupEnabled,
                        verifyPopupMode = uiState.verifyPopupMode,
                        verifyPopupOverlayEnabled = uiState.verifyPopupOverlayEnabled,
                        canDrawOverlays = canDrawOverlays,
                        onToggleVerifyPopupEnabled = onToggleVerifyPopup,
                        onSelectVerifyPopupMode = onSelectVerifyPopupMode,
                        onToggleOverlayEnabled = onToggleVerifyOverlay,
                        onOpenOverlaySettings = onOpenOverlaySettings,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        hasSmsPermission = smsPermissionStatus == SmsPermissionStatus.GRANTED,
                        onRequestSmsPermission = onRequestSmsPermissionForPopup,
                        canUseFullScreenIntent = canUseFullScreenIntent,
                        onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings,
                        onTestPopupNow = onTestPopupNow,
                        lastLiveSmsEpochMillis = uiState.lastLiveSmsEpochMillis,
                        lastLiveSmsSender = uiState.lastLiveSmsSender,
                        lastLiveSmsClassification = uiState.lastLiveSmsClassification,
                        lastLiveSmsPopupShown = uiState.lastLiveSmsPopupShown,
                        lastLiveSmsPopupReason = uiState.lastLiveSmsPopupReason,
                        selectedTemplate = uiState.verifyPopupTemplate,
                        onSelectTemplate = onSelectVerifyPopupTemplate,
                        onTestTemplate = onTestPopupTemplate,
                        isDarkTheme = uiState.isDarkTheme,
                        currencyCode = uiState.currencyCode
                    )
                }

                // 1a-sec. Optional App Security Lock (Off / Pattern / PIN / Password / Biometrics)
                item(key = "settings_security_section") {
                    SecuritySettingsSection(
                        securityMethod = uiState.securityMethod,
                        securityTimeout = uiState.securityTimeout,
                        biometricsEnabled = uiState.biometricsEnabled,
                        hasDismissedSecurityNote = uiState.hasDismissedSecurityNote,
                        isDarkTheme = uiState.isDarkTheme,
                        onDismissNote = onDismissSecurityNote,
                        onVerifyCurrentSecret = onVerifyCurrentSecret,
                        onSetupLock = onSetupAppLock,
                        onDisableLock = onDisableAppLock,
                        onChangeTimeout = onSetSecurityTimeout,
                        onToggleBiometrics = onToggleBiometrics
                    )
                }

                // 1b. Rescan SMS Inbox card with honest last-scan timestamp, permission diagnostics & per-provider counts
                item(key = "settings_rescan_sms") {
                    val scanDateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm") }
                    FinanceCard(contentPadding = 16.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = v114.rescanMessagesTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = v114.rescanMessagesDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val lastScanLine = if (uiState.lastScanEpochMillis > 0L) {
                                "${v114.lastScanPrefix}: ${
                                    scanDateFormatter.format(
                                        Instant.ofEpochMilli(uiState.lastScanEpochMillis).atZone(ZoneId.systemDefault())
                                    )
                                }"
                            } else {
                                v114.neverScannedYet
                            }
                            val permissionAnswer = when (smsPermissionStatus) {
                                SmsPermissionStatus.GRANTED -> v117.smsDiagYes
                                SmsPermissionStatus.PARTIAL_READ_ONLY -> v117.smsDiagYesPartial
                                else -> v117.smsDiagNo
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, financeColors.cardBorder.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_sms_diagnostics_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = v117.smsDiagHeader,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = v117.smsDiagPermissionLine(permissionAnswer),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (smsPermissionStatus.canReadInbox) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        modifier = Modifier.testTag("settings_diag_permission_granted")
                                    )
                                    Text(
                                        text = lastScanLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("settings_last_scan_time")
                                    )
                                    Text(
                                        text = v117.smsDiagCountsLine(
                                            uiState.lastScanScannedCount,
                                            uiState.lastScanImportedCount
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("settings_diag_scan_counts")
                                    )
                                    if (uiState.lastScanProviderSummary.isNotBlank()) {
                                        Text(
                                            text = "${v114.scanFoundSummaryLabel}: ${uiState.lastScanProviderSummary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("settings_last_scan_counts")
                                        )
                                    }
                                    if (uiState.lastScanStatus.startsWith("ERROR:")) {
                                        Text(
                                            text = uiState.lastScanStatus,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.testTag("settings_diag_scan_error")
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onRescanNow,
                                enabled = !isRescanning,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_rescan_now_button")
                            ) {
                                if (isRescanning) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(v114.rescanningLabel)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(v114.rescanNowButton, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                // 1c. Import Messages Manually (Rescan / Paste SMS / Pick Recent Inbox)
                item(key = "settings_manual_sms_import") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showManualImport = true }
                                .padding(vertical = 4.dp)
                                .testTag("settings_manual_import_row"),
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
                                    text = v114.manualImportTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = v114.manualImportDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 1d. Learned Reason Rules Manager
                item(key = "settings_learned_patterns") {
                    FinanceCard(contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showLearnedPatterns = true }
                                .padding(vertical = 4.dp)
                                .testTag("settings_learned_patterns_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = v114.learnedPatternsTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val count = uiState.learnedPatterns.size
                                val desc = if (count > 0) "${v114.learnedPatternsDesc} ($count)" else v114.learnedPatternsDesc
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 2. Export & Backup Actions (exactly 3 buttons: Export CSV, Backup (JSON), Restore (JSON))
                item(key = "settings_backup_export") {
                    FinanceCard(contentPadding = 16.dp) {
                        Text(
                            text = strings.settingsExportBackup,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.settingsExportBackupDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsActionButton(
                                icon = Icons.Rounded.Download,
                                label = strings.settingsExportCsv,
                                borderColor = financeColors.cardBorder,
                                onClick = onExportCsv,
                                modifier = Modifier.testTag("settings_export_csv_button")
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.Backup,
                                label = strings.settingsBackupJson,
                                borderColor = financeColors.cardBorder,
                                onClick = onBackupJson,
                                modifier = Modifier.testTag("settings_backup_json_button")
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.Restore,
                                label = strings.settingsRestoreJson,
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
                        title = strings.settingsAboutSmsTitle,
                        body = strings.settingsAboutSmsBody
                    )
                }

                // 4. Plain-language Privacy Explanation
                item(key = "settings_privacy_info") {
                    InfoSectionCard(
                        icon = Icons.Rounded.Lock,
                        title = strings.settingsPrivacyTitle,
                        body = strings.settingsPrivacyBody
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
                                    text = strings.detection.appName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("settings_about_app_name")
                                )
                                Text(
                                    text = strings.detection.appTagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("settings_about_app_tagline")
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${strings.settingsVersionPrefix} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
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
