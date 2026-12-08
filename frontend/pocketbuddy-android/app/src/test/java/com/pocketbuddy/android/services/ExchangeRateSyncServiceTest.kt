package com.pocketbuddy.android.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExchangeRateSyncServiceTest {

    @Test
    fun `parses open er-api USD-based JSON into accurate VND rates`() {
        val sampleJson = """
            {
              "result": "success",
              "base_code": "USD",
              "rates": {
                "USD": 1,
                "VND": 26002.53,
                "EUR": 0.920296,
                "GBP": 0.76957,
                "JPY": 160.36
              }
            }
        """.trimIndent()

        val rates = ExchangeRateSyncService.parseOpenErApiUsdJson(sampleJson)
        assertNotNull(rates)
        assertEquals(1.0, rates!!["VND"]!!, 0.001)
        assertEquals(26002.53, rates["USD"]!!, 0.01)
        assertEquals(28254.53, rates["EUR"]!!, 1.0)
        assertEquals(33788.39, rates["GBP"]!!, 1.0)
        assertEquals(162.15, rates["JPY"]!!, 0.1)
    }

    @Test
    fun `parses fallback jsDelivr currency-api USD JSON accurately`() {
        val sampleJson = """
            {
              "date": "2026-12-08",
              "usd": {
                "vnd": 26000.0,
                "eur": 0.92,
                "gbp": 0.77,
                "jpy": 160.0
              }
            }
        """.trimIndent()

        val rates = ExchangeRateSyncService.parseJsDelivrUsdJson(sampleJson)
        assertNotNull(rates)
        assertEquals(26000.0, rates!!["USD"]!!, 0.01)
        assertEquals(28260.87, rates["EUR"]!!, 1.0)
        assertEquals(162.5, rates["JPY"]!!, 0.1)
    }

    @Test
    fun `rejects error or corrupted rate payloads safely`() {
        assertNull(ExchangeRateSyncService.parseOpenErApiUsdJson("""{"result":"error"}"""))
        assertNull(ExchangeRateSyncService.parseOpenErApiUsdJson("""{"result":"success","rates":{"VND":0,"EUR":0.9}}"""))
        assertNull(ExchangeRateSyncService.parseJsDelivrUsdJson("not-json"))
    }
}
