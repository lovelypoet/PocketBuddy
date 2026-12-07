package com.pocketbuddy.android.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.MonthlySummary
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.ThemeMode
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import com.pocketbuddy.android.domain.parser.VietnameseQuickAddParser
import com.pocketbuddy.android.services.NotificationIngestionReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class PocketBuddyViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val repository = container.repository
    private val preferences = container.preferencesStore

    private val _selectedMonth = MutableStateFlow(FormatUtils.currentYearMonth())
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val accountsWithBalances: StateFlow<List<AccountWithBalance>> = repository
        .observeAccountsWithBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repository
        .observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transactions: StateFlow<List<TransactionDetail>> = repository
        .observeTransactionDetails()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val monthlySummary: StateFlow<MonthlySummary> = _selectedMonth
        .flatMapLatest { repository.observeMonthlySummary(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            MonthlySummary(FormatUtils.yearMonthKey(FormatUtils.currentYearMonth()), 0L, 0L, emptyList())
        )

    val budgets: StateFlow<List<BudgetProgress>> = _selectedMonth
        .flatMapLatest { repository.observeBudgetProgress(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingNotifications: StateFlow<List<PendingNotificationEntity>> = repository
        .observePendingNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingCount: StateFlow<Int> = repository
        .observePendingNotificationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val debugLogs: StateFlow<List<NotificationDebugLogEntity>> = repository
        .observeNotificationDebugLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val keywordRules: StateFlow<List<KeywordRuleEntity>> = repository
        .observeKeywordRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val bankListenerEnabled: StateFlow<Boolean> = preferences.bankListenerEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val debugLogEnabled: StateFlow<Boolean> = preferences.debugLogEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun previousMonth() {
        _selectedMonth.value = _selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.plusMonths(1)
    }

    fun parseQuickAdd(input: String): QuickAddParseResult {
        return VietnameseQuickAddParser.parse(
            input = input,
            categories = categories.value,
            accounts = accountsWithBalances.value.map { it.account },
            learnedRules = keywordRules.value
        )
    }

    fun saveQuickAdd(parsed: QuickAddParseResult) {
        val amount = parsed.amount ?: return
        val accountId = parsed.suggestedAccount?.id ?: accountsWithBalances.value.firstOrNull()?.account?.id ?: return
        viewModelScope.launch {
            repository.saveTransaction(
                TransactionEntity(
                    type = parsed.type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = if (parsed.type == TransactionType.TRANSFER) parsed.suggestedToAccount?.id else null,
                    categoryId = if (parsed.type == TransactionType.TRANSFER) null else parsed.suggestedCategory?.id,
                    note = parsed.note,
                    transactionTimeMillis = parsed.transactionTimeMillis,
                    source = TransactionSource.QUICK_TEXT
                ),
                learnKeywordFromNote = true
            )
            _snackbarMessages.tryEmit("Đã lưu: ${parsed.note} (${FormatUtils.formatVnd(amount)})")
        }
    }

    fun saveTransaction(
        existingId: Long,
        type: TransactionType,
        amount: Long,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        merchantName: String?,
        note: String?,
        transactionTimeMillis: Long,
        source: TransactionSource,
        items: List<TransactionItemEntity>
    ) {
        viewModelScope.launch {
            repository.saveTransaction(
                TransactionEntity(
                    id = existingId,
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    merchantName = merchantName?.trim()?.takeIf { it.isNotEmpty() },
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    transactionTimeMillis = transactionTimeMillis,
                    source = source
                ),
                items = items,
                learnKeywordFromNote = true
            )
            _snackbarMessages.tryEmit(if (existingId == 0L) "Đã thêm giao dịch" else "Đã cập nhật giao dịch")
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _snackbarMessages.tryEmit("Đã xóa giao dịch")
        }
    }

    fun saveAccount(
        existingId: Long,
        name: String,
        type: AccountType,
        initialBalance: Long,
        colorHex: Long,
        linkedPackageName: String?
    ) {
        val iconKey = when (type) {
            AccountType.CASH -> "payments"
            AccountType.BANK -> "account_balance"
            AccountType.E_WALLET -> "account_balance_wallet"
            AccountType.CREDIT_CARD -> "credit_card"
        }
        viewModelScope.launch {
            repository.saveAccount(
                AccountEntity(
                    id = existingId,
                    name = name.trim(),
                    type = type,
                    initialBalance = initialBalance,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    linkedPackageName = linkedPackageName?.takeIf { it.isNotBlank() }
                )
            )
            _snackbarMessages.tryEmit(if (existingId == 0L) "Đã thêm ví \"$name\"" else "Đã cập nhật ví \"$name\"")
        }
    }

    fun archiveAccount(id: Long) {
        viewModelScope.launch {
            repository.archiveAccount(id)
            _snackbarMessages.tryEmit("Đã lưu trữ ví")
        }
    }

    fun saveCategory(name: String, type: TransactionType, iconKey: String, colorHex: Long) {
        viewModelScope.launch {
            repository.saveCategory(
                CategoryEntity(
                    name = name.trim(),
                    type = type,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    isDefault = false,
                    sortOrder = 99
                )
            )
            _snackbarMessages.tryEmit("Đã thêm danh mục \"$name\"")
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            _snackbarMessages.tryEmit("Đã xóa danh mục \"${category.name}\"")
        }
    }

    fun saveBudget(categoryId: Long, limitAmount: Long) {
        val ym = FormatUtils.yearMonthKey(_selectedMonth.value)
        viewModelScope.launch {
            repository.upsertBudget(categoryId, ym, limitAmount)
            _snackbarMessages.tryEmit("Đã lưu ngân sách tháng")
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            _snackbarMessages.tryEmit("Đã xóa ngân sách")
        }
    }

    fun approvePendingNotification(
        pending: PendingNotificationEntity,
        type: TransactionType,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        note: String
    ) {
        viewModelScope.launch {
            repository.approvePendingNotification(
                pending = pending,
                type = type,
                amount = pending.parsedAmount,
                accountId = accountId,
                toAccountId = toAccountId,
                categoryId = categoryId,
                merchantName = pending.parsedMerchant,
                note = note
            )
            _snackbarMessages.tryEmit("Đã duyệt giao dịch ${FormatUtils.formatVnd(pending.parsedAmount)}")
        }
    }

    fun dismissPendingNotification(id: Long) {
        viewModelScope.launch {
            repository.dismissPendingNotification(id)
            _snackbarMessages.tryEmit("Đã bỏ qua thông báo")
        }
    }

    fun simulateBankNotification(
        packageName: String,
        title: String,
        body: String,
        onResult: (NotificationIngestionReport) -> Unit = {}
    ) {
        viewModelScope.launch {
            val report = container.notificationProcessor.process(
                packageName = packageName,
                title = title,
                body = body,
                recordDebugLog = true,
                allowUnknownPackage = false
            )
            _snackbarMessages.tryEmit(report.outcomeMessage)
            onResult(report)
        }
    }

    fun clearDebugLogs() {
        viewModelScope.launch {
            repository.clearDebugLogs()
            _snackbarMessages.tryEmit("Đã xóa nhật ký thông báo")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setBankListenerEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBankListenerEnabled(enabled) }
    }

    fun setDebugLogEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDebugLogEnabled(enabled) }
    }

    suspend fun exportBackupJson(): String = container.backupService.exportJson()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = container.backupService.importJson(json)
            result.fold(
                onSuccess = { count ->
                    _snackbarMessages.tryEmit("Khôi phục thành công ($count giao dịch)")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit("Lỗi khôi phục: ${err.message ?: "File không hợp lệ"}")
                }
            )
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PocketBuddyViewModel(container) as T
        }
    }
}
