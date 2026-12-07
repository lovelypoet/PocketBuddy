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
    version = 2,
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

        @Volatile
        private var instance: PocketBuddyDatabase? = null

        fun getInstance(context: Context): PocketBuddyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PocketBuddyDatabase::class.java,
                    "pocketbuddy.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
