package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.backup.BackupAccount
import com.example.data.backup.BackupCardEmi
import com.example.data.backup.BackupCategory
import com.example.data.backup.BackupInvestment
import com.example.data.backup.BackupLedgerEntry
import com.example.data.backup.BackupLedgerSettlement
import com.example.data.backup.BackupRecurringRule
import com.example.data.backup.BackupReimbursement
import com.example.data.backup.BackupReimbursementPayout
import com.example.data.backup.BackupSavingsGoal
import com.example.data.backup.BackupTransaction
import com.example.data.backup.BackupVoiceShortcut
import com.example.data.backup.WalletFlowBackup
import com.example.data.local.AccountEntity
import com.example.data.local.CardEmiEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.InvestmentEntity
import com.example.data.local.InvestmentStatus
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType
import com.example.data.local.PaymentMode
import com.example.data.local.PendingCapturedNotificationEntity
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.example.data.local.WalletFlowDatabase
import com.example.domain.DateTimeUtils
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import java.util.Calendar

class FinanceRepository(private val db: WalletFlowDatabase) {
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val reimbursementDao = db.reimbursementDao()
    private val reimbursementPayoutDao = db.reimbursementPayoutDao()
    private val ledgerDao = db.ledgerDao()
    private val ledgerSettlementDao = db.ledgerSettlementDao()
    private val recurringRuleDao = db.recurringRuleDao()
    private val investmentDao = db.investmentDao()
    private val voiceShortcutDao = db.voiceShortcutDao()
    private val capturedNotificationDao = db.capturedNotificationDao()
    private val cardEmiDao = db.cardEmiDao()
    private val savingsGoalDao = db.savingsGoalDao()

    private val moshi = Moshi.Builder().build()
    private val backupAdapter = moshi.adapter(WalletFlowBackup::class.java).indent("  ")

    val accountsFlow: Flow<List<AccountEntity>> = accountDao.observeAll()
    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val transactionsFlow: Flow<List<TransactionEntity>> = transactionDao.observeAll()
    val reimbursementsFlow: Flow<List<ReimbursementEntity>> = reimbursementDao.observeAll()
    val reimbursementPayoutsFlow: Flow<List<ReimbursementPayoutEntity>> = reimbursementPayoutDao.observeAll()
    val ledgerEntriesFlow: Flow<List<LedgerEntryEntity>> = ledgerDao.observeAll()
    val ledgerSettlementsFlow: Flow<List<LedgerSettlementEntity>> = ledgerSettlementDao.observeAll()
    val recurringRulesFlow: Flow<List<RecurringRuleEntity>> = recurringRuleDao.observeAll()
    val investmentsFlow: Flow<List<InvestmentEntity>> = investmentDao.observeAll()
    val voiceShortcutsFlow: Flow<List<VoiceShortcutEntity>> = voiceShortcutDao.observeAll()
    val capturedNotificationsFlow: Flow<List<PendingCapturedNotificationEntity>> = capturedNotificationDao.observeAll()
    val cardEmisFlow: Flow<List<CardEmiEntity>> = cardEmiDao.observeAll()
    val savingsGoalsFlow: Flow<List<SavingsGoalEntity>> = savingsGoalDao.observeAll()

    suspend fun getAccountsOnce(): List<AccountEntity> = accountDao.getAllOnce()
    suspend fun getCategoriesOnce(): List<CategoryEntity> = categoryDao.getAllOnce()
    suspend fun getVoiceShortcutsOnce(): List<VoiceShortcutEntity> = voiceShortcutDao.getAllOnce()

    // --- Accounts ---
    suspend fun addAccount(account: AccountEntity): Long = db.withTransaction {
        val normalized = if (account.openingBalanceDateMillis != null) {
            account.copy(
                openingBalanceDateMillis = DateTimeUtils.startOfDayMillis(account.openingBalanceDateMillis),
                balancePaise = account.openingBalancePaise
            )
        } else {
            account
        }
        accountDao.insert(normalized)
    }

    suspend fun updateAccount(account: AccountEntity) = db.withTransaction {
        val normalized = if (account.openingBalanceDateMillis != null) {
            val cutoffAccount = account.copy(
                openingBalanceDateMillis = DateTimeUtils.startOfDayMillis(account.openingBalanceDateMillis)
            )
            val recomputedBalance = computeBalanceFromOpeningDate(cutoffAccount)
            cutoffAccount.copy(balancePaise = recomputedBalance)
        } else {
            account
        }
        accountDao.update(normalized)
    }

    suspend fun deleteAccount(account: AccountEntity) = accountDao.delete(account)

