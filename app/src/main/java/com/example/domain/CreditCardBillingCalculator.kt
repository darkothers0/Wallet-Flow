package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.AccountEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.TransactionEntity
import java.util.Calendar

enum class CardDueUrgency {
    OVERDUE,
    DUE_SOON,
    WARNING,
    NORMAL,
    CLEARED
}

@Immutable
data class CardBillingSummary(
    val totalOutstandingPaise: Long,
    val lastStatementDateMillis: Long,
    val lastStatementDueDateMillis: Long,
    val nextStatementDateMillis: Long,
    val nextCycleDueDateMillis: Long,
    val billedAmountPaise: Long,
    val paymentsAfterStatementPaise: Long,
    val statementDueRemainingPaise: Long,
    val unbilledSpendPaise: Long,
    val isCurrentBillPaid: Boolean,
    val wasStatementCleared: Boolean,
    val isOverdue: Boolean,
    val activeDueDateMillis: Long,
    val daysUntilActiveDue: Int,
    val statusBadgeText: String,
    val urgency: CardDueUrgency
)

object CreditCardBillingCalculator {

    fun calculate(
        card: AccountEntity,
        accountsById: Map<Long, AccountEntity>,
        transactions: List<TransactionEntity>,
        reimbursements: List<ReimbursementEntity>,
        reimbursementPayouts: List<ReimbursementPayoutEntity>,
        ledgerEntries: List<LedgerEntryEntity>,
        ledgerSettlements: List<LedgerSettlementEntity>,
        investments: List<InvestmentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): CardBillingSummary {
        val billDay = card.billingCycleDay.coerceIn(1, 31)
        val dueDay = card.dueDayOfMonth.coerceIn(1, 31)
        val todayStart = DateTimeUtils.startOfDayMillis(nowMillis)
        val todayCal = Calendar.getInstance().apply { timeInMillis = todayStart }
        val baseYear = todayCal.get(Calendar.YEAR)
        val baseMonth = todayCal.get(Calendar.MONTH)

        val thisMonthBillMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, 0, billDay)
        val lastStatementOffset = if (todayStart < thisMonthBillMillis) -1 else 0
        val dueShift = if (dueDay <= billDay) 1 else 0

