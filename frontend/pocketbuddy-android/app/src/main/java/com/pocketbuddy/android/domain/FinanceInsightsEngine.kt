package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class InsightSeverity {
    POSITIVE,
    INFO,
    WARNING
}

data class SmartInsight(
    val id: String,
    val title: String,
    val body: String,
    val severity: InsightSeverity,
    val categoryId: Long? = null
)

data class MonthlySpendForecast(
    val currentSpentMinor: Long,
    val projectedMonthEndMinor: Long,
    val totalBudgetMinor: Long,
    val projectedDeltaVsBudget: Long,
    val projectedBreachDay: Int?,
    val elapsedDays: Int,
    val totalDaysInMonth: Int
) {
    val hasBudget: Boolean get() = totalBudgetMinor > 0L
    val isProjectedOverBudget: Boolean get() = hasBudget && projectedMonthEndMinor > totalBudgetMinor
}

data class RecurringBillForecast(
    val merchantLabel: String,
    val averageAmountMinor: Long,
    val currencyCode: String,
    val nextExpectedDate: LocalDate,
    val daysUntilDue: Int,
    val occurrences: Int,
    val categoryName: String?
)

data class SmartInsightsSnapshot(
    val forecast: MonthlySpendForecast?,
    val insights: List<SmartInsight>,
    val upcomingBills: List<RecurringBillForecast>,
    val upcomingBillsTotalBaseMinor: Long
) {
    val isEmpty: Boolean
        get() = forecast == null && insights.isEmpty() && upcomingBills.isEmpty()
}

/**
 * 100% On-Device, Zero-Cost Deterministic Financial Intelligence Engine.
 * Computes:
 * 1) End-of-month spending forecast (weekday vs weekend weighted projection) + budget breach day
 * 2) Category spending spike anomaly detection vs prior baseline
 * 3) Duplicate expense detector (same wallet & amount within 15 minutes)
 * 4) Recurring / subscription bill radar (monthly repeating merchant/amount cadence)
 *
 * Strictly ignores TRANSFER transactions so internal wallet moves never distort spending intelligence.
 */
object FinanceInsightsEngine {

