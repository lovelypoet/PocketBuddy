package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class NoteBulkImportParserTest {

    private val categories: List<CategoryEntity> = SeedData.defaultCategories.mapIndexed { idx, cat ->
        cat.copy(id = (idx + 1).toLong())
    }

    private val accounts: List<AccountEntity> = listOf(
        AccountEntity(
            id = 1L,
            name = "Tiền mặt",
            type = AccountType.CASH,
            currencyCode = "VND",
            initialBalance = 0L,
            iconKey = "payments",
            colorHex = 0xFF2E7D32
        ),
        AccountEntity(
            id = 2L,
            name = "BNP Paribas",
            type = AccountType.BANK,
            currencyCode = "EUR",
            initialBalance = 0L,
            iconKey = "account_balance",
            colorHex = 0xFF1565C0
        )
    )

    private val fixedNow = LocalDateTime.of(2026, 12, 9, 11, 0)
    private val zone = ZoneId.of("UTC")

    @Test
    fun parsesRealUserEurNoteSampleCompletelyAndAccurately() {
        val sampleNote = """
            29/10/2026
            Tiền điện thoại: 12.99€

            Tiền đi chợ first week: 24eu

            Mua máy sấy: 10eu

            Đi chợ week 2: 5eu

            Mua máy sấy: 10eu

            Gửi tem: 1.25eu

            Tiền nhà: 405eu

            Mua trứng: 5.07eu

            Mũ: 3.99eu

            Tiền đi chợ: 13eu + 4.9eu

            Đăng kí distribution: 6eu

            Mua quà cho mẹ: 8eu

            Kebab: 9eu

            Mua thuốc cho mng: 72eu
            29/9/2026
            Tiền điện thoại: 13eu

            3/10/2026
            Đi chợ tuần 1: 20eu

            7/10/2026
            Mua chảo: 6.4€ 

            8/10/2026
            Đi chợ tuần 2: 27eu (Có 2 ce + Hùng nợ 27) 

            10/10/2026
            Thùy nợ 33eu
            Tiền nhà: 450eu

            15/10/2026
            Đi chợ tuần 3: 10eu 

            21/10/2026
            Đi ăn trưa: 1eu

            22/10/2026
            Mua điện thoại cho Leonel: 14eu

            23/10/2026
            Đi chợ tuần 4: 18.9( Hùng nợ 18.9) 
            Ngy tôi nợ: 22.8eu

            Mua áo 46eu
            Mua đồ cho ngy 7eu
            Đóng quỹ bóng đá 18eu

            27/10/2026
            Ăn tacos: 5eu
            Reserve phòng: 70eu
            Bảo hiểm nhà: 21eu
        """.trimIndent()

        val result = NoteBulkImportParser.parse(
            rawText = sampleNote,
            categories = categories,
            accounts = accounts,
            defaultCurrency = "VND",
            now = fixedNow,
            zoneId = zone
        )

        assertEquals("EUR", result.dominantCurrency)
        assertEquals(11, result.detectedDateCount)
        assertEquals(0, result.skippedLines.size)
        assertEquals(31, result.entries.size)

        // All 31 entries must be EUR expenses mapped to the EUR wallet
        assertTrue(result.entries.all { it.currencyCode == "EUR" })
        assertTrue(result.entries.all { it.type == TransactionType.EXPENSE })
        assertTrue(result.entries.all { it.suggestedAccount?.id == 2L })

        // Verify key tricky lines individually
        val phoneBill = result.entries[0]
        assertEquals(LocalDate.of(2026, 10, 29), phoneBill.date)
        assertEquals(1299L, phoneBill.amountMinor)
        assertEquals("Nhà ở & Hóa đơn", phoneBill.suggestedCategory?.name)

        // Duplicate "Mua máy sấy: 10eu" on same date flagged on 2nd occurrence only
        val dryer1 = result.entries[2]
        val dryer2 = result.entries[4]
        assertEquals(1000L, dryer1.amountMinor)
        assertFalse(dryer1.isPossibleDuplicate)
        assertEquals(1000L, dryer2.amountMinor)
        assertTrue(dryer2.isPossibleDuplicate)
        assertEquals("Mua sắm", dryer1.suggestedCategory?.name)

        // Additive sum "Tiền đi chợ: 13eu + 4.9eu" -> 17.90 EUR EXPENSE (not flipped to INCOME!)
        val grocerySum = result.entries[9]
        assertEquals(1790L, grocerySum.amountMinor)
        assertEquals(TransactionType.EXPENSE, grocerySum.type)
        assertEquals("Ăn uống", grocerySum.suggestedCategory?.name)

        // Parenthetical with '+' and number: "Đi chợ tuần 2: 27eu (Có 2 ce + Hùng nợ 27)"
        val groceryWeek2 = result.entries[17]
        assertEquals(LocalDate.of(2026, 10, 8), groceryWeek2.date)
        assertEquals(2700L, groceryWeek2.amountMinor)
        assertEquals(TransactionType.EXPENSE, groceryWeek2.type)
        assertEquals("Đi chợ tuần 2 (Có 2 ce + Hùng nợ 27)", groceryWeek2.note)
        assertEquals("Ăn uống", groceryWeek2.suggestedCategory?.name)

        // Unitless decimal + parenthetical: "Đi chợ tuần 4: 18.9( Hùng nợ 18.9)"
        val groceryWeek4 = result.entries[23]
        assertEquals(LocalDate.of(2026, 10, 23), groceryWeek4.date)
        assertEquals(1890L, groceryWeek4.amountMinor)
        assertEquals("EUR", groceryWeek4.currencyCode)
        assertEquals("Đi chợ tuần 4 (Hùng nợ 18.9)", groceryWeek4.note)
        assertEquals("Ăn uống", groceryWeek4.suggestedCategory?.name)

        // Gifts, medicine, sports, housing insurance categories
        assertEquals("Quà tặng & Hiếu hỉ", result.entries[11].suggestedCategory?.name) // Mua quà cho mẹ
        assertEquals("Sức khỏe", result.entries[13].suggestedCategory?.name)           // Mua thuốc cho mng
        assertEquals("Mua sắm", result.entries[22].suggestedCategory?.name)            // Mua điện thoại cho Leonel
        assertEquals("Quà tặng & Hiếu hỉ", result.entries[26].suggestedCategory?.name) // Mua đồ cho ngy
        assertEquals("Sức khỏe", result.entries[27].suggestedCategory?.name)           // Đóng quỹ bóng đá
        assertEquals("Ăn uống", result.entries[28].suggestedCategory?.name)            // Ăn tacos
        assertEquals("Nhà ở & Hóa đơn", result.entries[29].suggestedCategory?.name)    // Reserve phòng
        assertEquals("Nhà ở & Hóa đơn", result.entries[30].suggestedCategory?.name)    // Bảo hiểm nhà

        // Exact grand total across all 31 entries = 1373.30 EUR (137330 cents)
        assertEquals(137330L, result.entries.sumOf { it.amountMinor })
    }

    @Test
    fun parsesVietnameseVndBulletsInlineDatesIncomeAndSkipsPlainNotes() {
        val note = """
            Ghi chú chi tiêu tháng 12
            09/12 ăn sáng bánh mì 25k
            Hôm qua:
            - cà phê 35k
            - grab đi học 28.000đ
            + lương làm thêm 2tr5
            Ghi nhớ: nhớ đóng tiền mạng
        """.trimIndent()

        val result = NoteBulkImportParser.parse(
            rawText = note,
            categories = categories,
            accounts = accounts,
            defaultCurrency = "VND",
            now = fixedNow,
            zoneId = zone
        )

        assertEquals("VND", result.dominantCurrency)
        assertEquals(4, result.entries.size)
        assertEquals(2, result.skippedLines.size)

        assertEquals(LocalDate.of(2026, 12, 9), result.entries[0].date)
        assertEquals(25_000L, result.entries[0].amountMinor)
        assertEquals(TransactionType.EXPENSE, result.entries[0].type)

        assertEquals(LocalDate.of(2026, 12, 8), result.entries[1].date)
        assertEquals(35_000L, result.entries[1].amountMinor)
        assertEquals("Cà phê & Đồ uống", result.entries[1].suggestedCategory?.name)

        assertEquals(28_000L, result.entries[2].amountMinor)
        assertEquals("Di chuyển", result.entries[2].suggestedCategory?.name)

        assertEquals(2_500_000L, result.entries[3].amountMinor)
        assertEquals(TransactionType.INCOME, result.entries[3].type)
        assertEquals("Lương", result.entries[3].suggestedCategory?.name)
    }

    @Test
    fun flagsDuplicateAgainstExistingTransactionHistory() {
        val existingDate = LocalDate.of(2026, 10, 27)
        val existingTx = TransactionEntity(
            id = 99L,
            type = TransactionType.EXPENSE,
            amount = 500L,
            currencyCode = "EUR",
            accountId = 2L,
            categoryId = 1L,
            note = "Ăn tacos",
            transactionTimeMillis = FormatUtils.localDateTimeToMillis(existingDate.atTime(12, 0), zone)
        )
        val history = listOf(
            TransactionDetail(
                transaction = existingTx,
                account = accounts[1],
                toAccount = null,
                category = categories.first(),
                items = emptyList()
            )
        )

        val result = NoteBulkImportParser.parse(
            rawText = "27/10/2026\nĂn tacos: 5eu\nBảo hiểm nhà: 21eu",
            categories = categories,
            accounts = accounts,
            history = history,
            defaultCurrency = "EUR",
            now = fixedNow,
            zoneId = zone
        )

        assertEquals(2, result.entries.size)
        assertTrue(result.entries[0].isPossibleDuplicate)
        assertFalse(result.entries[1].isPossibleDuplicate)
    }
}
