package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AccountType {
    BANK,
    CASH,
    CREDIT_CARD
}

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class PaymentMode(val label: String) {
    UPI("UPI"),
    CARD("Card"),
    NET_BANKING("NetBanking"),
    CASH("Cash")
}

enum class RecurringFrequency(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

enum class LedgerType {
    RECEIVABLE,
    PAYABLE
}

enum class ReimbursementStatus(val label: String) {
    PENDING("Pending"),
    PARTIAL("Partial"),
    SETTLED("Settled")
}

@Immutable
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val balancePaise: Long = 0L,
    val openingBalancePaise: Long = 0L,
    val openingBalanceDateMillis: Long? = null,
    val creditLimitPaise: Long = 0L,
    val billingCycleDay: Int = 1,
    val dueDayOfMonth: Int = 15,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val isCreditCard: Boolean
        get() = type == AccountType.CREDIT_CARD

    val creditCardOutstandingPaise: Long
        get() = if (type == AccountType.CREDIT_CARD) (-balancePaise).coerceAtLeast(0L) else 0L

    val availableCreditPaise: Long
        get() = if (type == AccountType.CREDIT_CARD && creditLimitPaise > 0L) {
            (creditLimitPaise + balancePaise).coerceAtLeast(0L)
        } else 0L
}

@Immutable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isExpenseCategory: Boolean = true,
    val isCustom: Boolean = false,
    val colorHex: Long = 0xFFC5C0F7L,
    val monthlyBudgetPaise: Long? = null
)

@Immutable
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["accountId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val amountPaise: Long,
    val purpose: String,
    val category: String,
    val paymentMode: PaymentMode,
    val accountId: Long,
    val toAccountId: Long? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val notes: String = "",
    val recurringRuleId: Long? = null,
    val receiptPath: String? = null
)

@Immutable
@Entity(
    tableName = "reimbursements",
    indices = [
        Index(value = ["dateMillis"]),
        Index(value = ["paidFromAccountId"])
    ]
)
data class ReimbursementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purpose: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val paidFromAccountId: Long,
    val actualPaidPaise: Long,
    val chargedToOfficePaise: Long,
    val settledAmountPaise: Long = 0L,
    val preferredSettlementAccountId: Long? = null,
    val notes: String = "",
    val receiptPath: String? = null
) {
    val extraProfitPaise: Long
        get() = chargedToOfficePaise - actualPaidPaise

    val remainingPaise: Long
        get() = (chargedToOfficePaise - settledAmountPaise).coerceAtLeast(0L)

    val status: ReimbursementStatus
        get() = when {
            settledAmountPaise <= 0L -> ReimbursementStatus.PENDING
            settledAmountPaise < chargedToOfficePaise -> ReimbursementStatus.PARTIAL
            else -> ReimbursementStatus.SETTLED
        }
}

@Immutable
@Entity(tableName = "reimbursement_payouts")
data class ReimbursementPayoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reimbursementId: Long,
    val amountPaise: Long,
    val accountId: Long,
    val dateMillis: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Immutable
@Entity(tableName = "ledger_entries")
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: LedgerType,
    val partyName: String,
    val totalAmountPaise: Long,
    val settledAmountPaise: Long = 0L,
    val dueDateMillis: Long? = null,
    val linkedAccountId: Long? = null,
    val didAdjustAccount: Boolean = false,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val remainingPaise: Long
        get() = (totalAmountPaise - settledAmountPaise).coerceAtLeast(0L)

    val isSettled: Boolean
        get() = remainingPaise <= 0L
}

@Immutable
@Entity(tableName = "ledger_settlements")
data class LedgerSettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerEntryId: Long,
    val amountPaise: Long,
    val accountId: Long,
    val dateMillis: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Immutable
@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: TransactionType,
    val amountPaise: Long,
    val category: String,
    val paymentMode: PaymentMode,
    val accountId: Long,
    val frequency: RecurringFrequency,
    val nextDueDateMillis: Long,
    val autoLog: Boolean = false,
    val isActive: Boolean = true
)

enum class InvestmentAssetType(val label: String) {
    STOCK("Stock"),
    MUTUAL_FUND("Mutual Fund"),
    ETF("ETF"),
    IPO("IPO"),
    BOND("Bond"),
    OTHER("Other")
}

enum class InvestmentStatus(val label: String) {
    ACTIVE("Active"),
    EXITED("Exited")
}

@Immutable
@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dematName: String,
    val assetName: String,
    val assetType: InvestmentAssetType = InvestmentAssetType.STOCK,
    val investedAmountPaise: Long,
    val currentValuePaise: Long,
    val realizedProfitPaise: Long = 0L,
    val status: InvestmentStatus = InvestmentStatus.ACTIVE,
    val sourceAccountId: Long? = null,
    val deductedFromSource: Boolean = false,
    val settlementAccountId: Long? = null,
    val investedDateMillis: Long = System.currentTimeMillis(),
    val exitedDateMillis: Long? = null,
    val notes: String = ""
) {
    val unrealizedProfitPaise: Long
        get() = if (status == InvestmentStatus.ACTIVE) currentValuePaise - investedAmountPaise else 0L

    val effectiveProfitPaise: Long
        get() = if (status == InvestmentStatus.EXITED) realizedProfitPaise else unrealizedProfitPaise

    val returnPercent: Float
        get() = if (investedAmountPaise > 0L) {
            (effectiveProfitPaise.toFloat() / investedAmountPaise.toFloat()) * 100f
        } else 0f
}

@Immutable
@Entity(tableName = "voice_shortcuts")
data class VoiceShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val category: String,
    val paymentMode: PaymentMode? = null,
    val accountId: Long? = null
)

@Immutable
@Entity(
    tableName = "captured_notifications",
    indices = [
        Index(value = ["dedupeHash", "capturedAtMillis"])
    ]
)
data class PendingCapturedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val rawTitle: String,
    val rawText: String,
    val type: TransactionType,
    val amountPaise: Long,
    val purpose: String,
    val category: String,
    val paymentMode: PaymentMode,
    val suggestedAccountId: Long? = null,
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val dedupeHash: String
)

@Immutable
@Entity(
    tableName = "card_emis",
    indices = [
        Index(value = ["cardAccountId"])
    ]
)
data class CardEmiEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardAccountId: Long,
    val title: String,
    val totalPrincipalPaise: Long,
    val monthlyInstallmentPaise: Long,
    val totalMonths: Int,
    val paidMonths: Int = 0,
    val startDateMillis: Long = System.currentTimeMillis(),
    val notes: String = ""
) {
    val remainingMonths: Int
        get() = (totalMonths - paidMonths).coerceAtLeast(0)

    val remainingAmountPaise: Long
        get() = remainingMonths.toLong() * monthlyInstallmentPaise

    val isCompleted: Boolean
        get() = paidMonths >= totalMonths
}

@Immutable
@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmountPaise: Long,
    val savedAmountPaise: Long = 0L,
    val targetDateMillis: Long? = null,
    val linkedAccountId: Long? = null,
    val colorHex: Long = 0xFF4ADE80L,
    val notes: String = ""
) {
    val remainingPaise: Long
        get() = (targetAmountPaise - savedAmountPaise).coerceAtLeast(0L)

    val progressRatio: Float
        get() = if (targetAmountPaise > 0L) {
            (savedAmountPaise.toFloat() / targetAmountPaise.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isCompleted: Boolean
        get() = targetAmountPaise > 0L && savedAmountPaise >= targetAmountPaise
}

