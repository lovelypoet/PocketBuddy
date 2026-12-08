package com.pocketbuddy.android.domain

import kotlin.math.roundToLong

enum class CalcKey {
    D0, D1, D2, D3, D4, D5, D6, D7, D8, D9,
    TRIPLE_ZERO,
    DECIMAL,
    ADD,
    SUB,
    MUL,
    DIV,
    BACKSPACE,
    CLEAR,
    EQUALS
}

/**
 * Pure-JVM arithmetic evaluator & keypad state reducer for PocketBuddy's Financial Calculator.
 * Supports operator precedence (* / before + -), Vietnamese/European decimals, and currency-safe minor-unit rounding.
 */
object FinancialCalculatorEvaluator {

    private val operators = setOf('+', '-', '×', '÷', '*', '/', '−')
    private const val MAX_EXPR_LENGTH = 32
    private const val MAX_MINOR_VALUE = 999_999_999_999_99L // ~100 trillion minor units

    fun hasOperator(expr: String): Boolean {
        return expr.drop(1).any { it in operators }
    }

    fun applyKey(
        currentExpr: String,
        key: CalcKey,
        allowDecimals: Boolean
    ): String {
        val expr = currentExpr.trim()
        return when (key) {
            CalcKey.CLEAR -> ""
            CalcKey.BACKSPACE -> if (expr.isNotEmpty()) expr.dropLast(1) else ""
            CalcKey.EQUALS -> {
                val evaluated = evaluateMajor(expr) ?: return expr
                if (evaluated <= 0.0) "" else formatMajorResult(evaluated, allowDecimals)
            }
            CalcKey.ADD -> appendOperator(expr, '+')
            CalcKey.SUB -> appendOperator(expr, '-')
            CalcKey.MUL -> appendOperator(expr, '×')
            CalcKey.DIV -> appendOperator(expr, '÷')
            CalcKey.DECIMAL -> {
                if (!allowDecimals || expr.length >= MAX_EXPR_LENGTH) return expr
                val lastToken = currentNumberToken(expr)
                if (lastToken.contains('.')) return expr
                if (lastToken.isEmpty()) "${expr}0." else "${expr}."
            }
            CalcKey.TRIPLE_ZERO -> {
                if (expr.length + 3 > MAX_EXPR_LENGTH) return expr
                val lastToken = currentNumberToken(expr)
                if (lastToken.isEmpty() || lastToken == "0" || lastToken.contains('.')) return expr
                "${expr}000"
            }
            else -> {
                if (expr.length >= MAX_EXPR_LENGTH) return expr
                val digit = when (key) {
                    CalcKey.D0 -> '0'
                    CalcKey.D1 -> '1'
                    CalcKey.D2 -> '2'
                    CalcKey.D3 -> '3'
                    CalcKey.D4 -> '4'
                    CalcKey.D5 -> '5'
                    CalcKey.D6 -> '6'
                    CalcKey.D7 -> '7'
                    CalcKey.D8 -> '8'
                    CalcKey.D9 -> '9'
                    else -> return expr
                }
                val lastToken = currentNumberToken(expr)
                // Enforce at most 2 decimal places for EUR/USD/GBP
                if (lastToken.contains('.')) {
                    val afterDot = lastToken.substringAfter('.')
                    if (afterDot.length >= 2) return expr
                }
                if (lastToken == "0") {
                    if (digit == '0') expr else expr.dropLast(1) + digit
                } else {
                    expr + digit
                }
            }
        }
    }

    /**
     * Evaluates an expression to major-unit Double (tolerating a trailing operator while user is still typing).
     * Returns null on empty input, malformed expression, division by zero, or non-finite result.
     */
    fun evaluateMajor(expression: String): Double? {
        val cleaned = expression
            .replace(" ", "")
            .replace(',', '.')
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .trimEnd('+', '-', '*', '/', '.')
        if (cleaned.isEmpty()) return null

        val numbers = mutableListOf<Double>()
        val ops = mutableListOf<Char>()

        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            if (ch.isDigit() || ch == '.') {
                val start = i
                var dotCount = 0
                while (i < cleaned.length && (cleaned[i].isDigit() || cleaned[i] == '.')) {
                    if (cleaned[i] == '.') dotCount++
                    if (dotCount > 1) return null
                    i++
                }
                val num = cleaned.substring(start, i).toDoubleOrNull() ?: return null
                numbers.add(num)
            } else if (ch in setOf('+', '-', '*', '/')) {
                // Only valid binary operator after a number
                if (numbers.size != ops.size + 1) return null
                ops.add(ch)
                i++
            } else {
                return null
            }
        }

