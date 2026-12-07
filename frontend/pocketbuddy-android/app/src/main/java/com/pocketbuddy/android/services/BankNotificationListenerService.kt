package com.pocketbuddy.android.services

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pocketbuddy.android.app.PocketBuddyApplication
import com.pocketbuddy.android.domain.parser.SupportedVietnameseBanks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BankNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return

        // Fast-path filter: only inspect supported Vietnamese banks and e-wallets
        if (packageName !in SupportedVietnameseBanks.allPackageNames) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val body = (bigText?.takeIf { it.isNotBlank() } ?: shortText).orEmpty()
        if (title.isBlank() && body.isBlank()) return

        val app = application as? PocketBuddyApplication ?: return
        serviceScope.launch {
            val enabled = app.container.preferencesStore.bankListenerEnabled.first()
            if (!enabled) return@launch
            val debugEnabled = app.container.preferencesStore.debugLogEnabled.first()
            app.container.notificationProcessor.process(
                packageName = packageName,
                title = title,
                body = body,
                receivedAtMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                recordDebugLog = debugEnabled,
                allowUnknownPackage = false
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        fun isPermissionGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, BankNotificationListenerService::class.java)
            return enabledListeners.contains(component.flattenToString()) ||
                enabledListeners.contains(component.flattenToShortString())
        }
    }
}
