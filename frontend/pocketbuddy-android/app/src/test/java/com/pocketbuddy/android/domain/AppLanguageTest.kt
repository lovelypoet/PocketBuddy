package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.ThemeMode
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class AppLanguageTest {

    @Test
    fun `parses language codes safely with Vietnamese default`() {
        assertEquals(AppLanguage.VI, AppLanguage.fromCode("vi"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.VI, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.VI, AppLanguage.fromCode("unknown"))
    }

    @Test
    fun `translates all seeded default categories round trip between VI and EN while preserving custom names`() {
        SeedData.defaultCategories.forEach { cat ->
            val enName = LocalizedNames.categoryName(cat.name, AppLanguage.EN)
            assertNotEquals("Expected EN translation for ${cat.name}", cat.name, enName)
            assertEquals(cat.name, LocalizedNames.categoryName(enName, AppLanguage.VI))
        }
        assertEquals("Pets", LocalizedNames.categoryName("Pets", AppLanguage.EN))
        assertEquals("Thú cưng", LocalizedNames.categoryName("Thú cưng", AppLanguage.EN))
    }

    @Test
    fun `translates default Cash wallet bi-directionally and leaves custom wallets intact`() {
        assertEquals("Cash", LocalizedNames.walletName("Tiền mặt", AppLanguage.EN))
        assertEquals("Tiền mặt", LocalizedNames.walletName("Cash", AppLanguage.VI))
        assertEquals("BNP Paribas", LocalizedNames.walletName("BNP Paribas", AppLanguage.EN))
        assertEquals("BNP Paribas", LocalizedNames.walletName("BNP Paribas", AppLanguage.VI))
    }

    @Test
    fun `translates AccountType, ThemeMode, and currency names cleanly`() {
        assertEquals("Credit Card", LocalizedNames.accountTypeName(AccountType.CREDIT_CARD, AppLanguage.EN))
        assertEquals("Thẻ tín dụng", LocalizedNames.accountTypeName(AccountType.CREDIT_CARD, AppLanguage.VI))
        assertEquals("System", LocalizedNames.themeModeName(ThemeMode.SYSTEM, AppLanguage.EN))
        assertEquals("Vietnamese Dong", LocalizedNames.currencyShortName("VND", AppLanguage.EN))
    }

    @Test
    fun `formats dates, months, and weekdays in both VI and EN`() {
        val today = LocalDate.of(2026, 12, 8)
        assertEquals("Today · 08/12/2026", FormatUtils.formatDayGroupHeader(today, today, AppLanguage.EN))
        assertEquals("Hôm nay · 08/12/2026", FormatUtils.formatDayGroupHeader(today, today, AppLanguage.VI))
        assertEquals("Yesterday · 07/12/2026", FormatUtils.formatDayGroupHeader(today.minusDays(1), today, AppLanguage.EN))
        assertEquals("Dec 2026", FormatUtils.formatYearMonth(YearMonth.of(2026, 12), AppLanguage.EN))
        assertEquals("Tháng 12/2026", FormatUtils.formatYearMonth(YearMonth.of(2026, 12), AppLanguage.VI))
        assertEquals("Mon", FormatUtils.shortWeekday(DayOfWeek.MONDAY, AppLanguage.EN))
        assertEquals("Sun", FormatUtils.shortWeekday(DayOfWeek.SUNDAY, AppLanguage.EN))
        assertEquals("T2", FormatUtils.shortWeekday(DayOfWeek.MONDAY, AppLanguage.VI))
        assertEquals("CN", FormatUtils.shortWeekday(DayOfWeek.SUNDAY, AppLanguage.VI))
        assertEquals("4.0M", FormatUtils.formatCompactVnd(4_000_500L, AppLanguage.EN))
        assertEquals("4tr", FormatUtils.formatCompactVnd(4_000_000L, AppLanguage.VI))
        assertEquals("4M", FormatUtils.formatCompactVnd(4_000_000L, AppLanguage.EN))
        assertEquals("1.5B", FormatUtils.formatCompactVnd(1_500_000_000L, AppLanguage.EN))
        assertEquals("1.5 tỷ", FormatUtils.formatCompactVnd(1_500_000_000L, AppLanguage.VI))
        assertEquals("1.5M", FormatUtils.formatCalendarAmount(1_500_000L, AppLanguage.EN))
        assertEquals("1.5tr", FormatUtils.formatCalendarAmount(1_500_000L, AppLanguage.VI))
    }
}
