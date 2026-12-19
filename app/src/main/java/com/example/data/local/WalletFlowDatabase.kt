package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        ReimbursementEntity::class,
        ReimbursementPayoutEntity::class,
        LedgerEntryEntity::class,
        LedgerSettlementEntity::class,
        RecurringRuleEntity::class,
        InvestmentEntity::class,
        VoiceShortcutEntity::class,
        PendingCapturedNotificationEntity::class,
        CardEmiEntity::class,
        SavingsGoalEntity::class
    ],
    version = 7,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class WalletFlowDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun reimbursementDao(): ReimbursementDao
    abstract fun reimbursementPayoutDao(): ReimbursementPayoutDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun ledgerSettlementDao(): LedgerSettlementDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun voiceShortcutDao(): VoiceShortcutDao
    abstract fun capturedNotificationDao(): CapturedNotificationDao
    abstract fun cardEmiDao(): CardEmiDao
    abstract fun savingsGoalDao(): SavingsGoalDao

    companion object {
        @Volatile
        private var INSTANCE: WalletFlowDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `investments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dematName` TEXT NOT NULL,
                        `assetName` TEXT NOT NULL,
                        `assetType` TEXT NOT NULL,
                        `investedAmountPaise` INTEGER NOT NULL,
                        `currentValuePaise` INTEGER NOT NULL,
                        `realizedProfitPaise` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `sourceAccountId` INTEGER,
                        `settlementAccountId` INTEGER,
                        `investedDateMillis` INTEGER NOT NULL,
                        `exitedDateMillis` INTEGER,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `openingBalancePaise` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `openingBalanceDateMillis` INTEGER")
                db.execSQL("ALTER TABLE `ledger_entries` ADD COLUMN `didAdjustAccount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `investments` ADD COLUMN `deductedFromSource` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `creditLimitPaise` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `billingCycleDay` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `dueDayOfMonth` INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `receiptPath` TEXT")
                db.execSQL("ALTER TABLE `reimbursements` ADD COLUMN `receiptPath` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `voice_shortcuts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `keyword` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `paymentMode` TEXT,
                        `accountId` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `captured_notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appLabel` TEXT NOT NULL,
                        `rawTitle` TEXT NOT NULL,
                        `rawText` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `suggestedAccountId` INTEGER,
                        `capturedAtMillis` INTEGER NOT NULL,
                        `dedupeHash` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestampMillis` ON `transactions` (`timestampMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reimbursements_dateMillis` ON `reimbursements` (`dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reimbursements_paidFromAccountId` ON `reimbursements` (`paidFromAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_notifications_dedupeHash_capturedAtMillis` ON `captured_notifications` (`dedupeHash`, `capturedAtMillis`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `card_emis` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cardAccountId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `totalPrincipalPaise` INTEGER NOT NULL,
                        `monthlyInstallmentPaise` INTEGER NOT NULL,
                        `totalMonths` INTEGER NOT NULL,
                        `paidMonths` INTEGER NOT NULL,
                        `startDateMillis` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_card_emis_cardAccountId` ON `card_emis` (`cardAccountId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetAmountPaise` INTEGER NOT NULL,
                        `savedAmountPaise` INTEGER NOT NULL,
                        `targetDateMillis` INTEGER,
                        `linkedAccountId` INTEGER,
                        `colorHex` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): WalletFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): WalletFlowDatabase {
            lateinit var database: WalletFlowDatabase
            database = Room.databaseBuilder(
                context,
                WalletFlowDatabase::class.java,
                "walletflow.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialDefaults(database)
                        }
                    }
                })
                .build()
            return database
        }

        suspend fun seedInitialDefaults(db: WalletFlowDatabase) {
            val accountDao = db.accountDao()
            if (accountDao.getAllOnce().isEmpty()) {
                accountDao.insertAll(
                    listOf(
                        AccountEntity(name = "HDFC Bank", type = AccountType.BANK, balancePaise = 0L),
                        AccountEntity(name = "Cash Wallet", type = AccountType.CASH, balancePaise = 0L)
                    )
                )
            }
            val categoryDao = db.categoryDao()
            if (categoryDao.getAllOnce().isEmpty()) {
                categoryDao.insertAll(defaultCategories())
            }
        }

        fun defaultCategories(): List<CategoryEntity> = listOf(
            CategoryEntity(name = "Food", isExpenseCategory = true, colorHex = 0xFFFF8A65L),
            CategoryEntity(name = "Transport", isExpenseCategory = true, colorHex = 0xFF60A5FAL),
            CategoryEntity(name = "Utilities", isExpenseCategory = true, colorHex = 0xFFFBBF24L),
            CategoryEntity(name = "Entertainment", isExpenseCategory = true, colorHex = 0xFFF472B6L),
            CategoryEntity(name = "Shopping", isExpenseCategory = true, colorHex = 0xFFC5C0F7L),
            CategoryEntity(name = "Transfer", isExpenseCategory = false, colorHex = 0xFF94A3B8L),
            CategoryEntity(name = "Salary", isExpenseCategory = false, colorHex = 0xFF4ADE80L),
            CategoryEntity(name = "Stipend", isExpenseCategory = false, colorHex = 0xFF34D399L),
            CategoryEntity(name = "Other", isExpenseCategory = true, colorHex = 0xFFA78BFAL)
        )
    }
}
