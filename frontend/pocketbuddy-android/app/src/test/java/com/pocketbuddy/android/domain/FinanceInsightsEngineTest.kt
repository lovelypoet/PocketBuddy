package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.BudgetEntity
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.repository.local.SeedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

class FinanceInsightsEngineTest {

    private val categories: List<CategoryEntity> = SeedData.defaultCategories.mapIndexed { idx, cat ->
        cat.copy(id = (idx + 1).toLong())
    }
    private val vndWallet = AccountEntity(id = 1L, name = "Tiền mặt", type = AccountType.CASH, currencyCode = "VND")
    private val bankWallet = AccountEntity(id = 2L, name = "Vietcombank", type = AccountType.BANK, currencyCode = "VND")

    private fun cat(name: String): CategoryEntity = categories.first { it.name == name }

    private fun makeTx(
        id: Long,
        date: LocalDate,
        hour: Int = 12,
        minute: Int = 0,
        amount: Long,
        catName: String? = "Ăn uống",
        merchant: String? = null,
        note: String? = null,
        type: TransactionType = TransactionType.EXPENSE,
        account: AccountEntity = vndWallet,
        currency: String = "VND"
    ): TransactionDetail {
        val category = catName?.let { cat(it) }
        val millis = FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, LocalTime.of(hour, minute)))
        return TransactionDetail(
            transaction = TransactionEntity(
                id = id,
                type = type,
                amount = amount,
                currencyCode = currency,
                accountId = account.id,
                toAccountId = if (type == TransactionType.TRANSFER) bankWallet.id else null,
                categoryId = category?.id,
                merchantName = merchant,
                note = note,
                transactionTimeMillis = millis
            ),
            account = account,
            toAccount = if (type == TransactionType.TRANSFER) bankWallet else null,
            category = category
        )
    }

    @Test
    fun `computes month-end spend forecast and breach day while strictly excluding transfers`() {
        val today = LocalDate.of(2026, 12, 10)
        val foodCat = cat("Ăn uống")
        val txs = listOf(
            // 1,000,000 VND spent across first 10 days -> daily rate 100k/day -> projected ~3,100,000 VND
            makeTx(1, LocalDate.of(2026, 12, 2), amount = 500_000L, catName = "Ăn uống", note = "Siêu thị"),
            makeTx(2, LocalDate.of(2026, 12, 6), amount = 500_000L, catName = "Ăn uống", note = "Ăn tối cuối tuần"),
            // Massive transfer MUST be ignored!
            makeTx(3, LocalDate.of(2026, 12, 5), amount = 50_000_000L, catName = null, note = "Chuyển sang bank", type = TransactionType.TRANSFER)
        )
        val budgets = listOf(
            BudgetProgress(
                budget = BudgetEntity(id = 1L, categoryId = foodCat.id, yearMonth = "2026-12", limitAmount = 2_000_000L),
                category = foodCat,
                spentAmount = 1_000_000L
            )
        )

        val snapshot = FinanceInsightsEngine.compute(
            allTransactions = txs,
            selectedMonth = YearMonth.of(2026, 12),
            monthBudgets = budgets,
            baseCurrency = "VND",
            ratesToVnd = SupportedCurrencies.defaultRatesToVnd,
            lang = AppLanguage.EN,
            today = today
        )

        val forecast = snapshot.forecast
        assertNotNull(forecast)
        assertEquals(1_000_000L, forecast!!.currentSpentMinor)
        assertTrue("Forecast should project above 2M budget", forecast.isProjectedOverBudget)
        assertEquals(20, forecast.projectedBreachDay)
        assertTrue(snapshot.insights.any { it.id.startsWith("forecast_cat_") && it.severity == InsightSeverity.WARNING })
    }

    @Test
    fun `detects category spike anomaly and 15-minute duplicate expense`() {
        val today = LocalDate.of(2026, 12, 12)
        val txs = listOf(
            // Previous month Coffee baseline: 200,000 VND
            makeTx(1, LocalDate.of(2026, 11, 10), amount = 200_000L, catName = "Cà phê & Đồ uống", note = "Highlands"),
            // Current month Coffee: 400,000 VND (+100% spike!) + duplicate 65k within 5 mins
            makeTx(2, LocalDate.of(2026, 12, 5), amount = 270_000L, catName = "Cà phê & Đồ uống", note = "Starbucks"),
            makeTx(3, LocalDate.of(2026, 12, 11), hour = 9, minute = 10, amount = 65_000L, catName = "Cà phê & Đồ uống", note = "Phúc Long"),
            makeTx(4, LocalDate.of(2026, 12, 11), hour = 9, minute = 15, amount = 65_000L, catName = "Cà phê & Đồ uống", note = "Phúc Long")
        )

        val snapshot = FinanceInsightsEngine.compute(
            allTransactions = txs,
            selectedMonth = YearMonth.of(2026, 12),
            monthBudgets = emptyList(),
            baseCurrency = "VND",
            ratesToVnd = SupportedCurrencies.defaultRatesToVnd,
            lang = AppLanguage.VI,
            today = today
        )

        assertTrue("Expected category spike insight", snapshot.insights.any { it.id.startsWith("spike_cat_") })
        assertTrue("Expected duplicate expense warning", snapshot.insights.any { it.id.startsWith("dup_") })
    }

    @Test
    fun `detects upcoming monthly recurring bills within 21 days`() {
        val today = LocalDate.of(2026, 12, 10)
        val txs = listOf(
            makeTx(1, LocalDate.of(2026, 9, 15), amount = 260_000L, catName = "Nhà ở & Hóa đơn", merchant = "Netflix"),
            makeTx(2, LocalDate.of(2026, 10, 15), amount = 260_000L, catName = "Nhà ở & Hóa đơn", merchant = "Netflix"),
            makeTx(3, LocalDate.of(2026, 11, 15), amount = 260_000L, catName = "Nhà ở & Hóa đơn", merchant = "Netflix"),
            // One-off purchase should NOT appear in recurring radar
            makeTx(4, LocalDate.of(2026, 11, 20), amount = 500_000L, catName = "Mua sắm", merchant = "Uniqlo")
        )

        val snapshot = FinanceInsightsEngine.compute(
            allTransactions = txs,
            selectedMonth = YearMonth.of(2026, 12),
            monthBudgets = emptyList(),
            baseCurrency = "VND",
            ratesToVnd = SupportedCurrencies.defaultRatesToVnd,
            lang = AppLanguage.EN,
            today = today
        )

        assertEquals(1, snapshot.upcomingBills.size)
        val netflix = snapshot.upcomingBills.first()
        assertEquals("Netflix", netflix.merchantLabel)
        assertEquals(260_000L, netflix.averageAmountMinor)
        assertTrue("Expected due within 3..7 days, got ${netflix.daysUntilDue}", netflix.daysUntilDue in 3..7)
        assertEquals(260_000L, snapshot.upcomingBillsTotalBaseMinor)
    }

    @Test
    fun `sparse weekday-only spending uses transparent linear pace and ceil breach day`() {
        val today = LocalDate.of(2026, 12, 8) // Tuesday, 8/31 days elapsed
        val shopCat = cat("Mua sắm")
        val txs = listOf(
            makeTx(1, today, amount = 185_000L, catName = "Mua sắm", merchant = "WinMart+"),
            makeTx(2, today, amount = 110_000L, catName = "Ăn uống", note = "Phở bò")
        )
        val budgets = listOf(
            BudgetProgress(
                budget = BudgetEntity(id = 1L, categoryId = shopCat.id, yearMonth = "2026-12", limitAmount = 250_000L),
                category = shopCat,
                spentAmount = 185_000L
            )
        )

        val snapshot = FinanceInsightsEngine.compute(
            allTransactions = txs,
            selectedMonth = YearMonth.of(2026, 12),
            monthBudgets = budgets,
            baseCurrency = "VND",
            ratesToVnd = SupportedCurrencies.defaultRatesToVnd,
            lang = AppLanguage.EN,
            today = today
        )

        // 295,000 / 8 * 31 = 1,143,125 -> rounded to nearest 1,000 = 1,143,000
        assertEquals(1_143_000L, snapshot.forecast?.projectedMonthEndMinor)
        // Shopping: 250,000 / (185,000 / 8) = 10.81 -> ceil = day 11
        val catWarning = snapshot.insights.first { it.id.startsWith("forecast_cat_") }
        assertTrue("Expected day 11 in '${catWarning.title}'", catWarning.title.contains("day 11"))
    }
}
