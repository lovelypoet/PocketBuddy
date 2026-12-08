package com.pocketbuddy.android.repository

import androidx.room.withTransaction
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.ReconcilePreview
import com.pocketbuddy.android.domain.ReconcileStrategy
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.WalletReconciliationCalculator
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.CategorySpending
import com.pocketbuddy.android.domain.model.DailyCashflow
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.MonthlySummary
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.OverallPeriodMode
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.PendingStatus
import com.pocketbuddy.android.domain.model.PeriodSummary
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.repository.local.PocketBuddyDatabase
import com.pocketbuddy.android.repository.local.SeedData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

class PocketBuddyRepository(
    private val db: PocketBuddyDatabase
) {
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val transactionItemDao = db.transactionItemDao()
    private val budgetDao = db.budgetDao()
    private val pendingNotificationDao = db.pendingNotificationDao()
    private val debugLogDao = db.notificationDebugLogDao()
    private val keywordRuleDao = db.keywordRuleDao()

    suspend fun ensureSeeded() {
        db.withTransaction {
            if (accountDao.count() == 0) {
                accountDao.insertAll(SeedData.defaultAccounts)
            }
            if (categoryDao.count() == 0) {
                categoryDao.insertAll(SeedData.defaultCategories)
            }
        }
    }

    // ---- Accounts ----
    fun observeAccounts(): Flow<List<AccountEntity>> = accountDao.observeActiveAccounts()

    fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>> {
        return combine(
            accountDao.observeActiveAccounts(),
            transactionDao.observeAll()
        ) { accounts, transactions ->
            val deltas = HashMap<Long, Long>()
            for (tx in transactions) {
                when (tx.type) {
                    TransactionType.EXPENSE -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amount
                    }
                    TransactionType.INCOME -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) + tx.amount
                    }
                    TransactionType.TRANSFER -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amount
                        tx.toAccountId?.let { targetId ->
                            val creditAmount = tx.toAmount ?: tx.amount
                            deltas[targetId] = (deltas[targetId] ?: 0L) + creditAmount
                        }
                    }
                }
            }
            accounts.map { account ->
                AccountWithBalance(
                    account = account,
                    currentBalance = account.initialBalance + (deltas[account.id] ?: 0L)
                )
            }
        }
    }

    suspend fun saveAccount(account: AccountEntity): Long {
        return if (account.id == 0L) {
            accountDao.insert(account)
        } else {
            accountDao.update(account)
            account.id
        }
    }

    suspend fun applyOnboardingWallets(wallets: List<AccountEntity>) {
        if (wallets.isEmpty()) return
        db.withTransaction {
            val existingTxCount = transactionDao.getAllOnce().size
            val existingAccounts = accountDao.getAllOnce().filter { !it.isArchived }
            val hasExistingIds = wallets.any { it.id > 0L }

            if (existingTxCount == 0 && !hasExistingIds) {
                accountDao.deleteAll()
                accountDao.insertAll(wallets)
            } else {
                // On fresh setup (0 transactions), sync any currency/name edits on the seeded wallet
                if (existingTxCount == 0) {
                    val existingById = existingAccounts.associateBy { it.id }
                    wallets.filter { it.id > 0L }.forEach { w ->
                        val current = existingById[w.id]
                        if (current != null && (current.currencyCode != w.currencyCode || current.name != w.name || current.initialBalance != w.initialBalance)) {
                            accountDao.update(current.copy(name = w.name, currencyCode = w.currencyCode, initialBalance = w.initialBalance))
                        }
                    }
                }
                // Insert all genuinely new wallets created in Step 4 without duplicating existing ones
                val existingKeys = existingAccounts.map {
                    "${FormatUtils.normalizeVietnamese(it.name)}|${it.currencyCode.uppercase()}"
                }.toMutableSet()
                val newWallets = wallets.filter { w ->
                    if (w.id > 0L) {
                        false
                    } else {
                        val key = "${FormatUtils.normalizeVietnamese(w.name)}|${w.currencyCode.uppercase()}"
                        existingKeys.add(key)
                    }
                }
                if (newWallets.isNotEmpty()) {
                    accountDao.insertAll(newWallets)
                }
            }
            if (categoryDao.count() == 0) {
                categoryDao.insertAll(SeedData.defaultCategories)
            }
        }
    }

    suspend fun archiveAccount(accountId: Long) = accountDao.archive(accountId)

    suspend fun reconcileAccountBalance(
        accountId: Long,
        targetBalanceMinor: Long,
        strategy: ReconcileStrategy,
        note: String?
    ): ReconcilePreview? {
        return db.withTransaction {
            val account = accountDao.getById(accountId) ?: return@withTransaction null
            val allTx = transactionDao.getAllOnce()
            var txDelta = 0L
            for (tx in allTx) {
                when (tx.type) {
                    TransactionType.EXPENSE -> if (tx.accountId == accountId) txDelta -= tx.amount
                    TransactionType.INCOME -> if (tx.accountId == accountId) txDelta += tx.amount
                    TransactionType.TRANSFER -> {
                        if (tx.accountId == accountId) txDelta -= tx.amount
                        if (tx.toAccountId == accountId) txDelta += (tx.toAmount ?: tx.amount)
                    }
                }
            }
            val currentBalance = account.initialBalance + txDelta
            val preview = WalletReconciliationCalculator.compute(currentBalance, targetBalanceMinor)
            if (!preview.hasDifference) return@withTransaction preview

            when (strategy) {
                ReconcileStrategy.INITIAL_BALANCE_ONLY -> {
                    accountDao.update(account.copy(initialBalance = account.initialBalance + preview.delta))
                }
                ReconcileStrategy.ADJUSTMENT_TRANSACTION -> {
                    val adjType = preview.adjustmentType ?: return@withTransaction preview
                    val categories = categoryDao.getAllOnce().filter { it.type == adjType }
                    val fallbackCategory = categories.lastOrNull { it.name.contains("khác", ignoreCase = true) }
                        ?: categories.lastOrNull()
                    val cleanNote = note?.trim()?.takeIf { it.isNotBlank() } ?: "Đối soát số dư ví"
                    transactionDao.insert(
                        TransactionEntity(
                            type = adjType,
                            amount = preview.adjustmentAmount,
                            currencyCode = account.currencyCode,
                            accountId = account.id,
                            categoryId = fallbackCategory?.id,
                            note = cleanNote,
                            transactionTimeMillis = System.currentTimeMillis(),
                            source = TransactionSource.MANUAL
                        )
                    )
                }
            }
            preview
        }
    }

    suspend fun getAllAccountsOnce(): List<AccountEntity> = accountDao.getAllOnce()

    suspend fun findAccountByLinkedPackage(packageName: String): AccountEntity? =
        accountDao.findByLinkedPackage(packageName)

    // ---- Categories ----
    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    suspend fun getAllCategoriesOnce(): List<CategoryEntity> = categoryDao.getAllOnce()

    suspend fun saveCategory(category: CategoryEntity): Long {
        return if (category.id == 0L) {
            categoryDao.insert(category)
        } else {
            categoryDao.update(category)
            category.id
        }
    }

    suspend fun deleteCategory(category: CategoryEntity) = categoryDao.delete(category)

    // ---- Transactions ----
    fun observeTransactionDetails(): Flow<List<TransactionDetail>> {
        return combine(
            transactionDao.observeAll(),
            accountDao.observeActiveAccounts(),
            categoryDao.observeAll(),
            transactionItemDao.observeAll()
        ) { transactions, accounts, categories, items ->
            val accountMap = accounts.associateBy { it.id }
            val categoryMap = categories.associateBy { it.id }
            val itemsByTx = items.groupBy { it.transactionId }
            transactions.map { tx ->
                TransactionDetail(
                    transaction = tx,
                    account = accountMap[tx.accountId],
                    toAccount = tx.toAccountId?.let { accountMap[it] },
                    category = tx.categoryId?.let { categoryMap[it] },
                    items = itemsByTx[tx.id].orEmpty()
                )
            }
        }
    }

    fun observeMonthlySummary(
        yearMonth: YearMonth,
        baseCurrency: String = "VND",
        ratesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd
    ): Flow<MonthlySummary> {
        val (startMillis, endMillis) = FormatUtils.monthRangeMillis(yearMonth)
        return combine(
            transactionDao.observeInRange(startMillis, endMillis),
            categoryDao.observeAll()
        ) { transactions, categories ->
            val categoryMap = categories.associateBy { it.id }
            var totalIncome = 0L
            var totalExpense = 0L
            val expenseByCategory = HashMap<Long, Pair<Long, Int>>()

            for (tx in transactions) {
                val converted = CurrencyConverter.convert(tx.amount, tx.currencyCode, baseCurrency, ratesToVnd)
                when (tx.type) {
                    TransactionType.INCOME -> totalIncome += converted
                    TransactionType.EXPENSE -> {
                        totalExpense += converted
                        val catId = tx.categoryId ?: -1L
                        val current = expenseByCategory[catId] ?: (0L to 0)
                        expenseByCategory[catId] = (current.first + converted) to (current.second + 1)
                    }
                    TransactionType.TRANSFER -> Unit
                }
            }

            val breakdown = expenseByCategory.entries
                .mapNotNull { (catId, stats) ->
                    val cat = categoryMap[catId] ?: return@mapNotNull null
                    val pct = if (totalExpense > 0L) stats.first.toFloat() / totalExpense.toFloat() else 0f
                    CategorySpending(
                        category = cat,
                        totalAmount = stats.first,
                        percentage = pct,
                        transactionCount = stats.second
                    )
                }
                .sortedByDescending { it.totalAmount }

            MonthlySummary(
                yearMonth = FormatUtils.yearMonthKey(yearMonth),
                totalIncome = totalIncome,
                totalExpense = totalExpense,
                categoryBreakdown = breakdown
            )
        }
    }

    /**
     * Indexed Room SQL query aggregating totals, category breakdown, and per-day cashflow
     * for either a full month or a 7-day Monday-Sunday week, converted into [baseCurrency].
     */
    fun observePeriodSummary(
        mode: OverallPeriodMode,
        yearMonth: YearMonth,
        weekStart: LocalDate,
        baseCurrency: String = "VND",
        ratesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd
    ): Flow<PeriodSummary> {
        val (startDate, endDate, periodLabel, rangeMillis) = when (mode) {
            OverallPeriodMode.MONTH -> {
                val start = yearMonth.atDay(1)
                val end = yearMonth.atEndOfMonth()
                PeriodWindow(start, end, FormatUtils.formatYearMonth(yearMonth), FormatUtils.monthRangeMillis(yearMonth))
            }
            OverallPeriodMode.WEEK -> {
                val start = weekStart
                val end = weekStart.plusDays(6)
                PeriodWindow(start, end, FormatUtils.formatWeekRange(weekStart), FormatUtils.weekRangeMillis(weekStart))
            }
        }

        return combine(
            transactionDao.observeInRange(rangeMillis.first, rangeMillis.second),
            categoryDao.observeAll()
        ) { transactions, categories ->
            val categoryMap = categories.associateBy { it.id }
            var totalIncome = 0L
            var totalExpense = 0L
            val expenseByCategory = HashMap<Long, Pair<Long, Int>>()
            val dailyMap = HashMap<LocalDate, DailyCashflow>()

            for (tx in transactions) {
                val txDate = FormatUtils.toLocalDate(tx.transactionTimeMillis)
                val prevDay = dailyMap[txDate] ?: DailyCashflow(date = txDate)
                val converted = CurrencyConverter.convert(tx.amount, tx.currencyCode, baseCurrency, ratesToVnd)
                when (tx.type) {
                    TransactionType.INCOME -> {
                        totalIncome += converted
                        dailyMap[txDate] = prevDay.copy(
                            totalIncome = prevDay.totalIncome + converted,
                            transactionCount = prevDay.transactionCount + 1
                        )
                    }
                    TransactionType.EXPENSE -> {
                        totalExpense += converted
                        dailyMap[txDate] = prevDay.copy(
                            totalExpense = prevDay.totalExpense + converted,
                            transactionCount = prevDay.transactionCount + 1
                        )
                        val catId = tx.categoryId ?: -1L
                        val current = expenseByCategory[catId] ?: (0L to 0)
                        expenseByCategory[catId] = (current.first + converted) to (current.second + 1)
                    }
                    TransactionType.TRANSFER -> {
                        dailyMap[txDate] = prevDay.copy(
                            transactionCount = prevDay.transactionCount + 1
                        )
                    }
                }
            }

            val breakdown = expenseByCategory.entries
                .mapNotNull { (catId, stats) ->
                    val cat = categoryMap[catId] ?: return@mapNotNull null
                    val pct = if (totalExpense > 0L) stats.first.toFloat() / totalExpense.toFloat() else 0f
                    CategorySpending(
                        category = cat,
                        totalAmount = stats.first,
                        percentage = pct,
                        transactionCount = stats.second
                    )
                }
                .sortedByDescending { it.totalAmount }

            PeriodSummary(
                mode = mode,
                periodLabel = periodLabel,
                startDate = startDate,
                endDate = endDate,
                totalIncome = totalIncome,
                totalExpense = totalExpense,
                categoryBreakdown = breakdown,
                dailyCashflows = dailyMap
            )
        }
    }

    /**
     * Direct indexed Room SQL query for all transactions occurring on a specific calendar date.
     */
    fun observeTransactionsForDay(date: LocalDate): Flow<List<TransactionDetail>> {
        val (dayStart, dayEnd) = FormatUtils.dayRangeMillis(date)
        return combine(
            transactionDao.observeInRange(dayStart, dayEnd),
            accountDao.observeActiveAccounts(),
            categoryDao.observeAll(),
            transactionItemDao.observeAll()
        ) { transactions, accounts, categories, items ->
            val accountMap = accounts.associateBy { it.id }
            val categoryMap = categories.associateBy { it.id }
            val itemsByTx = items.groupBy { it.transactionId }
            transactions.map { tx ->
                TransactionDetail(
                    transaction = tx,
                    account = accountMap[tx.accountId],
                    toAccount = tx.toAccountId?.let { accountMap[it] },
                    category = tx.categoryId?.let { categoryMap[it] },
                    items = itemsByTx[tx.id].orEmpty()
                )
            }
        }
    }

    private data class PeriodWindow(
        val startDate: LocalDate,
        val endDate: LocalDate,
        val periodLabel: String,
        val rangeMillis: Pair<Long, Long>
    )

    suspend fun saveTransaction(
        transaction: TransactionEntity,
        items: List<TransactionItemEntity> = emptyList(),
        learnKeywordFromNote: Boolean = true
    ): Long {
        val txId = db.withTransaction {
            val savedId = if (transaction.id == 0L) {
                transactionDao.insert(transaction)
            } else {
                transactionDao.update(transaction)
                transaction.id
            }
            transactionItemDao.deleteByTransactionId(savedId)
            if (items.isNotEmpty()) {
                transactionItemDao.insertAll(items.map { it.copy(id = 0, transactionId = savedId) })
            }
            savedId
        }

        if (learnKeywordFromNote && transaction.categoryId != null && transaction.type != TransactionType.TRANSFER) {
            val candidate = transaction.merchantName?.takeIf { it.isNotBlank() }
                ?: transaction.note?.takeIf { it.isNotBlank() }
            if (candidate != null) {
                learnKeyword(candidate, transaction.categoryId, transaction.type)
            }
        }
        return txId
    }

    suspend fun deleteTransaction(transactionId: Long) {
        transactionDao.deleteById(transactionId)
    }

    // ---- Budgets ----
    fun observeBudgetProgress(
        yearMonth: YearMonth,
        baseCurrency: String = "VND",
        ratesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd
    ): Flow<List<BudgetProgress>> {
        val ymKey = FormatUtils.yearMonthKey(yearMonth)
        val (startMillis, endMillis) = FormatUtils.monthRangeMillis(yearMonth)
        return combine(
            budgetDao.observeForMonth(ymKey),
            categoryDao.observeAll(),
            transactionDao.observeInRange(startMillis, endMillis)
        ) { budgets, categories, transactions ->
            val categoryMap = categories.associateBy { it.id }
            val spentByCategory = HashMap<Long, Long>()
            for (tx in transactions) {
                if (tx.type == TransactionType.EXPENSE && tx.categoryId != null) {
                    val converted = CurrencyConverter.convert(tx.amount, tx.currencyCode, baseCurrency, ratesToVnd)
                    spentByCategory[tx.categoryId] = (spentByCategory[tx.categoryId] ?: 0L) + converted
                }
            }
            budgets.mapNotNull { budget ->
                val cat = categoryMap[budget.categoryId] ?: return@mapNotNull null
                BudgetProgress(
                    budget = budget,
                    category = cat,
                    spentAmount = spentByCategory[budget.categoryId] ?: 0L
                )
            }.sortedByDescending { it.ratio }
        }
    }

    suspend fun upsertBudget(categoryId: Long, yearMonth: String, limitAmount: Long) {
        val existing = budgetDao.find(categoryId, yearMonth)
        if (existing != null) {
            budgetDao.upsert(existing.copy(limitAmount = limitAmount, updatedAt = System.currentTimeMillis()))
        } else {
            budgetDao.upsert(BudgetEntity(categoryId = categoryId, yearMonth = yearMonth, limitAmount = limitAmount))
        }
    }

    suspend fun deleteBudget(budgetId: Long) = budgetDao.deleteById(budgetId)

    // ---- Keyword learning ----
    fun observeKeywordRules(): Flow<List<KeywordRuleEntity>> = keywordRuleDao.observeAll()

    suspend fun getKeywordRulesOnce(): List<KeywordRuleEntity> = keywordRuleDao.getAllOnce()

    suspend fun learnKeyword(phrase: String, categoryId: Long, type: TransactionType) {
        val normalized = FormatUtils.normalizeVietnamese(phrase)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.length < 2) return

        // Learn up to first 3 meaningful words as a concise phrase key
        val words = normalized.split(" ").filter { it.length >= 2 }.take(3)
        if (words.isEmpty()) return
        val key = words.joinToString(" ")
        if (key.length > 32) return

        val existing = keywordRuleDao.find(key, type)
        if (existing != null) {
            keywordRuleDao.upsert(
                existing.copy(
                    categoryId = categoryId,
                    usageCount = existing.usageCount + 1
                )
            )
        } else {
            keywordRuleDao.upsert(
                KeywordRuleEntity(
                    keyword = key,
                    categoryId = categoryId,
                    type = type,
                    usageCount = 1
                )
            )
        }
    }

    // ---- Pending Bank Notifications & Debug Logs ----
    fun observePendingNotifications(): Flow<List<PendingNotificationEntity>> =
        pendingNotificationDao.observeByStatus(PendingStatus.PENDING)

    fun observePendingNotificationCount(): Flow<Int> =
        pendingNotificationDao.observePendingCount()

    fun observeNotificationDebugLogs(): Flow<List<NotificationDebugLogEntity>> =
        debugLogDao.observeRecent()

    suspend fun recordDebugLog(
        packageName: String,
        title: String,
        rawText: String,
        outcome: String
    ) {
        debugLogDao.insert(
            NotificationDebugLogEntity(
                packageName = packageName,
                title = title,
                rawText = rawText,
                outcome = outcome
            )
        )
        debugLogDao.trimOld()
    }

    suspend fun clearDebugLogs() = debugLogDao.clearAll()

    suspend fun enqueuePendingNotificationIfUnique(
        entity: PendingNotificationEntity,
        dedupWindowMillis: Long = 15_000L
    ): Boolean {
        val since = entity.receivedAtMillis - dedupWindowMillis
        val existing = pendingNotificationDao.findRecentDuplicate(entity.dedupHash, since)
        if (existing != null) return false
        pendingNotificationDao.insert(entity)
        return true
    }

    suspend fun approvePendingNotification(
        pending: PendingNotificationEntity,
        type: TransactionType,
        amount: Long,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        merchantName: String?,
        note: String?
    ): Long {
        val txId = saveTransaction(
            TransactionEntity(
                type = type,
                amount = amount,
                currencyCode = pending.currencyCode,
                accountId = accountId,
                toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                merchantName = merchantName?.takeIf { it.isNotBlank() },
                note = note?.takeIf { it.isNotBlank() },
                transactionTimeMillis = pending.receivedAtMillis,
                source = TransactionSource.NOTIFICATION,
                rawNotificationText = pending.rawText
            ),
            learnKeywordFromNote = true
        )
        pendingNotificationDao.updateStatus(pending.id, PendingStatus.APPROVED)
        return txId
    }

    suspend fun dismissPendingNotification(id: Long) {
        pendingNotificationDao.updateStatus(id, PendingStatus.DISMISSED)
    }

    // ---- Snapshot helpers for JSON Backup/Restore ----
    suspend fun getAllTransactionsOnce(): List<TransactionEntity> = transactionDao.getAllOnce()
    suspend fun getAllTransactionItemsOnce(): List<TransactionItemEntity> = transactionItemDao.getAllOnce()
    suspend fun getAllBudgetsOnce(): List<BudgetEntity> = budgetDao.getAllOnce()

    suspend fun restoreSnapshot(
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        items: List<TransactionItemEntity>,
        budgets: List<BudgetEntity>,
        keywordRules: List<KeywordRuleEntity>
    ) {
        db.withTransaction {
            transactionItemDao.deleteAll()
            transactionDao.deleteAll()
            budgetDao.deleteAll()
            keywordRuleDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()

            if (accounts.isNotEmpty()) accountDao.insertAll(accounts)
            if (categories.isNotEmpty()) categoryDao.insertAll(categories)
            if (transactions.isNotEmpty()) transactionDao.insertAll(transactions)
            if (items.isNotEmpty()) transactionItemDao.insertAll(items)
            if (budgets.isNotEmpty()) budgetDao.insertAll(budgets)
            if (keywordRules.isNotEmpty()) keywordRuleDao.insertAll(keywordRules)
        }
    }
}
