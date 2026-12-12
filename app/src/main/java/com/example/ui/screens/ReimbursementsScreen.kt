package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.ReimbursementStatus
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ExportManager
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors

enum class ReimbursementFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    PARTIAL("Partial"),
    SETTLED("Settled")
}

@Composable
fun ReimbursementsScreen(
    reimbursements: List<ReimbursementEntity>,
    payouts: List<ReimbursementPayoutEntity>,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    onEditReimbursement: (ReimbursementEntity) -> Unit,
    onDeleteReimbursement: (ReimbursementEntity) -> Unit,
    onSettleSingle: (id: Long, amountPaise: Long, targetAccountId: Long, notes: String) -> Unit,
    onBatchSettle: (ids: List<Long>, targetAccountId: Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalWalletFlowColors.current
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val bankAccounts = remember(accounts) { accounts.filter { it.type == AccountType.BANK }.ifEmpty { accounts } }
    val payoutsByReimb = remember(payouts) { payouts.groupBy { it.reimbursementId } }

    var selectedFilter by remember { mutableStateOf(ReimbursementFilter.ALL) }
    var batchMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var settlingTarget by remember { mutableStateOf<ReimbursementEntity?>(null) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var expandedHistoryId by remember { mutableStateOf<Long?>(null) }
    var previewReceiptItem by remember { mutableStateOf<ReimbursementEntity?>(null) }

    val totalActual = remember(reimbursements) { reimbursements.sumOf { it.actualPaidPaise } }
    val totalCharged = remember(reimbursements) { reimbursements.sumOf { it.chargedToOfficePaise } }
    val totalExtraProfit = remember(reimbursements) { reimbursements.sumOf { it.extraProfitPaise } }
    val totalPending = remember(reimbursements) { reimbursements.sumOf { it.remainingPaise } }

    val filtered = remember(reimbursements, selectedFilter) {
        when (selectedFilter) {
            ReimbursementFilter.ALL -> reimbursements
            ReimbursementFilter.PENDING -> reimbursements.filter { it.status == ReimbursementStatus.PENDING }
            ReimbursementFilter.PARTIAL -> reimbursements.filter { it.status == ReimbursementStatus.PARTIAL }
            ReimbursementFilter.SETTLED -> reimbursements.filter { it.status == ReimbursementStatus.SETTLED }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ExportManager.buildReimbursementsCsv(filtered, accountsById)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowMessage("Claims CSV exported (${filtered.size} items)")
            }.onFailure {
                onShowMessage("CSV export failed: ${it.message}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Top 4 Summary Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Total Actual Paid",
                        amountPaise = totalActual,
                        isMasked = isMasked,
                        icon = Icons.Rounded.Receipt,
                        accentColor = semantic.expense,
                        modifier = Modifier.weight(1f).testTag("reimb_total_actual")
                    )
                    MetricCard(
                        title = "Charged to Office",
                        amountPaise = totalCharged,
                        isMasked = isMasked,
                        icon = Icons.Rounded.WorkOutline,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("reimb_total_charged")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Extra Profit",
                        amountPaise = totalExtraProfit,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AutoGraph,
                        accentColor = semantic.profit,
                        showPlus = true,
                        modifier = Modifier.weight(1f).testTag("reimb_extra_profit")
                    )
                    MetricCard(
                        title = "Pending Payout",
                        amountPaise = totalPending,
                        isMasked = isMasked,
                        icon = Icons.Rounded.HourglassBottom,
                        accentColor = semantic.warning,
                        modifier = Modifier.weight(1f).testTag("reimb_pending_payout")
                    )
                }
            }
        }

        // 2. Filter Tabs + Export + Batch Mode Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReimbursementFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("reimb_filter_${filter.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = batchMode,
                        onClick = {
                            batchMode = !batchMode
                            if (!batchMode) selectedIds = emptySet()
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (batchMode) "Exit Batch" else "Batch Settle") },
                        modifier = Modifier.testTag("reimb_batch_toggle")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (filtered.isEmpty()) {
                                    onShowMessage("No claims to share")
                                } else {
                                    ExportManager.sharePlainText(
                                        context = context,
                                        subject = "Reimbursement Claim Sheet",
                                        text = ExportManager.buildConsolidatedClaimsText(filtered, accountsById)
                                    )
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("share_claims_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                csvLauncher.launch("walletflow_reimbursements_${System.currentTimeMillis() / 1000}.csv")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                val totalAmount = filtered.sumOf { it.chargedToOfficePaise }
                                ExportManager.printReimbursementsPdf(
                                    context = context,
                                    title = "Reimbursement Claim Report",
                                    subtitle = "${selectedFilter.label} • ${filtered.size} claims • Total: ${CurrencyFormatter.formatInr(totalAmount)}",
                                    reimbursements = filtered,
                                    accountsById = accountsById
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Batch Settlement Action Banner
        if (batchMode && selectedIds.isNotEmpty()) {
            item {
                val combinedRemaining = reimbursements
                    .filter { it.id in selectedIds }
                    .sumOf { it.remainingPaise }
                WalletCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedIds.size} claims selected",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Lump-sum: ${CurrencyFormatter.formatInr(combinedRemaining, masked = isMasked)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { showBatchDialog = true },
                            modifier = Modifier.testTag("batch_settle_confirm_button")
                        ) {
                            Text("Settle Batch")
                        }
                    }
                }
            }
        }

        // 3. Claims List
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.WorkOutline,
                    title = "No internship claims yet",
                    subtitle = "Tap + or Mic to log office expenses separate from personal spending."
                )
            }
        } else {
            items(filtered, key = { it.id }, contentType = { "reimbursement" }) { item ->
                val paidFromName = accountsById[item.paidFromAccountId]?.name ?: "Account"
                val settleAccName = item.preferredSettlementAccountId?.let { accountsById[it]?.name }
                val itemPayouts = payoutsByReimb[item.id].orEmpty()
                val isExpanded = expandedHistoryId == item.id

                val statusColor = when (item.status) {
                    ReimbursementStatus.PENDING -> semantic.warning
                    ReimbursementStatus.PARTIAL -> semantic.transfer
                    ReimbursementStatus.SETTLED -> semantic.income
                }

                WalletCard(modifier = Modifier.animateItem().fillMaxWidth().testTag("reimb_card_${item.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            if (batchMode && item.status != ReimbursementStatus.SETTLED) {
                                Checkbox(
                                    checked = item.id in selectedIds,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                                    },
                                    modifier = Modifier.testTag("reimb_checkbox_${item.id}")
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(item.purpose, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(text = item.status.label, color = statusColor)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${DateTimeUtils.formatDateFull(item.dateMillis)} • Paid via $paidFromName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!item.receiptPath.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FilterChip(
                                        selected = false,
                                        onClick = { previewReceiptItem = item },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Receipt,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        label = { Text("Receipt", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("view_claim_receipt_${item.id}")
                                    )
                                }
                            }
                        }
                        Row {
                            IconButton(onClick = { onEditReimbursement(item) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit claim", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteReimbursement(item) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete claim",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        InfoMiniStat("Actual Paid", item.actualPaidPaise, isMasked, semantic.expense)
                        InfoMiniStat("Charged Office", item.chargedToOfficePaise, isMasked, MaterialTheme.colorScheme.onSurface)
                        InfoMiniStat(
                            "Extra Profit",
                            item.extraProfitPaise,
                            isMasked,
                            if (item.extraProfitPaise >= 0) semantic.profit else semantic.expense,
                            showPlus = true
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Settled: ${CurrencyFormatter.formatInr(item.settledAmountPaise, masked = isMasked)}" +
                                    if (item.remainingPaise > 0) " • Remaining: ${CurrencyFormatter.formatInr(item.remainingPaise, masked = isMasked)}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (item.remainingPaise > 0) semantic.warning else semantic.income
                            )
                            if (settleAccName != null) {
                                Text(
                                    text = "Last credited to $settleAccName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (item.remainingPaise > 0) {
                            Button(
                                onClick = { settlingTarget = item },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settle_claim_button_${item.id}")
                            ) {
                                Text("Settle / Claim")
                            }
                        }
                    }

                    if (itemPayouts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedHistoryId = if (isExpanded) null else item.id }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Payout History (${itemPayouts.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val payoutChevronRotation by animateFloatAsState(
                                targetValue = if (isExpanded) 180f else 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                label = "payoutChevron_${item.id}"
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle history",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp).rotate(payoutChevronRotation)
                            )
                        }
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                itemPayouts.forEach { payout ->
                                    val acc = accountsById[payout.accountId]?.name ?: "Bank"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${DateTimeUtils.formatDateShort(payout.dateMillis)} • $acc" +
                                                if (payout.notes.isNotBlank()) " (${payout.notes})" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = CurrencyFormatter.formatInr(payout.amountPaise, masked = isMasked, showPlus = true),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = semantic.income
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

    settlingTarget?.let { target ->
        SettleReimbursementDialog(
            reimbursement = target,
            bankAccounts = bankAccounts,
            isMasked = isMasked,
            onDismiss = { settlingTarget = null },
            onConfirm = { amountPaise, accountId, notes ->
                onSettleSingle(target.id, amountPaise, accountId, notes)
                settlingTarget = null
            }
        )
    }

    if (showBatchDialog) {
        val selectedItems = reimbursements.filter { it.id in selectedIds }
        val totalLumpSum = selectedItems.sumOf { it.remainingPaise }
        BatchSettleDialog(
            count = selectedItems.size,
            totalPaise = totalLumpSum,
            bankAccounts = bankAccounts,
            isMasked = isMasked,
            onDismiss = { showBatchDialog = false },
            onConfirm = { targetAccountId ->
                onBatchSettle(selectedIds.toList(), targetAccountId)
                selectedIds = emptySet()
                batchMode = false
                showBatchDialog = false
            }
        )
    }

    previewReceiptItem?.let { item ->
        val path = item.receiptPath
        if (!path.isNullOrBlank()) {
            ReceiptPreviewDialog(
                title = "Receipt: ${item.purpose}",
                receiptPath = path,
                onDismiss = { previewReceiptItem = null }
            )
        }
    }
}

@Composable
private fun InfoMiniStat(
    label: String,
    paise: Long,
    masked: Boolean,
    color: androidx.compose.ui.graphics.Color,
    showPlus: Boolean = false
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = CurrencyFormatter.formatInr(paise, masked = masked, showPlus = showPlus),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun SettleReimbursementDialog(
    reimbursement: ReimbursementEntity,
    bankAccounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amountPaise: Long, targetAccountId: Long, notes: String) -> Unit
) {
    var amountText by remember {
        mutableStateOf(CurrencyFormatter.paiseToEditableString(reimbursement.remainingPaise))
    }
    var selectedAccountId by remember {
        mutableStateOf(reimbursement.preferredSettlementAccountId ?: bankAccounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settle Claim Payout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${reimbursement.purpose} • Remaining: ${CurrencyFormatter.formatInr(reimbursement.remainingPaise, masked = isMasked)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payout Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settle_amount_input")
                )
                TextButton(
                    onClick = {
                        amountText = CurrencyFormatter.paiseToEditableString(reimbursement.remainingPaise)
                    }
                ) {
                    Text("Use Full Remaining Balance")
                }
                AccountSelectorField(
                    label = "Deposit Into Bank Account",
                    accounts = bankAccounts,
                    selectedAccountId = selectedAccountId,
                    isMasked = isMasked,
                    onSelect = { selectedAccountId = it.id }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Reference / Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = CurrencyFormatter.rupeesInputToPaise(amountText)
                    val acc = selectedAccountId ?: bankAccounts.firstOrNull()?.id
                    if (amt != null && amt > 0L && acc != null) {
                        onConfirm(amt, acc, notes)
                    }
                },
                modifier = Modifier.testTag("confirm_settle_button")
            ) {
                Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Credit Payout")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BatchSettleDialog(
    count: Int,
    totalPaise: Long,
    bankAccounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (targetAccountId: Long) -> Unit
) {
    var selectedAccountId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Settle $count Claims") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Lump-sum deposit of ${CurrencyFormatter.formatInr(totalPaise, masked = isMasked)} will settle all selected claims.",
                    style = MaterialTheme.typography.bodyMedium
                )
                AccountSelectorField(
                    label = "Deposit Into Bank Account",
                    accounts = bankAccounts,
                    selectedAccountId = selectedAccountId,
                    isMasked = isMasked,
                    onSelect = { selectedAccountId = it.id }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedAccountId?.let(onConfirm)
                },
                modifier = Modifier.testTag("confirm_batch_deposit_button")
            ) {
                Text("Deposit Lump-Sum")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