    private suspend fun adjustAccountIfOnOrAfterOpeningDate(
        accountId: Long,
        deltaPaise: Long,
        entryDateMillis: Long
    ) {
        if (deltaPaise == 0L) return
        val acc = accountDao.getById(accountId) ?: return
        val cutoff = acc.openingBalanceDateMillis?.let { DateTimeUtils.startOfDayMillis(it) }
        if (cutoff == null || entryDateMillis >= cutoff) {
            accountDao.adjustBalance(accountId, deltaPaise)
        }
    }

    private suspend fun computeBalanceFromOpeningDate(account: AccountEntity): Long {
        val openingDate = account.openingBalanceDateMillis ?: return account.balancePaise
        val cutoff = DateTimeUtils.startOfDayMillis(openingDate)
        var running = account.openingBalancePaise

        for (tx in transactionDao.getAllOnce()) {
            if (tx.timestampMillis < cutoff) continue
            when (tx.type) {
                TransactionType.EXPENSE -> if (tx.accountId == account.id) running -= tx.amountPaise
                TransactionType.INCOME -> if (tx.accountId == account.id) running += tx.amountPaise
                TransactionType.TRANSFER -> {
                    if (tx.accountId == account.id) running -= tx.amountPaise
                    if (tx.toAccountId == account.id) running += tx.amountPaise
                }
            }
        }
        for (r in reimbursementDao.getAllOnce()) {
            if (r.dateMillis >= cutoff && r.paidFromAccountId == account.id) {
                running -= r.actualPaidPaise
            }
        }
        for (p in reimbursementPayoutDao.getAllOnce()) {
            if (p.dateMillis >= cutoff && p.accountId == account.id) {
                running += p.amountPaise
            }
        }
        val entriesById = ledgerDao.getAllOnce().associateBy { it.id }
        for (entry in entriesById.values) {
            if (entry.didAdjustAccount && entry.linkedAccountId == account.id && entry.createdAtMillis >= cutoff) {
                running += when (entry.type) {
                    LedgerType.RECEIVABLE -> -entry.totalAmountPaise
                    LedgerType.PAYABLE -> entry.totalAmountPaise
                }
            }
        }
        for (s in ledgerSettlementDao.getAllOnce()) {
            if (s.dateMillis >= cutoff && s.accountId == account.id) {
                val parent = entriesById[s.ledgerEntryId] ?: continue
                running += when (parent.type) {
                    LedgerType.RECEIVABLE -> s.amountPaise
                    LedgerType.PAYABLE -> -s.amountPaise
                }
            }
        }
        for (inv in investmentDao.getAllOnce()) {
            if (inv.deductedFromSource && inv.sourceAccountId == account.id && inv.investedDateMillis >= cutoff) {
                running -= inv.investedAmountPaise
            }
            if (inv.status == InvestmentStatus.EXITED &&
                inv.settlementAccountId == account.id &&
                (inv.exitedDateMillis ?: 0L) >= cutoff
            ) {
                running += inv.currentValuePaise
            }
        }
        return running
    }

    // --- Categories & Budgets ---
    suspend fun addCategory(category: CategoryEntity): Long = categoryDao.insert(category)

    suspend fun updateCategoryBudget(category: CategoryEntity, monthlyBudgetPaise: Long?) {
        categoryDao.update(category.copy(monthlyBudgetPaise = monthlyBudgetPaise))
    }

    suspend fun deleteCategory(category: CategoryEntity) = categoryDao.delete(category)

    // --- Transactions ---
    suspend fun addTransaction(tx: TransactionEntity): Long = db.withTransaction {
        val id = transactionDao.insert(tx)
        applyTransactionBalanceEffect(tx, multiplier = 1)
        id
    }

    suspend fun addTransactionsBatch(transactions: List<TransactionEntity>) = db.withTransaction {
        transactions.forEach { tx ->
            transactionDao.insert(tx)
            applyTransactionBalanceEffect(tx, multiplier = 1)
        }
    }

    suspend fun addSplitExpense(
        ownerExpense: TransactionEntity,
        friendReceivables: List<LedgerEntryEntity>
    ) = db.withTransaction {
        transactionDao.insert(ownerExpense)
        applyTransactionBalanceEffect(ownerExpense, multiplier = 1)
        friendReceivables.forEach { entry ->
            val persisted = entry.copy(didAdjustAccount = entry.linkedAccountId != null)
            ledgerDao.insert(persisted)
            if (entry.linkedAccountId != null) {
                adjustAccountIfOnOrAfterOpeningDate(
                    entry.linkedAccountId,
                    -entry.totalAmountPaise,
                    entry.createdAtMillis
                )
            }
        }
    }