        val lastStatementDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset, billDay)
        val lastStatementEndMillis = DateTimeUtils.endOfDayMillis(lastStatementDateMillis)
        val lastStatementDueDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset + dueShift, dueDay)
        val nextStatementDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset + 1, billDay)
        val nextCycleDueDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset + 1 + dueShift, dueDay)

        val rows = PassbookBuilder.buildPassbook(
            account = card,
            accountsById = accountsById,
            transactions = transactions,
            reimbursements = reimbursements,
            reimbursementPayouts = reimbursementPayouts,
            ledgerEntries = ledgerEntries,
            ledgerSettlements = ledgerSettlements,
            investments = investments,
            newestFirst = false
        )

        val openingRow = rows.firstOrNull { it.sourceKind == PassbookSourceKind.OPENING }
        var statementClosingBalancePaise = openingRow?.runningBalancePaise ?: card.balancePaise
        var paymentsAfterStatementPaise = 0L

        for (row in rows) {
            if (row.sourceKind == PassbookSourceKind.OPENING) continue
            if (row.dateMillis <= lastStatementEndMillis) {
                statementClosingBalancePaise += row.deltaPaise
            } else if (row.deltaPaise > 0L) {
                paymentsAfterStatementPaise += row.deltaPaise
            }
        }

        val billedAmountPaise = (-statementClosingBalancePaise).coerceAtLeast(0L)
        val statementDueRemainingPaise = (billedAmountPaise - paymentsAfterStatementPaise).coerceAtLeast(0L)
        val totalOutstandingPaise = card.creditCardOutstandingPaise
        val unbilledSpendPaise = (totalOutstandingPaise - statementDueRemainingPaise).coerceAtLeast(0L)

        val isCurrentBillPaid = statementDueRemainingPaise == 0L
        val wasStatementCleared = isCurrentBillPaid && (billedAmountPaise > 0L || paymentsAfterStatementPaise > 0L)
        val daysUntilCurrentDue = DateTimeUtils.daysUntil(lastStatementDueDateMillis, nowMillis)
        val isOverdue = !isCurrentBillPaid && daysUntilCurrentDue < 0

        val activeDueDateMillis = if (isCurrentBillPaid) nextCycleDueDateMillis else lastStatementDueDateMillis
        val daysUntilActiveDue = DateTimeUtils.daysUntil(activeDueDateMillis, nowMillis)
        val activeDueShort = DateTimeUtils.formatDateShort(activeDueDateMillis)

        val urgency = when {
            isOverdue -> CardDueUrgency.OVERDUE
            isCurrentBillPaid && wasStatementCleared -> CardDueUrgency.CLEARED
            isCurrentBillPaid && totalOutstandingPaise == 0L -> CardDueUrgency.CLEARED
            isCurrentBillPaid -> CardDueUrgency.NORMAL
            daysUntilActiveDue <= 3 -> CardDueUrgency.DUE_SOON
            daysUntilActiveDue <= 7 -> CardDueUrgency.WARNING
            else -> CardDueUrgency.NORMAL
        }

        val statusBadgeText = when {
            isOverdue -> "Overdue ${-daysUntilActiveDue}d ($activeDueShort)"
            isCurrentBillPaid && wasStatementCleared -> "Paid • Next $activeDueShort"
            isCurrentBillPaid && totalOutstandingPaise == 0L -> "All clear • $activeDueShort"
            isCurrentBillPaid -> "Next due $activeDueShort (${daysUntilActiveDue}d)"
            daysUntilActiveDue == 0 -> "Due today ($activeDueShort)"
            daysUntilActiveDue == 1 -> "Due tomorrow ($activeDueShort)"
            else -> "Due in ${daysUntilActiveDue}d ($activeDueShort)"
        }

        return CardBillingSummary(
            totalOutstandingPaise = totalOutstandingPaise,
            lastStatementDateMillis = lastStatementDateMillis,
            lastStatementDueDateMillis = lastStatementDueDateMillis,
            nextStatementDateMillis = nextStatementDateMillis,
            nextCycleDueDateMillis = nextCycleDueDateMillis,
            billedAmountPaise = billedAmountPaise,
            paymentsAfterStatementPaise = paymentsAfterStatementPaise,
            statementDueRemainingPaise = statementDueRemainingPaise,
            unbilledSpendPaise = unbilledSpendPaise,
            isCurrentBillPaid = isCurrentBillPaid,
            wasStatementCleared = wasStatementCleared,
            isOverdue = isOverdue,
            activeDueDateMillis = activeDueDateMillis,
            daysUntilActiveDue = daysUntilActiveDue,
            statusBadgeText = statusBadgeText,
            urgency = urgency
        )
    }

    fun calculateHistory(
        card: AccountEntity,
        accountsById: Map<Long, AccountEntity>,
        transactions: List<TransactionEntity>,
        reimbursements: List<ReimbursementEntity>,
        reimbursementPayouts: List<ReimbursementPayoutEntity>,
        ledgerEntries: List<LedgerEntryEntity>,
        ledgerSettlements: List<LedgerSettlementEntity>,
        investments: List<InvestmentEntity>,
        cycles: Int = 6,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CardStatementCycle> {
        val billDay = card.billingCycleDay.coerceIn(1, 31)
        val dueDay = card.dueDayOfMonth.coerceIn(1, 31)
        val todayStart = DateTimeUtils.startOfDayMillis(nowMillis)
        val todayCal = Calendar.getInstance().apply { timeInMillis = todayStart }
        val baseYear = todayCal.get(Calendar.YEAR)
        val baseMonth = todayCal.get(Calendar.MONTH)

        val thisMonthBillMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, 0, billDay)
        val lastStatementOffset = if (todayStart < thisMonthBillMillis) -1 else 0
        val dueShift = if (dueDay <= billDay) 1 else 0
        val lastStatementDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset, billDay)

        val rows = PassbookBuilder.buildPassbook(
            account = card,
            accountsById = accountsById,
            transactions = transactions,
            reimbursements = reimbursements,
            reimbursementPayouts = reimbursementPayouts,
            ledgerEntries = ledgerEntries,
            ledgerSettlements = ledgerSettlements,
            investments = investments,
            newestFirst = false
        )
        val openingRow = rows.firstOrNull { it.sourceKind == PassbookSourceKind.OPENING }
        val openingBalancePaise = openingRow?.runningBalancePaise ?: card.balancePaise
        val nonOpeningRows = rows.filter { it.sourceKind != PassbookSourceKind.OPENING }

        val result = mutableListOf<CardStatementCycle>()

        // 1. Upcoming Unbilled Cycle
        val unbilledStartMillis = Calendar.getInstance().apply {
            timeInMillis = lastStatementDateMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val nextStatementDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset + 1, billDay)
        val nextDueDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, lastStatementOffset + 1 + dueShift, dueDay)
        val lastStatementEnd = DateTimeUtils.endOfDayMillis(lastStatementDateMillis)
        val nextStatementEnd = DateTimeUtils.endOfDayMillis(nextStatementDateMillis)
        val unbilledRows = nonOpeningRows.filter { it.dateMillis > lastStatementEnd && it.dateMillis <= nextStatementEnd }
        val unbilledCharges = unbilledRows.filter { it.deltaPaise < 0L }.sumOf { -it.deltaPaise }
        val unbilledCredits = unbilledRows.filter { it.deltaPaise > 0L }.sumOf { it.deltaPaise }

        result.add(
            CardStatementCycle(
                label = "Upcoming • ${DateTimeUtils.formatMonthShort(nextStatementDateMillis)}",
                cycleStartMillis = unbilledStartMillis,
                statementDateMillis = nextStatementDateMillis,
                dueDateMillis = nextDueDateMillis,
                billedAmountPaise = unbilledCharges,
                paymentsInCyclePaise = unbilledCredits,
                remainingDuePaise = (unbilledCharges - unbilledCredits).coerceAtLeast(0L),
                txCount = unbilledRows.size,
                isPaid = false,
                isUnbilled = true,
                isCurrent = false
            )
        )

        // 2. Current & Past Monthly Statement Cycles
        val safeCycles = cycles.coerceIn(1, 24)
        for (i in 0 until safeCycles) {
            val stmtOffset = lastStatementOffset - i
            val stmtDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, stmtOffset, billDay)
            val stmtEndMillis = DateTimeUtils.endOfDayMillis(stmtDateMillis)
            val prevStmtDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, stmtOffset - 1, billDay)
            val prevStmtEndMillis = DateTimeUtils.endOfDayMillis(prevStmtDateMillis)
            val cycleStartMillis = Calendar.getInstance().apply {
                timeInMillis = prevStmtDateMillis
                add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            val nextWindowEndMillis = if (i == 0) {
                Long.MAX_VALUE
            } else {
                DateTimeUtils.endOfDayMillis(
                    DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, stmtOffset + 1, billDay)
                )
            }
            val dueDateMillis = DateTimeUtils.monthDayStartMillis(baseYear, baseMonth, stmtOffset + dueShift, dueDay)

            var closingBalance = openingBalancePaise
            var paymentsAfter = 0L
            var txCount = 0
            for (row in nonOpeningRows) {
                if (row.dateMillis <= stmtEndMillis) {
                    closingBalance += row.deltaPaise
                    if (row.dateMillis > prevStmtEndMillis) {
                        txCount++
                    }
                } else if (row.dateMillis <= nextWindowEndMillis && row.deltaPaise > 0L) {
                    paymentsAfter += row.deltaPaise
                }
            }

            val billedPaise = (-closingBalance).coerceAtLeast(0L)
            val remainingPaise = (billedPaise - paymentsAfter).coerceAtLeast(0L)
            val isPaid = remainingPaise == 0L

            result.add(
                CardStatementCycle(
                    label = if (i == 0) {
                        "Current Bill • ${DateTimeUtils.formatMonthShort(stmtDateMillis)}"
                    } else {
                        DateTimeUtils.formatMonthShort(stmtDateMillis)
                    },
                    cycleStartMillis = cycleStartMillis,
                    statementDateMillis = stmtDateMillis,
                    dueDateMillis = dueDateMillis,
                    billedAmountPaise = billedPaise,
                    paymentsInCyclePaise = paymentsAfter,
                    remainingDuePaise = remainingPaise,
                    txCount = txCount,
                    isPaid = isPaid,
                    isUnbilled = false,
                    isCurrent = i == 0
                )
            )
        }
        return result
    }
}

@Immutable
data class CardStatementCycle(
    val label: String,
    val cycleStartMillis: Long,
    val statementDateMillis: Long,
    val dueDateMillis: Long,
    val billedAmountPaise: Long,
    val paymentsInCyclePaise: Long,
    val remainingDuePaise: Long,
    val txCount: Int,
    val isPaid: Boolean,
    val isUnbilled: Boolean,
    val isCurrent: Boolean
)
