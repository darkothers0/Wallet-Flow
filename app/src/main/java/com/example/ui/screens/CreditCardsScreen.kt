package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CardEmiEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.example.domain.CardBillingSummary
import com.example.domain.CardDueUrgency
import com.example.domain.CreditCardBillingCalculator
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.sheets.AccountPassbookSheet
import com.example.ui.sheets.CardEmiEditorDialog
import com.example.ui.sheets.CardEmiEmptyState
import com.example.ui.sheets.CardEmiItemCard
import com.example.ui.sheets.CardEmisHeaderRow
import com.example.ui.sheets.CreditCardStatementHistorySheet
import com.example.ui.sheets.CsvImportSheet
import com.example.ui.sheets.MarkEmiPaidDialog
import com.example.ui.sheets.ReconcileAccountDialog
import com.example.ui.theme.LocalWalletFlowColors
import kotlin.math.abs

@Composable
fun CreditCardsScreen(
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    reimbursements: List<ReimbursementEntity>,
    reimbursementPayouts: List<ReimbursementPayoutEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    ledgerSettlements: List<LedgerSettlementEntity>,
    investments: List<InvestmentEntity>,
    categories: List<CategoryEntity>,
    shortcuts: List<VoiceShortcutEntity>,
    cardEmis: List<CardEmiEntity> = emptyList(),
    utilizationAlertPercent: Int = 30,
    precomputedBillingByCardId: Map<Long, CardBillingSummary>? = null,
    isMasked: Boolean,
    onSaveAccount: (
        id: Long,
        name: String,
        type: AccountType,
        openingBalancePaise: Long,
        openingBalanceDateMillis: Long?,
        creditLimitPaise: Long,
        billingCycleDay: Int,
        dueDayOfMonth: Int
    ) -> Unit,
    onReconcileAccount: (AccountEntity, Long) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onOpenAddCardExpense: (cardId: Long) -> Unit,
    onOpenPayCardBill: (cardId: Long, prefillPaise: Long, billedDuePaise: Long, totalDuePaise: Long) -> Unit,
    onSaveCardEmi: (
        id: Long,
        cardAccountId: Long,
        title: String,
        totalPrincipalPaise: Long,
        monthlyInstallmentPaise: Long,
        totalMonths: Int,
        paidMonths: Int,
        startDateMillis: Long,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onRecordEmiInstallment: (CardEmiEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteCardEmi: (CardEmiEntity) -> Unit = {},
    onEditTransaction: (TransactionEntity) -> Unit,
    onImportCsvTransactions: (List<TransactionEntity>) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val creditCards = remember(accounts) { accounts.filter { it.type == AccountType.CREDIT_CARD } }
    val bankAndCash = remember(accounts) { accounts.filter { it.type != AccountType.CREDIT_CARD } }
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    val billingByCardId = remember(
        precomputedBillingByCardId,
        creditCards,
        accountsById,
        transactions,
        reimbursements,
        reimbursementPayouts,
        ledgerEntries,
        ledgerSettlements,
        investments
    ) {
        precomputedBillingByCardId ?: creditCards.associate { card ->
            card.id to CreditCardBillingCalculator.calculate(
                card = card,
                accountsById = accountsById,
                transactions = transactions,
                reimbursements = reimbursements,
                reimbursementPayouts = reimbursementPayouts,
                ledgerEntries = ledgerEntries,
                ledgerSettlements = ledgerSettlements,
                investments = investments
            )
        }
    }

    val totalOutstandingDue = remember(creditCards) { creditCards.sumOf { it.creditCardOutstandingPaise } }
    val totalBilledDue = remember(billingByCardId) { billingByCardId.values.sumOf { it.statementDueRemainingPaise } }
    val totalUnbilledSpend = remember(billingByCardId) { billingByCardId.values.sumOf { it.unbilledSpendPaise } }
    val totalLimit = remember(creditCards) { creditCards.sumOf { it.creditLimitPaise } }
    val totalAvailable = remember(creditCards) { creditCards.sumOf { it.availableCreditPaise } }

    var selectedCardFilterId by remember { mutableStateOf<Long?>(null) }
    var editingCard by remember { mutableStateOf<AccountEntity?>(null) }
    var showCardDialog by remember { mutableStateOf(false) }
    var pendingDeleteCard by remember { mutableStateOf<AccountEntity?>(null) }
    var passbookAccountId by remember { mutableStateOf<Long?>(null) }
    var statementHistoryCard by remember { mutableStateOf<AccountEntity?>(null) }
    var reconcileCard by remember { mutableStateOf<AccountEntity?>(null) }
    var showCsvImportSheet by remember { mutableStateOf(false) }
    var csvImportAccountId by remember { mutableStateOf<Long?>(null) }
    var showEmiDialog by remember { mutableStateOf(false) }
    var editingEmi by remember { mutableStateOf<CardEmiEntity?>(null) }
    var markPaidEmi by remember { mutableStateOf<CardEmiEntity?>(null) }

    val cardIds = remember(creditCards, selectedCardFilterId) {
        if (selectedCardFilterId != null) setOf(selectedCardFilterId!!)
        else creditCards.map { it.id }.toSet()
    }

    val cardTransactions = remember(transactions, cardIds) {
        transactions.filter { tx ->
            tx.accountId in cardIds || (tx.type == TransactionType.TRANSFER && tx.toAccountId in cardIds)
        }
    }
    val totalSpentFiltered = remember(cardTransactions) {
        cardTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Net Worth Impact & Limit Metrics
        item(key = "cc_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    title = "Total Credit Card Due",
                    amountPaise = totalOutstandingDue,
                    isMasked = isMasked,
                    icon = Icons.Rounded.CreditCard,
                    accentColor = if (totalOutstandingDue > 0L) semantic.expense else semantic.income,
                    subtitle = if (totalOutstandingDue > 0L) {
                        "Billed ${CurrencyFormatter.formatInr(totalBilledDue, masked = isMasked)} • Unbilled ${CurrencyFormatter.formatInr(totalUnbilledSpend, masked = isMasked)} • Deducted from Net Worth"
                    } else {
                        "${creditCards.size} active cards • Zero due"
                    },
                    modifier = Modifier.fillMaxWidth().testTag("metric_total_card_due")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Available Limit",
                        amountPaise = totalAvailable,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = semantic.income,
                        subtitle = if (totalLimit > 0L) "of ${CurrencyFormatter.formatCompactInr(totalLimit, masked = isMasked)}" else null,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "Card Expenses",
                        amountPaise = totalSpentFiltered,
                        isMasked = isMasked,
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        accentColor = MaterialTheme.colorScheme.primary,
                        subtitle = if (selectedCardFilterId == null) "All cards" else accountsById[selectedCardFilterId]?.name,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Quick Actions
        item(key = "cc_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        editingCard = null
                        showCardDialog = true
                    },
                    modifier = Modifier.weight(1f).testTag("add_credit_card_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Card")
                }
                OutlinedButton(
                    onClick = {
                        val targetId = selectedCardFilterId ?: creditCards.firstOrNull()?.id
                        if (targetId != null) onOpenAddCardExpense(targetId)
                    },
                    enabled = creditCards.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("add_card_expense_button")
                ) {
                    Icon(Icons.Rounded.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Card Expense")
                }
            }
        }

        // 3. Credit Cards List
        item(key = "cc_list_header") {
            Column {
                Text("Your Credit Cards", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Card expenses add to your due & immediately deduct from Net Worth",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (creditCards.isEmpty()) {
            item(key = "cc_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.CreditCard,
                    title = "No credit cards added yet",
                    subtitle = "Add your HDFC, ICICI, SBI, or Axis credit cards to track expenses, dues, limits, and net worth impact."
                )
            }
        } else {
            items(creditCards, key = { "card_${it.id}" }, contentType = { "credit_card" }) { card ->
                val outstanding = card.creditCardOutstandingPaise
                val billing = billingByCardId[card.id]
                val dueBadgeColor = when (billing?.urgency) {
                    CardDueUrgency.OVERDUE, CardDueUrgency.DUE_SOON -> semantic.expense
                    CardDueUrgency.WARNING -> semantic.warning
                    CardDueUrgency.CLEARED -> semantic.income
                    else -> MaterialTheme.colorScheme.primary
                }
                val dueLabel = billing?.statusBadgeText ?: run {
                    val nextDueMillis = DateTimeUtils.nextDueDateFromDayOfMonth(card.dueDayOfMonth)
                    val daysLeft = DateTimeUtils.daysUntil(nextDueMillis)
                    when (daysLeft) {
                        0 -> "Due today"
                        1 -> "Due tomorrow"
                        else -> "Due in ${daysLeft}d (${DateTimeUtils.formatDateShort(nextDueMillis)})"
                    }
                }

                WalletCard(
                    onClick = { passbookAccountId = card.id },
                    modifier = Modifier.animateItem().fillMaxWidth().testTag("credit_card_tab_item_${card.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (billing?.urgency == CardDueUrgency.CLEARED) {
                                            semantic.income.copy(alpha = 0.14f)
                                        } else {
                                            semantic.expense.copy(alpha = 0.14f)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CreditCard,
                                    contentDescription = card.name,
                                    tint = if (billing?.urgency == CardDueUrgency.CLEARED) semantic.income else semantic.expense
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = card.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StatusPill(text = dueLabel, color = dueBadgeColor)
                                if (utilizationAlertPercent > 0 && card.creditLimitPaise > 0L) {
                                    val utilPct = ((outstanding.toDouble() / card.creditLimitPaise.toDouble()) * 100.0).toInt()
                                    if (utilPct >= utilizationAlertPercent) {
                                        StatusPill(
                                            text = "High Util $utilPct%",
                                            color = if (utilPct >= 70) semantic.expense else semantic.warning
                                        )
                                    }
                                }
                                Text(
                                    text = "Bill day ${card.billingCycleDay} • Due day ${card.dueDayOfMonth} • Tap for statement",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { reconcileCard = card }) {
                                Icon(Icons.Rounded.Balance, contentDescription = "Reconcile card due")
                            }
                            IconButton(onClick = {
                                editingCard = card
                                showCardDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit card")
                            }
                            IconButton(onClick = { pendingDeleteCard = card }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete card",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Total Outstanding", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = CurrencyFormatter.formatInr(outstanding, masked = isMasked),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (outstanding > 0L) semantic.expense else semantic.income
                            )
                        }
                        if (card.creditLimitPaise > 0L) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Available / Limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${CurrencyFormatter.formatCompactInr(card.availableCreditPaise, masked = isMasked)} / ${CurrencyFormatter.formatCompactInr(card.creditLimitPaise, masked = isMasked)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (billing != null && (outstanding > 0L || billing.wasStatementCleared)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Billed (${DateTimeUtils.formatDateShort(billing.lastStatementDueDateMillis)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (billing.statementDueRemainingPaise == 0L) {
                                        if (billing.wasStatementCleared) "Paid" else CurrencyFormatter.formatInr(0L, masked = isMasked)
                                    } else {
                                        CurrencyFormatter.formatInr(billing.statementDueRemainingPaise, masked = isMasked)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (billing.statementDueRemainingPaise == 0L) semantic.income else semantic.expense
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Unbilled (${DateTimeUtils.formatDateShort(billing.nextCycleDueDateMillis)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(billing.unbilledSpendPaise, masked = isMasked),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (card.creditLimitPaise > 0L) {
                        val utilRatio = (outstanding.toFloat() / card.creditLimitPaise.toFloat()).coerceIn(0f, 1f)
                        val barTint = when {
                            utilRatio >= 0.7f -> semantic.expense
                            utilRatio >= 0.35f -> semantic.warning
                            else -> semantic.income
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val animatedUtilRatio by animateFloatAsState(
                            targetValue = utilRatio,
                            animationSpec = tween(durationMillis = 280),
                            label = "ccTabUtil_${card.id}"
                        )
                        LinearProgressIndicator(
                            progress = { animatedUtilRatio },
                            color = barTint,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenAddCardExpense(card.id) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("card_add_expense_${card.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Expense")
                        }
                        Button(
                            onClick = {
                                val billedDue = billing?.statementDueRemainingPaise ?: 0L
                                val prefill = if (billedDue > 0L) billedDue else outstanding
                                onOpenPayCardBill(card.id, prefill, billedDue, outstanding)
                            },
                            enabled = outstanding > 0L && bankAndCash.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("card_pay_bill_${card.id}")
                        ) {
                            Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pay Bill")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { statementHistoryCard = card },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth().testTag("card_statements_history_${card.id}")
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Statement History")
                    }
                }
            }
        }

        // 3b. Card EMIs Tracker Section
        if (creditCards.isNotEmpty()) {
            item(key = "cc_emi_header") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                CardEmisHeaderRow(
                    enabled = creditCards.isNotEmpty(),
                    onAddEmi = {
                        editingEmi = null
                        showEmiDialog = true
                    }
                )
            }
            if (cardEmis.isEmpty()) {
                item(key = "cc_emi_empty") {
                    CardEmiEmptyState()
                }
            } else {
                items(cardEmis, key = { "emi_${it.id}" }, contentType = { "card_emi" }) { emi ->
                    CardEmiItemCard(
                        emi = emi,
                        cardName = accountsById[emi.cardAccountId]?.name ?: "Card",
                        isMasked = isMasked,
                        onMarkPaid = { markPaidEmi = emi },
                        onEdit = {
                            editingEmi = emi
                            showEmiDialog = true
                        },
                        onDelete = { onDeleteCardEmi(emi) }
                    )
                }
            }
        }

        // 4. Card Activity & Expense Feed
        if (creditCards.isNotEmpty()) {
            item(key = "cc_tx_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Card Expenses & Bill Payments", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCardFilterId == null,
                            onClick = { selectedCardFilterId = null },
                            label = { Text("All Cards") }
                        )
                        creditCards.forEach { card ->
                            FilterChip(
                                selected = selectedCardFilterId == card.id,
                                onClick = { selectedCardFilterId = if (selectedCardFilterId == card.id) null else card.id },
                                label = { Text(card.name) }
                            )
                        }
                    }
                }
            }

            if (cardTransactions.isEmpty()) {
                item(key = "cc_tx_empty") {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "No card transactions yet",
                        subtitle = "Tap \"Expense\" on any card above to log a credit card spend."
                    )
                }
            } else {
                items(cardTransactions.take(40), key = { "cc_tx_${it.id}" }, contentType = { "card_tx" }) { tx ->
                    val isBillPayment = tx.type == TransactionType.TRANSFER && tx.toAccountId in cardIds
                    val cardName = if (isBillPayment) {
                        accountsById[tx.toAccountId]?.name ?: "Card"
                    } else {
                        accountsById[tx.accountId]?.name ?: "Card"
                    }
                    val sourceBank = if (isBillPayment) accountsById[tx.accountId]?.name else null
                    val amountColor = when {
                        isBillPayment -> semantic.income
                        tx.type == TransactionType.INCOME -> semantic.income
                        else -> semantic.expense
                    }
                    WalletCard(
                        onClick = { onEditTransaction(tx) },
                        modifier = Modifier.animateItem().fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.purpose.ifBlank { tx.category },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(DateTimeUtils.formatDateShort(tx.timestampMillis))
                                        append(" • ")
                                        if (isBillPayment) {
                                            append("Bill paid via ${sourceBank ?: "Bank"} → $cardName")
                                        } else {
                                            append("$cardName • ${tx.category}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = CurrencyFormatter.formatInr(
                                    tx.amountPaise,
                                    masked = isMasked,
                                    showPlus = isBillPayment || tx.type == TransactionType.INCOME
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = amountColor
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCardDialog) {
        CreditCardEditorDialog(
            editing = editingCard,
            onDismiss = { showCardDialog = false },
            onSave = { name, outstandingPaise, limitPaise, billDay, dueDay ->
                onSaveAccount(
                    editingCard?.id ?: 0L,
                    name,
                    AccountType.CREDIT_CARD,
                    -abs(outstandingPaise),
                    null,
                    limitPaise,
                    billDay,
                    dueDay
                )
                showCardDialog = false
            }
        )
    }

    passbookAccountId?.let { accId ->
        val activeCard = accountsById[accId]
        if (activeCard != null) {
            AccountPassbookSheet(
                account = activeCard,
                accounts = accounts,
                transactions = transactions,
                reimbursements = reimbursements,
                reimbursementPayouts = reimbursementPayouts,
                ledgerEntries = ledgerEntries,
                ledgerSettlements = ledgerSettlements,
                investments = investments,
                isMasked = isMasked,
                onDismiss = { passbookAccountId = null },
                onOpenReconcile = { reconcileCard = activeCard },
                onOpenCsvImport = {
                    csvImportAccountId = activeCard.id
                    showCsvImportSheet = true
                },
                onShowMessage = onShowMessage
            )
        }
    }

    reconcileCard?.let { card ->
        ReconcileAccountDialog(
            account = card,
            isMasked = isMasked,
            onDismiss = { reconcileCard = null },
            onConfirmReconcile = { targetSignedPaise ->
                onReconcileAccount(card, targetSignedPaise)
            }
        )
    }

    if (showCsvImportSheet) {
        CsvImportSheet(
            accounts = accounts,
            initialAccountId = csvImportAccountId,
            existingTransactions = transactions,
            categories = categories,
            shortcuts = shortcuts,
            isMasked = isMasked,
            onDismiss = { showCsvImportSheet = false },
            onImportTransactions = onImportCsvTransactions,
            onShowMessage = onShowMessage
        )
    }

    pendingDeleteCard?.let { card ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCard = null },
            title = { Text("Delete Credit Card?") },
            text = {
                Text("Delete \"${card.name}\"? Historical transactions will still remain in your transaction log.")
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteAccount(card)
                    pendingDeleteCard = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCard = null }) { Text("Cancel") }
            }
        )
    }

    statementHistoryCard?.let { card ->
        CreditCardStatementHistorySheet(
            card = card,
            accountsById = accountsById,
            transactions = transactions,
            reimbursements = reimbursements,
            reimbursementPayouts = reimbursementPayouts,
            ledgerEntries = ledgerEntries,
            ledgerSettlements = ledgerSettlements,
            investments = investments,
            isMasked = isMasked,
            onDismiss = { statementHistoryCard = null }
        )
    }

    if (showEmiDialog) {
        CardEmiEditorDialog(
            editing = editingEmi,
            creditCards = creditCards,
            onDismiss = { showEmiDialog = false },
            onSave = { id, cardId, title, principal, monthly, totalM, paidM, startDate, notes ->
                onSaveCardEmi(id, cardId, title, principal, monthly, totalM, paidM, startDate, notes)
                showEmiDialog = false
            }
        )
    }

    markPaidEmi?.let { emi ->
        MarkEmiPaidDialog(
            emi = emi,
            cardName = accountsById[emi.cardAccountId]?.name ?: "Card",
            isMasked = isMasked,
            onDismiss = { markPaidEmi = null },
            onConfirm = { logAsExpense ->
                onRecordEmiInstallment(emi, logAsExpense)
                markPaidEmi = null
            }
        )
    }
}

@Composable
private fun CreditCardEditorDialog(
    editing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        outstandingDuePaise: Long,
        creditLimitPaise: Long,
        billingCycleDay: Int,
        dueDayOfMonth: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var dueAmountText by remember {
        mutableStateOf(
            if (editing != null) CurrencyFormatter.paiseToEditableString(editing.creditCardOutstandingPaise)
            else "0"
        )
    }
    var limitText by remember {
        mutableStateOf(
            if (editing != null && editing.creditLimitPaise > 0L) {
                CurrencyFormatter.paiseToEditableString(editing.creditLimitPaise)
            } else ""
        )
    }
    var billingDayText by remember { mutableStateOf((editing?.billingCycleDay ?: 1).toString()) }
    var dueDayText by remember { mutableStateOf((editing?.dueDayOfMonth ?: 15).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Add Credit Card" else "Edit Credit Card") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Card Name (e.g. HDFC Millennia, SBI Cashback)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("credit_card_name_input")
                )
                OutlinedTextField(
                    value = dueAmountText,
                    onValueChange = { dueAmountText = it },
                    label = { Text("Current Outstanding Due (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("credit_card_due_input")
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Credit Limit (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("credit_card_limit_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billingDayText,
                        onValueChange = { billingDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Bill Day (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Due Day (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Spends after Bill Day roll into next month's due date once the current bill is paid. Days 29–31 use the last day in shorter months.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val duePaise = CurrencyFormatter.rupeesInputToPaise(dueAmountText) ?: 0L
                    val limitPaise = CurrencyFormatter.rupeesInputToPaise(limitText) ?: 0L
                    val billDay = billingDayText.toIntOrNull()?.coerceIn(1, 31) ?: 1
                    val dueDay = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 15
                    if (name.isNotBlank()) {
                        onSave(name.trim(), duePaise, limitPaise, billDay, dueDay)
                    }
                },
                modifier = Modifier.testTag("credit_card_save_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
