package com.pocketbuddy.android.features.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.app.theme.PocketCream
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import com.pocketbuddy.android.components.DonutSpendingChart
import com.pocketbuddy.android.components.MonthSelectorBar
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.TransactionRow
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.MonthlySummary
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    selectedMonth: YearMonth,
    accountsWithBalances: List<AccountWithBalance>,
    monthlySummary: MonthlySummary,
    recentTransactions: List<TransactionDetail>,
    pendingCount: Int,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onParseQuickAdd: (String) -> QuickAddParseResult,
    onSaveQuickAdd: (QuickAddParseResult) -> Unit,
    onEditQuickAdd: (QuickAddParseResult) -> Unit,
    onOpenInbox: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onSelectTransaction: (TransactionDetail) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalBalance = remember(accountsWithBalances) {
        accountsWithBalances.sumOf { it.currentBalance }
    }
    var quickInput by rememberSaveable { mutableStateOf("") }
    val parsedPreview = remember(quickInput, accountsWithBalances) {
        if (quickInput.isBlank()) null else onParseQuickAdd(quickInput)
    }

    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "month_bar") {
            MonthSelectorBar(
                yearMonth = selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth
            )
        }

        // Hero Net Worth & Monthly Flow Card
        item(key = "hero_balance") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = PocketForest
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Tổng số dư các ví",
                        style = MaterialTheme.typography.labelLarge,
                        color = PocketSage.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = FormatUtils.formatVnd(totalBalance),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = PocketCream
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroFlowPill(
                            label = "Thu tháng này",
                            amount = "+${FormatUtils.formatVnd(monthlySummary.totalIncome)}",
                            isIncome = true,
                            modifier = Modifier.weight(1f)
                        )
                        HeroFlowPill(
                            label = "Chi tháng này",
                            amount = "-${FormatUtils.formatVnd(monthlySummary.totalExpense)}",
                            isIncome = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Pending Bank Notification Banner
        if (pendingCount > 0) {
            item(key = "pending_banner") {
                PocketCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onOpenInbox
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Có $pendingCount biến động ngân hàng chờ duyệt",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Chạm để phân loại danh mục trong 1 giây",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Mở hộp thư",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Inline Vietnamese Natural-Language Quick Add Card
        item(key = "quick_add_card") {
            PocketCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Nhập nhanh bằng câu tự nhiên (Offline)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    placeholder = { Text("VD: ăn phở 55k hôm qua, lương 18tr vcb...") },
                    trailingIcon = {
                        if (quickInput.isNotEmpty()) {
                            IconButton(onClick = { quickInput = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Xóa nội dung")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (quickInput.isBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(
                            "phở bò 55k",
                            "highlands 65k vcb",
                            "đổ xăng 80k hôm qua",
                            "nhận lương 18tr"
                        ).forEach { sample ->
                            AssistChip(
                                onClick = { quickInput = sample },
                                label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = parsedPreview != null) {
                    parsedPreview?.let { preview ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val typeLabel = when (preview.type) {
                                        TransactionType.EXPENSE -> "Chi tiêu"
                                        TransactionType.INCOME -> "Thu nhập"
                                        TransactionType.TRANSFER -> "Chuyển ví"
                                    }
                                    val amountColor = when (preview.type) {
                                        TransactionType.INCOME -> financeColors.income
                                        TransactionType.EXPENSE -> financeColors.expense
                                        TransactionType.TRANSFER -> financeColors.transfer
                                    }
                                    Text(
                                        text = "$typeLabel · ${preview.dateLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = preview.amount?.let { FormatUtils.formatVnd(it) } ?: "Chưa có số tiền",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (preview.amount != null) amountColor else MaterialTheme.colorScheme.error
                                    )
                                }

                                Text(
                                    text = buildString {
                                        append(preview.note)
                                        if (preview.type == TransactionType.TRANSFER) {
                                            append(" (${preview.suggestedAccount?.name ?: "?"} → ${preview.suggestedToAccount?.name ?: "?"})")
                                        } else {
                                            preview.suggestedCategory?.let { append(" · ${it.name}") }
                                            preview.suggestedAccount?.let { append(" · ${it.name}") }
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onEditQuickAdd(preview)
                                            quickInput = ""
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sửa chi tiết")
                                    }
                                    Button(
                                        onClick = {
                                            onSaveQuickAdd(preview)
                                            quickInput = ""
                                        },
                                        enabled = preview.isReadyToSave,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Lưu ngay")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Category Spending Donut Chart
        item(key = "spending_chart") {
            PocketCard {
                Text(
                    text = "Cơ cấu chi tiêu theo danh mục",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))
                DonutSpendingChart(
                    breakdown = monthlySummary.categoryBreakdown,
                    totalExpense = monthlySummary.totalExpense
                )
            }
        }

        // Recent Transactions Header
        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Giao dịch gần đây",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenAllTransactions) {
                    Text("Xem tất cả")
                }
            }
        }

        if (recentTransactions.isEmpty()) {
            item(key = "recent_empty") {
                PocketCard {
                    Text(
                        text = "Chưa có giao dịch nào. Thử gõ \"phở bò 55k\" ở ô nhập nhanh hoặc bấm nút + để bắt đầu!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(
                items = recentTransactions.take(6),
                key = { "dash_tx_${it.transaction.id}" }
            ) { detail ->
                PocketCard(modifier = Modifier.fillMaxWidth()) {
                    TransactionRow(
                        detail = detail,
                        onClick = { onSelectTransaction(detail) },
                        modifier = Modifier.padding(0.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroFlowPill(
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
                    color = PocketSage.copy(alpha = 0.85f)
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PocketCream,
                    maxLines = 1
                )
            }
        }
    }
}
