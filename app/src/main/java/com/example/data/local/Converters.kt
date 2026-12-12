package com.example.data.local

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromAccountType(value: AccountType): String = value.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromPaymentMode(value: PaymentMode): String = value.name

    @TypeConverter
    fun toPaymentMode(value: String): PaymentMode = PaymentMode.valueOf(value)

    @TypeConverter
    fun fromRecurringFrequency(value: RecurringFrequency): String = value.name

    @TypeConverter
    fun toRecurringFrequency(value: String): RecurringFrequency = RecurringFrequency.valueOf(value)

    @TypeConverter
    fun fromLedgerType(value: LedgerType): String = value.name

    @TypeConverter
    fun toLedgerType(value: String): LedgerType = LedgerType.valueOf(value)

    @TypeConverter
    fun fromInvestmentAssetType(value: InvestmentAssetType): String = value.name

    @TypeConverter
    fun toInvestmentAssetType(value: String): InvestmentAssetType = InvestmentAssetType.valueOf(value)

    @TypeConverter
    fun fromInvestmentStatus(value: InvestmentStatus): String = value.name

    @TypeConverter
    fun toInvestmentStatus(value: String): InvestmentStatus = InvestmentStatus.valueOf(value)
}
