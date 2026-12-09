package com.pocketbuddy.android.repository.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.PendingStatus
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isArchived = 0 AND isDeleted = 0 ORDER BY id ASC")
    fun observeActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isDeleted = 0 ORDER BY id ASC")
    suspend fun getAllOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE linkedPackageName = :packageName AND isArchived = 0 AND isDeleted = 0 LIMIT 1")
    suspend fun findByLinkedPackage(packageName: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts WHERE isDeleted = 0")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Query("UPDATE accounts SET isArchived = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun archive(id: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("UPDATE accounts SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type AND isDeleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeByType(type: TransactionType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY type ASC, sortOrder ASC, name ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    suspend fun getAllIncludingDeleted(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories WHERE isDeleted = 0")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY transactionTimeMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 AND transactionTimeMillis >= :startMillis AND transactionTimeMillis < :endMillis ORDER BY transactionTimeMillis DESC, id DESC")
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY transactionTimeMillis DESC, id DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY transactionTimeMillis DESC, id DESC")
    suspend fun getAllIncludingDeleted(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface TransactionItemDao {
    @Query("SELECT * FROM transaction_items WHERE isDeleted = 0 ORDER BY id ASC")
    fun observeAll(): Flow<List<TransactionItemEntity>>

    @Query("SELECT * FROM transaction_items WHERE transactionId = :transactionId AND isDeleted = 0 ORDER BY id ASC")
    suspend fun getByTransactionId(transactionId: Long): List<TransactionItemEntity>

    @Query("SELECT * FROM transaction_items WHERE isDeleted = 0 ORDER BY id ASC")
    suspend fun getAllOnce(): List<TransactionItemEntity>

    @Query("SELECT * FROM transaction_items ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<TransactionItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TransactionItemEntity>)

    @Query("UPDATE transaction_items SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE transactionId = :transactionId")
    suspend fun softDeleteByTransactionId(transactionId: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("DELETE FROM transaction_items WHERE transactionId = :transactionId")
    suspend fun deleteByTransactionId(transactionId: Long)

    @Query("DELETE FROM transaction_items")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth AND isDeleted = 0 ORDER BY id ASC")
    fun observeForMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE isDeleted = 0 ORDER BY yearMonth DESC, id ASC")
    suspend fun getAllOnce(): List<BudgetEntity>

    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, id ASC")
    suspend fun getAllIncludingDeleted(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth LIMIT 1")
    suspend fun findIncludingDeleted(categoryId: Long, yearMonth: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth AND isDeleted = 0 LIMIT 1")
    suspend fun find(categoryId: Long, yearMonth: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("UPDATE budgets SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface PendingNotificationDao {
    @Query("SELECT * FROM pending_notifications WHERE status = :status ORDER BY receivedAtMillis DESC")
    fun observeByStatus(status: PendingStatus): Flow<List<PendingNotificationEntity>>

    @Query("SELECT COUNT(*) FROM pending_notifications WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_notifications WHERE dedupHash = :dedupHash AND receivedAtMillis >= :sinceMillis LIMIT 1")
    suspend fun findRecentDuplicate(dedupHash: String, sinceMillis: Long): PendingNotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PendingNotificationEntity): Long

    @Query("UPDATE pending_notifications SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: PendingStatus)

    @Query("DELETE FROM pending_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_notifications WHERE status != 'PENDING'")
    suspend fun clearProcessed()
}

@Dao
interface NotificationDebugLogDao {
    @Query("SELECT * FROM notification_debug_logs ORDER BY receivedAtMillis DESC LIMIT 60")
    fun observeRecent(): Flow<List<NotificationDebugLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: NotificationDebugLogEntity): Long

    @Query("DELETE FROM notification_debug_logs WHERE id NOT IN (SELECT id FROM notification_debug_logs ORDER BY receivedAtMillis DESC LIMIT 60)")
    suspend fun trimOld()

    @Query("DELETE FROM notification_debug_logs")
    suspend fun clearAll()
}

@Dao
interface KeywordRuleDao {
    @Query("SELECT * FROM keyword_rules WHERE isDeleted = 0 ORDER BY usageCount DESC")
    fun observeAll(): Flow<List<KeywordRuleEntity>>

    @Query("SELECT * FROM keyword_rules WHERE isDeleted = 0 ORDER BY usageCount DESC")
    suspend fun getAllOnce(): List<KeywordRuleEntity>

    @Query("SELECT * FROM keyword_rules ORDER BY usageCount DESC")
    suspend fun getAllIncludingDeleted(): List<KeywordRuleEntity>

    @Query("SELECT * FROM keyword_rules WHERE keyword = :keyword AND type = :type LIMIT 1")
    suspend fun findIncludingDeleted(keyword: String, type: TransactionType): KeywordRuleEntity?

    @Query("SELECT * FROM keyword_rules WHERE keyword = :keyword AND type = :type AND isDeleted = 0 LIMIT 1")
    suspend fun find(keyword: String, type: TransactionType): KeywordRuleEntity?

    @Query("SELECT * FROM keyword_rules WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): KeywordRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: KeywordRuleEntity): Long

    @Update
    suspend fun update(rule: KeywordRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<KeywordRuleEntity>)

    @Query("UPDATE keyword_rules SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("DELETE FROM keyword_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM keyword_rules")
    suspend fun deleteAll()
}
