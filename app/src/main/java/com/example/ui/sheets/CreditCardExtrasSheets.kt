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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CardEmiEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.TransactionEntity
import com.example.domain.CardStatementCycle
import com.example.domain.CreditCardBillingCalculator
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditCardStatementHistorySheet(
    card: AccountEntity,
    accountsById: Map<Long, AccountEntity>,
    transactions: List<TransactionEntity>,
    reimbursements: List<ReimbursementEntity>,
    reimbursementPayouts: List<ReimbursementPayoutEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    ledgerSettlements: List<LedgerSettlementEntity>,
    investments: List<InvestmentEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val history by produceState<List<CardStatementCycle>?>(
        initialValue = null,
        card,
        accountsById,
        transactions,
        reimbursements,
        reimbursementPayouts,
        ledgerEntries,
        ledgerSettlements,
        investments
    ) {
        value = withContext(Dispatchers.Default) {
            CreditCardBillingCalculator.calculateHistory(
                card = card,
                accountsById = accountsById,
                transactions = transactions,
                reimbursements = reimbursements,
                reimbursementPayouts = reimbursementPayouts,
                ledgerEntries = ledgerEntries,
                ledgerSettlements = ledgerSettlements,
                investments = investments,
                cycles = 6
            )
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${card.name} Statements",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Bill day ${card.billingCycleDay} • Due day ${card.dueDayOfMonth} • Past 6 cycles & upcoming",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val loadedHistory = history
            if (loadedHistory == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(440.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(loadedHistory, key = { "${it.label}_${it.statementDateMillis}" }) { cycle ->
                        StatementCycleCard(
                            cycle = cycle,
                            isMasked = isMasked,
                            incomeColor = semantic.income,
                            expenseColor = semantic.expense,
                            warningColor = semantic.warning
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().testTag("close_statement_history_button")
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun StatementCycleCard(
    cycle: CardStatementCycle,
    isMasked: Boolean,
    incomeColor: androidx.compose.ui.graphics.Color,
    expenseColor: androidx.compose.ui.graphics.Color,
    warningColor: androidx.compose.ui.graphics.Color
) {
    val badgeText: String
    val badgeColor: androidx.compose.ui.graphics.Color
    when {
        cycle.isUnbilled -> {
            badgeText = "Unbilled"
            badgeColor = warningColor
        }
        cycle.isPaid && cycle.billedAmountPaise == 0L -> {
            badgeText = "Zero Bill"
            badgeColor = incomeColor
        }
        cycle.isPaid -> {
            badgeText = "Paid"
            badgeColor = incomeColor
        }
        else -> {
            badgeText = "Due ${CurrencyFormatter.formatCompactInr(cycle.remainingDuePaise, masked = isMasked)}"
            badgeColor = expenseColor
        }
    }

    WalletCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cycle.label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${DateTimeUtils.formatDateShort(cycle.cycleStartMillis)} – ${DateTimeUtils.formatDateShort(cycle.statementDateMillis)} • ${cycle.txCount} ${if (cycle.txCount == 1) "entry" else "entries"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(text = badgeText, color = badgeColor)
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (cycle.isUnbilled) "Spends so far" else "Statement Bill",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.formatInr(cycle.billedAmountPaise, masked = isMasked),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Payments",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.formatInr(cycle.paymentsInCyclePaise, masked = isMasked),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = incomeColor
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Due Date",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = DateTimeUtils.formatDateShort(cycle.dueDateMillis),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (!cycle.isPaid && !cycle.isUnbilled) expenseColor else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun CardEmisHeaderRow(
    onAddEmi: () -> Unit,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Card EMIs & Installments", style = MaterialTheme.typography.titleLarge)
            Text(
                "Track active EMI plans & optionally log monthly bills",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = onAddEmi,
            enabled = enabled,
            modifier = Modifier.testTag("add_card_emi_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add EMI")
        }
    }
}

@Composable
fun CardEmiItemCard(
    emi: CardEmiEntity,
    cardName: String,
    isMasked: Boolean,
    onMarkPaid: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val progress = if (emi.totalMonths > 0) {
        (emi.paidMonths.toFloat() / emi.totalMonths.toFloat()).coerceIn(0f, 1f)
    } else 0f

    WalletCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_emi_item_${emi.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = emi.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        text = if (emi.isCompleted) "Completed" else "${emi.paidMonths}/${emi.totalMonths} paid",
                        color = if (emi.isCompleted) semantic.income else MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "$cardName • ${CurrencyFormatter.formatInr(emi.monthlyInstallmentPaise, masked = isMasked)}/mo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit EMI")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete EMI",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = if (emi.isCompleted) semantic.income else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (emi.isCompleted) {
                    "All ${emi.totalMonths} installments cleared"
                } else {
                    "${emi.remainingMonths} left • ${CurrencyFormatter.formatInr(emi.remainingAmountPaise, masked = isMasked)} remaining"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (emi.isCompleted) semantic.income else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (!emi.isCompleted) {
                Button(
                    onClick = onMarkPaid,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("emi_mark_paid_${emi.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mark Paid")
                }
            }
        }
    }
}

@Composable
fun CardEmiEmptyState() {
    EmptyStateCard(
        icon = Icons.Rounded.Receipt,
        title = "No EMIs tracked",
        subtitle = "Add phone, laptop, or No-Cost EMIs on your credit cards to track remaining months."
    )
}

@Composable
fun MarkEmiPaidDialog(
    emi: CardEmiEntity,
    cardName: String,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (logAsCardExpense: Boolean) -> Unit
) {
    var logAsExpense by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark Installment Paid") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Mark installment ${emi.paidMonths + 1} of ${emi.totalMonths} for \"${emi.title}\" (${CurrencyFormatter.formatInr(emi.monthlyInstallmentPaise, masked = isMasked)}) as paid?",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = logAsExpense,
                        onCheckedChange = { logAsExpense = it }
                    )
                    Text(
                        text = "Also log as expense on $cardName",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(logAsExpense) },
                modifier = Modifier.testTag("confirm_mark_emi_paid_button")
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEmiEditorDialog(
    editing: CardEmiEntity?,
    creditCards: List<AccountEntity>,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        cardAccountId: Long,
        title: String,
        totalPrincipalPaise: Long,
        monthlyInstallmentPaise: Long,
        totalMonths: Int,
        paidMonths: Int,
        startDateMillis: Long,
        notes: String
    ) -> Unit
) {
    var selectedCardId by remember {
        mutableStateOf(editing?.cardAccountId ?: creditCards.firstOrNull()?.id ?: 0L)
    }
    var title by remember { mutableStateOf(editing?.title ?: "") }
    var principalText by remember {
        mutableStateOf(
            if (editing != null) CurrencyFormatter.paiseToEditableString(editing.totalPrincipalPaise)
            else ""
        )
    }
    var monthlyText by remember {
        mutableStateOf(
            if (editing != null) CurrencyFormatter.paiseToEditableString(editing.monthlyInstallmentPaise)
            else ""
        )
    }
    var totalMonthsText by remember { mutableStateOf((editing?.totalMonths ?: 6).toString()) }
    var paidMonthsText by remember { mutableStateOf((editing?.paidMonths ?: 0).toString()) }
    var startDateMillis by remember {
        mutableStateOf(editing?.startDateMillis ?: System.currentTimeMillis())
    }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Add Credit Card EMI" else "Edit EMI Plan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Select Card", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    creditCards.forEach { card ->
                        FilterChip(
                            selected = selectedCardId == card.id,
                            onClick = { selectedCardId = card.id },
                            label = { Text(card.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("EMI Title (e.g. iPhone 16, MacBook)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("emi_title_input")
                )
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = { Text("Total Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { monthlyText = it },
                    label = { Text("Monthly Installment (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("emi_monthly_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalMonthsText,
                        onValueChange = { totalMonthsText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Total Months") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidMonthsText,
                        onValueChange = { paidMonthsText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Already Paid") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Start Date: ${DateTimeUtils.formatDateFull(startDateMillis)}")
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val monthlyPaise = CurrencyFormatter.rupeesInputToPaise(monthlyText) ?: 0L
                    val principalPaise = CurrencyFormatter.rupeesInputToPaise(principalText)
                        ?: (monthlyPaise * (totalMonthsText.toIntOrNull() ?: 1))
                    val totalM = totalMonthsText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val paidM = paidMonthsText.toIntOrNull()?.coerceIn(0, totalM) ?: 0
                    if (title.isNotBlank() && monthlyPaise > 0L && selectedCardId > 0L) {
                        onSave(
                            editing?.id ?: 0L,
                            selectedCardId,
                            title.trim(),
                            principalPaise,
                            monthlyPaise,
                            totalM,
                            paidM,
                            startDateMillis,
                            notes.trim()
                        )
                    }
                },
                modifier = Modifier.testTag("emi_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(startDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        startDateMillis = DateTimeUtils.utcPickerMillisToLocalStartOfDay(it)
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
