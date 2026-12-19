package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ReimbursementEntity
import com.example.data.local.TransactionEntity
import com.example.domain.BiometricAuthHelper
import com.example.domain.VoiceEntryType
import com.example.ui.WalletFlowViewModel
import com.example.ui.components.PinLockScreen
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.CreditCardsScreen
import com.example.ui.screens.InvestmentsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.ReimbursementsScreen
import com.example.ui.sheets.BatchExpenseDraft
import com.example.ui.sheets.EntryBottomSheet
import com.example.ui.sheets.ManualEntryKind
import com.example.ui.sheets.SettingsSheet
import com.example.ui.sheets.VoiceEntrySheet
import com.example.ui.theme.WalletFlowTheme
import com.example.widget.WalletFlowWidgetProvider

enum class WalletTab(
    val label: String,
    val titleLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW("Home", "Overview", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    ACCOUNTS("Accounts", "Accounts", Icons.Rounded.AccountBalance, Icons.Outlined.AccountBalance),
    CARDS("Cards", "Credit Cards", Icons.Rounded.CreditCard, Icons.Outlined.CreditCard),
    INVESTMENTS(
        "Invest",
        "Investments",
        Icons.AutoMirrored.Rounded.TrendingUp,
        Icons.AutoMirrored.Outlined.TrendingUp
    ),
    REIMBURSEMENTS("Claims", "Reimbursements", Icons.Rounded.WorkOutline, Icons.Outlined.WorkOutline),
    LEDGER("Ledger", "Party Ledger", Icons.Rounded.Handshake, Icons.Outlined.Handshake)
}

class MainActivity : ComponentActivity() {
    private var pendingWidgetAction by mutableStateOf<String?>(null)

    private val viewModel: WalletFlowViewModel by viewModels {
        val app = application as WalletFlowApp
        WalletFlowViewModel.Factory(
            app.container.financeRepository,
            app.container.settingsRepository,
            app.container.requestWidgetUpdate
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingWidgetAction = intent?.getStringExtra(WalletFlowWidgetProvider.EXTRA_WIDGET_ACTION)
        handleIncomingShareIntent(intent)
        setContent {
            val settingsState by viewModel.settings.collectAsStateWithLifecycle()
            val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
            val pinError by viewModel.pinError.collectAsStateWithLifecycle()

            val currentSettings = settingsState
            val biometricAvailable = remember { BiometricAuthHelper.isBiometricAvailable(this@MainActivity) }
            val triggerBiometric = remember {
                {
                    BiometricAuthHelper.promptBiometricUnlock(
                        context = this@MainActivity,
                        onSuccess = viewModel::unlockWithBiometric,
                        onError = { viewModel.showMessage(it) }
                    )
                }
            }

            LaunchedEffect(currentSettings?.isPinEnabled, isUnlocked) {
                if (currentSettings?.isPinEnabled == true && !isUnlocked) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(currentSettings?.isPinEnabled, currentSettings?.isBiometricEnabled, isUnlocked) {
                if (currentSettings != null &&
                    currentSettings.isPinEnabled &&
                    !isUnlocked &&
                    currentSettings.isBiometricEnabled &&
                    biometricAvailable
                ) {
                    triggerBiometric()
                }
            }

            WalletFlowTheme(darkTheme = currentSettings?.isDarkTheme ?: true) {
                val rootScreenKey = when {
                    currentSettings == null -> 0
                    currentSettings.isPinEnabled && !isUnlocked -> 1
                    else -> 2
                }
                Crossfade(
                    targetState = rootScreenKey,
                    animationSpec = tween(durationMillis = 240),
                    label = "rootLockCrossfade"
                ) { stateKey ->
                    when (stateKey) {
                        0 -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            )
                        }
                        1 -> {
                            PinLockScreen(
                                errorMessage = pinError,
                                showBiometricButton = currentSettings?.isBiometricEnabled == true && biometricAvailable,
                                onRequestBiometric = triggerBiometric,
                                onPinComplete = viewModel::submitPinUnlock
                            )
                        }
                        else -> {
                            currentSettings?.let { readySettings ->
                                WalletFlowRootScreen(
                                    viewModel = viewModel,
                                    settings = readySettings,
                                    pendingWidgetAction = pendingWidgetAction,
                                    onConsumeWidgetAction = { pendingWidgetAction = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingWidgetAction = intent.getStringExtra(WalletFlowWidgetProvider.EXTRA_WIDGET_ACTION)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (sharedText.isNotBlank()) {
                viewModel.parseAndQueueBankAlert(sharedText, "Shared Alert")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletFlowRootScreen(
    viewModel: WalletFlowViewModel,
    settings: com.example.data.preferences.AppSettings,
    pendingWidgetAction: String? = null,
    onConsumeWidgetAction: () -> Unit = {}
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val overviewState by viewModel.overviewState.collectAsStateWithLifecycle()
    val investments by viewModel.investments.collectAsStateWithLifecycle()
    val reimbursements by viewModel.reimbursements.collectAsStateWithLifecycle()
    val reimbursementPayouts by viewModel.reimbursementPayouts.collectAsStateWithLifecycle()
    val ledgerEntries by viewModel.ledgerEntries.collectAsStateWithLifecycle()
    val ledgerSettlements by viewModel.ledgerSettlements.collectAsStateWithLifecycle()
    val recurringRules by viewModel.recurringRules.collectAsStateWithLifecycle()
    val voiceShortcuts by viewModel.voiceShortcuts.collectAsStateWithLifecycle()
    val pendingCaptures by viewModel.pendingCaptures.collectAsStateWithLifecycle()
    val netWorthSummary by viewModel.netWorthSummary.collectAsStateWithLifecycle()
    val accountTallies by viewModel.accountTallies.collectAsStateWithLifecycle()
    val needsBackupReminder by viewModel.needsBackupReminder.collectAsStateWithLifecycle()
    val cardEmis by viewModel.cardEmis.collectAsStateWithLifecycle()
    val savingsGoals by viewModel.savingsGoals.collectAsStateWithLifecycle()
    val billingByCardId by viewModel.billingByCardId.collectAsStateWithLifecycle()
    val cashflowForecast by viewModel.cashflowForecast.collectAsStateWithLifecycle()
    val allUniqueTags by viewModel.allUniqueTags.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(WalletTab.OVERVIEW) }
    val visibleTabs = remember(settings.hiddenTabs) {
        WalletTab.entries.filter { it == WalletTab.OVERVIEW || it.name !in settings.hiddenTabs }
    }
    LaunchedEffect(visibleTabs) {
        if (currentTab !in visibleTabs) {
            currentTab = WalletTab.OVERVIEW
        }
    }
    var showEntrySheet by remember { mutableStateOf(false) }
    var entryInitialTab by remember { mutableStateOf(ManualEntryKind.EXPENSE) }
    var initialAccountId by remember { mutableStateOf<Long?>(null) }
    var initialTransferTargetId by remember { mutableStateOf<Long?>(null) }
    var initialTransferAmountPaise by remember { mutableStateOf<Long?>(null) }
    var initialBilledDuePaise by remember { mutableStateOf<Long?>(null) }
    var initialTotalDuePaise by remember { mutableStateOf<Long?>(null) }
    var initialBatchDrafts by remember { mutableStateOf<List<BatchExpenseDraft>?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingReimbursement by remember { mutableStateOf<ReimbursementEntity?>(null) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val existingParties = remember(ledgerEntries) {
        ledgerEntries.map { it.partyName.trim() }.filter { it.isNotBlank() }.distinct()
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pendingWidgetAction) {
        when (pendingWidgetAction) {
            WalletFlowWidgetProvider.ACTION_ADD_EXPENSE -> {
                editingTransaction = null
                editingReimbursement = null
                initialAccountId = null
                initialTransferTargetId = null
                initialBatchDrafts = null
                entryInitialTab = ManualEntryKind.EXPENSE
                showEntrySheet = true
                onConsumeWidgetAction()
            }
            WalletFlowWidgetProvider.ACTION_VOICE_ENTRY -> {
                showVoiceSheet = true
                onConsumeWidgetAction()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    if (currentTab != WalletTab.OVERVIEW) {
        BackHandler { currentTab = WalletTab.OVERVIEW }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "WalletFlow",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        AnimatedContent(
                            targetState = currentTab.titleLabel,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 })
                                    .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 4 })
                            },
                            label = "topBarTabLabel"
                        ) { titleLabel ->
                            Text(
                                text = titleLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::toggleBalanceMasked,
                        modifier = Modifier.testTag("toggle_mask_button")
                    ) {
                        Icon(
                            imageVector = if (settings.isBalanceMasked) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (settings.isBalanceMasked) "Show balances" else "Mask balances"
                        )
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings and backup"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                visibleTabs.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.titleLabel
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                    )
                }
            }
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { showVoiceSheet = true },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.size(48.dp).testTag("fab_voice_mic")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Voice entry"
                    )
                }
                FloatingActionButton(
                    onClick = {
                        editingTransaction = null
                        editingReimbursement = null
                        initialTransferTargetId = null
                        initialBatchDrafts = null
                        initialAccountId = if (currentTab == WalletTab.CARDS) {
                            accounts.firstOrNull { it.isCreditCard }?.id
                        } else null
                        entryInitialTab = when (currentTab) {
                            WalletTab.REIMBURSEMENTS -> ManualEntryKind.REIMBURSEMENT
                            WalletTab.LEDGER -> ManualEntryKind.RECEIVABLE
                            WalletTab.ACCOUNTS -> ManualEntryKind.TRANSFER
                            WalletTab.CARDS -> ManualEntryKind.EXPENSE
                            WalletTab.INVESTMENTS -> ManualEntryKind.INVESTMENT
                            WalletTab.OVERVIEW -> ManualEntryKind.EXPENSE
                        }
                        showEntrySheet = true
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(58.dp).testTag("fab_manual_add")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add entry",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = slideInHorizontally(tween(220)) { fullWidth ->
                        val step = (fullWidth * 0.08f).toInt().coerceAtLeast(16)
                        if (forward) step else -step
                    } + fadeIn(tween(200))
                    val exit = slideOutHorizontally(tween(180)) { fullWidth ->
                        val step = (fullWidth * 0.08f).toInt().coerceAtLeast(16)
                        if (forward) -step else step
                    } + fadeOut(tween(140))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "tabContentTransition"
            ) { tab ->
                when (tab) {
                    WalletTab.OVERVIEW -> OverviewScreen(
                    uiState = overviewState,
                    netWorth = netWorthSummary,
                    cashflowForecast = cashflowForecast,
                    savingsGoals = savingsGoals,
                    needsBackupReminder = needsBackupReminder,
                    pendingCaptures = pendingCaptures,
                    accounts = accounts,
                    categories = categories,
                    isMasked = settings.isBalanceMasked,
                    onSelectWindow = viewModel::selectWindow,
                    onSelectCustomDateRange = viewModel::selectCustomDateRange,
                    onSelectAccountFilter = viewModel::selectAccountFilter,
                    onSelectCategoryFilter = viewModel::selectCategoryFilter,
                    onSelectTagFilter = viewModel::selectTagFilter,
                    onApplyCategoryFilterExact = viewModel::applyCategoryFilterExact,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onLogManualRecurring = viewModel::logManualRecurring,
                    onSkipManualRecurring = viewModel::skipManualRecurring,
                    onUpdateCategoryBudget = viewModel::updateCategoryBudget,
                    onAddCustomCategory = viewModel::addCustomCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                    onEditTransaction = { tx ->
                        editingReimbursement = null
                        editingTransaction = tx
                        initialTransferTargetId = null
                        initialTransferAmountPaise = null
                        initialBilledDuePaise = null
                        initialTotalDuePaise = null
                        initialBatchDrafts = null
                        showEntrySheet = true
                    },
                    onDuplicateTransaction = viewModel::duplicateTransaction,
                    onBulkUpdateCategory = viewModel::bulkUpdateTransactionCategory,
                    onBulkAppendTag = viewModel::bulkAppendTag,
                    onBulkDeleteTransactions = viewModel::bulkDeleteTransactions,
                    onSaveSavingsGoal = viewModel::saveSavingsGoal,
                    onContributeSavingsGoal = viewModel::contributeSavingsGoal,
                    onDeleteSavingsGoal = viewModel::deleteSavingsGoal,
                    onQuickApproveCapture = viewModel::quickApproveCaptured,
                    onApproveCapturedAsTransaction = viewModel::approveCapturedAsTransaction,
                    onApproveCapturedAsReimbursement = viewModel::approveCapturedAsReimbursement,
                    onDismissCapture = viewModel::dismissCaptured,
                    onClearAllCaptures = viewModel::clearAllCaptured,
                    onOpenBackupSettings = { showSettingsSheet = true },
                    onDismissBackupNudge = viewModel::dismissBackupNudge,
                    onShowMessage = viewModel::showMessage
                )

                WalletTab.ACCOUNTS -> AccountsScreen(
                    accounts = accounts,
                    accountTallies = accountTallies,
                    transactions = transactions,
                    reimbursements = reimbursements,
                    reimbursementPayouts = reimbursementPayouts,
                    ledgerEntries = ledgerEntries,
                    ledgerSettlements = ledgerSettlements,
                    investments = investments,
                    categories = categories,
                    recurringRules = recurringRules,
                    shortcuts = voiceShortcuts,
                    utilizationAlertPercent = settings.cardUtilizationAlertPercent,
                    precomputedBillingByCardId = billingByCardId,
                    isMasked = settings.isBalanceMasked,
                    onSaveAccount = viewModel::saveAccount,
                    onReconcileAccount = viewModel::reconcileAccount,
                    onDeleteAccount = viewModel::deleteAccount,
                    onOpenSelfTransfer = {
                        editingTransaction = null
                        editingReimbursement = null
                        initialAccountId = null
                        initialTransferTargetId = null
                        initialTransferAmountPaise = null
                        initialBilledDuePaise = null
                        initialTotalDuePaise = null
                        initialBatchDrafts = null
                        entryInitialTab = ManualEntryKind.TRANSFER
                        showEntrySheet = true
                    },
                    onOpenPayCreditCard = { cardId, prefillPaise, billedDuePaise, totalDuePaise ->
                        editingTransaction = null
                        editingReimbursement = null
                        initialAccountId = null
                        initialTransferTargetId = cardId
                        initialTransferAmountPaise = prefillPaise
                        initialBilledDuePaise = billedDuePaise
                        initialTotalDuePaise = totalDuePaise
                        initialBatchDrafts = null
                        entryInitialTab = ManualEntryKind.TRANSFER
                        showEntrySheet = true
                    },
                    onImportCsvTransactions = viewModel::importCsvTransactions,
                    onSaveRecurringRule = viewModel::saveRecurringRule,
                    onDeleteRecurringRule = viewModel::deleteRecurringRule,
                    onShowMessage = viewModel::showMessage
                )

                WalletTab.CARDS -> CreditCardsScreen(
                    accounts = accounts,
                    transactions = transactions,
                    reimbursements = reimbursements,
                    reimbursementPayouts = reimbursementPayouts,
                    ledgerEntries = ledgerEntries,
                    ledgerSettlements = ledgerSettlements,
                    investments = investments,
                    categories = categories,
                    shortcuts = voiceShortcuts,
                    cardEmis = cardEmis,
                    utilizationAlertPercent = settings.cardUtilizationAlertPercent,
                    precomputedBillingByCardId = billingByCardId,
                    isMasked = settings.isBalanceMasked,
                    onSaveAccount = viewModel::saveAccount,
                    onReconcileAccount = viewModel::reconcileAccount,
                    onDeleteAccount = viewModel::deleteAccount,
                    onOpenAddCardExpense = { cardId ->
                        editingTransaction = null
                        editingReimbursement = null
                        initialAccountId = cardId
                        initialTransferTargetId = null
                        initialTransferAmountPaise = null
                        initialBilledDuePaise = null
                        initialTotalDuePaise = null
                        initialBatchDrafts = null
                        entryInitialTab = ManualEntryKind.EXPENSE
                        showEntrySheet = true
                    },
                    onOpenPayCardBill = { cardId, prefillPaise, billedDuePaise, totalDuePaise ->
                        editingTransaction = null
                        editingReimbursement = null
                        initialAccountId = null
                        initialTransferTargetId = cardId
                        initialTransferAmountPaise = prefillPaise
                        initialBilledDuePaise = billedDuePaise
                        initialTotalDuePaise = totalDuePaise
                        initialBatchDrafts = null
                        entryInitialTab = ManualEntryKind.TRANSFER
                        showEntrySheet = true
                    },
                    onSaveCardEmi = viewModel::saveCardEmi,
                    onRecordEmiInstallment = viewModel::recordEmiInstallment,
                    onDeleteCardEmi = viewModel::deleteCardEmi,
                    onEditTransaction = { tx ->
                        editingReimbursement = null
                        editingTransaction = tx
                        initialAccountId = null
                        initialTransferTargetId = null
                        initialTransferAmountPaise = null
                        initialBilledDuePaise = null
                        initialTotalDuePaise = null
                        initialBatchDrafts = null
                        showEntrySheet = true
                    },
                    onImportCsvTransactions = viewModel::importCsvTransactions,
                    onShowMessage = viewModel::showMessage
                )

                WalletTab.INVESTMENTS -> InvestmentsScreen(
                    investments = investments,
                    accounts = accounts,
                    isMasked = settings.isBalanceMasked,
                    onAddInvestment = viewModel::addInvestment,
                    onUpdateInvestment = viewModel::updateInvestment,
                    onExitInvestment = viewModel::exitInvestment,
                    onDeleteInvestment = viewModel::deleteInvestment
                )

                WalletTab.REIMBURSEMENTS -> ReimbursementsScreen(
                    reimbursements = reimbursements,
                    payouts = reimbursementPayouts,
                    accounts = accounts,
                    isMasked = settings.isBalanceMasked,
                    onEditReimbursement = { item ->
                        editingTransaction = null
                        editingReimbursement = item
                        initialAccountId = null
                        initialTransferTargetId = null
                        initialBatchDrafts = null
                        showEntrySheet = true
                    },
                    onDeleteReimbursement = viewModel::deleteReimbursement,
                    onSettleSingle = viewModel::settleReimbursement,
                    onBatchSettle = viewModel::batchSettleReimbursements,
                    onShowMessage = viewModel::showMessage
                )

                    WalletTab.LEDGER -> LedgerScreen(
                        entries = ledgerEntries,
                        settlements = ledgerSettlements,
                        accounts = accounts,
                        isMasked = settings.isBalanceMasked,
                        onRecordPartyEntry = viewModel::recordPartyPaymentOrReceipt,
                        onDeleteEntry = viewModel::deleteLedgerEntry,
                        onDeleteSettlement = viewModel::deleteLedgerSettlement
                    )
                }
            }
        }
    }

    if (showEntrySheet) {
        EntryBottomSheet(
            accounts = accounts,
            categories = categories,
            isMasked = settings.isBalanceMasked,
            initialTab = entryInitialTab,
            initialAccountId = initialAccountId,
            initialTransferTargetId = initialTransferTargetId,
            initialTransferAmountPaise = initialTransferAmountPaise,
            initialBilledDuePaise = initialBilledDuePaise,
            initialTotalDuePaise = initialTotalDuePaise,
            initialBatchDrafts = initialBatchDrafts,
            existingParties = existingParties,
            existingTags = allUniqueTags,
            hiddenTabs = settings.hiddenTabs,
            editingTransaction = editingTransaction,
            editingReimbursement = editingReimbursement,
            onDismiss = {
                showEntrySheet = false
                editingTransaction = null
                editingReimbursement = null
                initialAccountId = null
                initialTransferTargetId = null
                initialTransferAmountPaise = null
                initialBilledDuePaise = null
                initialTotalDuePaise = null
                initialBatchDrafts = null
            },
            onSaveTransaction = viewModel::saveTransaction,
            onSaveSplitExpense = viewModel::saveSplitExpense,
            onDeleteTransaction = viewModel::deleteTransaction,
            onDuplicateTransaction = viewModel::duplicateTransaction,
            onSaveReimbursement = viewModel::saveReimbursement,
            onSaveLedger = viewModel::saveLedgerEntry,
            onSaveInvestment = viewModel::addInvestment,
            onAddCustomCategory = viewModel::addCustomCategory,
            onSaveBatchExpenses = viewModel::saveBatchExpenses
        )
    }

    if (showVoiceSheet) {
        VoiceEntrySheet(
            accounts = accounts,
            categories = categories,
            shortcuts = voiceShortcuts,
            isMasked = settings.isBalanceMasked,
            defaultEntryType = if (currentTab == WalletTab.REIMBURSEMENTS) {
                VoiceEntryType.REIMBURSEMENT
            } else {
                VoiceEntryType.EXPENSE
            },
            onDismiss = { showVoiceSheet = false },
            onConfirmSave = viewModel::saveVoiceParsedEntry,
            onConfirmBatchSave = viewModel::saveVoiceBatchEntries,
            onOpenInMultiExpense = { drafts ->
                showVoiceSheet = false
                editingTransaction = null
                editingReimbursement = null
                initialTransferTargetId = null
                initialBatchDrafts = drafts
                entryInitialTab = ManualEntryKind.EXPENSE
                showEntrySheet = true
            },
            onSaveShortcut = viewModel::saveVoiceShortcut,
            onDeleteShortcut = viewModel::deleteVoiceShortcut
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            settings = settings,
            accounts = accounts,
            categories = categories,
            shortcuts = voiceShortcuts,
            onDismiss = { showSettingsSheet = false },
            onSetDarkTheme = viewModel::setDarkTheme,
            onToggleBalanceMask = viewModel::toggleBalanceMasked,
            onSetPin = viewModel::setPin,
            onDisablePin = viewModel::disablePin,
            onSetBiometricEnabled = viewModel::setBiometricEnabled,
            onSetTabVisible = viewModel::setTabVisible,
            onResetVisibleTabs = viewModel::resetVisibleTabs,
            onSetCardUtilizationAlertPercent = viewModel::setCardUtilizationAlertPercent,
            onParseBankAlertText = { raw -> viewModel.parseAndQueueBankAlert(raw, "Pasted Alert") },
            onExportBackupJson = viewModel::exportJsonBackup,
            onBackupExported = viewModel::onBackupExported,
            onImportBackupJson = viewModel::importJsonBackup,
            onSaveShortcut = viewModel::saveVoiceShortcut,
            onDeleteShortcut = viewModel::deleteVoiceShortcut,
            onShowMessage = viewModel::showMessage
        )
    }
}
