package com.pocketbuddy.android.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.CategorySpending
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import kotlin.math.roundToInt
import java.time.YearMonth

@Composable
fun PocketCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
        ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, financeColors.cardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun CategoryBadge(
    iconKey: String?,
    colorHex: Long,
    size: Dp = 42.dp
) {
    val tint = Color(colorHex)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = IconRegistry.resolve(iconKey),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun MonthSelectorBar(
    yearMonth: YearMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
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
                    contentDescription = tr("Tháng trước", "Previous month")
                )
            }
            Text(
                text = FormatUtils.formatYearMonth(yearMonth, lang),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = tr("Tháng sau", "Next month")
                )
            }
        }
    }
}

@Composable
fun DonutSpendingChart(
    breakdown: List<CategorySpending>,
    totalExpense: Long,
    baseCurrency: String = "VND",
    onCategoryClick: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(124.dp)) {
                val strokeWidth = 18.dp.toPx()
                val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                if (breakdown.isEmpty() || totalExpense <= 0L) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                } else if (breakdown.size == 1) {
                    drawArc(
                        color = Color(breakdown[0].category.colorHex),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                } else {
                    var startAngle = -90f
                    breakdown.forEach { slice ->
                        val sweep = (slice.percentage * 360f).coerceAtLeast(2f)
                        drawArc(
                            color = Color(slice.category.colorHex),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            style = stroke
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = tr("Tổng chi", "Total spent"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyConverter.formatCompactMoney(totalExpense, baseCurrency, LocalAppLanguage.current),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (breakdown.isEmpty()) {
                Text(
                    text = tr("Chưa có khoản chi nào trong kỳ này.", "No spending in this period yet."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Consistent rounded percentages that always sum to 100% when all categories fit
                val visible = breakdown.take(4)
                val roundedPcts = visible.map { (it.percentage * 100f).roundToInt() }.toMutableList()
                if (breakdown.size <= 4 && roundedPcts.isNotEmpty()) {
                    val diff = 100 - roundedPcts.sum()
                    if (diff != 0) {
                        val maxIdx = roundedPcts.indices.maxByOrNull { roundedPcts[it] } ?: 0
                        roundedPcts[maxIdx] = (roundedPcts[maxIdx] + diff).coerceAtLeast(1)
                    }
                }
                visible.forEachIndexed { idx, item ->
                    val rowMod = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (onCategoryClick != null) Modifier.clickable { onCategoryClick(item.category.id) }
                            else Modifier
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.category.colorHex))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedCategoryName(item.category.name),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${roundedPcts[idx]}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionRow(
    detail: TransactionDetail,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tx = detail.transaction
    val financeColors = LocalFinanceColors.current

    val (iconKey, badgeColor, titleText, subtitleAccount) = when (tx.type) {
        TransactionType.TRANSFER -> {
            val fromName = detail.account?.let { localizedWalletName(it.name) } ?: tr("Ví nguồn", "From wallet")
            val toName = detail.toAccount?.let { localizedWalletName(it.name) } ?: tr("Ví đích", "To wallet")
            Quad(
                "swap_horiz",
                financeColors.transfer.value.toLong(),
                tx.note?.takeIf { it.isNotBlank() } ?: tr("Chuyển khoản nội bộ", "Internal transfer"),
                "$fromName → $toName"
            )
        }
        else -> {
            val cat = detail.category
            val catLabel = cat?.let { localizedCategoryName(it.name) }
            val walletLabel = detail.account?.let { localizedWalletName(it.name) } ?: tr("Ví", "Wallet")
            val label = tx.note?.takeIf { it.isNotBlank() }
                ?: tx.merchantName?.takeIf { it.isNotBlank() }
                ?: catLabel
                ?: tr("Giao dịch", "Transaction")
            val itemsSuffix = if (detail.items.isNotEmpty()) {
                tr(
                    " · ${detail.items.size} món",
                    if (detail.items.size == 1) " · 1 item" else " · ${detail.items.size} items"
                )
            } else ""
            Quad(
                cat?.iconKey ?: "category",
                cat?.colorHex ?: 0xFF263D35,
                label,
                buildString {
                    append(walletLabel)
                    if (catLabel != null && label != catLabel) {
                        append(" · ")
                        append(catLabel)
                    }
                    append(itemsSuffix)
                }
            )
        }
    }

    val amountColor = when (tx.type) {
        TransactionType.INCOME -> financeColors.income
        TransactionType.EXPENSE -> financeColors.expense
        TransactionType.TRANSFER -> financeColors.transfer
    }
    val signedAmount = when (tx.type) {
        TransactionType.INCOME -> "+${CurrencyConverter.formatMoney(tx.amount, tx.currencyCode)}"
        TransactionType.EXPENSE -> "-${CurrencyConverter.formatMoney(tx.amount, tx.currencyCode)}"
        TransactionType.TRANSFER -> {
            val fromStr = CurrencyConverter.formatMoney(tx.amount, tx.currencyCode)
            val toCurr = detail.toAccount?.currencyCode
            if (toCurr != null && toCurr != tx.currencyCode && tx.toAmount != null) {
                "$fromStr → ${CurrencyConverter.formatMoney(tx.toAmount, toCurr)}"
            } else {
                fromStr
            }
        }
    }

    val isCrossCurrencyTransfer = tx.type == TransactionType.TRANSFER &&
        detail.toAccount?.currencyCode != null &&
        !detail.toAccount.currencyCode.equals(tx.currencyCode, ignoreCase = true) &&
        tx.toAmount != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tx.type == TransactionType.TRANSFER) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(financeColors.transferContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = IconRegistry.resolve("swap_horiz"),
                    contentDescription = null,
                    tint = financeColors.transfer,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            CategoryBadge(iconKey = iconKey, colorHex = badgeColor)
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (isCrossCurrencyTransfer) {
            // Consistent financial reading order: title + full route/time on left, stacked amount pair in trailing column!
            val fromStr = CurrencyConverter.formatMoney(tx.amount, tx.currencyCode)
            val toStr = CurrencyConverter.formatMoney(tx.toAmount!!, detail.toAccount!!.currencyCode)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$subtitleAccount · ${FormatUtils.formatTime(tx.transactionTimeMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = fromStr,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor,
                    maxLines = 1
                )
                Text(
                    text = "→ $toStr",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = amountColor.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    when (tx.source) {
                        TransactionSource.NOTIFICATION -> {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = tr("Từ thông báo ngân hàng", "From bank alert"),
                                tint = financeColors.transfer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        TransactionSource.QUICK_TEXT -> {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = tr("Nhập nhanh", "Quick add"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        TransactionSource.VOICE -> {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = tr("Nhập bằng giọng nói", "Voice input"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        TransactionSource.OCR -> {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = tr("Quét hóa đơn OCR", "Scanned receipt"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        TransactionSource.MANUAL -> Unit
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$subtitleAccount · ${FormatUtils.formatTime(tx.transactionTimeMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = signedAmount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
