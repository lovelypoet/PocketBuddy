package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class VietnameseQuickAddParserTest {

    private val accounts: List<AccountEntity> = listOf(
        AccountEntity(id = 1, name = "Tiền mặt", type = AccountType.CASH, currencyCode = "VND"),
        AccountEntity(id = 2, name = "Vietcombank", type = AccountType.BANK, currencyCode = "VND"),
        AccountEntity(id = 3, name = "SHB", type = AccountType.BANK, currencyCode = "VND"),
        AccountEntity(id = 4, name = "MB Bank", type = AccountType.BANK, currencyCode = "VND"),
        AccountEntity(id = 5, name = "MoMo", type = AccountType.E_WALLET, currencyCode = "VND"),
        AccountEntity(id = 6, name = "BNP Paribas", type = AccountType.BANK, currencyCode = "EUR")
    )

    private val categories: List<CategoryEntity> = SeedData.defaultCategories.mapIndexed { idx, cat ->
        cat.copy(id = (idx + 1).toLong())
    }

    private val fixedNow = LocalDateTime.of(2026, 12, 7, 14, 0)
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test
    fun `parses basic Vietnamese food expense with k suffix`() {
        val result = VietnameseQuickAddParser.parse(
            input = "ăn phở bò 55k",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(55_000L, result.amount)
        assertEquals("Ăn uống", result.suggestedCategory?.name)
        assertTrue(result.isReadyToSave)
    }

    @Test
    fun `parses yesterday relative date and transport keyword`() {
        val result = VietnameseQuickAddParser.parse(
            input = "đổ xăng 80k hôm qua",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(80_000L, result.amount)
        assertEquals("Di chuyển", result.suggestedCategory?.name)
        assertEquals("Hôm qua", result.dateLabel)
        assertEquals(LocalDate.of(2026, 12, 6), FormatUtils.toLocalDate(result.transactionTimeMillis, zone))
    }

    @Test
    fun `parses shorthand million and ignores month number in income`() {
        val result = VietnameseQuickAddParser.parse(
            input = "nhận lương tháng 12 18tr5 vcb",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(TransactionType.INCOME, result.type)
        assertEquals(18_500_000L, result.amount)
        assertEquals("Lương", result.suggestedCategory?.name)
        assertEquals("Vietcombank", result.suggestedAccount?.name)
    }

    @Test
    fun `parses slang units cu ruoi and canh`() {
        val cuRuoi = VietnameseQuickAddParser.parse(
            input = "tiền nhà 2 củ rưỡi",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(2_500_000L, cuRuoi.amount)
        assertEquals("Nhà ở & Hóa đơn", cuRuoi.suggestedCategory?.name)

        val canh = VietnameseQuickAddParser.parse(
            input = "mua áo 350 cành momo",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(350_000L, canh.amount)
        assertEquals("Mua sắm", canh.suggestedCategory?.name)
        assertEquals("MoMo", canh.suggestedAccount?.name)
    }

    @Test
    fun `sums multiple amounts in one quick add line`() {
        val result = VietnameseQuickAddParser.parse(
            input = "highlands 65k + bánh 35k",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(100_000L, result.amount)
        assertEquals("Cà phê & Đồ uống", result.suggestedCategory?.name)
    }

    @Test
    fun `parses transfer between two accounts`() {
        val result = VietnameseQuickAddParser.parse(
            input = "chuyển sang momo 2tr từ vcb",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(TransactionType.TRANSFER, result.type)
        assertEquals(2_000_000L, result.amount)
        assertNotNull(result.suggestedAccount)
        assertNotNull(result.suggestedToAccount)
        assertTrue(result.suggestedAccount?.id != result.suggestedToAccount?.id)
    }

    @Test
    fun `parses shorthand k5 and formatted dots`() {
        val k5 = VietnameseQuickAddParser.parse("bún chả 45k5", categories, accounts, now = fixedNow, zoneId = zone)
        assertEquals(45_500L, k5.amount)

        val dotted = VietnameseQuickAddParser.parse("siêu thị 1.250.000", categories, accounts, now = fixedNow, zoneId = zone)
        assertEquals(1_250_000L, dotted.amount)
        assertEquals("Mua sắm", dotted.suggestedCategory?.name)
    }

    @Test
    fun `prioritizes user learned keyword rules over built in defaults`() {
        val entertainmentCat = categories.first { it.name == "Giải trí" }
        val learned = listOf(
            KeywordRuleEntity(
                id = 1,
                keyword = "highlands",
                categoryId = entertainmentCat.id,
                type = TransactionType.EXPENSE,
                usageCount = 3
            )
        )

        val result = VietnameseQuickAddParser.parse(
            input = "highlands 55k",
            categories = categories,
            accounts = accounts,
            learnedRules = learned,
            now = fixedNow,
            zoneId = zone
        )

        assertEquals("Giải trí", result.suggestedCategory?.name)
    }

    @Test
    fun `parses Euro amounts and auto-matches EUR wallet like BNP Paribas`() {
        val cafe = VietnameseQuickAddParser.parse(
            input = "cafe 4.5€ bnp",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(450L, cafe.amount)
        assertEquals("EUR", cafe.currencyCode)
        assertEquals("BNP Paribas", cafe.suggestedAccount?.name)
        assertEquals("Cà phê & Đồ uống", cafe.suggestedCategory?.name)

        val grocery = VietnameseQuickAddParser.parse(
            input = "siêu thị 12,5 eur",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(1_250L, grocery.amount)
        assertEquals("EUR", grocery.currencyCode)
        assertEquals("BNP Paribas", grocery.suggestedAccount?.name)
        assertEquals("Mua sắm", grocery.suggestedCategory?.name)
    }

    @Test
    fun `parses English quick add expenses, income, transfer, and yesterday keyword`() {
        val lunch = VietnameseQuickAddParser.parse(
            input = "lunch 12.5$ yesterday",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(TransactionType.EXPENSE, lunch.type)
        assertEquals(1_250L, lunch.amount)
        assertEquals("USD", lunch.currencyCode)
        assertEquals("Ăn uống", lunch.suggestedCategory?.name)
        assertEquals("Hôm qua", lunch.dateLabel)
        assertEquals(LocalDate.of(2026, 12, 6), FormatUtils.toLocalDate(lunch.transactionTimeMillis, zone))

        val salary = VietnameseQuickAddParser.parse(
            input = "salary 2500€ bnp",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(TransactionType.INCOME, salary.type)
        assertEquals(250_000L, salary.amount)
        assertEquals("EUR", salary.currencyCode)
        assertEquals("Lương", salary.suggestedCategory?.name)
        assertEquals("BNP Paribas", salary.suggestedAccount?.name)

        val transfer = VietnameseQuickAddParser.parse(
            input = "transfer to cash 500k from vcb",
            categories = categories,
            accounts = accounts,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(TransactionType.TRANSFER, transfer.type)
        assertEquals(500_000L, transfer.amount)
        assertNotNull(transfer.suggestedAccount)
        assertNotNull(transfer.suggestedToAccount)
    }
}
