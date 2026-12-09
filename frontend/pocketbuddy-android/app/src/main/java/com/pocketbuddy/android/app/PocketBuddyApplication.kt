package com.pocketbuddy.android.app

import android.app.Application
import android.content.Context
import com.pocketbuddy.android.repository.PocketBuddyRepository
import com.pocketbuddy.android.repository.UserPreferencesStore
import com.pocketbuddy.android.repository.local.PocketBuddyDatabase
import com.pocketbuddy.android.services.BackupService
import com.pocketbuddy.android.services.BankNotificationProcessor
import com.pocketbuddy.android.services.CloudSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val database: PocketBuddyDatabase = PocketBuddyDatabase.getInstance(context)
    val repository: PocketBuddyRepository = PocketBuddyRepository(database)
    val preferencesStore: UserPreferencesStore = UserPreferencesStore(context)
    val notificationProcessor: BankNotificationProcessor = BankNotificationProcessor(repository)
    val backupService: BackupService = BackupService(repository)
    val cloudSyncService: CloudSyncService = CloudSyncService(repository)
}

class PocketBuddyApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureSeeded()
        }
    }
}
