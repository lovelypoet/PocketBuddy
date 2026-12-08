package com.pocketbuddy.android.features.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.InsightSeverity
import com.pocketbuddy.android.domain.MonthlySpendForecast
import com.pocketbuddy.android.domain.RecurringBillForecast
import com.pocketbuddy.android.domain.SmartInsight
import com.pocketbuddy.android.domain.SmartInsightsSnapshot

@Composable
fun SmartInsightsCard(
    snapshot: SmartInsightsSnapshot,
    baseCurrency: String,
    onInsightCategoryClick: (Long) -> Unit,
    onOpenActivity: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (snapshot.isEmpty) return

    PocketCard(modifier = modifier.fillMaxWidth()) {
        // Card Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = tr("Phân tích thông minh", "Smart insights"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = tr("Trên thiết bị", "On-device"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // 1. Month-End Spend Forecast Strip
        snapshot.forecast?.let { forecast ->
            Spacer(modifier = Modifier.height(12.dp))
            ForecastSummaryStrip(
                forecast = forecast,
                baseCurrency = baseCurrency
            )
        }

        // 2. Actionable Insights List
        if (snapshot.insights.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.insights.forEach { insight ->
                    val clickHandler: (() -> Unit)? = when {
                        insight.categoryId != null -> ({ onInsightCategoryClick(insight.categoryId) })
                        insight.id.startsWith("dup_") -> onOpenActivity
                        else -> null
                    }
                    InsightRowItem(
                        insight = insight,
                        onClick = clickHandler
                    )
                }
            }
        }

        // 3. Upcoming Recurring Bills Radar
        if (snapshot.upcomingBills.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventRepeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tr("Hóa đơn định kỳ sắp tới", "Upcoming recurring bills"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = CurrencyConverter.formatMoney(snapshot.upcomingBillsTotalBaseMinor, baseCurrency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                snapshot.upcomingBills.forEach { bill ->
                    RecurringBillRow(bill = bill)
                }
            }
        }
    }
}

@Composable
private fun ForecastSummaryStrip(
    forecast: MonthlySpendForecast,
    baseCurrency: String
) {
    val financeColors = LocalFinanceColors.current
    val alreadyOver = forecast.hasBudget && forecast.currentSpentMinor >= forecast.totalBudgetMinor
    // Calm Nordic fintech tone: warm neutral surface + restrained terracotta/amber indicator (never jarring bright red box)
    val accentBg = when {
        forecast.isProjectedOverBudget -> Color(0xFFFAF6F0)
        forecast.hasBudget -> financeColors.incomeContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val statusColor = when {
        alreadyOver -> Color(0xFFB45309)
        forecast.isProjectedOverBudget -> Color(0xFFB45309)
        forecast.hasBudget -> financeColors.income
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accentBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (forecast.isProjectedOverBudget) Color(0xFFE7D6BE) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Dự báo chi cuối tháng", "Month-end spend forecast"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = tr(
                            "Ngày ${forecast.elapsedDays}/${forecast.totalDaysInMonth}",
                            "Day ${forecast.elapsedDays}/${forecast.totalDaysInMonth}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = "~${CurrencyConverter.formatMoney(forecast.projectedMonthEndMinor, baseCurrency)}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Explicit transparent calculation basis (spent so far / elapsed days / budget)
            val spentFmt = CurrencyConverter.formatMoney(forecast.currentSpentMinor, baseCurrency)
            val basisText = if (forecast.hasBudget) {
                val budgetFmt = CurrencyConverter.formatMoney(forecast.totalBudgetMinor, baseCurrency)
                tr(
                    "Đã chi $spentFmt trong ${forecast.elapsedDays} ngày · Hạn mức $budgetFmt",
                    "Spent $spentFmt in ${forecast.elapsedDays}d · Budget $budgetFmt"
                )
            } else {
                tr(
                    "Tính từ $spentFmt đã chi trong ${forecast.elapsedDays} ngày đầu tháng",
                    "Based on $spentFmt spent over the first ${forecast.elapsedDays} days"
                )
            }
            Text(
                text = basisText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (forecast.hasBudget) {
                val ratio = (forecast.currentSpentMinor.toFloat() / forecast.totalBudgetMinor.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { ratio },
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                val deltaText = when {
                    alreadyOver -> {
                        val overNowFmt = CurrencyConverter.formatMoney(
                            forecast.currentSpentMinor - forecast.totalBudgetMinor,
                            baseCurrency
                        )
                        tr(
                            "Đã vượt hạn mức $overNowFmt · cần hãm tốc độ chi",
                            "Already $overNowFmt over budget · slow spending pace"
                        )
                    }
                    forecast.isProjectedOverBudget -> {
                        val overFmt = CurrencyConverter.formatMoney(forecast.projectedDeltaVsBudget, baseCurrency)
                        val breachSuffix = forecast.projectedBreachDay?.let { day ->
                            tr(" · chạm mức ngày $day", " · hits limit day $day")
                        }.orEmpty()
                        tr("Dự kiến vượt ~$overFmt$breachSuffix", "Projected ~$overFmt over$breachSuffix")
                    }
                    else -> {
                        val underFmt = CurrencyConverter.formatMoney(-forecast.projectedDeltaVsBudget, baseCurrency)
                        tr("Đúng quỹ đạo · dự kiến dư ~$underFmt", "On track · projected ~$underFmt under")
                    }
                }
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
        }
    }
}

@Composable
private fun InsightRowItem(
    insight: SmartInsight,
    onClick: (() -> Unit)?
) {
    val financeColors = LocalFinanceColors.current
    val (icon, iconTint, chipBg) = when (insight.severity) {
        InsightSeverity.WARNING -> Triple(
            Icons.Rounded.WarningAmber,
            Color(0xFFB45309),
            Color(0xFFFEF3C7)
        )
        InsightSeverity.POSITIVE -> Triple(
            Icons.Rounded.CheckCircle,
            financeColors.income,
            financeColors.incomeContainer
        )
        InsightSeverity.INFO -> Triple(
            Icons.Rounded.Info,
            financeColors.transfer,
            financeColors.transferContainer
        )
    }

    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(chipBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = insight.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onClick != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = tr("Xem chi tiết", "View details"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun RecurringBillRow(bill: RecurringBillForecast) {
    val dueLabel = when (bill.daysUntilDue) {
        0 -> tr("Hôm nay", "Today")
        1 -> tr("Ngày mai", "Tomorrow")
        else -> tr("Còn ${bill.daysUntilDue} ngày", "In ${bill.daysUntilDue}d")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bill.merchantLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(dueLabel)
                    bill.categoryName?.let { append(" · $it") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = CurrencyConverter.formatMoney(bill.averageAmountMinor, bill.currencyCode),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
