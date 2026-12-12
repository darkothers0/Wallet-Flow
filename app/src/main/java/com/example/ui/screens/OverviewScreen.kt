package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.data.local.PendingCapturedNotificationEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyFormatter
import com.example.domain.DateTimeUtils
import com.example.domain.ExportManager
import com.example.domain.TimeWindow
import com.example.ui.AccountFilterMode
import com.example.ui.CategoryTransactionGroup
import com.example.ui.NetWorthSummary
import com.example.ui.OverviewUiState
import com.example.ui.components.BackupReminderBanner
import com.example.ui.components.CapturedAlertsCard
import com.example.ui.components.CategoryDonutChartCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricCard
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.TrendsBarChartCard
import com.example.ui.components.TrueNetWorthCard
import com.example.ui.components.WalletCard
import com.example.ui.sheets.ReviewCapturedNotificationDialog
import com.example.ui.theme.LocalWalletFlowColors

private enum class BreakdownModalKind {
    INCOME,
    EXPENSE
}

@Composable
fun OverviewScreen(
    uiState: OverviewUiState,
    netWorth: NetWorthSummary,
    needsBackupReminder: Boolean,
    pendingCaptures: List<PendingCapturedNotificationEntity>,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    isMasked: Boolean,
    onSelectWindow: (TimeWindow) -> Unit,
    onSelectAccountFilter: (AccountFilterMode) -> Unit,
    onSelectCategoryFilter: (String?) -> Unit,
    onApplyCategoryFilterExact: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLogManualRecurring: (RecurringRuleEntity) -> Unit,
    onSkipManualRecurring: (RecurringRuleEntity) -> Unit,
    onUpdateCategoryBudget: (CategoryEntity, Long?) -> Unit,
    onAddCustomCategory: (name: String, isExpense: Boolean, colorHex: Long, monthlyBudgetPaise: Long?) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onQuickApproveCapture: (PendingCapturedNotificationEntity) -> Unit,
    onApproveCapturedAsTransaction: (
        captureId: Long,
        type: TransactionType,
        amountPaise: Long,
        purpose: String,
        category: String,
        paymentMode: PaymentMode,
        accountId: Long,
        timestampMillis: Long,
        notes: String,
        shortcutKeyword: String?
    ) -> Unit,
    onApproveCapturedAsReimbursement: (
        captureId: Long,
        purpose: String,
        dateMillis: Long,
        paidFromAccountId: Long,
        actualPaidPaise: Long,
        chargedToOfficePaise: Long,
        notes: String
    ) -> Unit,
    onDismissCapture: (PendingCapturedNotificationEntity) -> Unit,
    onClearAllCaptures: () -> Unit,
    onOpenBackupSettings: () -> Unit,
    onDismissBackupNudge: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalWalletFlowColors.current
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    var showBudgetDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var activeBreakdownModal by remember { mutableStateOf<BreakdownModalKind?>(null) }
    var previewReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reviewingCapture by remember { mutableStateOf<PendingCapturedNotificationEntity?>(null) }
    var localSearchQuery by rememberSaveable { mutableStateOf(uiState.searchQuery) }

    LaunchedEffect(uiState.searchQuery) {
        kotlinx.coroutines.delay(250)
        if (uiState.searchQuery != localSearchQuery) {
            localSearchQuery = uiState.searchQuery
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ExportManager.buildTransactionsCsv(uiState.filteredTransactions, accountsById)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowMessage("CSV exported (${uiState.filteredTransactions.size} rows)")
            }.onFailure {
                onShowMessage("CSV export failed: ${it.message}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. 14-day Local Backup Nudge Banner
        if (needsBackupReminder) {
            item(key = "backup_nudge") {
                BackupReminderBanner(
                    onExportNow = onOpenBackupSettings,
                    onDismiss = onDismissBackupNudge
                )
            }
        }

        // 0b. Expandable True Net Worth Hero Card
        item(key = "true_net_worth") {
            TrueNetWorthCard(
                netWorth = netWorth,
                isMasked = isMasked
            )
        }

        // 0c. Captured UPI & Bank Alert Approval Queue (opt-in on-device)
        if (pendingCaptures.isNotEmpty()) {
            item(key = "captured_alerts") {
                CapturedAlertsCard(
                    pendingCaptures = pendingCaptures,
                    accountsById = accountsById,
                    isMasked = isMasked,
                    onQuickApprove = onQuickApproveCapture,
                    onReviewAndEdit = { reviewingCapture = it },
                    onDismiss = onDismissCapture,
                    onClearAll = onClearAllCaptures
                )
            }
        }

        // 1. Time-Window Selector Pills
        item(key = "window_pills") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeWindow.entries.forEach { window ->
                    FilterChip(
                        selected = uiState.selectedWindow == window,
                        onClick = { onSelectWindow(window) },
                        label = { Text(window.label) },
                        modifier = Modifier.testTag("window_pill_${window.name.lowercase()}")
                    )
                }
            }
        }

        // 2. Due Recurring Reminders Banner
        if (uiState.dueManualRules.isNotEmpty()) {
            item(key = "due_reminders") {
                WalletCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = "Due reminders",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Due Recurring Bills & Stipends (${uiState.dueManualRules.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    uiState.dueManualRules.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${CurrencyFormatter.formatInr(rule.amountPaise, masked = isMasked)} • Due ${DateTimeUtils.formatDateShort(rule.nextDueDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { onSkipManualRecurring(rule) }) {
                                    Text("Skip")
                                }
                                Button(
                                    onClick = { onLogManualRecurring(rule) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Log Now")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. 4 Summary Metric Cards (Total Income & Total Expenses open Category Breakdown Sheets!)
        item(key = "summary_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Total Income",
                        amountPaise = uiState.totalIncomePaise,
                        isMasked = isMasked,
                        icon = Icons.AutoMirrored.Rounded.CallReceived,
                        accentColor = semantic.income,
                        subtitle = "Tap for categories ›",
                        onClick = { activeBreakdownModal = BreakdownModalKind.INCOME },
                        modifier = Modifier.weight(1f).testTag("metric_total_income")
                    )
                    MetricCard(
                        title = "Total Expenses",
                        amountPaise = uiState.totalExpensePaise,
                        isMasked = isMasked,
                        icon = Icons.AutoMirrored.Rounded.CallMade,
                        accentColor = semantic.expense,
                        subtitle = "Tap for categories ›",
                        onClick = { activeBreakdownModal = BreakdownModalKind.EXPENSE },
                        modifier = Modifier.weight(1f).testTag("metric_total_expense")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Net Flow",
                        amountPaise = uiState.netFlowPaise,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = if (uiState.netFlowPaise >= 0) semantic.income else semantic.expense,
                        showPlus = true,
                        modifier = Modifier.weight(1f).testTag("metric_net_flow")
                    )
                    MetricCard(
                        title = "Extra Profit",
                        amountPaise = uiState.extraProfitPaise,
                        isMasked = isMasked,
                        icon = Icons.Rounded.AutoGraph,
                        accentColor = semantic.profit,
                        subtitle = "Settled claims",
                        modifier = Modifier.weight(1f).testTag("metric_extra_profit")
                    )
                }
            }
        }

        // 4. Category Breakdown Donut Chart
        item(key = "donut_chart") {
            CategoryDonutChartCard(
                slices = uiState.categorySlices,
                selectedCategory = uiState.selectedCategoryFilter,
                isMasked = isMasked,
                onSliceClick = { cat -> onSelectCategoryFilter(cat) }
            )
        }

        // 5. Spending & Income Trends Bar Chart
        item(key = "trends_chart") {
            TrendsBarChartCard(
                buckets = uiState.trendBuckets,
                isMasked = isMasked
            )
        }

        // 6. Monthly Category Budgets & Threshold Alerts
        item(key = "monthly_budgets") {
            WalletCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Monthly Category Budgets", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Current month spending caps & threshold alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showBudgetDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("manage_budgets_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Manage")
                    }
                }

                if (uiState.budgetStatuses.isEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "No monthly caps configured yet. Tap \"Manage\" to track category limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                    uiState.budgetStatuses.forEachIndexed { idx, status ->
                        val barColor = when {
                            status.isExceeded -> semantic.expense
                            status.isWarning -> semantic.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(status.category.name, style = MaterialTheme.typography.titleSmall)
                                    if (status.isExceeded) {
                                        StatusPill(text = "Limit Exceeded", color = semantic.expense)
                                    } else if (status.isWarning) {
                                        StatusPill(text = "80%+ Warning", color = semantic.warning)
                                    }
                                }
                                Text(
                                    text = "${CurrencyFormatter.formatInr(status.spentPaise, masked = isMasked)} / ${CurrencyFormatter.formatInr(status.capPaise, masked = isMasked)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = barColor
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val animatedBudgetProgress by animateFloatAsState(
                                targetValue = status.ratio.coerceIn(0f, 1f),
                                animationSpec = tween(durationMillis = 280),
                                label = "budgetProgress_${status.category.id}"
                            )
                            LinearProgressIndicator(
                                progress = { animatedBudgetProgress },
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                        if (idx != uiState.budgetStatuses.lastIndex) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }

        // 7. Search, Bank/Cash Toggle, Category Chips & Export Buttons
        item(key = "tx_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Transactions (${uiState.filteredTransactions.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                csvExportLauncher.launch("walletflow_transactions_${System.currentTimeMillis() / 1000}.csv")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("export_tx_csv")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                ExportManager.printTransactionsPdf(
                                    context = context,
                                    title = "WalletFlow Transactions Report",
                                    subtitle = "Window: ${uiState.selectedWindow.label} • ${uiState.filteredTransactions.size} entries",
                                    transactions = uiState.filteredTransactions,
                                    accountsById = accountsById
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("export_tx_pdf")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = localSearchQuery,
                    onValueChange = { next ->
                        localSearchQuery = next
                        onSearchQueryChange(next)
                    },
                    placeholder = { Text("Search transactions...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (localSearchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                localSearchQuery = ""
                                onSearchQueryChange("")
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("search_transactions_input")
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AccountFilterMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, AccountFilterMode.entries.size),
                            selected = uiState.accountFilter == mode,
                            onClick = { onSelectAccountFilter(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedCategoryFilter == null,
                        onClick = { onSelectCategoryFilter(null) },
                        label = { Text("All") }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedCategoryFilter.equals(cat.name, ignoreCase = true),
                            onClick = { onSelectCategoryFilter(cat.name) },
                            label = { Text(cat.name) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showAddCategoryDialog = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Add Category") },
                        modifier = Modifier.testTag("add_custom_category_chip")
                    )
                }
            }
        }

        // 8. Transactions List
        if (uiState.filteredTransactions.isEmpty()) {
            item(key = "tx_empty") {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No matching transactions",
                    subtitle = "Tap + or Mic below to log an expense, income, or transfer."
                )
            }
        } else {
            items(uiState.filteredTransactions, key = { it.id }, contentType = { "tx" }) { tx ->
                val onRowClick = remember(tx.id, tx) { { onEditTransaction(tx) } }
                val onRowPreview = remember(tx.id, tx.receiptPath, tx.purpose) {
                    {
                        val path = tx.receiptPath
                        if (!path.isNullOrBlank()) {
                            previewReceipt = tx.purpose to path
                        }
                    }
                }
                TransactionRowCard(
                    tx = tx,
                    accountsById = accountsById,
                    isMasked = isMasked,
                    onClick = onRowClick,
                    onPreviewReceipt = onRowPreview,
                    modifier = Modifier.animateItem()
                )
            }
        }
    }

    previewReceipt?.let { (purpose, path) ->
        ReceiptPreviewDialog(
            title = "Receipt: $purpose",
            receiptPath = path,
            onDismiss = { previewReceipt = null }
        )
    }

    activeBreakdownModal?.let { kind ->
        val isIncome = kind == BreakdownModalKind.INCOME
        CategoryBreakdownSheet(
            title = if (isIncome) "Category-Wise Income" else "Category-Wise Expenses",
            subtitle = "${uiState.selectedWindow.label} • ${CurrencyFormatter.formatInr(if (isIncome) uiState.totalIncomePaise else uiState.totalExpensePaise, masked = isMasked)}",
            groups = if (isIncome) uiState.incomeCategoryGroups else uiState.expenseCategoryGroups,
            isIncome = isIncome,
            accountsById = accountsById,
            isMasked = isMasked,
            onDismiss = { activeBreakdownModal = null },
            onFilterByCategory = { cat ->
                onApplyCategoryFilterExact(cat)
                activeBreakdownModal = null
            },
            onEditTransaction = { tx ->
                activeBreakdownModal = null
                onEditTransaction(tx)
            }
        )
    }

    if (showBudgetDialog) {
        ManageCategoriesAndBudgetsDialog(
            categories = categories,
            onDismiss = { showBudgetDialog = false },
            onUpdateBudget = onUpdateCategoryBudget,
            onDeleteCategory = onDeleteCategory,
            onOpenAddCategory = {
                showBudgetDialog = false
                showAddCategoryDialog = true
            }
        )
    }

    if (showAddCategoryDialog) {
        AddCustomCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onSave = { name, isExpense, colorHex, cap ->
                onAddCustomCategory(name, isExpense, colorHex, cap)
                showAddCategoryDialog = false
            }
        )
    }

    reviewingCapture?.let { capture ->
        ReviewCapturedNotificationDialog(
            capture = capture,
            accounts = accounts,
            categories = categories,
            isMasked = isMasked,
            onDismiss = { reviewingCapture = null },
            onApproveTransaction = onApproveCapturedAsTransaction,
            onApproveReimbursement = onApproveCapturedAsReimbursement,
            onDeleteCapture = onDismissCapture
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBreakdownSheet(
    title: String,
    subtitle: String,
    groups: List<CategoryTransactionGroup>,
    isIncome: Boolean,
    accountsById: Map<Long, AccountEntity>,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onFilterByCategory: (String) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalWalletFlowColors.current
    var expandedCategory by remember { mutableStateOf(groups.firstOrNull()?.categoryName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isIncome) semantic.income else semantic.expense
            )

            if (groups.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No ${if (isIncome) "income" else "expense"} transactions",
                    subtitle = "No entries recorded in the selected time window."
                )
            } else {
                groups.forEach { group ->
                    val isExpanded = expandedCategory == group.categoryName
                    val catColor = Color(group.colorHex)

                    WalletCard(
                        modifier = Modifier.fillMaxWidth().testTag("breakdown_cat_${group.categoryName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedCategory = if (isExpanded) null else group.categoryName
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(catColor)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(group.categoryName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${group.transactions.size} ${if (group.transactions.size == 1) "transaction" else "transactions"} • ${(group.percentage * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = CurrencyFormatter.formatInr(group.totalPaise, masked = isMasked, showPlus = isIncome),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isIncome) semantic.income else semantic.expense
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                val breakdownChevronRotation by animateFloatAsState(
                                    targetValue = if (isExpanded) 180f else 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    label = "breakdownChevron_${group.categoryName}"
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = "Expand category",
                                    modifier = Modifier.rotate(breakdownChevronRotation)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val animatedGroupProgress by animateFloatAsState(
                            targetValue = group.percentage.coerceIn(0f, 1f),
                            animationSpec = tween(durationMillis = 260),
                            label = "breakdownProgress_${group.categoryName}"
                        )
                        LinearProgressIndicator(
                            progress = { animatedGroupProgress },
                            color = catColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                group.transactions.forEach { tx ->
                                    val accName = accountsById[tx.accountId]?.name ?: "Account"
                                    val isEditableTx = tx.id > 0L
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = isEditableTx) { onEditTransaction(tx) }
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tx.purpose, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${DateTimeUtils.formatDateShort(tx.timestampMillis)} • ${tx.paymentMode.label} • $accName",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = CurrencyFormatter.formatInr(tx.amountPaise, masked = isMasked, showPlus = isIncome),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isIncome) semantic.income else semantic.expense
                                        )
                                    }
                                }
                                if (group.categoryName != "Claims") {
                                    TextButton(
                                        onClick = { onFilterByCategory(group.categoryName) },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Filter Overview by ${group.categoryName}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRowCard(
    tx: TransactionEntity,
    accountsById: Map<Long, AccountEntity>,
    isMasked: Boolean,
    onClick: () -> Unit,
    onPreviewReceipt: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val semantic = LocalWalletFlowColors.current
    val (amountColor, prefixIcon, showPlus) = when (tx.type) {
        TransactionType.INCOME -> Triple(semantic.income, Icons.AutoMirrored.Rounded.CallReceived, true)
        TransactionType.EXPENSE -> Triple(semantic.expense, Icons.AutoMirrored.Rounded.CallMade, false)
        TransactionType.TRANSFER -> Triple(semantic.transfer, Icons.Rounded.SwapHoriz, false)
    }
    val accountName = accountsById[tx.accountId]?.name ?: "Account"
    val toAccountName = tx.toAccountId?.let { accountsById[it]?.name }
    val subtitleText = remember(tx.timestampMillis, tx.category, accountName, toAccountName, tx.paymentMode, tx.type) {
        val accountLabel = if (tx.type == TransactionType.TRANSFER && toAccountName != null) {
            "$accountName → $toAccountName"
        } else {
            "${tx.paymentMode.label} • $accountName"
        }
        "${DateTimeUtils.formatDateShort(tx.timestampMillis)} • ${tx.category} • $accountLabel"
    }
    val formattedAmount = remember(tx.amountPaise, tx.type, isMasked, showPlus) {
        val displayPaise = if (tx.type == TransactionType.EXPENSE) -tx.amountPaise else tx.amountPaise
        CurrencyFormatter.formatInr(displayPaise, masked = isMasked, showPlus = showPlus)
    }

    WalletCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("tx_row_${tx.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(amountColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = prefixIcon,
                        contentDescription = tx.type.name,
                        tint = amountColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tx.purpose,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!tx.receiptPath.isNullOrBlank()) {
                    IconButton(
                        onClick = onPreviewReceipt,
                        modifier = Modifier.size(32.dp).testTag("tx_receipt_btn_${tx.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Receipt,
                            contentDescription = "View receipt",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = formattedAmount,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = amountColor
                )
            }
        }
    }
}

@Composable
private fun ManageCategoriesAndBudgetsDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onUpdateBudget: (CategoryEntity, Long?) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onOpenAddCategory: () -> Unit
) {
    var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var capInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Categories & Monthly Budgets") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenAddCategory,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add New Income / Expense Category")
                }

                categories.forEach { cat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = cat.isExpenseCategory) {
                                editingCat = cat
                                capInput = cat.monthlyBudgetPaise?.let { CurrencyFormatter.paiseToEditableString(it) } ?: ""
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (cat.isExpenseCategory) "Expense" else "Income",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (cat.isExpenseCategory) {
                                Text(
                                    text = cat.monthlyBudgetPaise?.let { CurrencyFormatter.formatInr(it) } ?: "Set Cap",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (cat.isCustom) {
                                IconButton(onClick = { onDeleteCategory(cat) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete category",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                if (editingCat != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = capInput,
                        onValueChange = { capInput = it },
                        label = { Text("Cap for ${editingCat!!.name} (₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            onUpdateBudget(editingCat!!, null)
                            editingCat = null
                        }) { Text("Clear Cap") }
                        Button(onClick = {
                            val paise = CurrencyFormatter.rupeesInputToPaise(capInput)
                            onUpdateBudget(editingCat!!, paise)
                            editingCat = null
                        }) { Text("Apply") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun AddCustomCategoryDialog(
    initialIsExpense: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (name: String, isExpense: Boolean, colorHex: Long, monthlyBudgetPaise: Long?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isExpense by remember { mutableStateOf(initialIsExpense) }
    var budgetText by remember { mutableStateOf("") }
    val palette = listOf(0xFFC5C0F7L, 0xFF60A5FAL, 0xFF4ADE80L, 0xFFFBBF24L, 0xFFF472B6L, 0xFFFF8A65L)
    var selectedColor by remember { mutableStateOf(palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Custom Category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isExpense,
                        onClick = { isExpense = true },
                        label = { Text("Expense") },
                        modifier = Modifier.testTag("custom_cat_expense")
                    )
                    FilterChip(
                        selected = !isExpense,
                        onClick = { isExpense = false },
                        label = { Text("Income") },
                        modifier = Modifier.testTag("custom_cat_income")
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_cat_name_input")
                )
                if (isExpense) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = it },
                        label = { Text("Monthly Cap (optional ₹)") },
                        prefix = { Text("₹ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEach { hex ->
                        Surface(
                            shape = CircleShape,
                            color = Color(hex),
                            border = if (selectedColor == hex) {
                                BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface)
                            } else null,
                            modifier = Modifier
                                .size(30.dp)
                                .clickable { selectedColor = hex }
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            name,
                            isExpense,
                            selectedColor,
                            if (isExpense) CurrencyFormatter.rupeesInputToPaise(budgetText) else null
                        )
                    }
                },
                modifier = Modifier.testTag("custom_cat_save_button")
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
