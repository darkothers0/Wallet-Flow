package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerType
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.util.Calendar

@Immutable
data class TagSummary(
    val tag: String,
    val totalSpendPaise: Long,
    val count: Int
)

object TagUtils {
    private val hashtagRegex = Regex("""#([A-Za-z0-9_]+)""")

    fun extractTags(notes: String): List<String> {
        if (notes.isBlank()) return emptyList()
        return hashtagRegex.findAll(notes)
            .map { it.groupValues[1] }
            .distinctBy { it.lowercase() }
            .toList()
    }

    fun buildTagSummaries(txs: List<TransactionEntity>): List<TagSummary> {
        val spendByKey = LinkedHashMap<String, Pair<String, Long>>()
        val countByKey = HashMap<String, Int>()
        for (tx in txs) {
            if (tx.type == TransactionType.TRANSFER) continue
            val tags = extractTags(tx.notes)
            for (tag in tags) {
                val key = tag.lowercase()
                val existing = spendByKey[key]
                val delta = if (tx.type == TransactionType.EXPENSE) tx.amountPaise else 0L
                if (existing == null) {
                    spendByKey[key] = tag to delta
                } else {
                    spendByKey[key] = existing.first to (existing.second + delta)
                }
                countByKey[key] = (countByKey[key] ?: 0) + 1
            }
        }
        return spendByKey.entries.map { (key, pair) ->
            TagSummary(
                tag = pair.first,
                totalSpendPaise = pair.second,
                count = countByKey[key] ?: 0
            )
        }.sortedWith(compareByDescending<TagSummary> { it.totalSpendPaise }.thenByDescending { it.count })
    }

    fun allUniqueTags(txs: List<TransactionEntity>): List<String> {
        val map = LinkedHashMap<String, String>()
        for (tx in txs) {
            for (tag in extractTags(tx.notes)) {
                val key = tag.lowercase()
                if (!map.containsKey(key)) map[key] = tag
            }
        }
        return map.values.sortedBy { it.lowercase() }
    }
}

@Immutable
data class CategoryDelta(
    val categoryName: String,
    val currentPaise: Long,
    val previousPaise: Long,
    val deltaPaise: Long
)

@Immutable
data class MonthOverMonthSummary(
    val currentMonthLabel: String,
    val previousMonthLabel: String,
    val currentIncomePaise: Long,
    val previousIncomePaise: Long,
    val currentExpensePaise: Long,
    val previousExpensePaise: Long,
    val expenseDeltaPaise: Long,
    val expenseDeltaPercent: Float?,
    val savingsDeltaPaise: Long,
    val topCategoryDeltas: List<CategoryDelta>
)

