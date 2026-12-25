package com.keneni.finance.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.R
import com.keneni.finance.data.local.entity.DetectedAccountCandidateEntity
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.local.entity.TransactionEntity
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.SmsPermissionHelper
import com.keneni.finance.sms.SmsPermissionStatus
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.components.AccountCreditCard
import com.keneni.finance.ui.components.AccountMissingBalanceCreditCard
import com.keneni.finance.ui.components.CategoryDetailOverlay
import com.keneni.finance.ui.components.GlowingIndicatorDot
import com.keneni.finance.ui.components.IncomeToSavingsPromptDialog
import com.keneni.finance.ui.components.NewAccountDetectedDialog
import com.keneni.finance.ui.components.NewSimDetectedDialog
import com.keneni.finance.ui.components.PendingSmsNoticeBanner
import com.keneni.finance.ui.components.ReasonCategoryLeaderboard
import com.keneni.finance.ui.components.ReasonHintDialog
import com.keneni.finance.ui.components.SetupCustomAccountDialog
import com.keneni.finance.ui.components.SimProfilePill
import com.keneni.finance.ui.components.SimReinsertionMergeDialog
import com.keneni.finance.ui.components.TransactionDetailSheet
import com.keneni.finance.ui.components.TransactionEditorSheet
import com.keneni.finance.ui.components.TransactionRowItem
import com.keneni.finance.ui.components.VerifyReasonDialog
import com.keneni.finance.ui.preview.SamplePreviewData
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.PersonalFinanceTheme
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.DailyFilterType
import com.keneni.finance.ui.util.DailyLimitStatus
import com.keneni.finance.ui.util.DailySpendingLimitSummary
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.HomeTransactionsMode
import com.keneni.finance.ui.util.HomeTransactionsPeriod
import com.keneni.finance.ui.util.HomeUnifiedPeriodSummary
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.MoneyRunwaySummary
import com.keneni.finance.ui.util.RankedTrendingReasonItem
import com.keneni.finance.ui.util.SavingsGoalProgressSummary
import com.keneni.finance.ui.util.StartupPromptGate
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import com.keneni.finance.ui.util.UserProfileHelper
import com.keneni.finance.ui.viewmodel.DashboardUiState
import com.keneni.finance.ui.viewmodel.DashboardViewModel
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    unreadNotificationCount: Int = 0,
    isDarkTheme: Boolean = true,
    onNavigateToActivity: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectAccount: (SmsBankSender, String, String, String?, Long?) -> Unit,
    onSelectTotal: () -> Unit,
    onOpenDailyTransactions: (LocalDate, HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _, _ -> },
    onOpenTrendingList: (HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _ -> },
    onEditCategory: (String, TransactionType) -> Unit = { _, _ -> },
    onOpenSavings: () -> Unit = {},
    onOpenPreservation: () -> Unit = {},
    onOpenManualImport: () -> Unit = {},
    openVerifyQueueRequested: Boolean = false,
    onConsumeVerifyQueueRequest: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val smsScanState by viewModel.smsScanState.collectAsStateWithLifecycle()
    val verifyQueue by viewModel.activeVerifyReasonQueue.collectAsStateWithLifecycle()

    // Synchronous permission check on frame 1 so the prompt never flashes if already granted,
    // and never falsely assumes granted after a deny or Restricted Settings auto-deny.
    var hasReadSmsPermission by remember { mutableStateOf(SmsPermissionHelper.hasReadSmsPermission(appContext)) }
    var hasReceiveSmsPermission by remember { mutableStateOf(SmsPermissionHelper.hasReceiveSmsPermission(appContext)) }
    var shouldShowSmsRationale by remember { mutableStateOf(SmsPermissionHelper.shouldShowReadSmsRationale(context)) }
    var hasPausedOnce by remember { mutableStateOf(false) }
    var hasPromptedThisSession by rememberSaveable { mutableStateOf(false) }
    var skipNextOnResumeScan by remember { mutableStateOf(false) }

    fun refreshPermissionSnapshot(triggerGrantScanIfNewlyGranted: Boolean) {
        val wasRead = hasReadSmsPermission
        val nowRead = SmsPermissionHelper.hasReadSmsPermission(appContext)
        val nowReceive = SmsPermissionHelper.hasReceiveSmsPermission(appContext)
        hasReadSmsPermission = nowRead
        hasReceiveSmsPermission = nowReceive
        shouldShowSmsRationale = SmsPermissionHelper.shouldShowReadSmsRationale(context)
        if (!wasRead && nowRead && triggerGrantScanIfNewlyGranted) {
            skipNextOnResumeScan = true
            viewModel.onSmsPermissionGranted(appContext, enableLiveDetection = nowReceive)
        } else if (wasRead && !nowRead) {
            viewModel.onSmsPermissionRevoked()
        }
    }

    val smsAppSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshPermissionSnapshot(triggerGrantScanIfNewlyGranted = true)
    }

    fun openPhoneAppSettings() {
        com.keneni.finance.security.AppLockSession.beginExternalFlow()
        runCatching {
            smsAppSettingsLauncher.launch(SmsPermissionHelper.createAppDetailsSettingsIntent(appContext))
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    hasPausedOnce = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    val wasRead = hasReadSmsPermission
                    val nowRead = SmsPermissionHelper.hasReadSmsPermission(appContext)
                    val nowReceive = SmsPermissionHelper.hasReceiveSmsPermission(appContext)
                    hasReadSmsPermission = nowRead
                    hasReceiveSmsPermission = nowReceive
                    shouldShowSmsRationale = SmsPermissionHelper.shouldShowReadSmsRationale(context)
                    if (!wasRead && nowRead) {
                        skipNextOnResumeScan = true
                        viewModel.onSmsPermissionGranted(appContext, enableLiveDetection = nowReceive)
                    } else if (wasRead && !nowRead) {
                        viewModel.onSmsPermissionRevoked()
                    } else if (nowRead && hasPausedOnce) {
                        if (skipNextOnResumeScan) {
                            skipNextOnResumeScan = false
                        } else {
                            viewModel.refreshIncrementalOnEnter(appContext)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPromptedThisSession = true
        val readGranted = (permissions[Manifest.permission.READ_SMS] == true) ||
            SmsPermissionHelper.hasReadSmsPermission(appContext)
        val receiveGranted = (permissions[Manifest.permission.RECEIVE_SMS] == true) ||
            SmsPermissionHelper.hasReceiveSmsPermission(appContext)
        hasReadSmsPermission = readGranted
        hasReceiveSmsPermission = receiveGranted
        shouldShowSmsRationale = SmsPermissionHelper.shouldShowReadSmsRationale(context)
        if (readGranted) {
            skipNextOnResumeScan = true
            viewModel.onSmsPermissionGranted(appContext, enableLiveDetection = receiveGranted)
        } else {
            viewModel.dismissSmsPermissionPrompt()
        }
    }

    val permissionStatus = SmsPermissionHelper.resolveSmsPermissionStatus(
        hasReadSms = hasReadSmsPermission,
        hasReceiveSms = hasReceiveSmsPermission,
        hasPromptedBefore = uiState.hasPromptedSmsPermissions || hasPromptedThisSession,
        shouldShowRationale = shouldShowSmsRationale
    )

    // Defer non-essential startup refresh until after the first Home frame renders
    LaunchedEffect(hasReadSmsPermission) {
        withFrameNanos { }
        viewModel.refreshSimSubscriptions(appContext)
        if (hasReadSmsPermission) {
            if (skipNextOnResumeScan) {
                skipNextOnResumeScan = false
            } else {
                viewModel.refreshIncrementalOnEnter(appContext)
            }
        }
    }

    LaunchedEffect(hasReadSmsPermission, uiState.isPreferencesLoaded, uiState.hasPromptedSmsPermissions) {
        if (hasReadSmsPermission && uiState.isPreferencesLoaded && !uiState.hasPromptedSmsPermissions) {
            viewModel.dismissSmsPermissionPrompt()
        }
    }

    DashboardScreen(
        uiState = uiState,
        hasSmsPermission = permissionStatus.canReadInbox,
        smsPermissionStatus = permissionStatus,
        smsScanState = smsScanState,
        hasPromptedSmsInSession = hasPromptedThisSession,
        unreadNotificationCount = unreadNotificationCount,
        isDarkTheme = isDarkTheme,
        onRequestSmsPermission = {
            if (permissionStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                openPhoneAppSettings()
            } else {
                hasPromptedThisSession = true
                viewModel.dismissSmsPermissionPrompt()
                com.keneni.finance.security.AppLockSession.beginExternalFlow()
                runCatching {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_SMS,
                            Manifest.permission.RECEIVE_SMS
                        )
                    )
                }
            }
        },
        onOpenPhoneSettings = ::openPhoneAppSettings,
        onRescanSmsInbox = { viewModel.rescanFullInboxFromHome(appContext) },
        onOpenManualImport = onOpenManualImport,
        onDismissSmsPermissionPrompt = {
            hasPromptedThisSession = true
            viewModel.dismissSmsPermissionPrompt()
        },
        onSaveTransaction = viewModel::saveTransaction,
        onDeleteTransaction = viewModel::deleteTransaction,
        onNavigateToActivity = onNavigateToActivity,
        onNavigateToNotifications = onNavigateToNotifications,
        onToggleTheme = onToggleTheme,
        onToggleTotalBalanceHidden = viewModel::toggleTotalBalanceHidden,
        onToggleAccountBalanceHidden = viewModel::toggleAccountBalanceHidden,
        onSelectAccount = onSelectAccount,
        onSelectTotal = onSelectTotal,
        onOpenDailyTransactions = onOpenDailyTransactions,
        onOpenTrendingList = onOpenTrendingList,
        onEditCategory = onEditCategory,
        onSelectSimProfile = viewModel::selectSimProfile,
        onConfirmNewSimPrompt = viewModel::confirmNewSimPrompt,
        onMoveTransactionToSim = viewModel::moveTransactionToSim,
        onMarkCandidateNotMine = viewModel::markCandidateNotMine,
        onDismissCandidateLater = viewModel::dismissCandidateLater,
        onRegisterCustomAccount = { candidate, name, iconKey, colorHex, targetSimId, onDone ->
            viewModel.registerCustomAccountAndImport(
                context = appContext,
                candidate = candidate,
                customName = name,
                rawSender = candidate.rawSender,
                iconKey = iconKey,
                colorHex = colorHex,
                targetSimProfileId = targetSimId,
                onResult = { onDone() }
            )
        },
        onOpenSavings = onOpenSavings,
        onOpenPreservation = onOpenPreservation,
        onMergeReinsertedSim = viewModel::mergeReinsertedSim,
        onDismissReinsertedSim = viewModel::dismissSimReinsertionMerge,
        onSaveReasonHint = viewModel::saveReasonHintAndPattern,
        onToggleExcludeFromRunway = viewModel::setTransactionExcludeFromRunway,
        onApplyIncomeToSavings = { txId, goalId, amount, note ->
            viewModel.applyIncomeToSavings(appContext, txId, goalId, amount, note)
        },
        onDismissIncomeSavingsPrompt = viewModel::dismissIncomeSavingsPrompt,
        verifyReasonQueue = verifyQueue,
        openVerifyQueueRequested = openVerifyQueueRequested,
        onConsumeVerifyQueueRequest = onConsumeVerifyQueueRequest,
        onConfirmVerifyReason = { txId, reason, applyAlways ->
            viewModel.confirmVerifyReason(appContext, txId, reason, applyAlways)
        },
        onMarkVerifyReasonLater = { queueId, txId ->
            viewModel.markVerifyReasonLater(appContext, queueId, txId)
        }
    )
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    hasSmsPermission: Boolean = false,
    smsPermissionStatus: SmsPermissionStatus = if (hasSmsPermission) SmsPermissionStatus.GRANTED else SmsPermissionStatus.NOT_REQUESTED,
    smsScanState: DashboardViewModel.SmsScanUiState = DashboardViewModel.SmsScanUiState(),
    hasPromptedSmsInSession: Boolean = false,
    unreadNotificationCount: Int = 0,
    isDarkTheme: Boolean = true,
    onRequestSmsPermission: () -> Unit = {},
    onOpenPhoneSettings: () -> Unit = {},
    onRescanSmsInbox: () -> Unit = {},
    onOpenManualImport: () -> Unit = {},
    onDismissSmsPermissionPrompt: () -> Unit = {},
    onSaveTransaction: (TransactionEntity) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {},
    onNavigateToActivity: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onToggleTotalBalanceHidden: () -> Unit = {},
    onToggleAccountBalanceHidden: (String) -> Unit = {},
    onSelectAccount: (SmsBankSender, String, String, String?, Long?) -> Unit = { _, _, _, _, _ -> },
    onSelectTotal: () -> Unit = {},
    onOpenDailyTransactions: (LocalDate, HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _, _ -> },
    onOpenTrendingList: (HomeTransactionsPeriod, DailyFilterType) -> Unit = { _, _ -> },
    onEditCategory: (String, TransactionType) -> Unit = { _, _ -> },
    onSelectSimProfile: (Long) -> Unit = {},
    onConfirmNewSimPrompt: (Long, String?) -> Unit = { _, _ -> },
    onMoveTransactionToSim: (Long, Long) -> Unit = { _, _ -> },
    onMarkCandidateNotMine: (DetectedAccountCandidateEntity) -> Unit = {},
    onDismissCandidateLater: (Long) -> Unit = {},
    onRegisterCustomAccount: (DetectedAccountCandidateEntity, String, String, Long, Long, () -> Unit) -> Unit = { _, _, _, _, _, onDone -> onDone() },
    onOpenSavings: () -> Unit = {},
    onOpenPreservation: () -> Unit = {},
    onMergeReinsertedSim: (Long, Long) -> Unit = { _, _ -> },
    onDismissReinsertedSim: () -> Unit = {},
    onSaveReasonHint: (Long, String, Boolean, List<Long>) -> Unit = { _, _, _, _ -> },
    onToggleExcludeFromRunway: (Long, Boolean) -> Unit = { _, _ -> },
    onApplyIncomeToSavings: (Long, Long, Double, String) -> Unit = { _, _, _, _ -> },
    onDismissIncomeSavingsPrompt: (Long) -> Unit = {},
    verifyReasonQueue: List<VerifyReasonQueueEntity> = emptyList(),
    openVerifyQueueRequested: Boolean = false,
    onConsumeVerifyQueueRequest: () -> Unit = {},
    onConfirmVerifyReason: (Long, String, Boolean) -> Unit = { _, _, _ -> },
    onMarkVerifyReasonLater: (Long, Long) -> Unit = { _, _ -> }
) {
    val strings = LocalStrings.current
    val v117 = LocalV117Strings.current
    var showAllActiveVerifyQueue by remember { mutableStateOf(false) }
    LaunchedEffect(openVerifyQueueRequested) {
        if (openVerifyQueueRequested) {
            showAllActiveVerifyQueue = true
            onConsumeVerifyQueueRequest()
        }
    }
    val pendingVerifyItems = remember(verifyReasonQueue) {
        verifyReasonQueue.filter { it.status == VerifyReasonQueueEntity.STATUS_PENDING }
    }
    val laterVerifyItems = remember(verifyReasonQueue) {
        verifyReasonQueue.filter { it.status == VerifyReasonQueueEntity.STATUS_LATER }
    }
    val dialogVerifyQueue = if (showAllActiveVerifyQueue && verifyReasonQueue.isNotEmpty()) {
        verifyReasonQueue
    } else {
        pendingVerifyItems
    }
    val isTotalHidden = uiState.isTotalBalanceHidden
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var reasonHintTarget by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var selectedTrendingReason by remember { mutableStateOf<RankedTrendingReasonItem?>(null) }
    var settingUpCandidate by remember { mutableStateOf<DetectedAccountCandidateEntity?>(null) }
    var isSavingCustomAccount by remember { mutableStateOf(false) }

    // Unified Home Daily / Trending container states (preserved across Back navigation)
    var modeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Daily transactions, 1 = Trending transactions
    var typeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Expenses, 1 = Incomes
    var periodIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Daily, 1 = Weekly, 2 = Monthly

    val selectedMode = HomeTransactionsMode.entries[modeIndex.coerceIn(0, HomeTransactionsMode.entries.lastIndex)]
    val selectedPeriod = HomeTransactionsPeriod.entries[periodIndex.coerceIn(0, HomeTransactionsPeriod.entries.lastIndex)]
    val selectedType = if (typeIndex == 1) TransactionType.INCOME else TransactionType.EXPENSE
    val selectedFilter = if (typeIndex == 1) DailyFilterType.INCOMES else DailyFilterType.EXPENSES

    val today = remember { LocalDate.now() }
    val unifiedSummary = remember(uiState.allApprovedTransactions, selectedPeriod, today) {
        DailyTransactionsRanker.computeHomePeriodSummary(
            allTransactions = uiState.allApprovedTransactions,
            period = selectedPeriod,
            today = today
        )
    }

    val latestTransactions = remember(uiState.recentTransactions) {
        uiState.recentTransactions.take(4)
    }

    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)

    val shouldShowSmsDialog = StartupPromptGate.shouldShowSmsPermissionDialog(
        isPreferencesLoaded = uiState.isPreferencesLoaded,
        hasSmsPermission = hasSmsPermission,
        hasPromptedSmsPermissions = uiState.hasPromptedSmsPermissions || hasPromptedSmsInSession,
        hasChosenLanguage = uiState.hasChosenLanguage,
        hasCompletedNamePrompt = uiState.hasCompletedNamePrompt,
        hasCompletedHowToUseGuide = uiState.hasCompletedHowToUseGuide,
        userName = uiState.userName
    )

    // Post-onboarding SMS Explanation Dialog — strictly gated by loaded prefs + real permission state.
    if (shouldShowSmsDialog) {
        AlertDialog(
            onDismissRequest = onDismissSmsPermissionPrompt,
            title = {
                Text(
                    text = strings.smsDialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.smsDialogIntro,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = strings.smsDialogBullets,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissSmsPermissionPrompt()
                        onRequestSmsPermission()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("sms_dialog_allow_button")
                ) {
                    Text(strings.allowLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSmsPermissionPrompt,
                    modifier = Modifier.testTag("sms_dialog_not_now_button")
                ) {
                    Text(
                        strings.notNowLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            containerColor = if (LocalFinanceColors.current.isDark) RichPathSurface else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp)
        )
    } else if (uiState.pendingSimReinsertionMerge != null && uiState.isPreferencesLoaded && uiState.hasCompletedHowToUseGuide) {
        val merge = uiState.pendingSimReinsertionMerge
        SimReinsertionMergeDialog(
            oldProfile = merge.oldProfile,
            newProfile = merge.newProfile,
            onMerge = { onMergeReinsertedSim(merge.oldProfile.id, merge.newProfile.id) },
            onKeepSeparate = onDismissReinsertedSim
        )
    } else if (uiState.pendingNewSimPrompt != null && uiState.isPreferencesLoaded && uiState.hasCompletedHowToUseGuide) {
        NewSimDetectedDialog(
            profile = uiState.pendingNewSimPrompt,
            isDarkTheme = isDarkTheme,
            onSaveName = { customName ->
                onConfirmNewSimPrompt(uiState.pendingNewSimPrompt.id, customName.takeIf { it.isNotBlank() })
            },
            onSkip = {
                onConfirmNewSimPrompt(uiState.pendingNewSimPrompt.id, null)
            }
        )
    } else if (settingUpCandidate != null && uiState.isPreferencesLoaded && uiState.hasCompletedHowToUseGuide) {
        val candidate = settingUpCandidate!!
        SetupCustomAccountDialog(
            candidate = candidate,
            isDarkTheme = isDarkTheme,
            isSaving = isSavingCustomAccount,
            simProfiles = uiState.allSimProfiles,
            onDismiss = {
                if (!isSavingCustomAccount) {
                    settingUpCandidate = null
                }
            },
            onSaveAndImportWithSim = { customName, iconKey, colorHex, targetSimId ->
                isSavingCustomAccount = true
                onRegisterCustomAccount(candidate, customName, iconKey, colorHex, targetSimId) {
                    isSavingCustomAccount = false
                    settingUpCandidate = null
                }
            }
        )
    } else if (uiState.pendingNewAccountCandidate != null && uiState.isPreferencesLoaded && uiState.hasCompletedHowToUseGuide) {
        val candidate = uiState.pendingNewAccountCandidate
        val candidateSim = uiState.allSimProfiles.firstOrNull { it.id == candidate.simProfileId }
        NewAccountDetectedDialog(
            candidate = candidate,
            currencyCode = uiState.currencyCode,
            simProfile = candidateSim,
            isDarkTheme = isDarkTheme,
            onAddAsMyAccount = {
                settingUpCandidate = candidate
            },
            onNotMine = {
                onMarkCandidateNotMine(candidate)
            },
            onLater = {
                onDismissCandidateLater(candidate.id)
            }
        )
    } else if (
        uiState.pendingIncomeSavingsPrompt != null &&
        uiState.activeSavingsGoalProgress != null &&
        uiState.isPreferencesLoaded &&
        uiState.hasCompletedHowToUseGuide
    ) {
        val incomeTx = uiState.pendingIncomeSavingsPrompt
        val activeGoal = uiState.activeSavingsGoalProgress.goal
        IncomeToSavingsPromptDialog(
            transaction = incomeTx,
            goal = activeGoal,
            currencyCode = uiState.currencyCode,
            onAddAll = {
                onApplyIncomeToSavings(incomeTx.id, activeGoal.id, incomeTx.amount, incomeTx.title)
            },
            onAddPart = { partAmount ->
                onApplyIncomeToSavings(incomeTx.id, activeGoal.id, partAmount, incomeTx.title)
            },
            onNotNow = {
                onDismissIncomeSavingsPrompt(incomeTx.id)
            }
        )
    } else if (
        dialogVerifyQueue.isNotEmpty() &&
        uiState.isPreferencesLoaded &&
        uiState.hasCompletedHowToUseGuide
    ) {
        VerifyReasonDialog(
            queue = dialogVerifyQueue,
            currencyCode = uiState.currencyCode,
            isDarkTheme = isDarkTheme,
            onConfirmReason = { txId, reason, applyAlways ->
                onConfirmVerifyReason(txId, reason, applyAlways)
                if (dialogVerifyQueue.size <= 1) {
                    showAllActiveVerifyQueue = false
                }
            },
            onLater = { queueId ->
                val match = dialogVerifyQueue.firstOrNull { it.id == queueId }
                if (match != null) {
                    onMarkVerifyReasonLater(queueId, match.transactionId)
                }
                showAllActiveVerifyQueue = false
            },
            onDismissAll = {
                val head = dialogVerifyQueue.firstOrNull()
                if (head != null && head.status == VerifyReasonQueueEntity.STATUS_PENDING) {
                    onMarkVerifyReasonLater(head.id, head.transactionId)
                }
                showAllActiveVerifyQueue = false
            },
            template = uiState.verifyPopupTemplate
        )
    }

    if (editingTransaction != null) {
        TransactionEditorSheet(
            categories = uiState.categories,
            currencyCode = uiState.currencyCode,
            existingTransaction = editingTransaction,
            simProfiles = uiState.allSimProfiles,
            activeSimProfileId = uiState.activeSimProfileId,
            onDismiss = { editingTransaction = null },
            onSave = { tx ->
                onSaveTransaction(tx)
                editingTransaction = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
                editingTransaction = null
            }
        )
    }

    reasonHintTarget?.let { target ->
        ReasonHintDialog(
            item = target,
            allTransactions = uiState.allApprovedTransactions,
            onDismiss = { reasonHintTarget = null },
            onSave = { reason, applyAlways, pastIds ->
                onSaveReasonHint(target.transaction.id, reason, applyAlways, pastIds)
                reasonHintTarget = null
            }
        )
    }

    selectedDetailItem?.let { item ->
        TransactionDetailSheet(
            item = item,
            currencyCode = uiState.currencyCode,
            allTransactions = uiState.allApprovedTransactions,
            onDismiss = { selectedDetailItem = null },
            onEdit = {
                editingTransaction = item.transaction
                selectedDetailItem = null
            },
            onDelete = { id ->
                onDeleteTransaction(id)
                selectedDetailItem = null
            },
            simProfiles = uiState.allSimProfiles,
            onMoveToSim = { txId, targetSim ->
                onMoveTransactionToSim(txId, targetSim)
                selectedDetailItem = null
            },
            onAskReasonHint = {
                reasonHintTarget = item
                selectedDetailItem = null
            },
            onToggleExcludeFromRunway = onToggleExcludeFromRunway
        )
    }

    // Inline Reason Category Detail when tapping a Trending row on Home (Back returns to Home preserving toggles)
    val activeTrendingDetail = remember(selectedTrendingReason, unifiedSummary, selectedType) {
        val chosen = selectedTrendingReason ?: return@remember null
        val chosenCategoryId = chosen.matchingTransactions.firstOrNull()?.transaction?.categoryId
        val liveMatch = unifiedSummary.allTrendingForType(selectedType).firstOrNull {
            it.reasonCategoryName.equals(chosen.reasonCategoryName, ignoreCase = true)
        } ?: chosenCategoryId?.let { id ->
            unifiedSummary.allTrendingForType(selectedType).firstOrNull { candidate ->
                candidate.matchingTransactions.any { it.transaction.categoryId == id }
            }
        } ?: return@remember null
        liveMatch to StatisticsAnalyticsCalculator.computeCategoryOrReasonDetail(
            title = liveMatch.reasonCategoryName,
            isReasonFilter = true,
            matchingTransactions = liveMatch.matchingTransactions,
            totalPeriodExpenses = unifiedSummary.totalAmountForType(selectedType),
            iconKey = liveMatch.iconKey,
            colorHex = liveMatch.colorHex,
            providerSender = liveMatch.providerSender
        )
    }

    if (activeTrendingDetail != null) {
        val (liveItem, detailSummary) = activeTrendingDetail
        CategoryDetailOverlay(
            detail = detailSummary,
            periodLabel = "${strings.localizePeriodTitle(unifiedSummary.periodTitle)} • ${unifiedSummary.periodSubtitle}",
            currencyCode = uiState.currencyCode,
            onNavigateBack = { selectedTrendingReason = null },
            onTransactionClick = { tx -> selectedDetailItem = tx },
            onEditCategory = { onEditCategory(liveItem.reasonCategoryName, liveItem.type) }
        )
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // TOP ROW: Avatar + Dynamic Greeting + Notification Bell + Theme Toggle
            item(key = "home_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_avatar_circle"),
                            shape = CircleShape,
                            color = if (isDarkTheme) Color(0xFF202024) else Color(0xFFE2E8F0)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val initial = UserProfileHelper.deriveAvatarInitial(uiState.userName)
                                if (initial != null) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = strings.profileAvatarCd,
                                        tint = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val trimmedName = UserProfileHelper.cleanName(uiState.userName)
                            if (trimmedName.isNotEmpty()) {
                                Text(
                                    text = strings.welcomeBack,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = trimmedName,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("home_greeting_name")
                                )
                            } else {
                                Text(
                                    text = strings.welcomeBack,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("home_greeting_name")
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Notifications Bell with Badge
                        Box {
                            IconButton(
                                onClick = onNavigateToNotifications,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (isDarkTheme) Color(0xFF202024) else Color(0xFFFFFFFF))
                                    .testTag("home_notifications_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = strings.notificationsCd,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (unreadNotificationCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(16.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // Theme Toggle (Sun / Moon)
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (isDarkTheme) Color(0xFF202024) else Color(0xFFFFFFFF))
                                .testTag("home_theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                                contentDescription = strings.toggleThemeCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.visibleSimProfiles.size > 1 || uiState.activeSimProfile?.isUnknownBucket == true) {
                item(key = "home_sim_switcher") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_sim_switcher"),
                            contentPadding = PaddingValues(horizontal = 22.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = uiState.visibleSimProfiles,
                                key = { it.id }
                            ) { profile ->
                                SimProfilePill(
                                    profile = profile,
                                    isSelected = profile.id == uiState.activeSimProfileId,
                                    onClick = { onSelectSimProfile(profile.id) }
                                )
                            }
                        }
                        if (uiState.activeSimProfile?.isUnknownBucket == true) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDarkTheme) Color(0xFF202024) else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp)
                                    .testTag("unknown_sim_notice_banner")
                            ) {
                                Text(
                                    text = strings.sim.unknownSimNotice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (laterVerifyItems.isNotEmpty()) {
                item(key = "home_verify_later_reminder") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDarkTheme) Color(0xFF202024) else Color(0xFFFFFFFF),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showAllActiveVerifyQueue = true }
                            .testTag("home_verify_later_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = v117.verifyPopupLaterReminderBanner(laterVerifyItems.size),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { showAllActiveVerifyQueue = true },
                                modifier = Modifier.testTag("home_verify_later_review_button")
                            ) {
                                Text(
                                    text = v117.verifyPopupReviewNowButton,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 1. AVAILABLE BALANCE HERO CARD (Payno style)
            item(key = "home_available_balance") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onSelectTotal)
                        .testTag("hero_balance_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    shadowElevation = 4.dp,
                    border = BorderStroke(width = 1.dp, color = cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlowingIndicatorDot(color = MaterialTheme.colorScheme.primary, size = 6.dp)
                                Text(
                                    text = strings.availableBalance,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = onToggleTotalBalanceHidden,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9))
                                        .testTag("home_total_balance_eye")
                                ) {
                                    Icon(
                                        imageVector = if (isTotalHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (isTotalHidden) strings.showAmountsCd else strings.hideAmountsCd,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = CircleShape,
                                    color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "↗",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isDarkTheme) Color(0xFF121214) else Color(0xFFFFFFFF)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = FinanceFormatters.formatMoney(
                                amount = uiState.totalBalance,
                                currencyCode = uiState.currencyCode,
                                hideAmounts = isTotalHidden
                            ),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Light
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hero_total_balance_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDarkTheme) Color(0xFF26262A) else Color(0xFF10B981).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = when {
                                        uiState.isBalanceFromSms -> strings.fromSms
                                        uiState.hasAnyTransactions -> strings.manualLabel
                                        else -> strings.readyLabel
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF10B981),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            val displayBreakdown = if (isTotalHidden) {
                                AccountBalanceCalculator.formatBreakdownText(
                                    latestBalances = uiState.detectedBalances,
                                    unbackedAccounts = uiState.accountsWithoutTrueBalance,
                                    hasManualEntries = uiState.hasAnyTransactions,
                                    currencyCode = uiState.currencyCode,
                                    hideAmounts = true
                                )
                            } else {
                                uiState.balanceBreakdownText.ifBlank { strings.latestBankBalances }
                            }
                            Text(
                                text = displayBreakdown,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("hero_balance_breakdown")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        val financeColors = LocalFinanceColors.current
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = null,
                                        tint = financeColors.income,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        strings.income,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FinanceFormatters.formatSignedMoney(
                                        amount = uiState.incomeThisMonth,
                                        currencyCode = uiState.currencyCode,
                                        isPositive = true
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.income
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = financeColors.expense,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        strings.expenses,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FinanceFormatters.formatSignedMoney(
                                        amount = uiState.expensesThisMonth,
                                        currencyCode = uiState.currencyCode,
                                        isPositive = false
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = financeColors.expense
                                )
                            }
                        }
                    }
                }
            }

            // 2. MY ACCOUNTS — Horizontal Matte Payno/Coal Credit-Card Style Row
            item(key = "home_my_accounts") {
                MyAccountsCreditCardsSection(
                    hasSmsPermission = hasSmsPermission,
                    permissionStatus = smsPermissionStatus,
                    smsScanState = smsScanState,
                    uiState = uiState,
                    isDarkTheme = isDarkTheme,
                    onRequestSmsPermission = onRequestSmsPermission,
                    onOpenPhoneSettings = onOpenPhoneSettings,
                    onRescanSmsInbox = onRescanSmsInbox,
                    onOpenManualImport = onOpenManualImport,
                    onToggleAccountBalanceHidden = onToggleAccountBalanceHidden,
                    onSelectAccount = onSelectAccount,
                    onViewAll = onSelectTotal
                )
            }

            // 2b. QUIET HOME SAVINGS CARD (only savings element on Home; tapping opens dedicated Savings Panel)
            item(key = "home_savings_card") {
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                    HomeSavingsQuietCard(
                        progress = uiState.activeSavingsGoalProgress,
                        runway = uiState.moneyRunway,
                        dailyLimit = uiState.dailySpendingLimit,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onClick = onOpenSavings
                    )
                }
            }

            // 2c. QUIET HOME PRESERVED MONEY CARD (v1.2.1; respects existing eye/hide toggle)
            item(key = "home_preserved_money_card") {
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                    com.keneni.finance.ui.components.PreservedMoneyHomeCard(
                        summary = uiState.preservationSummary,
                        currencyCode = uiState.currencyCode,
                        isBalanceHidden = isTotalHidden,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onClick = onOpenPreservation
                    )
                }
            }

            if (uiState.pendingSmsCount > 0) {
                item(key = "home_pending_sms") {
                    Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                        PendingSmsNoticeBanner(
                            pendingCount = uiState.pendingSmsCount,
                            onClick = onNavigateToActivity
                        )
                    }
                }
            }

            // 3. ONE UNIFIED DAILY / TRENDING CONTAINER
            // Top oval toggle: Daily transactions | Trending transactions
            // Inside: Expenses | Incomes oval toggle + Top 5 with Gold/Silver/Bronze medals + View all
            // Bottom oval toggle: Daily | Weekly | Monthly
            item(key = "home_unified_daily_trending") {
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                    UnifiedDailyTrendingHomeCard(
                        summary = unifiedSummary,
                        selectedMode = selectedMode,
                        selectedType = selectedType,
                        selectedPeriod = selectedPeriod,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        onSelectMode = { modeIndex = it },
                        onSelectType = { typeIndex = it },
                        onSelectPeriod = { periodIndex = it },
                        onClickRankedCategory = { reasonItem -> selectedTrendingReason = reasonItem },
                        onClickViewAll = {
                            if (selectedMode == HomeTransactionsMode.DAILY) {
                                onOpenDailyTransactions(
                                    unifiedSummary.anchorDate,
                                    selectedPeriod,
                                    selectedFilter
                                )
                            } else {
                                onOpenTrendingList(selectedPeriod, selectedFilter)
                            }
                        }
                    )
                }
            }

            // 4. LATEST TRANSACTIONS STANDALONE PAYNO CARD
            item(key = "home_latest_transactions") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .testTag("home_latest_transactions_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    shadowElevation = 4.dp,
                    border = BorderStroke(width = 1.dp, color = cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.latestTransactions,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButton(
                                onClick = onNavigateToActivity,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("home_latest_see_all_button")
                            ) {
                                Text(
                                    text = strings.seeAll,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (latestTransactions.isEmpty()) {
                            Text(
                                text = strings.noTransactionsYetHome,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                latestTransactions.forEachIndexed { index, item ->
                                    TransactionRowItem(
                                        item = item,
                                        currencyCode = uiState.currencyCode,
                                        onClick = { selectedDetailItem = item }
                                    )
                                    if (index < latestTransactions.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyAccountsCreditCardsSection(
    hasSmsPermission: Boolean,
    permissionStatus: SmsPermissionStatus,
    smsScanState: DashboardViewModel.SmsScanUiState,
    uiState: DashboardUiState,
    isDarkTheme: Boolean,
    onRequestSmsPermission: () -> Unit,
    onOpenPhoneSettings: () -> Unit,
    onRescanSmsInbox: () -> Unit,
    onOpenManualImport: () -> Unit,
    onToggleAccountBalanceHidden: (String) -> Unit,
    onSelectAccount: (SmsBankSender, String, String, String?, Long?) -> Unit,
    onViewAll: () -> Unit
) {
    val strings = LocalStrings.current
    val v117 = LocalV117Strings.current
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    val hasAccountCards = uiState.detectedBalances.isNotEmpty() || uiState.accountsWithoutTrueBalance.isNotEmpty()

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.testTag("my_accounts_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.myAccounts,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (hasAccountCards) {
                TextButton(
                    onClick = onViewAll,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("my_accounts_view_all_button")
                ) {
                    Text(
                        text = strings.viewAll,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (permissionStatus.canReadInbox && smsScanState.isScanning) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .testTag("home_sms_scanning_banner"),
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = v117.smsScanningBanner,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        if (!permissionStatus.canReadInbox && !hasAccountCards) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .testTag("home_sms_permission_recovery_card"),
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                when (permissionStatus) {
                    SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = v117.smsRestrictedTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = v117.smsRestrictedBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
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
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenPhoneSettings,
                                    modifier = Modifier.testTag("home_open_phone_settings_button")
                                ) {
                                    Text(v117.smsOpenPhoneSettingsButton, style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onOpenManualImport,
                                    modifier = Modifier.testTag("home_manual_import_button")
                                ) {
                                    Text(v117.smsManualImportFallbackButton, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    SmsPermissionStatus.DENIED_CAN_RETRY -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = v117.smsDeniedRetryBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRequestSmsPermission,
                                    modifier = Modifier.testTag("allow_sms_reading_button")
                                ) {
                                    Text(strings.allowLabel, style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onOpenPhoneSettings,
                                    modifier = Modifier.testTag("home_open_phone_settings_button")
                                ) {
                                    Text(v117.smsOpenPhoneSettingsButton, style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onOpenManualImport,
                                    modifier = Modifier.testTag("home_manual_import_button")
                                ) {
                                    Text(v117.smsManualImportFallbackButton, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.allowSmsCardsPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            Button(
                                onClick = onRequestSmsPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("allow_sms_reading_button")
                            ) {
                                Text(strings.allowLabel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        } else if (!hasAccountCards) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .testTag("home_sms_empty_state_card"),
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val emptyMessage = when {
                        uiState.activeSimProfileId != SimProfileEntity.MAIN_SIM_ID ->
                            strings.sim.noAccountsForThisSim
                        smsScanState.errorMessage != null ->
                            smsScanState.errorMessage
                        smsScanState.hasCompletedScan ->
                            v117.smsScanEmptyHint(smsScanState.scannedCount)
                        else ->
                            strings.noBankBalanceInSmsYet
                    }
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (smsScanState.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (hasSmsPermission && uiState.activeSimProfileId == SimProfileEntity.MAIN_SIM_ID && !smsScanState.isScanning) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRescanSmsInbox,
                                modifier = Modifier.testTag("home_sms_rescan_button")
                            ) {
                                Text(v117.smsRescanHomeButton, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = onOpenManualImport,
                                modifier = Modifier.testTag("home_manual_import_button")
                            ) {
                                Text(v117.smsManualImportFallbackButton, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        } else {
            if (permissionStatus == SmsPermissionStatus.PARTIAL_READ_ONLY) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = v117.smsPartialGrantNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        TextButton(
                            onClick = onOpenPhoneSettings,
                            modifier = Modifier.testTag("home_partial_open_settings_button")
                        ) {
                            Text(v117.smsOpenPhoneSettingsButton, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("my_accounts_card_row"),
                contentPadding = PaddingValues(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = uiState.detectedBalances,
                    key = { it.canonicalAccountKey }
                ) { account ->
                    AccountCreditCard(
                        account = account,
                        currencyCode = uiState.currencyCode,
                        isDarkTheme = isDarkTheme,
                        isBalanceHidden = uiState.isAccountHidden(account),
                        onToggleBalanceHidden = { onToggleAccountBalanceHidden(account.canonicalAccountKey) },
                        onClick = {
                            onSelectAccount(
                                account.sender,
                                account.canonicalAccountKey,
                                account.accountDisplayName,
                                account.customIconKey,
                                account.customColorHex
                            )
                        }
                    )
                }
                items(
                    items = uiState.accountsWithoutTrueBalance,
                    key = { "missing_${it.name}" }
                ) { missingSender ->
                    AccountMissingBalanceCreditCard(
                        sender = missingSender,
                        isDarkTheme = isDarkTheme,
                        onClick = {
                            onSelectAccount(
                                missingSender,
                                missingSender.name,
                                missingSender.displayName,
                                null,
                                null
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedDailyTrendingHomeCard(
    summary: HomeUnifiedPeriodSummary,
    selectedMode: HomeTransactionsMode,
    selectedType: TransactionType,
    selectedPeriod: HomeTransactionsPeriod,
    currencyCode: String,
    isDarkTheme: Boolean,
    onSelectMode: (Int) -> Unit,
    onSelectType: (Int) -> Unit,
    onSelectPeriod: (Int) -> Unit,
    onClickRankedCategory: (RankedTrendingReasonItem) -> Unit,
    onClickViewAll: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    val noticeBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9)
    val activeTabColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val inactiveTabColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF64748B)
    val compactSwitchBg = if (isDarkTheme) Color(0xFF131316) else Color(0xFFF1F5F9)
    val compactSwitchSelectedBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFFFFFFF)

    val topLeaderboardItems = summary.topTrendingForType(selectedType)
    val totalCategoriesCount = summary.allTrendingForType(selectedType).size
    val totalCountForViewAll = if (selectedMode == HomeTransactionsMode.DAILY) {
        summary.totalDailyCountForType(selectedType)
    } else {
        totalCategoriesCount
    }
    val activeTotal = summary.totalAmountForType(selectedType)
    val isIncome = selectedType == TransactionType.INCOME

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_unified_transactions_card"),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        shadowElevation = 4.dp,
        border = BorderStroke(width = 1.dp, color = cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. HEADER ROW (Line 1): "Daily" | "Trending" underline tabs + "View all" on the right
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_mode_toggle"),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val modeLabels = listOf(strings.homeTabDaily, strings.homeTabTrending)
                        val selectedModeIndex = HomeTransactionsMode.entries.indexOf(selectedMode)
                        modeLabels.forEachIndexed { index, label ->
                            val isSelected = index == selectedModeIndex
                            Column(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectMode(index) }
                                    .padding(horizontal = 2.dp)
                                    .testTag("home_mode_toggle_pill_$index"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) activeTabColor else inactiveTabColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .width(if (isSelected) 24.dp else 0.dp)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) activeTabColor else Color.Transparent)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClickViewAll)
                            .padding(horizontal = 6.dp)
                            .testTag("home_unified_view_all_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.viewAllWithCount(totalCountForViewAll, DailyTransactionsRanker.HOME_TOP_LIMIT),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = strings.openFullViewCd,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = cardBorder.copy(alpha = 0.65f)
                )
            }

            // 2. SECOND HEADER LINE: Period/Date context + signed total on left, compact Expenses/Incomes switch on right
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClickViewAll)
                            .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("home_unified_period_header"),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "${strings.localizePeriodTitle(summary.periodTitle)} • ${summary.periodSubtitle}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeTotal > 0.0) {
                            val signedTotal = if (isIncome) activeTotal else -activeTotal
                            Text(
                                text = FinanceFormatters.formatMoney(
                                    amount = signedTotal,
                                    currencyCode = currencyCode,
                                    showSign = true
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (isIncome) financeColors.income else financeColors.expense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact segmented switcher: Expenses (red dot) | Incomes (green dot)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = compactSwitchBg,
                        border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("home_type_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val typeOptions = listOf(
                                Triple(0, strings.expenses, financeColors.expense),
                                Triple(1, strings.incomes, financeColors.income)
                            )
                            val selectedTypeIndex = if (isIncome) 1 else 0
                            typeOptions.forEach { (index, label, dotColor) ->
                                val isSelected = index == selectedTypeIndex
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isSelected) compactSwitchSelectedBg else Color.Transparent,
                                    shadowElevation = if (isSelected && !isDarkTheme) 1.dp else 0.dp,
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { onSelectType(index) }
                                        .testTag("home_type_toggle_pill_$index")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) dotColor else dotColor.copy(alpha = 0.45f))
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) activeTabColor else inactiveTabColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedPeriod == HomeTransactionsPeriod.DAILY && summary.isShowingYesterdayFallback) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = noticeBg,
                        modifier = Modifier.testTag("home_yesterday_fallback_notice")
                    ) {
                        Text(
                            text = strings.yesterdayNotice,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 3. LEADERBOARD PODIUM + #4/#5 PILL ROWS (or honest empty state)
            if (topLeaderboardItems.isEmpty()) {
                val emptyText = strings.emptyReasonText(
                    isIncome = isIncome,
                    period = selectedPeriod,
                    isYesterdayFallback = summary.isShowingYesterdayFallback,
                    isPeriodCompletelyEmpty = summary.isPeriodCompletelyEmpty,
                    periodTitle = summary.periodTitle
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                        .testTag("home_unified_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                ReasonCategoryLeaderboard(
                    rankedItems = topLeaderboardItems,
                    currencyCode = currencyCode,
                    isDarkTheme = isDarkTheme,
                    showSharePercent = selectedMode == HomeTransactionsMode.TRENDING,
                    onItemClick = onClickRankedCategory,
                    testTagPrefix = "home_leaderboard"
                )
            }

            // 4. BOTTOM ROW: Centered small quiet-grey text links Daily | Weekly | Monthly with underline indicator
            HorizontalDivider(
                thickness = 0.75.dp,
                color = cardBorder.copy(alpha = 0.5f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_period_toggle"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectedPeriodIndex = HomeTransactionsPeriod.entries.indexOf(selectedPeriod)
                HomeTransactionsPeriod.entries.forEachIndexed { index, period ->
                    if (index > 0) {
                        Text(
                            text = "|",
                            style = MaterialTheme.typography.labelSmall,
                            color = inactiveTabColor.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                    val isSelected = index == selectedPeriodIndex
                    Column(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectPeriod(index) }
                            .padding(horizontal = 10.dp)
                            .testTag("home_period_toggle_pill_$index"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = strings.homePeriodLabel(period),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) activeTabColor else inactiveTabColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .width(if (isSelected) 18.dp else 0.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) activeTabColor else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSavingsQuietCard(
    progress: SavingsGoalProgressSummary?,
    runway: MoneyRunwaySummary,
    dailyLimit: DailySpendingLimitSummary = DailySpendingLimitSummary(),
    currencyCode: String,
    isDarkTheme: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onClick: () -> Unit
) {
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val pillBg = if (isDarkTheme) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("home_savings_quiet_card"),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        if (progress == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = v114.savingPlanTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg
                        ) {
                            Text(
                                text = v114.homeBeforeBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = mutedColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = v114.homeBeforeSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    Text(
                        text = v114.homeBeforeAction,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = v114.homeBeforeAction,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            val savedStr = FinanceFormatters.formatMoney(progress.goal.currentSavedAmount, currencyCode)
            val targetStr = FinanceFormatters.formatMoney(progress.goal.targetAmount, currencyCode)
            val remainingStr = FinanceFormatters.formatMoney(progress.remainingAmount, currencyCode)
            val runwayLine = when {
                !runway.hasValidBalance || !runway.hasEnoughData -> v114.runwayCalibratingShort
                runway.predictedDaysMin != runway.predictedDaysMax ->
                    v114.runwayMayLastRange(runway.predictedDaysMin, runway.predictedDaysMax)
                else -> v114.runwayMayLastSingle(runway.predictedDaysPrimary)
            }
            val progressFraction = (progress.percentComplete / 100f).coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = progress.goal.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${progress.percentComplete}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = v114.savingPlanTitle,
                            tint = mutedColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = financeColors.chartGrid,
                    strokeCap = StrokeCap.Round
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = v114.savedOfTargetText(savedStr, targetStr),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${v114.remainingLabel}: $remainingStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = runwayLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (dailyLimit.hasValidLimit) {
                        val limitTone = when (dailyLimit.status) {
                            DailyLimitStatus.OVER_LIMIT -> financeColors.expense
                            DailyLimitStatus.NEAR_LIMIT -> financeColors.warning
                            DailyLimitStatus.SAFE -> MaterialTheme.colorScheme.primary
                        }
                        Text(
                            text = v114.dailyLimitShortLabel(
                                FinanceFormatters.formatCompactMoney(dailyLimit.dailyLimit, currencyCode)
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = limitTone,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .testTag("home_savings_daily_limit_text")
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        val sampleState = DashboardViewModel.computeDashboard(
            month = YearMonth.now(),
            currencyCode = "ETB",
            rawAllTxs = SamplePreviewData.transactions,
            pendingCount = 2,
            allBudgets = emptyList(),
            allCats = SamplePreviewData.categories
        )
        DashboardScreen(uiState = sampleState, hasSmsPermission = true)
    }
}
