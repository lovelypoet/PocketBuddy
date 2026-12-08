package com.pocketbuddy.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class FormatUtilsTest {

    @Test
    fun `startOfWeek always resolves to Monday`() {
        // 2026-12-07 is Monday, 2026-12-13 is Sunday
        assertEquals(LocalDate.of(2026, 12, 7), FormatUtils.startOfWeek(LocalDate.of(2026, 12, 7)))
        assertEquals(LocalDate.of(2026, 12, 7), FormatUtils.startOfWeek(LocalDate.of(2026, 12, 10)))
        assertEquals(LocalDate.of(2026, 12, 7), FormatUtils.startOfWeek(LocalDate.of(2026, 12, 13)))
        assertEquals(DayOfWeek.MONDAY, FormatUtils.startOfWeek(LocalDate.of(2026, 12, 13)).dayOfWeek)
    }

    @Test
    fun `dayRangeMillis and weekRangeMillis cover exact boundaries`() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val day = LocalDate.of(2026, 12, 7)
        val (dayStart, dayEnd) = FormatUtils.dayRangeMillis(day, zone)
        assertEquals(86_400_000L, dayEnd - dayStart)

        val (weekStart, weekEnd) = FormatUtils.weekRangeMillis(day, zone)
        assertEquals(7 * 86_400_000L, weekEnd - weekStart)
    }

    @Test
    fun `formatCalendarAmount produces compact non-wrapping labels`() {
        assertEquals("55k", FormatUtils.formatCalendarAmount(55_000L))
        assertEquals("1.2tr", FormatUtils.formatCalendarAmount(1_250_000L))
        assertEquals("2tr", FormatUtils.formatCalendarAmount(2_000_000L))
        assertEquals("18tr", FormatUtils.formatCalendarAmount(18_500_000L))
        assertEquals("500", FormatUtils.formatCalendarAmount(500L))
    }

    @Test
    fun `formatWeekRange formats Monday through Sunday in Vietnamese dd-MM style`() {
        assertEquals("07/12 – 13/12/2026", FormatUtils.formatWeekRange(LocalDate.of(2026, 12, 7)))
    }
}
