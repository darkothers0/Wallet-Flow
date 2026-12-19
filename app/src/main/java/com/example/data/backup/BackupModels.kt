package com.example.data.backup

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CardEmiEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.InvestmentAssetType
import com.example.data.local.InvestmentEntity
import com.example.data.local.InvestmentStatus
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType
import com.example.data.local.PaymentMode
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WalletFlowBackup(
    val schemaVersion: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val accounts: List<BackupAccount> = emptyList(),
    val categories: List<BackupCategory> = emptyList(),
    val transactions: List<BackupTransaction> = emptyList(),
    val reimbursements: List<BackupReimbursement> = emptyList(),
    val reimbursementPayouts: List<BackupReimbursementPayout> = emptyList(),
    val ledgerEntries: List<BackupLedgerEntry> = emptyList(),
    val ledgerSettlements: List<BackupLedgerSettlement> = emptyList(),
    val recurringRules: List<BackupRecurringRule> = emptyList(),
    val investments: List<BackupInvestment> = emptyList(),
    val voiceShortcuts: List<BackupVoiceShortcut> = emptyList(),
    val cardEmis: List<BackupCardEmi> = emptyList(),
    val savingsGoals: List<BackupSavingsGoal> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupAccount(
    val id: Long,
    val name: String,
    val type: String,
    val balancePaise: Long,
    val openingBalancePaise: Long = 0L,
    val openingBalanceDateMillis: Long? = null,
    val creditLimitPaise: Long = 0L,
    val billingCycleDay: Int = 1,
    val dueDayOfMonth: Int = 15,
    val createdAtMillis: Long
) {
    fun toEntity() = AccountEntity(
        id = id,
        name = name,
        type = AccountType.valueOf(type),
        balancePaise = balancePaise,
        openingBalancePaise = openingBalancePaise,
        openingBalanceDateMillis = openingBalanceDateMillis,
        creditLimitPaise = creditLimitPaise,
        billingCycleDay = billingCycleDay,
        dueDayOfMonth = dueDayOfMonth,
        createdAtMillis = createdAtMillis
    )

    companion object {
        fun from(e: AccountEntity) = BackupAccount(
            e.id, e.name, e.type.name, e.balancePaise,
            e.openingBalancePaise, e.openingBalanceDateMillis,
            e.creditLimitPaise, e.billingCycleDay, e.dueDayOfMonth,
            e.createdAtMillis
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupCategory(
    val id: Long,
    val name: String,
    val isExpenseCategory: Boolean,
    val isCustom: Boolean,
    val colorHex: Long,
    val monthlyBudgetPaise: Long?
) {
    fun toEntity() = CategoryEntity(
        id = id,
        name = name,
        isExpenseCategory = isExpenseCategory,
        isCustom = isCustom,
        colorHex = colorHex,
        monthlyBudgetPaise = monthlyBudgetPaise
    )

    companion object {
        fun from(e: CategoryEntity) = BackupCategory(
            e.id, e.name, e.isExpenseCategory, e.isCustom, e.colorHex, e.monthlyBudgetPaise
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupTransaction(
    val id: Long,
    val type: String,
    val amountPaise: Long,
    val purpose: String,
    val category: String,
    val paymentMode: String,
    val accountId: Long,
    val toAccountId: Long?,
    val timestampMillis: Long,
    val notes: String,
    val recurringRuleId: Long?,
    val receiptPath: String? = null
) {
    fun toEntity() = TransactionEntity(
        id = id,
        type = TransactionType.valueOf(type),
        amountPaise = amountPaise,
        purpose = purpose,
        category = category,
        paymentMode = PaymentMode.valueOf(paymentMode),
        accountId = accountId,
        toAccountId = toAccountId,
        timestampMillis = timestampMillis,
        notes = notes,
        recurringRuleId = recurringRuleId,
        receiptPath = receiptPath
    )

    companion object {
        fun from(e: TransactionEntity) = BackupTransaction(
            e.id, e.type.name, e.amountPaise, e.purpose, e.category,
            e.paymentMode.name, e.accountId, e.toAccountId, e.timestampMillis,
            e.notes, e.recurringRuleId, e.receiptPath
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupReimbursement(
    val id: Long,
    val purpose: String,
    val dateMillis: Long,
    val paidFromAccountId: Long,
    val actualPaidPaise: Long,
    val chargedToOfficePaise: Long,
    val settledAmountPaise: Long,
    val preferredSettlementAccountId: Long?,
    val notes: String,
    val receiptPath: String? = null
) {
    fun toEntity() = ReimbursementEntity(
        id = id,
        purpose = purpose,
        dateMillis = dateMillis,
        paidFromAccountId = paidFromAccountId,
        actualPaidPaise = actualPaidPaise,
        chargedToOfficePaise = chargedToOfficePaise,
        settledAmountPaise = settledAmountPaise,
        preferredSettlementAccountId = preferredSettlementAccountId,
        notes = notes,
        receiptPath = receiptPath
    )

    companion object {
        fun from(e: ReimbursementEntity) = BackupReimbursement(
            e.id, e.purpose, e.dateMillis, e.paidFromAccountId,
            e.actualPaidPaise, e.chargedToOfficePaise, e.settledAmountPaise,
            e.preferredSettlementAccountId, e.notes, e.receiptPath
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupReimbursementPayout(
    val id: Long,
    val reimbursementId: Long,
    val amountPaise: Long,
    val accountId: Long,
    val dateMillis: Long,
    val notes: String
) {
    fun toEntity() = ReimbursementPayoutEntity(
        id = id,
        reimbursementId = reimbursementId,
        amountPaise = amountPaise,
        accountId = accountId,
        dateMillis = dateMillis,
        notes = notes
    )

    companion object {
        fun from(e: ReimbursementPayoutEntity) = BackupReimbursementPayout(
            e.id, e.reimbursementId, e.amountPaise, e.accountId, e.dateMillis, e.notes
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupLedgerEntry(
    val id: Long,
    val type: String,
    val partyName: String,
    val totalAmountPaise: Long,
    val settledAmountPaise: Long,
    val dueDateMillis: Long?,
    val linkedAccountId: Long?,
    val didAdjustAccount: Boolean = false,
    val notes: String,
    val createdAtMillis: Long
) {
    fun toEntity() = LedgerEntryEntity(
        id = id,
        type = LedgerType.valueOf(type),
        partyName = partyName,
        totalAmountPaise = totalAmountPaise,
        settledAmountPaise = settledAmountPaise,
        dueDateMillis = dueDateMillis,
        linkedAccountId = linkedAccountId,
        didAdjustAccount = didAdjustAccount,
        notes = notes,
        createdAtMillis = createdAtMillis
    )

    companion object {
        fun from(e: LedgerEntryEntity) = BackupLedgerEntry(
            e.id, e.type.name, e.partyName, e.totalAmountPaise,
            e.settledAmountPaise, e.dueDateMillis, e.linkedAccountId, e.didAdjustAccount, e.notes, e.createdAtMillis
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupLedgerSettlement(
    val id: Long,
    val ledgerEntryId: Long,
    val amountPaise: Long,
    val accountId: Long,
    val dateMillis: Long,
    val notes: String
) {
    fun toEntity() = LedgerSettlementEntity(
        id = id,
        ledgerEntryId = ledgerEntryId,
        amountPaise = amountPaise,
        accountId = accountId,
        dateMillis = dateMillis,
        notes = notes
    )

    companion object {
        fun from(e: LedgerSettlementEntity) = BackupLedgerSettlement(
            e.id, e.ledgerEntryId, e.amountPaise, e.accountId, e.dateMillis, e.notes
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupRecurringRule(
    val id: Long,
    val title: String,
    val type: String,
    val amountPaise: Long,
    val category: String,
    val paymentMode: String,
    val accountId: Long,
    val frequency: String,
    val nextDueDateMillis: Long,
    val autoLog: Boolean,
    val isActive: Boolean
) {
    fun toEntity() = RecurringRuleEntity(
        id = id,
        title = title,
        type = TransactionType.valueOf(type),
        amountPaise = amountPaise,
        category = category,
        paymentMode = PaymentMode.valueOf(paymentMode),
        accountId = accountId,
        frequency = RecurringFrequency.valueOf(frequency),
        nextDueDateMillis = nextDueDateMillis,
        autoLog = autoLog,
        isActive = isActive
    )

    companion object {
        fun from(e: RecurringRuleEntity) = BackupRecurringRule(
            e.id, e.title, e.type.name, e.amountPaise, e.category,
            e.paymentMode.name, e.accountId, e.frequency.name, e.nextDueDateMillis, e.autoLog, e.isActive
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupInvestment(
    val id: Long,
    val dematName: String,
    val assetName: String,
    val assetType: String,
    val investedAmountPaise: Long,
    val currentValuePaise: Long,
    val realizedProfitPaise: Long,
    val status: String,
    val sourceAccountId: Long?,
    val deductedFromSource: Boolean = false,
    val settlementAccountId: Long?,
    val investedDateMillis: Long,
    val exitedDateMillis: Long?,
    val notes: String
) {
    fun toEntity() = InvestmentEntity(
        id = id,
        dematName = dematName,
        assetName = assetName,
        assetType = InvestmentAssetType.valueOf(assetType),
        investedAmountPaise = investedAmountPaise,
        currentValuePaise = currentValuePaise,
        realizedProfitPaise = realizedProfitPaise,
        status = InvestmentStatus.valueOf(status),
        sourceAccountId = sourceAccountId,
        deductedFromSource = deductedFromSource,
        settlementAccountId = settlementAccountId,
        investedDateMillis = investedDateMillis,
        exitedDateMillis = exitedDateMillis,
        notes = notes
    )

    companion object {
        fun from(e: InvestmentEntity) = BackupInvestment(
            e.id, e.dematName, e.assetName, e.assetType.name, e.investedAmountPaise,
            e.currentValuePaise, e.realizedProfitPaise, e.status.name,
            e.sourceAccountId, e.deductedFromSource, e.settlementAccountId, e.investedDateMillis, e.exitedDateMillis, e.notes
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupVoiceShortcut(
    val id: Long,
    val keyword: String,
    val category: String,
    val paymentMode: String? = null,
    val accountId: Long? = null
) {
    fun toEntity() = VoiceShortcutEntity(
        id = id,
        keyword = keyword,
        category = category,
        paymentMode = paymentMode?.let { runCatching { PaymentMode.valueOf(it) }.getOrNull() },
        accountId = accountId
    )

    companion object {
        fun from(e: VoiceShortcutEntity) = BackupVoiceShortcut(
            e.id, e.keyword, e.category, e.paymentMode?.name, e.accountId
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupCardEmi(
    val id: Long,
    val cardAccountId: Long,
    val title: String,
    val totalPrincipalPaise: Long,
    val monthlyInstallmentPaise: Long,
    val totalMonths: Int,
    val paidMonths: Int = 0,
    val startDateMillis: Long = System.currentTimeMillis(),
    val notes: String = ""
) {
    fun toEntity() = CardEmiEntity(
        id = id,
        cardAccountId = cardAccountId,
        title = title,
        totalPrincipalPaise = totalPrincipalPaise,
        monthlyInstallmentPaise = monthlyInstallmentPaise,
        totalMonths = totalMonths,
        paidMonths = paidMonths,
        startDateMillis = startDateMillis,
        notes = notes
    )

    companion object {
        fun from(e: CardEmiEntity) = BackupCardEmi(
            e.id, e.cardAccountId, e.title, e.totalPrincipalPaise,
            e.monthlyInstallmentPaise, e.totalMonths, e.paidMonths,
            e.startDateMillis, e.notes
        )
    }
}

@JsonClass(generateAdapter = true)
data class BackupSavingsGoal(
    val id: Long,
    val name: String,
    val targetAmountPaise: Long,
    val savedAmountPaise: Long = 0L,
    val targetDateMillis: Long? = null,
    val linkedAccountId: Long? = null,
    val colorHex: Long = 0xFF4ADE80L,
    val notes: String = ""
) {
    fun toEntity() = SavingsGoalEntity(
        id = id,
        name = name,
        targetAmountPaise = targetAmountPaise,
        savedAmountPaise = savedAmountPaise,
        targetDateMillis = targetDateMillis,
        linkedAccountId = linkedAccountId,
        colorHex = colorHex,
        notes = notes
    )

    companion object {
        fun from(e: SavingsGoalEntity) = BackupSavingsGoal(
            e.id, e.name, e.targetAmountPaise, e.savedAmountPaise,
            e.targetDateMillis, e.linkedAccountId, e.colorHex, e.notes
        )
    }
}

