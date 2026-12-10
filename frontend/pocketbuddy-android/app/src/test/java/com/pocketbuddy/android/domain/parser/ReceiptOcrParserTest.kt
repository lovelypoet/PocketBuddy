package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptOcrParserTest {

    private val categories: List<CategoryEntity> = SeedData.defaultCategories.mapIndexed { idx, cat ->
        cat.copy(id = (idx + 1).toLong())
    }
    private val accounts: List<AccountEntity> = listOf(
        AccountEntity(id = 1, name = "Tiền mặt", type = AccountType.CASH, currencyCode = "VND"),
        AccountEntity(id = 2, name = "BNP Paribas", type = AccountType.BANK, currencyCode = "EUR"),
        AccountEntity(id = 3, name = "US Dollar Card", type = AccountType.CREDIT_CARD, currencyCode = "USD")
    )

    @Test
    fun `parses Vietnamese WinMart 2D bounding-box receipt with split line items and filters change`() {
        val result = ReceiptOcrParser.parse(
            lines = ReceiptOcrParser.sampleWinMartVndLines,
            categories = categories,
            accounts = accounts
        )

        assertEquals("VND", result.currencyCode)
        assertEquals(185_000L, result.totalAmountMinor)
        assertEquals(LocalDate.of(2026, 12, 8), result.transactionDate)
        assertNotNull(result.merchantName)
        assertTrue(result.merchantName!!.contains("Winmart", ignoreCase = true))
        assertEquals("Tiền mặt", result.suggestedAccount?.name)
        assertEquals("Mua sắm", result.suggestedCategory?.name)

        // Should extract exactly 4 real items and exclude TONG CONG / Tien khach dua / Tien thua
        assertEquals(4, result.items.size)
        assertEquals(36_000L, result.items[0].unitPriceMinor)
        assertEquals(89_000L, result.items[1].unitPriceMinor)
        assertEquals(22_000L, result.items[2].unitPriceMinor)
        assertEquals(38_000L, result.items[3].unitPriceMinor)
        assertTrue(result.items[3].name.startsWith("2× "))
        assertEquals(185_000L, result.items.sumOf { it.unitPriceMinor })
    }

    @Test
    fun `parses French Carrefour EUR receipt with comma decimals and auto-matches EUR wallet`() {
        val result = ReceiptOcrParser.parse(
            lines = ReceiptOcrParser.sampleCarrefourEurLines,
            categories = categories,
            accounts = accounts
        )

        assertEquals("EUR", result.currencyCode)
        assertEquals(1_100L, result.totalAmountMinor)
        assertEquals(LocalDate.of(2026, 12, 8), result.transactionDate)
        assertEquals("BNP Paribas", result.suggestedAccount?.name)
        assertEquals("Mua sắm", result.suggestedCategory?.name)

        // Should extract 4 real items and exclude TOTAL TTC, TVA 5.5%, CB SANS CONTACT
        assertEquals(4, result.items.size)
        assertEquals(140L, result.items[0].unitPriceMinor)
        assertEquals(185L, result.items[1].unitPriceMinor)
        assertEquals(350L, result.items[2].unitPriceMinor)
        assertEquals(425L, result.items[3].unitPriceMinor)
        assertEquals(1_100L, result.items.sumOf { it.unitPriceMinor })
    }

    @Test
    fun `parses US coffee receipt when total is on next line below label and excludes subtotal and tax`() {
        val usdLines = listOf(
            OcrTextLine("STARBUCKS COFFEE #412", 80, 30, 620, 68),
            OcrTextLine("2026-12-07", 40, 80, 260, 110),
            OcrTextLine("Iced Oat Latte", 40, 140, 400, 170),
            OcrTextLine("$5.75", 610, 142, 720, 172),
            OcrTextLine("Butter Croissant", 40, 190, 420, 220),
            OcrTextLine("$4.25", 610, 191, 720, 221),
            OcrTextLine("Subtotal", 40, 250, 260, 280),
            OcrTextLine("$10.00", 600, 252, 720, 282),
            OcrTextLine("Tax", 40, 295, 160, 325),
            OcrTextLine("$0.88", 615, 297, 720, 327),
            OcrTextLine("GRAND TOTAL", 40, 350, 310, 384),
            OcrTextLine("$10.88", 590, 395, 720, 430)
        )

        val result = ReceiptOcrParser.parse(
            lines = usdLines,
            categories = categories,
            accounts = accounts
        )

        assertEquals("USD", result.currencyCode)
        assertEquals(1_088L, result.totalAmountMinor)
        assertEquals(LocalDate.of(2026, 12, 7), result.transactionDate)
        assertEquals("US Dollar Card", result.suggestedAccount?.name)
        assertEquals("Cà phê & Đồ uống", result.suggestedCategory?.name)
        assertEquals(2, result.items.size)
        assertEquals(575L, result.items[0].unitPriceMinor)
        assertEquals(425L, result.items[1].unitPriceMinor)
    }

    @Test
    fun `parses Italian Esselunga receipt without letting CONTANTI beat TOTALE COMPLESSIVO or IVA filter OLIVA`() {
        val result = ReceiptOcrParser.parse(
            lines = ReceiptOcrParser.sampleEsselungaItLines,
            categories = categories,
            accounts = accounts
        )

        assertEquals("EUR", result.currencyCode)
        assertEquals(1_435L, result.totalAmountMinor)
        assertEquals(TotalDetectionMethod.KEYWORD_MATCH, result.totalMethod)
        assertEquals(LocalDate.of(2026, 12, 9), result.transactionDate)
        assertEquals("BNP Paribas", result.suggestedAccount?.name)
        assertEquals(4, result.items.size)
        assertTrue(result.items[0].name.contains("Oliva", ignoreCase = true))
        assertEquals(1_435L, result.items.sumOf { it.unitPriceMinor })
    }

    @Test
    fun `Tier 3 Smart Max-Amount rescues blurry keyword-less receipt while excluding cash tendered and change`() {
        val blurryItalianReceipt = listOf(
            OcrTextLine("TRATTORIA ROMA", 140, 30, 580, 68),
            OcrTextLine("09/12/2026 20:10", 40, 82, 340, 108),
            OcrTextLine("Espresso", 40, 140, 260, 168),
            OcrTextLine("2,50 €", 620, 142, 740, 170),
            // Smudged TOTAL keyword — Tier 1 cannot match "T0T#L", and other items were unreadable
            OcrTextLine("T0T#L", 40, 260, 210, 304),
            OcrTextLine("14,35 €", 570, 262, 740, 306),
            // Cash tendered is larger (20,00) but MUST be ignored by Smart Max-Amount
            OcrTextLine("CONTANTI", 40, 326, 240, 354),
            OcrTextLine("20,00 €", 600, 328, 740, 356),
            OcrTextLine("RESTO", 40, 370, 200, 398),
            OcrTextLine("5,65 €", 620, 372, 740, 400),
            OcrTextLine("P.IVA 01255720169", 40, 420, 420, 446)
        )

        val result = ReceiptOcrParser.parse(
            lines = blurryItalianReceipt,
            categories = categories,
            accounts = accounts
        )

        assertEquals("EUR", result.currencyCode)
        assertEquals(1_435L, result.totalAmountMinor)
        assertEquals(TotalDetectionMethod.SMART_MAX_AMOUNT, result.totalMethod)
    }

    @Test
    fun `handles empty OCR input gracefully without throwing`() {
        val result = ReceiptOcrParser.parse(
            lines = emptyList(),
            categories = categories,
            accounts = accounts,
            defaultCurrency = "VND"
        )
        assertEquals("VND", result.currencyCode)
        assertEquals(0, result.items.size)
        assertEquals(false, result.hasExtractedData)
    }
}