    suspend fun updateTransaction(updated: TransactionEntity) = db.withTransaction {
        val existing = transactionDao.getById(updated.id)
        if (existing != null) {
            applyTransactionBalanceEffect(existing, multiplier = -1)
        }
        transactionDao.update(updated)
        applyTransactionBalanceEffect(updated, multiplier = 1)
    }

    suspend fun deleteTransaction(tx: TransactionEntity) = db.withTransaction {
        val existing = transactionDao.getById(tx.id) ?: tx
        applyTransactionBalanceEffect(existing, multiplier = -1)
        transactionDao.delete(existing)
    }

    private suspend fun applyTransactionBalanceEffect(tx: TransactionEntity, multiplier: Int) {
        val amount = tx.amountPaise * multiplier
        when (tx.type) {
            TransactionType.EXPENSE -> adjustAccountIfOnOrAfterOpeningDate(tx.accountId, -amount, tx.timestampMillis)
            TransactionType.INCOME -> adjustAccountIfOnOrAfterOpeningDate(tx.accountId, amount, tx.timestampMillis)
            TransactionType.TRANSFER -> {
                adjustAccountIfOnOrAfterOpeningDate(tx.accountId, -amount, tx.timestampMillis)
                tx.toAccountId?.let { targetId ->
                    adjustAccountIfOnOrAfterOpeningDate(targetId, amount, tx.timestampMillis)
                }
            }
        }
    }

    // --- Reimbursements ---
    suspend fun addReimbursement(reimbursement: ReimbursementEntity): Long = db.withTransaction {
        val id = reimbursementDao.insert(reimbursement)
        adjustAccountIfOnOrAfterOpeningDate(
            reimbursement.paidFromAccountId,
            -reimbursement.actualPaidPaise,
            reimbursement.dateMillis
        )
        id
    }

    suspend fun updateReimbursement(updated: ReimbursementEntity) = db.withTransaction {
        val old = reimbursementDao.getById(updated.id)
        if (old != null) {
            adjustAccountIfOnOrAfterOpeningDate(old.paidFromAccountId, old.actualPaidPaise, old.dateMillis)
        }
        val clamped = updated.copy(
            settledAmountPaise = updated.settledAmountPaise.coerceAtMost(updated.chargedToOfficePaise)
        )
        reimbursementDao.update(clamped)
        adjustAccountIfOnOrAfterOpeningDate(clamped.paidFromAccountId, -clamped.actualPaidPaise, clamped.dateMillis)
    }

    suspend fun deleteReimbursement(reimbursement: ReimbursementEntity) = db.withTransaction {
        val existing = reimbursementDao.getById(reimbursement.id) ?: reimbursement
        adjustAccountIfOnOrAfterOpeningDate(
            existing.paidFromAccountId,
            existing.actualPaidPaise,
            existing.dateMillis
        )
        val payouts = reimbursementPayoutDao.getForReimbursement(existing.id)
        payouts.forEach { payout ->
            adjustAccountIfOnOrAfterOpeningDate(payout.accountId, -payout.amountPaise, payout.dateMillis)
        }
        reimbursementPayoutDao.deleteForReimbursement(existing.id)
        reimbursementDao.delete(existing)
    }

    suspend fun settleReimbursement(
        reimbursementId: Long,
        amountPaise: Long,
        targetAccountId: Long,
        notes: String = ""
    ) = db.withTransaction {
        if (amountPaise <= 0L) return@withTransaction
        val item = reimbursementDao.getById(reimbursementId) ?: return@withTransaction
        val newSettled = (item.settledAmountPaise + amountPaise).coerceAtMost(item.chargedToOfficePaise)
        val appliedAmount = newSettled - item.settledAmountPaise
        if (appliedAmount <= 0L) return@withTransaction

        val now = System.currentTimeMillis()
        reimbursementDao.update(
            item.copy(
                settledAmountPaise = newSettled,
                preferredSettlementAccountId = targetAccountId
            )
        )
        reimbursementPayoutDao.insert(
            ReimbursementPayoutEntity(
                reimbursementId = item.id,
                amountPaise = appliedAmount,
                accountId = targetAccountId,
                dateMillis = now,
                notes = notes
            )
        )
        adjustAccountIfOnOrAfterOpeningDate(targetAccountId, appliedAmount, now)
    }

