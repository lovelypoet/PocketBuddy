package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VietnameseBankNotificationParserTest {

    @Test
    fun `parses all supported VN and international bank sample notifications accurately`() {
        val expected = mapOf(
            "vcb" to Triple(TransactionType.EXPENSE, 55_000L, "VND"),
            "tcb" to Triple(TransactionType.EXPENSE, 65_000L, "VND"),
            "mb" to Triple(TransactionType.EXPENSE, 120_000L, "VND"),
            "bidv" to Triple(TransactionType.EXPENSE, 85_000L, "VND"),
            "vietinbank" to Triple(TransactionType.INCOME, 15_000_000L, "VND"),
            "acb" to Triple(TransactionType.EXPENSE, 95_000L, "VND"),
            "tpbank" to Triple(TransactionType.EXPENSE, 45_000L, "VND"),
            "vpbank" to Triple(TransactionType.EXPENSE, 150_000L, "VND"),
            "momo" to Triple(TransactionType.EXPENSE, 49_000L, "VND"),
            "zalopay" to Triple(TransactionType.INCOME, 250_000L, "VND"),
            "shb" to Triple(TransactionType.EXPENSE, 75_000L, "VND"),
            "bnp" to Triple(TransactionType.EXPENSE, 1_250L, "EUR"),
            "revolut" to Triple(TransactionType.EXPENSE, 840L, "EUR"),
            "wise" to Triple(TransactionType.EXPENSE, 1_990L, "EUR")
        )

        for (bank in SupportedVietnameseBanks.banks) {
            val result = VietnameseBankNotificationParser.parse(
                packageName = bank.packageNames.first(),
                title = bank.sampleTitle,
                body = bank.sampleBody
            )
            assertTrue("Expected Parsed for ${bank.displayName}, got $result", result is BankParseResult.Parsed)
            val parsed = result as BankParseResult.Parsed
            val (expType, expAmount, expCurrency) = expected.getValue(bank.id)
            assertEquals("Wrong type for ${bank.displayName}", expType, parsed.type)
            assertEquals("Wrong amount for ${bank.displayName}", expAmount, parsed.amount)
            assertEquals("Wrong currency for ${bank.displayName}", expCurrency, parsed.currencyCode)
            assertTrue("Empty merchant/note for ${bank.displayName}", parsed.merchantOrNote.isNotBlank())
        }
    }

    @Test
    fun `never confuses remaining balance with transaction amount`() {
        val result = VietnameseBankNotificationParser.parse(
            packageName = "com.VCB",
            title = "Biến động số dư",
            body = "SD TK 1012345678 -55,000 VND luc 07-12-2026. SD 12,450,000 VND. Ref MBVCB. AN PHO"
        ) as BankParseResult.Parsed

        assertEquals(55_000L, result.amount)
        assertEquals(TransactionType.EXPENSE, result.type)
    }

    @Test
    fun `blocks marketing and promotional notifications with amounts`() {
        val result = VietnameseBankNotificationParser.parse(
            packageName = "vn.com.techcombank.bb.app",
            title = "Ưu đãi đặc biệt",
            body = "Hoàn ngay 500,000 VND khi mở thẻ tín dụng mới trong tháng 12! Khám phá ngay."
        )

        assertTrue("Expected promo to be ignored, got $result", result is BankParseResult.Ignored)
    }

    @Test
    fun `blocks OTP and security notifications`() {
        val result = VietnameseBankNotificationParser.parse(
            packageName = "com.mbmobile",
            title = "Smart OTP",
            body = "Ma OTP xac thuc giao dich 1,200,000 VND la 847291. Khong chia se ma nay."
        )

        assertTrue("Expected OTP to be ignored, got $result", result is BankParseResult.Ignored)
    }

    @Test
    fun `ignores unsupported non-banking app packages`() {
        val result = VietnameseBankNotificationParser.parse(
            packageName = "com.zing.zalo",
            title = "Tin nhắn mới",
            body = "Nay ăn hết -50,000 VND nhé"
        )

        assertTrue(result is BankParseResult.Ignored)
    }

    @Test
    fun `produces deterministic dedup hash for duplicate notifications`() {
        val first = VietnameseBankNotificationParser.parse(
            packageName = "com.mbmobile",
            title = "Biến động số dư",
            body = "TK 098xxx|GD: -120,000VND|SD: 4,850,000VND|ND: WINMART"
        ) as BankParseResult.Parsed

        val second = VietnameseBankNotificationParser.parse(
            packageName = "com.mbmobile",
            title = "Biến động số dư",
            body = "TK 098xxx|GD: -120,000VND|SD: 4,850,000VND|ND: WINMART"
        ) as BankParseResult.Parsed

        assertEquals(first.dedupHash, second.dedupHash)
    }
}
