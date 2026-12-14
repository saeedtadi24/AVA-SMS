package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.accounting.AccountingRepository
import com.example.data.local.PreferencesRepository
import com.example.model.AccountingUiState
import com.example.model.AppLanguage
import com.example.model.BankCurrencyUnit
import com.example.model.CustomBankSmsRule
import com.example.model.DebtRecord
import com.example.model.FinanceAccount
import com.example.model.FinanceCategory
import com.example.model.ManualVoucher
import com.example.model.SmsMessage
import com.example.model.SmsTxMetadata
import com.example.model.UnifiedLedgerEntry
import com.example.model.UserPreferences
import com.example.sms.IncomingSmsEventBus
import com.example.util.AccountingBackupBundle
import com.example.util.AccountingBackupExporter
import com.example.util.AccountingEngine
import com.example.util.OfflineSmsAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class AccountingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AccountingRepository(application.applicationContext)
    private val preferencesRepository = PreferencesRepository(application.applicationContext)

    private val rawInboxMessages = MutableStateFlow<List<SmsMessage>>(emptyList())
    private val isLoadingSms = MutableStateFlow(true)

    private val _uiFeedback = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiFeedback: SharedFlow<String> = _uiFeedback.asSharedFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UserPreferences())

    private val coreCollectionsFlow = combine(
        repository.accountsFlow,
        repository.categoriesFlow,
        repository.manualVouchersFlow,
        repository.smsMetadataFlow,
        repository.budgetsFlow
    ) { accounts, categories, vouchers, smsMeta, budgets ->
        CoreCollections(accounts, categories, vouchers, smsMeta, budgets)
    }

    private val rulesAndDebtsFlow = combine(
        repository.debtsFlow,
        repository.customBankRulesFlow,
        preferencesRepository.preferencesFlow,
        rawInboxMessages,
        isLoadingSms
    ) { debts, bankRules, prefs, smsList, loading ->
        RulesAndEnv(debts, bankRules, prefs, smsList, loading)
    }

    val uiState: StateFlow<AccountingUiState> = combine(
        coreCollectionsFlow,
        rulesAndDebtsFlow
    ) { core, env ->
        if (env.loading && env.smsList.isEmpty() && core.vouchers.isEmpty()) {
            return@combine AccountingUiState(
                isLoading = true,
                accounts = core.accounts,
                categories = core.categories,
                budgets = core.budgets,
                debts = env.debts,
                customBankRules = env.bankRules
            )
        }
        val isPersian = resolveIsPersian(env.prefs.language)
        AccountingEngine.buildAccountingState(
            rawInboxMessages = env.smsList,
            accounts = core.accounts,
            categories = core.categories,
            manualVouchers = core.vouchers,
            smsMetadata = core.smsMeta,
            budgets = core.budgets,
            debts = env.debts,
            customBankRules = env.bankRules,
            ignoredMessageIds = env.prefs.ignoredBankMessageIds,
            ignoredSenderKeys = env.prefs.ignoredBankSenders,
            isPersian = isPersian
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AccountingUiState(isLoading = true))

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
            refreshSmsData()
        }
        viewModelScope.launch {
            IncomingSmsEventBus.storeChangedEvents.collect {
                refreshSmsData(showSpinner = false)
            }
        }
    }

    fun refreshSmsData(showSpinner: Boolean = true) {
        viewModelScope.launch {
            if (showSpinner) isLoadingSms.value = true
            try {
                rawInboxMessages.value = repository.loadRecentInboxMessages(maxCount = 1200)
            } finally {
                isLoadingSms.value = false
            }
        }
    }

    fun setCurrencyUnit(unit: BankCurrencyUnit) {
        viewModelScope.launch { preferencesRepository.setBankCurrencyUnit(unit) }
    }

    // ---- Accounts ----
    fun saveAccount(account: FinanceAccount, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveAccount(account)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun deleteAccount(id: String, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteAccount(id)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Categories ----
    fun saveCategory(category: FinanceCategory, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveCategory(category)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun deleteCustomCategory(id: String, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteCustomCategory(id)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Manual Vouchers ----
    fun saveManualVoucher(voucher: ManualVoucher, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveManualVoucher(voucher)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun deleteManualVoucher(id: Long, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteManualVoucher(id)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- SMS Entry Category / Note / Account Override ----
    fun updateSmsEntryMetadata(
        messageId: Long,
        categoryId: String?,
        accountId: String?,
        note: String,
        feedbackMsg: String? = null
    ) {
        viewModelScope.launch {
            repository.saveSmsTxMetadata(
                SmsTxMetadata(
                    messageId = messageId,
                    categoryId = categoryId,
                    accountId = accountId,
                    note = note.trim()
                )
            )
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Monthly Budgets ----
    fun saveMonthlyBudget(categoryId: String, limitRial: Long, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveMonthlyBudget(categoryId, limitRial)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun deleteMonthlyBudget(categoryId: String, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteMonthlyBudget(categoryId)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Debts, Receivables, Installments & Checks ----
    fun saveDebtRecord(record: DebtRecord, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveDebtRecord(record)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun setDebtSettled(
        record: DebtRecord,
        settled: Boolean,
        postVoucherAccountId: String? = null,
        feedbackMsg: String? = null
    ) {
        viewModelScope.launch {
            repository.setDebtSettled(record, settled, postVoucherAccountId)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun deleteDebtRecord(id: Long, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteDebtRecord(id)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Custom Bank SMS Rules ----
    fun saveCustomBankRule(rule: CustomBankSmsRule, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.saveCustomBankRule(rule)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    fun setCustomBankRuleEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { repository.setCustomBankRuleEnabled(id, enabled) }
    }

    fun deleteCustomBankRule(id: String, feedbackMsg: String? = null) {
        viewModelScope.launch {
            repository.deleteCustomBankRule(id)
            feedbackMsg?.let { _uiFeedback.tryEmit(it) }
        }
    }

    // ---- Manual Exclusion / Ignore ----
    fun ignoreBankMessage(messageId: Long) {
        viewModelScope.launch { preferencesRepository.addIgnoredBankMessage(messageId) }
    }

    fun restoreBankMessage(messageId: Long) {
        viewModelScope.launch { preferencesRepository.removeIgnoredBankMessage(messageId) }
    }

    fun ignoreBankSender(address: String) {
        val senderKey = OfflineSmsAnalyzer.computeBankSenderKey(address)
        if (senderKey.isBlank()) return
        viewModelScope.launch { preferencesRepository.addIgnoredBankSender(senderKey) }
    }

    fun restoreBankSender(senderKey: String) {
        viewModelScope.launch { preferencesRepository.removeIgnoredBankSender(senderKey) }
    }

    fun clearAllIgnoredBankItems() {
        viewModelScope.launch { preferencesRepository.clearAllIgnoredBankItems() }
    }

    // ---- Export & Backup ----
    fun buildLedgerCsv(entries: List<UnifiedLedgerEntry>, isPersian: Boolean): String {
        val state = uiState.value
        val unit = preferences.value.bankCurrencyUnit
        return AccountingBackupExporter.buildLedgerCsv(
            entries = entries,
            categories = state.categories,
            currencyUnit = unit,
            isPersian = isPersian
        )
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.Default) {
        val accounts = repository.accountsFlow.first()
        val categories = repository.categoriesFlow.first()
        val vouchers = repository.manualVouchersFlow.first()
        val smsMeta = repository.smsMetadataFlow.first()
        val budgets = repository.budgetsFlow.first()
        val debts = repository.debtsFlow.first()
        val bankRules = repository.customBankRulesFlow.first()
        AccountingBackupExporter.buildBackupJson(
            AccountingBackupBundle(
                accounts = accounts,
                categories = categories,
                vouchers = vouchers,
                smsMetadata = smsMeta,
                budgets = budgets,
                debts = debts,
                bankRules = bankRules
            )
        )
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        val parsed = AccountingBackupExporter.parseBackupJson(rawJson)
        parsed.map { bundle ->
            repository.importBackupBundle(
                accounts = bundle.accounts,
                categories = bundle.categories,
                vouchers = bundle.vouchers,
                smsMetadata = bundle.smsMetadata,
                budgets = bundle.budgets,
                debts = bundle.debts,
                bankRules = bundle.bankRules
            )
            bundle.vouchers.size + bundle.accounts.size + bundle.bankRules.size + bundle.debts.size
        }
    }

    fun emitFeedback(message: String) {
        _uiFeedback.tryEmit(message)
    }

    private fun resolveIsPersian(language: AppLanguage): Boolean = when (language) {
        AppLanguage.PERSIAN -> true
        AppLanguage.ENGLISH -> false
        AppLanguage.SYSTEM -> {
            val lang = Locale.getDefault().language.lowercase(Locale.US)
            lang == "fa" || lang == "per" || lang == "fas"
        }
    }

    private data class CoreCollections(
        val accounts: List<FinanceAccount>,
        val categories: List<FinanceCategory>,
        val vouchers: List<ManualVoucher>,
        val smsMeta: List<SmsTxMetadata>,
        val budgets: List<com.example.model.MonthlyBudget>
    )

    private data class RulesAndEnv(
        val debts: List<DebtRecord>,
        val bankRules: List<CustomBankSmsRule>,
        val prefs: UserPreferences,
        val smsList: List<SmsMessage>,
        val loading: Boolean
    )
}
