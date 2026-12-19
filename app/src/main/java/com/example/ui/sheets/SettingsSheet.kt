package com.example.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.data.local.VoiceShortcutEntity
import com.example.data.preferences.AppSettings
import com.example.domain.BiometricAuthHelper
import com.example.domain.DateTimeUtils
import com.example.ui.components.PinLockScreen
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    shortcuts: List<VoiceShortcutEntity>,
    onDismiss: () -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onToggleBalanceMask: () -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetTabVisible: (String, Boolean) -> Unit,
    onResetVisibleTabs: () -> Unit,
    onSetCardUtilizationAlertPercent: (Int) -> Unit = {},
    onParseBankAlertText: (String) -> Unit,
    onExportBackupJson: suspend () -> String,
    onBackupExported: () -> Unit,
    onImportBackupJson: (String) -> Unit,
    onSaveShortcut: (keyword: String, category: String, mode: PaymentMode?, accountId: Long?) -> Unit,
    onDeleteShortcut: (VoiceShortcutEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val semantic = LocalWalletFlowColors.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var showPasteAlertDialog by remember { mutableStateOf(false) }
    var pastedAlertText by remember { mutableStateOf("") }
    val biometricSupported = remember { BiometricAuthHelper.isBiometricAvailable(context) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    onBackupExported()
                    onShowMessage("Local JSON backup exported")
                }.onFailure {
                    onShowMessage("Export failed: ${it.message}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read selected file")
                }.onSuccess { json ->
                    onImportBackupJson(json)
                }.onFailure {
                    onShowMessage("Import failed: ${it.message}")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings & Privacy",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "100% on-device SQLite storage. Zero cloud sync or external servers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            WalletCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Dark Theme", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Charcoal & soft lavender palette",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.isDarkTheme,
                        onCheckedChange = onSetDarkTheme,
                        modifier = Modifier.testTag("settings_theme_switch")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Mask ₹ Balances", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Replace amounts with ₹•••••",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.isBalanceMasked,
                        onCheckedChange = { onToggleBalanceMask() },
                        modifier = Modifier.testTag("settings_mask_switch")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("4-Digit PIN Lock", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (settings.isPinEnabled) "Active on app launch (SHA-256)" else "Protect app launch locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.isPinEnabled,
                        onCheckedChange = { enable ->
                            if (enable) showPinSetupDialog = true else onDisablePin()
                        },
                        modifier = Modifier.testTag("settings_pin_switch")
                    )
                }

                if (settings.isPinEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Biometric Unlock", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (biometricSupported) "Fingerprint or face alongside PIN"
                                    else "Biometric hardware unavailable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.isBiometricEnabled && biometricSupported,
                            enabled = biometricSupported,
                            onCheckedChange = onSetBiometricEnabled,
                            modifier = Modifier.testTag("settings_biometric_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showPinSetupDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Change 4-Digit PIN")
                    }
                }
            }

            val optionalTabs = remember {
                listOf(
                    "ACCOUNTS" to "Accounts",
                    "CARDS" to "Credit Cards",
                    "INVESTMENTS" to "Investments",
                    "REIMBURSEMENTS" to "Reimbursements (Claims)",
                    "LEDGER" to "Party Ledger"
                )
            }
            val visibleCount = 1 + optionalTabs.count { (key, _) -> key !in settings.hiddenTabs }

            WalletCard(modifier = Modifier.testTag("settings_customize_tabs_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Main Screen Tabs", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Hide tabs from the main bar and the + entry sheet. All saved data stays safe.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = "$visibleCount/${optionalTabs.size + 1} shown",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Home (Overview)", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(text = "Always on", color = semantic.income)
                }

                optionalTabs.forEach { (tabKey, label) ->
                    val isVisible = tabKey !in settings.hiddenTabs
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = isVisible,
                            onCheckedChange = { checked -> onSetTabVisible(tabKey, checked) },
                            modifier = Modifier.testTag("settings_tab_switch_${tabKey.lowercase()}")
                        )
                    }
                }

                if (settings.hiddenTabs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onResetVisibleTabs,
                        modifier = Modifier.fillMaxWidth().testTag("settings_reset_tabs_button")
                    ) {
                        Text("Show All Tabs")
                    }
                }
            }

            WalletCard(modifier = Modifier.testTag("settings_card_util_alert_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Card Utilization Alert", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Warn when a credit card crosses this share of its limit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = if (settings.cardUtilizationAlertPercent <= 0) "Off" else "${settings.cardUtilizationAlertPercent}%",
                        color = if (settings.cardUtilizationAlertPercent <= 0) MaterialTheme.colorScheme.onSurfaceVariant else semantic.warning
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Off", 30 to "30%", 50 to "50%", 70 to "70%").forEach { (value, label) ->
                        FilterChip(
                            selected = settings.cardUtilizationAlertPercent == value,
                            onClick = { onSetCardUtilizationAlertPercent(value) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("settings_util_threshold_$value")
                        )
                    }
                }
            }

            WalletCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("UPI & Bank Alert Import", style = MaterialTheme.typography.titleMedium)
                            StatusPill(
                                text = "Zero Permissions",
                                color = semantic.income
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "Share any bank/UPI SMS to WalletFlow or paste an alert below to queue it locally for 1-tap approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        pastedAlertText = clipboardManager.getText()?.text.orEmpty()
                        showPasteAlertDialog = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_paste_alert_button")
                ) {
                    Text("Paste & Parse Bank / UPI Alert")
                }
            }

            WalletCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Voice & Merchant Shortcuts", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${shortcuts.size} custom merchant rules active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showShortcutsDialog = true },
                        modifier = Modifier.testTag("settings_shortcuts_button")
                    ) {
                        Text("Manage")
                    }
                }
            }

            WalletCard {
                Text("Local JSON Backup & Restore", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Save or restore all accounts, transactions, claims, ledger entries, investments, shortcuts, budgets, and rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (settings.lastBackupMillis > 0L) {
                        "Last backup exported: ${DateTimeUtils.formatDateFull(settings.lastBackupMillis)}"
                    } else {
                        "No local backup exported yet (14-day nudge enabled)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            exportLauncher.launch("walletflow_backup_${System.currentTimeMillis() / 1000}.json")
                        },
                        modifier = Modifier.weight(1f).testTag("export_json_backup_button")
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier.weight(1f).testTag("import_json_backup_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        Dialog(
            onDismissRequest = { showPinSetupDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            PinLockScreen(
                title = "Set 4-Digit PIN",
                subtitle = "Stored locally as a salted SHA-256 hash",
                onPinComplete = { newPin ->
                    onSetPin(newPin)
                    showPinSetupDialog = false
                },
                onCancel = { showPinSetupDialog = false }
            )
        }
    }

    if (showShortcutsDialog) {
        VoiceShortcutsDialog(
            shortcuts = shortcuts,
            categories = categories,
            accounts = accounts,
            isMasked = settings.isBalanceMasked,
            onDismiss = { showShortcutsDialog = false },
            onSaveShortcut = onSaveShortcut,
            onDeleteShortcut = onDeleteShortcut
        )
    }

    if (showPasteAlertDialog) {
        AlertDialog(
            onDismissRequest = { showPasteAlertDialog = false },
            title = { Text("Paste Bank / UPI Alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste an SMS or UPI alert (e.g. \"Rs.250 debited via UPI to Swiggy\") to parse and queue it on-device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pastedAlertText,
                        onValueChange = { pastedAlertText = it },
                        label = { Text("Alert text") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("paste_alert_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onParseBankAlertText(pastedAlertText)
                        showPasteAlertDialog = false
                    },
                    enabled = pastedAlertText.isNotBlank(),
                    modifier = Modifier.testTag("parse_alert_confirm_button")
                ) {
                    Text("Parse & Queue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteAlertDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
