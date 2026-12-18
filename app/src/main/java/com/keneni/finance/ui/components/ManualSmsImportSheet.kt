package com.keneni.finance.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.keneni.finance.data.local.entity.SimProfileEntity
import com.keneni.finance.data.repository.FinanceRepository
import com.keneni.finance.sms.RawSmsMessage
import com.keneni.finance.sms.SimIdentityUtils
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.V114Localization
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualSmsImportOverlay(
    currencyCode: String,
    simProfiles: List<SimProfileEntity>,
    activeSimProfileId: Long,
    lastScanEpochMillis: Long,
    lastScanProviderSummary: String,
    onNavigateBack: () -> Unit,
    onRescanInbox: suspend () -> FinanceRepository.InboxImportResult,
    onLoadRecentInbox: suspend () -> List<RawSmsMessage>,
    onPreviewSms: suspend (sender: String?, body: String, timestampMillis: Long, simId: Long) -> FinanceRepository.ManualSmsPreviewResult,
    onCommitSms: suspend (
        preview: FinanceRepository.ManualSmsPreviewResult,
        simId: Long,
        confirmAddNewAccount: Boolean,
        userReasonHint: String?,
        applyPatternAlways: Boolean
    ) -> FinanceRepository.ManualSmsCommitResult
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val strings = LocalStrings.current
    val v114 = LocalV114Strings.current
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var modeIndex by remember { mutableIntStateOf(1) } // 0 = Rescan, 1 = Paste SMS, 2 = Pick recent
    var senderInput by remember { mutableStateOf("") }
    var bodyInput by remember { mutableStateOf("") }
    var selectedTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedSimId by remember(activeSimProfileId) { mutableLongStateOf(activeSimProfileId) }

    var previewResult by remember { mutableStateOf<FinanceRepository.ManualSmsPreviewResult?>(null) }
    var confirmAddNewAccount by remember { mutableStateOf(true) }
    var reasonHintInput by remember { mutableStateOf("") }
    var applyAlwaysRule by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    var recentMessages by remember { mutableStateOf<List<RawSmsMessage>>(emptyList()) }
    var hasReadSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val readSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = (perms[Manifest.permission.READ_SMS] == true) ||
            (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED)
        hasReadSmsPermission = granted
        if (granted && modeIndex == 2) {
            scope.launch {
                recentMessages = runCatching { onLoadRecentInbox() }.getOrDefault(emptyList())
            }
        } else if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(v114.grantPermissionButton)
            }
        }
    }

    LaunchedEffect(modeIndex, hasReadSmsPermission) {
        if (modeIndex == 2 && hasReadSmsPermission && recentMessages.isEmpty()) {
            recentMessages = runCatching { onLoadRecentInbox() }.getOrDefault(emptyList())
        }
    }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm")
    }

    fun triggerPreview(rawSender: String?, body: String, ts: Long, simId: Long) {
        if (body.trim().isEmpty()) return
        scope.launch {
            isBusy = true
            val res = onPreviewSms(rawSender?.trim().orEmpty(), body.trim(), ts, simId)
            previewResult = res
            confirmAddNewAccount = res.isNewAccountOnSim
            reasonHintInput = if (res.needsReasonHint) "" else res.reason
            applyAlwaysRule = false
            isBusy = false
        }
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
                    .testTag("manual_sms_import_screen"),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                item(key = "manual_import_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("manual_import_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backCd,
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v114.manualImportTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = v114.manualImportDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Mode selector: Rescan / Paste SMS / Recent inbox
                item(key = "manual_import_modes") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val modes = listOf(
                            0 to v114.modeRescanInbox,
                            1 to v114.modePasteSms,
                            2 to v114.modePickRecent
                        )
                        modes.forEach { (idx, label) ->
                            val selected = modeIndex == idx
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else if (financeColors.isDark) {
                                    RichPathCardElevated
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        modeIndex = idx
                                        previewResult = null
                                    }
                                    .testTag("manual_import_mode_$idx")
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Mode 0: Rescan inbox
                if (modeIndex == 0) {
                    item(key = "manual_mode_rescan") {
                        FinanceCard(contentPadding = 16.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = v114.rescanMessagesTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = v114.rescanMessagesDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val lastScanText = if (lastScanEpochMillis > 0L) {
                                    "${v114.lastScanPrefix}: ${
                                        dateFormatter.format(
                                            Instant.ofEpochMilli(lastScanEpochMillis).atZone(ZoneId.systemDefault())
                                        )
                                    }"
                                } else {
                                    v114.neverScannedYet
                                }
                                Text(
                                    text = lastScanText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (lastScanProviderSummary.isNotBlank()) {
                                    Text(
                                        text = "${v114.scanFoundSummaryLabel}: $lastScanProviderSummary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (!hasReadSmsPermission) {
                                            com.keneni.finance.security.AppLockSession.beginExternalFlow()
                                            runCatching {
                                                readSmsLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_SMS,
                                                        Manifest.permission.RECEIVE_SMS
                                                    )
                                                )
                                            }
                                            return@Button
                                        }
                                        scope.launch {
                                            isBusy = true
                                            try {
                                                val result = onRescanInbox()
                                                val msg = if (result.importedCount > 0) {
                                                    v114.importedCountToast(result.importedCount)
                                                } else if (result.foundCountsByProvider.isNotEmpty()) {
                                                    result.foundCountsByProvider.entries.joinToString(" • ") { "${it.key}: ${it.value}" }
                                                } else {
                                                    v114.noBankMessagesFound
                                                }
                                                snackbarHostState.showSnackbar(msg)
                                            } catch (t: Throwable) {
                                                if (t is kotlinx.coroutines.CancellationException) throw t
                                                snackbarHostState.showSnackbar(
                                                    t.localizedMessage ?: "Unable to rescan SMS inbox right now."
                                                )
                                            } finally {
                                                isBusy = false
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("manual_rescan_now_button")
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(v114.rescanningLabel)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (hasReadSmsPermission) v114.rescanNowButton else v114.grantPermissionButton)
                                    }
                                }
                            }
                        }
                    }
                }

                // Mode 1: Paste SMS
                if (modeIndex == 1) {
                    item(key = "manual_mode_paste") {
                        FinanceCard(contentPadding = 16.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = senderInput,
                                    onValueChange = { senderInput = it },
                                    label = { Text(v114.senderOptionalLabel) },
                                    placeholder = { Text(v114.senderPlaceholder) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_paste_sender_input")
                                )
                                OutlinedTextField(
                                    value = bodyInput,
                                    onValueChange = { bodyInput = it },
                                    label = { Text(v114.smsBodyLabel) },
                                    placeholder = { Text(v114.smsBodyPlaceholder) },
                                    minLines = 4,
                                    maxLines = 7,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_paste_body_input")
                                )
                                Button(
                                    onClick = {
                                        selectedTimestamp = System.currentTimeMillis()
                                        triggerPreview(senderInput, bodyInput, selectedTimestamp, selectedSimId)
                                    },
                                    enabled = bodyInput.trim().isNotEmpty() && !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("manual_paste_preview_button")
                                ) {
                                    Text(v114.previewSmsButton)
                                }
                            }
                        }
                    }
                }

                // Mode 2: Pick from recent inbox messages
                if (modeIndex == 2) {
                    if (!hasReadSmsPermission) {
                        item(key = "manual_mode_recent_permission") {
                            FinanceCard(contentPadding = 16.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = v114.smsPermissionNeededForInbox,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = {
                                            com.keneni.finance.security.AppLockSession.beginExternalFlow()
                                            runCatching {
                                                readSmsLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.READ_SMS,
                                                        Manifest.permission.RECEIVE_SMS
                                                    )
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("manual_recent_grant_permission")
                                    ) {
                                        Text(v114.grantPermissionButton)
                                    }
                                }
                            }
                        }
                    } else if (recentMessages.isEmpty()) {
                        item(key = "manual_mode_recent_empty") {
                            FinanceCard(contentPadding = 16.dp) {
                                Text(
                                    text = v114.recentInboxEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(recentMessages.take(30)) { msg ->
                            val safeSender = SimIdentityUtils.scrubRawNumbers(msg.address.orEmpty()).ifBlank { "SMS" }
                            val safePreview = SimIdentityUtils.scrubRawNumbers(msg.body.orEmpty().take(120))
                            val dateStr = dateFormatter.format(
                                Instant.ofEpochMilli(msg.dateEpochMillis).atZone(ZoneId.systemDefault())
                            )
                            FinanceCard(
                                contentPadding = 14.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        senderInput = msg.address.orEmpty()
                                        bodyInput = msg.body.orEmpty()
                                        selectedTimestamp = msg.dateEpochMillis
                                        triggerPreview(msg.address, msg.body.orEmpty(), msg.dateEpochMillis, selectedSimId)
                                    }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = safeSender,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = dateStr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = safePreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Parse Preview Card (shown for Paste SMS or Picked recent inbox message)
                previewResult?.let { preview ->
                    item(key = "manual_parse_preview_card") {
                        FinanceCard(
                            contentPadding = 16.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_parse_preview_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = v114.parsePreviewTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (!preview.isRecognized) {
                                    Text(
                                        text = v114.notRecognizedSmsNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = financeColors.expense
                                    )
                                } else {
                                    PreviewFieldRow(strings.accountLabel, buildString {
                                        append(preview.bankDisplayName)
                                        if (preview.maskedAccountTail.isNotBlank()) {
                                            append(" (${preview.maskedAccountTail})")
                                        }
                                    })
                                    preview.amount?.let { amt ->
                                        val isIn = preview.isIncoming == true
                                        PreviewFieldRow(
                                            label = strings.amountLabel,
                                            value = FinanceFormatters.formatSignedMoney(amt, currencyCode, isIn),
                                            valueColor = if (isIn) financeColors.income else financeColors.expense
                                        )
                                    }
                                    preview.balance?.let { bal ->
                                        PreviewFieldRow(
                                            label = strings.balanceAfterLabel,
                                            value = FinanceFormatters.formatMoney(bal, currencyCode)
                                        )
                                    }
                                    PreviewFieldRow(
                                        label = strings.reasonLabel,
                                        value = preview.reason.ifBlank { strings.reasonNotFound }
                                    )
                                    PreviewFieldRow(
                                        label = strings.dateLabel,
                                        value = dateFormatter.format(
                                            Instant.ofEpochMilli(preview.dateEpochMillis).atZone(ZoneId.systemDefault())
                                        )
                                    )

                                    HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.5f))

                                    // SIM Profile chooser
                                    if (simProfiles.isNotEmpty()) {
                                        Text(
                                            text = v114.chooseSimLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            simProfiles.forEach { sim ->
                                                SimProfilePill(
                                                    profile = sim,
                                                    isSelected = sim.id == selectedSimId,
                                                    onClick = {
                                                        selectedSimId = sim.id
                                                        triggerPreview(senderInput, bodyInput, selectedTimestamp, sim.id)
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    if (preview.isDuplicate) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = financeColors.warningContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = v114.duplicateSmsWarning,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = financeColors.warning,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                    if (preview.isNewAccountOnSim) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (financeColors.isDark) RichPathCardElevated else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, financeColors.cardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = v114.newAccountOnSimNotice,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { confirmAddNewAccount = !confirmAddNewAccount }
                                                ) {
                                                    Checkbox(
                                                        checked = confirmAddNewAccount,
                                                        onCheckedChange = { confirmAddNewAccount = it },
                                                        modifier = Modifier.testTag("manual_confirm_new_account_checkbox")
                                                    )
                                                    Text(
                                                        text = v114.confirmAddNewAccountCheck,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (preview.needsReasonHint) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = v114.whatWasThisForTitle,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                V114Localization.quickReasonChips.take(8).forEach { chip ->
                                                    val sel = reasonHintInput.trim().equals(chip, ignoreCase = true)
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (sel) MaterialTheme.colorScheme.primary else financeColors.cardBorder
                                                        ),
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .clickable { reasonHintInput = chip }
                                                    ) {
                                                        Text(
                                                            text = chip,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            OutlinedTextField(
                                                value = reasonHintInput,
                                                onValueChange = { reasonHintInput = it },
                                                placeholder = { Text(v114.customReasonPlaceholder) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("manual_reason_hint_input")
                                            )
                                            if (preview.learnedDraft?.canSaveAsAlwaysRule == true) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.clickable { applyAlwaysRule = !applyAlwaysRule }
                                                ) {
                                                    Checkbox(
                                                        checked = applyAlwaysRule,
                                                        onCheckedChange = { applyAlwaysRule = it }
                                                    )
                                                    Text(
                                                        text = v114.applyAlwaysRule,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { previewResult = null },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                        ) {
                                            Text(strings.cancelLabel)
                                        }
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    isBusy = true
                                                    val res = onCommitSms(
                                                        preview,
                                                        selectedSimId,
                                                        confirmAddNewAccount,
                                                        reasonHintInput.trim().takeIf { it.isNotEmpty() },
                                                        applyAlwaysRule
                                                    )
                                                    isBusy = false
                                                    when (res) {
                                                        is FinanceRepository.ManualSmsCommitResult.Imported -> {
                                                            previewResult = null
                                                            bodyInput = ""
                                                            val msg = if (res.newCandidate != null && res.txCount == 0) {
                                                                v114.candidateSavedToast
                                                            } else {
                                                                v114.importedCountToast(res.txCount)
                                                            }
                                                            snackbarHostState.showSnackbar(msg)
                                                        }
                                                        FinanceRepository.ManualSmsCommitResult.DuplicateSkipped -> {
                                                            snackbarHostState.showSnackbar(v114.duplicateSkippedToast)
                                                        }
                                                        FinanceRepository.ManualSmsCommitResult.Failed -> {
                                                            snackbarHostState.showSnackbar(v114.notRecognizedSmsNote)
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !preview.isDuplicate && !isBusy,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("manual_import_confirm_button")
                                        ) {
                                            Text(v114.importButton)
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
}

@Composable
private fun PreviewFieldRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
