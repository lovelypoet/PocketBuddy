package com.pocketbuddy.android.domain.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val initialBalance: Long = 0L,
    val currencyCode: String = "VND",
    val iconKey: String = "wallet",
    val colorHex: Long = 0xFF263D35,
    val linkedPackageName: String? = null,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val iconKey: String = "category",
    val colorHex: Long = 0xFF263D35,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["transactionTimeMillis"]),
        Index(value = ["accountId"]),
        Index(value = ["toAccountId"]),
        Index(value = ["categoryId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val amount: Long,
    val currencyCode: String = "VND",
    val accountId: Long,
    val toAccountId: Long? = null,
    val toAmount: Long? = null,
    val categoryId: Long? = null,
    val merchantName: String? = null,
    val note: String? = null,
    val transactionTimeMillis: Long = System.currentTimeMillis(),
    val source: TransactionSource = TransactionSource.MANUAL,
    val rawNotificationText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transaction_items",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["transactionId"])]
)
data class TransactionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val itemName: String,
    val quantity: Double = 1.0,
    val unitPrice: Long,
    val lineTotal: Long
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["categoryId", "yearMonth"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val yearMonth: String,
    val limitAmount: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pending_notifications",
    indices = [
        Index(value = ["dedupHash"]),
        Index(value = ["status"]),
        Index(value = ["receivedAtMillis"])
    ]
)
data class PendingNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val bankName: String,
    val title: String,
    val rawText: String,
    val dedupHash: String,
    val parsedType: TransactionType,
    val parsedAmount: Long,
    val currencyCode: String = "VND",
    val parsedMerchant: String? = null,
    val suggestedCategoryId: Long? = null,
    val suggestedAccountId: Long? = null,
    val receivedAtMillis: Long = System.currentTimeMillis(),
    val status: PendingStatus = PendingStatus.PENDING
)

@Entity(
    tableName = "notification_debug_logs",
    indices = [Index(value = ["receivedAtMillis"])]
)
data class NotificationDebugLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String,
    val rawText: String,
    val outcome: String,
    val receivedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "keyword_rules",
    indices = [Index(value = ["keyword", "type"], unique = true)]
)
data class KeywordRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val categoryId: Long,
    val type: TransactionType,
    val usageCount: Int = 1
)
