package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ExportManager
import com.example.domain.PartyLedgerRow
import com.example.domain.PartyLedgerSummary
import com.example.domain.PartyRowKind
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyLedgerDetailSheet(
    summary: PartyLedgerSummary,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onRecordPartyEntry: (
        partyName: String,
        isReceivedFromParty: Boolean,
        amountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long,
        notes: String,
        dueDateMillis: Long?
    ) -> Unit,
    onDeleteEntry: (LedgerEntryEntity) -> Unit,
    onDeleteSettlement: (LedgerSettlementEntity) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalWalletFlowColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    var newestFirst by remember { mutableStateOf(true) }
    var dialogInitialReceived by remember { mutableStateOf<Boolean?>(null) }
    var pendingDeleteRow by remember { mutableStateOf<PartyLedgerRow?>(null) }

    val displayRows = remember(summary.rowsChronological, newestFirst) {
        if (newestFirst) summary.rowsChronological.asReversed() else summary.rowsChronological
    }

    val netColor = when {
        summary.netBalancePaise > 0L -> semantic.income
        summary.netBalancePaise < 0L -> semantic.expense
        else -> MaterialTheme.colorScheme.primary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(netColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = summary.partyName.take(2).uppercase(),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = netColor
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = summary.partyName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summary.rowsChronological.size} ledger ${if (summary.rowsChronological.size == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = {
                            ExportManager.sharePlainText(
                                context = context,
                                subject = "Party Ledger - ${summary.partyName}",
                                text = ExportManager.buildPartyLedgerShareText(summary)
                            )
                        },
                        modifier = Modifier.testTag("party_share_statement_button")
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Share party ledger",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close party ledger")
                    }
                }
            }

            // 2. Net Party Balance Card
            WalletCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                borderColor = netColor.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = when {
                                summary.netBalancePaise > 0L -> "${summary.partyName} owes you"
                                summary.netBalancePaise < 0L -> "You owe ${summary.partyName}"
                                else -> "Account Settled"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = CurrencyFormatter.formatInr(summary.netBalancePaise, masked = isMasked, showPlus = true),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = netColor
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "You Gave: ${CurrencyFormatter.formatCompactInr(summary.totalGivenPaise, masked = isMasked)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.expense
                        )
                        Text(
                            text = "You Got: ${CurrencyFormatter.formatCompactInr(summary.totalReceivedPaise, masked = isMasked)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.income
                        )
                    }
                }
            }

            // 3. Direct Paid / Received Buttons inside Party Ledger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { dialogInitialReceived = false },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("party_you_gave_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.CallMade, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("You Gave (-)")
                }
                Button(
                    onClick = { dialogInitialReceived = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.income,
                        contentColor = MaterialTheme.colorScheme.surface
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("party_you_got_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.CallReceived, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("You Got (+)")
                }
            }

            // 4. Statement Header + Sort Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ledger Statement", style = MaterialTheme.typography.titleMedium)
                FilterChip(
                    selected = !newestFirst,
                    onClick = { newestFirst = !newestFirst },
                    leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (newestFirst) "Newest First" else "Oldest First") }
                )
            }

            if (displayRows.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.SwapVert,
                    title = "No entries yet",
                    subtitle = "Tap \"You Gave (-)\" or \"You Got (+)\" above to add a dated ledger entry."
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayRows, key = { it.rowKey }) { row ->
                        val rowColor = if (row.isOutflowToParty) semantic.expense else semantic.income
                        val runColor = when {
                            row.runningNetBalancePaise > 0L -> semantic.income
                            row.runningNetBalancePaise < 0L -> semantic.expense
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val accName = row.accountId?.let { accountsById[it]?.name }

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
                                            text = DateTimeUtils.formatDateFull(row.dateMillis),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        StatusPill(text = row.kind.label, color = rowColor)
                                        if (row.isOverdue) {
                                            StatusPill(text = "Overdue", color = semantic.expense)
                                        }
                                    }
                                    if (row.notes.isNotBlank() || accName != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = listOfNotNull(
                                                row.notes.takeIf { it.isNotBlank() },
                                                accName?.let { "Via $it" }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    row.dueDateMillis?.let { due ->
                                        Text(
                                            text = "Due: ${DateTimeUtils.formatDateShort(due)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (row.isOverdue) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = CurrencyFormatter.formatInr(row.amountPaise, masked = isMasked),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = rowColor
                                    )
                                    Text(
                                        text = "Bal: ${CurrencyFormatter.formatInr(row.runningNetBalancePaise, masked = isMasked, showPlus = true)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = runColor
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDeleteRow = row },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete ledger row",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    dialogInitialReceived?.let { initialReceived ->
        PartyTransactionDialog(
            lockedPartyName = summary.partyName,
            existingParties = emptyList(),
            currentPartyNetPaise = summary.netBalancePaise,
            initialIsReceived = initialReceived,
            accounts = accounts,
            isMasked = isMasked,
            onDismiss = { dialogInitialReceived = null },
            onSave = { partyName, isReceived, amt, accId, adjustAcc, dateMs, notes, dueMs ->
                onRecordPartyEntry(partyName, isReceived, amt, accId, adjustAcc, dateMs, notes, dueMs)
                dialogInitialReceived = null
            }
        )
    }

    pendingDeleteRow?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRow = null },
            title = { Text("Delete Ledger Record?") },
            text = {
                Text(
                    if (row.settlement != null) {
                        "Delete this ${CurrencyFormatter.formatInr(row.amountPaise, masked = isMasked)} payment record? It will also revert its linked account adjustment."
                    } else {
                        "Delete this ${CurrencyFormatter.formatInr(row.amountPaise, masked = isMasked)} entry and any linked settlements?"
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (row.settlement != null) {
                        onDeleteSettlement(row.settlement)
                    } else if (row.entry != null) {
                        onDeleteEntry(row.entry)
                    }
                    pendingDeleteRow = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRow = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyTransactionDialog(
    lockedPartyName: String? = null,
    existingParties: List<String> = emptyList(),
    currentPartyNetPaise: Long = 0L,
    initialIsReceived: Boolean = false,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        partyName: String,
        isReceivedFromParty: Boolean,
        amountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long,
        notes: String,
        dueDateMillis: Long?
    ) -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    var partyName by remember { mutableStateOf(lockedPartyName ?: "") }
    var isReceivedFromParty by remember { mutableStateOf(initialIsReceived) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var dueDateMillis by remember { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var adjustAccountNow by remember { mutableStateOf(accounts.isNotEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pickingDueDate by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (lockedPartyName != null) "Add Entry • $lockedPartyName"
                else "New Party Ledger Entry"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (lockedPartyName == null) {
                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it; errorText = null },
                        label = { Text("Party / Person Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("party_dialog_name_input")
                    )
                    if (existingParties.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            existingParties.forEach { existing ->
                                SuggestionChip(
                                    onClick = { partyName = existing; errorText = null },
                                    label = { Text(existing, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        selected = !isReceivedFromParty,
                        onClick = { isReceivedFromParty = false },
                        label = { Text("You Gave / Paid") },
                        modifier = Modifier.testTag("party_direction_gave")
                    )
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        selected = isReceivedFromParty,
                        onClick = { isReceivedFromParty = true },
                        label = { Text("You Got / Received") },
                        modifier = Modifier.testTag("party_direction_got")
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_dialog_amount_input")
                )

                // Helpful 1-tap Settle Balance chip if opposite balance exists
                val canSettleExact = (isReceivedFromParty && currentPartyNetPaise > 0L) ||
                    (!isReceivedFromParty && currentPartyNetPaise < 0L)
                if (canSettleExact) {
                    val exactPaise = abs(currentPartyNetPaise)
                    FilterChip(
                        selected = false,
                        onClick = {
                            amountText = CurrencyFormatter.paiseToEditableString(exactPaise)
                            errorText = null
                        },
                        label = {
                            Text("Fill Pending Balance (${CurrencyFormatter.formatInr(exactPaise, masked = isMasked)})")
                        },
                        modifier = Modifier.testTag("party_dialog_fill_balance")
                    )
                }

                OutlinedButton(
                    onClick = {
                        pickingDueDate = false
                        showDatePicker = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("party_dialog_date_button")
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Date: ${DateTimeUtils.formatDateFull(selectedDateMillis)}")
                }

                if (accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isReceivedFromParty) "Credit into account?" else "Deduct from account?",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Turn off for past historical entries",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = adjustAccountNow, onCheckedChange = { adjustAccountNow = it })
                    }
                    if (adjustAccountNow) {
                        AccountSelectorField(
                            label = if (isReceivedFromParty) "Deposit Into Account" else "Paid From Account",
                            accounts = accounts,
                            selectedAccountId = selectedAccountId,
                            isMasked = isMasked,
                            onSelect = { selectedAccountId = it.id }
                        )
                    }
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Particulars / Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_dialog_notes_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            pickingDueDate = true
                            showDatePicker = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            dueDateMillis?.let { "Due: ${DateTimeUtils.formatDateShort(it)}" }
                                ?: "Due Date (Optional)"
                        )
                    }
                    if (dueDateMillis != null) {
                        TextButton(onClick = { dueDateMillis = null }) { Text("Clear") }
                    }
                }

                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanParty = partyName.trim()
                    val amt = CurrencyFormatter.rupeesInputToPaise(amountText)
                    if (cleanParty.isBlank()) {
                        errorText = "Enter a party name."
                        return@Button
                    }
                    if (amt == null || amt <= 0L) {
                        errorText = "Enter a valid positive ₹ amount."
                        return@Button
                    }
                    onSave(
                        cleanParty,
                        isReceivedFromParty,
                        amt,
                        selectedAccountId,
                        adjustAccountNow,
                        selectedDateMillis,
                        notesText,
                        dueDateMillis
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isReceivedFromParty) semantic.income else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("party_dialog_save_button")
            ) { Text("Save Entry") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val initialLocal = if (pickingDueDate) dueDateMillis ?: System.currentTimeMillis() else selectedDateMillis
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(initialLocal)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        val localPicked = DateTimeUtils.utcPickerMillisToLocalStartOfDay(picked)
                        if (pickingDueDate) dueDateMillis = localPicked else selectedDateMillis = localPicked
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
