package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptSplitCalculatorTest {

    @Test
    fun `unpacks 2x quantity prefix cleanly and recalculates bill when editing quantity`() {
        val parsed = listOf(
            ParsedReceiptItem("Sữa tươi 1L", 36_000L),
            ParsedReceiptItem("2× Bánh mì sandwich", 38_000L)
        )
        val editable = ReceiptSplitCalculator.fromParsedItems(parsed)

        assertEquals(2, editable.size)
        assertEquals(1, editable[0].quantity)
        assertEquals("Bánh mì sandwich", editable[1].name)
        assertEquals(2, editable[1].quantity)
        assertEquals(19_000L, editable[1].unitPriceMinor)
        assertEquals(38_000L, editable[1].lineTotalMinor)

        // Decrease sandwich qty from 2 to 1
        val updated = editable.mapIndexed { idx, it -> if (idx == 1) it.copy(quantity = 1) else it }
        val summary = ReceiptSplitCalculator.calculate(
            items = updated,
            baseBillTotalMinor = 74_000L,
            initialItemsSumMinor = 74_000L,
            mode = ReceiptSplitMode.EVEN,
            groupSize = 1,
            saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY,
            currencyCode = "VND",
            lang = AppLanguage.VI
        )
        assertEquals(55_000L, summary.billTotalMinor)
        assertEquals(55_000L, summary.finalSaveAmountMinor)
        assertFalse(summary.isSplitActive)
        assertNull(summary.generatedNote)
    }

    @Test
    fun `even split across 3 people supports both My Share Only and I Paid Full Bill debt memo`() {
        val items = listOf(
            EditableReceiptItem("1", "Pizza", unitPriceMinor = 1_800L, quantity = 1),
            EditableReceiptItem("2", "Pasta", unitPriceMinor = 1_200L, quantity = 1)
        )

        val myShareSummary = ReceiptSplitCalculator.calculate(
            items = items,
            baseBillTotalMinor = 3_000L,
            initialItemsSumMinor = 3_000L,
            mode = ReceiptSplitMode.EVEN,
            groupSize = 3,
            saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY,
            currencyCode = "EUR",
            lang = AppLanguage.VI
        )
        assertEquals(3_000L, myShareSummary.billTotalMinor)
        assertEquals(1_000L, myShareSummary.myShareMinor)
        assertEquals(2_000L, myShareSummary.othersOweMinor)
        assertEquals(1_000L, myShareSummary.finalSaveAmountMinor)
        assertTrue(myShareSummary.isSplitActive)
        assertTrue(myShareSummary.generatedNote!!.contains("chia 3 người"))

        val paidFullSummary = ReceiptSplitCalculator.calculate(
            items = items,
            baseBillTotalMinor = 3_000L,
            initialItemsSumMinor = 3_000L,
            mode = ReceiptSplitMode.EVEN,
            groupSize = 3,
            saveMode = ReceiptSplitSaveMode.I_PAID_FULL_BILL,
            currencyCode = "EUR",
            lang = AppLanguage.VI
        )
        assertEquals(3_000L, paidFullSummary.finalSaveAmountMinor)
        assertTrue(paidFullSummary.generatedNote!!.contains("Trả hộ cả bill"))
        assertTrue(paidFullSummary.generatedNote!!.contains("Nhóm nợ"))
    }

    @Test
    fun `itemized split handles unticked items and per-item division accurately`() {
        // Esselunga receipt: 6.50 + 1.45 + 4.20 + 2.20 = 14.35 EUR
        val items = listOf(
            EditableReceiptItem("1", "Dầu ô-liu", unitPriceMinor = 650L, quantity = 1, included = true, sharedBy = 2),   // 3.25
            EditableReceiptItem("2", "Nước suối", unitPriceMinor = 145L, quantity = 1, included = true, sharedBy = 1),   // 1.45
            EditableReceiptItem("3", "Prosciutto", unitPriceMinor = 420L, quantity = 1, included = false, sharedBy = 1), // 0.00 (other person)
            EditableReceiptItem("4", "Mì Ý Barilla", unitPriceMinor = 220L, quantity = 1, included = true, sharedBy = 2) // 1.10
        )

        val summary = ReceiptSplitCalculator.calculate(
            items = items,
            baseBillTotalMinor = 1_435L,
            initialItemsSumMinor = 1_435L,
            mode = ReceiptSplitMode.ITEMIZED,
            groupSize = 2,
            saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY,
            currencyCode = "EUR",
            lang = AppLanguage.VI
        )

        assertEquals(1_435L, summary.billTotalMinor)
        assertEquals(580L, summary.myShareMinor)
        assertEquals(855L, summary.othersOweMinor)
        assertEquals(580L, summary.finalSaveAmountMinor)
        assertTrue(summary.isSplitActive)
        assertNotNull(summary.generatedNote)

        val base = ReceiptParseResult(
            merchantName = "Esselunga Milano",
            currencyCode = "EUR",
            totalAmountMinor = 1_435L,
            transactionDate = null,
            items = emptyList(),
            suggestedCategory = null,
            suggestedAccount = null,
            rawLineCount = 10
        )
        val applied = ReceiptSplitCalculator.buildAppliedResult(
            baseResult = base,
            items = items,
            summary = summary,
            mode = ReceiptSplitMode.ITEMIZED,
            saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY,
            groupSize = 2
        )
        assertEquals(580L, applied.totalAmountMinor)
        assertEquals(3, applied.items.size)
        assertEquals("Dầu ô-liu (÷2)", applied.items[0].name)
        assertEquals(325L, applied.items[0].unitPriceMinor)
    }

    @Test
    fun `itemized split proportionally allocates extra tax and supports total-only even split`() {
        // US Starbucks: items $10.00 + tax $0.88 = $10.88; I take only the $5.00 item (50%) -> $5.44
        val items = listOf(
            EditableReceiptItem("1", "Latte", unitPriceMinor = 500L, quantity = 1, included = true, sharedBy = 1),
            EditableReceiptItem("2", "Croissant", unitPriceMinor = 500L, quantity = 1, included = false, sharedBy = 1)
        )
        val taxSummary = ReceiptSplitCalculator.calculate(
            items = items,
            baseBillTotalMinor = 1_088L,
            initialItemsSumMinor = 1_000L,
            mode = ReceiptSplitMode.ITEMIZED,
            groupSize = 2,
            saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY,
            currencyCode = "USD",
            lang = AppLanguage.EN
        )
        assertEquals(1_088L, taxSummary.billTotalMinor)
        assertEquals(544L, taxSummary.myShareMinor)
        assertEquals(544L, taxSummary.othersOweMinor)

        // Total-only receipt (0 items extracted) split across 4 people
        val totalOnly = ReceiptSplitCalculator.calculate(
            items = emptyList(),
            baseBillTotalMinor = 200_000L,
            initialItemsSumMinor = 0L,
            mode = ReceiptSplitMode.EVEN,
            groupSize = 4,
            saveMode = ReceiptSplitSaveMode.I_PAID_FULL_BILL,
            currencyCode = "VND",
            lang = AppLanguage.VI
        )
        assertEquals(200_000L, totalOnly.billTotalMinor)
        assertEquals(50_000L, totalOnly.myShareMinor)
        assertEquals(150_000L, totalOnly.othersOweMinor)
        assertEquals(200_000L, totalOnly.finalSaveAmountMinor)
    }
}
