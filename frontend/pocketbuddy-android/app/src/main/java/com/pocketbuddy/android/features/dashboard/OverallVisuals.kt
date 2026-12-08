package com.pocketbuddy.android.features.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.TransactionRow
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.DailyCashflow
import com.pocketbuddy.android.domain.model.OverallPeriodMode
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverallPeriodHeader(
    mode: OverallPeriodMode,
    periodLabel: String,
    isCalendarExpanded: Boolean,
    onModeChange: (OverallPeriodMode) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(OverallPeriodMode.WEEK, OverallPeriodMode.MONTH)
            modes.forEachIndexed { idx, periodMode ->
                SegmentedButton(
                    selected = mode == periodMode,
                    onClick = { onModeChange(periodMode) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                ) {
                    Text(
                        text = if (periodMode == OverallPeriodMode.WEEK) tr("Theo tuần", "Weekly") else tr("Theo tháng", "Monthly"),
                        maxLines = 1
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalFinanceColors.current.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = tr("Kỳ trước", "Previous period")
                    )
                }

                val centerClickable = if (mode == OverallPeriodMode.MONTH) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleCalendar)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                } else {
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                }

                Row(
                    modifier = centerClickable,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (mode == OverallPeriodMode.MONTH) Icons.Rounded.CalendarMonth else Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (mode == OverallPeriodMode.MONTH) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isCalendarExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isCalendarExpanded) tr("Thu gọn lịch", "Collapse calendar") else tr("Mở lịch tháng", "Expand calendar"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = tr("Kỳ sau", "Next period")
                    )
                }
            }
        }
    }
}

