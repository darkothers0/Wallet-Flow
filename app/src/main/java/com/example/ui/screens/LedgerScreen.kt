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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ExportManager
import com.example.domain.PartyLedgerBuilder
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletCard
import com.example.ui.sheets.PartyLedgerDetailSheet
import com.example.ui.sheets.PartyTransactionDialog
import com.example.ui.theme.LocalWalletFlowColors

enum class PartyLedgerFilter(val label: String) {
    ALL("All Parties"),
    TO_RECEIVE("To Receive"),
    TO_PAY("To Pay"),
    OVERDUE("Overdue"),
    SETTLED("Settled")
}

@Composable
fun LedgerScreen(
    entries: List<LedgerEntryEntity>,
    settlements: List<LedgerSettlementEntity>,
    accounts: List<AccountEntity>,
    isMasked: Boolean,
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

    var statusFilter by remember { mutableStateOf(PartyLedgerFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var openedPartyKey by remember { mutableStateOf<String?>(null) }
    var quickDialogState by remember { mutableStateOf<Pair<String?, Boolean>?>(null) }

    val partySummaries = remember(entries, settlements) {
        PartyLedgerBuilder.buildPartySummaries(entries, settlements)
    }

    val totalPendingReceivables = remember(partySummaries) {
        partySummaries.sumOf { if (it.netBalancePaise > 0L) it.netBalancePaise else 0L }
    }
    val totalPendingPayables = remember(partySummaries) {
        partySummaries.sumOf { if (it.netBalancePaise < 0L) -it.netBalancePaise else 0L }
    }
    val netBalancePaise = totalPendingReceivables - totalPendingPayables
    val totalOverdueParties = remember(partySummaries) {
        partySummaries.count { it.overdueCount > 0 }
    }

    val existingPartyNames = remember(partySummaries) {
        partySummaries.map { it.partyName }
    }

    val visibleParties = remember(partySummaries, statusFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        partySummaries.filter { party ->
            val matchesFilter = when (statusFilter) {
                PartyLedgerFilter.ALL -> true
                PartyLedgerFilter.TO_RECEIVE -> party.netBalancePaise > 0L
                PartyLedgerFilter.TO_PAY -> party.netBalancePaise < 0L
                PartyLedgerFilter.OVERDUE -> party.overdueCount > 0
                PartyLedgerFilter.SETTLED -> party.netBalancePaise == 0L
            }
            val matchesQuery = q.isEmpty() ||
                party.partyName.lowercase().contains(q) ||
                party.entries.any { it.notes.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    val activePartyDetail = remember(partySummaries, openedPartyKey) {
        openedPartyKey?.let { key -> partySummaries.firstOrNull { it.partyKey == key } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Net Receivable / Payable Hero Card
        item(key = "net_ledger_card") {
            val netColor = when {
                netBalancePaise > 0L -> semantic.income
                netBalancePaise < 0L -> semantic.expense
                else -> MaterialTheme.colorScheme.primary
            }
            val netStatusLabel = when {
                netBalancePaise > 0L -> "Net Receivable (You are net owed)"
                netBalancePaise < 0L -> "Net Payable (You net owe)"
                else -> "All Parties Settled"
            }

            WalletCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                borderColor = netColor.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth().testTag("ledger_net_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = netStatusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = CurrencyFormatter.formatInr(netBalancePaise, masked = isMasked, showPlus = true),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = netColor
                        )
                    }
                    if (totalOverdueParties > 0) {
                        StatusPill(text = "$totalOverdueParties Overdue", color = semantic.expense)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("You Will Get", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.formatInr(totalPendingReceivables, masked = isMasked),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = semantic.income
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("You Will Pay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.formatInr(totalPendingPayables, masked = isMasked),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = semantic.expense
                        )
                    }
                }
                if (totalPendingReceivables > 0L) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val pending = entries.filter { it.type == LedgerType.RECEIVABLE && !it.isSettled }
                            ExportManager.sharePlainText(
                                context = context,
                                subject = "Pending Receivables Summary",
                                text = ExportManager.buildAllReceivablesReminderText(pending)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth().testTag("ledger_share_summary_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Pending Receivables Summary")
                    }
                }
            }
        }

        // 2. Add Party Entry + Search & Filter Controls
        item(key = "ledger_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { quickDialogState = null to false },
                    modifier = Modifier.fillMaxWidth().testTag("add_party_entry_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Party / Dated Entry")
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search party name or notes...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("ledger_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PartyLedgerFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = statusFilter == filter,
                            onClick = { statusFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("party_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 3. Party Ledger Cards
        if (visibleParties.isEmpty()) {
            item(key = "ledger_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Handshake,
                    title = "No matching parties",
                    subtitle = "Tap \"Add Party / Dated Entry\" above or say \"Lent 1000 cash to Rahul\" via the Mic."
                )
            }
        } else {
            items(visibleParties, key = { it.partyKey }, contentType = { "party_ledger" }) { party ->
                val balanceColor = when {
                    party.netBalancePaise > 0L -> semantic.income
                    party.netBalancePaise < 0L -> semantic.expense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val statusLabel = when {
                    party.overdueCount > 0 -> "Overdue"
                    party.netBalancePaise > 0L -> "To Receive"
                    party.netBalancePaise < 0L -> "To Pay"
                    else -> "Settled"
                }
                val statusColor = when {
                    party.overdueCount > 0 -> semantic.expense
                    party.netBalancePaise > 0L -> semantic.income
                    party.netBalancePaise < 0L -> semantic.expense
                    else -> MaterialTheme.colorScheme.primary
                }

                WalletCard(
                    onClick = { openedPartyKey = party.partyKey },
                    modifier = Modifier.animateItem().fillMaxWidth().testTag("party_card_${party.partyKey}")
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
                                    .background(statusColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = party.partyName.take(2).uppercase(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = party.partyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    StatusPill(text = statusLabel, color = statusColor)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${party.rowsChronological.size} entries • Last ${DateTimeUtils.formatDateShort(party.latestActivityMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = CurrencyFormatter.formatInr(party.netBalancePaise, masked = isMasked, showPlus = true),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = balanceColor
                                )
                                Text(
                                    text = when {
                                        party.netBalancePaise > 0L -> "Will get"
                                        party.netBalancePaise < 0L -> "Will pay"
                                        else -> "Settled"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open party ledger",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { quickDialogState = party.partyName to false },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Paid (-)")
                        }
                        OutlinedButton(
                            onClick = { quickDialogState = party.partyName to true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Got (+)")
                        }
                        if (party.netBalancePaise > 0L) {
                            IconButton(
                                onClick = {
                                    ExportManager.sharePlainText(
                                        context = context,
                                        subject = "Ledger Statement - ${party.partyName}",
                                        text = ExportManager.buildPartyLedgerShareText(party)
                                    )
                                },
                                modifier = Modifier.testTag("party_share_${party.partyKey}")
                            ) {
                                Icon(
                                    Icons.Rounded.Share,
                                    contentDescription = "Share reminder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activePartyDetail?.let { summary ->
        PartyLedgerDetailSheet(
            summary = summary,
            accounts = accounts,
            isMasked = isMasked,
            onDismiss = { openedPartyKey = null },
            onRecordPartyEntry = onRecordPartyEntry,
            onDeleteEntry = onDeleteEntry,
            onDeleteSettlement = onDeleteSettlement
        )
    }

    quickDialogState?.let { (prefilledParty, initialReceived) ->
        val partyNet = prefilledParty?.let { p ->
            val k = PartyLedgerBuilder.normalizePartyKey(p)
            partySummaries.firstOrNull { it.partyKey == k }?.netBalancePaise ?: 0L
        } ?: 0L
        PartyTransactionDialog(
            lockedPartyName = prefilledParty,
            existingParties = existingPartyNames,
            currentPartyNetPaise = partyNet,
            initialIsReceived = initialReceived,
            accounts = accounts,
            isMasked = isMasked,
            onDismiss = { quickDialogState = null },
            onSave = { partyName, isReceived, amt, accId, adjustAcc, dateMs, notes, dueMs ->
                onRecordPartyEntry(partyName, isReceived, amt, accId, adjustAcc, dateMs, notes, dueMs)
                quickDialogState = null
            }
        )
    }
}
