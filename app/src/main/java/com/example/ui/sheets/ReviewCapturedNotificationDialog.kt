package com.example.ui.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.data.local.PendingCapturedNotificationEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.AccountSelectorField

enum class CapturedApprovalTarget(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    CLAIM("Claim")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewCapturedNotificationDialog(
    capture: PendingCapturedNotificationEntity,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onApproveTransaction: (
        captureId: Long,
        type: TransactionType,
        amountPaise: Long,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        timestampMillis: Long,
        notes: String,
        shortcutKeyword: String?
    ) -> Unit,
    onApproveReimbursement: (
        captureId: Long,
        purpose: String,
        dateMillis: Long,
        paidFromAccountId: Long,
        actualPaidPaise: Long,
        chargedToOfficePaise: Long,
        notes: String
    ) -> Unit,
    onDeleteCapture: (PendingCapturedNotificationEntity) -> Unit
) {
    var target by remember(capture.id) {
        mutableStateOf(
            if (capture.type == TransactionType.INCOME) CapturedApprovalTarget.INCOME
            else CapturedApprovalTarget.EXPENSE
        )
    }
    var amountText by remember(capture.id) {
        mutableStateOf(CurrencyFormatter.paiseToEditableString(capture.amountPaise))
    }
    var chargedText by remember(capture.id) {
        mutableStateOf(CurrencyFormatter.paiseToEditableString(capture.amountPaise))
    }
    var purpose by remember(capture.id) { mutableStateOf(capture.purpose) }
    var selectedCategory by remember(capture.id) { mutableStateOf(capture.category) }
    var paymentMode by remember(capture.id) { mutableStateOf(capture.paymentMode) }
    var selectedAccountId by remember(capture.id) {
        mutableStateOf(
            capture.suggestedAccountId
                ?: accounts.firstOrNull { acc ->
                    when (capture.paymentMode) {
                        PaymentMode.CASH -> acc.type == AccountType.CASH
                        PaymentMode.CARD -> acc.type == AccountType.CREDIT_CARD
                        else -> acc.type == AccountType.BANK
                    }
                }?.id
                ?: accounts.firstOrNull()?.id
        )
    }
    var selectedDateMillis by remember(capture.id) { mutableStateOf(capture.capturedAtMillis) }
    var notes by remember(capture.id) { mutableStateOf("Captured from ${capture.appLabel}") }
    var saveAsShortcut by remember(capture.id) { mutableStateOf(false) }
    var shortcutKeyword by remember(capture.id) { mutableStateOf(capture.purpose) }
    var showDatePicker by remember { mutableStateOf(false) }

    val relevantCategories = remember(categories, target) {
        val isExp = target != CapturedApprovalTarget.INCOME
        val filtered = categories.filter { it.isExpenseCategory == isExp }.map { it.name }
        if (filtered.isNotEmpty()) filtered else listOf("Other")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Review Captured Alert")
                Text(
                    text = "${capture.appLabel} • ${DateTimeUtils.formatDateTime(capture.capturedAtMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        if (capture.rawTitle.isNotBlank()) {
                            Text(
                                text = capture.rawTitle,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (capture.rawText.isNotBlank()) {
                            Text(
                                text = capture.rawText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CapturedApprovalTarget.entries.forEachIndexed { idx, option ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, CapturedApprovalTarget.entries.size),
                            selected = target == option,
                            onClick = {
                                target = option
                                val nextDefault = if (option == CapturedApprovalTarget.INCOME) {
                                    categories.firstOrNull { !it.isExpenseCategory }?.name ?: "Other"
                                } else {
                                    categories.firstOrNull { it.isExpenseCategory && it.name.equals(selectedCategory, ignoreCase = true) }?.name
                                        ?: categories.firstOrNull { it.isExpenseCategory }?.name
                                        ?: "Other"
                                }
                                selectedCategory = nextDefault
                            },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("capture_target_${option.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (target == CapturedApprovalTarget.CLAIM) "Actual Paid (₹)" else "Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("capture_amount_input")
                )

                if (target == CapturedApprovalTarget.CLAIM) {
                    OutlinedTextField(
                        value = chargedText,
                        onValueChange = { chargedText = it },
                        label = { Text("Charged to Office (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("capture_charged_input")
                    )
                }

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Merchant / Purpose") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("capture_purpose_input")
                )

                if (target != CapturedApprovalTarget.CLAIM) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            relevantCategories.forEach { catName ->
                                FilterChip(
                                    selected = selectedCategory.equals(catName, ignoreCase = true),
                                    onClick = { selectedCategory = catName },
                                    label = { Text(catName) }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Payment Mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PaymentMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = paymentMode == mode,
                                    onClick = { paymentMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }
                }

                AccountSelectorField(
                    label = if (target == CapturedApprovalTarget.INCOME) "Credited To Account" else "Paid From Account / Card",
                    accounts = accounts,
                    selectedAccountId = selectedAccountId,
                    isMasked = isMasked,
                    onSelect = { selectedAccountId = it.id },
                    testTag = "capture_account_selector"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Date: ${DateTimeUtils.formatDateFull(selectedDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showDatePicker = true }) {
                        Text("Change Date")
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (target != CapturedApprovalTarget.CLAIM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remember Merchant Rule",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Auto-apply category & account on future alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = saveAsShortcut,
                            onCheckedChange = { saveAsShortcut = it },
                            modifier = Modifier.testTag("capture_save_shortcut_switch")
                        )
                    }
                    if (saveAsShortcut) {
                        OutlinedTextField(
                            value = shortcutKeyword,
                            onValueChange = { shortcutKeyword = it },
                            label = { Text("Merchant Keyword (e.g. Swiggy)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("capture_shortcut_keyword_input")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountPaise = CurrencyFormatter.rupeesInputToPaise(amountText) ?: return@Button
                    val accountId = selectedAccountId ?: return@Button
                    if (amountPaise <= 0L) return@Button
                    when (target) {
                        CapturedApprovalTarget.EXPENSE -> {
                            onApproveTransaction(
                                capture.id,
                                TransactionType.EXPENSE,
                                amountPaise,
                                purpose.trim().ifBlank { selectedCategory },
                                selectedCategory,
                                paymentMode,
                                accountId,
                                selectedDateMillis,
                                notes,
                                if (saveAsShortcut) shortcutKeyword else null
                            )
                        }
                        CapturedApprovalTarget.INCOME -> {
                            onApproveTransaction(
                                capture.id,
                                TransactionType.INCOME,
                                amountPaise,
                                purpose.trim().ifBlank { selectedCategory },
                                selectedCategory,
                                paymentMode,
                                accountId,
                                selectedDateMillis,
                                notes,
                                if (saveAsShortcut) shortcutKeyword else null
                            )
                        }
                        CapturedApprovalTarget.CLAIM -> {
                            val chargedPaise = CurrencyFormatter.rupeesInputToPaise(chargedText) ?: amountPaise
                            onApproveReimbursement(
                                capture.id,
                                purpose.trim().ifBlank { "Captured Claim" },
                                selectedDateMillis,
                                accountId,
                                amountPaise,
                                chargedPaise,
                                notes
                            )
                        }
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("capture_dialog_approve_button")
            ) {
                Text("Approve & Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onDeleteCapture(capture)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("capture_dialog_dismiss_alert_button")
                ) {
                    Text("Ignore Alert")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(selectedDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            selectedDateMillis = DateTimeUtils.utcPickerMillisToLocalStartOfDay(picked)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
