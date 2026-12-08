package com.pocketbuddy.android.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val displayNameVi: String,
    val decimalDigits: Int,
    val symbolPrefix: Boolean,
    val defaultRateToVnd: Double
) {
    val minorUnitFactor: Long
        get() = 10.0.pow(decimalDigits.toDouble()).toLong()
}

object SupportedCurrencies {
    val all: List<CurrencyInfo> = listOf(
        CurrencyInfo("VND", "đ", "Việt Nam Đồng (VND)", decimalDigits = 0, symbolPrefix = false, defaultRateToVnd = 1.0),
        CurrencyInfo("EUR", "€", "Euro (EUR)", decimalDigits = 2, symbolPrefix = true, defaultRateToVnd = 27_500.0),
        CurrencyInfo("USD", "$", "Đô la Mỹ (USD)", decimalDigits = 2, symbolPrefix = true, defaultRateToVnd = 25_500.0),
        CurrencyInfo("GBP", "£", "Bảng Anh (GBP)", decimalDigits = 2, symbolPrefix = true, defaultRateToVnd = 32_000.0),
        CurrencyInfo("JPY", "¥", "Yên Nhật (JPY)", decimalDigits = 0, symbolPrefix = true, defaultRateToVnd = 170.0)
    )

    val defaultRatesToVnd: Map<String, Double> = all.associate { it.code to it.defaultRateToVnd }

    fun of(code: String?): CurrencyInfo {
        return all.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: all.first()
    }
}

object CurrencyConverter {
    /**
     * Converts minor-unit integer amount from [fromCode] to [toCode] using offline rates relative to VND.
     * Example: 10000 minor EUR (€100.00) -> 2_750_000 minor VND when 1 EUR = 27,500 VND.
     */
    fun convert(
        amountMinor: Long,
        fromCode: String,
        toCode: String,
        ratesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd
    ): Long {
        if (amountMinor == 0L) return 0L
        val from = SupportedCurrencies.of(fromCode)
        val to = SupportedCurrencies.of(toCode)
        if (from.code == to.code) return amountMinor

        val fromRate = ratesToVnd[from.code] ?: from.defaultRateToVnd
        val toRate = (ratesToVnd[to.code] ?: to.defaultRateToVnd).coerceAtLeast(0.0001)

        val majorFrom = amountMinor.toDouble() / from.minorUnitFactor.toDouble()
        val amountInVnd = majorFrom * fromRate
        val majorTo = amountInVnd / toRate
        return (majorTo * to.minorUnitFactor.toDouble()).roundToLong()
    }

