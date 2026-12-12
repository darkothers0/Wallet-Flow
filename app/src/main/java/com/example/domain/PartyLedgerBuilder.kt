package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType

enum class PartyRowKind(val label: String) {
    GAVE_RECEIVABLE("You Gave / Lent"),
    RECEIVED_PAYMENT("Received Payment"),
    TOOK_PAYABLE("You Took / Borrowed"),
    PAID_BACK("You Paid Back")
}

@Immutable
data class PartyLedgerRow(
    val rowKey: String,
    val dateMillis: Long,
    val kind: PartyRowKind,
    val amountPaise: Long,
    /** Positive increases receivable / decreases payable; negative increases payable / decreases receivable */
    val signedNetDeltaPaise: Long,
    val runningNetBalancePaise: Long,
    val notes: String,
    val accountId: Long?,
    val dueDateMillis: Long? = null,
    val isOverdue: Boolean = false,
    val entry: LedgerEntryEntity? = null,
    val settlement: LedgerSettlementEntity? = null
) {
    val isOutflowToParty: Boolean
        get() = kind == PartyRowKind.GAVE_RECEIVABLE || kind == PartyRowKind.PAID_BACK
}

@Immutable
data class PartyLedgerSummary(
    val partyKey: String,
    val partyName: String,
    val totalGivenPaise: Long,
    val totalReceivedPaise: Long,
    val receivableRemainingPaise: Long,
    val payableRemainingPaise: Long,
    /** > 0 means party owes user (Receivable); < 0 means user owes party (Payable) */
    val netBalancePaise: Long,
    val overdueCount: Int,
    val nextDueDateMillis: Long?,
    val latestActivityMillis: Long,
    val entries: List<LedgerEntryEntity>,
    val rowsChronological: List<PartyLedgerRow>
) {
    val isSettled: Boolean
        get() = netBalancePaise == 0L && receivableRemainingPaise == 0L && payableRemainingPaise == 0L
}

object PartyLedgerBuilder {

    fun normalizePartyKey(name: String): String =
        name.trim().lowercase().replace(Regex("\\s+"), " ")

