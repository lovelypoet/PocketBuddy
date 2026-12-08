package com.pocketbuddy.android.features.overall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.PocketCream
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import com.pocketbuddy.android.components.DonutSpendingChart
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SmartInsightsSnapshot
import com.pocketbuddy.android.domain.model.OverallPeriodMode
import com.pocketbuddy.android.domain.model.PeriodSummary
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.features.dashboard.MonthlyCashflowCalendar
import com.pocketbuddy.android.features.dashboard.OverallPeriodHeader
import com.pocketbuddy.android.features.dashboard.SelectedDayTransactionsPanel
import com.pocketbuddy.android.features.dashboard.SmartInsightsCard
import com.pocketbuddy.android.features.dashboard.WeeklySpendingBarChart
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun OverallScreen(
    periodMode: OverallPeriodMode,
    baseCurrency: String,
    exchangeRatesToVnd: Map<String, Double>,
    selectedMonth: YearMonth,
    selectedWeekStart: LocalDate,
    selectedCalendarDate: LocalDate?,
    selectedDayTransactions: List<TransactionDetail>,
    overallSummary: PeriodSummary,
    smartInsights: SmartInsightsSnapshot = SmartInsightsSnapshot(null, emptyList(), emptyList(), 0L),
    onPeriodModeChange: (OverallPeriodMode) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectCalendarDate: (LocalDate?) -> Unit,
    onAddTransactionForDate: (LocalDate) -> Unit,
    onOpenCategoryTransactions: (Long) -> Unit,
    onOpenAllTransactions: () -> Unit = {},
    onSelectTransaction: (TransactionDetail) -> Unit,
    modifier: Modifier = Modifier
) {
    // Dedicated Overall screen starts with Month Calendar open and collapsible via tapping the Month pill
    val lang = LocalAppLanguage.current
    var isCalendarExpanded by rememberSaveable { mutableStateOf(true) }
    val periodUnitLabel = if (periodMode == OverallPeriodMode.WEEK) tr("tuần", "week") else tr("tháng", "month")
    val localizedPeriodLabel = when (periodMode) {
        OverallPeriodMode.MONTH -> FormatUtils.formatYearMonth(selectedMonth, lang)
        OverallPeriodMode.WEEK -> FormatUtils.formatWeekRange(selectedWeekStart)
    }
    val totalTxCount = overallSummary.dailyCashflows.values.sumOf { it.transactionCount }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Period Switcher [Theo tuần | Theo tháng] + Tappable Month/Week Bar
        item(key = "overall_period_header") {
            OverallPeriodHeader(
                mode = periodMode,
                periodLabel = localizedPeriodLabel,
                isCalendarExpanded = isCalendarExpanded,
                onModeChange = onPeriodModeChange,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod,
                onToggleCalendar = {
                    val next = !isCalendarExpanded
                    isCalendarExpanded = next
                    if (!next) onSelectCalendarDate(null)
                }
            )
        }

        // 2. Period Cashflow Summary Hero Card
        item(key = "overall_summary_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = PocketForest
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Dòng tiền ròng ($periodUnitLabel)", "Net cash flow this $periodUnitLabel"),
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketSage.copy(alpha = 0.85f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = tr(
                                    "$totalTxCount giao dịch",
                                    if (totalTxCount == 1) "1 transaction" else "$totalTxCount transactions"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PocketCream,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    val netColor = when {
                        overallSummary.netFlow > 0L -> Color(0xFF86EFAC)
                        overallSummary.netFlow < 0L -> Color(0xFFFDA4AF)
                        else -> PocketCream
                    }
                    Text(
                        text = CurrencyConverter.formatMoney(overallSummary.netFlow, baseCurrency, showSign = true),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = netColor
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OverallFlowPill(
                            label = tr("Tổng thu", "Total income"),
                            amount = "+${CurrencyConverter.formatMoney(overallSummary.totalIncome, baseCurrency)}",
                            isIncome = true,
                            modifier = Modifier.weight(1f)
                        )
                        OverallFlowPill(
                            label = tr("Tổng chi", "Total spent"),
                            amount = "-${CurrencyConverter.formatMoney(overallSummary.totalExpense, baseCurrency)}",
                            isIncome = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3A. Month Mode -> Interactive Cashflow Calendar + Per-day SQL Drill-down
        if (periodMode == OverallPeriodMode.MONTH && isCalendarExpanded) {
            item(key = "overall_month_calendar") {
                MonthlyCashflowCalendar(
                    yearMonth = selectedMonth,
                    baseCurrency = baseCurrency,
                    dailyCashflows = overallSummary.dailyCashflows,
                    selectedDate = selectedCalendarDate,
                    onSelectDate = { date -> onSelectCalendarDate(date) }
                )
            }

            if (selectedCalendarDate != null) {
                item(key = "overall_month_day_panel") {
                    SelectedDayTransactionsPanel(
                        date = selectedCalendarDate,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        transactions = selectedDayTransactions,
                        showCloseButton = true,
                        onClose = { onSelectCalendarDate(null) },
                        onAddForDate = onAddTransactionForDate,
                        onSelectTransaction = onSelectTransaction
                    )
                }
            }
        }

        // 3B. Week Mode -> Interactive 7-Day Bar Chart + Per-day SQL Drill-down
        if (periodMode == OverallPeriodMode.WEEK) {
            item(key = "overall_week_chart") {
                WeeklySpendingBarChart(
                    weekStart = selectedWeekStart,
                    baseCurrency = baseCurrency,
                    dailyCashflows = overallSummary.dailyCashflows,
                    selectedDate = selectedCalendarDate,
                    onSelectDate = { date -> onSelectCalendarDate(date) }
                )
            }

            val weekSelectedDate = selectedCalendarDate ?: selectedWeekStart
            item(key = "overall_week_day_panel") {
                SelectedDayTransactionsPanel(
                    date = weekSelectedDate,
                    baseCurrency = baseCurrency,
                    exchangeRatesToVnd = exchangeRatesToVnd,
                    transactions = selectedDayTransactions,
                    showCloseButton = false,
                    onClose = {},
                    onAddForDate = onAddTransactionForDate,
                    onSelectTransaction = onSelectTransaction
                )
            }
        }

        // 4. Category Breakdown Donut Card
        item(key = "overall_donut_chart") {
            PocketCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Cơ cấu chi tiêu theo danh mục", "Spending by category"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (overallSummary.categoryBreakdown.isNotEmpty()) {
                        Text(
                            text = tr("Chạm để lọc", "Tap to filter"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                DonutSpendingChart(
                    breakdown = overallSummary.categoryBreakdown,
                    totalExpense = overallSummary.totalExpense,
                    baseCurrency = baseCurrency,
                    onCategoryClick = onOpenCategoryTransactions
                )
            }
        }

        // 5. On-Device Smart Insights, Month-End Forecast & Recurring Bill Radar
        if (!smartInsights.isEmpty) {
            item(key = "overall_smart_insights") {
                SmartInsightsCard(
                    snapshot = smartInsights,
                    baseCurrency = baseCurrency,
                    onInsightCategoryClick = onOpenCategoryTransactions,
                    onOpenActivity = onOpenAllTransactions
                )
            }
        }
    }
}

@Composable
private fun OverallFlowPill(
    label: String,
    amount: String,
    isIncome: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.10f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isIncome) Color(0xFF4ADE80).copy(alpha = 0.22f) else Color(0xFFFB7185).copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = if (isIncome) Color(0xFF86EFAC) else Color(0xFFFDA4AF),
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = PocketSage.copy(alpha = 0.85f),
                    maxLines = 1
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PocketCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
