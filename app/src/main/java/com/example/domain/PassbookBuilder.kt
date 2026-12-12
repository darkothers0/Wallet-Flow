package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.AccountEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.InvestmentStatus
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType

enum class PassbookSourceKind(val label: String) {
    OPENING("Opening Balance"),
    TRANSACTION("Transaction"),
    CLAIM_PAID("Claim Paid"),
    CLAIM_PAYOUT("Claim Payout"),
    LEDGER("Ledger"),
    INVESTMENT("Investment")
}

@Immutable
data class PassbookRow(
    val id: String,
    val dateMillis: Long,
    val title: String,
    val subtitle: String,
    val deltaPaise: Long,
    val runningBalancePaise: Long,
    val sourceKind: PassbookSourceKind
)

object PassbookBuilder {

    private data class RawEntry(
        val id: String,
        val dateMillis: Long,
        val title: String,
        val subtitle: String,
        val deltaPaise: Long,
        val sourceKind: PassbookSourceKind
    )

    fun buildPassbook(
        account: AccountEntity,
        accountsById: Map<Long, AccountEntity>,
        transactions: List<TransactionEntity>,
        reimbursements: List<ReimbursementEntity>,
        reimbursementPayouts: List<ReimbursementPayoutEntity>,
        ledgerEntries: List<LedgerEntryEntity>,
        ledgerSettlements: List<LedgerSettlementEntity>,
        investments: List<InvestmentEntity>,
        newestFirst: Boolean = true
    ): List<PassbookRow> {
        val cutoff = account.openingBalanceDateMillis?.let { DateTimeUtils.startOfDayMillis(it) }
        val entriesById = ledgerEntries.associateBy { it.id }
        val reimbsById = reimbursements.associateBy { it.id }
        val raw = mutableListOf<RawEntry>()

        for (tx in transactions) {
            if (cutoff != null && tx.timestampMillis < cutoff) continue
            when (tx.type) {
                TransactionType.EXPENSE -> if (tx.accountId == account.id) {
                    raw.add(
                        RawEntry(
                            id = "tx_${tx.id}",
                            dateMillis = tx.timestampMillis,
                            title = tx.purpose,
                            subtitle = "${tx.category} • ${tx.paymentMode.label}",
                            deltaPaise = -tx.amountPaise,
                            sourceKind = PassbookSourceKind.TRANSACTION
                        )
                    )
                }
                TransactionType.INCOME -> if (tx.accountId == account.id) {
                    raw.add(
                        RawEntry(
                            id = "tx_${tx.id}",
                            dateMillis = tx.timestampMillis,
                            title = tx.purpose,
                            subtitle = "${tx.category} • ${tx.paymentMode.label}",
                            deltaPaise = tx.amountPaise,
                            sourceKind = PassbookSourceKind.TRANSACTION
                        )
                    )
                }
                TransactionType.TRANSFER -> {
                    if (tx.accountId == account.id) {
                        val toName = tx.toAccountId?.let { accountsById[it]?.name } ?: "Account"
                        raw.add(
                            RawEntry(
                                id = "tx_out_${tx.id}",
                                dateMillis = tx.timestampMillis,
                                title = tx.purpose.ifBlank { "Transfer to $toName" },
                                subtitle = "Transfer → $toName",
                                deltaPaise = -tx.amountPaise,
                                sourceKind = PassbookSourceKind.TRANSACTION
                            )
                        )
                    }
                    if (tx.toAccountId == account.id) {
                        val fromName = accountsById[tx.accountId]?.name ?: "Account"
                        raw.add(
                            RawEntry(
                                id = "tx_in_${tx.id}",
                                dateMillis = tx.timestampMillis,
                                title = tx.purpose.ifBlank { "Transfer from $fromName" },
                                subtitle = "Transfer ← $fromName",
                                deltaPaise = tx.amountPaise,
                                sourceKind = PassbookSourceKind.TRANSACTION
                            )
                        )
                    }
                }
            }
        }

        for (claim in reimbursements) {
            if (claim.paidFromAccountId == account.id && (cutoff == null || claim.dateMillis >= cutoff)) {
                raw.add(
                    RawEntry(
                        id = "claim_${claim.id}",
                        dateMillis = claim.dateMillis,
                        title = "${claim.purpose} (Claim Paid)",
                        subtitle = "Office claim • Charged ${CurrencyFormatter.formatInr(claim.chargedToOfficePaise)}",
                        deltaPaise = -claim.actualPaidPaise,
                        sourceKind = PassbookSourceKind.CLAIM_PAID
                    )
                )
            }
        }

        for (payout in reimbursementPayouts) {
            if (payout.accountId == account.id && (cutoff == null || payout.dateMillis >= cutoff)) {
                val parent = reimbsById[payout.reimbursementId]
                raw.add(
                    RawEntry(
                        id = "payout_${payout.id}",
                        dateMillis = payout.dateMillis,
                        title = parent?.let { "Claim Payout: ${it.purpose}" } ?: "Claim Payout",
                        subtitle = payout.notes.ifBlank { "Reimbursement credited" },
                        deltaPaise = payout.amountPaise,
                        sourceKind = PassbookSourceKind.CLAIM_PAYOUT
                    )
                )
            }
        }

        for (entry in ledgerEntries) {
            if (entry.didAdjustAccount &&
                entry.linkedAccountId == account.id &&
                (cutoff == null || entry.createdAtMillis >= cutoff)
            ) {
                val delta = if (entry.type == LedgerType.RECEIVABLE) -entry.totalAmountPaise else entry.totalAmountPaise
                val label = if (entry.type == LedgerType.RECEIVABLE) "Lent / Split: ${entry.partyName}" else "Borrowed: ${entry.partyName}"
                raw.add(
                    RawEntry(
                        id = "ledger_${entry.id}",
                        dateMillis = entry.createdAtMillis,
                        title = label,
                        subtitle = entry.notes.ifBlank { "Ledger entry" },
                        deltaPaise = delta,
                        sourceKind = PassbookSourceKind.LEDGER
                    )
                )
            }
        }

        for (s in ledgerSettlements) {
            if (s.accountId == account.id && (cutoff == null || s.dateMillis >= cutoff)) {
                val parent = entriesById[s.ledgerEntryId]
                val delta = if (parent?.type == LedgerType.PAYABLE) -s.amountPaise else s.amountPaise
                val label = when (parent?.type) {
                    LedgerType.RECEIVABLE -> "Received from ${parent.partyName}"
                    LedgerType.PAYABLE -> "Paid to ${parent.partyName}"
                    null -> "Ledger settlement"
                }
                raw.add(
                    RawEntry(
                        id = "lsettle_${s.id}",
                        dateMillis = s.dateMillis,
                        title = label,
                        subtitle = s.notes.ifBlank { "Ledger settlement" },
                        deltaPaise = delta,
                        sourceKind = PassbookSourceKind.LEDGER
                    )
                )
            }
        }

        for (inv in investments) {
            if (inv.deductedFromSource &&
                inv.sourceAccountId == account.id &&
                (cutoff == null || inv.investedDateMillis >= cutoff)
            ) {
                raw.add(
                    RawEntry(
                        id = "inv_in_${inv.id}",
                        dateMillis = inv.investedDateMillis,
                        title = "Invested: ${inv.assetName}",
                        subtitle = "${inv.dematName} • ${inv.assetType.label}",
                        deltaPaise = -inv.investedAmountPaise,
                        sourceKind = PassbookSourceKind.INVESTMENT
                    )
                )
            }
            val exitDate = inv.exitedDateMillis ?: 0L
            if (inv.status == InvestmentStatus.EXITED &&
                inv.settlementAccountId == account.id &&
                (cutoff == null || exitDate >= cutoff)
            ) {
                raw.add(
                    RawEntry(
                        id = "inv_out_${inv.id}",
                        dateMillis = exitDate,
                        title = "Investment Exit: ${inv.assetName}",
                        subtitle = "${inv.dematName} • Proceeds credited",
                        deltaPaise = inv.currentValuePaise,
                        sourceKind = PassbookSourceKind.INVESTMENT
                    )
                )
            }
        }

        val sortedAsc = raw.sortedBy { it.dateMillis }
        val totalDelta = sortedAsc.sumOf { it.deltaPaise }
        val startBalance = if (cutoff != null) {
            account.openingBalancePaise
        } else {
            account.balancePaise - totalDelta
        }

        val rows = mutableListOf<PassbookRow>()
        var running = startBalance
        rows.add(
            PassbookRow(
                id = "opening_${account.id}",
                dateMillis = cutoff ?: account.createdAtMillis,
                title = if (cutoff != null) "Opening Balance (As On Date)" else "Initial Starting Balance",
                subtitle = account.name,
                deltaPaise = startBalance,
                runningBalancePaise = running,
                sourceKind = PassbookSourceKind.OPENING
            )
        )

        for (item in sortedAsc) {
            running += item.deltaPaise
            rows.add(
                PassbookRow(
                    id = item.id,
                    dateMillis = item.dateMillis,
                    title = item.title,
                    subtitle = item.subtitle,
                    deltaPaise = item.deltaPaise,
                    runningBalancePaise = running,
                    sourceKind = item.sourceKind
                )
            )
        }

        return if (newestFirst) rows.reversed() else rows
    }
}
