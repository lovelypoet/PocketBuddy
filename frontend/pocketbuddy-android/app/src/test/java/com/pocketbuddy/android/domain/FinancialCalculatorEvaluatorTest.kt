package com.pocketbuddy.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinancialCalculatorEvaluatorTest {

    @Test
    fun `evaluates split bill division and multiplication with precedence`() {
        // Split 480,000 VND among 4 friends = 120,000 VND
        assertEquals(120_000L, FinancialCalculatorEvaluator.evaluateToMinor("480000÷4", "VND"))

        // 45,000 + 15,000 x 2 = 75,000 VND (respects precedence!)
        assertEquals(75_000L, FinancialCalculatorEvaluator.evaluateToMinor("45000+15000×2", "VND"))

        // Multi-item EUR supermarket receipt: 4.5 + 2.8 + 1.2 = 8.50 EUR (850 minor cents)
        assertEquals(850L, FinancialCalculatorEvaluator.evaluateToMinor("4.5+2.8+1.2", "EUR"))
    }

    @Test
    fun `handles division by zero and negative results safely`() {
        assertNull(FinancialCalculatorEvaluator.evaluateMajor("100000÷0"))
        assertNull(FinancialCalculatorEvaluator.evaluateToMinor("100000÷0", "VND"))
        assertNull(FinancialCalculatorEvaluator.evaluateToMinor("50000-80000", "VND"))
        assertNull(FinancialCalculatorEvaluator.evaluateToMinor("", "VND"))
    }

    @Test
    fun `supports keypad 000 shortcut for VND and decimal entry for EUR`() {
        var vndExpr = ""
        vndExpr = FinancialCalculatorEvaluator.applyKey(vndExpr, CalcKey.D5, allowDecimals = false)
        vndExpr = FinancialCalculatorEvaluator.applyKey(vndExpr, CalcKey.D5, allowDecimals = false)
        vndExpr = FinancialCalculatorEvaluator.applyKey(vndExpr, CalcKey.TRIPLE_ZERO, allowDecimals = false)
        assertEquals("55000", vndExpr)
        assertEquals(55_000L, FinancialCalculatorEvaluator.evaluateToMinor(vndExpr, "VND"))

        // Pressing 000 on empty string should do nothing
        assertEquals("", FinancialCalculatorEvaluator.applyKey("", CalcKey.TRIPLE_ZERO, allowDecimals = false))

        // EUR decimal entry capped at 2 digits after decimal
        var eurExpr = ""
        for (k in listOf(CalcKey.D1, CalcKey.D2, CalcKey.DECIMAL, CalcKey.D5, CalcKey.D0, CalcKey.D9)) {
            eurExpr = FinancialCalculatorEvaluator.applyKey(eurExpr, k, allowDecimals = true)
        }
        assertEquals("12.50", eurExpr)
        assertEquals(1_250L, FinancialCalculatorEvaluator.evaluateToMinor(eurExpr, "EUR"))
    }

    @Test
    fun `replaces consecutive operators and resolves equals cleanly`() {
        var expr = "50000+"
        expr = FinancialCalculatorEvaluator.applyKey(expr, CalcKey.MUL, allowDecimals = false)
        assertEquals("50000×", expr)

        expr = FinancialCalculatorEvaluator.applyKey(expr, CalcKey.D3, allowDecimals = false)
        expr = FinancialCalculatorEvaluator.applyKey(expr, CalcKey.EQUALS, allowDecimals = false)
        assertEquals("150000", expr)
    }

    @Test
    fun `formats expression nicely for Vietnamese display`() {
        assertEquals("480.000 ÷ 4", FinancialCalculatorEvaluator.formatExpressionForDisplay("480000÷4"))
        assertEquals("4,5 + 2,8", FinancialCalculatorEvaluator.formatExpressionForDisplay("4.5+2.8"))
    }
}
