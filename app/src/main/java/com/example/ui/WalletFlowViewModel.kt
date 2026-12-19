package com.example.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.example.data.local.PendingCapturedNotificationEntity
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.ReimbursementEntity
import com.example.data.local.ReimbursementPayoutEntity
import com.example.data.local.ReimbursementStatus
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.VoiceShortcutEntity
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.BankNotificationParser
import com.example.domain.CardBillingSummary
import com.example.domain.CashflowForecastBuilder
import com.example.domain.CashflowForecastSummary
import com.example.domain.CreditCardBillingCalculator
import com.example.domain.DateRange
import com.example.domain.DateTimeUtils
import com.example.domain.MonthOverMonthBuilder
import com.example.domain.MonthOverMonthSummary
import com.example.domain.ParsedVoiceEntry
import com.example.domain.TagSummary
import com.example.domain.TagUtils
import com.example.domain.TimeWindow
import com.example.domain.VoiceEntryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs

enum class AccountFilterMode(val label: String) {
    ALL("All"),
    BANK("Bank"),
    CASH("Cash"),
    CARD("Card")
}

@Immutable
data class NetWorthSummary(
    val bankTotalPaise: Long = 0L,
    val cashTotalPaise: Long = 0L,
    val creditCardNetPaise: Long = 0L,
    val creditCardDebtPaise: Long = 0L,
    val activeDematValuePaise: Long = 0L,
    val pendingClaimsPaise: Long = 0L,
    val netLedgerPaise: Long = 0L,
    val trueNetWorthPaise: Long = 0L
)

@Immutable
data class CategorySliceData(
    val categoryName: String,
    val amountPaise: Long,
    val percentage: Float,
    val colorHex: Long
)

@Immutable
data class CategoryTransactionGroup(
    val categoryName: String,
    val totalPaise: Long,
    val percentage: Float,
    val colorHex: Long,
    val transactions: List<TransactionEntity>
)

@Immutable
data class TrendBucketData(
    val label: String,
    val inspectLabel: String,
    val incomePaise: Long,
    val expensePaise: Long
)

@Immutable
data class BudgetStatusData(
    val category: CategoryEntity,
    val spentPaise: Long,
    val capPaise: Long,
    val ratio: Float,
    val isWarning: Boolean,
    val isExceeded: Boolean
)

