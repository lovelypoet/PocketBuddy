package com.pocketbuddy.android.services

import com.google.gson.GsonBuilder
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.repository.PocketBuddyRepository

data class BackupPayload(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val transactionItems: List<TransactionItemEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val keywordRules: List<KeywordRuleEntity> = emptyList()
)

data class BackupPreview(
    val exportedAtMillis: Long,
    val accountCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val budgetCount: Int
)

class BackupService(
    private val repository: PocketBuddyRepository
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun inspectJson(json: String): Result<BackupPreview> = runCatching {
        val payload = gson.fromJson(json, BackupPayload::class.java)
            ?: error("Dữ liệu sao lưu không hợp lệ")
        if (payload.accounts.isEmpty() && payload.categories.isEmpty() && payload.transactions.isEmpty()) {
            error("File sao lưu trống hoặc sai định dạng PocketBuddy")
        }
        BackupPreview(
            exportedAtMillis = payload.exportedAtMillis,
            accountCount = payload.accounts.size,
            categoryCount = payload.categories.size,
            transactionCount = payload.transactions.size,
            budgetCount = payload.budgets.size
        )
    }

    suspend fun exportJson(): String {
        val payload = BackupPayload(
            accounts = repository.getAllAccountsOnce(),
            categories = repository.getAllCategoriesOnce(),
            transactions = repository.getAllTransactionsOnce(),
            transactionItems = repository.getAllTransactionItemsOnce(),
            budgets = repository.getAllBudgetsOnce(),
            keywordRules = repository.getKeywordRulesOnce()
        )
        return gson.toJson(payload)
    }

    suspend fun importJson(json: String): Result<Int> = runCatching {
        val payload = gson.fromJson(json, BackupPayload::class.java)
            ?: error("Dữ liệu sao lưu không hợp lệ")
        repository.restoreSnapshot(
            accounts = payload.accounts,
            categories = payload.categories,
            transactions = payload.transactions,
            items = payload.transactionItems,
            budgets = payload.budgets,
            keywordRules = payload.keywordRules
        )
        payload.transactions.size
    }
}