    fun compute(
        allTransactions: List<TransactionDetail>,
        selectedMonth: YearMonth,
        monthBudgets: List<BudgetProgress>,
        baseCurrency: String,
        ratesToVnd: Map<String, Double>,
        lang: AppLanguage,
        today: LocalDate = LocalDate.now()
    ): SmartInsightsSnapshot {
        val expenses = allTransactions.filter { it.transaction.type == TransactionType.EXPENSE }
        if (expenses.isEmpty()) {
            return SmartInsightsSnapshot(null, emptyList(), emptyList(), 0L)
        }

        val currentMonth = YearMonth.from(today)
        val isCurrentMonth = selectedMonth == currentMonth

        val monthExpenses = expenses.filter {
            YearMonth.from(FormatUtils.toLocalDate(it.transaction.transactionTimeMillis)) == selectedMonth
        }

        // 1. Month-End Spend Forecast (for current month with >= 1 expense)
        val forecast = if (isCurrentMonth && monthExpenses.isNotEmpty()) {
            computeMonthEndForecast(
                monthExpenses = monthExpenses,
                selectedMonth = selectedMonth,
                totalBudgetMinor = monthBudgets.sumOf { it.budget.limitAmount },
                baseCurrency = baseCurrency,
                ratesToVnd = ratesToVnd,
                today = today
            )
        } else null

        val insights = mutableListOf<SmartInsight>()

        // 1b. Category-level budget breach forecast
        if (isCurrentMonth && monthBudgets.isNotEmpty()) {
            val elapsed = today.dayOfMonth.coerceAtLeast(1)
            val totalDays = selectedMonth.lengthOfMonth()
            val atRisk = monthBudgets
                .filter { it.budget.limitAmount > 0L && it.spentAmount > 0L }
                .mapNotNull { bp ->
                    val projected = ((bp.spentAmount.toDouble() / elapsed.toDouble()) * totalDays).roundToLong()
                    val overBy = projected - bp.budget.limitAmount
                    if (overBy > 0L) {
                        val dailyRate = bp.spentAmount.toDouble() / elapsed.toDouble()
                        val breachDay = ceil(bp.budget.limitAmount.toDouble() / dailyRate).toInt().coerceIn(elapsed, totalDays)
                        Triple(bp, projected, breachDay)
                    } else null
                }
                .maxByOrNull { (bp, projected, _) -> projected - bp.budget.limitAmount }

            if (atRisk != null) {
                val (bp, projected, breachDay) = atRisk
                val roundedProjected = roundEstimateForCurrency(projected, baseCurrency)
                val roundedOver = roundEstimateForCurrency((roundedProjected - bp.budget.limitAmount).coerceAtLeast(0L), baseCurrency)
                val catName = LocalizedNames.categoryName(bp.category.name, lang)
                val projFmt = CurrencyConverter.formatMoney(roundedProjected, baseCurrency)
                val overFmt = CurrencyConverter.formatMoney(roundedOver, baseCurrency)
                val alreadyOver = bp.spentAmount >= bp.budget.limitAmount
                insights += SmartInsight(
                    id = "forecast_cat_${bp.category.id}",
                    title = if (alreadyOver) {
                        lang.tr("$catName đã vượt hạn mức tháng", "$catName is over monthly budget")
                    } else {
                        lang.tr("$catName dự kiến chạm mức ngày $breachDay", "$catName may hit limit on day $breachDay")
                    },
                    body = lang.tr(
                        "Nhịp hiện tại dự báo cuối tháng ~$projFmt (vượt ~$overFmt).",
                        "Current pace projects ~$projFmt by month-end (~$overFmt over)."
                    ),
                    severity = InsightSeverity.WARNING,
                    categoryId = bp.category.id
                )
            }
        }

        // 2. Category Spike Anomaly vs Previous Month(s) Baseline
        val spike = detectCategorySpike(
            allExpenses = expenses,
            selectedMonth = selectedMonth,
            baseCurrency = baseCurrency,
            ratesToVnd = ratesToVnd,
            lang = lang
        )
        if (spike != null) {
            insights += spike
        }

        // 3. Potential Duplicate Expense Guard (last 7 days, same wallet + exact amount within 15 mins)
        val duplicate = detectRecentDuplicate(
            allExpenses = expenses,
            lang = lang,
            today = today
        )
        if (duplicate != null) {
            insights += duplicate
        }

        // 4. Positive reinforcement when under pace and no warnings
        if (forecast != null && forecast.hasBudget && !forecast.isProjectedOverBudget && insights.none { it.severity == InsightSeverity.WARNING }) {
            val savedFmt = CurrencyConverter.formatMoney(forecast.totalBudgetMinor - forecast.projectedMonthEndMinor, baseCurrency)
            insights += SmartInsight(
                id = "positive_budget_track",
                title = lang.tr("Chi tiêu đang đi đúng quỹ đạo", "Spending pace looks healthy"),
                body = lang.tr(
                    "Nếu giữ nhịp này, cuối tháng bạn sẽ tiết kiệm được ~$savedFmt so với tổng ngân sách.",
                    "At this pace, you're set to finish ~$savedFmt under your total monthly budgets."
                ),
                severity = InsightSeverity.POSITIVE
            )
        }

        // 5. Recurring / Subscription Bill Radar
        val upcomingBills = detectRecurringBills(
            allExpenses = expenses,
            lang = lang,
            today = today
        )
        val upcomingTotalBase = upcomingBills.sumOf { bill ->
            CurrencyConverter.convert(bill.averageAmountMinor, bill.currencyCode, baseCurrency, ratesToVnd)
        }

        return SmartInsightsSnapshot(
            forecast = forecast,
            insights = insights.take(3),
            upcomingBills = upcomingBills.take(4),
            upcomingBillsTotalBaseMinor = upcomingTotalBase
        )
    }

    private fun computeMonthEndForecast(
        monthExpenses: List<TransactionDetail>,
        selectedMonth: YearMonth,
        totalBudgetMinor: Long,
        baseCurrency: String,
        ratesToVnd: Map<String, Double>,
        today: LocalDate
    ): MonthlySpendForecast {
        val elapsedDays = today.dayOfMonth.coerceAtLeast(1)
        val totalDays = selectedMonth.lengthOfMonth()
        val remainingDays = (totalDays - elapsedDays).coerceAtLeast(0)

        var totalSpent = 0L
        var weekdaySpent = 0L
        var weekendSpent = 0L

        for (detail in monthExpenses) {
            val tx = detail.transaction
            val converted = CurrencyConverter.convert(tx.amount, tx.currencyCode, baseCurrency, ratesToVnd)
            totalSpent += converted
            val dow = FormatUtils.toLocalDate(tx.transactionTimeMillis).dayOfWeek
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                weekendSpent += converted
            } else {
                weekdaySpent += converted
            }
        }

