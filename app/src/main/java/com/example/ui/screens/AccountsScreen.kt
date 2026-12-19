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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.PaymentMode
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringRuleEntity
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
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.sheets.AccountPassbookSheet
import com.example.ui.sheets.CsvImportSheet
import com.example.ui.sheets.ReconcileAccountDialog
import com.example.ui.theme.LocalWalletFlowColors

@Composable
fun AccountsScreen(
    accounts: List<AccountEntity>,
    accountTallies: Map<Long, Pair<Long, Long>> = emptyMap(),
    transactions: List<TransactionEntity> = emptyList(),
    reimbursements: List<ReimbursementEntity> = emptyList(),
    reimbursementPayouts: List<ReimbursementPayoutEntity> = emptyList(),
    ledgerEntries: List<LedgerEntryEntity> = emptyList(),
    ledgerSettlements: List<LedgerSettlementEntity> = emptyList(),
    investments: List<InvestmentEntity> = emptyList(),
    categories: List<CategoryEntity>,
    recurringRules: List<RecurringRuleEntity>,
    shortcuts: List<VoiceShortcutEntity> = emptyList(),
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
    onOpenSelfTransfer: () -> Unit,
    onOpenPayCreditCard: (cardId: Long, prefillPaise: Long, billedDuePaise: Long, totalDuePaise: Long) -> Unit,
    onImportCsvTransactions: (List<TransactionEntity>) -> Unit,
    onSaveRecurringRule: (
        id: Long,
        title: String,
        type: TransactionType,
        amountPaise: Long,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        frequency: RecurringFrequency,
        nextDueDateMillis: Long,
        autoLog: Boolean
    ) -> Unit,
    onDeleteRecurringRule: (RecurringRuleEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val bankTotal = remember(accounts) { accounts.filter { it.type == AccountType.BANK }.sumOf { it.balancePaise } }
    val cashTotal = remember(accounts) { accounts.filter { it.type == AccountType.CASH }.sumOf { it.balancePaise } }
    val creditCards = remember(accounts) { accounts.filter { it.type == AccountType.CREDIT_CARD } }
    val bankAndCash = remember(accounts) { accounts.filter { it.type != AccountType.CREDIT_CARD } }
    val totalCardDue = remember(creditCards) { creditCards.sumOf { it.creditCardOutstandingPaise } }
    val combinedTotal = bankTotal + cashTotal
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

    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var pendingDeleteAccount by remember { mutableStateOf<AccountEntity?>(null) }

    var passbookAccountId by remember { mutableStateOf<Long?>(null) }
    var reconcileAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showCsvImportSheet by remember { mutableStateOf(false) }
    var csvImportAccountId by remember { mutableStateOf<Long?>(null) }

    var editingRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Liquidity Summary Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    title = "Combined Liquidity",
                    amountPaise = combinedTotal,
                    isMasked = isMasked,
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accentColor = MaterialTheme.colorScheme.primary,
                    subtitle = buildString {
                        append("${bankAndCash.size} bank/cash")
                        if (creditCards.isNotEmpty()) {
                            append(" • Card Due: ${CurrencyFormatter.formatInr(totalCardDue, masked = isMasked)}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("metric_combined_liquidity")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Total Bank",
                        amountPaise = bankTotal,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AccountBalance,
                        accentColor = semantic.transfer,
                        modifier = Modifier.weight(1f).testTag("metric_bank_balance")
                    )
                    MetricCard(
                        title = "Total Cash",
                        amountPaise = cashTotal,
                        isMasked = isMasked,
                        icon = Icons.Rounded.Payments,
                        accentColor = semantic.income,
                        modifier = Modifier.weight(1f).testTag("metric_cash_balance")
                    )
                }
            }
        }

        // 2. Quick Actions Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            editingAccount = null
                            showAccountDialog = true
                        },
                        modifier = Modifier.weight(1f).testTag("add_account_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Account")
                    }
                    OutlinedButton(
                        onClick = onOpenSelfTransfer,
                        enabled = accounts.size >= 2,
                        modifier = Modifier.weight(1f).testTag("self_transfer_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Transfer")
                    }
                }
                OutlinedButton(
                    onClick = {
                        csvImportAccountId = bankAndCash.firstOrNull { it.type == AccountType.BANK }?.id
                            ?: accounts.firstOrNull()?.id
                        showCsvImportSheet = true
                    },
                    enabled = accounts.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("open_csv_import_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Bank / UPI CSV Statement")
                }
            }
        }

        // 3. Bank & Cash Accounts List
        item {
            Column {
                Text("Bank Accounts & Cash Wallets", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Tap any account for running-balance passbook",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (bankAndCash.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.AccountBalance,
                    title = "No bank or cash accounts yet",
                    subtitle = "Add a bank account (HDFC, ICICI, SBI) or cash wallet to track live balances."
                )
            }
        } else {
            items(bankAndCash, key = { it.id }, contentType = { "account" }) { account ->
                val isCash = account.type == AccountType.CASH
                val tint = if (isCash) semantic.income else semantic.transfer
                val openingDate = account.openingBalanceDateMillis
                val accountTally = if (openingDate != null) accountTallies[account.id] else null
                WalletCard(
                    onClick = { passbookAccountId = account.id },
                    modifier = Modifier.animateItem().fillMaxWidth().testTag("account_card_${account.id}")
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
                                    .background(tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCash) Icons.Rounded.Payments else Icons.Rounded.AccountBalance,
                                    contentDescription = account.type.name,
                                    tint = tint
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(account.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (isCash) "Cash Wallet • Tap for passbook" else "Bank Account • Tap for passbook",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = CurrencyFormatter.formatInr(account.balancePaise, masked = isMasked),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (account.balancePaise < 0) semantic.expense else MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { reconcileAccount = account },
                                modifier = Modifier.testTag("reconcile_btn_${account.id}")
                            ) {
                                Icon(Icons.Rounded.Balance, contentDescription = "Reconcile balance")
                            }
                            IconButton(
                                onClick = {
                                    editingAccount = account
                                    showAccountDialog = true
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit account")
                            }
                            IconButton(onClick = { pendingDeleteAccount = account }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete account",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (openingDate != null && accountTally != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Opening (${DateTimeUtils.formatDateShort(openingDate)}): ${
                                    CurrencyFormatter.formatInr(account.openingBalancePaise, masked = isMasked)
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+${CurrencyFormatter.formatCompactInr(accountTally.first, masked = isMasked)} / -${
                                    CurrencyFormatter.formatCompactInr(accountTally.second, masked = isMasked)
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // 3b. Credit Cards Tracker Section
        if (creditCards.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Column {
                    Text("Credit Cards & Due Tracker", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Swipes track in Expenses; paying bill transfers out without double-counting",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(creditCards, key = { "cc_${it.id}" }, contentType = { "credit_card" }) { card ->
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
                    modifier = Modifier.animateItem().fillMaxWidth().testTag("credit_card_item_${card.id}")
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
                                    contentDescription = "Credit card",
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
                                    text = "Bill day ${card.billingCycleDay} • Due day ${card.dueDayOfMonth} • Tap for passbook",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { reconcileAccount = card }) {
                                Icon(Icons.Rounded.Balance, contentDescription = "Reconcile card")
                            }
                            IconButton(onClick = {
                                editingAccount = card
                                showAccountDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit card")
                            }
                            IconButton(onClick = { pendingDeleteAccount = card }) {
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
                                Text("Available Limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = CurrencyFormatter.formatInr(card.availableCreditPaise, masked = isMasked),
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
                            label = "accCardUtil_${card.id}"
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

                    if (outstanding > 0L && bankAndCash.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val billedDue = billing?.statementDueRemainingPaise ?: 0L
                                val prefill = if (billedDue > 0L) billedDue else outstanding
                                onOpenPayCreditCard(card.id, prefill, billedDue, outstanding)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth().testTag("pay_card_bill_${card.id}")
                        ) {
                            Text("Pay Card Bill")
                        }
                    }
                }
            }
        }

        // 4. Recurring Bills & Stipends Manager
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recurring Bills & Stipends", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Weekly, monthly, or yearly auto-log & reminders",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        editingRule = null
                        showRuleDialog = true
                    },
                    modifier = Modifier.testTag("add_recurring_rule_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Rule")
                }
            }
        }

        if (recurringRules.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Autorenew,
                    title = "No recurring schedules",
                    subtitle = "Automate rent, Wi-Fi bills, or monthly internship stipends."
                )
            }
        } else {
            items(recurringRules, key = { "rule_${it.id}" }, contentType = { "recurring_rule" }) { rule ->
                val accName = accountsById[rule.accountId]?.name ?: "Account"
                val color = if (rule.type == TransactionType.INCOME) semantic.income else semantic.expense
                WalletCard(modifier = Modifier.animateItem().fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(rule.title, style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    text = if (rule.autoLog) "Auto-Log" else "Reminder",
                                    color = if (rule.autoLog) MaterialTheme.colorScheme.primary else semantic.warning
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${rule.frequency.label} • $accName • Next: ${DateTimeUtils.formatDateShort(rule.nextDueDateMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = CurrencyFormatter.formatInr(rule.amountPaise, masked = isMasked, showPlus = rule.type == TransactionType.INCOME),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = color
                            )
                            IconButton(
                                onClick = {
                                    editingRule = rule
                                    showRuleDialog = true
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit rule")
                            }
                            IconButton(onClick = { onDeleteRecurringRule(rule) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete rule",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        AccountEditorDialog(
            editing = editingAccount,
            onDismiss = { showAccountDialog = false },
            onSave = { name, type, openingBalancePaise, openingBalanceDateMillis, creditLimitPaise, billingDay, dueDay ->
                onSaveAccount(
                    editingAccount?.id ?: 0L,
                    name,
                    type,
                    openingBalancePaise,
                    openingBalanceDateMillis,
                    creditLimitPaise,
                    billingDay,
                    dueDay
                )
                showAccountDialog = false
            }
        )
    }

    passbookAccountId?.let { accId ->
        val activeAcc = accountsById[accId]
        if (activeAcc != null) {
            AccountPassbookSheet(
                account = activeAcc,
                accounts = accounts,
                transactions = transactions,
                reimbursements = reimbursements,
                reimbursementPayouts = reimbursementPayouts,
                ledgerEntries = ledgerEntries,
                ledgerSettlements = ledgerSettlements,
                investments = investments,
                isMasked = isMasked,
                onDismiss = { passbookAccountId = null },
                onOpenReconcile = { reconcileAccount = activeAcc },
                onOpenCsvImport = {
                    csvImportAccountId = activeAcc.id
                    showCsvImportSheet = true
                },
                onShowMessage = onShowMessage
            )
        }
    }

    reconcileAccount?.let { acc ->
        ReconcileAccountDialog(
            account = acc,
            isMasked = isMasked,
            onDismiss = { reconcileAccount = null },
            onConfirmReconcile = { targetSignedPaise ->
                onReconcileAccount(acc, targetSignedPaise)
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

    if (showRuleDialog) {
        RecurringRuleDialog(
            editing = editingRule,
            accounts = accounts,
            categories = categories,
            isMasked = isMasked,
            onDismiss = { showRuleDialog = false },
            onSave = { title, type, amountPaise, category, mode, accId, freq, dueMillis, autoLog ->
                onSaveRecurringRule(
                    editingRule?.id ?: 0L,
                    title, type, amountPaise, category, mode, accId, freq, dueMillis, autoLog
                )
                showRuleDialog = false
            }
        )
    }

    pendingDeleteAccount?.let { accountToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            title = { Text("Delete Account?") },
            text = {
                Text("Delete \"${accountToDelete.name}\"? Existing transaction records will be kept for history.")
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteAccount(accountToDelete)
                    pendingDeleteAccount = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccount = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountEditorDialog(
    editing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: AccountType,
        openingBalancePaise: Long,
        openingBalanceDateMillis: Long?,
        creditLimitPaise: Long,
        billingCycleDay: Int,
        dueDayOfMonth: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var type by remember { mutableStateOf(editing?.type ?: AccountType.BANK) }
    var useAsOnDate by remember {
        mutableStateOf(editing == null || editing.openingBalanceDateMillis != null)
    }
    var openingDateMillis by remember {
        mutableStateOf(
            editing?.openingBalanceDateMillis ?: DateTimeUtils.startOfDayMillis(System.currentTimeMillis())
        )
    }
    var balanceText by remember {
        mutableStateOf(
            when {
                editing == null -> "0"
                editing.type == AccountType.CREDIT_CARD -> CurrencyFormatter.paiseToEditableString(editing.creditCardOutstandingPaise)
                editing.openingBalanceDateMillis != null -> CurrencyFormatter.paiseToEditableString(editing.openingBalancePaise)
                else -> CurrencyFormatter.paiseToEditableString(editing.balancePaise)
            }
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
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Add Account / Wallet" else "Edit Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (type == AccountType.CREDIT_CARD) "Card Name (e.g. HDFC Millennia)" else "Account Name (e.g. ICICI, SBI, Cash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = type == AccountType.BANK,
                        onClick = { type = AccountType.BANK },
                        label = { Text("Bank") }
                    )
                    FilterChip(
                        selected = type == AccountType.CASH,
                        onClick = { type = AccountType.CASH },
                        label = { Text("Cash") }
                    )
                    FilterChip(
                        selected = type == AccountType.CREDIT_CARD,
                        onClick = { type = AccountType.CREDIT_CARD },
                        label = { Text("Credit Card") },
                        modifier = Modifier.testTag("account_type_credit_card")
                    )
                }
                if (type == AccountType.CREDIT_CARD) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("Current Outstanding Due (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_balance_input")
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Credit Limit (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credit_limit_input")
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
                        text = "Days 29–31 automatically adjust to the last day in shorter months.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("As-On-Date Opening Balance", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Tally account balance from selected date only (keeps older expenses visible)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useAsOnDate,
                            onCheckedChange = { useAsOnDate = it },
                            modifier = Modifier.testTag("account_as_on_switch")
                        )
                    }
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text(if (useAsOnDate) "Opening Balance (₹)" else "Current Balance (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_balance_input")
                    )
                    if (useAsOnDate) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.fillMaxWidth().testTag("account_opening_date_button")
                        ) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("As On Date: ${DateTimeUtils.formatDateFull(openingDateMillis)}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rawPaise = CurrencyFormatter.rupeesInputToPaise(balanceText) ?: 0L
                    val signedPaise = if (type == AccountType.CREDIT_CARD) -kotlin.math.abs(rawPaise) else rawPaise
                    val limitPaise = if (type == AccountType.CREDIT_CARD) {
                        CurrencyFormatter.rupeesInputToPaise(limitText) ?: 0L
                    } else 0L
                    val billDay = billingDayText.toIntOrNull()?.coerceIn(1, 31) ?: 1
                    val dueDay = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 15
                    if (name.isNotBlank()) {
                        onSave(
                            name,
                            type,
                            signedPaise,
                            if (type != AccountType.CREDIT_CARD && useAsOnDate) DateTimeUtils.startOfDayMillis(openingDateMillis) else null,
                            limitPaise,
                            billDay,
                            dueDay
                        )
                    }
                },
                modifier = Modifier.testTag("account_save_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(openingDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        openingDateMillis = DateTimeUtils.utcPickerMillisToLocalStartOfDay(picked)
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

@Composable
private fun RecurringRuleDialog(
    editing: RecurringRuleEntity?,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        type: TransactionType,
        amountPaise: Long,
        category: String,
        mode: PaymentMode,
        accountId: Long,
        frequency: RecurringFrequency,
        nextDueDateMillis: Long,
        autoLog: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf(editing?.title ?: "") }
    var type by remember { mutableStateOf(editing?.type ?: TransactionType.EXPENSE) }
    var amountText by remember {
        mutableStateOf(editing?.let { CurrencyFormatter.paiseToEditableString(it.amountPaise) } ?: "")
    }
    var category by remember { mutableStateOf(editing?.category ?: "Utilities") }
    var mode by remember { mutableStateOf(editing?.paymentMode ?: PaymentMode.UPI) }
    var accountId by remember { mutableStateOf(editing?.accountId ?: accounts.firstOrNull()?.id) }
    var frequency by remember { mutableStateOf(editing?.frequency ?: RecurringFrequency.MONTHLY) }
    var autoLog by remember { mutableStateOf(editing?.autoLog ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "New Recurring Rule" else "Edit Recurring Rule") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (e.g. Hostel Rent, Stipend)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TransactionType.EXPENSE,
                        onClick = { type = TransactionType.EXPENSE; category = "Utilities" },
                        label = { Text("Expense") }
                    )
                    FilterChip(
                        selected = type == TransactionType.INCOME,
                        onClick = { type = TransactionType.INCOME; category = "Stipend" },
                        label = { Text("Income / Stipend") }
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AccountSelectorField(
                    label = "Account",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    isMasked = isMasked,
                    onSelect = { accountId = it.id }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecurringFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat.name,
                            onClick = { category = cat.name },
                            label = { Text(cat.name) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-log on launch", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (autoLog) "Logs automatically when due" else "Shows reminder banner on Overview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoLog, onCheckedChange = { autoLog = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = CurrencyFormatter.rupeesInputToPaise(amountText)
                    val acc = accountId ?: accounts.firstOrNull()?.id
                    if (title.isNotBlank() && amt != null && amt > 0L && acc != null) {
                        onSave(
                            title, type, amt, category, mode, acc, frequency,
                            editing?.nextDueDateMillis ?: System.currentTimeMillis(),
                            autoLog
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
