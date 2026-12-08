package com.pocketbuddy.android.services

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Zero-cost, no-API-key daily exchange rate fetcher using standard Android HttpURLConnection + Gson.
 *
 * Uses USD as the base quote so all supported currencies (VND, EUR, GBP, JPY) keep high numeric
 * precision (e.g. 1 EUR = rates["VND"] / rates["EUR"]), avoiding 6-decimal rounding loss on 1 VND.
 * Primary: https://open.er-api.com/v6/latest/USD (daily open access)
 * Fallback: https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json
 */
object ExchangeRateSyncService {

    private const val PRIMARY_URL = "https://open.er-api.com/v6/latest/USD"
    private const val FALLBACK_URL = "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000

    suspend fun fetchLatestRatesToVnd(): Result<Map<String, Double>> = withContext(Dispatchers.IO) {
        val primary = runCatching {
            val body = httpGet(PRIMARY_URL)
            parseOpenErApiUsdJson(body) ?: error("Invalid primary exchange rate response")
        }
        if (primary.isSuccess) return@withContext primary

        runCatching {
            val body = httpGet(FALLBACK_URL)
            parseJsDelivrUsdJson(body) ?: error("Invalid fallback exchange rate response")
        }
    }

    internal fun parseOpenErApiUsdJson(json: String): Map<String, Double>? {
        return runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.has("result") && !root.get("result").asString.equals("success", ignoreCase = true)) {
                return null
            }
            val ratesObj = root.getAsJsonObject("rates") ?: return null
            val vndPerUsd = ratesObj.get("VND")?.asDouble ?: return null
            val eurPerUsd = ratesObj.get("EUR")?.asDouble ?: return null
            val gbpPerUsd = ratesObj.get("GBP")?.asDouble ?: return null
            val jpyPerUsd = ratesObj.get("JPY")?.asDouble ?: return null
            buildValidatedRatesToVnd(vndPerUsd, eurPerUsd, gbpPerUsd, jpyPerUsd)
        }.getOrNull()
    }

    internal fun parseJsDelivrUsdJson(json: String): Map<String, Double>? {
        return runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            val usdObj = root.getAsJsonObject("usd") ?: return null
            val vndPerUsd = usdObj.get("vnd")?.asDouble ?: return null
            val eurPerUsd = usdObj.get("eur")?.asDouble ?: return null
            val gbpPerUsd = usdObj.get("gbp")?.asDouble ?: return null
            val jpyPerUsd = usdObj.get("jpy")?.asDouble ?: return null
            buildValidatedRatesToVnd(vndPerUsd, eurPerUsd, gbpPerUsd, jpyPerUsd)
        }.getOrNull()
    }

    private fun buildValidatedRatesToVnd(
        vndPerUsd: Double,
        eurPerUsd: Double,
        gbpPerUsd: Double,
        jpyPerUsd: Double
    ): Map<String, Double>? {
        if (vndPerUsd !in 10_000.0..100_000.0) return null
        if (eurPerUsd <= 0.1 || gbpPerUsd <= 0.1 || jpyPerUsd <= 10.0) return null
        val eurToVnd = vndPerUsd / eurPerUsd
        val gbpToVnd = vndPerUsd / gbpPerUsd
        val jpyToVnd = vndPerUsd / jpyPerUsd
        if (eurToVnd !in 10_000.0..100_000.0 || gbpToVnd !in 10_000.0..120_000.0 || jpyToVnd !in 50.0..1_000.0) {
            return null
        }
        return mapOf(
            "VND" to 1.0,
            "USD" to vndPerUsd,
            "EUR" to eurToVnd,
            "GBP" to gbpToVnd,
            "JPY" to jpyToVnd
        )
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "PocketBuddy-Android/1.0")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