object MonthOverMonthBuilder {
    fun build(
        txs: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthOverMonthSummary {
        val curRange = DateTimeUtils.currentMonthRange(nowMillis)
        val prevCal = Calendar.getInstance().apply {
            timeInMillis = curRange.startMillis
            add(Calendar.MONTH, -1)
        }
        val prevRange = DateTimeUtils.currentMonthRange(prevCal.timeInMillis)

        var curIncome = 0L
        var prevIncome = 0L
        var curExpense = 0L
        var prevExpense = 0L
        val curCat = HashMap<String, Long>()
        val prevCat = HashMap<String, Long>()

        for (tx in txs) {
            when (tx.timestampMillis) {
                in curRange.startMillis..curRange.endMillis -> {
                    when (tx.type) {
                        TransactionType.INCOME -> curIncome += tx.amountPaise
                        TransactionType.EXPENSE -> {
                            curExpense += tx.amountPaise
                            curCat[tx.category] = (curCat[tx.category] ?: 0L) + tx.amountPaise
                        }
                        TransactionType.TRANSFER -> Unit
                    }
                }
                in prevRange.startMillis..prevRange.endMillis -> {
                    when (tx.type) {
                        TransactionType.INCOME -> prevIncome += tx.amountPaise
                        TransactionType.EXPENSE -> {
                            prevExpense += tx.amountPaise
                            prevCat[tx.category] = (prevCat[tx.category] ?: 0L) + tx.amountPaise
                        }
                        TransactionType.TRANSFER -> Unit
                    }
                }
            }
        }

        val allCats = (curCat.keys + prevCat.keys)
        val topDeltas = allCats.map { cat ->
            val c = curCat[cat] ?: 0L
            val p = prevCat[cat] ?: 0L
            CategoryDelta(
                categoryName = cat,
                currentPaise = c,
                previousPaise = p,
                deltaPaise = c - p
            )
        }
            .filter { it.deltaPaise != 0L }
            .sortedByDescending { kotlin.math.abs(it.deltaPaise) }
            .take(4)

        val expDelta = curExpense - prevExpense
        val expDeltaPct = if (prevExpense > 0L) {
            (expDelta.toFloat() / prevExpense.toFloat()) * 100f
        } else null
        val curSavings = curIncome - curExpense
        val prevSavings = prevIncome - prevExpense

        return MonthOverMonthSummary(
            currentMonthLabel = DateTimeUtils.formatMonthShort(curRange.startMillis),
            previousMonthLabel = DateTimeUtils.formatMonthShort(prevRange.startMillis),
            currentIncomePaise = curIncome,
            previousIncomePaise = prevIncome,
            currentExpensePaise = curExpense,
            previousExpensePaise = prevExpense,
            expenseDeltaPaise = expDelta,
            expenseDeltaPercent = expDeltaPct,
            savingsDeltaPaise = curSavings - prevSavings,
            topCategoryDeltas = topDeltas
        )
    }
}

enum class ForecastItemKind(val label: String) {
    RECURRING("Recurring"),
    CARD_DUE("Card Bill"),
    LEDGER("Ledger")
}

@Immutable
data class ForecastItem(
    val id: String,
    val title: String,
    val dueDateMillis: Long,
    val amountPaise: Long,
    val isInflow: Boolean,
    val kind: ForecastItemKind
)

@Immutable
data class CashflowForecastSummary(
    val currentLiquidPaise: Long = 0L,
    val expectedInflowsPaise: Long = 0L,
    val expectedOutflowsPaise: Long = 0L,
    val projectedEndLiquidPaise: Long = 0L,
    val items: List<ForecastItem> = emptyList()
)

object CashflowForecastBuilder {
    fun build30DayForecast(
        accounts: List<AccountEntity>,
        recurringRules: List<RecurringRuleEntity>,
        ledgerEntries: List<LedgerEntryEntity>,
        billingByCardId: Map<Long, CardBillingSummary>,
        nowMillis: Long = System.currentTimeMillis()
    ): CashflowForecastSummary {
        val startToday = DateTimeUtils.startOfDayMillis(nowMillis)
        val horizonEnd = startToday + 30L * 86_400_000L + 86_399_999L

        val liquidCash = accounts
            .filter { it.type == AccountType.BANK || it.type == AccountType.CASH }
            .sumOf { it.balancePaise }

        val items = mutableListOf<ForecastItem>()

        // 1. Recurring rules (project occurrences within next 30 days)
        for (rule in recurringRules) {
            if (!rule.isActive || rule.type == TransactionType.TRANSFER) continue
            var cursor = rule.nextDueDateMillis
            var safety = 0
            while (cursor <= horizonEnd && safety < 5) {
                if (cursor >= startToday || safety == 0) {
                    val effectiveDue = cursor.coerceAtLeast(startToday)
                    items.add(
                        ForecastItem(
                            id = "rec_${rule.id}_$safety",
                            title = rule.title,
                            dueDateMillis = effectiveDue,
                            amountPaise = rule.amountPaise,
                            isInflow = rule.type == TransactionType.INCOME,
                            kind = ForecastItemKind.RECURRING
                        )
                    )
                }
                val cal = Calendar.getInstance().apply { timeInMillis = cursor }
                when (rule.frequency) {
                    RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                    RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
                    RecurringFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
                }
                cursor = cal.timeInMillis
                safety++
            }
        }

        // 2. Credit card dues (unpaid billed due or upcoming unbilled due if inside 30d)
        for (card in accounts) {
            if (!card.isCreditCard) continue
            val billing = billingByCardId[card.id] ?: continue
            if (billing.statementDueRemainingPaise > 0L && billing.lastStatementDueDateMillis <= horizonEnd) {
                items.add(
                    ForecastItem(
                        id = "cc_billed_${card.id}",
                        title = "${card.name} (Billed Due)",
                        dueDateMillis = billing.lastStatementDueDateMillis.coerceAtLeast(startToday),
                        amountPaise = billing.statementDueRemainingPaise,
                        isInflow = false,
                        kind = ForecastItemKind.CARD_DUE
                    )
                )
            } else if (billing.unbilledSpendPaise > 0L && billing.nextCycleDueDateMillis in startToday..horizonEnd) {
                items.add(
                    ForecastItem(
                        id = "cc_unbilled_${card.id}",
                        title = "${card.name} (Upcoming Bill)",
                        dueDateMillis = billing.nextCycleDueDateMillis,
                        amountPaise = billing.unbilledSpendPaise,
                        isInflow = false,
                        kind = ForecastItemKind.CARD_DUE
                    )
                )
            }
        }

        // 3. Open ledger entries with due dates inside next 30 days
        for (entry in ledgerEntries) {
            if (entry.isSettled) continue
            val due = entry.dueDateMillis ?: continue
            if (due <= horizonEnd) {
                items.add(
                    ForecastItem(
                        id = "led_${entry.id}",
                        title = if (entry.type == LedgerType.RECEIVABLE) "From ${entry.partyName}" else "To ${entry.partyName}",
                        dueDateMillis = due.coerceAtLeast(startToday),
                        amountPaise = entry.remainingPaise,
                        isInflow = entry.type == LedgerType.RECEIVABLE,
                        kind = ForecastItemKind.LEDGER
                    )
                )
            }
        }

        val sorted = items.sortedBy { it.dueDateMillis }
        val inflows = sorted.filter { it.isInflow }.sumOf { it.amountPaise }
        val outflows = sorted.filter { !it.isInflow }.sumOf { it.amountPaise }

        return CashflowForecastSummary(
            currentLiquidPaise = liquidCash,
            expectedInflowsPaise = inflows,
            expectedOutflowsPaise = outflows,
            projectedEndLiquidPaise = liquidCash + inflows - outflows,
            items = sorted
        )
    }
}
