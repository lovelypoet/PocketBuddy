package com.pocketbuddy.android.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FinanceInsightsEngine
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.ReconcileStrategy
import com.pocketbuddy.android.domain.SmartInsightsSnapshot
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.DailyTargetStatus
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.MonthlySummary
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.OverallPeriodMode
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.PeriodSummary
import com.pocketbuddy.android.domain.model.ThemeMode
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.OcrTextLine
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import com.pocketbuddy.android.domain.parser.ReceiptOcrParser
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
import com.pocketbuddy.android.domain.parser.VietnameseQuickAddParser
import com.pocketbuddy.android.services.AuthApiException
import com.pocketbuddy.android.services.AuthApiService
import com.pocketbuddy.android.services.AuthSession
import com.pocketbuddy.android.services.BackupPreview
import com.pocketbuddy.android.services.ExchangeRateSyncService
import com.pocketbuddy.android.services.NotificationIngestionReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class PocketBuddyViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val repository = container.repository
    private val preferences = container.preferencesStore

    private val _selectedMonth = MutableStateFlow(FormatUtils.currentYearMonth())
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    private val _overallPeriodMode = MutableStateFlow(OverallPeriodMode.MONTH)
    val overallPeriodMode: StateFlow<OverallPeriodMode> = _overallPeriodMode.asStateFlow()

    private val _selectedWeekStart = MutableStateFlow(FormatUtils.startOfWeek(LocalDate.now()))
    val selectedWeekStart: StateFlow<LocalDate> = _selectedWeekStart.asStateFlow()

    private val _selectedCalendarDate = MutableStateFlow<LocalDate?>(null)
    val selectedCalendarDate: StateFlow<LocalDate?> = _selectedCalendarDate.asStateFlow()

    private val _txCategoryFilterId = MutableStateFlow<Long?>(null)
    val txCategoryFilterId: StateFlow<Long?> = _txCategoryFilterId.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val baseCurrency: StateFlow<String> = preferences.baseCurrency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "VND")

    val exchangeRatesToVnd: StateFlow<Map<String, Double>> = preferences.exchangeRatesToVnd
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SupportedCurrencies.defaultRatesToVnd)

    val exchangeRatesUpdatedAtMillis: StateFlow<Long> = preferences.exchangeRatesUpdatedAtMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _isSyncingRates = MutableStateFlow(false)
    val isSyncingRates: StateFlow<Boolean> = _isSyncingRates.asStateFlow()

    val authSession: StateFlow<AuthSession?> = preferences.authSession
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _authErrorMessage = MutableStateFlow<String?>(null)
    val authErrorMessage: StateFlow<String?> = _authErrorMessage.asStateFlow()

    init {
        autoSyncExchangeRatesIfStale()
        autoRefreshAuthSessionIfNeeded()
    }

    val onboardingCompleted: StateFlow<Boolean?> = preferences.onboardingCompleted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val userName: StateFlow<String> = preferences.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val financialGoals: StateFlow<Set<String>> = preferences.financialGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val cycleStartDay: StateFlow<Int> = preferences.cycleStartDay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    val accountsWithBalances: StateFlow<List<AccountWithBalance>> = repository
        .observeAccountsWithBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repository
        .observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transactions: StateFlow<List<TransactionDetail>> = repository
        .observeTransactionDetails()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val monthlySummary: StateFlow<MonthlySummary> = combine(
        _selectedMonth,
        baseCurrency,
        exchangeRatesToVnd
    ) { month, base, rates -> Triple(month, base, rates) }
        .flatMapLatest { (month, base, rates) ->
            repository.observeMonthlySummary(month, base, rates)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            MonthlySummary(FormatUtils.yearMonthKey(FormatUtils.currentYearMonth()), 0L, 0L, emptyList())
        )

    private data class PeriodQueryKey(
        val mode: OverallPeriodMode,
        val month: YearMonth,
        val weekStart: LocalDate,
        val baseCurrency: String,
        val rates: Map<String, Double>
    )

    val overallSummary: StateFlow<PeriodSummary> = combine(
        _overallPeriodMode,
        _selectedMonth,
        _selectedWeekStart,
        baseCurrency,
        exchangeRatesToVnd
    ) { mode, month, weekStart, base, rates ->
        PeriodQueryKey(mode, month, weekStart, base, rates)
    }
        .flatMapLatest { key ->
            repository.observePeriodSummary(
                mode = key.mode,
                yearMonth = key.month,
                weekStart = key.weekStart,
                baseCurrency = key.baseCurrency,
                ratesToVnd = key.rates
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            PeriodSummary(
                mode = OverallPeriodMode.MONTH,
                periodLabel = FormatUtils.formatYearMonth(FormatUtils.currentYearMonth()),
                startDate = FormatUtils.currentYearMonth().atDay(1),
                endDate = FormatUtils.currentYearMonth().atEndOfMonth(),
                totalIncome = 0L,
                totalExpense = 0L,
                categoryBreakdown = emptyList(),
                dailyCashflows = emptyMap()
            )
        )

    val selectedDayTransactions: StateFlow<List<TransactionDetail>> = _selectedCalendarDate
        .flatMapLatest { date ->
            if (date == null) flowOf(emptyList())
            else repository.observeTransactionsForDay(date)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todayTransactions: StateFlow<List<TransactionDetail>> = repository
        .observeTransactionsForDay(LocalDate.now())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val budgets: StateFlow<List<BudgetProgress>> = combine(
        _selectedMonth,
        baseCurrency,
        exchangeRatesToVnd
    ) { month, base, rates -> Triple(month, base, rates) }
        .flatMapLatest { (month, base, rates) ->
            repository.observeBudgetProgress(month, base, rates)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val currentMonthBudgets = combine(baseCurrency, exchangeRatesToVnd) { base, rates -> base to rates }
        .flatMapLatest { (base, rates) ->
            repository.observeBudgetProgress(FormatUtils.currentYearMonth(), base, rates)
        }

    private val currentMonthSummary = combine(baseCurrency, exchangeRatesToVnd) { base, rates -> base to rates }
        .flatMapLatest { (base, rates) ->
            repository.observeMonthlySummary(FormatUtils.currentYearMonth(), base, rates)
        }

    val todayDailyTarget: StateFlow<DailyTargetStatus> = combine(
        todayTransactions,
        currentMonthBudgets,
        currentMonthSummary,
        baseCurrency,
        exchangeRatesToVnd
    ) { todayList, monthBudgets, monthSummary, base, rates ->
        val today = LocalDate.now()
        val ym = YearMonth.from(today)
        val remainingDays = (ym.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        val todayExpense = todayList
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, base, rates) }
        val todayIncome = todayList
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, base, rates) }

        val monthlyBudgetTotal = monthBudgets.sumOf { it.budget.limitAmount }
        val spentBeforeToday = (monthSummary.totalExpense - todayExpense).coerceAtLeast(0L)
        val remainingBeforeToday = (monthlyBudgetTotal - spentBeforeToday).coerceAtLeast(0L)
        val dailyTarget = if (monthlyBudgetTotal > 0L) remainingBeforeToday / remainingDays else 0L

        DailyTargetStatus(
            todayExpense = todayExpense,
            todayIncome = todayIncome,
            monthlyBudgetTotal = monthlyBudgetTotal,
            monthlySpentBeforeToday = spentBeforeToday,
            dailyTargetAmount = dailyTarget,
            remainingDaysInMonth = remainingDays
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DailyTargetStatus(0L, 0L, 0L, 0L, 0L, 1)
    )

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

    val appLanguage: StateFlow<AppLanguage> = preferences.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLanguage.VI)

    val smartInsights: StateFlow<SmartInsightsSnapshot> = combine(
        combine(transactions, _selectedMonth, budgets) { txList, month, budgetList ->
            Triple(txList, month, budgetList)
        },
        combine(baseCurrency, exchangeRatesToVnd, appLanguage) { base, rates, lang ->
            Triple(base, rates, lang)
        }
    ) { (txList, month, budgetList), (base, rates, lang) ->
        FinanceInsightsEngine.compute(
            allTransactions = txList,
            selectedMonth = month,
            monthBudgets = budgetList,
            baseCurrency = base,
            ratesToVnd = rates,
            lang = lang
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SmartInsightsSnapshot(null, emptyList(), emptyList(), 0L)
    )

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val bankListenerEnabled: StateFlow<Boolean> = preferences.bankListenerEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val debugLogEnabled: StateFlow<Boolean> = preferences.debugLogEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun previousMonth() {
        _selectedMonth.value = _selectedMonth.value.minusMonths(1)
        _selectedCalendarDate.value = null
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.plusMonths(1)
        _selectedCalendarDate.value = null
    }

    fun setOverallPeriodMode(mode: OverallPeriodMode) {
        _overallPeriodMode.value = mode
        val today = LocalDate.now()
        _selectedCalendarDate.value = if (mode == OverallPeriodMode.WEEK) {
            val ws = _selectedWeekStart.value
            if (!today.isBefore(ws) && !today.isAfter(ws.plusDays(6))) today else ws
        } else {
            null
        }
    }

    fun previousOverallPeriod() {
        when (_overallPeriodMode.value) {
            OverallPeriodMode.MONTH -> previousMonth()
            OverallPeriodMode.WEEK -> {
                _selectedWeekStart.value = _selectedWeekStart.value.minusWeeks(1)
                _selectedCalendarDate.value = _selectedWeekStart.value
            }
        }
    }

    fun nextOverallPeriod() {
        when (_overallPeriodMode.value) {
            OverallPeriodMode.MONTH -> nextMonth()
            OverallPeriodMode.WEEK -> {
                _selectedWeekStart.value = _selectedWeekStart.value.plusWeeks(1)
                _selectedCalendarDate.value = _selectedWeekStart.value
            }
        }
    }

    fun selectCalendarDate(date: LocalDate?) {
        _selectedCalendarDate.value = if (_selectedCalendarDate.value == date) null else date
    }

    fun setTransactionCategoryFilter(categoryId: Long?) {
        _txCategoryFilterId.value = categoryId
    }

    fun completeOnboarding(
        userName: String,
        financialGoals: Set<String>,
        cycleStartDay: Int,
        chosenBaseCurrency: String,
        wallets: List<AccountEntity>,
        enableNotificationListener: Boolean
    ) {
        viewModelScope.launch {
            preferences.setUserProfile(userName, financialGoals, cycleStartDay)
            preferences.setBaseCurrency(chosenBaseCurrency)
            preferences.setBankListenerEnabled(enableNotificationListener)
            if (wallets.isNotEmpty()) {
                repository.applyOnboardingWallets(wallets)
            }
            preferences.setOnboardingCompleted(true)
            val greeting = userName.trim().takeIf { it.isNotEmpty() }
            val lang = appLanguage.value
            _snackbarMessages.tryEmit(
                if (greeting != null) {
                    lang.tr("Chào mừng $greeting đến với PocketBuddy!", "Welcome to PocketBuddy, $greeting!")
                } else {
                    lang.tr("Chào mừng bạn đến với PocketBuddy!", "Welcome to PocketBuddy!")
                }
            )
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            repository.ensureSeeded()
            preferences.setOnboardingCompleted(true)
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            preferences.setOnboardingCompleted(false)
        }
    }

    fun parseQuickAdd(
        input: String,
        source: TransactionSource = TransactionSource.QUICK_TEXT
    ): QuickAddParseResult {
        return VietnameseQuickAddParser.parse(
            input = input,
            categories = categories.value,
            accounts = accountsWithBalances.value.map { it.account },
            learnedRules = keywordRules.value,
            history = transactions.value,
            source = source
        )
    }

    fun parseReceiptOcrLines(lines: List<OcrTextLine>): ReceiptParseResult {
        return ReceiptOcrParser.parse(
            lines = lines,
            categories = categories.value,
            accounts = accountsWithBalances.value.map { it.account },
            learnedRules = keywordRules.value,
            history = transactions.value,
            defaultCurrency = baseCurrency.value
        )
    }

    fun saveQuickAdd(parsed: QuickAddParseResult) {
        val rawAmount = parsed.amount ?: return
        val account = parsed.suggestedAccount ?: accountsWithBalances.value.firstOrNull()?.account ?: return
        val amountInAccountCurrency = CurrencyConverter.convert(
            amountMinor = rawAmount,
            fromCode = parsed.currencyCode,
            toCode = account.currencyCode,
            ratesToVnd = exchangeRatesToVnd.value
        )
        val toAccount = if (parsed.type == TransactionType.TRANSFER) parsed.suggestedToAccount else null
        val toAmount = if (toAccount != null && toAccount.currencyCode != account.currencyCode) {
            CurrencyConverter.convert(
                amountMinor = amountInAccountCurrency,
                fromCode = account.currencyCode,
                toCode = toAccount.currencyCode,
                ratesToVnd = exchangeRatesToVnd.value
            )
        } else null

        viewModelScope.launch {
            repository.saveTransaction(
                TransactionEntity(
                    type = parsed.type,
                    amount = amountInAccountCurrency,
                    currencyCode = account.currencyCode,
                    accountId = account.id,
                    toAccountId = toAccount?.id,
                    toAmount = toAmount,
                    categoryId = if (parsed.type == TransactionType.TRANSFER) null else parsed.suggestedCategory?.id,
                    note = parsed.note,
                    transactionTimeMillis = parsed.transactionTimeMillis,
                    source = parsed.source
                ),
                learnKeywordFromNote = true
            )
            val formattedAmt = CurrencyConverter.formatMoney(amountInAccountCurrency, account.currencyCode)
            _snackbarMessages.tryEmit(
                appLanguage.value.tr(
                    "Đã lưu: ${parsed.note} ($formattedAmt)",
                    "Saved: ${parsed.note} ($formattedAmt)"
                )
            )
        }
    }

    fun saveTransaction(
        existingId: Long,
        type: TransactionType,
        amount: Long,
        currencyCode: String,
        accountId: Long,
        toAccountId: Long?,
        toAmount: Long?,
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
                    currencyCode = currencyCode,
                    accountId = accountId,
                    toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                    toAmount = if (type == TransactionType.TRANSFER) toAmount else null,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    merchantName = if (type == TransactionType.TRANSFER) null else merchantName?.trim()?.takeIf { it.isNotEmpty() },
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    transactionTimeMillis = transactionTimeMillis,
                    source = source
                ),
                items = items,
                learnKeywordFromNote = true
            )
            val lang = appLanguage.value
            _snackbarMessages.tryEmit(
                if (existingId == 0L) lang.tr("Đã thêm giao dịch", "Transaction added")
                else lang.tr("Đã cập nhật giao dịch", "Transaction updated")
            )
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _snackbarMessages.tryEmit(
                appLanguage.value.tr(
                    "Đã xóa giao dịch",
                    "Transaction deleted"
                )
            )
        }
    }

    fun saveAccount(
        existingId: Long,
        name: String,
        type: AccountType,
        currencyCode: String,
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
                    currencyCode = currencyCode,
                    initialBalance = initialBalance,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    linkedPackageName = linkedPackageName?.takeIf { it.isNotBlank() }
                )
            )
            val trimmed = name.trim()
            val lang = appLanguage.value
            _snackbarMessages.tryEmit(
                if (existingId == 0L) lang.tr("Đã thêm ví $trimmed", "Added wallet $trimmed")
                else lang.tr("Đã cập nhật ví $trimmed", "Updated wallet $trimmed")
            )
        }
    }

    fun archiveAccount(id: Long) {
        viewModelScope.launch {
            repository.archiveAccount(id)
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã lưu trữ ví", "Wallet archived"))
        }
    }

    fun reconcileAccountBalance(
        accountId: Long,
        accountName: String,
        currencyCode: String,
        targetBalanceMinor: Long,
        strategy: ReconcileStrategy,
        note: String?
    ) {
        viewModelScope.launch {
            val preview = repository.reconcileAccountBalance(
                accountId = accountId,
                targetBalanceMinor = targetBalanceMinor,
                strategy = strategy,
                note = note
            )
            val lang = appLanguage.value
            if (preview != null && preview.hasDifference) {
                val formattedTarget = CurrencyConverter.formatMoney(targetBalanceMinor, currencyCode)
                _snackbarMessages.tryEmit(
                    lang.tr(
                        "Đã đối soát ví $accountName về $formattedTarget",
                        "Reconciled $accountName to $formattedTarget"
                    )
                )
            } else {
                _snackbarMessages.tryEmit(
                    lang.tr("Số dư ví $accountName đã khớp", "$accountName balance is already matched")
                )
            }
        }
    }

    fun saveCategory(
        existing: CategoryEntity? = null,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val entity = if (existing != null) {
                existing.copy(
                    name = trimmed,
                    iconKey = iconKey,
                    colorHex = colorHex
                )
            } else {
                CategoryEntity(
                    name = trimmed,
                    type = type,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    isDefault = false,
                    sortOrder = 99
                )
            }
            repository.saveCategory(entity)
            val lang = appLanguage.value
            _snackbarMessages.tryEmit(
                if (existing == null) lang.tr("Đã thêm danh mục \"$trimmed\"", "Added category \"$trimmed\"")
                else lang.tr("Đã cập nhật danh mục \"$trimmed\"", "Updated category \"$trimmed\"")
            )
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            _snackbarMessages.tryEmit(
                appLanguage.value.tr("Đã xóa danh mục \"${category.name}\"", "Deleted category \"${category.name}\"")
            )
        }
    }

    fun saveBudget(categoryId: Long, limitAmount: Long) {
        val ym = FormatUtils.yearMonthKey(_selectedMonth.value)
        viewModelScope.launch {
            repository.upsertBudget(categoryId, ym, limitAmount)
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã lưu ngân sách tháng", "Monthly budget saved"))
        }
    }

    fun deleteBudget(budgetId: Long) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã xóa ngân sách", "Budget deleted"))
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
            _snackbarMessages.tryEmit(
                appLanguage.value.tr(
                    "Đã duyệt giao dịch ${CurrencyConverter.formatMoney(pending.parsedAmount, pending.currencyCode)}",
                    "Approved ${CurrencyConverter.formatMoney(pending.parsedAmount, pending.currencyCode)}"
                )
            )
        }
    }

    fun dismissPendingNotification(id: Long) {
        viewModelScope.launch {
            repository.dismissPendingNotification(id)
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã bỏ qua thông báo", "Notification dismissed"))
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
                allowUnknownPackage = false,
                lang = appLanguage.value
            )
            _snackbarMessages.tryEmit(report.outcomeMessage)
            onResult(report)
        }
    }

    fun clearDebugLogs() {
        viewModelScope.launch {
            repository.clearDebugLogs()
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã xóa nhật ký thông báo", "Debug logs cleared"))
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferences.setAppLanguage(language)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setBaseCurrency(code: String) {
        viewModelScope.launch {
            preferences.setBaseCurrency(code)
            _snackbarMessages.tryEmit(
                appLanguage.value.tr("Đã đổi tiền tệ chính sang $code", "Primary currency changed to $code")
            )
        }
    }

    fun setExchangeRateToVnd(currencyCode: String, rateToVnd: Double) {
        viewModelScope.launch {
            preferences.setExchangeRateToVnd(currencyCode, rateToVnd)
            _snackbarMessages.tryEmit(
                appLanguage.value.tr(
                    "Đã cập nhật tỷ giá 1 $currencyCode = ${FormatUtils.formatVnd(rateToVnd.toLong())}",
                    "Updated rate: 1 $currencyCode = ${FormatUtils.formatVnd(rateToVnd.toLong())}"
                )
            )
        }
    }

    private fun autoSyncExchangeRatesIfStale() {
        viewModelScope.launch {
            val lastUpdated = preferences.exchangeRatesUpdatedAtMillis.first()
            val staleThresholdMs = 24L * 60L * 60L * 1000L
            if (System.currentTimeMillis() - lastUpdated >= staleThresholdMs) {
                refreshExchangeRates(showFeedback = false)
            }
        }
    }

    fun refreshExchangeRates(showFeedback: Boolean = true) {
        if (_isSyncingRates.value) return
        viewModelScope.launch {
            _isSyncingRates.value = true
            val result = ExchangeRateSyncService.fetchLatestRatesToVnd()
            _isSyncingRates.value = false
            result.fold(
                onSuccess = { rates ->
                    preferences.setAllExchangeRatesToVnd(rates, System.currentTimeMillis())
                    if (showFeedback) {
                        val eurRate = (rates["EUR"] ?: 27500.0).toLong()
                        _snackbarMessages.tryEmit(
                            appLanguage.value.tr(
                                "Đã cập nhật tỷ giá hôm nay (1 EUR = ${FormatUtils.formatVnd(eurRate)})",
                                "Updated today's rates (1 EUR = ${FormatUtils.formatVnd(eurRate)})"
                            )
                        )
                    }
                },
                onFailure = {
                    if (showFeedback) {
                        _snackbarMessages.tryEmit(
                            appLanguage.value.tr(
                                "Chưa tải được tỷ giá — đang dùng tỷ giá lưu trên máy",
                                "Couldn't refresh rates — using saved offline rates"
                            )
                        )
                    }
                }
            )
        }
    }

    fun setBankListenerEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBankListenerEnabled(enabled) }
    }

    fun setDebugLogEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDebugLogEnabled(enabled) }
    }

    fun updateUserProfile(name: String, cycleStartDay: Int) {
        viewModelScope.launch {
            preferences.setUserProfile(
                name = name,
                goals = financialGoals.value,
                cycleStartDay = cycleStartDay
            )
            _snackbarMessages.tryEmit(appLanguage.value.tr("Đã cập nhật hồ sơ cá nhân", "Profile updated"))
        }
    }

    fun clearAuthError() {
        _authErrorMessage.value = null
    }

    private fun autoRefreshAuthSessionIfNeeded() {
        viewModelScope.launch {
            val session = preferences.authSession.first() ?: return@launch
            if (session.isRefreshTokenExpired()) {
                preferences.clearAuthSession()
                return@launch
            }
            if (session.isAccessTokenExpired()) {
                AuthApiService.refresh(session.refreshToken).fold(
                    onSuccess = { refreshed -> preferences.saveAuthSession(refreshed) },
                    onFailure = { err ->
                        if (err is AuthApiException && err.statusCode == 401) {
                            preferences.clearAuthSession()
                        }
                    }
                )
            }
        }
    }

    fun loginWithEmail(
        email: String,
        password: String,
        onSuccess: () -> Unit = {}
    ) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authErrorMessage.value = null
            val result = AuthApiService.login(email = email, password = password)
            _isAuthLoading.value = false
            result.fold(
                onSuccess = { session ->
                    preferences.saveAuthSession(session)
                    val display = session.user.displayName.ifBlank { session.user.email }
                    _snackbarMessages.tryEmit(
                        appLanguage.value.tr(
                            "Chào mừng trở lại, $display!",
                            "Welcome back, $display!"
                        )
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _authErrorMessage.value = AuthApiService.localizeError(err, appLanguage.value)
                }
            )
        }
    }

    fun registerWithEmail(
        fullName: String,
        email: String,
        password: String,
        onSuccess: () -> Unit = {}
    ) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authErrorMessage.value = null
            val result = AuthApiService.register(
                email = email,
                password = password,
                displayName = fullName.trim().takeIf { it.isNotEmpty() },
                baseCurrency = baseCurrency.value,
                cycleStartDay = cycleStartDay.value
            )
            _isAuthLoading.value = false
            result.fold(
                onSuccess = { session ->
                    preferences.saveAuthSession(session)
                    val display = session.user.displayName.ifBlank { session.user.email }
                    _snackbarMessages.tryEmit(
                        appLanguage.value.tr(
                            "Đã tạo tài khoản thành công · Chào $display!",
                            "Account created · Welcome, $display!"
                        )
                    )
                    onSuccess()
                },
                onFailure = { err ->
                    _authErrorMessage.value = AuthApiService.localizeError(err, appLanguage.value)
                }
            )
        }
    }

    fun syncCloudProfile() {
        val current = authSession.value ?: return
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            var activeSession = current
            if (activeSession.isAccessTokenExpired()) {
                val refreshed = AuthApiService.refresh(activeSession.refreshToken).getOrNull()
                if (refreshed != null) {
                    preferences.saveAuthSession(refreshed)
                    activeSession = refreshed
                }
            }
            var meResult = AuthApiService.fetchMe(activeSession.accessToken)
            if (meResult.isFailure && (meResult.exceptionOrNull() as? AuthApiException)?.statusCode == 401) {
                val refreshed = AuthApiService.refresh(activeSession.refreshToken).getOrNull()
                if (refreshed != null) {
                    preferences.saveAuthSession(refreshed)
                    meResult = AuthApiService.fetchMe(refreshed.accessToken)
                }
            }
            _isAuthLoading.value = false
            meResult.fold(
                onSuccess = { profile ->
                    preferences.updateAuthProfile(profile)
                    _snackbarMessages.tryEmit(
                        appLanguage.value.tr(
                            "Phiên đăng nhập hợp lệ (${profile.email})",
                            "Cloud session verified (${profile.email})"
                        )
                    )
                },
                onFailure = { err ->
                    if (err is AuthApiException && err.statusCode == 401) {
                        preferences.clearAuthSession()
                        _snackbarMessages.tryEmit(
                            appLanguage.value.tr(
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
                                "Session expired. Please sign in again."
                            )
                        )
                    } else {
                        _snackbarMessages.tryEmit(AuthApiService.localizeError(err, appLanguage.value))
                    }
                }
            )
        }
    }

    fun logout() {
        val current = authSession.value
        viewModelScope.launch {
            _isAuthLoading.value = true
            if (current != null) {
                // Best-effort revoke refresh token on server; always clear local session even if offline
                AuthApiService.logout(current.accessToken, current.refreshToken)
            }
            preferences.clearAuthSession()
            _isAuthLoading.value = false
            _snackbarMessages.tryEmit(
                appLanguage.value.tr("Đã đăng xuất tài khoản", "Signed out")
            )
        }
    }

    fun inspectBackupJson(json: String): Result<BackupPreview> = container.backupService.inspectJson(json)

    suspend fun exportBackupJson(): String = container.backupService.exportJson()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = container.backupService.importJson(json)
            result.fold(
                onSuccess = { count ->
                    _snackbarMessages.tryEmit(
                        appLanguage.value.tr(
                            "Khôi phục thành công ($count giao dịch)",
                            "Restore succeeded ($count transactions)"
                        )
                    )
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(
                        appLanguage.value.tr(
                            "Lỗi khôi phục: ${err.message ?: "File không hợp lệ"}",
                            "Restore failed: ${err.message ?: "Invalid file"}"
                        )
                    )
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