        // Use weekday/weekend weighted pace only when both buckets have observed spending;
        // otherwise fall back to transparent linear pace (totalSpent / elapsedDays * totalDays).
        val projectedRemaining = if (elapsedDays >= 7 && remainingDays > 0 && weekdaySpent > 0L && weekendSpent > 0L) {
            var elapsedWeekdays = 0
            var elapsedWeekends = 0
            for (d in 1..elapsedDays) {
                val dow = selectedMonth.atDay(d).dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) elapsedWeekends++ else elapsedWeekdays++
            }
            var remWeekdays = 0
            var remWeekends = 0
            for (d in (elapsedDays + 1)..totalDays) {
                val dow = selectedMonth.atDay(d).dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) remWeekends++ else remWeekdays++
            }
            val avgWeekday = if (elapsedWeekdays > 0) weekdaySpent.toDouble() / elapsedWeekdays else 0.0
            val avgWeekend = if (elapsedWeekends > 0) weekendSpent.toDouble() / elapsedWeekends else avgWeekday
            (avgWeekday * remWeekdays + avgWeekend * remWeekends).roundToLong()
        } else {
            val avgDaily = totalSpent.toDouble() / elapsedDays.toDouble()
            (avgDaily * remainingDays).roundToLong()
        }

        val projectedTotal = roundEstimateForCurrency(totalSpent + projectedRemaining, baseCurrency)
        val breachDay = if (totalBudgetMinor > 0L && projectedTotal > totalBudgetMinor && totalSpent > 0L) {
            if (totalSpent >= totalBudgetMinor) {
                null
            } else {
                val dailyRate = totalSpent.toDouble() / elapsedDays.toDouble()
                ceil(totalBudgetMinor.toDouble() / dailyRate).toInt().coerceIn(elapsedDays + 1, totalDays)
            }
        } else null

        return MonthlySpendForecast(
            currentSpentMinor = totalSpent,
            projectedMonthEndMinor = projectedTotal,
            totalBudgetMinor = totalBudgetMinor,
            projectedDeltaVsBudget = if (totalBudgetMinor > 0L) projectedTotal - totalBudgetMinor else 0L,
            projectedBreachDay = breachDay,
            elapsedDays = elapsedDays,
            totalDaysInMonth = totalDays
        )
    }

    private fun roundEstimateForCurrency(amountMinor: Long, currencyCode: String): Long {
        if (!currencyCode.equals("VND", ignoreCase = true) || amountMinor < 10_000L) return amountMinor
        return ((amountMinor + 500L) / 1_000L) * 1_000L
    }

    private fun detectCategorySpike(
        allExpenses: List<TransactionDetail>,
        selectedMonth: YearMonth,
        baseCurrency: String,
        ratesToVnd: Map<String, Double>,
        lang: AppLanguage
    ): SmartInsight? {
        val prevMonths = setOf(selectedMonth.minusMonths(1), selectedMonth.minusMonths(2), selectedMonth.minusMonths(3))

        val curByCat = HashMap<Long, Long>()
        val prevByCatMonth = HashMap<Long, MutableMap<YearMonth, Long>>()
        val catNames = HashMap<Long, String>()

        for (detail in allExpenses) {
            val tx = detail.transaction
            val cat = detail.category ?: continue
            val ym = YearMonth.from(FormatUtils.toLocalDate(tx.transactionTimeMillis))
            val amt = CurrencyConverter.convert(tx.amount, tx.currencyCode, baseCurrency, ratesToVnd)
            catNames[cat.id] = cat.name
            if (ym == selectedMonth) {
                curByCat[cat.id] = (curByCat[cat.id] ?: 0L) + amt
            } else if (ym in prevMonths) {
                val byM = prevByCatMonth.getOrPut(cat.id) { HashMap() }
                byM[ym] = (byM[ym] ?: 0L) + amt
            }
        }

        var topCatId: Long? = null
        var topPct = 0
        var topCur = 0L
        var topAvg = 0L

        for ((catId, curTotal) in curByCat) {
            val histMap = prevByCatMonth[catId] ?: continue
            if (histMap.isEmpty()) continue
            val avgPrev = histMap.values.sum() / histMap.size
            if (avgPrev <= 0L) continue
            val pctIncrease = (((curTotal - avgPrev).toDouble() / avgPrev.toDouble()) * 100.0).roundToInt()
            if (pctIncrease >= 35 && pctIncrease > topPct) {
                topCatId = catId
                topPct = pctIncrease
                topCur = curTotal
                topAvg = avgPrev
            }
        }

        val winnerId = topCatId ?: return null
        val displayCat = LocalizedNames.categoryName(catNames[winnerId].orEmpty(), lang)
        val curFmt = CurrencyConverter.formatMoney(topCur, baseCurrency)
        val avgFmt = CurrencyConverter.formatMoney(topAvg, baseCurrency)

        return SmartInsight(
            id = "spike_cat_$winnerId",
            title = lang.tr(
                "$displayCat tăng +$topPct% so với mức thường",
                "$displayCat is up +$topPct% vs your usual pace"
            ),
            body = lang.tr(
                "Kỳ này đã chi $curFmt so với trung bình $avgFmt các tháng trước.",
                "You've spent $curFmt this month compared to a $avgFmt monthly average."
            ),
            severity = InsightSeverity.WARNING,
            categoryId = winnerId
        )
    }

    private fun detectRecentDuplicate(
        allExpenses: List<TransactionDetail>,
        lang: AppLanguage,
        today: LocalDate
    ): SmartInsight? {
        val cutoff = today.minusDays(7)
        val recent = allExpenses
            .filter { !FormatUtils.toLocalDate(it.transaction.transactionTimeMillis).isBefore(cutoff) }
            .sortedByDescending { it.transaction.transactionTimeMillis }

        for (i in 0 until recent.lastIndex) {
            val a = recent[i].transaction
            val b = recent[i + 1].transaction
            val timeDiffMs = abs(a.transactionTimeMillis - b.transactionTimeMillis)
            if (timeDiffMs <= 15 * 60 * 1000L && a.amount == b.amount && a.accountId == b.accountId && a.currencyCode == b.currencyCode) {
                val amtFmt = CurrencyConverter.formatMoney(a.amount, a.currencyCode)
                val label = a.note?.takeIf { it.isNotBlank() } ?: a.merchantName?.takeIf { it.isNotBlank() } ?: amtFmt
                return SmartInsight(
                    id = "dup_${a.id}_${b.id}",
                    title = lang.tr("Nghi ngờ giao dịch bị ghi trùng", "Possible duplicate expense"),
                    body = lang.tr(
                        "2 khoản giống nhau ($amtFmt · $label) trong 15 phút · Chạm để so sánh ở tab Giao dịch.",
                        "2 identical entries ($amtFmt · $label) within 15 min · Tap to review in Activity."
                    ),
                    severity = InsightSeverity.INFO
                )
            }
        }
        return null
    }

    private fun detectRecurringBills(
        allExpenses: List<TransactionDetail>,
        lang: AppLanguage,
        today: LocalDate
    ): List<RecurringBillForecast> {
        // Group by normalized merchant/note + currency
        val groups = allExpenses.groupBy { detail ->
            val rawLabel = detail.transaction.merchantName?.takeIf { it.isNotBlank() }
                ?: detail.transaction.note?.takeIf { it.isNotBlank() }
                ?: return@groupBy ""
            val norm = FormatUtils.normalizeVietnamese(rawLabel)
            if (norm.length < 3) "" else "$norm|${detail.transaction.currencyCode}"
        }.filterKeys { it.isNotBlank() }

        val forecasts = mutableListOf<RecurringBillForecast>()

        for ((_, list) in groups) {
            val sorted = list.sortedBy { it.transaction.transactionTimeMillis }
            if (sorted.size < 2) continue

            // Check distinct months and consistent monthly interval (~24..37 days) + amount within ±18%
            val dates = sorted.map { FormatUtils.toLocalDate(it.transaction.transactionTimeMillis) }
            val distinctMonths = dates.map { YearMonth.from(it) }.distinct()
            if (distinctMonths.size < 2) continue

            val intervals = (1 until dates.size).map { ChronoUnit.DAYS.between(dates[it - 1], dates[it]) }
            val monthlyIntervals = intervals.filter { it in 24L..37L }
            if (monthlyIntervals.isEmpty()) continue

            val amounts = sorted.map { it.transaction.amount }
            val avgAmount = amounts.sum() / amounts.size
            if (avgAmount <= 0L) continue
            val isConsistentAmount = amounts.all { abs(it - avgAmount).toDouble() / avgAmount.toDouble() <= 0.18 }
            if (!isConsistentAmount) continue

            val avgCadenceDays = monthlyIntervals.average().roundToLong().coerceIn(28L, 31L)
            var nextDue = dates.last().plusDays(avgCadenceDays)
            // Roll forward if slightly overdue within the current cycle
            while (nextDue.isBefore(today)) {
                nextDue = nextDue.plusDays(avgCadenceDays)
            }
            val daysUntil = ChronoUnit.DAYS.between(today, nextDue).toInt()
            if (daysUntil in 0..21) {
                val latest = sorted.last()
                val displayMerchant = latest.transaction.merchantName?.takeIf { it.isNotBlank() }
                    ?: latest.transaction.note?.takeIf { it.isNotBlank() }
                    ?: "Recurring"
                forecasts += RecurringBillForecast(
                    merchantLabel = displayMerchant,
                    averageAmountMinor = avgAmount,
                    currencyCode = latest.transaction.currencyCode,
                    nextExpectedDate = nextDue,
                    daysUntilDue = daysUntil,
                    occurrences = sorted.size,
                    categoryName = latest.category?.let { LocalizedNames.categoryName(it.name, lang) }
                )
            }
        }

        return forecasts.sortedBy { it.daysUntilDue }
    }
}
