package com.pocketbuddy.android.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object FormatUtils {
    private val vndFormatter = DecimalFormat("#,###", DecimalFormatSymbols(Locale("vi", "VN")).apply {
        groupingSeparator = '.'
    })

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd/MM")
    private val dayHeaderFormatter = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", Locale("vi", "VN"))
    private val monthDisplayFormatter = DateTimeFormatter.ofPattern("'Tháng' MM/yyyy", Locale("vi", "VN"))
    private val yearMonthKeyFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

    fun formatVnd(amount: Long, showSign: Boolean = false): String {
        val absFormatted = vndFormatter.format(kotlin.math.abs(amount))
        return when {
            amount < 0 -> "-${absFormatted}đ"
            showSign && amount > 0 -> "+${absFormatted}đ"
            else -> "${absFormatted}đ"
        }
    }

    fun formatCompactVnd(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            abs >= 1_000_000_000L -> String.format(Locale.US, "%s%.1f tỷ", sign, abs / 1_000_000_000.0)
            abs >= 1_000_000L -> {
                val millions = abs / 1_000_000.0
                if (abs % 1_000_000L == 0L) "${sign}${abs / 1_000_000L}tr"
                else String.format(Locale.US, "%s%.1ftr", sign, millions)
            }
            abs >= 1_000L -> "${sign}${abs / 1_000L}k"
            else -> "${sign}${abs}đ"
        }
    }

    /**
     * Ultra-compact formatting for small calendar cells & bar labels (max ~5 chars, never wraps).
     */
    fun formatCalendarAmount(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        return when {
            abs >= 1_000_000_000L -> String.format(Locale.US, "%.0ftỷ", abs / 1_000_000_000.0)
            abs >= 10_000_000L -> "${abs / 1_000_000L}tr"
            abs >= 1_000_000L -> {
                val tenths = (abs / 100_000L) % 10L
                if (tenths == 0L) "${abs / 1_000_000L}tr"
                else "${abs / 1_000_000L}.${tenths}tr"
            }
            abs >= 1_000L -> "${abs / 1_000L}k"
            else -> "$abs"
        }
    }

    fun formatTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(timeFormatter)
    }

    fun formatDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().format(shortDateFormatter)
    }

    fun formatDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
        return "${dt.format(timeFormatter)} · ${dt.format(shortDateFormatter)}"
    }

    fun formatDayGroupHeader(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        return when (date) {
            today -> "Hôm nay · ${date.format(shortDateFormatter)}"
            today.minusDays(1) -> "Hôm qua · ${date.format(shortDateFormatter)}"
            else -> date.format(dayHeaderFormatter).replaceFirstChar { it.uppercase(Locale("vi", "VN")) }
        }
    }

    fun currentYearMonth(zoneId: ZoneId = ZoneId.systemDefault()): YearMonth = YearMonth.now(zoneId)

    fun yearMonthKey(ym: YearMonth): String = ym.format(yearMonthKeyFormatter)

    fun formatYearMonth(ym: YearMonth): String = ym.format(monthDisplayFormatter)

    fun monthRangeMillis(ym: YearMonth, zoneId: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun startOfWeek(date: LocalDate = LocalDate.now()): LocalDate {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    fun weekRangeMillis(weekStart: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = weekStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = weekStart.plusDays(7).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun dayRangeMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun formatWeekRange(weekStart: LocalDate): String {
        val weekEnd = weekStart.plusDays(6)
        return "${weekStart.format(dayMonthFormatter)} – ${weekEnd.format(shortDateFormatter)}"
    }

    fun formatDayMonth(date: LocalDate): String = date.format(dayMonthFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun shortWeekdayVi(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "T2"
        DayOfWeek.TUESDAY -> "T3"
        DayOfWeek.WEDNESDAY -> "T4"
        DayOfWeek.THURSDAY -> "T5"
        DayOfWeek.FRIDAY -> "T6"
        DayOfWeek.SATURDAY -> "T7"
        DayOfWeek.SUNDAY -> "CN"
    }

    fun toLocalDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
    }

    fun localDateTimeToMillis(dt: LocalDateTime, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return dt.atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Strips Vietnamese diacritics and lowercases text for accent-insensitive keyword matching.
     */
    fun normalizeVietnamese(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