    suspend fun batchSettleReimbursements(
        reimbursementIds: List<Long>,
        targetAccountId: Long
    ) = db.withTransaction {
        var totalDeposited = 0L
        val now = System.currentTimeMillis()
        for (id in reimbursementIds) {
            val item = reimbursementDao.getById(id) ?: continue
            val remaining = item.remainingPaise
            if (remaining <= 0L) continue
            reimbursementDao.update(
                item.copy(
                    settledAmountPaise = item.chargedToOfficePaise,
                    preferredSettlementAccountId = targetAccountId
                )
            )
            reimbursementPayoutDao.insert(
                ReimbursementPayoutEntity(
                    reimbursementId = item.id,
                    amountPaise = remaining,
                    accountId = targetAccountId,
                    dateMillis = now,
                    notes = "Batch Settlement"
                )
            )
            totalDeposited += remaining
        }
        if (totalDeposited > 0L) {
            adjustAccountIfOnOrAfterOpeningDate(targetAccountId, totalDeposited, now)
        }
    }

    // --- Ledger (Receivables & Payables) ---
    suspend fun addLedgerEntry(
        entry: LedgerEntryEntity,
        adjustLinkedAccountNow: Boolean = false
    ): Long = db.withTransaction {
        val persisted = entry.copy(didAdjustAccount = adjustLinkedAccountNow && entry.linkedAccountId != null)
        val id = ledgerDao.insert(persisted)
        if (adjustLinkedAccountNow && entry.linkedAccountId != null) {
            val delta = when (entry.type) {
                LedgerType.RECEIVABLE -> -entry.totalAmountPaise // Lent money out
                LedgerType.PAYABLE -> entry.totalAmountPaise     // Borrowed money in
            }
            adjustAccountIfOnOrAfterOpeningDate(entry.linkedAccountId, delta, entry.createdAtMillis)
        }
        id
    }

    suspend fun updateLedgerEntry(entry: LedgerEntryEntity) = ledgerDao.update(entry)

    suspend fun deleteLedgerEntry(entry: LedgerEntryEntity) = db.withTransaction {
        ledgerSettlementDao.deleteForEntry(entry.id)
        ledgerDao.delete(entry)
    }

    suspend fun deleteLedgerSettlement(settlement: LedgerSettlementEntity) = db.withTransaction {
        val entry = ledgerDao.getById(settlement.ledgerEntryId)
        if (entry != null) {
            val updatedSettled = (entry.settledAmountPaise - settlement.amountPaise).coerceAtLeast(0L)
            ledgerDao.update(entry.copy(settledAmountPaise = updatedSettled))
            if (settlement.accountId > 0L) {
                val reverseDelta = when (entry.type) {
                    LedgerType.RECEIVABLE -> -settlement.amountPaise
                    LedgerType.PAYABLE -> settlement.amountPaise
                }
                adjustAccountIfOnOrAfterOpeningDate(settlement.accountId, reverseDelta, settlement.dateMillis)
            }
        }
        ledgerSettlementDao.delete(settlement)
    }

    suspend fun recordLedgerSettlement(
        entryId: Long,
        amountPaise: Long,
        accountId: Long,
        notes: String = "",
        dateMillis: Long = System.currentTimeMillis()
    ) = db.withTransaction {
        if (amountPaise <= 0L) return@withTransaction
        val entry = ledgerDao.getById(entryId) ?: return@withTransaction
        val newSettled = (entry.settledAmountPaise + amountPaise).coerceAtMost(entry.totalAmountPaise)
        val applied = newSettled - entry.settledAmountPaise
        if (applied <= 0L) return@withTransaction

        ledgerDao.update(entry.copy(settledAmountPaise = newSettled))
        ledgerSettlementDao.insert(
            LedgerSettlementEntity(
                ledgerEntryId = entry.id,
                amountPaise = applied,
                accountId = accountId,
                dateMillis = dateMillis,
                notes = notes.trim()
            )
        )
        if (accountId > 0L) {
            // Receivable settlement credits account; Payable settlement debits account
            val delta = when (entry.type) {
                LedgerType.RECEIVABLE -> applied
                LedgerType.PAYABLE -> -applied
            }
            adjustAccountIfOnOrAfterOpeningDate(accountId, delta, dateMillis)
        }
    }

