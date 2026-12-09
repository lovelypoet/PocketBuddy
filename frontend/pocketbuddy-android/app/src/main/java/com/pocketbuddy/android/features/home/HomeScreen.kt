package com.pocketbuddy.android.features.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Mic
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
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.app.theme.PocketCream
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.TransactionRow
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.model.DailyTargetStatus
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionSource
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
    onParseQuickAdd: (String, TransactionSource) -> QuickAddParseResult,
    onSaveQuickAdd: (QuickAddParseResult) -> Unit,
    onEditQuickAdd: (QuickAddParseResult) -> Unit,
    onOpenReceiptScanner: () -> Unit = {},
    onOpenNoteImport: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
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
    var isVoiceInput by rememberSaveable { mutableStateOf(false) }
    val activeSource = if (isVoiceInput) TransactionSource.VOICE else TransactionSource.QUICK_TEXT
    val parsedPreview = remember(quickInput, activeSource, accountsWithBalances) {
        if (quickInput.isBlank()) null else onParseQuickAdd(quickInput, activeSource)
    }

    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current
    val today = LocalDate.now()

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                isVoiceInput = true
                quickInput = spoken
            }
        }
    }

    fun launchVoiceQuickAdd() {
        val localeTag = if (lang == AppLanguage.VI) "vi-VN" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                lang.tr("Nói giao dịch (VD: Phở bò 55 nghìn)...", "Speak expense (e.g. Coffee 4.50 euros)...")
            )
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            onShowMessage(
                lang.tr(
                    "Thiết bị chưa có nhận diện giọng nói. Bạn có thể gõ trực tiếp ở thanh nhập nhanh!",
                    "Voice recognition isn't installed on this device. You can type directly in Quick Add!"
                )
            )
        }
    }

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
                            text = FormatUtils.formatDayGroupHeader(today, lang = lang),
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketSage.copy(alpha = 0.9f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            val compactBal = CurrencyConverter.formatCompactMoney(totalBalance, baseCurrency, lang).let { raw ->
                                if (baseCurrency.equals("VND", ignoreCase = true) && !raw.endsWith("đ")) "${raw}đ" else raw
                            }
                            Text(
                                text = tr("Ví $compactBal", "Balance $compactBal"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PocketCream,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = tr("Chi tiêu hôm nay", "Spent today"),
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
                                text = tr(
                                    "Thu +${CurrencyConverter.formatCompactMoney(dailyTarget.todayIncome, baseCurrency, lang)}",
                                    "In +${CurrencyConverter.formatCompactMoney(dailyTarget.todayIncome, baseCurrency, lang)}"
                                ),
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
                                text = tr(
                                    "Mục tiêu ngày: ${CurrencyConverter.formatMoney(dailyTarget.dailyTargetAmount, baseCurrency)}",
                                    "Daily target: ${CurrencyConverter.formatMoney(dailyTarget.dailyTargetAmount, baseCurrency)}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = PocketSage.copy(alpha = 0.9f)
                            )
                            Text(
                                text = if (dailyTarget.isOverTarget) {
                                    tr(
                                        "Vượt ${CurrencyConverter.formatMoney(-dailyTarget.remainingToday, baseCurrency)}",
                                        "Over ${CurrencyConverter.formatMoney(-dailyTarget.remainingToday, baseCurrency)}"
                                    )
                                } else {
                                    tr(
                                        "Còn ${CurrencyConverter.formatMoney(dailyTarget.remainingToday, baseCurrency)}",
                                        "${CurrencyConverter.formatMoney(dailyTarget.remainingToday, baseCurrency)} left"
                                    )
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
                                    text = tr(
                                        "Đặt hạn mức tháng để hiện mục tiêu chi tiêu/ngày",
                                        "Set monthly budgets to unlock your daily target"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PocketCream,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = tr("Mở Ngân sách", "Open Budgets"),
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
                                text = tr(
                                    "Có $pendingCount biến động ngân hàng chờ duyệt",
                                    "$pendingCount bank alerts waiting for review"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = tr(
                                    "Chạm để xác nhận nhanh vào sổ thu chi",
                                    "Tap to review & save in 1 tap"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = tr("Mở hộp thư", "Open Inbox"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // 3. Clean Minimal Quick-Add Input + On-Device Voice & Receipt OCR Actions
        item(key = "home_quick_add") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = {
                        quickInput = it
                        isVoiceInput = false
                    },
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
                            text = tr(
                                "Phở 55k, cà phê 4.5€",
                                "Coffee 4.50€, lunch 12$"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        if (quickInput.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    quickInput = ""
                                    isVoiceInput = false
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Xóa nội dung", "Clear text"))
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                IconButton(
                                    onClick = { launchVoiceQuickAdd() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = tr("Nhập bằng giọng nói", "Voice quick add"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenReceiptScanner,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DocumentScanner,
                                        contentDescription = tr("Quét hóa đơn", "Scan receipt"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNoteImport,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.NoteAdd,
                                        contentDescription = tr("Nhập từ ghi chú", "Import from notes"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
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
                                    TransactionType.EXPENSE -> tr("Chi tiêu", "Expense")
                                    TransactionType.INCOME -> tr("Thu nhập", "Income")
                                    TransactionType.TRANSFER -> tr("Chuyển ví", "Transfer")
                                }
                                val localizedDateLabel = when (preview.dateLabel) {
                                    "Hôm nay" -> tr("Hôm nay", "Today")
                                    "Hôm qua" -> tr("Hôm qua", "Yesterday")
                                    "Hôm kia" -> tr("Hôm kia", "2 days ago")
                                    else -> preview.dateLabel
                                }
                                val amountColor = when (preview.type) {
                                    TransactionType.INCOME -> financeColors.income
                                    TransactionType.EXPENSE -> financeColors.expense
                                    TransactionType.TRANSFER -> financeColors.transfer
                                }
                                Text(
                                    text = "$typeLabel · $localizedDateLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = preview.amount?.let { CurrencyConverter.formatMoney(it, preview.currencyCode) }
                                        ?: tr("Chưa có số tiền", "No amount yet"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (preview.amount != null) amountColor else MaterialTheme.colorScheme.error
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            val fromWalletLabel = preview.suggestedAccount?.let { localizedWalletName(it.name) }
                            val toWalletLabel = preview.suggestedToAccount?.let { localizedWalletName(it.name) }
                            val catLabel = preview.suggestedCategory?.let { localizedCategoryName(it.name) }
                            Text(
                                text = buildString {
                                    append(preview.note)
                                    if (preview.type == TransactionType.TRANSFER) {
                                        append(" (${fromWalletLabel ?: "?"} → ${toWalletLabel ?: "?"})")
                                    } else {
                                        catLabel?.let { append(" · $it") }
                                        fromWalletLabel?.let { append(" · $it") }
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
                                        isVoiceInput = false
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr("Sửa", "Edit"))
                                }
                                Button(
                                    onClick = {
                                        onSaveQuickAdd(preview)
                                        quickInput = ""
                                        isVoiceInput = false
                                    },
                                    enabled = preview.isReadyToSave,
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Text(tr("Lưu ngay", "Save now"))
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
                    text = tr(
                        "Giao dịch hôm nay (${todayTransactions.size})",
                        "Today's activity (${todayTransactions.size})"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenAllTransactions) {
                    Text(tr("Xem tất cả", "See all"))
                }
            }
        }

        if (todayTransactions.isEmpty()) {
            item(key = "home_today_empty") {
                val goalHint = when {
                    "SAVE_MORE" in financialGoals -> tr(
                        "Khởi đầu mới thật nhẹ nhàng! Từng bước nhỏ hôm nay tạo nên tương lai lớn.",
                        "Fresh day ahead! Small mindful steps today add up to big savings."
                    )
                    "MANAGE_BUDGET" in financialGoals -> tr(
                        "Hôm nay ví vẫn nguyên vẹn! Gõ nhanh ở thanh trên hoặc bấm + khi phát sinh chi tiêu.",
                        "Zero spending so far today! Use quick add above or tap + whenever you spend."
                    )
                    "MULTI_WALLET" in financialGoals -> tr(
                        "Gõ nhanh có cả VND lẫn EUR (VD: \"cafe 4.5€\") hoặc bấm + để ghi giao dịch đầu tiên.",
                        "Quick add supports VND, EUR & USD (e.g. \"coffee 4.5€\"), or tap + to log."
                    )
                    else -> tr(
                        "Một ngày mới sẵn sàng! Gõ nhanh ở thanh trên hoặc bấm nút + để ghi khoản đầu tiên.",
                        "Ready for a fresh day! Type above for quick add or tap + to log your first entry."
                    )
                }
                PocketFrogEmptyStateCard(
                    title = tr("Hôm nay chưa có giao dịch nào", "No transactions today yet"),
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
