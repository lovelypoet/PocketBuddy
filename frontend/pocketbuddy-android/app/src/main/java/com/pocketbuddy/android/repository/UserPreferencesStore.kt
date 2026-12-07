package com.pocketbuddy.android.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pocketbuddy.android.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocketbuddy_prefs")

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BANK_LISTENER_ENABLED = booleanPreferencesKey("bank_listener_enabled")
        val DEBUG_LOG_ENABLED = booleanPreferencesKey("debug_log_enabled")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    val bankListenerEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BANK_LISTENER_ENABLED] ?: true
    }

    val debugLogEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEBUG_LOG_ENABLED] ?: true
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setBankListenerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BANK_LISTENER_ENABLED] = enabled }
    }

    suspend fun setDebugLogEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEBUG_LOG_ENABLED] = enabled }
    }
}