    suspend fun recordPartyPaymentOrReceipt(
        partyName: String,
        isReceivedFromParty: Boolean,
        amountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long,
        notes: String = "",
        dueDateMillis: Long? = null
    ) = db.withTransaction {
        val cleanParty = partyName.trim()
        if (cleanParty.isBlank() || amountPaise <= 0L) return@withTransaction

        val targetSettlementType = if (isReceivedFromParty) LedgerType.RECEIVABLE else LedgerType.PAYABLE
        val overflowType = if (isReceivedFromParty) LedgerType.PAYABLE else LedgerType.RECEIVABLE
        val normalizedTargetKey = cleanParty.lowercase().replace(Regex("\\s+"), " ")

        val openEntries = ledgerDao.getAllOnce()
            .filter {
                it.type == targetSettlementType &&
                    !it.isSettled &&
                    it.partyName.trim().lowercase().replace(Regex("\\s+"), " ") == normalizedTargetKey
            }
            .sortedWith(compareBy<LedgerEntryEntity> { it.createdAtMillis }.thenBy { it.id })

        var remainingToApply = amountPaise
        val effectiveAccountId = if (adjustAccountNow && accountId != null && accountId > 0L) accountId else 0L
        val cleanNotes = notes.trim()

        for (entry in openEntries) {
            if (remainingToApply <= 0L) break
            val openAmt = entry.remainingPaise
            if (openAmt <= 0L) continue
            val apply = minOf(remainingToApply, openAmt)
            ledgerDao.update(entry.copy(settledAmountPaise = entry.settledAmountPaise + apply))
            ledgerSettlementDao.insert(
                LedgerSettlementEntity(
                    ledgerEntryId = entry.id,
                    amountPaise = apply,
                    accountId = effectiveAccountId,
                    dateMillis = dateMillis,
                    notes = cleanNotes.ifBlank {
                        if (isReceivedFromParty) "Received from $cleanParty" else "Paid to $cleanParty"
                    }
                )
            )
            if (effectiveAccountId > 0L) {
                val delta = if (isReceivedFromParty) apply else -apply
                adjustAccountIfOnOrAfterOpeningDate(effectiveAccountId, delta, dateMillis)
            }
            remainingToApply -= apply
        }

        if (remainingToApply > 0L) {
            val entryAccount = if (effectiveAccountId > 0L) effectiveAccountId else null
            ledgerDao.insert(
                LedgerEntryEntity(
                    type = overflowType,
                    partyName = cleanParty,
                    totalAmountPaise = remainingToApply,
                    dueDateMillis = dueDateMillis,
                    linkedAccountId = entryAccount,
                    didAdjustAccount = entryAccount != null,
                    notes = cleanNotes.ifBlank {
                        if (isReceivedFromParty) "Received from $cleanParty" else "Paid to $cleanParty"
                    },
                    createdAtMillis = dateMillis
                )
            )
            if (entryAccount != null) {
                val delta = if (overflowType == LedgerType.RECEIVABLE) -remainingToApply else remainingToApply
                adjustAccountIfOnOrAfterOpeningDate(entryAccount, delta, dateMillis)
            }
        }
    }

    suspend fun topUpLedgerEntry(
        entryId: Long,
        additionalAmountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long = System.currentTimeMillis()
    ) = db.withTransaction {
        if (additionalAmountPaise <= 0L) return@withTransaction
        val entry = ledgerDao.getById(entryId) ?: return@withTransaction
        ledgerDao.update(entry.copy(totalAmountPaise = entry.totalAmountPaise + additionalAmountPaise))
        if (adjustAccountNow && accountId != null) {
            val delta = when (entry.type) {
                LedgerType.RECEIVABLE -> -additionalAmountPaise
                LedgerType.PAYABLE -> additionalAmountPaise
            }
            adjustAccountIfOnOrAfterOpeningDate(accountId, delta, dateMillis)
        }
    }

    // --- Investments (Demat) ---
    suspend fun addInvestment(
        investment: InvestmentEntity,
        deductSourceAccountNow: Boolean
    ): Long = db.withTransaction {
        val persisted = investment.copy(deductedFromSource = deductSourceAccountNow && investment.sourceAccountId != null)
        val id = investmentDao.insert(persisted)
        if (deductSourceAccountNow && investment.sourceAccountId != null) {
            adjustAccountIfOnOrAfterOpeningDate(
                investment.sourceAccountId,
                -investment.investedAmountPaise,
                investment.investedDateMillis
            )
        }
        id
    }

    suspend fun updateInvestment(investment: InvestmentEntity) = investmentDao.update(investment)

    suspend fun exitInvestment(
        investmentId: Long,
        exitValuePaise: Long,
        creditAccountId: Long?
    ) = db.withTransaction {
        val item = investmentDao.getById(investmentId) ?: return@withTransaction
        val realized = exitValuePaise - item.investedAmountPaise
        val now = System.currentTimeMillis()
        investmentDao.update(
            item.copy(
                currentValuePaise = exitValuePaise,
                realizedProfitPaise = realized,
                status = InvestmentStatus.EXITED,
                settlementAccountId = creditAccountId,
                exitedDateMillis = now
            )
        )
        if (creditAccountId != null && exitValuePaise > 0L) {
            adjustAccountIfOnOrAfterOpeningDate(creditAccountId, exitValuePaise, now)
        }
    }