@Composable
fun MonthlyCashflowCalendar(
    yearMonth: YearMonth,
    baseCurrency: String = "VND",
    dailyCashflows: Map<LocalDate, DailyCashflow>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current
    val today = LocalDate.now()
    val firstDay = yearMonth.atDay(1)
    val daysInMonth = yearMonth.lengthOfMonth()
    // Monday = 1 -> 0 leading blanks; Sunday = 7 -> 6 leading blanks
    val leadingBlanks = firstDay.dayOfWeek.value - 1
    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
    val rows = totalCells / 7
    val weekdayLabels = DayOfWeek.entries.map { FormatUtils.shortWeekday(it, lang) }

    PocketCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr(
                    "Lịch dòng tiền ${FormatUtils.formatYearMonth(yearMonth, lang)}",
                    "Cashflow · ${FormatUtils.formatYearMonth(yearMonth, lang)}"
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = financeColors.income, label = tr("Thu", "In"))
                LegendDot(color = financeColors.expense, label = tr("Chi", "Out"))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Weekday header row
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayLabels.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (idx >= 5) financeColors.expense.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = row * 7 + col
                        val dayOfMonth = cellIndex - leadingBlanks + 1
                        if (dayOfMonth !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(54.dp))
                        } else {
                            val date = yearMonth.atDay(dayOfMonth)
                            val flow = dailyCashflows[date]
                            val isSelected = selectedDate == date
                            val isToday = date == today

                            CalendarDayCell(
                                dayOfMonth = dayOfMonth,
                                baseCurrency = baseCurrency,
                                flow = flow,
                                isSelected = isSelected,
                                isToday = isToday,
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = tr(
                "Chạm vào bất kỳ ngày nào để truy vấn chi tiết giao dịch của ngày đó.",
                "Tap any day to inspect its transactions."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CalendarDayCell(
    dayOfMonth: Int,
    baseCurrency: String,
    flow: DailyCashflow?,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current
    val shape = RoundedCornerShape(11.dp)

    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        flow?.hasActivity == true -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    val borderMod = when {
        isSelected -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
        isToday -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
        else -> Modifier
    }

    Column(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .background(bgColor)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = dayOfMonth.toString(),
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            color = when {
                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )

        if (flow != null) {
            if (flow.totalIncome > 0L) {
                Text(
                    text = "+${CurrencyConverter.formatCalendarMoney(flow.totalIncome, baseCurrency, lang)}",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = financeColors.income,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
            if (flow.totalExpense > 0L) {
                Text(
                    text = "-${CurrencyConverter.formatCalendarMoney(flow.totalExpense, baseCurrency, lang)}",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = financeColors.expense,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
            if (flow.totalIncome == 0L && flow.totalExpense == 0L && flow.transactionCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(financeColors.transfer)
                )
            }
        }
    }
}

@Composable
fun WeeklySpendingBarChart(
    weekStart: LocalDate,
    baseCurrency: String = "VND",
    dailyCashflows: Map<LocalDate, DailyCashflow>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current
    val today = LocalDate.now()
    val days = (0L..6L).map { weekStart.plusDays(it) }
    val maxExpense = days.maxOfOrNull { dailyCashflows[it]?.totalExpense ?: 0L }?.coerceAtLeast(1L) ?: 1L

    PocketCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("Chi tiêu 7 ngày trong tuần", "7-day spending"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            LegendDot(color = financeColors.income, label = tr("Có thu", "Income"))
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            days.forEach { date ->
                val flow = dailyCashflows[date]
                val expense = flow?.totalExpense ?: 0L
                val hasIncome = (flow?.totalIncome ?: 0L) > 0L
                val isSelected = selectedDate == date
                val isToday = date == today
                val barHeightDp = if (expense <= 0L) 4.dp else ((expense.toFloat() / maxExpense.toFloat()) * 78f).coerceAtLeast(10f).dp
                val colShape = RoundedCornerShape(12.dp)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(colShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                            else Color.Transparent
                        )
                        .then(
                            if (isSelected) Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary, colShape)
                            else Modifier
                        )
                        .clickable { onSelectDate(date) }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier.height(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (expense > 0L) {
                            Text(
                                text = CurrencyConverter.formatCalendarMoney(expense, baseCurrency, lang),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else financeColors.expense,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(82.dp)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (hasIncome) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(financeColors.income)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .width(20.dp)
                                    .height(barHeightDp)
                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(
                                        when {
                                            expense <= 0L -> MaterialTheme.colorScheme.surfaceVariant
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            else -> financeColors.expense.copy(alpha = 0.85f)
                                        }
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = FormatUtils.shortWeekday(date.dayOfWeek, lang),
                        fontSize = 11.sp,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else if (isToday) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = date.dayOfMonth.toString(),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SelectedDayTransactionsPanel(
    date: LocalDate,
    baseCurrency: String = "VND",
    exchangeRatesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd,
    transactions: List<TransactionDetail>,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    onAddForDate: (LocalDate) -> Unit,
    onSelectTransaction: (TransactionDetail) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current
    val dayIncome = transactions
        .filter { it.transaction.type == TransactionType.INCOME }
        .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, baseCurrency, exchangeRatesToVnd) }
    val dayExpense = transactions
        .filter { it.transaction.type == TransactionType.EXPENSE }
        .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, baseCurrency, exchangeRatesToVnd) }

    PocketCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = FormatUtils.formatDayGroupHeader(date, lang = lang),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Thu", "In") + " +${CurrencyConverter.formatCompactMoney(dayIncome, baseCurrency, lang)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = financeColors.income
                    )
                    Text(
                        text = tr("Chi", "Out") + " -${CurrencyConverter.formatCompactMoney(dayExpense, baseCurrency, lang)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = financeColors.expense
                    )
                }
            }

            FilledTonalButton(
                onClick = { onAddForDate(date) },
                modifier = Modifier.height(36.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text(tr("Thêm", "Add"), style = MaterialTheme.typography.labelMedium)
            }

            if (showCloseButton) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Đóng chi tiết ngày", "Close day details"))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (transactions.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = tr(
                    "Không có giao dịch nào trong ngày ${FormatUtils.formatShortDate(date)}.",
                    "No transactions on ${FormatUtils.formatShortDate(date)}."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            transactions.forEachIndexed { idx, detail ->
                TransactionRow(
                    detail = detail,
                    onClick = { onSelectTransaction(detail) }
                )
                if (idx < transactions.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
