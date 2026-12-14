package com.example.ui.accounting

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.accounting.AccountingRepository
import com.example.model.LedgerEntryType
import com.example.model.ManualVoucher
import com.example.model.UnifiedLedgerEntry
import com.example.ui.viewmodel.AccountingViewModel
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.accountingStrings
import com.example.util.smartFeatureStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AccountingTab {
    DASHBOARD,
    LEDGER,
    ACCOUNTS_BUDGETS,
    DEBTS,
    RULES_EXPORT
}

private sealed interface AccountingUndoAction {
    data class IgnoredMessage(val messageId: Long, val label: String) : AccountingUndoAction
    data class IgnoredSender(val senderKey: String, val label: String) : AccountingUndoAction
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalAccountingScreen(
    onOpenOriginalSms: (UnifiedLedgerEntry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    accountingViewModel: AccountingViewModel = viewModel()
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val appStrings = LocalAppStrings.current
    val aStrings = remember(appStrings.isPersian) { accountingStrings(appStrings.isPersian) }
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val coroutineScope = rememberCoroutineScope()

    val uiState by accountingViewModel.uiState.collectAsStateWithLifecycle()
    val preferences by accountingViewModel.preferences.collectAsStateWithLifecycle()
    val currencyUnit = preferences.bankCurrencyUnit
    val unitLabel = currencyUnitLabel(currencyUnit, fStrings)

    var activeTab by rememberSaveable { mutableStateOf(AccountingTab.DASHBOARD) }
    var ledgerCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var ledgerBankFilter by rememberSaveable { mutableStateOf<String?>(null) }

    // Manual Voucher Dialog state
    var showVoucherDialog by remember { mutableStateOf(false) }
    var editingVoucher by remember { mutableStateOf<ManualVoucher?>(null) }
    var initialVoucherType by remember { mutableStateOf(LedgerEntryType.EXPENSE) }

    // SMS Category / Note Dialog state
    var editingSmsEntry by remember { mutableStateOf<UnifiedLedgerEntry?>(null) }

    // Inline Undo Banner state for ignored SMS/sender
    var undoAction by remember { mutableStateOf<AccountingUndoAction?>(null) }
    LaunchedEffect(undoAction) {
        if (undoAction != null) {
            delay(5_000L)
            undoAction = null
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        accountingViewModel.uiFeedback.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // SAF Launchers (Zero Storage Permissions needed)
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val csv = accountingViewModel.buildLedgerCsv(uiState.entries, aStrings.isPersian)
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    }.getOrDefault(false)
                }
                accountingViewModel.emitFeedback(
                    if (ok) aStrings.exportCsvSuccess else aStrings.exportFailedToast
                )
            }
        }
    }

    val jsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val json = accountingViewModel.buildBackupJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    }.getOrDefault(false)
                }
                accountingViewModel.emitFeedback(
                    if (ok) aStrings.exportJsonSuccess else aStrings.exportFailedToast
                )
            }
        }
    }

    val jsonRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        }
                    }.getOrNull()
                }
                if (raw.isNullOrBlank()) {
                    accountingViewModel.emitFeedback(aStrings.importFailedToast)
                } else {
                    val result = accountingViewModel.importBackupJson(raw)
                    result.onSuccess { count ->
                        val loc = PhoneNumberUtilsExt.localizeDigits(count.toString(), aStrings.isPersian)
                        accountingViewModel.emitFeedback(String.format(aStrings.importJsonSuccessFormat, loc))
                    }.onFailure {
                        accountingViewModel.emitFeedback(aStrings.importFailedToast)
                    }
                }
            }
        }
    }

    val openNewVoucher: (LedgerEntryType) -> Unit = { type ->
        editingVoucher = null
        initialVoucherType = type
        showVoucherDialog = true
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("personal_accounting_screen"),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("acc_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = aStrings.backDesc
                        )
                    }
                },
                title = {
                    Text(
                        text = aStrings.screenTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    AccountingCurrencyTogglePill(
                        selectedUnit = currencyUnit,
                        tomanLabel = fStrings.bankTomanUnit,
                        rialLabel = fStrings.bankRialUnit,
                        onSelect = accountingViewModel::setCurrencyUnit
                    )
                    IconButton(
                        onClick = { accountingViewModel.refreshSmsData(showSpinner = true) },
                        modifier = Modifier.testTag("acc_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = aStrings.refreshDesc
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.testTag("acc_bottom_nav")
            ) {
                AccountingTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val (label, icon) = accountingTabMeta(tab, selected, aStrings)
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = { Icon(imageVector = icon, contentDescription = label) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("acc_tab_${tab.name.lowercase()}")
                    )
                }
            }
        },
        floatingActionButton = {
            if (activeTab == AccountingTab.DASHBOARD || activeTab == AccountingTab.LEDGER) {
                ExtendedFloatingActionButton(
                    onClick = { openNewVoucher(LedgerEntryType.EXPENSE) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(aStrings.newVoucherFab) },
                    modifier = Modifier.testTag("acc_new_voucher_fab")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.isLoading && uiState.entries.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = aStrings.refreshDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                when (activeTab) {
                    AccountingTab.DASHBOARD -> {
                        AccountingDashboardTab(
                            state = uiState,
                            currencyUnit = currencyUnit,
                            aStrings = aStrings,
                            fStrings = fStrings,
                            onOpenNewVoucher = { openNewVoucher(LedgerEntryType.EXPENSE) },
                            onOpenTransfer = { openNewVoucher(LedgerEntryType.TRANSFER) },
                            onJumpToCategoryLedger = { catId ->
                                ledgerCategoryFilter = catId
                                ledgerBankFilter = null
                                activeTab = AccountingTab.LEDGER
                            },
                            onJumpToBankLedger = { bankName ->
                                ledgerBankFilter = bankName
                                ledgerCategoryFilter = null
                                activeTab = AccountingTab.LEDGER
                            },
                            onJumpToBudgetsTab = { activeTab = AccountingTab.ACCOUNTS_BUDGETS },
                            onJumpToDebtsTab = { activeTab = AccountingTab.DEBTS }
                        )
                    }

                    AccountingTab.LEDGER -> {
                        AccountingLedgerTab(
                            state = uiState,
                            currencyUnit = currencyUnit,
                            aStrings = aStrings,
                            fStrings = fStrings,
                            selectedCategoryFilter = ledgerCategoryFilter,
                            selectedBankFilter = ledgerBankFilter,
                            onCategoryFilterChange = { ledgerCategoryFilter = it },
                            onBankFilterChange = { ledgerBankFilter = it },
                            onEditManualVoucher = { entry ->
                                val vid = entry.manualVoucherId ?: return@AccountingLedgerTab
                                editingVoucher = ManualVoucher(
                                    id = vid,
                                    type = entry.type,
                                    amountRial = entry.amountRial,
                                    accountId = entry.accountId ?: AccountingRepository.DEFAULT_CASH_ACCOUNT_ID,
                                    toAccountId = entry.toAccountId,
                                    categoryId = entry.categoryId,
                                    title = entry.title,
                                    note = entry.note,
                                    dateMillis = entry.dateMillis
                                )
                                initialVoucherType = entry.type
                                showVoucherDialog = true
                            },
                            onDeleteManualVoucher = { id ->
                                accountingViewModel.deleteManualVoucher(id, aStrings.voucherDeletedToast)
                            },
                            onAssignSmsCategoryNote = { entry ->
                                editingSmsEntry = entry
                            },
                            onOpenOriginalSms = onOpenOriginalSms,
                            onIgnoreSmsMessage = { entry ->
                                val msgId = entry.smsMessageId ?: return@AccountingLedgerTab
                                accountingViewModel.ignoreBankMessage(msgId)
                                undoAction = AccountingUndoAction.IgnoredMessage(
                                    messageId = msgId,
                                    label = fStrings.bankIgnoredMessageBanner
                                )
                            },
                            onIgnoreSmsSender = { entry ->
                                val addr = entry.smsAddress ?: return@AccountingLedgerTab
                                val key = entry.smsSenderKey ?: return@AccountingLedgerTab
                                accountingViewModel.ignoreBankSender(addr)
                                undoAction = AccountingUndoAction.IgnoredSender(
                                    senderKey = key,
                                    label = String.format(fStrings.bankIgnoredSenderBannerFormat, entry.bankOrAccountName)
                                )
                            }
                        )
                    }

                    AccountingTab.ACCOUNTS_BUDGETS -> {
                        AccountingAccountsBudgetsTab(
                            state = uiState,
                            currencyUnit = currencyUnit,
                            aStrings = aStrings,
                            fStrings = fStrings,
                            onOpenTransfer = { openNewVoucher(LedgerEntryType.TRANSFER) },
                            onSaveAccount = { acc ->
                                accountingViewModel.saveAccount(acc, aStrings.accountSavedToast)
                            },
                            onDeleteAccount = { id ->
                                accountingViewModel.deleteAccount(id, aStrings.accountDeletedToast)
                            },
                            onSaveBudget = { catId, limitRial ->
                                accountingViewModel.saveMonthlyBudget(catId, limitRial, aStrings.budgetSavedToast)
                            },
                            onDeleteBudget = { catId ->
                                accountingViewModel.deleteMonthlyBudget(catId, aStrings.budgetSavedToast)
                            },
                            onSaveCategory = { cat ->
                                accountingViewModel.saveCategory(cat, aStrings.categorySavedToast)
                            },
                            onDeleteCustomCategory = { id ->
                                accountingViewModel.deleteCustomCategory(id, aStrings.categoryDeletedToast)
                            }
                        )
                    }

                    AccountingTab.DEBTS -> {
                        AccountingDebtsTab(
                            state = uiState,
                            currencyUnit = currencyUnit,
                            aStrings = aStrings,
                            fStrings = fStrings,
                            onSaveDebt = { debt ->
                                accountingViewModel.saveDebtRecord(debt, aStrings.debtSavedToast)
                            },
                            onSetDebtSettled = { record, settled, accId ->
                                accountingViewModel.setDebtSettled(
                                    record = record,
                                    settled = settled,
                                    postVoucherAccountId = accId,
                                    feedbackMsg = if (settled) aStrings.debtSettledToast else aStrings.debtSavedToast
                                )
                            },
                            onDeleteDebt = { id ->
                                accountingViewModel.deleteDebtRecord(id, aStrings.debtDeletedToast)
                            }
                        )
                    }

                    AccountingTab.RULES_EXPORT -> {
                        AccountingRulesExportTab(
                            state = uiState,
                            currencyUnit = currencyUnit,
                            ignoredMessageIds = preferences.ignoredBankMessageIds,
                            ignoredSenderKeys = preferences.ignoredBankSenders,
                            aStrings = aStrings,
                            fStrings = fStrings,
                            onSaveBankRule = { rule ->
                                accountingViewModel.saveCustomBankRule(rule, aStrings.bankRuleSavedToast)
                            },
                            onToggleBankRule = accountingViewModel::setCustomBankRuleEnabled,
                            onDeleteBankRule = { id ->
                                accountingViewModel.deleteCustomBankRule(id, aStrings.bankRuleDeletedToast)
                            },
                            onRestoreIgnoredSender = accountingViewModel::restoreBankSender,
                            onClearAllIgnored = accountingViewModel::clearAllIgnoredBankItems,
                            onExportCsv = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                csvExportLauncher.launch("ava_accounting_$stamp.csv")
                            },
                            onExportJsonBackup = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                jsonBackupLauncher.launch("ava_accounting_backup_$stamp.json")
                            },
                            onImportJsonBackup = {
                                jsonRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                    }
                }
            }

            // Inline Undo Banner for ignored SMS or sender
            AnimatedVisibility(
                visible = undoAction != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                val activeUndo = undoAction
                if (activeUndo != null) {
                    val label = when (activeUndo) {
                        is AccountingUndoAction.IgnoredMessage -> activeUndo.label
                        is AccountingUndoAction.IgnoredSender -> activeUndo.label
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    when (activeUndo) {
                                        is AccountingUndoAction.IgnoredMessage ->
                                            accountingViewModel.restoreBankMessage(activeUndo.messageId)
                                        is AccountingUndoAction.IgnoredSender ->
                                            accountingViewModel.restoreBankSender(activeUndo.senderKey)
                                    }
                                    undoAction = null
                                }
                            ) {
                                Text(
                                    text = fStrings.undoAction,
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Manual Voucher Editor Dialog
    if (showVoucherDialog) {
        ManualVoucherEditorDialog(
            initialVoucher = editingVoucher,
            initialType = initialVoucherType,
            accounts = uiState.accounts,
            categories = uiState.categories,
            currencyUnit = currencyUnit,
            unitLabel = unitLabel,
            aStrings = aStrings,
            onSave = { voucher ->
                accountingViewModel.saveManualVoucher(voucher, aStrings.voucherSavedToast)
                showVoucherDialog = false
                editingVoucher = null
            },
            onDismiss = {
                showVoucherDialog = false
                editingVoucher = null
            }
        )
    }

    // SMS Category & Note Dialog
    editingSmsEntry?.let { entry ->
        val msgId = entry.smsMessageId
        if (msgId != null) {
            SmsCategoryNoteDialog(
                entry = entry,
                accounts = uiState.accounts,
                categories = uiState.categories,
                aStrings = aStrings,
                onSave = { catId, accountId, note ->
                    accountingViewModel.updateSmsEntryMetadata(
                        messageId = msgId,
                        categoryId = catId,
                        accountId = accountId,
                        note = note,
                        feedbackMsg = aStrings.categoryAssignedToast
                    )
                    editingSmsEntry = null
                },
                onDismiss = { editingSmsEntry = null }
            )
        }
    }
}

private fun accountingTabMeta(
    tab: AccountingTab,
    selected: Boolean,
    aStrings: com.example.util.AccountingStrings
): Pair<String, ImageVector> = when (tab) {
    AccountingTab.DASHBOARD -> aStrings.tabDashboard to
        if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AccountingTab.LEDGER -> aStrings.tabLedger to
        if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
    AccountingTab.ACCOUNTS_BUDGETS -> aStrings.tabAccountsBudgets to
        if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
    AccountingTab.DEBTS -> aStrings.tabDebts to
        if (selected) Icons.Filled.EventNote else Icons.Outlined.EventNote
    AccountingTab.RULES_EXPORT -> aStrings.tabRulesExport to
        if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
}
