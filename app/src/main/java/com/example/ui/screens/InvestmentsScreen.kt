package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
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
import com.example.data.local.InvestmentAssetType
import com.example.data.local.InvestmentEntity
import com.example.data.local.InvestmentStatus
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.ui.components.AccountSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.theme.LocalWalletFlowColors

enum class InvestmentFilterStatus(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    EXITED("Exited")
}

@Composable
fun InvestmentsScreen(
    investments: List<InvestmentEntity>,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    onAddInvestment: (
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
    onUpdateInvestment: (InvestmentEntity) -> Unit,
    onExitInvestment: (id: Long, exitValuePaise: Long, creditAccountId: Long?) -> Unit,
    onDeleteInvestment: (InvestmentEntity) -> Unit
) {
    val semantic = LocalWalletFlowColors.current
    val bankAccounts = remember(accounts) { accounts.filter { it.type == AccountType.BANK }.ifEmpty { accounts } }

    var selectedStatus by remember { mutableStateOf(InvestmentFilterStatus.ALL) }
    var selectedDemat by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingValueTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var exitingTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var deletingTarget by remember { mutableStateOf<InvestmentEntity?>(null) }

    val activeList = remember(investments) { investments.filter { it.status == InvestmentStatus.ACTIVE } }
    val exitedList = remember(investments) { investments.filter { it.status == InvestmentStatus.EXITED } }

    val activeInvested = remember(activeList) { activeList.sumOf { it.investedAmountPaise } }
    val activeCurrentValue = remember(activeList) { activeList.sumOf { it.currentValuePaise } }
    val unrealizedProfit = activeCurrentValue - activeInvested
    val realizedProfit = remember(exitedList) { exitedList.sumOf { it.realizedProfitPaise } }
    val combinedProfit = unrealizedProfit + realizedProfit

    val dematNames = remember(investments) {
        investments.map { it.dematName.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val filtered = remember(investments, selectedStatus, selectedDemat) {
        investments.filter { item ->
            val matchesStatus = when (selectedStatus) {
                InvestmentFilterStatus.ALL -> true
                InvestmentFilterStatus.ACTIVE -> item.status == InvestmentStatus.ACTIVE
                InvestmentFilterStatus.EXITED -> item.status == InvestmentStatus.EXITED
            }
            val matchesDemat = selectedDemat == null || item.dematName.equals(selectedDemat, ignoreCase = true)
            matchesStatus && matchesDemat
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Portfolio Summary + Separate Unrealized & Realized Profits
        item(key = "inv_summary") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Active Invested",
                        amountPaise = activeInvested,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = MaterialTheme.colorScheme.primary,
                        subtitle = "${activeList.size} active holdings",
                        modifier = Modifier.weight(1f).testTag("inv_active_invested")
                    )
                    MetricCard(
                        title = "Current Value",
                        amountPaise = activeCurrentValue,
                        isMasked = isMasked,
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = semantic.transfer,
                        modifier = Modifier.weight(1f).testTag("inv_current_value")
                    )
                }

                // Separate Profits Row: Unrealized P&L vs Realized Profit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val unrealPct = if (activeInvested > 0L) (unrealizedProfit * 100f / activeInvested) else 0f
                    MetricCard(
                        title = "Unrealized P&L",
                        amountPaise = unrealizedProfit,
                        isMasked = isMasked,
                        icon = Icons.AutoMirrored.Rounded.ShowChart,
                        accentColor = if (unrealizedProfit >= 0) semantic.profit else semantic.expense,
                        showPlus = true,
                        subtitle = "${"%.1f".format(unrealPct)}% on active",
                        modifier = Modifier.weight(1f).testTag("inv_unrealized_profit")
                    )
                    MetricCard(
                        title = "Realized Profit",
                        amountPaise = realizedProfit,
                        isMasked = isMasked,
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = if (realizedProfit >= 0) semantic.income else semantic.expense,
                        showPlus = true,
                        subtitle = "${exitedList.size} exited trades",
                        modifier = Modifier.weight(1f).testTag("inv_realized_profit")
                    )
                }

                WalletCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Rounded.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Total Portfolio Profit (Unrealized + Realized)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = CurrencyFormatter.formatInr(combinedProfit, masked = isMasked, showPlus = true),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (combinedProfit >= 0) semantic.profit else semantic.expense
                                )
                            }
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_investment_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Invest")
                        }
                    }
                }
            }
        }

        // 2. Status & Demat Filters
        item(key = "inv_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InvestmentFilterStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                    if (dematNames.isNotEmpty()) {
                        FilterChip(
                            selected = selectedDemat == null,
                            onClick = { selectedDemat = null },
                            label = { Text("All Demats") }
                        )
                        dematNames.forEach { demat ->
                            FilterChip(
                                selected = selectedDemat.equals(demat, ignoreCase = true),
                                onClick = {
                                    selectedDemat = if (selectedDemat == demat) null else demat
                                },
                                label = { Text(demat) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Holdings & Exited Investments List
        if (filtered.isEmpty()) {
            item(key = "inv_empty") {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    title = "No demat investments recorded",
                    subtitle = "Tap Invest or + to record stocks, mutual funds, ETFs, or IPOs and track profits separately."
                )
            }
        } else {
            items(filtered, key = { it.id }, contentType = { "investment" }) { item ->
                val isExited = item.status == InvestmentStatus.EXITED
                val profit = item.effectiveProfitPaise
                val profitColor = if (profit >= 0L) semantic.profit else semantic.expense

                WalletCard(modifier = Modifier.animateItem().fillMaxWidth().testTag("inv_card_${item.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(profitColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                    contentDescription = item.assetName,
                                    tint = profitColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.assetName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        text = item.status.label,
                                        color = if (isExited) semantic.income else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "${item.dematName} • ${item.assetType.label} • ${DateTimeUtils.formatDateShort(item.investedDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row {
                            if (!isExited) {
                                IconButton(onClick = { editingValueTarget = item }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Update value", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { deletingTarget = item }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete investment",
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
                        Column {
                            Text("Invested", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyFormatter.formatInr(item.investedAmountPaise, masked = isMasked),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (isExited) "Exit Value" else "Current Value",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                CurrencyFormatter.formatInr(item.currentValuePaise, masked = isMasked),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (isExited) "Realized P&L" else "Unrealized P&L",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${CurrencyFormatter.formatInr(profit, masked = isMasked, showPlus = true)} (${"%.1f".format(item.returnPercent)}%)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = profitColor
                            )
                        }
                    }

                    if (!isExited) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingValueTarget = item },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Update Value")
                            }
                            Button(
                                onClick = { exitingTarget = item },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).testTag("exit_investment_${item.id}")
                            ) {
                                Text("Book Profit / Exit")
                            }
                        }
                    } else if (item.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddInvestmentDialog(
            accounts = bankAccounts,
            isMasked = isMasked,
            onDismiss = { showAddDialog = false },
            onSave = { demat, asset, type, invested, current, srcAcc, deductNow, notes ->
                onAddInvestment(
                    demat, asset, type, invested, current, srcAcc, deductNow, System.currentTimeMillis(), notes
                )
                showAddDialog = false
            }
        )
    }

    editingValueTarget?.let { item ->
        UpdateInvestmentValueDialog(
            item = item,
            onDismiss = { editingValueTarget = null },
            onSave = { updated ->
                onUpdateInvestment(updated)
                editingValueTarget = null
            }
        )
    }

    exitingTarget?.let { item ->
        ExitInvestmentDialog(
            item = item,
            bankAccounts = bankAccounts,
            isMasked = isMasked,
            onDismiss = { exitingTarget = null },
            onConfirm = { exitValue, creditAccountId ->
                onExitInvestment(item.id, exitValue, creditAccountId)
                exitingTarget = null
            }
        )
    }

    deletingTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            title = { Text("Delete Investment?") },
            text = { Text("Remove \"${item.assetName}\" (${item.dematName}) from your portfolio?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteInvestment(item)
                    deletingTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AddInvestmentDialog(
    accounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        dematName: String,
        assetName: String,
        assetType: InvestmentAssetType,
        investedAmountPaise: Long,
        currentValuePaise: Long,
        sourceAccountId: Long?,
        deductSourceAccountNow: Boolean,
        notes: String
    ) -> Unit
) {
    var dematName by remember { mutableStateOf("Zerodha") }
    var assetName by remember { mutableStateOf("") }
    var assetType by remember { mutableStateOf(InvestmentAssetType.STOCK) }
    var investedText by remember { mutableStateOf("") }
    var currentText by remember { mutableStateOf("") }
    var sourceAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var deductNow by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Demat Investment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = dematName,
                    onValueChange = { dematName = it },
                    label = { Text("Demat Account / Broker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inv_demat_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                    onValueChange = { assetName = it },
                    label = { Text("Stock / Fund / Asset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inv_asset_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InvestmentAssetType.entries.forEach { t ->
                        FilterChip(
                            selected = assetType == t,
                            onClick = { assetType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = investedText,
                    onValueChange = { investedText = it },
                    label = { Text("Invested Amount (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inv_invested_input")
                )
                OutlinedTextField(
                    value = currentText,
                    onValueChange = { currentText = it },
                    label = { Text("Current Value (optional ₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    AccountSelectorField(
                        label = "Funding Bank Account",
                        accounts = accounts,
                        selectedAccountId = sourceAccountId,
                        isMasked = isMasked,
                        onSelect = { sourceAccountId = it.id }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Deduct from bank balance now?", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = deductNow, onCheckedChange = { deductNow = it })
                    }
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
                    val invested = CurrencyFormatter.rupeesInputToPaise(investedText)
                    val current = CurrencyFormatter.rupeesInputToPaise(currentText) ?: invested
                    if (dematName.isNotBlank() && assetName.isNotBlank() && invested != null && invested > 0L && current != null) {
                        onSave(dematName, assetName, assetType, invested, current, sourceAccountId, deductNow, notes)
                    }
                },
                modifier = Modifier.testTag("inv_save_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun UpdateInvestmentValueDialog(
    item: InvestmentEntity,
    onDismiss: () -> Unit,
    onSave: (InvestmentEntity) -> Unit
) {
    var currentText by remember { mutableStateOf(CurrencyFormatter.paiseToEditableString(item.currentValuePaise)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Market Value") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${item.assetName} (${item.dematName})", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = currentText,
                    onValueChange = { currentText = it },
                    label = { Text("Current Value (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val parsed = CurrencyFormatter.rupeesInputToPaise(currentText) ?: item.currentValuePaise
                val previewProfit = parsed - item.investedAmountPaise
                Text(
                    text = "Unrealized P&L: ${CurrencyFormatter.formatInr(previewProfit, showPlus = true)}",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = CurrencyFormatter.rupeesInputToPaise(currentText)
                if (parsed != null && parsed >= 0L) {
                    onSave(item.copy(currentValuePaise = parsed))
                }
            }) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ExitInvestmentDialog(
    item: InvestmentEntity,
    bankAccounts: List<AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (exitValuePaise: Long, creditAccountId: Long?) -> Unit
) {
    var exitValueText by remember { mutableStateOf(CurrencyFormatter.paiseToEditableString(item.currentValuePaise)) }
    var creditToBank by remember { mutableStateOf(bankAccounts.isNotEmpty()) }
    var selectedAccountId by remember { mutableStateOf(item.sourceAccountId ?: bankAccounts.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Book Profit / Exit Holding") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${item.assetName} • Invested ${CurrencyFormatter.formatInr(item.investedAmountPaise, masked = isMasked)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = exitValueText,
                    onValueChange = { exitValueText = it },
                    label = { Text("Total Sale / Exit Value (₹)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val exitPaise = CurrencyFormatter.rupeesInputToPaise(exitValueText) ?: item.currentValuePaise
                val realized = exitPaise - item.investedAmountPaise
                Text(
                    text = "Realized Profit: ${CurrencyFormatter.formatInr(realized, masked = isMasked, showPlus = true)}",
                    style = MaterialTheme.typography.labelLarge
                )
                if (bankAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Credit proceeds to bank?", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = creditToBank, onCheckedChange = { creditToBank = it })
                    }
                    if (creditToBank) {
                        AccountSelectorField(
                            label = "Credit Bank Account",
                            accounts = bankAccounts,
                            selectedAccountId = selectedAccountId,
                            isMasked = isMasked,
                            onSelect = { selectedAccountId = it.id }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val exitPaise = CurrencyFormatter.rupeesInputToPaise(exitValueText)
                if (exitPaise != null && exitPaise >= 0L) {
                    onConfirm(exitPaise, if (creditToBank) selectedAccountId else null)
                }
            }) { Text("Confirm Exit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
