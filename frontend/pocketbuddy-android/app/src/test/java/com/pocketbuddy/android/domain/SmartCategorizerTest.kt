package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.VietnameseQuickAddParser
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SmartCategorizerTest {

    private val categories: List<CategoryEntity> = SeedData.defaultCategories.mapIndexed { idx, cat ->
        cat.copy(id = (idx + 1).toLong())
    }
    private val accounts: List<AccountEntity> = listOf(
        AccountEntity(id = 1, name = "Tiền mặt", type = AccountType.CASH, currencyCode = "VND"),
        AccountEntity(id = 2, name = "BNP Paribas", type = AccountType.BANK, currencyCode = "EUR")
    )

    private fun cat(name: String): CategoryEntity = categories.first { it.name == name }

    private fun txDetail(
        id: Long,
        catName: String,
        note: String,
        merchant: String? = null,
        type: TransactionType = TransactionType.EXPENSE
    ): TransactionDetail {
        val category = cat(catName)
        return TransactionDetail(
            transaction = TransactionEntity(
                id = id,
                type = type,
                amount = 45_000L,
                currencyCode = "VND",
                accountId = 1L,
                categoryId = category.id,
                merchantName = merchant,
                note = note,
                transactionTimeMillis = 1_700_000_000_000L + id * 1_000L
            ),
            account = accounts.first(),
            toAccount = null,
            category = category
        )
    }

    @Test
    fun `naive bayes learns custom local merchants not in built-in dictionary`() {
        val history = listOf(
            txDetail(1, "Ăn uống", "Cơm trưa Cantin USTH", merchant = "Cantin USTH"),
            txDetail(2, "Ăn uống", "Bữa trưa Cantin USTH", merchant = "Cantin USTH"),
            txDetail(3, "Ăn uống", "Cantin USTH suất đặc biệt", merchant = "Cantin USTH"),
            txDetail(4, "Giáo dục", "In tài liệu A3 thư viện", merchant = "Tiệm photo cổng sau"),
            txDetail(5, "Giáo dục", "Đóng gáy báo cáo USTH", merchant = "Tiệm photo cổng sau")
        )

        val parsed = VietnameseQuickAddParser.parse(
            input = "Cantin USTH 38k",
            categories = categories,
            accounts = accounts,
            history = history,
            now = LocalDateTime.of(2026, 12, 8, 12, 0),
            zoneId = ZoneId.of("Asia/Ho_Chi_Minh")
        )

        assertEquals(38_000L, parsed.amount)
        assertEquals("Ăn uống", parsed.suggestedCategory?.name)
    }

    @Test
    fun `naive bayes returns null when training set is too small or completely ambiguous`() {
        val tinyHistory = listOf(txDetail(1, "Ăn uống", "Cantin USTH"))
        assertNull(
            OnDeviceNaiveBayesCategorizer.predictCategory(
                normalizedText = "cantin usth",
                type = TransactionType.EXPENSE,
                categories = categories,
                history = tinyHistory
            )
        )

        // Exact 50/50 tie between two categories -> confidence margin < MIN_LOG_MARGIN -> null fallback
        val tiedHistory = listOf(
            txDetail(1, "Ăn uống", "Omega Plaza"),
            txDetail(2, "Mua sắm", "Omega Plaza")
        )
        assertNull(
            OnDeviceNaiveBayesCategorizer.predictCategory(
                normalizedText = "omega plaza",
                type = TransactionType.EXPENSE,
                categories = categories,
                history = tiedHistory
            )
        )
    }

    @Test
    fun `normalizes spoken Vietnamese monetary phrases accurately`() {
        assertEquals(
            "phở bò 55k",
            SpokenAmountNormalizer.normalizeSpokenText("phở bò năm mươi lăm nghìn")
        )
        assertEquals(
            "mua áo 250k",
            SpokenAmountNormalizer.normalizeSpokenText("mua áo hai trăm năm mươi nghìn")
        )
        assertEquals(
            "cơm trưa 205k",
            SpokenAmountNormalizer.normalizeSpokenText("cơm trưa hai trăm linh năm nghìn")
        )
        assertEquals(
            "tiền nhà 1.5tr",
            SpokenAmountNormalizer.normalizeSpokenText("tiền nhà một triệu rưỡi")
        )
        assertEquals(
            "mua giày 1tr 200k",
            SpokenAmountNormalizer.normalizeSpokenText("mua giày một triệu hai trăm nghìn")
        )

        val parsedVoice = VietnameseQuickAddParser.parse(
            input = "phở bò năm mươi lăm nghìn",
            categories = categories,
            accounts = accounts,
            source = TransactionSource.VOICE,
            now = LocalDateTime.of(2026, 12, 8, 12, 0),
            zoneId = ZoneId.of("Asia/Ho_Chi_Minh")
        )
        assertEquals(55_000L, parsedVoice.amount)
        assertEquals("Ăn uống", parsedVoice.suggestedCategory?.name)
        assertEquals(TransactionSource.VOICE, parsedVoice.source)
    }

    @Test
    fun `normalizes spoken English decimals and currencies for voice quick add`() {
        assertEquals(
            "coffee 4.5 eur",
            SpokenAmountNormalizer.normalizeSpokenText("coffee four point five euros")
        )
        assertEquals(
            "lunch 12 usd",
            SpokenAmountNormalizer.normalizeSpokenText("lunch twelve dollars")
        )
        assertEquals(
            "dinner 25 eur",
            SpokenAmountNormalizer.normalizeSpokenText("dinner twenty five euros")
        )

        val parsedVoiceEn = VietnameseQuickAddParser.parse(
            input = "coffee four point five euros",
            categories = categories,
            accounts = accounts,
            source = TransactionSource.VOICE,
            now = LocalDateTime.of(2026, 12, 8, 9, 0),
            zoneId = ZoneId.of("Europe/Paris")
        )
        assertEquals(450L, parsedVoiceEn.amount)
        assertEquals("EUR", parsedVoiceEn.currencyCode)
        assertEquals("BNP Paribas", parsedVoiceEn.suggestedAccount?.name)
        assertEquals("Cà phê & Đồ uống", parsedVoiceEn.suggestedCategory?.name)
    }
}