        if (numbers.isEmpty() || numbers.size != ops.size + 1) return null

        // Pass 1: Multiplication & Division (left-to-right)
        val reducedNums = mutableListOf(numbers[0])
        val reducedOps = mutableListOf<Char>()
        for (idx in ops.indices) {
            val op = ops[idx]
            val rhs = numbers[idx + 1]
            when (op) {
                '*' -> {
                    val lhs = reducedNums.removeAt(reducedNums.lastIndex)
                    reducedNums.add(lhs * rhs)
                }
                '/' -> {
                    if (rhs == 0.0) return null
                    val lhs = reducedNums.removeAt(reducedNums.lastIndex)
                    reducedNums.add(lhs / rhs)
                }
                else -> {
                    reducedOps.add(op)
                    reducedNums.add(rhs)
                }
            }
        }

        // Pass 2: Addition & Subtraction (left-to-right)
        var acc = reducedNums[0]
        for (idx in reducedOps.indices) {
            val op = reducedOps[idx]
            val rhs = reducedNums[idx + 1]
            acc = if (op == '+') acc + rhs else acc - rhs
        }

        if (!acc.isFinite()) return null
        return acc
    }

    /**
     * Evaluates an arithmetic expression directly into exact currency minor units (Long).
     * Returns null if invalid, zero/negative, division by zero, or overflow.
     */
    fun evaluateToMinor(expression: String, currencyCode: String): Long? {
        val major = evaluateMajor(expression) ?: return null
        if (major <= 0.0) return null
        val info = SupportedCurrencies.of(currencyCode)
        val rawMinor = (major * info.minorUnitFactor.toDouble()).roundToLong()
        if (rawMinor <= 0L || rawMinor > MAX_MINOR_VALUE) return null
        return rawMinor
    }

    /**
     * Formats an expression nicely with Vietnamese thousand-dot grouping for display (e.g., "480000÷4" -> "480.000 ÷ 4").
     */
    fun formatExpressionForDisplay(expression: String): String {
        if (expression.isBlank()) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < expression.length) {
            val ch = expression[i]
            if (ch.isDigit() || ch == '.') {
                val start = i
                while (i < expression.length && (expression[i].isDigit() || expression[i] == '.')) {
                    i++
                }
                val token = expression.substring(start, i)
                sb.append(formatNumberToken(token))
            } else if (ch in operators) {
                val prettyOp = when (ch) {
                    '*', '×' -> " × "
                    '/', '÷' -> " ÷ "
                    '-', '−' -> " − "
                    '+' -> " + "
                    else -> " $ch "
                }
                sb.append(prettyOp)
                i++
            } else {
                i++
            }
        }
        return sb.toString().trim()
    }

    private fun formatNumberToken(token: String): String {
        val parts = token.split('.', limit = 2)
        val intPart = parts[0]
        val groupedInt = buildString {
            for (idx in intPart.indices) {
                if (idx > 0 && (intPart.length - idx) % 3 == 0) append('.')
                append(intPart[idx])
            }
        }
        return if (parts.size == 2) "$groupedInt,${parts[1]}" else groupedInt
    }

    private fun appendOperator(expr: String, op: Char): String {
        if (expr.isEmpty() || expr.length >= MAX_EXPR_LENGTH) return expr
        val last = expr.last()
        return when {
            last in operators -> expr.dropLast(1) + op
            last == '.' -> expr.dropLast(1) + op
            else -> expr + op
        }
    }

    private fun currentNumberToken(expr: String): String {
        val lastOpIdx = expr.indexOfLast { it in operators }
        return if (lastOpIdx == -1) expr else expr.substring(lastOpIdx + 1)
    }

    private fun formatMajorResult(value: Double, allowDecimals: Boolean): String {
        if (!allowDecimals) {
            return value.roundToLong().coerceAtLeast(0L).toString()
        }
        val roundedCents = (value * 100.0).roundToLong().coerceAtLeast(0L)
        val whole = roundedCents / 100L
        val cents = roundedCents % 100L
        return when {
            cents == 0L -> whole.toString()
            cents % 10L == 0L -> "$whole.${cents / 10L}"
            else -> "$whole.${cents.toString().padStart(2, '0')}"
        }
    }
}
