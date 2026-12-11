package com.keneni.finance.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keneni.finance.BuildConfig
import com.keneni.finance.R
import com.keneni.finance.data.preferences.SupportedCurrencies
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
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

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
                        } ?: error("Unable to open output stream")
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
                        } ?: error("Unable to open output stream")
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
                            ?: error("Unable to read backup file")
                    }
                }
                val message = contentResult.fold(
                    onSuccess = { jsonText ->
                        val restored = viewModel.restoreJsonBackup(jsonText)
                        restored.fold(
                            onSuccess = { count -> "Backup restored ($count transactions)." },
                            onFailure = { "Invalid backup file format." }
                        )
                    },
                    onFailure = { "Could not read selected file." }
                )
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    SettingsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onToggleDarkTheme = viewModel::setDarkTheme,
        onSelectCurrency = viewModel::setCurrencyCode,
        onExportCsv = {
            csvExportLauncher.launch("finance_transactions_${LocalDate.now()}.csv")
        },
        onBackupJson = {
            jsonBackupLauncher.launch("finance_backup_${LocalDate.now()}.json")
        },
        onRestoreJson = {
            jsonRestoreLauncher.launch(arrayOf("application/json", "text/plain"))
        },
        onLoadStudentDemo = {
            viewModel.loadStudentDemoData {
                scope.launch {
                    snackbarHostState.showSnackbar("Student demo data loaded.")
                }
            }
        },
        onClearAllData = {
            viewModel.clearAllUserData {
                scope.launch {
                    snackbarHostState.showSnackbar("All local transactions and budgets cleared.")
                }
            }
        }
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: (() -> Unit)? = null,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onExportCsv: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onLoadStudentDemo: () -> Unit,
    onClearAllData: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }

    if (showCurrencyDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = { Text("Select Currency") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SupportedCurrencies.options.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectCurrency(option.code)
                                    showCurrencyDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.currencyCode == option.code,
                                onClick = {
                                    onSelectCurrency(option.code)
                                    showCurrencyDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${option.code} (${option.symbol})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Offline-First") },
            text = {
                Text(
                    "Personal Finance Analyzer operates 100% offline on your device.\n\n" +
                        "• All transactions, categories, and budgets are stored strictly in your local Room/SQLite database.\n" +
                        "• No bank connections, no cloud sync, no account login, and no SMS permissions are requested or used.\n" +
                        "• Exports and backups use Android's system file picker so you stay in complete control of your files."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text("Clear All Local Data?") },
            text = {
                Text("This permanently removes all transactions, budgets, and custom categories from this device. Default categories will remain intact.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDataDialog = false
                        onClearAllData()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = financeColors.expense)
                ) {
                    Text("Clear Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text("Cancel")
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
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = tokens.spacing.md,
                    end = tokens.spacing.md,
                    top = tokens.spacing.md,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)
            ) {
                item {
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
                        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Currency, theme, local backups, and privacy controls",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Preferences Section
                item {
                    FinanceCard(contentPadding = 12.dp) {
                        Text(
                            text = "PREFERENCES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        SettingsRow(
                            icon = Icons.Rounded.CurrencyExchange,
                            title = "Currency",
                            subtitle = SupportedCurrencies.options
                                .firstOrNull { it.code == uiState.currencyCode }
                                ?.let { "${it.code} — ${it.label}" } ?: uiState.currencyCode,
                            onClick = { showCurrencyDialog = true },
                            modifier = Modifier.testTag("settings_currency_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleDarkTheme(!uiState.isDarkTheme) }
                                .padding(horizontal = 8.dp, vertical = 12.dp)
                                .testTag("settings_theme_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (uiState.isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dark Theme",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.isDarkTheme) "RichPath dark mode active" else "Light alabaster mode active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.isDarkTheme,
                                onCheckedChange = onToggleDarkTheme,
                                modifier = Modifier.testTag("settings_theme_switch")
                            )
                        }
                    }
                }

                // Data Management Section
                item {
                    FinanceCard(contentPadding = 12.dp) {
                        Text(
                            text = "DATA & BACKUP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        SettingsRow(
                            icon = Icons.Rounded.Download,
                            title = "Export Transactions (CSV)",
                            subtitle = "Save a spreadsheet-ready CSV via system picker",
                            onClick = onExportCsv,
                            modifier = Modifier.testTag("settings_export_csv_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        SettingsRow(
                            icon = Icons.Rounded.Backup,
                            title = "Backup Data (JSON)",
                            subtitle = "Export all categories, transactions, and budgets",
                            onClick = onBackupJson,
                            modifier = Modifier.testTag("settings_backup_json_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        SettingsRow(
                            icon = Icons.Rounded.Restore,
                            title = "Restore Backup (JSON)",
                            subtitle = "Import a previously saved local JSON backup",
                            onClick = onRestoreJson,
                            modifier = Modifier.testTag("settings_restore_json_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        SettingsRow(
                            icon = Icons.Rounded.School,
                            title = "Load Student Demo Data",
                            subtitle = "Insert sample allowance, food, transport & study entries",
                            onClick = onLoadStudentDemo,
                            modifier = Modifier.testTag("settings_load_demo_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        SettingsRow(
                            icon = Icons.Rounded.DeleteForever,
                            title = "Clear All Data",
                            subtitle = "Delete all local transactions, budgets & custom categories",
                            iconTint = financeColors.expense,
                            titleColor = financeColors.expense,
                            onClick = { showClearDataDialog = true },
                            modifier = Modifier.testTag("settings_clear_data_row")
                        )
                    }
                }

                // Privacy & About Section
                item {
                    FinanceCard(contentPadding = 12.dp) {
                        Text(
                            text = "PRIVACY & INFO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        SettingsRow(
                            icon = Icons.Rounded.Shield,
                            title = "Privacy & Offline Guarantee",
                            subtitle = "Zero cloud, zero bank linking, zero SMS access",
                            onClick = { showPrivacyDialog = true },
                            modifier = Modifier.testTag("settings_privacy_row")
                        )
                        HorizontalDivider(color = financeColors.cardBorder.copy(alpha = 0.7f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_app_icon_foreground_1796310282415),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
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
                                    text = "Version ${BuildConfig.VERSION_NAME} • ${BuildConfig.APPLICATION_ID}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${uiState.transactionCount} transactions • ${uiState.categoryCount} categories • ${uiState.budgetCount} budgets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    PersonalFinanceTheme(darkTheme = true) {
        SettingsScreen(
            uiState = SettingsUiState(
                currencyCode = "ETB",
                isDarkTheme = true,
                transactionCount = 15,
                categoryCount = 15,
                budgetCount = 5
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onToggleDarkTheme = {},
            onSelectCurrency = {},
            onExportCsv = {},
            onBackupJson = {},
            onRestoreJson = {},
            onLoadStudentDemo = {},
            onClearAllData = {}
        )
    }
}