    suspend fun deleteInvestment(investment: InvestmentEntity) = investmentDao.delete(investment)

    // --- Voice Shortcuts ---
    suspend fun addVoiceShortcut(shortcut: VoiceShortcutEntity): Long = voiceShortcutDao.insert(shortcut)

    suspend fun deleteVoiceShortcut(shortcut: VoiceShortcutEntity) = voiceShortcutDao.delete(shortcut)

    // --- Captured Notifications (On-device Queue) ---
    suspend fun enqueueCapturedNotification(item: PendingCapturedNotificationEntity): Boolean = db.withTransaction {
        val recentDupes = capturedNotificationDao.countRecentByHash(
            hash = item.dedupeHash,
            sinceMillis = item.capturedAtMillis - 120_000L
        )
        if (recentDupes > 0) return@withTransaction false
        capturedNotificationDao.insert(item)
        true
    }

    suspend fun approveCapturedAsTransaction(captureId: Long, tx: TransactionEntity): Long = db.withTransaction {
        val id = transactionDao.insert(tx)
        applyTransactionBalanceEffect(tx, multiplier = 1)
        capturedNotificationDao.deleteById(captureId)
        id
    }

    suspend fun approveCapturedAsReimbursement(captureId: Long, claim: ReimbursementEntity): Long = db.withTransaction {
        val id = reimbursementDao.insert(claim)
        adjustAccountIfOnOrAfterOpeningDate(
            claim.paidFromAccountId,
            -claim.actualPaidPaise,
            claim.dateMillis
        )
        capturedNotificationDao.deleteById(captureId)
        id
    }

    suspend fun dismissCapturedNotification(item: PendingCapturedNotificationEntity) =
        capturedNotificationDao.delete(item)

    suspend fun clearAllCapturedNotifications() = capturedNotificationDao.clearAll()

    // --- Recurring Rules ---
    suspend fun addRecurringRule(rule: RecurringRuleEntity): Long = recurringRuleDao.insert(rule)

    suspend fun updateRecurringRule(rule: RecurringRuleEntity) = recurringRuleDao.update(rule)

    suspend fun deleteRecurringRule(rule: RecurringRuleEntity) = recurringRuleDao.delete(rule)

    suspend fun processDueAutoRecurringRules(): Int = db.withTransaction {
        val endOfToday = DateTimeUtils.endOfDayMillis(System.currentTimeMillis())
        val dueRules = recurringRuleDao.getDueAutoRules(endOfToday)
        var loggedCount = 0
        for (rule in dueRules) {
            var cursorDue = rule.nextDueDateMillis
            // Catch up at most 12 cycles if user was away for a while
            var safety = 0
            while (cursorDue <= endOfToday && safety < 12) {
                val tx = TransactionEntity(
                    type = rule.type,
                    amountPaise = rule.amountPaise,
                    purpose = rule.title,
                    category = rule.category,
                    paymentMode = rule.paymentMode,
                    accountId = rule.accountId,
                    timestampMillis = cursorDue,
                    notes = "Auto-logged recurring",
                    recurringRuleId = rule.id
                )
                transactionDao.insert(tx)
                applyTransactionBalanceEffect(tx, multiplier = 1)
                cursorDue = advanceDueDate(cursorDue, rule.frequency)
                loggedCount++
                safety++
            }
            recurringRuleDao.update(rule.copy(nextDueDateMillis = cursorDue))
        }
        loggedCount
    }

    suspend fun logManualRecurringRule(rule: RecurringRuleEntity) = db.withTransaction {
        val tx = TransactionEntity(
            type = rule.type,
            amountPaise = rule.amountPaise,
            purpose = rule.title,
            category = rule.category,
            paymentMode = rule.paymentMode,
            accountId = rule.accountId,
            timestampMillis = System.currentTimeMillis(),
            notes = "Logged from recurring reminder",
            recurringRuleId = rule.id
        )
        transactionDao.insert(tx)
        applyTransactionBalanceEffect(tx, multiplier = 1)
        val nextDue = advanceDueDate(rule.nextDueDateMillis, rule.frequency)
        recurringRuleDao.update(rule.copy(nextDueDateMillis = nextDue))
    }

    suspend fun skipManualRecurringRule(rule: RecurringRuleEntity) = db.withTransaction {
        val nextDue = advanceDueDate(rule.nextDueDateMillis, rule.frequency)
        recurringRuleDao.update(rule.copy(nextDueDateMillis = nextDue))
    }

    private fun advanceDueDate(currentMillis: Long, frequency: RecurringFrequency): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        when (frequency) {
            RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RecurringFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }

    // --- Card EMIs ---
    suspend fun addCardEmi(emi: CardEmiEntity): Long = cardEmiDao.insert(emi)

