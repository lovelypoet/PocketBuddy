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
import com.pocketbuddy.android.services.CloudSyncChanges
import com.pocketbuddy.android.services.CloudSyncLocalStore
import com.pocketbuddy.android.services.LocalSyncSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class PocketBuddyRepository(
    private val db: PocketBuddyDatabase
) : CloudSyncLocalStore {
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
        val now = System.currentTimeMillis()
        val normalized = account.copy(
            syncId = normalizeSyncId(account.syncId),
            updatedAtMillis = now,
            isDeleted = false
        )
        return if (normalized.id == 0L) {
            accountDao.insert(normalized)
        } else {
            val existing = accountDao.getById(normalized.id)
            accountDao.update(
                normalized.copy(
                    syncId = existing?.syncId?.takeIf { isValidUuid(it) } ?: normalized.syncId
                )
            )
            normalized.id
        }
    }

    suspend fun applyOnboardingWallets(wallets: List<AccountEntity>) {
        if (wallets.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existingTxCount = transactionDao.getAllOnce().size
            val existingAccounts = accountDao.getAllOnce().filter { !it.isArchived }
            val hasExistingIds = wallets.any { it.id > 0L }

            if (existingTxCount == 0 && !hasExistingIds) {
                existingAccounts.forEach { accountDao.softDeleteById(it.id, now) }
                accountDao.insertAll(
                    wallets.map {
                        it.copy(
                            syncId = normalizeSyncId(it.syncId),
                            updatedAtMillis = now,
                            isDeleted = false
                        )
                    }
                )
            } else {
                // On fresh setup (0 transactions), sync any currency/name edits on the seeded wallet
                if (existingTxCount == 0) {
                    val existingById = existingAccounts.associateBy { it.id }
                    wallets.filter { it.id > 0L }.forEach { w ->
                        val current = existingById[w.id]
                        if (current != null && (current.currencyCode != w.currencyCode || current.name != w.name || current.initialBalance != w.initialBalance)) {
                            accountDao.update(
                                current.copy(
                                    name = w.name,
                                    currencyCode = w.currencyCode,
                                    initialBalance = w.initialBalance,
                                    updatedAtMillis = now
                                )
                            )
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
                }.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = now,
                        isDeleted = false
                    )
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

    suspend fun archiveAccount(accountId: Long) = accountDao.archive(accountId, System.currentTimeMillis())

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

            val now = System.currentTimeMillis()
            when (strategy) {
                ReconcileStrategy.INITIAL_BALANCE_ONLY -> {
                    accountDao.update(
                        account.copy(
                            initialBalance = account.initialBalance + preview.delta,
                            updatedAtMillis = now
                        )
                    )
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
                            transactionTimeMillis = now,
                            source = TransactionSource.MANUAL,
                            createdAt = now,
                            updatedAtMillis = now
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
        val now = System.currentTimeMillis()
        val normalized = category.copy(
            syncId = normalizeSyncId(category.syncId),
            updatedAtMillis = now,
            isDeleted = false
        )
        return if (normalized.id == 0L) {
            categoryDao.insert(normalized)
        } else {
            val existing = categoryDao.getById(normalized.id)
            categoryDao.update(
                normalized.copy(
                    syncId = existing?.syncId?.takeIf { isValidUuid(it) } ?: normalized.syncId
                )
            )
            normalized.id
        }
    }

    suspend fun deleteCategory(category: CategoryEntity) {
        categoryDao.softDeleteById(category.id, System.currentTimeMillis())
    }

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
        val now = System.currentTimeMillis()
        val txId = db.withTransaction {
            val existing = if (transaction.id != 0L) transactionDao.getById(transaction.id) else null
            val normalizedTx = transaction.copy(
                syncId = existing?.syncId?.takeIf { isValidUuid(it) } ?: normalizeSyncId(transaction.syncId),
                updatedAtMillis = now,
                isDeleted = false
            )
            val savedId = if (normalizedTx.id == 0L) {
                transactionDao.insert(normalizedTx)
            } else {
                transactionDao.update(normalizedTx)
                normalizedTx.id
            }
            transactionItemDao.deleteByTransactionId(savedId)
            if (items.isNotEmpty()) {
                transactionItemDao.insertAll(
                    items.map {
                        it.copy(
                            id = 0,
                            transactionId = savedId,
                            syncId = normalizeSyncId(it.syncId),
                            updatedAtMillis = now,
                            isDeleted = false
                        )
                    }
                )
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
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionItemDao.softDeleteByTransactionId(transactionId, now)
            transactionDao.softDeleteById(transactionId, now)
        }
    }

    suspend fun saveTransactionsBatch(
        transactions: List<TransactionEntity>,
        learnKeywords: Boolean = true
    ): Int {
        if (transactions.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val prepared = transactions.map { tx ->
            tx.copy(
                id = 0L,
                syncId = UUID.randomUUID().toString(),
                createdAt = now,
                updatedAtMillis = now,
                isDeleted = false
            )
        }
        db.withTransaction {
            transactionDao.insertAll(prepared)
        }
        if (learnKeywords) {
            for (tx in prepared) {
                if (tx.categoryId != null && tx.type != TransactionType.TRANSFER) {
                    val candidate = tx.merchantName?.takeIf { it.isNotBlank() }
                        ?: tx.note?.takeIf { it.isNotBlank() }
                    if (candidate != null) {
                        learnKeyword(candidate, tx.categoryId, tx.type)
                    }
                }
            }
        }
        return prepared.size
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
        val now = System.currentTimeMillis()
        val existing = budgetDao.findIncludingDeleted(categoryId, yearMonth)
        if (existing != null) {
            budgetDao.upsert(
                existing.copy(
                    limitAmount = limitAmount,
                    updatedAt = now,
                    syncId = normalizeSyncId(existing.syncId),
                    isDeleted = false
                )
            )
        } else {
            budgetDao.upsert(
                BudgetEntity(
                    categoryId = categoryId,
                    yearMonth = yearMonth,
                    limitAmount = limitAmount,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun deleteBudget(budgetId: Long) = budgetDao.softDeleteById(budgetId, System.currentTimeMillis())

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

        val now = System.currentTimeMillis()
        val existing = keywordRuleDao.findIncludingDeleted(key, type)
        if (existing != null) {
            keywordRuleDao.upsert(
                existing.copy(
                    categoryId = categoryId,
                    usageCount = if (existing.isDeleted) 1 else existing.usageCount + 1,
                    syncId = normalizeSyncId(existing.syncId),
                    updatedAtMillis = now,
                    isDeleted = false
                )
            )
        } else {
            keywordRuleDao.upsert(
                KeywordRuleEntity(
                    keyword = key,
                    categoryId = categoryId,
                    type = type,
                    usageCount = 1,
                    updatedAtMillis = now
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
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionItemDao.deleteAll()
            transactionDao.deleteAll()
            budgetDao.deleteAll()
            keywordRuleDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()

            if (accounts.isNotEmpty()) {
                accountDao.insertAll(accounts.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = if (it.updatedAtMillis > 0L) it.updatedAtMillis else now
                    )
                })
            }
            if (categories.isNotEmpty()) {
                categoryDao.insertAll(categories.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = if (it.updatedAtMillis > 0L) it.updatedAtMillis else now
                    )
                })
            }
            if (transactions.isNotEmpty()) {
                transactionDao.insertAll(transactions.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = if (it.updatedAtMillis > 0L) it.updatedAtMillis else now
                    )
                })
            }
            if (items.isNotEmpty()) {
                transactionItemDao.insertAll(items.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = if (it.updatedAtMillis > 0L) it.updatedAtMillis else now
                    )
                })
            }
            if (budgets.isNotEmpty()) {
                budgetDao.insertAll(budgets.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAt = if (it.updatedAt > 0L) it.updatedAt else now
                    )
                })
            }
            if (keywordRules.isNotEmpty()) {
                keywordRuleDao.insertAll(keywordRules.map {
                    it.copy(
                        syncId = normalizeSyncId(it.syncId),
                        updatedAtMillis = if (it.updatedAtMillis > 0L) it.updatedAtMillis else now
                    )
                })
            }
        }
    }

    // ---- Two-Way Cloud Sync Helpers ----

    /**
     * Resets local financial tables back to a clean default seed when switching from one
     * signed-in cloud user to a different user on the same device so records never leak across accounts.
     */
    suspend fun resetLocalFinancialDataToCleanSeed() {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionItemDao.deleteAll()
            transactionDao.deleteAll()
            budgetDao.deleteAll()
            keywordRuleDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()

            accountDao.insertAll(
                SeedData.defaultAccounts.map {
                    it.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = now, isDeleted = false)
                }
            )
            categoryDao.insertAll(
                SeedData.defaultCategories.map {
                    it.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = now, isDeleted = false)
                }
            )
        }
    }

    override suspend fun isFreshEmptyLocalState(): Boolean {
        val activeTxs = transactionDao.getAllOnce()
        if (activeTxs.isNotEmpty()) return false
        val activeBudgets = budgetDao.getAllOnce()
        if (activeBudgets.isNotEmpty()) return false
        val customCategories = categoryDao.getAllOnce().any { !it.isDefault }
        if (customCategories) return false
        val activeAccounts = accountDao.getAllOnce()
        if (activeAccounts.isEmpty()) return true
        return activeAccounts.size == 1 &&
            activeAccounts[0].initialBalance == 0L &&
            !activeAccounts[0].isArchived &&
            (activeAccounts[0].name.equals("Tiền mặt", ignoreCase = true) ||
                activeAccounts[0].name.equals("Cash", ignoreCase = true))
    }

    override suspend fun readLocalSyncSnapshot(): LocalSyncSnapshot {
        return db.withTransaction {
            val now = System.currentTimeMillis()
            val accounts = accountDao.getAllIncludingDeleted().map { acc ->
                if (isValidUuid(acc.syncId)) acc else acc.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = if (acc.updatedAtMillis > 0L) acc.updatedAtMillis else now).also { accountDao.update(it) }
            }
            val categories = categoryDao.getAllIncludingDeleted().map { cat ->
                if (isValidUuid(cat.syncId)) cat else cat.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = if (cat.updatedAtMillis > 0L) cat.updatedAtMillis else now).also { categoryDao.update(it) }
            }
            val transactions = transactionDao.getAllIncludingDeleted().map { tx ->
                if (isValidUuid(tx.syncId)) tx else tx.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = if (tx.updatedAtMillis > 0L) tx.updatedAtMillis else now).also { transactionDao.update(it) }
            }
            val items = transactionItemDao.getAllIncludingDeleted().map { li ->
                if (isValidUuid(li.syncId)) li else li.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = if (li.updatedAtMillis > 0L) li.updatedAtMillis else now)
            }
            val budgets = budgetDao.getAllIncludingDeleted().map { b ->
                if (isValidUuid(b.syncId)) b else b.copy(syncId = UUID.randomUUID().toString(), updatedAt = if (b.updatedAt > 0L) b.updatedAt else now).also { budgetDao.update(it) }
            }
            val rules = keywordRuleDao.getAllIncludingDeleted().map { k ->
                if (isValidUuid(k.syncId)) k else k.copy(syncId = UUID.randomUUID().toString(), updatedAtMillis = if (k.updatedAtMillis > 0L) k.updatedAtMillis else now).also { keywordRuleDao.update(it) }
            }
            LocalSyncSnapshot(
                accounts = accounts,
                categories = categories,
                transactions = transactions,
                transactionItems = items,
                budgets = budgets,
                keywordRules = rules
            )
        }
    }

    /**
     * Atomically applies remote server changes from POST /api/sync or GET /api/sync/pull
     * into Room in topological FK order: Categories -> Accounts -> Transactions (+Items) -> Budgets -> KeywordRules.
     */
    override suspend fun applyCloudChanges(
        changes: CloudSyncChanges,
        replaceEmptySeededWallets: Boolean,
        cleanLocalStampMillis: Long
    ): Int {
        if (changes.totalCount == 0) return 0
        return db.withTransaction {
            var applied = 0

            // 1. Categories (adopt remote UUID onto matching local default category to avoid duplicates)
            val localCategories = categoryDao.getAllIncludingDeleted().toMutableList()
            val catBySyncId = localCategories.associateBy { it.syncId }.toMutableMap()
            for (remote in changes.categories) {
                val existingByUuid = catBySyncId[remote.id]
                val matchedDefault = if (existingByUuid == null && remote.isDefault && !remote.isDeleted) {
                    localCategories.firstOrNull { local ->
                        local.isDefault &&
                            !local.isDeleted &&
                            local.type == remote.type &&
                            FormatUtils.normalizeVietnamese(local.name) == FormatUtils.normalizeVietnamese(remote.name)
                    }
                } else {
                    null
                }
                val target = existingByUuid ?: matchedDefault
                if (target != null) {
                    val updated = target.copy(
                        name = remote.name,
                        type = remote.type,
                        iconKey = remote.iconKey,
                        colorHex = remote.colorHex,
                        isDefault = remote.isDefault,
                        sortOrder = remote.sortOrder,
                        syncId = remote.id,
                        updatedAtMillis = cleanLocalStampMillis,
                        isDeleted = remote.isDeleted
                    )
                    categoryDao.update(updated)
                    catBySyncId.remove(target.syncId)
                    catBySyncId[updated.syncId] = updated
                    localCategories.replaceAll { if (it.id == updated.id) updated else it }
                } else {
                    val insertedId = categoryDao.insert(
                        CategoryEntity(
                            name = remote.name,
                            type = remote.type,
                            iconKey = remote.iconKey,
                            colorHex = remote.colorHex,
                            isDefault = remote.isDefault,
                            sortOrder = remote.sortOrder,
                            syncId = remote.id,
                            updatedAtMillis = remote.updatedAtMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                    val inserted = categoryDao.getBySyncId(remote.id)
                        ?: CategoryEntity(
                            id = insertedId,
                            name = remote.name,
                            type = remote.type,
                            iconKey = remote.iconKey,
                            colorHex = remote.colorHex,
                            isDefault = remote.isDefault,
                            sortOrder = remote.sortOrder,
                            syncId = remote.id,
                            updatedAtMillis = remote.updatedAtMillis,
                            isDeleted = remote.isDeleted
                        )
                    catBySyncId[inserted.syncId] = inserted
                    localCategories.add(inserted)
                }
                applied++
            }

            // 2. Accounts
            if (replaceEmptySeededWallets && changes.accounts.any { !it.isDeleted }) {
                val remoteIds = changes.accounts.map { it.id }.toSet()
                accountDao.getAllOnce().forEach { local ->
                    if (local.syncId !in remoteIds && local.initialBalance == 0L) {
                        accountDao.softDeleteById(local.id, System.currentTimeMillis())
                    }
                }
            }
            val accBySyncId = accountDao.getAllIncludingDeleted().associateBy { it.syncId }.toMutableMap()
            for (remote in changes.accounts) {
                val existing = accBySyncId[remote.id]
                if (existing != null) {
                    val updated = existing.copy(
                        name = remote.name,
                        type = remote.type,
                        initialBalance = remote.initialBalance,
                        currencyCode = remote.currencyCode.uppercase(),
                        iconKey = remote.iconKey,
                        colorHex = remote.colorHex,
                        linkedPackageName = remote.linkedPackageName,
                        isArchived = remote.isArchived,
                        createdAt = remote.createdAt,
                        updatedAtMillis = cleanLocalStampMillis,
                        isDeleted = remote.isDeleted
                    )
                    accountDao.update(updated)
                    accBySyncId[updated.syncId] = updated
                } else {
                    val insertedId = accountDao.insert(
                        AccountEntity(
                            name = remote.name,
                            type = remote.type,
                            initialBalance = remote.initialBalance,
                            currencyCode = remote.currencyCode.uppercase(),
                            iconKey = remote.iconKey,
                            colorHex = remote.colorHex,
                            linkedPackageName = remote.linkedPackageName,
                            isArchived = remote.isArchived,
                            createdAt = remote.createdAt,
                            syncId = remote.id,
                            updatedAtMillis = remote.updatedAtMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                    val inserted = accountDao.getBySyncId(remote.id)
                        ?: AccountEntity(
                            id = insertedId,
                            name = remote.name,
                            type = remote.type,
                            initialBalance = remote.initialBalance,
                            currencyCode = remote.currencyCode.uppercase(),
                            iconKey = remote.iconKey,
                            colorHex = remote.colorHex,
                            linkedPackageName = remote.linkedPackageName,
                            isArchived = remote.isArchived,
                            createdAt = remote.createdAt,
                            syncId = remote.id,
                            updatedAtMillis = remote.updatedAtMillis,
                            isDeleted = remote.isDeleted
                        )
                    accBySyncId[inserted.syncId] = inserted
                }
                applied++
            }

            // 3. Transactions + Items
            val txBySyncId = transactionDao.getAllIncludingDeleted().associateBy { it.syncId }.toMutableMap()
            for (remote in changes.transactions) {
                val localAccountId = accBySyncId[remote.accountId]?.id ?: continue
                val localToAccountId = remote.toAccountId?.let { accBySyncId[it]?.id }
                val localCategoryId = remote.categoryId?.let { catBySyncId[it]?.id }
                val existing = txBySyncId[remote.id]
                val savedTxId = if (existing != null) {
                    val updated = existing.copy(
                        type = remote.type,
                        amount = remote.amount,
                        currencyCode = remote.currencyCode.uppercase(),
                        accountId = localAccountId,
                        toAccountId = localToAccountId,
                        toAmount = remote.toAmount,
                        categoryId = localCategoryId,
                        merchantName = remote.merchantName,
                        note = remote.note,
                        transactionTimeMillis = remote.transactionTimeMillis,
                        source = remote.source,
                        createdAt = remote.createdAt,
                        updatedAtMillis = cleanLocalStampMillis,
                        isDeleted = remote.isDeleted
                    )
                    transactionDao.update(updated)
                    txBySyncId[updated.syncId] = updated
                    updated.id
                } else {
                    val insertedId = transactionDao.insert(
                        TransactionEntity(
                            type = remote.type,
                            amount = remote.amount,
                            currencyCode = remote.currencyCode.uppercase(),
                            accountId = localAccountId,
                            toAccountId = localToAccountId,
                            toAmount = remote.toAmount,
                            categoryId = localCategoryId,
                            merchantName = remote.merchantName,
                            note = remote.note,
                            transactionTimeMillis = remote.transactionTimeMillis,
                            source = remote.source,
                            createdAt = remote.createdAt,
                            syncId = remote.id,
                            updatedAtMillis = remote.updatedAtMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                    val inserted = transactionDao.getBySyncId(remote.id)
                    if (inserted != null) {
                        txBySyncId[inserted.syncId] = inserted
                        inserted.id
                    } else {
                        insertedId
                    }
                }

                // Reconcile line items for this transaction
                transactionItemDao.deleteByTransactionId(savedTxId)
                if (!remote.isDeleted && remote.items.isNotEmpty()) {
                    transactionItemDao.insertAll(
                        remote.items.filter { !it.isDeleted }.map { li ->
                            TransactionItemEntity(
                                transactionId = savedTxId,
                                itemName = li.itemName,
                                quantity = li.quantity,
                                unitPrice = li.unitPrice,
                                lineTotal = li.lineTotal,
                                syncId = li.id,
                                updatedAtMillis = cleanLocalStampMillis,
                                isDeleted = false
                            )
                        }
                    )
                }
                applied++
            }

            // 4. Budgets (respecting SQLite unique index on (categoryId, yearMonth))
            for (remote in changes.budgets) {
                val localCatId = catBySyncId[remote.categoryId]?.id ?: continue
                val existingByUuid = budgetDao.getBySyncId(remote.id)
                val existingByKey = budgetDao.findIncludingDeleted(localCatId, remote.yearMonth)

                if (existingByUuid != null) {
                    if (existingByKey != null && existingByKey.id != existingByUuid.id) {
                        budgetDao.deleteById(existingByKey.id)
                    }
                    budgetDao.update(
                        existingByUuid.copy(
                            categoryId = localCatId,
                            yearMonth = remote.yearMonth,
                            limitAmount = remote.limitAmount,
                            updatedAt = cleanLocalStampMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                } else if (existingByKey != null) {
                    if (!remote.isDeleted || existingByKey.isDeleted) {
                        budgetDao.update(
                            existingByKey.copy(
                                limitAmount = remote.limitAmount,
                                updatedAt = cleanLocalStampMillis,
                                syncId = remote.id,
                                isDeleted = remote.isDeleted
                            )
                        )
                    }
                } else {
                    budgetDao.upsert(
                        BudgetEntity(
                            categoryId = localCatId,
                            yearMonth = remote.yearMonth,
                            limitAmount = remote.limitAmount,
                            updatedAt = cleanLocalStampMillis,
                            syncId = remote.id,
                            isDeleted = remote.isDeleted
                        )
                    )
                }
                applied++
            }

            // 5. KeywordRules (respecting SQLite unique index on (keyword, type))
            for (remote in changes.keywordRules) {
                val localCatId = catBySyncId[remote.categoryId]?.id ?: continue
                val normalizedKey = remote.keyword.trim().lowercase()
                val existingByUuid = keywordRuleDao.getBySyncId(remote.id)
                val existingByKey = keywordRuleDao.findIncludingDeleted(normalizedKey, remote.type)

                if (existingByUuid != null) {
                    if (existingByKey != null && existingByKey.id != existingByUuid.id) {
                        keywordRuleDao.deleteById(existingByKey.id)
                    }
                    keywordRuleDao.update(
                        existingByUuid.copy(
                            keyword = normalizedKey,
                            categoryId = localCatId,
                            type = remote.type,
                            usageCount = remote.usageCount,
                            updatedAtMillis = cleanLocalStampMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                } else if (existingByKey != null) {
                    if (!remote.isDeleted || existingByKey.isDeleted) {
                        keywordRuleDao.update(
                            existingByKey.copy(
                                categoryId = localCatId,
                                usageCount = remote.usageCount,
                                syncId = remote.id,
                                updatedAtMillis = cleanLocalStampMillis,
                                isDeleted = remote.isDeleted
                            )
                        )
                    }
                } else {
                    keywordRuleDao.upsert(
                        KeywordRuleEntity(
                            keyword = normalizedKey,
                            categoryId = localCatId,
                            type = remote.type,
                            usageCount = remote.usageCount,
                            syncId = remote.id,
                            updatedAtMillis = cleanLocalStampMillis,
                            isDeleted = remote.isDeleted
                        )
                    )
                }
                applied++
            }

            applied
        }
    }

    private fun isValidUuid(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return runCatching { UUID.fromString(value) }.isSuccess
    }

    private fun normalizeSyncId(value: String?): String =
        if (isValidUuid(value)) value!! else UUID.randomUUID().toString()
}
