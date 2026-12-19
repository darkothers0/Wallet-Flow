package com.example

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerSettlementEntity
import com.example.data.local.LedgerType
import com.example.data.local.PaymentMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.example.domain.BankNotificationParser
import com.example.domain.CsvImporter
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.PartyLedgerBuilder
import com.example.domain.PartyRowKind
import com.example.domain.PassbookBuilder
import com.example.domain.PassbookSourceKind
import com.example.domain.TimeWindow
import com.example.domain.VoiceEntryType
import com.example.domain.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WalletFlowUnitTest {

    @Test
    fun `indian rupee formatting and masking`() {
        assertEquals("₹1,50,000", CurrencyFormatter.formatInr(15000000L))
        assertEquals("₹12,345.50", CurrencyFormatter.formatInr(1234550L))
        assertEquals("-₹250", CurrencyFormatter.formatInr(-25000L))
        assertEquals("+₹5,000", CurrencyFormatter.formatInr(500000L, showPlus = true))
        assertEquals("₹•••••", CurrencyFormatter.formatInr(15000000L, masked = true))
    }

    @Test
    fun `indian financial year window spans April 1 to March 31`() {
        val novCal = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 27, 12, 0, 0) }
        val rangeNov = DateTimeUtils.windowRange(TimeWindow.CURRENT_FY, novCal.timeInMillis)
        val startCal = Calendar.getInstance().apply { timeInMillis = rangeNov.startMillis }
        val endCal = Calendar.getInstance().apply { timeInMillis = rangeNov.endMillis }
        assertEquals(2026, startCal.get(Calendar.YEAR))
        assertEquals(Calendar.APRIL, startCal.get(Calendar.MONTH))
        assertEquals(1, startCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(2027, endCal.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, endCal.get(Calendar.MONTH))
        assertEquals(31, endCal.get(Calendar.DAY_OF_MONTH))

        val febCal = Calendar.getInstance().apply { set(2027, Calendar.FEBRUARY, 10, 12, 0, 0) }
        val rangeFeb = DateTimeUtils.windowRange(TimeWindow.CURRENT_FY, febCal.timeInMillis)
        val febStart = Calendar.getInstance().apply { timeInMillis = rangeFeb.startMillis }
        assertEquals(2026, febStart.get(Calendar.YEAR))
        assertEquals(Calendar.APRIL, febStart.get(Calendar.MONTH))
    }

    @Test
    fun `voice parser extracts expense, income, transfer, and receivable`() {
        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 100000L),
            AccountEntity(id = 2L, name = "ICICI Bank", type = AccountType.BANK, balancePaise = 50000L),
            AccountEntity(id = 3L, name = "Cash Wallet", type = AccountType.CASH, balancePaise = 20000L)
        )

        val exp = VoiceParser.parse("Spent 250 by UPI from HDFC for lunch", accounts)
        assertEquals(VoiceEntryType.EXPENSE, exp.entryType)
        assertEquals(25000L, exp.amountPaise)
        assertEquals(PaymentMode.UPI, exp.paymentMode)
        assertEquals(1L, exp.accountId)
        assertEquals("Food", exp.category)
        assertEquals("Lunch", exp.purpose)

        val auto = VoiceParser.parse("Paid 400 cash for auto", accounts)
        assertEquals(VoiceEntryType.EXPENSE, auto.entryType)
        assertEquals(40000L, auto.amountPaise)
        assertEquals(PaymentMode.CASH, auto.paymentMode)
        assertEquals(3L, auto.accountId)
        assertEquals("Transport", auto.category)

        val inc = VoiceParser.parse("Received 5000 salary in ICICI", accounts)
        assertEquals(VoiceEntryType.INCOME, inc.entryType)
        assertEquals(500000L, inc.amountPaise)
        assertEquals(2L, inc.accountId)
        assertEquals("Salary", inc.category)

        val xfer = VoiceParser.parse("Transferred 2000 from HDFC to Cash", accounts)
        assertEquals(VoiceEntryType.TRANSFER, xfer.entryType)
        assertEquals(200000L, xfer.amountPaise)
        assertEquals(1L, xfer.accountId)
        assertEquals(3L, xfer.toAccountId)

        val lent = VoiceParser.parse("Lent 1000 cash to Rahul", accounts)
        assertEquals(VoiceEntryType.RECEIVABLE, lent.entryType)
        assertEquals(100000L, lent.amountPaise)
        assertEquals("Rahul", lent.partyName)
        assertEquals(3L, lent.accountId)

        val swiggy = VoiceParser.parse("Paid 300 on Swiggy via GPay", accounts)
        assertEquals(VoiceEntryType.EXPENSE, swiggy.entryType)
        assertEquals(30000L, swiggy.amountPaise)
        assertEquals(PaymentMode.UPI, swiggy.paymentMode)
        assertEquals("Food", swiggy.category)
        assertEquals("Swiggy", swiggy.purpose)
    }

    @Test
    fun `investment unrealized and realized profits compute accurately`() {
        val active = com.example.data.local.InvestmentEntity(
            dematName = "Zerodha",
            assetName = "TCS",
            assetType = com.example.data.local.InvestmentAssetType.STOCK,
            investedAmountPaise = 100_000_00L,
            currentValuePaise = 125_000_00L,
            status = com.example.data.local.InvestmentStatus.ACTIVE
        )
        assertEquals(25_000_00L, active.unrealizedProfitPaise)
        assertEquals(25_000_00L, active.effectiveProfitPaise)
        assertEquals(25f, active.returnPercent, 0.01f)

        val exited = com.example.data.local.InvestmentEntity(
            dematName = "Groww",
            assetName = "Nifty 50 ETF",
            assetType = com.example.data.local.InvestmentAssetType.ETF,
            investedAmountPaise = 50_000_00L,
            currentValuePaise = 45_000_00L,
            realizedProfitPaise = -5_000_00L,
            status = com.example.data.local.InvestmentStatus.EXITED
        )
        assertEquals(-5_000_00L, exited.effectiveProfitPaise)
        assertEquals(-10f, exited.returnPercent, 0.01f)
    }

    @Test
    fun `voice parser defaults expenses to reimbursement when invoked from claims tab`() {
        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 100000L),
            AccountEntity(id = 2L, name = "Cash Wallet", type = AccountType.CASH, balancePaise = 20000L)
        )

        val claimFromTab = VoiceParser.parse(
            transcript = "Spent 450 by UPI from HDFC for client lunch",
            accounts = accounts,
            defaultEntryType = VoiceEntryType.REIMBURSEMENT
        )
        assertEquals(VoiceEntryType.REIMBURSEMENT, claimFromTab.entryType)
        assertEquals(45000L, claimFromTab.amountPaise)
        assertEquals(45000L, claimFromTab.chargedToOfficePaise)
        assertEquals(1L, claimFromTab.accountId)
        assertEquals("Client lunch", claimFromTab.purpose)

        val cashClaim = VoiceParser.parse(
            transcript = "Paid 300 cash for auto, charged 350",
            accounts = accounts,
            defaultEntryType = VoiceEntryType.REIMBURSEMENT
        )
        assertEquals(VoiceEntryType.REIMBURSEMENT, cashClaim.entryType)
        assertEquals(30000L, cashClaim.amountPaise)
        assertEquals(35000L, cashClaim.chargedToOfficePaise)
        assertEquals(2L, cashClaim.accountId)
    }

    @Test
    fun `voice parser splits multi-expense speech and applies custom shortcuts`() {
        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 500_000L),
            AccountEntity(id = 2L, name = "Cash Wallet", type = AccountType.CASH, balancePaise = 100_000L)
        )
        val shortcuts = listOf(
            VoiceShortcutEntity(
                id = 1L,
                keyword = "college canteen",
                category = "Food",
                paymentMode = PaymentMode.UPI,
                accountId = 1L
            )
        )

        val multi = VoiceParser.parseMulti(
            transcript = "Spent 150 cash on snacks and 300 by UPI from HDFC for uber",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertEquals(2, multi.size)
        assertEquals(15000L, multi[0].amountPaise)
        assertEquals(PaymentMode.CASH, multi[0].paymentMode)
        assertEquals(2L, multi[0].accountId)
        assertEquals("Food", multi[0].category)

        assertEquals(30000L, multi[1].amountPaise)
        assertEquals(PaymentMode.UPI, multi[1].paymentMode)
        assertEquals(1L, multi[1].accountId)
        assertEquals("Transport", multi[1].category)

        val shortcutHit = VoiceParser.parse(
            transcript = "Paid 85 at college canteen",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertEquals("Food", shortcutHit.category)
        assertEquals(PaymentMode.UPI, shortcutHit.paymentMode)
        assertEquals(1L, shortcutHit.accountId)
    }

    @Test
    fun `passbook builder computes chronological running balances from opening date`() {
        val day1 = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val day0 = day1 - 86_400_000L
        val day2 = day1 + 86_400_000L
        val hdfc = AccountEntity(
            id = 1L,
            name = "HDFC Bank",
            type = AccountType.BANK,
            balancePaise = 115_000L,
            openingBalancePaise = 100_000L,
            openingBalanceDateMillis = day1
        )
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                type = TransactionType.EXPENSE,
                amountPaise = 50_000L,
                purpose = "Old Ignored",
                category = "Food",
                paymentMode = PaymentMode.UPI,
                accountId = 1L,
                timestampMillis = day0
            ),
            TransactionEntity(
                id = 2L,
                type = TransactionType.EXPENSE,
                amountPaise = 25_000L,
                purpose = "Cab",
                category = "Transport",
                paymentMode = PaymentMode.UPI,
                accountId = 1L,
                timestampMillis = day2
            )
        )
        val ledger = listOf(
            LedgerEntryEntity(
                id = 1L,
                type = LedgerType.PAYABLE,
                partyName = "Amit",
                totalAmountPaise = 40_000L,
                linkedAccountId = 1L,
                didAdjustAccount = true,
                createdAtMillis = day2 + 1000L
            )
        )

        val rows = PassbookBuilder.buildPassbook(
            account = hdfc,
            accountsById = mapOf(1L to hdfc),
            transactions = txs,
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = ledger,
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            newestFirst = false
        )
        assertEquals(3, rows.size)
        assertEquals(PassbookSourceKind.OPENING, rows[0].sourceKind)
        assertEquals(100_000L, rows[0].runningBalancePaise)
        assertEquals(75_000L, rows[1].runningBalancePaise)
        assertEquals(115_000L, rows[2].runningBalancePaise)
    }

    @Test
    fun `csv importer parses indian bank rows and detects duplicates`() {
        val hdfc = AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 100_000L)
        val csv = """
            Account Statement - HDFC
            Date,Narration,Withdrawal Amt.,Deposit Amt.,Closing Balance
            15/11/2026,UPI-SWIGGY ORDER,250.00,,1000.00
            16/11/2026,NEFT SALARY,,5000.00,6000.00
        """.trimIndent()

        val doc = CsvImporter.parseCsvText(csv)
        assertEquals(5, doc.headers.size)
        assertEquals(2, doc.dataRows.size)

        val swiggyDate = doc.dataRows[0][0]
        assertTrue(swiggyDate.contains("15/11/2026"))

        val existingDate = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 15, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val existingTx = TransactionEntity(
            id = 10L,
            type = TransactionType.EXPENSE,
            amountPaise = 25000L,
            purpose = "Swiggy",
            category = "Food",
            paymentMode = PaymentMode.UPI,
            accountId = 1L,
            timestampMillis = existingDate
        )

        val candidates = CsvImporter.buildCandidates(
            doc = doc,
            mapping = doc.suggestedMapping,
            targetAccount = hdfc,
            existingTransactions = listOf(existingTx),
            availableCategories = listOf("Food", "Salary", "Other"),
            shortcuts = emptyList()
        )
        assertEquals(2, candidates.size)
        assertEquals(TransactionType.EXPENSE, candidates[0].type)
        assertEquals(25000L, candidates[0].amountPaise)
        assertEquals("Food", candidates[0].category)
        assertTrue(candidates[0].isDuplicate)
        assertFalse(candidates[0].selected)

        assertEquals(TransactionType.INCOME, candidates[1].type)
        assertEquals(500000L, candidates[1].amountPaise)
        assertFalse(candidates[1].isDuplicate)
        assertTrue(candidates[1].selected)
    }

    @Test
    fun `credit card helpers compute outstanding due and available limit`() {
        val card = AccountEntity(
            id = 5L,
            name = "HDFC Millennia",
            type = AccountType.CREDIT_CARD,
            balancePaise = -125_000L,
            creditLimitPaise = 500_000L,
            dueDayOfMonth = 18
        )
        assertTrue(card.isCreditCard)
        assertEquals(125_000L, card.creditCardOutstandingPaise)
        assertEquals(375_000L, card.availableCreditPaise)

        // Net Worth verification: Bank 10,000 - Card Due 1,250 = 8,750
        val bankBalance = 1_000_000L
        val netWorthBeforeBill = bankBalance + card.balancePaise
        assertEquals(875_000L, netWorthBeforeBill)

        // Paying ₹1,250 card bill reduces bank by 1,250 and card due to 0; net worth stays ₹8,750
        val bankAfterBill = bankBalance - 125_000L
        val cardAfterBill = card.balancePaise + 125_000L
        assertEquals(0L, cardAfterBill)
        assertEquals(875_000L, bankAfterBill + cardAfterBill)
    }

    @Test
    fun `party ledger builder computes chronological running net balance per party`() {
        val base = 1_765_000_000_000L
        val entries = listOf(
            LedgerEntryEntity(
                id = 1L,
                type = LedgerType.RECEIVABLE,
                partyName = "Rahul Sharma",
                totalAmountPaise = 100_000L, // +₹1,000 gave
                settledAmountPaise = 40_000L,
                createdAtMillis = base
            ),
            LedgerEntryEntity(
                id = 2L,
                type = LedgerType.PAYABLE,
                partyName = "  rahul sharma ",
                totalAmountPaise = 100_000L, // -₹1,000 took later
                settledAmountPaise = 40_000L,
                createdAtMillis = base + 20_000L
            )
        )
        val settlements = listOf(
            LedgerSettlementEntity(
                id = 10L,
                ledgerEntryId = 1L,
                amountPaise = 40_000L, // -₹400 received from Rahul
                accountId = 1L,
                dateMillis = base + 10_000L
            ),
            LedgerSettlementEntity(
                id = 11L,
                ledgerEntryId = 2L,
                amountPaise = 40_000L, // +₹400 paid back to Rahul
                accountId = 1L,
                dateMillis = base + 30_000L
            )
        )

        val parties = PartyLedgerBuilder.buildPartySummaries(entries, settlements, nowMillis = base + 40_000L)
        assertEquals(1, parties.size)
        val rahul = parties.first()
        assertEquals(0L, rahul.netBalancePaise)
        assertEquals(140_000L, rahul.totalGivenPaise)
        assertEquals(140_000L, rahul.totalReceivedPaise)
        assertEquals(4, rahul.rowsChronological.size)

        assertEquals(PartyRowKind.GAVE_RECEIVABLE, rahul.rowsChronological[0].kind)
        assertEquals(100_000L, rahul.rowsChronological[0].runningNetBalancePaise)

        assertEquals(PartyRowKind.RECEIVED_PAYMENT, rahul.rowsChronological[1].kind)
        assertEquals(60_000L, rahul.rowsChronological[1].runningNetBalancePaise)

        assertEquals(PartyRowKind.TOOK_PAYABLE, rahul.rowsChronological[2].kind)
        assertEquals(-40_000L, rahul.rowsChronological[2].runningNetBalancePaise)

        assertEquals(PartyRowKind.PAID_BACK, rahul.rowsChronological[3].kind)
        assertEquals(0L, rahul.rowsChronological[3].runningNetBalancePaise)
    }

    @Test
    fun `bank notification parser extracts upi, credit card, income, shortcuts and filters otp spam`() {
        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 500_000L),
            AccountEntity(id = 2L, name = "SBI Savings", type = AccountType.BANK, balancePaise = 200_000L),
            AccountEntity(id = 3L, name = "ICICI Coral Card", type = AccountType.CREDIT_CARD, balancePaise = -25_000L, creditLimitPaise = 300_000L)
        )
        val shortcuts = listOf(
            VoiceShortcutEntity(
                id = 1L,
                keyword = "college canteen",
                category = "Food",
                paymentMode = PaymentMode.UPI,
                accountId = 1L
            )
        )

        // 1. HDFC UPI Debit SMS ignoring Avl Bal
        val hdfcDebit = BankNotificationParser.parse(
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            title = "VK-HDFCBK",
            text = "Rs. 245.50 debited from A/c XX1234 on 04-12-26 to VPA swiggy@axisbank (UPI Ref 63491). Avl Bal: Rs. 54,000.00",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertNotNull(hdfcDebit)
        assertEquals(TransactionType.EXPENSE, hdfcDebit!!.type)
        assertEquals(24_550L, hdfcDebit.amountPaise)
        assertEquals(PaymentMode.UPI, hdfcDebit.paymentMode)
        assertEquals(1L, hdfcDebit.suggestedAccountId)
        assertEquals("Food", hdfcDebit.category)

        // 2. Credit card swipe alert -> Credit Card account + CARD mode
        val cardSwipe = BankNotificationParser.parse(
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            title = "ICICIB",
            text = "Your ICICI Credit Card XX9012 has been spent for INR 1,499.00 at Amazon India on 04-Dec-26. Avail limit INR 2,75,000",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertNotNull(cardSwipe)
        assertEquals(TransactionType.EXPENSE, cardSwipe!!.type)
        assertEquals(149_900L, cardSwipe.amountPaise)
        assertEquals(PaymentMode.CARD, cardSwipe.paymentMode)
        assertEquals(3L, cardSwipe.suggestedAccountId)
        assertEquals("Shopping", cardSwipe.category)
        assertEquals("Amazon India", cardSwipe.purpose)

        // 3. Income credit alert
        val sbiCredit = BankNotificationParser.parse(
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            title = "AD-SBIINB",
            text = "Dear Customer, your SBI A/c X4321 is credited by Rs.15,000.00 on 01-12-26 by NEFT stipend.",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertNotNull(sbiCredit)
        assertEquals(TransactionType.INCOME, sbiCredit!!.type)
        assertEquals(1_500_000L, sbiCredit.amountPaise)
        assertEquals(2L, sbiCredit.suggestedAccountId)
        assertEquals("Stipend", sbiCredit.category)

        // 4. Google Pay alert matching custom shortcut
        val gpayShortcut = BankNotificationParser.parse(
            packageName = "com.google.android.apps.nbu.paisa.user",
            appLabel = "Google Pay",
            title = "Paid ₹85 to College Canteen",
            text = "Sent ₹85.00 via UPI",
            accounts = accounts,
            shortcuts = shortcuts
        )
        assertNotNull(gpayShortcut)
        assertEquals(8_500L, gpayShortcut!!.amountPaise)
        assertEquals("Food", gpayShortcut.category)
        assertEquals(1L, gpayShortcut.suggestedAccountId)

        // 5. OTP & Failed alerts must be filtered out
        val otp = BankNotificationParser.parse(
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            title = "HDFC Bank",
            text = "123456 is your OTP for transaction of Rs. 2,500.00. Do not share with anyone.",
            accounts = accounts
        )
        assertNull(otp)

        val failed = BankNotificationParser.parse(
            packageName = "com.phonepe.app",
            appLabel = "PhonePe",
            title = "Payment Failed",
            text = "Your UPI payment of ₹400 to Uber was declined due to bank timeout.",
            accounts = accounts
        )
        assertNull(failed)
    }

    @Test
    fun `date picker utc to local roundtrip preserves calendar day`() {
        val localCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val utcPickerMillis = DateTimeUtils.localMillisToUtcPickerMillis(localCal.timeInMillis)
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcPickerMillis
        }
        assertEquals(2026, utcCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, utcCal.get(Calendar.MONTH))
        assertEquals(11, utcCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, utcCal.get(Calendar.HOUR_OF_DAY))

        val restoredLocalStart = DateTimeUtils.utcPickerMillisToLocalStartOfDay(utcPickerMillis)
        val restoredCal = Calendar.getInstance().apply { timeInMillis = restoredLocalStart }
        assertEquals(2026, restoredCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, restoredCal.get(Calendar.MONTH))
        assertEquals(11, restoredCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, restoredCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, restoredCal.get(Calendar.MINUTE))
    }

    @Test
    fun `currency formatter edge cases format cleanly`() {
        assertEquals("₹0", CurrencyFormatter.formatInr(0L))
        assertEquals("₹0", CurrencyFormatter.formatInr(0L, showPlus = true))
        assertEquals("₹0.05", CurrencyFormatter.formatInr(5L))
        assertEquals("-₹25.05", CurrencyFormatter.formatInr(-2505L))
        assertEquals("₹12.5K", CurrencyFormatter.formatCompactInr(1_250_000L))
        assertEquals("₹1.5L", CurrencyFormatter.formatCompactInr(15_000_000L))
        assertEquals("100.05", CurrencyFormatter.paiseToEditableString(10_005L))
        assertEquals("100", CurrencyFormatter.paiseToEditableString(10_000L))
        assertEquals("", CurrencyFormatter.paiseToEditableString(0L))
    }

    @Test
    fun `shared or pasted bank alert text parses cleanly without notification listener`() {
        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 200_000L)
        )
        val parsed = BankNotificationParser.parseSharedAlertText(
            rawText = "Rs.320.00 debited from HDFC A/c XX1234 via UPI to zomato@okaxis",
            sourceLabel = "Shared Alert",
            accounts = accounts
        )
        assertNotNull(parsed)
        assertEquals(TransactionType.EXPENSE, parsed!!.type)
        assertEquals(32_000L, parsed.amountPaise)
        assertEquals("Food", parsed.category)
        assertEquals(1L, parsed.suggestedAccountId)
    }

    @Test
    fun `credit card due shifts to next month once current bill is paid even after new spend`() {
        fun localMillis(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
            return Calendar.getInstance().apply {
                set(year, month, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val hdfc = AccountEntity(id = 1L, name = "HDFC Bank", type = AccountType.BANK, balancePaise = 5_000_000L)
        // Bill day 2, due day 20. Opening prior bill of Rs 4,000, paid Rs 4,000 on 14 Dec,
        // then spent Rs 8,684 on 18 Dec -> final balance = -8,684.
        val icici = AccountEntity(
            id = 2L,
            name = "ICICI 003",
            type = AccountType.CREDIT_CARD,
            balancePaise = -868_400L,
            billingCycleDay = 2,
            dueDayOfMonth = 20,
            createdAtMillis = localMillis(2026, Calendar.DECEMBER, 10)
        )
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                type = TransactionType.TRANSFER,
                amountPaise = 400_000L,
                purpose = "Bill paid",
                category = "Transfer",
                paymentMode = PaymentMode.NET_BANKING,
                accountId = 1L,
                toAccountId = 2L,
                timestampMillis = localMillis(2026, Calendar.DECEMBER, 14)
            ),
            TransactionEntity(
                id = 2L,
                type = TransactionType.EXPENSE,
                amountPaise = 868_400L,
                purpose = "New Purchase",
                category = "Shopping",
                paymentMode = PaymentMode.CARD,
                accountId = 2L,
                timestampMillis = localMillis(2026, Calendar.DECEMBER, 18, 10, 0)
            )
        )

        val summary = com.example.domain.CreditCardBillingCalculator.calculate(
            card = icici,
            accountsById = mapOf(1L to hdfc, 2L to icici),
            transactions = txs,
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            nowMillis = localMillis(2026, Calendar.DECEMBER, 18, 22, 0)
        )

        assertEquals(400_000L, summary.billedAmountPaise)
        assertEquals(0L, summary.statementDueRemainingPaise)
        assertEquals(868_400L, summary.unbilledSpendPaise)
        assertEquals(true, summary.isCurrentBillPaid)
        assertEquals(true, summary.wasStatementCleared)
        assertEquals(false, summary.isOverdue)
        assertEquals(localMillis(2027, Calendar.JANUARY, 20, 0, 0), summary.activeDueDateMillis)
        assertEquals(33, summary.daysUntilActiveDue)
        assertEquals(com.example.domain.CardDueUrgency.CLEARED, summary.urgency)
        assertEquals("Paid • Next 20 Jan", summary.statusBadgeText)
    }

    @Test
    fun `credit card partial payment keeps remaining bill on current due date and separates unbilled spend`() {
        fun localMillis(year: Int, month: Int, day: Int, hour: Int = 12): Long {
            return Calendar.getInstance().apply {
                set(year, month, day, hour, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val hdfc = AccountEntity(id = 1L, name = "HDFC", type = AccountType.BANK, balancePaise = 5_000_000L)
        // Billed Rs 8,000 on 2 Dec, paid Rs 3,000 on 14 Dec, spent Rs 2,000 on 18 Dec -> total due Rs 7,000
        val card = AccountEntity(
            id = 2L,
            name = "ICICI 3009",
            type = AccountType.CREDIT_CARD,
            balancePaise = -700_000L,
            billingCycleDay = 2,
            dueDayOfMonth = 20
        )
        val txs = listOf(
            TransactionEntity(
                id = 1L, type = TransactionType.EXPENSE, amountPaise = 800_000L,
                purpose = "Nov Spend", category = "Shopping", paymentMode = PaymentMode.CARD,
                accountId = 2L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 28)
            ),
            TransactionEntity(
                id = 2L, type = TransactionType.TRANSFER, amountPaise = 300_000L,
                purpose = "Partial Bill", category = "Transfer", paymentMode = PaymentMode.NET_BANKING,
                accountId = 1L, toAccountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 14)
            ),
            TransactionEntity(
                id = 3L, type = TransactionType.EXPENSE, amountPaise = 200_000L,
                purpose = "Dec Spend", category = "Food", paymentMode = PaymentMode.CARD,
                accountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 18)
            )
        )

        val summary = com.example.domain.CreditCardBillingCalculator.calculate(
            card = card,
            accountsById = mapOf(1L to hdfc, 2L to card),
            transactions = txs,
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            nowMillis = localMillis(2026, Calendar.DECEMBER, 18, 22)
        )

        assertEquals(800_000L, summary.billedAmountPaise)
        assertEquals(500_000L, summary.statementDueRemainingPaise)
        assertEquals(200_000L, summary.unbilledSpendPaise)
        assertEquals(false, summary.isCurrentBillPaid)
        assertEquals(localMillis(2026, Calendar.DECEMBER, 20, 0), summary.activeDueDateMillis)
        assertEquals(2, summary.daysUntilActiveDue)
        assertEquals(com.example.domain.CardDueUrgency.DUE_SOON, summary.urgency)
    }

    @Test
    fun `credit card wrap around cycle handles overdue and paid states`() {
        fun localMillis(year: Int, month: Int, day: Int): Long {
            return Calendar.getInstance().apply {
                set(year, month, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val hdfc = AccountEntity(id = 1L, name = "HDFC", type = AccountType.BANK, balancePaise = 5_000_000L)
        // Bill day 20, due day 5. Today is 10 Dec -> last bill 20 Nov, due 5 Dec.
        val unpaidCard = AccountEntity(
            id = 2L,
            name = "Axis",
            type = AccountType.CREDIT_CARD,
            balancePaise = -500_000L,
            billingCycleDay = 20,
            dueDayOfMonth = 5
        )
        val unpaidSummary = com.example.domain.CreditCardBillingCalculator.calculate(
            card = unpaidCard,
            accountsById = mapOf(1L to hdfc, 2L to unpaidCard),
            transactions = listOf(
                TransactionEntity(
                    id = 1L, type = TransactionType.EXPENSE, amountPaise = 500_000L,
                    purpose = "Bill", category = "Utilities", paymentMode = PaymentMode.CARD,
                    accountId = 2L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 15)
                )
            ),
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            nowMillis = localMillis(2026, Calendar.DECEMBER, 10)
        )
        assertEquals(true, unpaidSummary.isOverdue)
        assertEquals(-5, unpaidSummary.daysUntilActiveDue)
        assertEquals(com.example.domain.CardDueUrgency.OVERDUE, unpaidSummary.urgency)
        assertEquals("Overdue 5d (05 Dec)", unpaidSummary.statusBadgeText)

        // Overpaid by Rs 500, spent Rs 2,000 -> unbilled equals net outstanding Rs 1,500, due shifts to 5 Jan
        val paidCard = unpaidCard.copy(balancePaise = -150_000L)
        val paidSummary = com.example.domain.CreditCardBillingCalculator.calculate(
            card = paidCard,
            accountsById = mapOf(1L to hdfc, 2L to paidCard),
            transactions = listOf(
                TransactionEntity(
                    id = 1L, type = TransactionType.EXPENSE, amountPaise = 500_000L,
                    purpose = "Bill", category = "Utilities", paymentMode = PaymentMode.CARD,
                    accountId = 2L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 15)
                ),
                TransactionEntity(
                    id = 2L, type = TransactionType.TRANSFER, amountPaise = 550_000L,
                    purpose = "Overpay", category = "Transfer", paymentMode = PaymentMode.NET_BANKING,
                    accountId = 1L, toAccountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 2)
                ),
                TransactionEntity(
                    id = 3L, type = TransactionType.EXPENSE, amountPaise = 200_000L,
                    purpose = "New", category = "Food", paymentMode = PaymentMode.CARD,
                    accountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 8)
                )
            ),
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            nowMillis = localMillis(2026, Calendar.DECEMBER, 10)
        )
        assertEquals(0L, paidSummary.statementDueRemainingPaise)
        assertEquals(150_000L, paidSummary.unbilledSpendPaise)
        assertEquals(false, paidSummary.isOverdue)
        assertEquals(localMillis(2027, Calendar.JANUARY, 5), DateTimeUtils.startOfDayMillis(paidSummary.activeDueDateMillis).let {
            Calendar.getInstance().apply { timeInMillis = it; set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis
        })
        assertEquals("Paid • Next 05 Jan", paidSummary.statusBadgeText)
    }

    @Test
    fun `statement history returns upcoming unbilled cycle plus past monthly statements`() {
        fun localMillis(year: Int, month: Int, day: Int): Long {
            return Calendar.getInstance().apply {
                set(year, month, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val hdfc = AccountEntity(id = 1L, name = "HDFC", type = AccountType.BANK, balancePaise = 5_000_000L)
        val card = AccountEntity(
            id = 2L,
            name = "ICICI 003",
            type = AccountType.CREDIT_CARD,
            balancePaise = -250_000L,
            billingCycleDay = 2,
            dueDayOfMonth = 20
        )
        val txs = listOf(
            TransactionEntity(
                id = 1L, type = TransactionType.EXPENSE, amountPaise = 300_000L,
                purpose = "Oct spend", category = "Food", paymentMode = PaymentMode.CARD,
                accountId = 2L, timestampMillis = localMillis(2026, Calendar.OCTOBER, 20)
            ),
            TransactionEntity(
                id = 2L, type = TransactionType.TRANSFER, amountPaise = 300_000L,
                purpose = "Paid Oct", category = "Transfer", paymentMode = PaymentMode.NET_BANKING,
                accountId = 1L, toAccountId = 2L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 12)
            ),
            TransactionEntity(
                id = 3L, type = TransactionType.EXPENSE, amountPaise = 400_000L,
                purpose = "Nov spend", category = "Shopping", paymentMode = PaymentMode.CARD,
                accountId = 2L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 20)
            ),
            TransactionEntity(
                id = 4L, type = TransactionType.TRANSFER, amountPaise = 400_000L,
                purpose = "Paid Nov", category = "Transfer", paymentMode = PaymentMode.NET_BANKING,
                accountId = 1L, toAccountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 10)
            ),
            TransactionEntity(
                id = 5L, type = TransactionType.EXPENSE, amountPaise = 250_000L,
                purpose = "Dec unbilled", category = "Travel", paymentMode = PaymentMode.CARD,
                accountId = 2L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 15)
            )
        )

        val history = com.example.domain.CreditCardBillingCalculator.calculateHistory(
            card = card,
            accountsById = mapOf(1L to hdfc, 2L to card),
            transactions = txs,
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            cycles = 3,
            nowMillis = localMillis(2026, Calendar.DECEMBER, 18)
        )

        assertEquals(4, history.size) // 1 upcoming + 3 statement cycles
        assertTrue(history[0].isUnbilled)
        assertEquals(250_000L, history[0].billedAmountPaise)
        assertTrue(history[1].isCurrent)
        assertTrue(history[1].isPaid)
        assertEquals(400_000L, history[1].billedAmountPaise)
        assertTrue(history[2].isPaid)
        assertEquals(300_000L, history[2].billedAmountPaise)
    }

    @Test
    fun `tag utils extracts unique hashtags and builds spend summaries`() {
        val txs = listOf(
            TransactionEntity(
                id = 1L, type = TransactionType.EXPENSE, amountPaise = 150_000L,
                purpose = "Flight", category = "Transport", paymentMode = PaymentMode.CARD,
                accountId = 1L, notes = "Booked for #GoaTrip #goa_2026"
            ),
            TransactionEntity(
                id = 2L, type = TransactionType.EXPENSE, amountPaise = 50_000L,
                purpose = "Dinner", category = "Food", paymentMode = PaymentMode.UPI,
                accountId = 1L, notes = "Beach dinner #goatrip"
            ),
            TransactionEntity(
                id = 3L, type = TransactionType.TRANSFER, amountPaise = 100_000L,
                purpose = "Transfer", category = "Transfer", paymentMode = PaymentMode.NET_BANKING,
                accountId = 1L, toAccountId = 2L, notes = "#GoaTrip"
            )
        )

        assertEquals(listOf("GoaTrip", "goa_2026"), com.example.domain.TagUtils.extractTags(txs[0].notes))
        val summaries = com.example.domain.TagUtils.buildTagSummaries(txs)
        assertEquals(2, summaries.size)
        assertEquals("GoaTrip", summaries[0].tag)
        assertEquals(200_000L, summaries[0].totalSpendPaise)
        assertEquals(2, summaries[0].count)
    }

    @Test
    fun `month over month builder computes expense savings and category deltas`() {
        fun localMillis(year: Int, month: Int, day: Int): Long {
            return Calendar.getInstance().apply {
                set(year, month, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val txs = listOf(
            // Nov 2026: Income 10,000, Expense 4,000 (Food 3,000, Travel 1,000) -> Savings 6,000
            TransactionEntity(id = 1L, type = TransactionType.INCOME, amountPaise = 1_000_000L, purpose = "Stipend", category = "Stipend", paymentMode = PaymentMode.NET_BANKING, accountId = 1L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 5)),
            TransactionEntity(id = 2L, type = TransactionType.EXPENSE, amountPaise = 300_000L, purpose = "Food", category = "Food", paymentMode = PaymentMode.UPI, accountId = 1L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 10)),
            TransactionEntity(id = 3L, type = TransactionType.EXPENSE, amountPaise = 100_000L, purpose = "Cab", category = "Transport", paymentMode = PaymentMode.UPI, accountId = 1L, timestampMillis = localMillis(2026, Calendar.NOVEMBER, 12)),
            // Dec 2026: Income 12,000, Expense 5,000 (Food 4,500, Transport 500) -> Savings 7,000
            TransactionEntity(id = 4L, type = TransactionType.INCOME, amountPaise = 1_200_000L, purpose = "Stipend", category = "Stipend", paymentMode = PaymentMode.NET_BANKING, accountId = 1L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 5)),
            TransactionEntity(id = 5L, type = TransactionType.EXPENSE, amountPaise = 450_000L, purpose = "Food", category = "Food", paymentMode = PaymentMode.UPI, accountId = 1L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 10)),
            TransactionEntity(id = 6L, type = TransactionType.EXPENSE, amountPaise = 50_000L, purpose = "Metro", category = "Transport", paymentMode = PaymentMode.UPI, accountId = 1L, timestampMillis = localMillis(2026, Calendar.DECEMBER, 14))
        )

        val mom = com.example.domain.MonthOverMonthBuilder.build(txs, nowMillis = localMillis(2026, Calendar.DECEMBER, 18))
        assertEquals(500_000L, mom.currentExpensePaise)
        assertEquals(400_000L, mom.previousExpensePaise)
        assertEquals(100_000L, mom.expenseDeltaPaise)
        assertEquals(25f, mom.expenseDeltaPercent ?: 0f, 0.01f)
        assertEquals(100_000L, mom.savingsDeltaPaise)
        assertEquals("Food", mom.topCategoryDeltas.first().categoryName)
        assertEquals(150_000L, mom.topCategoryDeltas.first().deltaPaise)
    }

    @Test
    fun `cashflow forecast combines recurring rules card dues and ledger due dates`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val in5Days = now + 5L * 86_400_000L
        val in10Days = now + 10L * 86_400_000L
        val in45Days = now + 45L * 86_400_000L

        val accounts = listOf(
            AccountEntity(id = 1L, name = "HDFC", type = AccountType.BANK, balancePaise = 1_000_000L),
            AccountEntity(id = 2L, name = "ICICI Card", type = AccountType.CREDIT_CARD, balancePaise = -200_000L)
        )
        val rules = listOf(
            com.example.data.local.RecurringRuleEntity(
                id = 1L, title = "Rent", type = TransactionType.EXPENSE,
                amountPaise = 500_000L, category = "Utilities", paymentMode = PaymentMode.UPI,
                accountId = 1L, frequency = com.example.data.local.RecurringFrequency.MONTHLY,
                nextDueDateMillis = in5Days, autoLog = false, isActive = true
            )
        )
        val ledgers = listOf(
            LedgerEntryEntity(
                id = 1L, type = LedgerType.RECEIVABLE, partyName = "Amit",
                totalAmountPaise = 300_000L, dueDateMillis = in10Days
            ),
            LedgerEntryEntity(
                id = 2L, type = LedgerType.PAYABLE, partyName = "Later",
                totalAmountPaise = 900_000L, dueDateMillis = in45Days // outside 30-day window
            )
        )
        val cardBilling = mapOf(
            2L to com.example.domain.CardBillingSummary(
                totalOutstandingPaise = 200_000L,
                lastStatementDateMillis = now - 16L * 86_400_000L,
                lastStatementDueDateMillis = in5Days,
                nextStatementDateMillis = now + 14L * 86_400_000L,
                nextCycleDueDateMillis = in45Days,
                billedAmountPaise = 200_000L,
                paymentsAfterStatementPaise = 0L,
                statementDueRemainingPaise = 200_000L,
                unbilledSpendPaise = 0L,
                isCurrentBillPaid = false,
                wasStatementCleared = false,
                isOverdue = false,
                activeDueDateMillis = in5Days,
                daysUntilActiveDue = 5,
                statusBadgeText = "Due in 5d",
                urgency = com.example.domain.CardDueUrgency.WARNING
            )
        )

        val forecast = com.example.domain.CashflowForecastBuilder.build30DayForecast(
            accounts = accounts,
            recurringRules = rules,
            ledgerEntries = ledgers,
            billingByCardId = cardBilling,
            nowMillis = now
        )
        assertEquals(1_000_000L, forecast.currentLiquidPaise)
        assertEquals(300_000L, forecast.expectedInflowsPaise)
        assertEquals(700_000L, forecast.expectedOutflowsPaise) // Rent 500k + Card 200k
        assertEquals(600_000L, forecast.projectedEndLiquidPaise)
        assertEquals(3, forecast.items.size)
    }

    @Test
    fun `card bill and due days 29 to 31 clamp to month end without drifting`() {
        fun localMillis(year: Int, month: Int, day: Int): Long {
            return Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun ymd(millis: Long): Triple<Int, Int, Int> {
            val c = Calendar.getInstance().apply { timeInMillis = millis }
            return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        }

        // Non-leap Feb 2026 clamps day 31 to Feb 28
        assertEquals(Triple(2026, Calendar.FEBRUARY, 28), ymd(DateTimeUtils.nextDueDateFromDayOfMonth(31, localMillis(2026, Calendar.FEBRUARY, 10))))
        // Leap Feb 2028 clamps day 31 to Feb 29
        assertEquals(Triple(2028, Calendar.FEBRUARY, 29), ymd(DateTimeUtils.nextDueDateFromDayOfMonth(31, localMillis(2028, Calendar.FEBRUARY, 10))))
        // April 2026 clamps day 31 to Apr 30
        assertEquals(Triple(2026, Calendar.APRIL, 30), ymd(DateTimeUtils.nextDueDateFromDayOfMonth(31, localMillis(2026, Calendar.APRIL, 10))))
        // March 2026 restores day 31
        assertEquals(Triple(2026, Calendar.MARCH, 31), ymd(DateTimeUtils.nextDueDateFromDayOfMonth(31, localMillis(2026, Calendar.MARCH, 5))))

        // Billing cycle with billDay = 15, dueDay = 31 keeps 31 in Mar even after Feb 28
        val card = AccountEntity(
            id = 2L,
            name = "EndOfMonth Card",
            type = AccountType.CREDIT_CARD,
            balancePaise = 0L,
            billingCycleDay = 15,
            dueDayOfMonth = 31
        )
        val summary = com.example.domain.CreditCardBillingCalculator.calculate(
            card = card,
            accountsById = mapOf(2L to card),
            transactions = emptyList(),
            reimbursements = emptyList(),
            reimbursementPayouts = emptyList(),
            ledgerEntries = emptyList(),
            ledgerSettlements = emptyList(),
            investments = emptyList(),
            nowMillis = localMillis(2026, Calendar.FEBRUARY, 20)
        )
        assertEquals(Triple(2026, Calendar.FEBRUARY, 28), ymd(summary.lastStatementDueDateMillis))
        assertEquals(Triple(2026, Calendar.MARCH, 31), ymd(summary.nextCycleDueDateMillis))
        assertEquals(Triple(2026, Calendar.MARCH, 31), ymd(summary.activeDueDateMillis))
    }
}