    suspend fun updateCardEmi(emi: CardEmiEntity) = cardEmiDao.update(emi)

    suspend fun deleteCardEmi(emi: CardEmiEntity) = cardEmiDao.delete(emi)

    suspend fun recordCardEmiInstallment(emi: CardEmiEntity, logAsCardExpense: Boolean): Boolean = db.withTransaction {
        if (emi.isCompleted) return@withTransaction false
        if (logAsCardExpense) {
            val tx = TransactionEntity(
                type = TransactionType.EXPENSE,
                amountPaise = emi.monthlyInstallmentPaise,
                purpose = "${emi.title} (EMI ${emi.paidMonths + 1}/${emi.totalMonths})",
                category = "Utilities",
                paymentMode = PaymentMode.CARD,
                accountId = emi.cardAccountId,
                timestampMillis = System.currentTimeMillis(),
                notes = if (emi.notes.isNotBlank()) "${emi.notes} #EMI" else "#EMI"
            )
            transactionDao.insert(tx)
            applyTransactionBalanceEffect(tx, multiplier = 1)
        }
        cardEmiDao.update(emi.copy(paidMonths = (emi.paidMonths + 1).coerceAtMost(emi.totalMonths)))
        true
    }

    // --- Savings Goals ---
    suspend fun addSavingsGoal(goal: SavingsGoalEntity): Long = savingsGoalDao.insert(goal)

    suspend fun updateSavingsGoal(goal: SavingsGoalEntity) = savingsGoalDao.update(goal)

    suspend fun deleteSavingsGoal(goal: SavingsGoalEntity) = savingsGoalDao.delete(goal)

    // --- Bulk Transaction Actions & Undo Restore ---
    suspend fun bulkUpdateTransactionCategory(txs: List<TransactionEntity>, newCategory: String) = db.withTransaction {
        for (tx in txs) {
            if (tx.id > 0L && tx.type != TransactionType.TRANSFER) {
                transactionDao.update(tx.copy(category = newCategory))
            }
        }
    }

    suspend fun bulkAppendTagToTransactions(txs: List<TransactionEntity>, normalizedTag: String) = db.withTransaction {
        val tagToken = if (normalizedTag.startsWith("#")) normalizedTag else "#$normalizedTag"
        for (tx in txs) {
            if (tx.id <= 0L) continue
            val existing = tx.notes.trim()
            if (existing.contains(tagToken, ignoreCase = true)) continue
            val updatedNotes = if (existing.isBlank()) tagToken else "$existing $tagToken"
            transactionDao.update(tx.copy(notes = updatedNotes))
        }
    }

    suspend fun bulkDeleteTransactions(txs: List<TransactionEntity>) = db.withTransaction {
        for (tx in txs) {
            if (tx.id <= 0L) continue
            val existing = transactionDao.getById(tx.id) ?: continue
            applyTransactionBalanceEffect(existing, multiplier = -1)
            transactionDao.delete(existing)
        }
    }

    suspend fun restoreTransactions(txs: List<TransactionEntity>) = db.withTransaction {
        for (tx in txs) {
            transactionDao.insert(tx)
            applyTransactionBalanceEffect(tx, multiplier = 1)
        }
    }

    suspend fun getPayoutsForReimbursementOnce(reimbursementId: Long): List<ReimbursementPayoutEntity> =
        reimbursementPayoutDao.getForReimbursement(reimbursementId)

    suspend fun restoreReimbursementWithPayouts(
        item: ReimbursementEntity,
        payouts: List<ReimbursementPayoutEntity>
    ) = db.withTransaction {
        reimbursementDao.insert(item)
        adjustAccountIfOnOrAfterOpeningDate(item.paidFromAccountId, -item.actualPaidPaise, item.dateMillis)
        for (payout in payouts) {
            reimbursementPayoutDao.insert(payout)
            adjustAccountIfOnOrAfterOpeningDate(payout.accountId, payout.amountPaise, payout.dateMillis)
        }
    }

    suspend fun getSettlementsForLedgerEntryOnce(entryId: Long): List<LedgerSettlementEntity> =
        ledgerSettlementDao.getForEntry(entryId)

    suspend fun restoreLedgerEntryWithSettlements(
        entry: LedgerEntryEntity,
        settlements: List<LedgerSettlementEntity>
    ) = db.withTransaction {
        ledgerDao.insert(entry)
        if (entry.didAdjustAccount && entry.linkedAccountId != null) {
            val delta = if (entry.type == LedgerType.RECEIVABLE) -entry.totalAmountPaise else entry.totalAmountPaise
            adjustAccountIfOnOrAfterOpeningDate(entry.linkedAccountId, delta, entry.createdAtMillis)
        }
        for (s in settlements) {
            ledgerSettlementDao.insert(s)
            val delta = if (entry.type == LedgerType.PAYABLE) -s.amountPaise else s.amountPaise
            adjustAccountIfOnOrAfterOpeningDate(s.accountId, delta, s.dateMillis)
        }
    }

