package com.example.ui.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.InvestmentAssetType
import com.example.data.local.LedgerType
import com.example.data.local.PaymentMode
import com.example.data.local.ReimbursementEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.ReceiptAttachmentSection
import com.example.ui.components.WalletCard
import com.example.ui.screens.AddCustomCategoryDialog
import com.example.ui.theme.LocalWalletFlowColors

enum class ManualEntryKind(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Self-Transfer"),
    INVESTMENT("Investment"),
    REIMBURSEMENT("Claim"),
    RECEIVABLE("Receivable"),
    PAYABLE("Payable")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryBottomSheet(
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    isMasked: Boolean,
    initialTab: ManualEntryKind = ManualEntryKind.EXPENSE,
    initialAccountId: Long? = null,
    initialTransferTargetId: Long? = null,
    initialTransferAmountPaise: Long? = null,
    initialBilledDuePaise: Long? = null,
    initialTotalDuePaise: Long? = null,
    initialBatchDrafts: List<BatchExpenseDraft>? = null,
    existingParties: List<String> = emptyList(),
    existingTags: List<String> = emptyList(),
    hiddenTabs: Set<String> = emptySet(),
    editingTransaction: TransactionEntity? = null,
    editingReimbursement: ReimbursementEntity? = null,
    onDismiss: () -> Unit,
    onSaveTransaction: (
        id: Long,
        type: TransactionType,
        amountPaise: Long,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        toAccountId: Long?,
        timestampMillis: Long,
        notes: String,
        receiptPath: String?
    ) -> Unit,
    onSaveSplitExpense: (
        mySharePaise: Long,
        friendShares: List<Pair<String, Long>>,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        timestampMillis: Long,
        notes: String,
        receiptPath: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onDeleteTransaction: ((TransactionEntity) -> Unit)? = null,
    onDuplicateTransaction: ((TransactionEntity) -> Unit)? = null,
    onSaveReimbursement: (
        id: Long,
        purpose: String,
        dateMillis: Long,
        paidFromAccountId: Long,
        actualPaidPaise: Long,
        chargedToOfficePaise: Long,
        notes: String,
        receiptPath: String?
    ) -> Unit,
    onSaveLedger: (
        type: LedgerType,
        partyName: String,
        totalAmountPaise: Long,
        dueDateMillis: Long?,
        linkedAccountId: Long?,
        notes: String,
        adjustAccountNow: Boolean,
        createdAtMillis: Long
    ) -> Unit,
    onSaveInvestment: (
        dematName: String,
        assetName: String,
        assetType: InvestmentAssetType,
        investedAmountPaise: Long,
        currentValuePaise: Long,
        sourceAccountId: Long?,
        deductSourceAccountNow: Boolean,
        investedDateMillis: Long,
        notes: String
    ) -> Unit,
    onAddCustomCategory: (
        name: String,
        isExpense: Boolean,
        colorHex: Long,
        monthlyBudgetPaise: Long?
    ) -> Unit,
    onSaveBatchExpenses: (List<TransactionEntity>) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalWalletFlowColors.current

    val startType = when {
        editingTransaction != null -> when (editingTransaction.type) {
            TransactionType.EXPENSE -> ManualEntryKind.EXPENSE
            TransactionType.INCOME -> ManualEntryKind.INCOME
            TransactionType.TRANSFER -> ManualEntryKind.TRANSFER
        }
        editingReimbursement != null -> ManualEntryKind.REIMBURSEMENT
        else -> initialTab
    }

    var selectedType by remember { mutableStateOf(startType) }
    var amountText by remember {
        mutableStateOf(
            when {
                editingTransaction != null -> CurrencyFormatter.paiseToEditableString(editingTransaction.amountPaise)
                editingReimbursement != null -> CurrencyFormatter.paiseToEditableString(editingReimbursement.actualPaidPaise)
                initialTab == ManualEntryKind.TRANSFER && initialTransferAmountPaise != null && initialTransferAmountPaise > 0L ->
                    CurrencyFormatter.paiseToEditableString(initialTransferAmountPaise)
                else -> ""
            }
        )
    }
    var chargedText by remember {
        mutableStateOf(
            editingReimbursement?.let { CurrencyFormatter.paiseToEditableString(it.chargedToOfficePaise) } ?: ""
        )
    }
    var purposeText by remember {
        mutableStateOf(editingTransaction?.purpose ?: editingReimbursement?.purpose ?: "")
    }
    var partyNameText by remember { mutableStateOf("") }
    var notesText by remember {
        mutableStateOf(editingTransaction?.notes ?: editingReimbursement?.notes ?: "")
    }
    var selectedCategory by remember {
        mutableStateOf(
            editingTransaction?.category ?: if (startType == ManualEntryKind.INCOME) "Salary" else "Food"
        )
    }
    val initialAcc = remember(accounts, initialAccountId) {
        initialAccountId?.let { id -> accounts.firstOrNull { it.id == id } }
    }
    var selectedAccountId by remember {
        mutableStateOf(
            editingTransaction?.accountId
                ?: editingReimbursement?.paidFromAccountId
                ?: initialAcc?.id
                ?: accounts.firstOrNull { it.id != initialTransferTargetId }?.id
                ?: accounts.firstOrNull()?.id
        )
    }
    var paymentMode by remember {
        mutableStateOf(
            editingTransaction?.paymentMode ?: when (initialAcc?.type) {
                AccountType.CREDIT_CARD -> PaymentMode.CARD
                AccountType.CASH -> PaymentMode.CASH
                else -> PaymentMode.UPI
            }
        )
    }
    var toAccountId by remember {
        mutableStateOf(
            editingTransaction?.toAccountId
                ?: initialTransferTargetId
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id
        )
    }
    var selectedDateMillis by remember {
        mutableStateOf(
            editingTransaction?.timestampMillis
                ?: editingReimbursement?.dateMillis
                ?: System.currentTimeMillis()
        )
    }
    var dueDateMillis by remember { mutableStateOf<Long?>(null) }
    var adjustAccountNow by remember { mutableStateOf(false) }

    // Receipt photo attachment (Transactions & Reimbursements)
    var receiptPath by remember {
        mutableStateOf(editingTransaction?.receiptPath ?: editingReimbursement?.receiptPath)
    }

    // Group Bill Split -> Auto-Ledger state
    var splitBillEnabled by remember { mutableStateOf(false) }
    var splitParticipantsInput by remember { mutableStateOf("") }
    var includeSelfInSplit by remember { mutableStateOf(true) }

    // Investment-specific fields
    var dematName by remember { mutableStateOf("Zerodha") }
    var assetName by remember { mutableStateOf("") }
    var assetType by remember { mutableStateOf(InvestmentAssetType.STOCK) }
    var currentValText by remember { mutableStateOf("") }
    var deductInvestmentFromBank by remember { mutableStateOf(false) }

    var isMultiExpenseMode by remember { mutableStateOf(!initialBatchDrafts.isNullOrEmpty()) }
    var nextBatchKey by remember { mutableIntStateOf((initialBatchDrafts?.maxOfOrNull { it.key } ?: 2) + 1) }
    var batchDrafts by remember {
        mutableStateOf(
            if (!initialBatchDrafts.isNullOrEmpty()) {
                initialBatchDrafts
            } else {
                listOf(
                    BatchExpenseDraft(
                        key = 1,
                        accountId = accounts.firstOrNull()?.id,
                        paymentMode = if (accounts.firstOrNull()?.type == AccountType.CASH) PaymentMode.CASH else PaymentMode.UPI
                    ),
                    BatchExpenseDraft(
                        key = 2,
                        accountId = (accounts.getOrNull(1) ?: accounts.firstOrNull())?.id,
                        paymentMode = if ((accounts.getOrNull(1) ?: accounts.firstOrNull())?.type == AccountType.CASH) {
                            PaymentMode.CASH
                        } else {
                            PaymentMode.UPI
                        }
                    )
                )
            }
        )
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var pickingDueDate by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val isEditing = editingTransaction != null || editingReimbursement != null
    val isBatchModeActive = !isEditing && selectedType == ManualEntryKind.EXPENSE && isMultiExpenseMode

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when {
                    editingTransaction != null -> "Edit ${editingTransaction.type.name.lowercase().replaceFirstChar { it.uppercase() }}"
                    editingReimbursement != null -> "Edit Internship Claim"
                    else -> "New Entry"
                },
                style = MaterialTheme.typography.headlineSmall
            )

            if (!isEditing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val visibleEntryKinds = remember(hiddenTabs, startType) {
                        ManualEntryKind.entries.filter { kind ->
                            if (kind == startType) return@filter true
                            when (kind) {
                                ManualEntryKind.INVESTMENT -> "INVESTMENTS" !in hiddenTabs
                                ManualEntryKind.REIMBURSEMENT -> "REIMBURSEMENTS" !in hiddenTabs
                                ManualEntryKind.RECEIVABLE, ManualEntryKind.PAYABLE -> "LEDGER" !in hiddenTabs
                                else -> true
                            }
                        }
                    }
                    visibleEntryKinds.forEach { entryType ->
                        FilterChip(
                            selected = selectedType == entryType,
                            onClick = {
                                selectedType = entryType
                                errorText = null
                                if (entryType == ManualEntryKind.INCOME) {
                                    selectedCategory = categories.firstOrNull { !it.isExpenseCategory && it.name != "Transfer" }?.name ?: "Salary"
                                }
                                if (entryType == ManualEntryKind.EXPENSE && selectedCategory in listOf("Salary", "Stipend", "Transfer")) {
                                    selectedCategory = categories.firstOrNull { it.isExpenseCategory }?.name ?: "Food"
                                }
                            },
                            label = { Text(entryType.label) },
                            modifier = Modifier.testTag("entry_type_${entryType.name.lowercase()}")
                        )
                    }
                }

                if (selectedType == ManualEntryKind.EXPENSE) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            selected = !isMultiExpenseMode,
                            onClick = { isMultiExpenseMode = false; errorText = null },
                            label = { Text("Single Expense") },
                            modifier = Modifier.testTag("expense_mode_single")
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            selected = isMultiExpenseMode,
                            onClick = { isMultiExpenseMode = true; errorText = null },
                            label = { Text("Multi (Same Date)") },
                            modifier = Modifier.testTag("expense_mode_multi")
                        )
                    }
                }
            }

            if (isBatchModeActive) {
                val expenseCategories = remember(categories) { categories.filter { it.isExpenseCategory } }
                BatchExpenseSection(
                    drafts = batchDrafts,
                    accounts = accounts,
                    expenseCategories = expenseCategories,
                    isMasked = isMasked,
                    selectedDateMillis = selectedDateMillis,
                    onPickDate = {
                        pickingDueDate = false
                        showDatePicker = true
                    },
                    onUpdateDraft = { key, updated ->
                        errorText = null
                        batchDrafts = batchDrafts.map { if (it.key == key) updated else it }
                    },
                    onRemoveDraft = { key ->
                        errorText = null
                        batchDrafts = batchDrafts.filterNot { it.key == key }
                    },
                    onAddDraft = {
                        val defaultAcc = accounts.firstOrNull()
                        val assignedKey = nextBatchKey++
                        batchDrafts = batchDrafts + BatchExpenseDraft(
                            key = assignedKey,
                            accountId = defaultAcc?.id,
                            paymentMode = if (defaultAcc?.type == AccountType.CASH) PaymentMode.CASH else PaymentMode.UPI
                        )
                    },
                    onAddCategoryClick = { showAddCategoryDialog = true }
                )
            } else {

            if (selectedType == ManualEntryKind.INVESTMENT) {
                OutlinedTextField(
                    value = dematName,
                    onValueChange = { dematName = it; errorText = null },
                    label = { Text("Demat Account / Broker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_demat_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Zerodha", "Groww", "Upstox", "Angel One", "HDFC Sec").forEach { broker ->
                        SuggestionChip(
                            onClick = { dematName = broker },
                            label = { Text(broker, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = assetName,
                    onValueChange = { assetName = it; errorText = null },
                    label = { Text("Stock / Fund / Asset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_asset_input")
                )
                Text("Asset Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InvestmentAssetType.entries.forEach { typeOption ->
                        FilterChip(
                            selected = assetType == typeOption,
                            onClick = { assetType = typeOption },
                            label = { Text(typeOption.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorText = null },
                label = {
                    Text(
                        when (selectedType) {
                            ManualEntryKind.REIMBURSEMENT -> "Actual Paid (₹)"
                            ManualEntryKind.INVESTMENT -> "Invested Amount (₹)"
                            else -> "Amount (₹)"
                        }
                    )
                },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("entry_amount_input")
            )

            if (selectedType == ManualEntryKind.TRANSFER &&
                ((initialBilledDuePaise ?: 0L) > 0L || (initialTotalDuePaise ?: 0L) > 0L)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val billed = initialBilledDuePaise ?: 0L
                    val total = initialTotalDuePaise ?: 0L
                    if (billed > 0L) {
                        val billedEditable = CurrencyFormatter.paiseToEditableString(billed)
                        FilterChip(
                            selected = amountText == billedEditable,
                            onClick = { amountText = billedEditable; errorText = null },
                            label = {
                                Text("Billed Due: ${CurrencyFormatter.formatInr(billed, masked = isMasked)}")
                            },
                            modifier = Modifier.testTag("pay_bill_chip_billed")
                        )
                    }
                    if (total > 0L && total != billed) {
                        val totalEditable = CurrencyFormatter.paiseToEditableString(total)
                        FilterChip(
                            selected = amountText == totalEditable,
                            onClick = { amountText = totalEditable; errorText = null },
                            label = {
                                Text("Full Outstanding: ${CurrencyFormatter.formatInr(total, masked = isMasked)}")
                            },
                            modifier = Modifier.testTag("pay_bill_chip_full")
                        )
                    }
                }
            }

            if (selectedType == ManualEntryKind.INVESTMENT) {
                OutlinedTextField(
                    value = currentValText,
                    onValueChange = { currentValText = it; errorText = null },
                    label = { Text("Current Market Value (optional ₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_current_val_input")
                )
                val invested = CurrencyFormatter.rupeesInputToPaise(amountText) ?: 0L
                val current = CurrencyFormatter.rupeesInputToPaise(currentValText) ?: invested
                val unrealProfit = current - invested
                if (invested > 0L) {
                    Text(
                        text = "Unrealized P&L Preview: ${CurrencyFormatter.formatInr(unrealProfit, showPlus = true)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (unrealProfit >= 0L) semantic.profit else semantic.expense
                    )
                }
            }

            if (selectedType == ManualEntryKind.REIMBURSEMENT) {
                OutlinedTextField(
                    value = chargedText,
                    onValueChange = { chargedText = it; errorText = null },
                    label = { Text("Amount Charged to Office (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_charged_input")
                )
                val actual = CurrencyFormatter.rupeesInputToPaise(amountText) ?: 0L
                val charged = CurrencyFormatter.rupeesInputToPaise(chargedText) ?: actual
                val profit = charged - actual
                Text(
                    text = "Extra Profit Preview: ${CurrencyFormatter.formatInr(profit, showPlus = true)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (profit >= 0) semantic.profit else semantic.expense
                )
            }

            if (selectedType == ManualEntryKind.RECEIVABLE || selectedType == ManualEntryKind.PAYABLE) {
                OutlinedTextField(
                    value = partyNameText,
                    onValueChange = { partyNameText = it; errorText = null },
                    label = { Text("Party / Person Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_party_input")
                )
                if (existingParties.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingParties.forEach { party ->
                            SuggestionChip(
                                onClick = { partyNameText = party; errorText = null },
                                label = { Text(party, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            if (selectedType != ManualEntryKind.INVESTMENT) {
                OutlinedTextField(
                    value = purposeText,
                    onValueChange = { purposeText = it },
                    label = {
                        Text(
                            when (selectedType) {
                                ManualEntryKind.TRANSFER -> "Transfer Note (optional)"
                                ManualEntryKind.RECEIVABLE, ManualEntryKind.PAYABLE -> "Notes / Reason"
                                else -> "Purpose / Description"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_purpose_input")
                )
            }

            val creditCards = remember(accounts) { accounts.filter { it.isCreditCard } }
            val currentSelectedAccount = accounts.firstOrNull { it.id == selectedAccountId }

            if (accounts.isNotEmpty()) {
                AccountSelectorField(
                    label = when (selectedType) {
                        ManualEntryKind.INCOME -> "Deposit Into Account"
                        ManualEntryKind.TRANSFER -> "From Account"
                        ManualEntryKind.INVESTMENT -> "Funding Bank Account"
                        ManualEntryKind.REIMBURSEMENT -> "Paid From Account / Card"
                        ManualEntryKind.RECEIVABLE, ManualEntryKind.PAYABLE -> "Linked Account"
                        else -> "Pay From Account / Card"
                    },
                    accounts = accounts,
                    selectedAccountId = selectedAccountId,
                    isMasked = isMasked,
                    onSelect = { acc ->
                        selectedAccountId = acc.id
                        if (toAccountId == acc.id) {
                            toAccountId = accounts.firstOrNull { it.id != acc.id }?.id
                        }
                        when (acc.type) {
                            AccountType.CASH -> paymentMode = PaymentMode.CASH
                            AccountType.CREDIT_CARD -> paymentMode = PaymentMode.CARD
                            AccountType.BANK -> if (paymentMode == PaymentMode.CASH) paymentMode = PaymentMode.UPI
                        }
                    }
                )
                if ((selectedType == ManualEntryKind.EXPENSE || selectedType == ManualEntryKind.REIMBURSEMENT) &&
                    creditCards.isNotEmpty()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        creditCards.forEach { card ->
                            FilterChip(
                                selected = selectedAccountId == card.id,
                                onClick = {
                                    selectedAccountId = card.id
                                    paymentMode = PaymentMode.CARD
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(card.name) },
                                modifier = Modifier.testTag("quick_card_chip_${card.id}")
                            )
                        }
                    }
                }
                if ((selectedType == ManualEntryKind.EXPENSE || selectedType == ManualEntryKind.REIMBURSEMENT) &&
                    currentSelectedAccount?.type == AccountType.CREDIT_CARD
                ) {
                    Text(
                        text = "Incurred on ${currentSelectedAccount.name}: adds to Card Due & deducts from True Net Worth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense
                    )
                }
            }

            if (selectedType == ManualEntryKind.INVESTMENT && accounts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Deduct from bank balance now?", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Subtracts invested amount from selected account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = deductInvestmentFromBank, onCheckedChange = { deductInvestmentFromBank = it })
                }
            }

            if (selectedType == ManualEntryKind.TRANSFER) {
                AccountSelectorField(
                    label = "To Account",
                    accounts = accounts.filter { it.id != selectedAccountId },
                    selectedAccountId = toAccountId,
                    isMasked = isMasked,
                    onSelect = { acc -> toAccountId = acc.id },
                    testTag = "to_account_selector"
                )
            }

            if (selectedType == ManualEntryKind.EXPENSE || selectedType == ManualEntryKind.INCOME) {
                Text("Payment Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = {
                                paymentMode = mode
                                if (mode == PaymentMode.CARD && selectedType == ManualEntryKind.EXPENSE) {
                                    val firstCard = creditCards.firstOrNull()
                                    if (firstCard != null && currentSelectedAccount?.isCreditCard != true) {
                                        selectedAccountId = firstCard.id
                                    }
                                }
                            },
                            label = { Text(mode.label) }
                        )
                    }
                }

                val filteredCategories = remember(categories, selectedType) {
                    categories.filter {
                        if (selectedType == ManualEntryKind.EXPENSE) {
                            it.isExpenseCategory
                        } else {
                            (!it.isExpenseCategory && it.name != "Transfer") || it.name == "Other"
                        }
                    }
                }
                Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    filteredCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.name,
                            onClick = { selectedCategory = cat.name },
                            label = { Text(cat.name) }
                        )
                    }
                    AssistChip(
                        onClick = { showAddCategoryDialog = true },
                        label = { Text("+ New") },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("entry_add_category_chip")
                    )
                }
            }

            if (selectedType == ManualEntryKind.RECEIVABLE || selectedType == ManualEntryKind.PAYABLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedType == ManualEntryKind.RECEIVABLE) {
                                "Deduct from account now?"
                            } else {
                                "Credit into account now?"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Updates linked account immediately",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = adjustAccountNow, onCheckedChange = { adjustAccountNow = it })
                }
            }

            OutlinedButton(
                onClick = {
                    pickingDueDate = false
                    showDatePicker = true
                },
                modifier = Modifier.fillMaxWidth().testTag("entry_date_button")
            ) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Date: ${DateTimeUtils.formatDateFull(selectedDateMillis)}")
            }

            if (selectedType == ManualEntryKind.RECEIVABLE || selectedType == ManualEntryKind.PAYABLE) {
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
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            dueDateMillis?.let { "Due: ${DateTimeUtils.formatDateFull(it)}" }
                                ?: "Set Due Date (Optional)"
                        )
                    }
                    if (dueDateMillis != null) {
                        TextButton(onClick = { dueDateMillis = null }) {
                            Text("Clear")
                        }
                    }
                }
            }

            if (!isEditing && selectedType == ManualEntryKind.EXPENSE) {
                WalletCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Split Bill → Auto-Ledger", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Log only your share as Expense & create Receivables for friends",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = splitBillEnabled,
                            onCheckedChange = { splitBillEnabled = it },
                            modifier = Modifier.testTag("split_bill_switch")
                        )
                    }
                    if (splitBillEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = splitParticipantsInput,
                            onValueChange = { splitParticipantsInput = it; errorText = null },
                            label = { Text("Friends (comma-separated, e.g. Rahul, Priya)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("split_friends_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Include my own share in split?", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = includeSelfInSplit, onCheckedChange = { includeSelfInSplit = it })
                        }
                        val friends = splitParticipantsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        val totalPaid = CurrencyFormatter.rupeesInputToPaise(amountText) ?: 0L
                        val ways = friends.size + (if (includeSelfInSplit) 1 else 0)
                        if (totalPaid > 0L && friends.isNotEmpty() && ways > 0) {
                            val perPerson = totalPaid / ways
                            val myShare = if (includeSelfInSplit) totalPaid - perPerson * friends.size else 0L
                            Text(
                                text = "Your Expense: ${CurrencyFormatter.formatInr(myShare, masked = isMasked)} • ${friends.size} Receivables × ${CurrencyFormatter.formatInr(perPerson, masked = isMasked)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (selectedType == ManualEntryKind.EXPENSE || selectedType == ManualEntryKind.REIMBURSEMENT) {
                ReceiptAttachmentSection(
                    receiptPath = receiptPath,
                    onReceiptChanged = { receiptPath = it }
                )
            }

            if (selectedType != ManualEntryKind.RECEIVABLE && selectedType != ManualEntryKind.PAYABLE) {
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes or #tags (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("entry_notes_input")
                )
                val tagSuggestions = remember(existingTags) {
                    (existingTags + listOf("Trip", "Office", "Medical", "Festival"))
                        .distinctBy { it.lowercase() }
                        .take(8)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tagSuggestions.forEach { tag ->
                        val token = "#$tag"
                        val alreadyPresent = notesText.contains(token, ignoreCase = true)
                        SuggestionChip(
                            onClick = {
                                if (!alreadyPresent) {
                                    notesText = if (notesText.isBlank()) token else "${notesText.trim()} $token"
                                }
                            },
                            label = { Text(token, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            }

            errorText?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            if (editingTransaction != null && onDuplicateTransaction != null) {
                OutlinedButton(
                    onClick = {
                        onDuplicateTransaction(editingTransaction)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("duplicate_transaction_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Duplicate to Today")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingTransaction != null && onDeleteTransaction != null) {
                    OutlinedButton(
                        onClick = {
                            onDeleteTransaction(editingTransaction)
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(0.45f)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
                Button(
                    onClick = {
                        if (isBatchModeActive) {
                            if (accounts.isEmpty()) {
                                errorText = "Create at least one account first."
                                return@Button
                            }
                            val validTransactions = mutableListOf<TransactionEntity>()
                            for ((idx, draft) in batchDrafts.withIndex()) {
                                val hasAnyInput = draft.amountText.isNotBlank() || draft.purposeText.isNotBlank()
                                if (!hasAnyInput) continue
                                val paise = CurrencyFormatter.rupeesInputToPaise(draft.amountText)
                                if (paise == null || paise <= 0L) {
                                    errorText = "Expense #${idx + 1}: enter a valid positive ₹ amount."
                                    return@Button
                                }
                                val accId = draft.accountId ?: accounts.first().id
                                validTransactions.add(
                                    TransactionEntity(
                                        type = TransactionType.EXPENSE,
                                        amountPaise = paise,
                                        purpose = draft.purposeText.trim().ifBlank { draft.category },
                                        category = draft.category,
                                        paymentMode = draft.paymentMode,
                                        accountId = accId,
                                        timestampMillis = selectedDateMillis
                                    )
                                )
                            }
                            if (validTransactions.isEmpty()) {
                                errorText = "Enter at least one expense amount."
                                return@Button
                            }
                            onSaveBatchExpenses(validTransactions)
                            onDismiss()
                            return@Button
                        }
                        val amountPaise = CurrencyFormatter.rupeesInputToPaise(amountText)
                        val accId = selectedAccountId ?: accounts.firstOrNull()?.id
                        if (amountPaise == null || amountPaise <= 0L) {
                            errorText = "Please enter a valid positive ₹ amount."
                            return@Button
                        }
                        if (selectedType != ManualEntryKind.INVESTMENT && accId == null) {
                            errorText = "Create at least one account first."
                            return@Button
                        }
                        when (selectedType) {
                            ManualEntryKind.EXPENSE -> {
                                val friends = splitParticipantsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                if (!isEditing && splitBillEnabled) {
                                    if (friends.isEmpty()) {
                                        errorText = "Enter at least one friend's name to split the bill."
                                        return@Button
                                    }
                                    val ways = friends.size + (if (includeSelfInSplit) 1 else 0)
                                    val perFriend = amountPaise / ways
                                    if (perFriend <= 0L) {
                                        errorText = "Amount is too small to split."
                                        return@Button
                                    }
                                    val friendShares = friends.map { it to perFriend }
                                    val myShare = if (includeSelfInSplit) {
                                        amountPaise - (perFriend * friends.size)
                                    } else {
                                        0L
                                    }
                                    onSaveSplitExpense(
                                        myShare,
                                        friendShares,
                                        purposeText.ifBlank { selectedCategory },
                                        selectedCategory,
                                        paymentMode,
                                        accId!!,
                                        selectedDateMillis,
                                        notesText,
                                        receiptPath
                                    )
                                } else {
                                    onSaveTransaction(
                                        editingTransaction?.id ?: 0L,
                                        TransactionType.EXPENSE,
                                        amountPaise,
                                        purposeText.ifBlank { selectedCategory },
                                        selectedCategory,
                                        paymentMode,
                                        accId!!,
                                        null,
                                        selectedDateMillis,
                                        notesText,
                                        receiptPath
                                    )
                                }
                            }
                            ManualEntryKind.INCOME -> onSaveTransaction(
                                editingTransaction?.id ?: 0L,
                                TransactionType.INCOME,
                                amountPaise,
                                purposeText.ifBlank { selectedCategory },
                                selectedCategory,
                                paymentMode,
                                accId!!,
                                null,
                                selectedDateMillis,
                                notesText,
                                receiptPath
                            )
                            ManualEntryKind.TRANSFER -> {
                                val target = toAccountId ?: accounts.firstOrNull { it.id != accId }?.id
                                if (target == null || target == accId) {
                                    errorText = "Select a different destination account."
                                    return@Button
                                }
                                onSaveTransaction(
                                    editingTransaction?.id ?: 0L,
                                    TransactionType.TRANSFER,
                                    amountPaise,
                                    purposeText.ifBlank { "Self-Transfer" },
                                    "Transfer",
                                    paymentMode,
                                    accId!!,
                                    target,
                                    selectedDateMillis,
                                    notesText,
                                    null
                                )
                            }
                            ManualEntryKind.INVESTMENT -> {
                                if (dematName.isBlank() || assetName.isBlank()) {
                                    errorText = "Please enter Demat and Asset names."
                                    return@Button
                                }
                                val currentPaise = CurrencyFormatter.rupeesInputToPaise(currentValText) ?: amountPaise
                                onSaveInvestment(
                                    dematName,
                                    assetName,
                                    assetType,
                                    amountPaise,
                                    currentPaise,
                                    accId,
                                    deductInvestmentFromBank,
                                    selectedDateMillis,
                                    notesText
                                )
                            }
                            ManualEntryKind.REIMBURSEMENT -> {
                                val charged = CurrencyFormatter.rupeesInputToPaise(chargedText) ?: amountPaise
                                onSaveReimbursement(
                                    editingReimbursement?.id ?: 0L,
                                    purposeText.ifBlank { "Internship Claim" },
                                    selectedDateMillis,
                                    accId!!,
                                    amountPaise,
                                    charged,
                                    notesText,
                                    receiptPath
                                )
                            }
                            ManualEntryKind.RECEIVABLE -> {
                                if (partyNameText.isBlank()) {
                                    errorText = "Please enter the party name."
                                    return@Button
                                }
                                onSaveLedger(
                                    LedgerType.RECEIVABLE,
                                    partyNameText,
                                    amountPaise,
                                    dueDateMillis,
                                    accId,
                                    purposeText,
                                    adjustAccountNow,
                                    selectedDateMillis
                                )
                            }
                            ManualEntryKind.PAYABLE -> {
                                if (partyNameText.isBlank()) {
                                    errorText = "Please enter the party name."
                                    return@Button
                                }
                                onSaveLedger(
                                    LedgerType.PAYABLE,
                                    partyNameText,
                                    amountPaise,
                                    dueDateMillis,
                                    accId,
                                    purposeText,
                                    adjustAccountNow,
                                    selectedDateMillis
                                )
                            }
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("entry_save_button")
                ) {
                    Text(
                        when {
                            isEditing -> "Update"
                            isBatchModeActive -> {
                                val count = batchDrafts.count { (CurrencyFormatter.rupeesInputToPaise(it.amountText) ?: 0L) > 0L }
                                if (count > 0) "Save All ($count)" else "Save All Expenses"
                            }
                            else -> "Save Entry"
                        }
                    )
                }
            }
        }
    }

    if (showAddCategoryDialog) {
        AddCustomCategoryDialog(
            initialIsExpense = selectedType == ManualEntryKind.EXPENSE,
            onDismiss = { showAddCategoryDialog = false },
            onSave = { name, isExpense, colorHex, budget ->
                onAddCustomCategory(name, isExpense, colorHex, budget)
                if ((selectedType == ManualEntryKind.EXPENSE && isExpense) ||
                    (selectedType == ManualEntryKind.INCOME && !isExpense)
                ) {
                    selectedCategory = name.trim()
                }
                showAddCategoryDialog = false
            }
        )
    }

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
