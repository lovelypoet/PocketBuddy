package com.pocketbuddy.android.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.ThemeMode
import com.pocketbuddy.android.services.AuthSession
import com.pocketbuddy.android.services.AuthUserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocketbuddy_prefs")

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BANK_LISTENER_ENABLED = booleanPreferencesKey("bank_listener_enabled")
        val DEBUG_LOG_ENABLED = booleanPreferencesKey("debug_log_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val USER_NAME = stringPreferencesKey("user_name")
        val FINANCIAL_GOALS = stringSetPreferencesKey("financial_goals")
        val CYCLE_START_DAY = intPreferencesKey("cycle_start_day")
        val BASE_CURRENCY = stringPreferencesKey("base_currency")
        val RATE_EUR_TO_VND = doublePreferencesKey("rate_eur_to_vnd")
        val RATE_USD_TO_VND = doublePreferencesKey("rate_usd_to_vnd")
        val RATE_GBP_TO_VND = doublePreferencesKey("rate_gbp_to_vnd")
        val RATE_JPY_TO_VND = doublePreferencesKey("rate_jpy_to_vnd")
        val RATES_UPDATED_AT_MILLIS = longPreferencesKey("rates_updated_at_millis")
        val AUTH_ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        val AUTH_REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        val AUTH_ACCESS_EXPIRES_AT = longPreferencesKey("auth_access_expires_at")
        val AUTH_REFRESH_EXPIRES_AT = longPreferencesKey("auth_refresh_expires_at")
        val AUTH_USER_ID = stringPreferencesKey("auth_user_id")
        val AUTH_USER_EMAIL = stringPreferencesKey("auth_user_email")
        val AUTH_USER_DISPLAY_NAME = stringPreferencesKey("auth_user_display_name")
        val LAST_CLOUD_SYNC_ISO = stringPreferencesKey("last_cloud_sync_iso")
        val LAST_CLOUD_SYNC_AT_MILLIS = longPreferencesKey("last_cloud_sync_at_millis")
        val LAST_CLOUD_SYNC_LOCAL_MILLIS = longPreferencesKey("last_cloud_sync_local_millis")
        val LAST_CLOUD_SYNC_USER_ID = stringPreferencesKey("last_cloud_sync_user_id")
        val LOCAL_DATA_OWNER_USER_ID = stringPreferencesKey("local_data_owner_user_id")
    }

    val appLanguage: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    val bankListenerEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BANK_LISTENER_ENABLED] ?: false
    }

    val debugLogEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEBUG_LOG_ENABLED] ?: true
    }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val userName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.USER_NAME].orEmpty()
    }

    val financialGoals: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.FINANCIAL_GOALS] ?: emptySet()
    }

    val cycleStartDay: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.CYCLE_START_DAY] ?: 1).coerceIn(1, 28)
    }

    val baseCurrency: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.BASE_CURRENCY] ?: "VND"
    }

    val exchangeRatesToVnd: Flow<Map<String, Double>> = context.dataStore.data.map { prefs ->
        mapOf(
            "VND" to 1.0,
            "EUR" to (prefs[Keys.RATE_EUR_TO_VND] ?: SupportedCurrencies.of("EUR").defaultRateToVnd),
            "USD" to (prefs[Keys.RATE_USD_TO_VND] ?: SupportedCurrencies.of("USD").defaultRateToVnd),
            "GBP" to (prefs[Keys.RATE_GBP_TO_VND] ?: SupportedCurrencies.of("GBP").defaultRateToVnd),
            "JPY" to (prefs[Keys.RATE_JPY_TO_VND] ?: SupportedCurrencies.of("JPY").defaultRateToVnd)
        )
    }

    val exchangeRatesUpdatedAtMillis: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.RATES_UPDATED_AT_MILLIS] ?: 0L
    }

    val lastCloudSyncIso: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_ISO]?.takeIf { it.isNotBlank() }
    }

    val localDataOwnerUserId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LOCAL_DATA_OWNER_USER_ID]?.takeIf { it.isNotBlank() }
    }

    val lastCloudSyncAtMillis: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_AT_MILLIS] ?: 0L
    }

    val lastCloudSyncLocalMillis: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_LOCAL_MILLIS] ?: 0L
    }

    val lastCloudSyncUserId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_USER_ID]?.takeIf { it.isNotBlank() }
    }

    val authSession: Flow<AuthSession?> = context.dataStore.data.map { prefs ->
        val access = prefs[Keys.AUTH_ACCESS_TOKEN]?.takeIf { it.isNotBlank() } ?: return@map null
        val refresh = prefs[Keys.AUTH_REFRESH_TOKEN]?.takeIf { it.isNotBlank() } ?: return@map null
        val userId = prefs[Keys.AUTH_USER_ID]?.takeIf { it.isNotBlank() } ?: return@map null
        AuthSession(
            accessToken = access,
            refreshToken = refresh,
            accessTokenExpiresAtMillis = prefs[Keys.AUTH_ACCESS_EXPIRES_AT] ?: 0L,
            refreshTokenExpiresAtMillis = prefs[Keys.AUTH_REFRESH_EXPIRES_AT] ?: 0L,
            user = AuthUserProfile(
                id = userId,
                email = prefs[Keys.AUTH_USER_EMAIL].orEmpty(),
                displayName = prefs[Keys.AUTH_USER_DISPLAY_NAME].orEmpty(),
                baseCurrency = prefs[Keys.BASE_CURRENCY] ?: "VND",
                cycleStartDay = (prefs[Keys.CYCLE_START_DAY] ?: 1).coerceIn(1, 28)
            )
        )
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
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

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setUserProfile(name: String, goals: Set<String>, cycleStartDay: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name.trim().take(32)
            prefs[Keys.FINANCIAL_GOALS] = goals
            prefs[Keys.CYCLE_START_DAY] = cycleStartDay.coerceIn(1, 28)
        }
    }

    suspend fun setBaseCurrency(code: String) {
        context.dataStore.edit { it[Keys.BASE_CURRENCY] = SupportedCurrencies.of(code).code }
    }

    suspend fun setExchangeRateToVnd(currencyCode: String, rateToVnd: Double) {
        if (rateToVnd <= 0.0) return
        context.dataStore.edit { prefs ->
            when (currencyCode.uppercase()) {
                "EUR" -> prefs[Keys.RATE_EUR_TO_VND] = rateToVnd
                "USD" -> prefs[Keys.RATE_USD_TO_VND] = rateToVnd
                "GBP" -> prefs[Keys.RATE_GBP_TO_VND] = rateToVnd
                "JPY" -> prefs[Keys.RATE_JPY_TO_VND] = rateToVnd
            }
        }
    }

    suspend fun setAllExchangeRatesToVnd(rates: Map<String, Double>, updatedAtMillis: Long) {
        context.dataStore.edit { prefs ->
            rates["EUR"]?.takeIf { it > 0.0 }?.let { prefs[Keys.RATE_EUR_TO_VND] = it }
            rates["USD"]?.takeIf { it > 0.0 }?.let { prefs[Keys.RATE_USD_TO_VND] = it }
            rates["GBP"]?.takeIf { it > 0.0 }?.let { prefs[Keys.RATE_GBP_TO_VND] = it }
            rates["JPY"]?.takeIf { it > 0.0 }?.let { prefs[Keys.RATE_JPY_TO_VND] = it }
            prefs[Keys.RATES_UPDATED_AT_MILLIS] = updatedAtMillis
        }
    }

    suspend fun saveAuthSession(session: AuthSession) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTH_ACCESS_TOKEN] = session.accessToken
            prefs[Keys.AUTH_REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.AUTH_ACCESS_EXPIRES_AT] = session.accessTokenExpiresAtMillis
            prefs[Keys.AUTH_REFRESH_EXPIRES_AT] = session.refreshTokenExpiresAtMillis
            prefs[Keys.AUTH_USER_ID] = session.user.id
            prefs[Keys.AUTH_USER_EMAIL] = session.user.email
            prefs[Keys.AUTH_USER_DISPLAY_NAME] = session.user.displayName
            if (session.user.displayName.isNotBlank()) {
                prefs[Keys.USER_NAME] = session.user.displayName.take(32)
            }
            if (session.user.baseCurrency.isNotBlank()) {
                prefs[Keys.BASE_CURRENCY] = SupportedCurrencies.of(session.user.baseCurrency).code
            }
            prefs[Keys.CYCLE_START_DAY] = session.user.cycleStartDay.coerceIn(1, 28)
        }
    }

    suspend fun updateAuthProfile(profile: AuthUserProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTH_USER_EMAIL] = profile.email
            prefs[Keys.AUTH_USER_DISPLAY_NAME] = profile.displayName
            if (profile.displayName.isNotBlank()) {
                prefs[Keys.USER_NAME] = profile.displayName.take(32)
            }
            if (profile.baseCurrency.isNotBlank()) {
                prefs[Keys.BASE_CURRENCY] = SupportedCurrencies.of(profile.baseCurrency).code
            }
            prefs[Keys.CYCLE_START_DAY] = profile.cycleStartDay.coerceIn(1, 28)
        }
    }

    suspend fun setLocalDataOwnerUserId(userId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCAL_DATA_OWNER_USER_ID] = userId
        }
    }

    suspend fun saveCloudSyncState(
        userId: String,
        serverTimestampIso: String,
        serverTimestampMillis: Long,
        localSyncTimestampMillis: Long
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SYNC_USER_ID] = userId
            prefs[Keys.LOCAL_DATA_OWNER_USER_ID] = userId
            prefs[Keys.LAST_CLOUD_SYNC_ISO] = serverTimestampIso
            prefs[Keys.LAST_CLOUD_SYNC_AT_MILLIS] = serverTimestampMillis
            prefs[Keys.LAST_CLOUD_SYNC_LOCAL_MILLIS] = localSyncTimestampMillis
        }
    }

    suspend fun clearAuthSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.AUTH_ACCESS_TOKEN)
            prefs.remove(Keys.AUTH_REFRESH_TOKEN)
            prefs.remove(Keys.AUTH_ACCESS_EXPIRES_AT)
            prefs.remove(Keys.AUTH_REFRESH_EXPIRES_AT)
            prefs.remove(Keys.AUTH_USER_ID)
            prefs.remove(Keys.AUTH_USER_EMAIL)
            prefs.remove(Keys.AUTH_USER_DISPLAY_NAME)
            prefs.remove(Keys.LAST_CLOUD_SYNC_ISO)
            prefs.remove(Keys.LAST_CLOUD_SYNC_AT_MILLIS)
            prefs.remove(Keys.LAST_CLOUD_SYNC_LOCAL_MILLIS)
            prefs.remove(Keys.LAST_CLOUD_SYNC_USER_ID)
        }
    }
}
