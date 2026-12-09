package com.pocketbuddy.android.repository.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import java.util.UUID

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        TransactionItemEntity::class,
        BudgetEntity::class,
        PendingNotificationEntity::class,
        NotificationDebugLogEntity::class,
        KeywordRuleEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PocketBuddyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun transactionItemDao(): TransactionItemDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingNotificationDao(): PendingNotificationDao
    abstract fun notificationDebugLogDao(): NotificationDebugLogDao
    abstract fun keywordRuleDao(): KeywordRuleDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'VND'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'VND'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN toAmount INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE pending_notifications ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'VND'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()

                db.execSQL("ALTER TABLE accounts ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE accounts ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT $now")
                db.execSQL("ALTER TABLE accounts ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_accounts_syncId ON accounts(syncId)")

                db.execSQL("ALTER TABLE categories ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE categories ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT $now")
                db.execSQL("ALTER TABLE categories ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_syncId ON categories(syncId)")

                db.execSQL("ALTER TABLE transactions ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT $now")
                db.execSQL("ALTER TABLE transactions ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_syncId ON transactions(syncId)")

                db.execSQL("ALTER TABLE transaction_items ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transaction_items ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT $now")
                db.execSQL("ALTER TABLE transaction_items ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_items_syncId ON transaction_items(syncId)")

                db.execSQL("ALTER TABLE budgets ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE budgets ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_budgets_syncId ON budgets(syncId)")

                db.execSQL("ALTER TABLE keyword_rules ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE keyword_rules ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT $now")
                db.execSQL("ALTER TABLE keyword_rules ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_keyword_rules_syncId ON keyword_rules(syncId)")

                // Backfill valid RFC-4122 UUIDs for all pre-existing rows so PostgreSQL Guid parsing always succeeds
                val tables = listOf(
                    "accounts",
                    "categories",
                    "transactions",
                    "transaction_items",
                    "budgets",
                    "keyword_rules"
                )
                for (table in tables) {
                    val ids = mutableListOf<Long>()
                    db.query("SELECT id FROM $table WHERE syncId = ''").use { cursor ->
                        while (cursor.moveToNext()) {
                            ids.add(cursor.getLong(0))
                        }
                    }
                    for (rowId in ids) {
                        db.execSQL(
                            "UPDATE $table SET syncId = ? WHERE id = ?",
                            arrayOf<Any>(UUID.randomUUID().toString(), rowId)
                        )
                    }
                }
            }
        }

        @Volatile
        private var instance: PocketBuddyDatabase? = null

        fun getInstance(context: Context): PocketBuddyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PocketBuddyDatabase::class.java,
                    "pocketbuddy.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