    // --- Local JSON Backup & Restore ---
    suspend fun exportJsonBackup(): String {
        val backup = WalletFlowBackup(
            schemaVersion = 2,
            exportedAtMillis = System.currentTimeMillis(),
            accounts = accountDao.getAllOnce().map(BackupAccount::from),
            categories = categoryDao.getAllOnce().map(BackupCategory::from),
            transactions = transactionDao.getAllOnce().map(BackupTransaction::from),
            reimbursements = reimbursementDao.getAllOnce().map(BackupReimbursement::from),
            reimbursementPayouts = reimbursementPayoutDao.getAllOnce().map(BackupReimbursementPayout::from),
            ledgerEntries = ledgerDao.getAllOnce().map(BackupLedgerEntry::from),
            ledgerSettlements = ledgerSettlementDao.getAllOnce().map(BackupLedgerSettlement::from),
            recurringRules = recurringRuleDao.getAllOnce().map(BackupRecurringRule::from),
            investments = investmentDao.getAllOnce().map(BackupInvestment::from),
            voiceShortcuts = voiceShortcutDao.getAllOnce().map(BackupVoiceShortcut::from),
            cardEmis = cardEmiDao.getAllOnce().map(BackupCardEmi::from),
            savingsGoals = savingsGoalDao.getAllOnce().map(BackupSavingsGoal::from)
        )
        return backupAdapter.toJson(backup)
    }

    suspend fun importJsonBackup(jsonString: String): Result<String> = runCatching {
        val backup = backupAdapter.fromJson(jsonString)
            ?: throw IllegalArgumentException("Invalid WalletFlow backup file")
        db.withTransaction {
            savingsGoalDao.clearAll()
            cardEmiDao.clearAll()
            voiceShortcutDao.clearAll()
            investmentDao.clearAll()
            reimbursementPayoutDao.clearAll()
            reimbursementDao.clearAll()
            ledgerSettlementDao.clearAll()
            ledgerDao.clearAll()
            transactionDao.clearAll()
            recurringRuleDao.clearAll()
            categoryDao.clearAll()
            accountDao.clearAll()

            if (backup.accounts.isNotEmpty()) {
                accountDao.insertAll(backup.accounts.map { it.toEntity() })
            } else {
                WalletFlowDatabase.seedInitialDefaults(db)
            }
            if (backup.categories.isNotEmpty()) {
                categoryDao.insertAll(backup.categories.map { it.toEntity() })
            } else {
                categoryDao.insertAll(WalletFlowDatabase.defaultCategories())
            }
            if (backup.transactions.isNotEmpty()) {
                transactionDao.insertAll(backup.transactions.map { it.toEntity() })
            }
            if (backup.reimbursements.isNotEmpty()) {
                reimbursementDao.insertAll(backup.reimbursements.map { it.toEntity() })
            }
            if (backup.reimbursementPayouts.isNotEmpty()) {
                reimbursementPayoutDao.insertAll(backup.reimbursementPayouts.map { it.toEntity() })
            }
            if (backup.ledgerEntries.isNotEmpty()) {
                ledgerDao.insertAll(backup.ledgerEntries.map { it.toEntity() })
            }
            if (backup.ledgerSettlements.isNotEmpty()) {
                ledgerSettlementDao.insertAll(backup.ledgerSettlements.map { it.toEntity() })
            }
            if (backup.recurringRules.isNotEmpty()) {
                recurringRuleDao.insertAll(backup.recurringRules.map { it.toEntity() })
            }
            if (backup.investments.isNotEmpty()) {
                investmentDao.insertAll(backup.investments.map { it.toEntity() })
            }
            if (backup.voiceShortcuts.isNotEmpty()) {
                voiceShortcutDao.insertAll(backup.voiceShortcuts.map { it.toEntity() })
            }
            if (backup.cardEmis.isNotEmpty()) {
                cardEmiDao.insertAll(backup.cardEmis.map { it.toEntity() })
            }
            if (backup.savingsGoals.isNotEmpty()) {
                savingsGoalDao.insertAll(backup.savingsGoals.map { it.toEntity() })
            }
        }
        "Restored ${backup.accounts.size} accounts, ${backup.transactions.size} transactions, ${backup.investments.size} investments"
    }
}
