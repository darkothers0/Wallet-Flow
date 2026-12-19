package com.example.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.InvestmentEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.TransactionEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ExportManager
import com.example.domain.PassbookBuilder
import com.example.domain.PassbookSourceKind
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPassbookSheet(
    account: AccountEntity,
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    reimbursements: List<ReimbursementEntity>,
    reimbursementPayouts: List<ReimbursementPayoutEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    ledgerSettlements: List<LedgerSettlementEntity>,
    investments: List<InvestmentEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onOpenReconcile: () -> Unit,
    onOpenCsvImport: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalWalletFlowColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newestFirst by remember { mutableStateOf(true) }
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    val passbookRowsState by produceState<List<com.example.domain.PassbookRow>?>(
        initialValue = null,
        account, accountsById, transactions, reimbursements,
        reimbursementPayouts, ledgerEntries, ledgerSettlements, investments, newestFirst
    ) {
        value = withContext(Dispatchers.Default) {
            PassbookBuilder.buildPassbook(
                account = account,
                accountsById = accountsById,
                transactions = transactions,
                reimbursements = reimbursements,
                reimbursementPayouts = reimbursementPayouts,
                ledgerEntries = ledgerEntries,
                ledgerSettlements = ledgerSettlements,
                investments = investments,
                newestFirst = newestFirst
            )
        }
    }
    val passbookRows = passbookRowsState ?: emptyList()

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val chronological = passbookRows.let { if (newestFirst) it.reversed() else it }
                val csv = ExportManager.buildPassbookCsv(account.name, chronological)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowMessage("Passbook CSV exported (${passbookRows.size} rows)")
            }.onFailure {
                onShowMessage("Export failed: ${it.message}")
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${account.name} Passbook", style = MaterialTheme.typography.headlineSmall)
                    val balanceLabel = if (account.type == AccountType.CREDIT_CARD) {
                        "Outstanding Due: ${CurrencyFormatter.formatInr(account.creditCardOutstandingPaise, masked = isMasked)}"
                    } else {
                        "Live Balance: ${CurrencyFormatter.formatInr(account.balancePaise, masked = isMasked)}"
                    }
                    Text(
                        text = balanceLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (account.balancePaise < 0) semantic.expense else semantic.income
                    )
                }
                OutlinedButton(
                    onClick = { newestFirst = !newestFirst },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (newestFirst) "Newest" else "Oldest", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenReconcile,
                    modifier = Modifier.weight(1f).testTag("passbook_reconcile_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Balance, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reconcile", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenCsvImport,
                    modifier = Modifier.weight(1f).testTag("passbook_import_csv_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import CSV", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = {
                        csvLauncher.launch("${account.name.replace(" ", "_").lowercase()}_passbook.csv")
                    },
                    modifier = Modifier.weight(1f).testTag("passbook_export_csv_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export", style = MaterialTheme.typography.labelMedium)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (passbookRowsState == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(passbookRows, key = { it.id }) { row ->
                    val isOpening = row.sourceKind == PassbookSourceKind.OPENING
                    val deltaColor = when {
                        isOpening -> MaterialTheme.colorScheme.primary
                        row.deltaPaise >= 0L -> semantic.income
                        else -> semantic.expense
                    }
                    WalletCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = row.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(text = row.sourceKind.label, color = deltaColor)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${DateTimeUtils.formatDateFull(row.dateMillis)} • ${row.subtitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = CurrencyFormatter.formatInr(
                                        row.deltaPaise,
                                        masked = isMasked,
                                        showPlus = !isOpening
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = deltaColor
                                )
                                Text(
                                    text = "Bal: ${CurrencyFormatter.formatInr(row.runningBalancePaise, masked = isMasked)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun ReconcileAccountDialog(
    account: AccountEntity,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onConfirmReconcile: (actualBalancePaise: Long) -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val isCard = account.type == AccountType.CREDIT_CARD
    var actualInput by remember {
        mutableStateOf(
            if (isCard) CurrencyFormatter.paiseToEditableString(account.creditCardOutstandingPaise)
            else CurrencyFormatter.paiseToEditableString(account.balancePaise)
        )
    }

    val enteredPaise = CurrencyFormatter.rupeesInputToPaise(actualInput)
    val signedTargetPaise = if (enteredPaise != null) {
        if (isCard) -enteredPaise else enteredPaise
    } else null
    val discrepancyPaise = signedTargetPaise?.let { it - account.balancePaise }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile ${account.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isCard) {
                        "WalletFlow Card Due: ${CurrencyFormatter.formatInr(account.creditCardOutstandingPaise, masked = isMasked)}"
                    } else {
                        "WalletFlow Balance: ${CurrencyFormatter.formatInr(account.balancePaise, masked = isMasked)}"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = actualInput,
                    onValueChange = { actualInput = it },
                    label = {
                        Text(if (isCard) "Actual Card Due in Statement (₹)" else "Actual Bank/Cash Balance (₹)")
                    },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reconcile_actual_input")
                )
                if (discrepancyPaise != null) {
                    val diffLabel = when {
                        discrepancyPaise == 0L -> "Matches perfectly — no adjustment needed."
                        discrepancyPaise > 0L -> "Adjustment: +${CurrencyFormatter.formatInr(discrepancyPaise)} will be logged as Balance Reconciliation (Income/Credit)."
                        else -> "Adjustment: ${CurrencyFormatter.formatInr(abs(discrepancyPaise))} will be logged as Balance Reconciliation (Expense/Debit)."
                    }
                    Text(
                        text = diffLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            discrepancyPaise == 0L -> semantic.income
                            discrepancyPaise > 0L -> semantic.income
                            else -> semantic.expense
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (signedTargetPaise != null) {
                        onConfirmReconcile(signedTargetPaise)
                        onDismiss()
                    }
                },
                enabled = signedTargetPaise != null,
                modifier = Modifier.testTag("confirm_reconcile_button")
            ) {
                Text("Match Balance")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
