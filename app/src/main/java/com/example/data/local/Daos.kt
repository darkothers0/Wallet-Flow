package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    suspend fun getAllOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Query("UPDATE accounts SET balancePaise = balancePaise + :deltaPaise WHERE id = :accountId")
    suspend fun adjustBalance(accountId: Long, deltaPaise: Long)

    @Delete
    suspend fun delete(account: AccountEntity)

    @Query("DELETE FROM accounts")
    suspend fun clearAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY isCustom ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY isCustom ASC, name ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface ReimbursementDao {
    @Query("SELECT * FROM reimbursements ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<ReimbursementEntity>>

    @Query("SELECT * FROM reimbursements ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<ReimbursementEntity>

    @Query("SELECT * FROM reimbursements WHERE id = :id")
    suspend fun getById(id: Long): ReimbursementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reimbursement: ReimbursementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reimbursements: List<ReimbursementEntity>)

    @Update
    suspend fun update(reimbursement: ReimbursementEntity)

    @Delete
    suspend fun delete(reimbursement: ReimbursementEntity)

    @Query("DELETE FROM reimbursements")
    suspend fun clearAll()
}

@Dao
interface ReimbursementPayoutDao {
    @Query("SELECT * FROM reimbursement_payouts ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<ReimbursementPayoutEntity>>

    @Query("SELECT * FROM reimbursement_payouts ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<ReimbursementPayoutEntity>

    @Query("SELECT * FROM reimbursement_payouts WHERE reimbursementId = :reimbursementId ORDER BY dateMillis DESC")
    suspend fun getForReimbursement(reimbursementId: Long): List<ReimbursementPayoutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(payout: ReimbursementPayoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(payouts: List<ReimbursementPayoutEntity>)

    @Query("DELETE FROM reimbursement_payouts WHERE reimbursementId = :reimbursementId")
    suspend fun deleteForReimbursement(reimbursementId: Long)

    @Query("DELETE FROM reimbursement_payouts")
    suspend fun clearAll()
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger_entries ORDER BY createdAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY createdAtMillis DESC, id DESC")
    suspend fun getAllOnce(): List<LedgerEntryEntity>

    @Query("SELECT * FROM ledger_entries WHERE id = :id")
    suspend fun getById(id: Long): LedgerEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LedgerEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Update
    suspend fun update(entry: LedgerEntryEntity)

    @Delete
    suspend fun delete(entry: LedgerEntryEntity)

    @Query("DELETE FROM ledger_entries")
    suspend fun clearAll()
}

@Dao
interface LedgerSettlementDao {
    @Query("SELECT * FROM ledger_settlements ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<LedgerSettlementEntity>>

    @Query("SELECT * FROM ledger_settlements ORDER BY dateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<LedgerSettlementEntity>

    @Query("SELECT * FROM ledger_settlements WHERE ledgerEntryId = :entryId ORDER BY dateMillis DESC")
    suspend fun getForEntry(entryId: Long): List<LedgerSettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(settlement: LedgerSettlementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(settlements: List<LedgerSettlementEntity>)

    @Delete
    suspend fun delete(settlement: LedgerSettlementEntity)

    @Query("DELETE FROM ledger_settlements WHERE ledgerEntryId = :entryId")
    suspend fun deleteForEntry(entryId: Long)

    @Query("DELETE FROM ledger_settlements")
    suspend fun clearAll()
}

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rules ORDER BY nextDueDateMillis ASC, id ASC")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules ORDER BY nextDueDateMillis ASC, id ASC")
    suspend fun getAllOnce(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND autoLog = 1 AND nextDueDateMillis <= :dueCutoffMillis")
    suspend fun getDueAutoRules(dueCutoffMillis: Long): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: RecurringRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<RecurringRuleEntity>)

    @Update
    suspend fun update(rule: RecurringRuleEntity)

    @Delete
    suspend fun delete(rule: RecurringRuleEntity)

    @Query("DELETE FROM recurring_rules")
    suspend fun clearAll()
}

@Dao
interface InvestmentDao {
    @Query("SELECT * FROM investments ORDER BY status ASC, investedDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments ORDER BY investedDateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<InvestmentEntity>

    @Query("SELECT * FROM investments WHERE id = :id")
    suspend fun getById(id: Long): InvestmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(investment: InvestmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(investments: List<InvestmentEntity>)

    @Update
    suspend fun update(investment: InvestmentEntity)

    @Delete
    suspend fun delete(investment: InvestmentEntity)

    @Query("DELETE FROM investments")
    suspend fun clearAll()
}

@Dao
interface VoiceShortcutDao {
    @Query("SELECT * FROM voice_shortcuts ORDER BY keyword ASC")
    fun observeAll(): Flow<List<VoiceShortcutEntity>>

    @Query("SELECT * FROM voice_shortcuts ORDER BY keyword ASC")
    suspend fun getAllOnce(): List<VoiceShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(shortcut: VoiceShortcutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(shortcuts: List<VoiceShortcutEntity>)

    @Delete
    suspend fun delete(shortcut: VoiceShortcutEntity)

    @Query("DELETE FROM voice_shortcuts")
    suspend fun clearAll()
}

@Dao
interface CapturedNotificationDao {
    @Query("SELECT * FROM captured_notifications ORDER BY capturedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<PendingCapturedNotificationEntity>>

    @Query("SELECT COUNT(*) FROM captured_notifications WHERE dedupeHash = :hash AND capturedAtMillis >= :sinceMillis")
    suspend fun countRecentByHash(hash: String, sinceMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PendingCapturedNotificationEntity): Long

    @Delete
    suspend fun delete(item: PendingCapturedNotificationEntity)

    @Query("DELETE FROM captured_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM captured_notifications")
    suspend fun clearAll()
}

@Dao
interface CardEmiDao {
    @Query("SELECT * FROM card_emis ORDER BY paidMonths >= totalMonths ASC, startDateMillis DESC, id DESC")
    fun observeAll(): Flow<List<CardEmiEntity>>

    @Query("SELECT * FROM card_emis ORDER BY startDateMillis DESC, id DESC")
    suspend fun getAllOnce(): List<CardEmiEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(emi: CardEmiEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(emis: List<CardEmiEntity>)

    @Update
    suspend fun update(emi: CardEmiEntity)

    @Delete
    suspend fun delete(emi: CardEmiEntity)

    @Query("DELETE FROM card_emis")
    suspend fun clearAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY savedAmountPaise >= targetAmountPaise ASC, id DESC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY id DESC")
    suspend fun getAllOnce(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<SavingsGoalEntity>)

    @Update
    suspend fun update(goal: SavingsGoalEntity)

    @Delete
    suspend fun delete(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals")
    suspend fun clearAll()
}

