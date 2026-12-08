package com.pocketbuddy.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyConverterTest {

    @Test
    fun `converts EUR minor units to VND and back cleanly`() {
        val rates = mapOf("VND" to 1.0, "EUR" to 27_500.0, "USD" to 25_000.0)
        // €10.00 = 1000 minor units -> 275,000 VND
        assertEquals(275_000L, CurrencyConverter.convert(1_000L, "EUR", "VND", rates))
        // 275,000 VND -> €10.00 (1000 minor units)
        assertEquals(1_000L, CurrencyConverter.convert(275_000L, "VND", "EUR", rates))
        // €12.50 = 1250 minor units -> 343,750 VND
        assertEquals(343_750L, CurrencyConverter.convert(1_250L, "EUR", "VND", rates))
    }

    @Test
    fun `parses major user input with dot or comma into minor units`() {
        assertEquals(1_250L, CurrencyConverter.parseMajorInputToMinor("12.50", "EUR"))
        assertEquals(1_250L, CurrencyConverter.parseMajorInputToMinor("12,5", "EUR"))
        assertEquals(55_000L, CurrencyConverter.parseMajorInputToMinor("55000", "VND"))
        assertEquals(1_250_000L, CurrencyConverter.parseMajorInputToMinor("1.250.000", "VND"))
    }

    @Test
    fun `formats VND and EUR consistently`() {
        assertEquals("55.000đ", CurrencyConverter.formatMoney(55_000L, "VND"))
        assertEquals("€12,50", CurrencyConverter.formatMoney(1_250L, "EUR"))
        assertEquals("-€12,50", CurrencyConverter.formatMoney(-1_250L, "EUR"))
        assertEquals("+€12,50", CurrencyConverter.formatMoney(1_250L, "EUR", showSign = true))
        assertEquals("€12.5", CurrencyConverter.formatCalendarMoney(1_250L, "EUR"))
    }

    @Test
    fun `formats offline exchange rate label in natural direction`() {
        val rates = mapOf("VND" to 1.0, "EUR" to 27_500.0, "USD" to 25_000.0)
        assertEquals("1 EUR ≈ 27.500đ", CurrencyConverter.formatExchangeRateLabel("VND", "EUR", rates))
        assertEquals("1 EUR ≈ 27.500đ", CurrencyConverter.formatExchangeRateLabel("EUR", "VND", rates))
        assertEquals("1 EUR ≈ $1,10", CurrencyConverter.formatExchangeRateLabel("USD", "EUR", rates))
    }
}
