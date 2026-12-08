package com.pocketbuddy.android.features.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.app.theme.PocketCream
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.TransactionRow
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.DailyTargetStatus
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import java.time.LocalDate

@Composable
fun HomeScreen(
    dailyTarget: DailyTargetStatus,
    baseCurrency: String,
    exchangeRatesToVnd: Map<String, Double>,
    accountsWithBalances: List<AccountWithBalance>,
    todayTransactions: List<TransactionDetail>,
    pendingCount: Int,
    financialGoals: Set<String> = emptySet(),
    onParseQuickAdd: (String) -> QuickAddParseResult,
    onSaveQuickAdd: (QuickAddParseResult) -> Unit,
    onEditQuickAdd: (QuickAddParseResult) -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onSelectTransaction: (TransactionDetail) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalBalance = remember(accountsWithBalances, baseCurrency, exchangeRatesToVnd) {
        accountsWithBalances.sumOf { item ->
            CurrencyConverter.convert(
                amountMinor = item.currentBalance,
                fromCode = item.account.currencyCode,
                toCode = baseCurrency,
                ratesToVnd = exchangeRatesToVnd
            )
        }
    }
    var quickInput by rememberSaveable { mutableStateOf("") }
    val parsedPreview = remember(quickInput, accountsWithBalances) {
        if (quickInput.isBlank()) null else onParseQuickAdd(quickInput)
    }

    val financeColors = LocalFinanceColors.current
    val today = LocalDate.now()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Daily Status Card + Daily Spending Target Progress
        item(key = "home_today_status") {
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
                            text = FormatUtils.formatDayGroupHeader(today),
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketSage.copy(alpha = 0.9f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Ví ${CurrencyConverter.formatCompactMoney(totalBalance, baseCurrency)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PocketCream,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Chi tiêu hôm nay",
                        style = MaterialTheme.typography.labelMedium,
                        color = PocketSage.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = CurrencyConverter.formatMoney(dailyTarget.todayExpense, baseCurrency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = PocketCream
                        )
                        if (dailyTarget.todayIncome > 0L) {
                            Text(
                                text = "Thu +${CurrencyConverter.formatCompactMoney(dailyTarget.todayIncome, baseCurrency)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF86EFAC)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Daily Target Spending Progress Bar
                    if (dailyTarget.hasBudget) {
                        val barColor = when {
                            dailyTarget.isOverTarget -> Color(0xFFFDA4AF)
                            dailyTarget.isWarning -> Color(0xFFFCD34D)
                            else -> Color(0xFF86EFAC)
                        }
                        LinearProgressIndicator(
                            progress = { dailyTarget.clampedProgress },
                            color = barColor,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mục tiêu ngày: ${CurrencyConverter.formatMoney(dailyTarget.dailyTargetAmount, baseCurrency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PocketSage.copy(alpha = 0.9f)
                            )
                            Text(
                                text = if (dailyTarget.isOverTarget) {
                                    "Vượt ${CurrencyConverter.formatMoney(-dailyTarget.remainingToday, baseCurrency)}"
                                } else {
                                    "Còn ${CurrencyConverter.formatMoney(dailyTarget.remainingToday, baseCurrency)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenBudgets)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = PocketSage,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Đặt hạn mức tháng để hiện mục tiêu chi tiêu/ngày",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PocketCream,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Mở Ngân sách",
                                    tint = PocketSage,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Pending Bank Notifications Banner (only visible when unread > 0)
        if (pendingCount > 0) {
            item(key = "home_pending_banner") {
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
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
                                text = "Chạm để xác nhận nhanh vào sổ thu chi",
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

        // 3. Clean Minimal Quick-Add Input (no suggestion chips!)
        item(key = "home_quick_add") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    placeholder = {
                        Text(
                            text = "Nhập nhanh (VD: phở 55k, cafe 4.5€)...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        if (quickInput.isNotEmpty()) {
                            IconButton(onClick = { quickInput = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Xóa nội dung")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                AnimatedVisibility(visible = parsedPreview != null) {
                    parsedPreview?.let { preview ->
                        PocketCard {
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
                                    text = preview.amount?.let { CurrencyConverter.formatMoney(it, preview.currencyCode) } ?: "Chưa có số tiền",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (preview.amount != null) amountColor else MaterialTheme.colorScheme.error
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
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

                            Spacer(modifier = Modifier.height(10.dp))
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
                                    Text("Sửa")
                                }
                                Button(
                                    onClick = {
                                        onSaveQuickAdd(preview)
                                        quickInput = ""
                                    },
                                    enabled = preview.isReadyToSave,
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Text("Lưu ngay")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Today's Transactions Section (SQLite live query for today)
        item(key = "home_today_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Giao dịch hôm nay (${todayTransactions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenAllTransactions) {
                    Text("Xem tất cả")
                }
            }
        }

        if (todayTransactions.isEmpty()) {
            item(key = "home_today_empty") {
                val goalHint = when {
                    "SAVE_MORE" in financialGoals -> "Khởi đầu mới thật nhẹ nhàng! Từng bước nhỏ hôm nay tạo nên tương lai lớn."
                    "MANAGE_BUDGET" in financialGoals -> "Hôm nay ví vẫn nguyên vẹn! Gõ nhanh ở thanh trên hoặc bấm + khi phát sinh chi tiêu."
                    "MULTI_WALLET" in financialGoals -> "Gõ nhanh có cả VND lẫn EUR (VD: \"cafe 4.5€\") hoặc bấm + để ghi giao dịch đầu tiên."
                    else -> "Một ngày mới sẵn sàng! Gõ nhanh ở thanh trên hoặc bấm nút + để ghi khoản đầu tiên."
                }
                PocketFrogEmptyStateCard(
                    title = "Hôm nay chưa có giao dịch nào",
                    subtitle = goalHint,
                    mood = FrogMood.DETECTIVE
                )
            }
        } else {
            items(
                items = todayTransactions,
                key = { "home_tx_${it.transaction.id}" }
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