@Immutable
data class SnackbarMessage(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

@Immutable
data class OverviewUiState(
    val selectedWindow: TimeWindow = TimeWindow.ONE_MONTH,
    val customDateRange: Pair<Long, Long>? = null,
    val accountFilter: AccountFilterMode = AccountFilterMode.ALL,
    val selectedCategoryFilter: String? = null,
    val selectedTagFilter: String? = null,
    val searchQuery: String = "",
    val totalIncomePaise: Long = 0L,
    val totalExpensePaise: Long = 0L,
    val netFlowPaise: Long = 0L,
    val extraProfitPaise: Long = 0L,
    val categorySlices: List<CategorySliceData> = emptyList(),
    val incomeCategoryGroups: List<CategoryTransactionGroup> = emptyList(),
    val expenseCategoryGroups: List<CategoryTransactionGroup> = emptyList(),
    val trendBuckets: List<TrendBucketData> = emptyList(),
    val budgetStatuses: List<BudgetStatusData> = emptyList(),
    val dueManualRules: List<RecurringRuleEntity> = emptyList(),
    val tagSummaries: List<TagSummary> = emptyList(),
    val monthOverMonth: MonthOverMonthSummary? = null,
    val filteredTransactions: List<TransactionEntity> = emptyList()
)

class WalletFlowViewModel(
    private val repository: FinanceRepository,
    private val settingsRepository: SettingsRepository,
    private val onWidgetUpdate: () -> Unit = {}
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>()
    val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

    val accounts: StateFlow<List<AccountEntity>> = repository.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repository.categoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<TransactionEntity>> = repository.transactionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reimbursements: StateFlow<List<ReimbursementEntity>> = repository.reimbursementsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reimbursementPayouts: StateFlow<List<ReimbursementPayoutEntity>> = repository.reimbursementPayoutsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ledgerEntries: StateFlow<List<LedgerEntryEntity>> = repository.ledgerEntriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ledgerSettlements: StateFlow<List<LedgerSettlementEntity>> = repository.ledgerSettlementsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurringRules: StateFlow<List<RecurringRuleEntity>> = repository.recurringRulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val investments: StateFlow<List<InvestmentEntity>> = repository.investmentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceShortcuts: StateFlow<List<VoiceShortcutEntity>> = repository.voiceShortcutsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCaptures: StateFlow<List<PendingCapturedNotificationEntity>> = repository.capturedNotificationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cardEmis: StateFlow<List<CardEmiEntity>> = repository.cardEmisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savingsGoals: StateFlow<List<SavingsGoalEntity>> = repository.savingsGoalsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalGoalAllocatedPaise: StateFlow<Long> = savingsGoals
        .map { goals -> goals.sumOf { it.savedAmountPaise } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val allUniqueTags: StateFlow<List<String>> = transactions
        .map { txs -> TagUtils.allUniqueTags(txs) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val billingByCardId: StateFlow<Map<Long, CardBillingSummary>> = combine(
        combine(accounts, transactions, reimbursements, reimbursementPayouts) { a, t, r, rp ->
            listOf(a, t, r, rp)
        },
        combine(ledgerEntries, ledgerSettlements, investments) { l, ls, inv ->
            Triple(l, ls, inv)
        }
    ) { part1, part2 ->
        @Suppress("UNCHECKED_CAST")
        val accs = part1[0] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val txs = part1[1] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val reimbs = part1[2] as List<ReimbursementEntity>
        @Suppress("UNCHECKED_CAST")
        val payouts = part1[3] as List<ReimbursementPayoutEntity>
        val (ledgers, settlements, invs) = part2
        val accMap = accs.associateBy { it.id }
        val now = System.currentTimeMillis()
        accs.filter { it.isCreditCard }.associate { card ->
            card.id to CreditCardBillingCalculator.calculate(
                card = card,
                accountsById = accMap,
                transactions = txs,
                reimbursements = reimbs,
                reimbursementPayouts = payouts,
                ledgerEntries = ledgers,
                ledgerSettlements = settlements,
                investments = invs,
                nowMillis = now
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val cashflowForecast: StateFlow<CashflowForecastSummary> = combine(
        accounts,
        recurringRules,
        ledgerEntries,
        billingByCardId
    ) { accs, rules, ledgers, billingMap ->
        CashflowForecastBuilder.build30DayForecast(
            accounts = accs,
            recurringRules = rules,
            ledgerEntries = ledgers,
            billingByCardId = billingMap
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CashflowForecastSummary())

    val netWorthSummary: StateFlow<NetWorthSummary> = combine(
        accounts,
        investments,
        reimbursements,
        ledgerEntries
    ) { accs, invs, reimbs, ledgers ->
        val bankTotal = accs.filter { it.type == AccountType.BANK }.sumOf { it.balancePaise }
        val cashTotal = accs.filter { it.type == AccountType.CASH }.sumOf { it.balancePaise }
        val cardNet = accs.filter { it.type == AccountType.CREDIT_CARD }.sumOf { it.balancePaise }
        val cardDebt = accs.filter { it.type == AccountType.CREDIT_CARD }.sumOf { it.creditCardOutstandingPaise }
        val dematActive = invs.filter { it.status == InvestmentStatus.ACTIVE }.sumOf { it.currentValuePaise }
        val pendingClaims = reimbs.sumOf { it.remainingPaise }
        val receivables = ledgers.filter { it.type == LedgerType.RECEIVABLE }.sumOf { it.remainingPaise }
        val payables = ledgers.filter { it.type == LedgerType.PAYABLE }.sumOf { it.remainingPaise }
        val netLedger = receivables - payables
        NetWorthSummary(
            bankTotalPaise = bankTotal,
            cashTotalPaise = cashTotal,
            creditCardNetPaise = cardNet,
            creditCardDebtPaise = cardDebt,
            activeDematValuePaise = dematActive,
            pendingClaimsPaise = pendingClaims,
            netLedgerPaise = netLedger,
            trueNetWorthPaise = bankTotal + cashTotal + cardNet + dematActive + pendingClaims + netLedger
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NetWorthSummary())

    val needsBackupReminder: StateFlow<Boolean> = combine(
        settings,
        accounts,
        transactions,
        reimbursements
    ) { s, accs, txs, reimbs ->
        if (s == null) return@combine false
        val hasUserContent = accs.size > 2 || txs.isNotEmpty() || reimbs.isNotEmpty()
        if (!hasUserContent) return@combine false
        val now = System.currentTimeMillis()
        val fourteenDaysMs = 14L * 86_400_000L
        val threeDaysMs = 3L * 86_400_000L
        val backupOverdue = s.lastBackupMillis == 0L || (now - s.lastBackupMillis) > fourteenDaysMs
        val recentlyDismissed = s.backupNudgeDismissedAtMillis > 0L && (now - s.backupNudgeDismissedAtMillis) < threeDaysMs
        backupOverdue && !recentlyDismissed
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Precompute bank/cash credit-debit tallies from each account's opening balance date off the main thread
    val accountTallies: StateFlow<Map<Long, Pair<Long, Long>>> = combine(
        accounts,
        transactions,
        reimbursements
    ) { accs, txs, reimbs ->
        val cutoffs = HashMap<Long, Long>(accs.size)
        val credits = HashMap<Long, Long>(accs.size)
        val debits = HashMap<Long, Long>(accs.size)
        for (acc in accs) {
            val d = acc.openingBalanceDateMillis ?: continue
            cutoffs[acc.id] = DateTimeUtils.startOfDayMillis(d)
            credits[acc.id] = 0L
            debits[acc.id] = 0L
        }
        if (cutoffs.isEmpty()) return@combine emptyMap()

        for (tx in txs) {
            when (tx.type) {
                TransactionType.EXPENSE -> {
                    val c = cutoffs[tx.accountId]
                    if (c != null && tx.timestampMillis >= c) {
                        debits[tx.accountId] = (debits[tx.accountId] ?: 0L) + tx.amountPaise
                    }
                }
                TransactionType.INCOME -> {
                    val c = cutoffs[tx.accountId]
                    if (c != null && tx.timestampMillis >= c) {
                        credits[tx.accountId] = (credits[tx.accountId] ?: 0L) + tx.amountPaise
                    }
                }
                TransactionType.TRANSFER -> {
                    val fromC = cutoffs[tx.accountId]
                    if (fromC != null && tx.timestampMillis >= fromC) {
                        debits[tx.accountId] = (debits[tx.accountId] ?: 0L) + tx.amountPaise
                    }
                    val toId = tx.toAccountId
                    if (toId != null) {
                        val toC = cutoffs[toId]
                        if (toC != null && tx.timestampMillis >= toC) {
                            credits[toId] = (credits[toId] ?: 0L) + tx.amountPaise
                        }
                    }
                }
            }
        }
        for (claim in reimbs) {
            val c = cutoffs[claim.paidFromAccountId]
            if (c != null && claim.dateMillis >= c) {
                debits[claim.paidFromAccountId] = (debits[claim.paidFromAccountId] ?: 0L) + claim.actualPaidPaise
            }
        }
        cutoffs.keys.associateWith { id -> (credits[id] ?: 0L) to (debits[id] ?: 0L) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _selectedWindow = MutableStateFlow(TimeWindow.ONE_MONTH)
    private val _customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    private val _accountFilter = MutableStateFlow(AccountFilterMode.ALL)
    private val _selectedCategory = MutableStateFlow<String?>(null)
    private val _selectedTagFilter = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")

    private data class BaseData(
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val reimbursements: List<ReimbursementEntity>,
        val recurringRules: List<RecurringRuleEntity>
    )

    private data class AnalyticsSnapshot(
        val selectedWindow: TimeWindow,
        val customDateRange: Pair<Long, Long>?,
        val accountFilter: AccountFilterMode,
        val accountsById: Map<Long, AccountEntity>,
        val accountFilteredWindowTxs: List<TransactionEntity>,
        val totalIncomePaise: Long,
        val totalExpensePaise: Long,
        val extraProfitPaise: Long,
        val categorySlices: List<CategorySliceData>,
        val incomeCategoryGroups: List<CategoryTransactionGroup>,
        val expenseCategoryGroups: List<CategoryTransactionGroup>,
        val trendBuckets: List<TrendBucketData>,
        val budgetStatuses: List<BudgetStatusData>,
        val dueManualRules: List<RecurringRuleEntity>,
        val tagSummaries: List<TagSummary>,
        val monthOverMonth: MonthOverMonthSummary
    )

    private val baseDataFlow = combine(
        accounts,
        categories,
        transactions,
        reimbursements,
        recurringRules
    ) { accs, cats, txs, reimbs, rules ->
        BaseData(accs, cats, txs, reimbs, rules)
    }

    // Expensive analytics & chart bucketization only re-runs when window, accountFilter, custom range, or DB tables change (NOT on search typing!)
    private val analyticsFlow = combine(
        baseDataFlow,
        _selectedWindow,
        _accountFilter,
        _customDateRange
    ) { base, window, accountFilter, customRange ->
        val now = System.currentTimeMillis()
        val range = if (window == TimeWindow.CUSTOM && customRange != null) {
            val s = DateTimeUtils.startOfDayMillis(minOf(customRange.first, customRange.second))
            val e = DateTimeUtils.endOfDayMillis(maxOf(customRange.first, customRange.second))
            DateRange(s, e)
        } else {
            DateTimeUtils.windowRange(window, now)
        }
        val accountsMap = base.accounts.associateBy { it.id }

        // Keep all historical transactions & claims visible on Overview regardless of any account's As-On-Date balance cutoff
        val windowTxs = base.transactions.filter {
            it.timestampMillis in range.startMillis..range.endMillis
        }
        val windowClaims = base.reimbursements.filter {
            it.dateMillis in range.startMillis..range.endMillis
        }

        val totalIncome = windowTxs
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amountPaise }
        val txExpenseTotal = windowTxs
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountPaise }
        val claimExpenseTotal = windowClaims.sumOf { it.actualPaidPaise }
        val totalExpense = txExpenseTotal + claimExpenseTotal

        val extraProfit = base.reimbursements
            .filter { it.status == ReimbursementStatus.SETTLED && it.dateMillis in range.startMillis..range.endMillis }
            .sumOf { it.extraProfitPaise }

        val accountFilteredWindowTxs = windowTxs.filter { tx ->
            when (accountFilter) {
                AccountFilterMode.ALL -> true
                AccountFilterMode.BANK -> accountsMap[tx.accountId]?.type == AccountType.BANK
                AccountFilterMode.CASH -> accountsMap[tx.accountId]?.type == AccountType.CASH
                AccountFilterMode.CARD -> accountsMap[tx.accountId]?.type == AccountType.CREDIT_CARD
            }
        }
        val accountFilteredWindowClaims = windowClaims.filter { claim ->
            when (accountFilter) {
                AccountFilterMode.ALL -> true
                AccountFilterMode.BANK -> accountsMap[claim.paidFromAccountId]?.type == AccountType.BANK
                AccountFilterMode.CASH -> accountsMap[claim.paidFromAccountId]?.type == AccountType.CASH
                AccountFilterMode.CARD -> accountsMap[claim.paidFromAccountId]?.type == AccountType.CREDIT_CARD
            }
        }

        fun claimToDisplayExpense(claim: ReimbursementEntity): TransactionEntity {
            val accType = accountsMap[claim.paidFromAccountId]?.type
            return TransactionEntity(
                id = -claim.id,
                type = TransactionType.EXPENSE,
                amountPaise = claim.actualPaidPaise,
                purpose = "${claim.purpose} (Claim)",
                category = "Claims",
                paymentMode = when (accType) {
                    AccountType.CASH -> PaymentMode.CASH
                    AccountType.CREDIT_CARD -> PaymentMode.CARD
                    else -> PaymentMode.UPI
                },
                accountId = claim.paidFromAccountId,
                timestampMillis = claim.dateMillis,
                notes = claim.notes,
                receiptPath = claim.receiptPath
            )
        }

        val categoryColorMap = base.categories.associate { it.name to it.colorHex } +
            mapOf("Claims" to 0xFFA78BFAL)
        val fallbackColors = listOf(0xFFC5C0F7L, 0xFF60A5FAL, 0xFFF472B6L, 0xFFFBBF24L, 0xFF4ADE80L, 0xFFFF8A65L)

        // Expense category grouping includes paid Claim expenses for Total Expense breakdown & Donut chart
        val expenseTxsAll = windowTxs.filter { it.type == TransactionType.EXPENSE } +
            windowClaims.map(::claimToDisplayExpense)
        val expenseGroups = buildCategoryGroups(expenseTxsAll, categoryColorMap, fallbackColors)

        val incomeTxsAll = windowTxs.filter { it.type == TransactionType.INCOME }
        val incomeGroups = buildCategoryGroups(incomeTxsAll, categoryColorMap, fallbackColors)

        val donutExpenseTxs = accountFilteredWindowTxs.filter { it.type == TransactionType.EXPENSE } +
            accountFilteredWindowClaims.map(::claimToDisplayExpense)
        val donutGroups = buildCategoryGroups(donutExpenseTxs, categoryColorMap, fallbackColors)
        val slices = donutGroups.map {
            CategorySliceData(
                categoryName = it.categoryName,
                amountPaise = it.totalPaise,
                percentage = it.percentage,
                colorHex = it.colorHex
            )
        }

        val trendBuckets = buildTrendBucketsFast(
            window = window,
            txs = accountFilteredWindowTxs,
            claims = accountFilteredWindowClaims,
            startMillis = range.startMillis,
            endMillis = range.endMillis,
            nowMillis = now
        )

        val monthRange = DateTimeUtils.currentMonthRange(now)
        val monthExpenseByCat = HashMap<String, Long>()
        for (tx in base.transactions) {
            if (tx.type == TransactionType.EXPENSE &&
                tx.timestampMillis in monthRange.startMillis..monthRange.endMillis
            ) {
                monthExpenseByCat[tx.category] = (monthExpenseByCat[tx.category] ?: 0L) + tx.amountPaise
            }
        }

        val budgetStatuses = base.categories
            .filter { it.monthlyBudgetPaise != null && it.monthlyBudgetPaise > 0L }
            .map { cat ->
                val cap = cat.monthlyBudgetPaise!!
                val spent = monthExpenseByCat[cat.name] ?: 0L
                val ratio = spent.toFloat() / cap.toFloat()
                BudgetStatusData(
                    category = cat,
                    spentPaise = spent,
                    capPaise = cap,
                    ratio = ratio,
                    isWarning = ratio >= 0.80f && ratio <= 1.0f,
                    isExceeded = ratio > 1.0f
                )
            }
            .sortedByDescending { it.ratio }

        val endOfToday = DateTimeUtils.endOfDayMillis(now)
        val dueManual = base.recurringRules.filter {
            it.isActive && !it.autoLog && it.nextDueDateMillis <= endOfToday
        }

        val tagSummaries = TagUtils.buildTagSummaries(accountFilteredWindowTxs)
        val monthOverMonth = MonthOverMonthBuilder.build(base.transactions, now)

        AnalyticsSnapshot(
            selectedWindow = window,
            customDateRange = customRange,
            accountFilter = accountFilter,
            accountsById = accountsMap,
            accountFilteredWindowTxs = accountFilteredWindowTxs,
            totalIncomePaise = totalIncome,
            totalExpensePaise = totalExpense,
            extraProfitPaise = extraProfit,
            categorySlices = slices,
            incomeCategoryGroups = incomeGroups,
            expenseCategoryGroups = expenseGroups,
            trendBuckets = trendBuckets,
            budgetStatuses = budgetStatuses,
            dueManualRules = dueManual,
            tagSummaries = tagSummaries,
            monthOverMonth = monthOverMonth
        )
    }.flowOn(Dispatchers.Default)

    val overviewState: StateFlow<OverviewUiState> = combine(
        analyticsFlow,
        _selectedCategory,
        _searchQuery,
        _selectedTagFilter
    ) { analytics, categoryFilter, searchQuery, tagFilter ->
        val query = searchQuery.trim().lowercase()
        val normalizedTagFilter = tagFilter?.removePrefix("#")?.lowercase()
        val filteredTxs = analytics.accountFilteredWindowTxs.filter { tx ->
            val matchesCat = categoryFilter == null || tx.category.equals(categoryFilter, ignoreCase = true)
            val matchesTag = normalizedTagFilter == null ||
                TagUtils.extractTags(tx.notes).any { it.equals(normalizedTagFilter, ignoreCase = true) }
            val accName = analytics.accountsById[tx.accountId]?.name?.lowercase().orEmpty()
            val matchesQuery = query.isEmpty() ||
                tx.purpose.lowercase().contains(query) ||
                tx.category.lowercase().contains(query) ||
                tx.notes.lowercase().contains(query) ||
                tx.paymentMode.label.lowercase().contains(query) ||
                accName.contains(query)
            matchesCat && matchesTag && matchesQuery
        }

        OverviewUiState(
            selectedWindow = analytics.selectedWindow,
            customDateRange = analytics.customDateRange,
            accountFilter = analytics.accountFilter,
            selectedCategoryFilter = categoryFilter,
            selectedTagFilter = tagFilter,
            searchQuery = searchQuery,
            totalIncomePaise = analytics.totalIncomePaise,
            totalExpensePaise = analytics.totalExpensePaise,
            netFlowPaise = analytics.totalIncomePaise - analytics.totalExpensePaise,
            extraProfitPaise = analytics.extraProfitPaise,
            categorySlices = analytics.categorySlices,
            incomeCategoryGroups = analytics.incomeCategoryGroups,
            expenseCategoryGroups = analytics.expenseCategoryGroups,
            trendBuckets = analytics.trendBuckets,
            budgetStatuses = analytics.budgetStatuses,
            dueManualRules = analytics.dueManualRules,
            tagSummaries = analytics.tagSummaries,
            monthOverMonth = analytics.monthOverMonth,
            filteredTransactions = filteredTxs
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OverviewUiState())

    init {
        viewModelScope.launch {
            val logged = repository.processDueAutoRecurringRules()
            if (logged > 0) {
                emitMessage("Auto-logged $logged recurring ${if (logged == 1) "entry" else "entries"}")
            }
        }
        viewModelScope.launch {
            combine(accounts, settings) { accs, appSettings ->
                val liquid = accs.filter { it.type == AccountType.BANK || it.type == AccountType.CASH }
                    .sumOf { it.balancePaise }
                Triple(liquid, accs.size, appSettings?.isBalanceMasked ?: false)
            }
                .distinctUntilChanged()
                .collect {
                    onWidgetUpdate()
                }
        }
    }

    private fun buildCategoryGroups(
        txs: List<TransactionEntity>,
        categoryColorMap: Map<String, Long>,
        fallbackColors: List<Long>
    ): List<CategoryTransactionGroup> {
        if (txs.isEmpty()) return emptyList()
        val grouped = txs.groupBy { it.category }
        val grandTotal = txs.sumOf { it.amountPaise }.coerceAtLeast(1L)
        return grouped.entries
            .map { (cat, list) -> cat to list.sumOf { it.amountPaise } }
            .sortedByDescending { it.second }
            .mapIndexed { idx, (cat, total) ->
                CategoryTransactionGroup(
                    categoryName = cat,
                    totalPaise = total,
                    percentage = total.toFloat() / grandTotal.toFloat(),
                    colorHex = categoryColorMap[cat] ?: fallbackColors[idx % fallbackColors.size],
                    transactions = grouped[cat].orEmpty()
                )
            }
    }

    // O(N) single-pass bucket builder
    private fun buildTrendBucketsFast(
        window: TimeWindow,
        txs: List<TransactionEntity>,
        claims: List<ReimbursementEntity>,
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long
    ): List<TrendBucketData> {
        val buckets = mutableListOf<TrendBucketData>()
        val dayMs = 86_400_000L
        val customDaySpan = if (window == TimeWindow.CUSTOM) {
            (((DateTimeUtils.startOfDayMillis(endMillis) - DateTimeUtils.startOfDayMillis(startMillis)) / dayMs).toInt() + 1)
                .coerceIn(1, 366)
        } else 0
        val useDailyBuckets = window == TimeWindow.SEVEN_DAYS ||
            window == TimeWindow.ONE_MONTH ||
            (window == TimeWindow.CUSTOM && customDaySpan <= 45)
        if (useDailyBuckets) {
            val dayCount = when (window) {
                TimeWindow.SEVEN_DAYS -> 7
                TimeWindow.ONE_MONTH -> 30
                TimeWindow.CUSTOM -> customDaySpan
                else -> 30
            }
            val firstDayMillis = if (window == TimeWindow.CUSTOM) {
                DateTimeUtils.startOfDayMillis(startMillis)
            } else {
                Calendar.getInstance().apply {
                    timeInMillis = DateTimeUtils.startOfDayMillis(nowMillis)
                    add(Calendar.DAY_OF_YEAR, -(dayCount - 1))
                }.timeInMillis
            }
            val incomeByDay = LongArray(dayCount)
            val expenseByDay = LongArray(dayCount)

            for (tx in txs) {
                val txDay = DateTimeUtils.startOfDayMillis(tx.timestampMillis)
                val idx = ((txDay - firstDayMillis) / dayMs).toInt()
                if (idx in 0 until dayCount) {
                    if (tx.type == TransactionType.INCOME) incomeByDay[idx] += tx.amountPaise
                    else if (tx.type == TransactionType.EXPENSE) expenseByDay[idx] += tx.amountPaise
                }
            }
            for (claim in claims) {
                val claimDay = DateTimeUtils.startOfDayMillis(claim.dateMillis)
                val idx = ((claimDay - firstDayMillis) / dayMs).toInt()
                if (idx in 0 until dayCount) {
                    expenseByDay[idx] += claim.actualPaidPaise
                }
            }

            val cal = Calendar.getInstance().apply { timeInMillis = firstDayMillis }
            for (i in 0 until dayCount) {
                val fullDate = DateTimeUtils.formatDateShort(cal.timeInMillis)
                val axisLabel = if (dayCount <= 10) fullDate else fullDate.substringBefore(" ")
                buckets.add(
                    TrendBucketData(
                        label = axisLabel,
                        inspectLabel = fullDate,
                        incomePaise = incomeByDay[i],
                        expensePaise = expenseByDay[i]
                    )
                )
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        } else {
            val monthCount = when (window) {
                TimeWindow.THREE_MONTHS -> 3
                TimeWindow.SIX_MONTHS -> 6
                TimeWindow.CURRENT_FY -> 12
                TimeWindow.CUSTOM -> (customDaySpan / 30).coerceIn(2, 12)
                TimeWindow.SEVEN_DAYS, TimeWindow.ONE_MONTH -> 6
            }
            val startCal = Calendar.getInstance().apply {
                timeInMillis = if (window == TimeWindow.CURRENT_FY || window == TimeWindow.CUSTOM) startMillis else nowMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (window != TimeWindow.CURRENT_FY) {
                    add(Calendar.MONTH, -(monthCount - 1))
                }
            }
            val startYear = startCal.get(Calendar.YEAR)
            val startMonth = startCal.get(Calendar.MONTH)
            val incomeByMonth = LongArray(monthCount)
            val expenseByMonth = LongArray(monthCount)
            val txCal = Calendar.getInstance()

            for (tx in txs) {
                if (tx.type != TransactionType.INCOME && tx.type != TransactionType.EXPENSE) continue
                txCal.timeInMillis = tx.timestampMillis
                val idx = (txCal.get(Calendar.YEAR) - startYear) * 12 + (txCal.get(Calendar.MONTH) - startMonth)
                if (idx in 0 until monthCount) {
                    if (tx.type == TransactionType.INCOME) incomeByMonth[idx] += tx.amountPaise
                    else expenseByMonth[idx] += tx.amountPaise
                }
            }
            for (claim in claims) {
                txCal.timeInMillis = claim.dateMillis
                val idx = (txCal.get(Calendar.YEAR) - startYear) * 12 + (txCal.get(Calendar.MONTH) - startMonth)
                if (idx in 0 until monthCount) {
                    expenseByMonth[idx] += claim.actualPaidPaise
                }
            }

            val cal = Calendar.getInstance().apply { timeInMillis = startCal.timeInMillis }
            for (i in 0 until monthCount) {
                val monthFull = DateTimeUtils.formatMonthShort(cal.timeInMillis)
                buckets.add(
                    TrendBucketData(
                        label = monthFull.substringBefore(" "),
                        inspectLabel = monthFull,
                        incomePaise = incomeByMonth[i],
                        expensePaise = expenseByMonth[i]
                    )
                )
                cal.add(Calendar.MONTH, 1)
            }
        }
        return buckets
    }

    // --- Filters & Settings ---
    fun selectWindow(window: TimeWindow) {
        _selectedWindow.value = window
    }

    fun selectCustomDateRange(startMillis: Long, endMillis: Long) {
        val s = minOf(startMillis, endMillis)
        val e = maxOf(startMillis, endMillis)
        _customDateRange.value = s to e
        _selectedWindow.value = TimeWindow.CUSTOM
    }

    fun selectAccountFilter(filter: AccountFilterMode) {
        _accountFilter.value = filter
    }

    fun selectCategoryFilter(category: String?) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
    }

    fun selectTagFilter(tag: String?) {
        val normalized = tag?.removePrefix("#")?.takeIf { it.isNotBlank() }
        _selectedTagFilter.value = if (
            normalized != null && _selectedTagFilter.value?.equals(normalized, ignoreCase = true) == true
        ) null else normalized
    }

    fun applyCategoryFilterExact(category: String?) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setDarkTheme(isDark: Boolean) = viewModelScope.launch {
        settingsRepository.setDarkTheme(isDark)
    }

    fun toggleBalanceMasked() = viewModelScope.launch {
        settingsRepository.toggleBalanceMasked()
    }

    fun submitPinUnlock(pin: String) = viewModelScope.launch {
        if (settingsRepository.verifyPin(pin)) {
            _pinError.value = null
            _isUnlocked.value = true
        } else {
            _pinError.value = "Incorrect PIN. Try again."
        }
    }

    fun unlockWithBiometric() {
        _pinError.value = null
        _isUnlocked.value = true
    }

    fun setPin(pin: String) = viewModelScope.launch {
        settingsRepository.setPinLock(pin)
        _isUnlocked.value = true
        emitMessage("4-digit PIN lock enabled")
    }

    fun disablePin() = viewModelScope.launch {
        settingsRepository.disablePinLock()
        emitMessage("PIN lock disabled")
    }

    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setBiometricEnabled(enabled)
        emitMessage(if (enabled) "Biometric unlock enabled" else "Biometric unlock disabled")
    }

    fun onBackupExported() = viewModelScope.launch {
        settingsRepository.recordBackupExported()
    }

    fun dismissBackupNudge() = viewModelScope.launch {
        settingsRepository.dismissBackupNudge()
    }

    fun setNotificationCaptureEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setNotificationCaptureEnabled(enabled)
        emitMessage(
            if (enabled) "On-device UPI & bank alert capture enabled"
            else "UPI & bank alert capture paused"
        )
    }

    fun setTabVisible(tabKey: String, visible: Boolean) = viewModelScope.launch {
        settingsRepository.setTabVisible(tabKey, visible)
    }

    fun resetVisibleTabs() = viewModelScope.launch {
        settingsRepository.resetHiddenTabs()
        emitMessage("All main screen tabs restored")
    }

    fun setCardUtilizationAlertPercent(percent: Int) = viewModelScope.launch {
        settingsRepository.setCardUtilizationAlertPercent(percent)
        emitMessage(
            if (percent <= 0) "Card utilization alerts turned off"
            else "Card utilization alert set to $percent%"
        )
    }

    // --- Accounts ---
    fun saveAccount(
        id: Long = 0L,
        name: String,
        type: AccountType,
        openingBalancePaise: Long,
        openingBalanceDateMillis: Long?,
        creditLimitPaise: Long = 0L,
        billingCycleDay: Int = 1,
        dueDayOfMonth: Int = 15
    ) = viewModelScope.launch {
        val normalizedDate = openingBalanceDateMillis?.let { DateTimeUtils.startOfDayMillis(it) }
        if (id == 0L) {
            repository.addAccount(
                AccountEntity(
                    name = name.trim(),
                    type = type,
                    balancePaise = openingBalancePaise,
                    openingBalancePaise = openingBalancePaise,
                    openingBalanceDateMillis = normalizedDate,
                    creditLimitPaise = creditLimitPaise,
                    billingCycleDay = billingCycleDay.coerceIn(1, 31),
                    dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31)
                )
            )
            emitMessage("Account \"$name\" added")
        } else {
            val existing = accounts.value.firstOrNull { it.id == id }
            repository.updateAccount(
                AccountEntity(
                    id = id,
                    name = name.trim(),
                    type = type,
                    balancePaise = openingBalancePaise,
                    openingBalancePaise = openingBalancePaise,
                    openingBalanceDateMillis = normalizedDate,
                    creditLimitPaise = creditLimitPaise,
                    billingCycleDay = billingCycleDay.coerceIn(1, 31),
                    dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31),
                    createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis()
                )
            )
            emitMessage("Account \"$name\" updated")
        }
    }

    fun reconcileAccount(account: AccountEntity, actualBalancePaise: Long) = viewModelScope.launch {
        val diff = actualBalancePaise - account.balancePaise
        if (diff == 0L) {
            emitMessage("${account.name} already matches actual balance")
            return@launch
        }
        val isCredit = diff > 0L
        val mode = when (account.type) {
            AccountType.CASH -> PaymentMode.CASH
            AccountType.CREDIT_CARD -> PaymentMode.CARD
            AccountType.BANK -> PaymentMode.NET_BANKING
        }
        repository.addTransaction(
            TransactionEntity(
                type = if (isCredit) TransactionType.INCOME else TransactionType.EXPENSE,
                amountPaise = abs(diff),
                purpose = "Balance Reconciliation",
                category = if (isCredit) "Other" else "Other",
                paymentMode = mode,
                accountId = account.id,
                timestampMillis = System.currentTimeMillis(),
                notes = "Reconciled ${account.name} to match statement"
            )
        )
        emitMessage("Reconciled ${account.name} (${if (diff > 0) "+" else "-"}difference logged)")
    }

    fun deleteAccount(account: AccountEntity) = viewModelScope.launch {
        repository.deleteAccount(account)
        emitMessage("Deleted \"${account.name}\"")
    }

    // --- Categories & Budgets ---
    fun addCustomCategory(
        name: String,
        isExpenseCategory: Boolean,
        colorHex: Long,
        monthlyBudgetPaise: Long?
    ) = viewModelScope.launch {
        repository.addCategory(
            CategoryEntity(
                name = name.trim(),
                isExpenseCategory = isExpenseCategory,
                isCustom = true,
                colorHex = colorHex,
                monthlyBudgetPaise = if (isExpenseCategory) monthlyBudgetPaise else null
            )
        )
        emitMessage("${if (isExpenseCategory) "Expense" else "Income"} category \"$name\" added")
    }

    fun deleteCategory(category: CategoryEntity) = viewModelScope.launch {
        repository.deleteCategory(category)
        emitMessage("Category \"${category.name}\" deleted")
    }

    fun updateCategoryBudget(category: CategoryEntity, monthlyBudgetPaise: Long?) = viewModelScope.launch {
        repository.updateCategoryBudget(category, monthlyBudgetPaise)
        emitMessage(
            if (monthlyBudgetPaise != null) "Budget updated for ${category.name}"
            else "Budget removed for ${category.name}"
        )
    }

    // --- Transactions ---
    fun saveTransaction(
        id: Long = 0L,
        type: TransactionType,
        amountPaise: Long,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        toAccountId: Long? = null,
        timestampMillis: Long = System.currentTimeMillis(),
        notes: String = "",
        receiptPath: String? = null
    ) = viewModelScope.launch {
        val entity = TransactionEntity(
            id = id,
            type = type,
            amountPaise = amountPaise,
            purpose = purpose.trim(),
            category = category,
            paymentMode = paymentMode,
            accountId = accountId,
            toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
            timestampMillis = timestampMillis,
            notes = notes.trim(),
            receiptPath = receiptPath
        )
        if (id == 0L) {
            repository.addTransaction(entity)
            emitMessage("${type.name.lowercase().replaceFirstChar { it.uppercase() }} saved")
        } else {
            repository.updateTransaction(entity)
            emitMessage("Transaction updated")
        }
    }

    fun saveSplitExpense(
        mySharePaise: Long,
        friendShares: List<Pair<String, Long>>,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        timestampMillis: Long,
        notes: String,
        receiptPath: String?
    ) = viewModelScope.launch {
        val cleanPurpose = purpose.trim().ifBlank { category }
        val ownerExpense = TransactionEntity(
            type = TransactionType.EXPENSE,
            amountPaise = mySharePaise,
            purpose = "$cleanPurpose (Your split share)",
            category = category,
            paymentMode = paymentMode,
            accountId = accountId,
            timestampMillis = timestampMillis,
            notes = notes.trim().ifBlank {
                "Split with ${friendShares.joinToString(", ") { it.first }}"
            },
            receiptPath = receiptPath
        )
        val receivables = friendShares.map { (party, sharePaise) ->
            LedgerEntryEntity(
                type = LedgerType.RECEIVABLE,
                partyName = party.trim(),
                totalAmountPaise = sharePaise,
                dueDateMillis = null,
                linkedAccountId = accountId,
                notes = "Split bill: $cleanPurpose",
                createdAtMillis = timestampMillis
            )
        }
        repository.addSplitExpense(ownerExpense, receivables)
        emitMessage("Saved your share + ${receivables.size} ledger ${if (receivables.size == 1) "receivable" else "receivables"}")
    }

    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch {
        repository.deleteTransaction(tx)
        emitMessage(
            msg = "Transaction deleted",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.restoreTransactions(listOf(tx))
                    emitMessage("Transaction restored")
                }
            }
        )
    }

    fun duplicateTransaction(tx: TransactionEntity) = viewModelScope.launch {
        val copy = tx.copy(
            id = 0L,
            timestampMillis = System.currentTimeMillis()
        )
        repository.addTransaction(copy)
        emitMessage("Duplicated \"${tx.purpose.ifBlank { tx.category }}\" to today")
    }

    fun bulkUpdateTransactionCategory(txs: List<TransactionEntity>, newCategory: String) = viewModelScope.launch {
        val valid = txs.filter { it.id > 0L && it.type != TransactionType.TRANSFER }
        if (valid.isEmpty()) {
            emitMessage("No editable transactions selected")
            return@launch
        }
        repository.bulkUpdateTransactionCategory(valid, newCategory)
        emitMessage("Updated category to $newCategory for ${valid.size} items")
    }

    fun bulkAppendTag(txs: List<TransactionEntity>, rawTag: String) = viewModelScope.launch {
        val clean = rawTag.trim().removePrefix("#").replace(Regex("[^A-Za-z0-9_]"), "")
        if (clean.isBlank()) {
            emitMessage("Enter a valid tag (letters, numbers, underscore)")
            return@launch
        }
        val valid = txs.filter { it.id > 0L }
        if (valid.isEmpty()) return@launch
        repository.bulkAppendTagToTransactions(valid, clean)
        emitMessage("Tagged ${valid.size} items with #$clean")
    }

    fun bulkDeleteTransactions(txs: List<TransactionEntity>) = viewModelScope.launch {
        val valid = txs.filter { it.id > 0L }
        if (valid.isEmpty()) return@launch
        repository.bulkDeleteTransactions(valid)
        emitMessage(
            msg = "Deleted ${valid.size} ${if (valid.size == 1) "transaction" else "transactions"}",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.restoreTransactions(valid)
                    emitMessage("Restored ${valid.size} ${if (valid.size == 1) "transaction" else "transactions"}")
                }
            }
        )
    }

    fun saveBatchExpenses(items: List<TransactionEntity>) = viewModelScope.launch {
        if (items.isEmpty()) return@launch
        repository.addTransactionsBatch(items)
        emitMessage("Saved ${items.size} ${if (items.size == 1) "expense" else "expenses"}")
    }

    fun importCsvTransactions(items: List<TransactionEntity>) = viewModelScope.launch {
        if (items.isEmpty()) return@launch
        repository.addTransactionsBatch(items)
        emitMessage("Imported ${items.size} statement ${if (items.size == 1) "transaction" else "transactions"}")
    }

    // --- Reimbursements ---
    fun saveReimbursement(
        id: Long = 0L,
        purpose: String,
        dateMillis: Long,
        paidFromAccountId: Long,
        actualPaidPaise: Long,
        chargedToOfficePaise: Long,
        notes: String,
        receiptPath: String? = null
    ) = viewModelScope.launch {
        if (id == 0L) {
            repository.addReimbursement(
                ReimbursementEntity(
                    purpose = purpose.trim(),
                    dateMillis = dateMillis,
                    paidFromAccountId = paidFromAccountId,
                    actualPaidPaise = actualPaidPaise,
                    chargedToOfficePaise = chargedToOfficePaise,
                    notes = notes.trim(),
                    receiptPath = receiptPath
                )
            )
            emitMessage("Reimbursement logged & paid account deducted")
        } else {
            val existing = reimbursements.value.firstOrNull { it.id == id }
            repository.updateReimbursement(
                ReimbursementEntity(
                    id = id,
                    purpose = purpose.trim(),
                    dateMillis = dateMillis,
                    paidFromAccountId = paidFromAccountId,
                    actualPaidPaise = actualPaidPaise,
                    chargedToOfficePaise = chargedToOfficePaise,
                    settledAmountPaise = existing?.settledAmountPaise ?: 0L,
                    preferredSettlementAccountId = existing?.preferredSettlementAccountId,
                    notes = notes.trim(),
                    receiptPath = receiptPath
                )
            )
            emitMessage("Reimbursement updated")
        }
    }

    fun deleteReimbursement(item: ReimbursementEntity) = viewModelScope.launch {
        val payoutsSnapshot = repository.getPayoutsForReimbursementOnce(item.id)
        repository.deleteReimbursement(item)
        emitMessage(
            msg = "Claim \"${item.purpose}\" deleted",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.restoreReimbursementWithPayouts(item, payoutsSnapshot)
                    emitMessage("Claim restored")
                }
            }
        )
    }

    fun settleReimbursement(id: Long, amountPaise: Long, targetAccountId: Long, notes: String) = viewModelScope.launch {
        repository.settleReimbursement(id, amountPaise, targetAccountId, notes)
        emitMessage("Claim payout credited to account")
    }

    fun batchSettleReimbursements(ids: List<Long>, targetAccountId: Long) = viewModelScope.launch {
        repository.batchSettleReimbursements(ids, targetAccountId)
        emitMessage("Batch settled ${ids.size} claims")
    }

    // --- Ledger ---
    fun saveLedgerEntry(
        type: LedgerType,
        partyName: String,
        totalAmountPaise: Long,
        dueDateMillis: Long?,
        linkedAccountId: Long?,
        notes: String,
        adjustLinkedAccountNow: Boolean,
        createdAtMillis: Long = System.currentTimeMillis()
    ) = viewModelScope.launch {
        repository.addLedgerEntry(
            LedgerEntryEntity(
                type = type,
                partyName = partyName.trim(),
                totalAmountPaise = totalAmountPaise,
                dueDateMillis = dueDateMillis,
                linkedAccountId = linkedAccountId,
                notes = notes.trim(),
                createdAtMillis = createdAtMillis
            ),
            adjustLinkedAccountNow = adjustLinkedAccountNow
        )
        emitMessage("${if (type == LedgerType.RECEIVABLE) "Receivable" else "Payable"} saved for ${partyName.trim()}")
    }

    fun deleteLedgerEntry(entry: LedgerEntryEntity) = viewModelScope.launch {
        val settlementsSnapshot = repository.getSettlementsForLedgerEntryOnce(entry.id)
        repository.deleteLedgerEntry(entry)
        emitMessage(
            msg = "Ledger entry deleted",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.restoreLedgerEntryWithSettlements(entry, settlementsSnapshot)
                    emitMessage("Ledger entry restored")
                }
            }
        )
    }

    fun deleteLedgerSettlement(settlement: LedgerSettlementEntity) = viewModelScope.launch {
        repository.deleteLedgerSettlement(settlement)
        emitMessage("Payment record deleted")
    }

    fun recordLedgerSettlement(
        entryId: Long,
        amountPaise: Long,
        accountId: Long,
        notes: String,
        dateMillis: Long = System.currentTimeMillis()
    ) = viewModelScope.launch {
        repository.recordLedgerSettlement(entryId, amountPaise, accountId, notes, dateMillis)
        emitMessage("Settlement recorded")
    }

    fun recordPartyPaymentOrReceipt(
        partyName: String,
        isReceivedFromParty: Boolean,
        amountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long,
        notes: String,
        dueDateMillis: Long? = null
    ) = viewModelScope.launch {
        repository.recordPartyPaymentOrReceipt(
            partyName = partyName,
            isReceivedFromParty = isReceivedFromParty,
            amountPaise = amountPaise,
            accountId = accountId,
            adjustAccountNow = adjustAccountNow,
            dateMillis = dateMillis,
            notes = notes,
            dueDateMillis = dueDateMillis
        )
        val cleanParty = partyName.trim()
        emitMessage(
            if (isReceivedFromParty) "Recorded receipt from $cleanParty"
            else "Recorded payment to $cleanParty"
        )
    }

    fun topUpLedgerEntry(
        entryId: Long,
        additionalAmountPaise: Long,
        accountId: Long?,
        adjustAccountNow: Boolean,
        dateMillis: Long = System.currentTimeMillis()
    ) = viewModelScope.launch {
        repository.topUpLedgerEntry(entryId, additionalAmountPaise, accountId, adjustAccountNow, dateMillis)
        emitMessage("Ledger balance updated")
    }

    // --- Investments (Demat) ---
    fun addInvestment(
        dematName: String,
        assetName: String,
        assetType: InvestmentAssetType,
        investedAmountPaise: Long,
        currentValuePaise: Long,
        sourceAccountId: Long?,
        deductSourceAccountNow: Boolean,
        investedDateMillis: Long,
        notes: String
    ) = viewModelScope.launch {
        repository.addInvestment(
            InvestmentEntity(
                dematName = dematName.trim(),
                assetName = assetName.trim(),
                assetType = assetType,
                investedAmountPaise = investedAmountPaise,
                currentValuePaise = currentValuePaise,
                realizedProfitPaise = 0L,
                status = InvestmentStatus.ACTIVE,
                sourceAccountId = sourceAccountId,
                investedDateMillis = investedDateMillis,
                notes = notes.trim()
            ),
            deductSourceAccountNow = deductSourceAccountNow
        )
        emitMessage("Investment \"$assetName\" added to $dematName")
    }

    fun updateInvestment(investment: InvestmentEntity) = viewModelScope.launch {
        repository.updateInvestment(investment)
        emitMessage("Updated \"${investment.assetName}\"")
    }

    fun exitInvestment(investmentId: Long, exitValuePaise: Long, creditAccountId: Long?) = viewModelScope.launch {
        repository.exitInvestment(investmentId, exitValuePaise, creditAccountId)
        emitMessage("Booked profit/exit for investment")
    }

    fun deleteInvestment(investment: InvestmentEntity) = viewModelScope.launch {
        repository.deleteInvestment(investment)
        emitMessage("Deleted \"${investment.assetName}\"")
    }

    // --- Recurring Rules ---
    fun saveRecurringRule(
        id: Long = 0L,
        title: String,
        type: TransactionType,
        amountPaise: Long,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        frequency: RecurringFrequency,
        nextDueDateMillis: Long,
        autoLog: Boolean
    ) = viewModelScope.launch {
        val rule = RecurringRuleEntity(
            id = id,
            title = title.trim(),
            type = type,
            amountPaise = amountPaise,
            category = category,
            paymentMode = paymentMode,
            accountId = accountId,
            frequency = frequency,
            nextDueDateMillis = nextDueDateMillis,
            autoLog = autoLog
        )
        if (id == 0L) repository.addRecurringRule(rule) else repository.updateRecurringRule(rule)
        emitMessage("Recurring rule saved")
    }

    fun deleteRecurringRule(rule: RecurringRuleEntity) = viewModelScope.launch {
        repository.deleteRecurringRule(rule)
        emitMessage("Recurring rule deleted")
    }

    fun logManualRecurring(rule: RecurringRuleEntity) = viewModelScope.launch {
        repository.logManualRecurringRule(rule)
        emitMessage("Logged \"${rule.title}\"")
    }

    fun skipManualRecurring(rule: RecurringRuleEntity) = viewModelScope.launch {
        repository.skipManualRecurringRule(rule)
        emitMessage("Skipped \"${rule.title}\" to next cycle")
    }

    // --- Voice Save ---
    fun saveVoiceParsedEntry(
        entry: ParsedVoiceEntry,
        adjustLedgerAccountNow: Boolean = true
    ) {
        val amount = entry.amountPaise ?: return
        val accId = entry.accountId ?: accounts.value.firstOrNull()?.id ?: return
        when (entry.entryType) {
            VoiceEntryType.EXPENSE -> saveTransaction(
                type = TransactionType.EXPENSE,
                amountPaise = amount,
                purpose = entry.purpose.ifBlank { entry.category },
                category = entry.category,
                paymentMode = entry.paymentMode,
                accountId = accId
            )
            VoiceEntryType.INCOME -> saveTransaction(
                type = TransactionType.INCOME,
                amountPaise = amount,
                purpose = entry.purpose.ifBlank { entry.category },
                category = entry.category,
                paymentMode = entry.paymentMode,
                accountId = accId
            )
            VoiceEntryType.TRANSFER -> {
                val targetId = entry.toAccountId ?: accounts.value.firstOrNull { it.id != accId }?.id ?: return
                saveTransaction(
                    type = TransactionType.TRANSFER,
                    amountPaise = amount,
                    purpose = entry.purpose.ifBlank { "Self-Transfer" },
                    category = "Transfer",
                    paymentMode = entry.paymentMode,
                    accountId = accId,
                    toAccountId = targetId
                )
            }
            VoiceEntryType.RECEIVABLE -> saveLedgerEntry(
                type = LedgerType.RECEIVABLE,
                partyName = entry.partyName.ifBlank { "Contact" },
                totalAmountPaise = amount,
                dueDateMillis = null,
                linkedAccountId = accId,
                notes = entry.purpose,
                adjustLinkedAccountNow = adjustLedgerAccountNow
            )
            VoiceEntryType.PAYABLE -> saveLedgerEntry(
                type = LedgerType.PAYABLE,
                partyName = entry.partyName.ifBlank { "Contact" },
                totalAmountPaise = amount,
                dueDateMillis = null,
                linkedAccountId = accId,
                notes = entry.purpose,
                adjustLinkedAccountNow = adjustLedgerAccountNow
            )
            VoiceEntryType.REIMBURSEMENT -> saveReimbursement(
                purpose = entry.purpose.ifBlank { "Internship Claim" },
                dateMillis = System.currentTimeMillis(),
                paidFromAccountId = accId,
                actualPaidPaise = amount,
                chargedToOfficePaise = entry.chargedToOfficePaise ?: amount,
                notes = "Added via voice"
            )
        }
    }

    // --- Voice Shortcuts ---
    fun saveVoiceShortcut(
        keyword: String,
        category: String,
        paymentMode: PaymentMode? = null,
        accountId: Long? = null
    ) = viewModelScope.launch {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isBlank()) return@launch
        repository.addVoiceShortcut(
            VoiceShortcutEntity(
                keyword = cleanKeyword,
                category = category,
                paymentMode = paymentMode,
                accountId = accountId
            )
        )
        emitMessage("Shortcut \"$cleanKeyword\" → $category saved")
    }

    fun deleteVoiceShortcut(shortcut: VoiceShortcutEntity) = viewModelScope.launch {
        repository.deleteVoiceShortcut(shortcut)
        emitMessage("Removed shortcut \"${shortcut.keyword}\"")
    }

    fun saveVoiceBatchEntries(entries: List<ParsedVoiceEntry>) {
        val txList = mutableListOf<TransactionEntity>()
        entries.forEach { entry ->
            val amt = entry.amountPaise ?: return@forEach
            val accId = entry.accountId ?: accounts.value.firstOrNull()?.id ?: return@forEach
            if (entry.entryType == VoiceEntryType.EXPENSE || entry.entryType == VoiceEntryType.INCOME) {
                txList.add(
                    TransactionEntity(
                        type = if (entry.entryType == VoiceEntryType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                        amountPaise = amt,
                        purpose = entry.purpose.ifBlank { entry.category },
                        category = entry.category,
                        paymentMode = entry.paymentMode,
                        accountId = accId
                    )
                )
            } else {
                saveVoiceParsedEntry(entry, adjustLedgerAccountNow = true)
            }
        }
        if (txList.isNotEmpty()) {
            saveBatchExpenses(txList)
        }
    }

    // --- Captured Notifications (1-Tap Queue) ---
    fun quickApproveCaptured(item: PendingCapturedNotificationEntity) = viewModelScope.launch {
        val accId = item.suggestedAccountId
            ?: accounts.value.firstOrNull { acc ->
                when (item.paymentMode) {
                    PaymentMode.CASH -> acc.type == AccountType.CASH
                    PaymentMode.CARD -> acc.type == AccountType.CREDIT_CARD
                    else -> acc.type == AccountType.BANK
                }
            }?.id
            ?: accounts.value.firstOrNull()?.id
        if (accId == null) {
            emitMessage("Please create an account first")
            return@launch
        }
        val tx = TransactionEntity(
            type = item.type,
            amountPaise = item.amountPaise,
            purpose = item.purpose.ifBlank { item.category },
            category = item.category.ifBlank { "Other" },
            paymentMode = item.paymentMode,
            accountId = accId,
            timestampMillis = item.capturedAtMillis,
            notes = "Captured from ${item.appLabel}"
        )
        repository.approveCapturedAsTransaction(item.id, tx)
        emitMessage("Approved ${item.purpose} (${item.category})")
    }

    fun approveCapturedAsTransaction(
        captureId: Long,
        type: TransactionType,
        amountPaise: Long,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        timestampMillis: Long,
        notes: String,
        shortcutKeyword: String? = null
    ) = viewModelScope.launch {
        val tx = TransactionEntity(
            type = type,
            amountPaise = amountPaise,
            purpose = purpose.trim().ifBlank { category },
            category = category,
            paymentMode = paymentMode,
            accountId = accountId,
            timestampMillis = timestampMillis,
            notes = notes.trim()
        )
        repository.approveCapturedAsTransaction(captureId, tx)
        val cleanKeyword = shortcutKeyword?.trim().orEmpty()
        if (cleanKeyword.isNotBlank()) {
            repository.addVoiceShortcut(
                VoiceShortcutEntity(
                    keyword = cleanKeyword,
                    category = category,
                    paymentMode = paymentMode,
                    accountId = accountId
                )
            )
        }
        emitMessage("Approved & saved to ${category}")
    }

    fun approveCapturedAsReimbursement(
        captureId: Long,
        purpose: String,
        dateMillis: Long,
        paidFromAccountId: Long,
        actualPaidPaise: Long,
        chargedToOfficePaise: Long,
        notes: String
    ) = viewModelScope.launch {
        val claim = ReimbursementEntity(
            purpose = purpose.trim().ifBlank { "Captured Claim" },
            dateMillis = dateMillis,
            paidFromAccountId = paidFromAccountId,
            actualPaidPaise = actualPaidPaise,
            chargedToOfficePaise = chargedToOfficePaise,
            notes = notes.trim()
        )
        repository.approveCapturedAsReimbursement(captureId, claim)
        emitMessage("Approved & logged as office claim")
    }

    fun dismissCaptured(item: PendingCapturedNotificationEntity) = viewModelScope.launch {
        repository.dismissCapturedNotification(item)
    }

    fun clearAllCaptured() = viewModelScope.launch {
        repository.clearAllCapturedNotifications()
        emitMessage("Cleared captured alert queue")
    }

    fun parseAndQueueBankAlert(
        rawText: String,
        sourceLabel: String = "Pasted Alert"
    ) = viewModelScope.launch {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) {
            emitMessage("Please paste or share a bank/UPI alert message")
            return@launch
        }
        val parsed = BankNotificationParser.parseSharedAlertText(
            rawText = cleaned,
            sourceLabel = sourceLabel,
            accounts = accounts.value,
            availableCategories = categories.value.map { it.name }.ifEmpty {
                listOf("Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other")
            },
            shortcuts = voiceShortcuts.value
        )
        if (parsed == null) {
            emitMessage("Could not detect a bank/UPI debit or credit amount in that text")
            return@launch
        }
        val inserted = repository.enqueueCapturedNotification(
            PendingCapturedNotificationEntity(
                packageName = "shared.alert",
                appLabel = parsed.appLabel,
                rawTitle = sourceLabel,
                rawText = cleaned.take(400),
                type = parsed.type,
                amountPaise = parsed.amountPaise,
                purpose = parsed.purpose,
                category = parsed.category,
                paymentMode = parsed.paymentMode,
                suggestedAccountId = parsed.suggestedAccountId,
                capturedAtMillis = System.currentTimeMillis(),
                dedupeHash = parsed.dedupeHash
            )
        )
        emitMessage(
            if (inserted) "Queued ${parsed.purpose} for 1-tap approval on Home"
            else "Alert already queued for review"
        )
    }

    // --- Backup & Restore ---
    suspend fun exportJsonBackup(): String = repository.exportJsonBackup()

    fun importJsonBackup(jsonString: String) = viewModelScope.launch {
        repository.importJsonBackup(jsonString)
            .onSuccess { emitMessage(it) }
            .onFailure { emitMessage("Import failed: ${it.message ?: "Invalid JSON"}") }
    }

    // --- Card EMIs ---
    fun saveCardEmi(
        id: Long = 0L,
        cardAccountId: Long,
        title: String,
        totalPrincipalPaise: Long,
        monthlyInstallmentPaise: Long,
        totalMonths: Int,
        paidMonths: Int = 0,
        startDateMillis: Long = System.currentTimeMillis(),
        notes: String = ""
    ) = viewModelScope.launch {
        val entity = CardEmiEntity(
            id = id,
            cardAccountId = cardAccountId,
            title = title.trim(),
            totalPrincipalPaise = totalPrincipalPaise,
            monthlyInstallmentPaise = monthlyInstallmentPaise,
            totalMonths = totalMonths.coerceAtLeast(1),
            paidMonths = paidMonths.coerceIn(0, totalMonths.coerceAtLeast(1)),
            startDateMillis = startDateMillis,
            notes = notes.trim()
        )
        if (id == 0L) {
            repository.addCardEmi(entity)
            emitMessage("EMI \"${entity.title}\" added")
        } else {
            repository.updateCardEmi(entity)
            emitMessage("EMI \"${entity.title}\" updated")
        }
    }

    fun recordEmiInstallment(emi: CardEmiEntity, logAsCardExpense: Boolean) = viewModelScope.launch {
        val ok = repository.recordCardEmiInstallment(emi, logAsCardExpense)
        if (ok) {
            emitMessage(
                if (logAsCardExpense) "EMI ${emi.paidMonths + 1}/${emi.totalMonths} paid & logged as card expense"
                else "EMI ${emi.paidMonths + 1}/${emi.totalMonths} marked paid"
            )
        }
    }

    fun deleteCardEmi(emi: CardEmiEntity) = viewModelScope.launch {
        repository.deleteCardEmi(emi)
        emitMessage(
            msg = "EMI \"${emi.title}\" deleted",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.addCardEmi(emi)
                    emitMessage("EMI restored")
                }
            }
        )
    }

    // --- Savings Goals ---
    fun saveSavingsGoal(
        id: Long = 0L,
        name: String,
        targetAmountPaise: Long,
        savedAmountPaise: Long,
        targetDateMillis: Long?,
        linkedAccountId: Long?,
        colorHex: Long = 0xFF4ADE80L,
        notes: String = ""
    ) = viewModelScope.launch {
        val goal = SavingsGoalEntity(
            id = id,
            name = name.trim(),
            targetAmountPaise = targetAmountPaise,
            savedAmountPaise = savedAmountPaise.coerceAtLeast(0L),
            targetDateMillis = targetDateMillis,
            linkedAccountId = linkedAccountId,
            colorHex = colorHex,
            notes = notes.trim()
        )
        if (id == 0L) {
            repository.addSavingsGoal(goal)
            emitMessage("Savings goal \"${goal.name}\" created")
        } else {
            repository.updateSavingsGoal(goal)
            emitMessage("Savings goal \"${goal.name}\" updated")
        }
    }

    fun contributeSavingsGoal(goal: SavingsGoalEntity, deltaPaise: Long) = viewModelScope.launch {
        val updated = goal.copy(savedAmountPaise = (goal.savedAmountPaise + deltaPaise).coerceAtLeast(0L))
        repository.updateSavingsGoal(updated)
        emitMessage(
            if (deltaPaise >= 0L) "Added funds to \"${goal.name}\""
            else "Withdrew funds from \"${goal.name}\""
        )
    }

    fun deleteSavingsGoal(goal: SavingsGoalEntity) = viewModelScope.launch {
        repository.deleteSavingsGoal(goal)
        emitMessage(
            msg = "Goal \"${goal.name}\" deleted",
            actionLabel = "UNDO",
            onAction = {
                viewModelScope.launch {
                    repository.addSavingsGoal(goal)
                    emitMessage("Goal restored")
                }
            }
        )
    }

    fun showMessage(msg: String) = viewModelScope.launch {
        emitMessage(msg)
    }

    private suspend fun emitMessage(
        msg: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        _snackbarEvents.emit(SnackbarMessage(msg, actionLabel, onAction))
    }

    class Factory(
        private val repository: FinanceRepository,
        private val settingsRepository: SettingsRepository,
        private val onWidgetUpdate: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WalletFlowViewModel(repository, settingsRepository, onWidgetUpdate) as T
        }
    }
}