    fun buildPartySummaries(
        entries: List<LedgerEntryEntity>,
        settlements: List<LedgerSettlementEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PartyLedgerSummary> {
        if (entries.isEmpty()) return emptyList()

        val settlementsByEntry = settlements.groupBy { it.ledgerEntryId }
        val entriesByParty = entries.groupBy { normalizePartyKey(it.partyName) }

        return entriesByParty.mapNotNull { (key, partyEntries) ->
            val displayName = partyEntries
                .sortedByDescending { it.createdAtMillis }
                .firstOrNull { it.partyName.isNotBlank() }
                ?.partyName
                ?.trim()
                ?: return@mapNotNull null

            val rawItems = mutableListOf<RawPartyItem>()
            var totalGiven = 0L
            var totalReceived = 0L
            var recvRemaining = 0L
            var payRemaining = 0L
            var overdueCount = 0
            var nextDue: Long? = null
            var latestActivity = 0L

            for (entry in partyEntries) {
                if (entry.createdAtMillis > latestActivity) {
                    latestActivity = entry.createdAtMillis
                }
                val entryIsOverdue = !entry.isSettled && DateTimeUtils.isOverdue(entry.dueDateMillis, nowMillis)
                if (entryIsOverdue) overdueCount++
                if (!entry.isSettled && entry.dueDateMillis != null) {
                    if (nextDue == null || entry.dueDateMillis < nextDue) {
                        nextDue = entry.dueDateMillis
                    }
                }

                when (entry.type) {
                    LedgerType.RECEIVABLE -> {
                        recvRemaining += entry.remainingPaise
                        totalGiven += entry.totalAmountPaise
                        rawItems.add(
                            RawPartyItem(
                                rowKey = "entry_${entry.id}",
                                dateMillis = entry.createdAtMillis,
                                sortTieBreaker = 0,
                                sourceId = entry.id,
                                kind = PartyRowKind.GAVE_RECEIVABLE,
                                amountPaise = entry.totalAmountPaise,
                                signedNetDeltaPaise = entry.totalAmountPaise,
                                notes = entry.notes,
                                accountId = entry.linkedAccountId?.takeIf { entry.didAdjustAccount },
                                dueDateMillis = entry.dueDateMillis,
                                isOverdue = entryIsOverdue,
                                entry = entry,
                                settlement = null
                            )
                        )
                    }
                    LedgerType.PAYABLE -> {
                        payRemaining += entry.remainingPaise
                        totalReceived += entry.totalAmountPaise
                        rawItems.add(
                            RawPartyItem(
                                rowKey = "entry_${entry.id}",
                                dateMillis = entry.createdAtMillis,
                                sortTieBreaker = 0,
                                sourceId = entry.id,
                                kind = PartyRowKind.TOOK_PAYABLE,
                                amountPaise = entry.totalAmountPaise,
                                signedNetDeltaPaise = -entry.totalAmountPaise,
                                notes = entry.notes,
                                accountId = entry.linkedAccountId?.takeIf { entry.didAdjustAccount },
                                dueDateMillis = entry.dueDateMillis,
                                isOverdue = entryIsOverdue,
                                entry = entry,
                                settlement = null
                            )
                        )
                    }
                }

                val entrySettlements = settlementsByEntry[entry.id].orEmpty()
                for (s in entrySettlements) {
                    if (s.dateMillis > latestActivity) {
                        latestActivity = s.dateMillis
                    }
                    if (entry.type == LedgerType.RECEIVABLE) {
                        totalReceived += s.amountPaise
                        rawItems.add(
                            RawPartyItem(
                                rowKey = "settle_${s.id}",
                                dateMillis = s.dateMillis,
                                sortTieBreaker = 1,
                                sourceId = s.id,
                                kind = PartyRowKind.RECEIVED_PAYMENT,
                                amountPaise = s.amountPaise,
                                signedNetDeltaPaise = -s.amountPaise,
                                notes = s.notes,
                                accountId = s.accountId.takeIf { it > 0L },
                                dueDateMillis = null,
                                isOverdue = false,
                                entry = entry,
                                settlement = s
                            )
                        )
                    } else {
                        totalGiven += s.amountPaise
                        rawItems.add(
                            RawPartyItem(
                                rowKey = "settle_${s.id}",
                                dateMillis = s.dateMillis,
                                sortTieBreaker = 1,
                                sourceId = s.id,
                                kind = PartyRowKind.PAID_BACK,
                                amountPaise = s.amountPaise,
                                signedNetDeltaPaise = s.amountPaise,
                                notes = s.notes,
                                accountId = s.accountId.takeIf { it > 0L },
                                dueDateMillis = null,
                                isOverdue = false,
                                entry = entry,
                                settlement = s
                            )
                        )
                    }
                }
            }

            val sortedChronological = rawItems.sortedWith(
                compareBy<RawPartyItem> { it.dateMillis }
                    .thenBy { it.sortTieBreaker }
                    .thenBy { it.sourceId }
            )
            var running = 0L
            val rowsWithBalance = sortedChronological.map { item ->
                running += item.signedNetDeltaPaise
                PartyLedgerRow(
                    rowKey = item.rowKey,
                    dateMillis = item.dateMillis,
                    kind = item.kind,
                    amountPaise = item.amountPaise,
                    signedNetDeltaPaise = item.signedNetDeltaPaise,
                    runningNetBalancePaise = running,
                    notes = item.notes,
                    accountId = item.accountId,
                    dueDateMillis = item.dueDateMillis,
                    isOverdue = item.isOverdue,
                    entry = item.entry,
                    settlement = item.settlement
                )
            }

            PartyLedgerSummary(
                partyKey = key,
                partyName = displayName,
                totalGivenPaise = totalGiven,
                totalReceivedPaise = totalReceived,
                receivableRemainingPaise = recvRemaining,
                payableRemainingPaise = payRemaining,
                netBalancePaise = recvRemaining - payRemaining,
                overdueCount = overdueCount,
                nextDueDateMillis = nextDue,
                latestActivityMillis = latestActivity,
                entries = partyEntries,
                rowsChronological = rowsWithBalance
            )
        }.sortedWith(
            compareByDescending<PartyLedgerSummary> { it.netBalancePaise != 0L }
                .thenByDescending { it.latestActivityMillis }
                .thenBy { it.partyName.lowercase() }
        )
    }

    private data class RawPartyItem(
        val rowKey: String,
        val dateMillis: Long,
        val sortTieBreaker: Int,
        val sourceId: Long,
        val kind: PartyRowKind,
        val amountPaise: Long,
        val signedNetDeltaPaise: Long,
        val notes: String,
        val accountId: Long?,
        val dueDateMillis: Long?,
        val isOverdue: Boolean,
        val entry: LedgerEntryEntity?,
        val settlement: LedgerSettlementEntity?
    )
}