    /**
     * Parses user-typed major amount string (e.g., "12.50" or "12,5" for EUR; "55000" for VND)
     * into exact minor units Long.
     */
    fun parseMajorInputToMinor(input: String, currencyCode: String): Long? {
        val cleaned = input.trim().replace(" ", "")
        if (cleaned.isEmpty()) return null
        val info = SupportedCurrencies.of(currencyCode)
        if (info.decimalDigits == 0) {
            val digits = cleaned.replace(".", "").replace(",", "")
            return digits.toLongOrNull()
        }
        // Handle decimal comma or dot cleanly (e.g. "1.250,50" or "12,50" or "12.50")
        val normalized = when {
            cleaned.contains(',') && cleaned.contains('.') -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    cleaned.replace(".", "").replace(',', '.')
                } else {
                    cleaned.replace(",", "")
                }
            }
            cleaned.contains(',') -> cleaned.replace(',', '.')
            else -> cleaned
        }
        val major = normalized.toDoubleOrNull() ?: return null
        return (major * info.minorUnitFactor.toDouble()).roundToLong()
    }

    fun formatMinorToEditableMajor(amountMinor: Long, currencyCode: String): String {
        if (amountMinor == 0L) return ""
        val info = SupportedCurrencies.of(currencyCode)
        if (info.decimalDigits == 0) return amountMinor.toString()
        val major = amountMinor.toDouble() / info.minorUnitFactor.toDouble()
        return if (amountMinor % info.minorUnitFactor == 0L) {
            (amountMinor / info.minorUnitFactor).toString()
        } else {
            String.format(Locale.US, "%.${info.decimalDigits}f", major)
        }
    }

    fun formatMoney(amountMinor: Long, currencyCode: String, showSign: Boolean = false): String {
        val info = SupportedCurrencies.of(currencyCode)
        val absMinor = kotlin.math.abs(amountMinor)
        val sign = when {
            amountMinor < 0L -> "-"
            showSign && amountMinor > 0L -> "+"
            else -> ""
        }
        val symbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        val formattedNumber = if (info.decimalDigits == 0) {
            DecimalFormat("#,###", symbols).format(absMinor)
        } else {
            val major = absMinor.toDouble() / info.minorUnitFactor.toDouble()
            val pattern = "#,##0." + "0".repeat(info.decimalDigits)
            DecimalFormat(pattern, symbols).format(major)
        }
        return if (info.symbolPrefix) {
            "$sign${info.symbol}$formattedNumber"
        } else {
            "$sign$formattedNumber${info.symbol}"
        }
    }

    fun formatCompactMoney(amountMinor: Long, currencyCode: String, lang: AppLanguage = AppLanguage.VI): String {
        val info = SupportedCurrencies.of(currencyCode)
        if (info.code == "VND") return FormatUtils.formatCompactVnd(amountMinor, lang)
        val absMajor = kotlin.math.abs(amountMinor).toDouble() / info.minorUnitFactor.toDouble()
        val sign = if (amountMinor < 0L) "-" else ""
        val numStr = when {
            absMajor >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", absMajor / 1_000_000.0)
            absMajor >= 10_000.0 -> String.format(Locale.US, "%.1fk", absMajor / 1_000.0)
            info.decimalDigits == 0 -> String.format(Locale.US, "%.0f", absMajor)
            absMajor % 1.0 == 0.0 -> String.format(Locale.US, "%.0f", absMajor)
            else -> String.format(Locale.US, "%.1f", absMajor)
        }
        return if (info.symbolPrefix) "$sign${info.symbol}$numStr" else "$sign$numStr${info.symbol}"
    }

    fun formatCalendarMoney(amountMinor: Long, currencyCode: String, lang: AppLanguage = AppLanguage.VI): String {
        val info = SupportedCurrencies.of(currencyCode)
        if (info.code == "VND") return FormatUtils.formatCalendarAmount(amountMinor, lang)
        val absMajor = kotlin.math.abs(amountMinor).toDouble() / info.minorUnitFactor.toDouble()
        val numStr = when {
            absMajor >= 1_000.0 -> String.format(Locale.US, "%.1fk", absMajor / 1_000.0)
            absMajor >= 100.0 || info.decimalDigits == 0 -> String.format(Locale.US, "%.0f", absMajor)
            absMajor % 1.0 == 0.0 -> String.format(Locale.US, "%.0f", absMajor)
            else -> String.format(Locale.US, "%.1f", absMajor)
        }
        return if (info.symbolPrefix) "${info.symbol}$numStr" else "$numStr${info.symbol}"
    }

    /**
     * Formats an offline exchange rate pair in the natural >= 1.0 direction (e.g., "1 EUR ≈ 27.500đ").
     */
    fun formatExchangeRateLabel(
        fromCode: String,
        toCode: String,
        ratesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd
    ): String {
        val from = SupportedCurrencies.of(fromCode)
        val to = SupportedCurrencies.of(toCode)
        if (from.code == to.code) return "1 ${from.code} = 1 ${to.code}"
        val fromRate = (ratesToVnd[from.code] ?: from.defaultRateToVnd).coerceAtLeast(0.0001)
        val toRate = (ratesToVnd[to.code] ?: to.defaultRateToVnd).coerceAtLeast(0.0001)
        val direct = fromRate / toRate
        return if (direct >= 1.0) {
            val targetMinor = (direct * to.minorUnitFactor.toDouble()).roundToLong()
            "1 ${from.code} ≈ ${formatMoney(targetMinor, to.code)}"
        } else {
            val inverse = toRate / fromRate
            val sourceMinor = (inverse * from.minorUnitFactor.toDouble()).roundToLong()
            "1 ${to.code} ≈ ${formatMoney(sourceMinor, from.code)}"
        }
    }
}
