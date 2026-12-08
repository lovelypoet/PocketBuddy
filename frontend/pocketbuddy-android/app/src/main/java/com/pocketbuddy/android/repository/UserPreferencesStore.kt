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
}
