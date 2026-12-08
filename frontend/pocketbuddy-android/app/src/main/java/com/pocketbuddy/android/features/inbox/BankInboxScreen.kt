package com.pocketbuddy.android.features.inbox

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.SupportedVietnameseBanks
import com.pocketbuddy.android.services.BankNotificationListenerService

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankInboxScreen(
    pendingNotifications: List<PendingNotificationEntity>,
    debugLogs: List<NotificationDebugLogEntity>,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    bankListenerEnabled: Boolean,
    onApprove: (
        pending: PendingNotificationEntity,
        type: TransactionType,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        note: String
    ) -> Unit,
    onDismissPending: (Long) -> Unit,
    onSimulateNotification: (packageName: String, title: String, body: String) -> Unit,
    onClearDebugLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionGranted by remember {
        mutableStateOf(BankNotificationListenerService.isPermissionGranted(context))
    }

    // Re-check permission automatically when user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = BankNotificationListenerService.isPermissionGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showSimulator by remember { mutableStateOf(false) }
    var showDebugLogs by remember { mutableStateOf(false) }
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Permission & Status Card
        item(key = "inbox_permission_card") {
            PocketCard(
                containerColor = if (permissionGranted && bankListenerEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (permissionGranted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = if (permissionGranted) financeColors.income else financeColors.warning,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (permissionGranted) {
                                "Đã bật quyền đọc thông báo ngân hàng"
                            } else {
                                "Chưa cấp quyền đọc thông báo"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (permissionGranted) {
                                "Chỉ đọc nội dung thông báo trên máy (không kết nối ngân hàng). Hỗ trợ mẫu VN & quốc tế: SHB, MB, VCB, TCB, BIDV, ACB, TPBank, VPBank, MoMo, ZaloPay, BNP Paribas, Revolut, Wise."
                            } else {
                                "Tùy chọn: chỉ đọc nội dung thông báo trên máy để gợi ý vào Hộp thư (KHÔNG đăng nhập ngân hàng). Android 13+ cài APK ngoài: mở Thông tin app → ⋮ → Cho phép cài đặt bị hạn chế trước."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (permissionGranted) "Mở cài đặt quyền" else "Cấp quyền ngay")
                    }
                    OutlinedButton(
                        onClick = { showSimulator = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Giả lập test")
                    }
                }
            }
        }

        // Section Header: Pending Inbox
        item(key = "inbox_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chờ duyệt (${pendingNotifications.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { showDebugLogs = !showDebugLogs }) {
                    Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showDebugLogs) "Ẩn nhật ký" else "Nhật ký (${debugLogs.size})")
                }
            }
        }

        if (pendingNotifications.isEmpty()) {
            item(key = "inbox_empty") {
                PocketCard {
                    Text(
                        text = "Hộp thư trống. Khi có biến động số dư từ ngân hàng/ví điện tử, giao dịch sẽ tự xuất hiện tại đây (đã lọc quảng cáo & OTP). Bạn có thể bấm \"Giả lập test\" ở trên để thử ngay!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(items = pendingNotifications, key = { "pending_${it.id}" }) { pending ->
                PendingNotificationCard(
                    pending = pending,
                    accounts = accounts,
                    categories = categories,
                    onApprove = onApprove,
                    onDismiss = { onDismissPending(pending.id) }
                )
            }
        }

        // Debug Log Viewer (helps inspect real notifications & verify filters on-device)
        if (showDebugLogs) {
            item(key = "debug_log_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Nhật ký xử lý thông báo gần nhất",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (debugLogs.isNotEmpty()) {
                        IconButton(onClick = onClearDebugLogs) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Xóa nhật ký")
                        }
                    }
                }
            }

            if (debugLogs.isEmpty()) {
                item(key = "debug_log_empty") {
                    PocketCard {
                        Text(
                            text = "Chưa có log thông báo nào được ghi lại.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(items = debugLogs, key = { "log_${it.id}" }) { log ->
                    PocketCard {
                        Text(
                            text = "${log.packageName} · ${FormatUtils.formatDateTime(log.receivedAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = log.outcome,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${log.title}: ${log.rawText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showSimulator) {
        NotificationSimulatorSheet(
            onDismiss = { showSimulator = false },
            onRun = { pkg, title, body ->
                onSimulateNotification(pkg, title, body)
                showSimulator = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingNotificationCard(
    pending: PendingNotificationEntity,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    onApprove: (
        pending: PendingNotificationEntity,
        type: TransactionType,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var selectedType by remember(pending.id) { mutableStateOf(pending.parsedType) }
    var selectedAccountId by remember(pending.id) {
        mutableLongStateOf(pending.suggestedAccountId ?: accounts.firstOrNull()?.id ?: 0L)
    }
    var selectedToAccountId by remember(pending.id) {
        mutableLongStateOf(accounts.firstOrNull { it.id != selectedAccountId }?.id ?: 0L)
    }
    val typedCategories = remember(categories, selectedType) {
        categories.filter { it.type == selectedType }
    }
    var selectedCategoryId by remember(pending.id, selectedType) {
        mutableLongStateOf(
            if (selectedType == pending.parsedType && pending.suggestedCategoryId != null) {
                pending.suggestedCategoryId
            } else {
                typedCategories.firstOrNull()?.id ?: 0L
            }
        )
    }
    var noteText by remember(pending.id) {
        mutableStateOf(pending.parsedMerchant ?: "Giao dịch ${pending.bankName}")
    }

    val amountColor = when (selectedType) {
        TransactionType.INCOME -> financeColors.income
        TransactionType.EXPENSE -> financeColors.expense
        TransactionType.TRANSFER -> financeColors.transfer
    }
    val sign = when (selectedType) {
        TransactionType.INCOME -> "+"
        TransactionType.EXPENSE -> "-"
        TransactionType.TRANSFER -> "⇄ "
    }

    PocketCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${pending.bankName} · ${FormatUtils.formatDateTime(pending.receivedAtMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$sign${CurrencyConverter.formatMoney(pending.parsedAmount, pending.currencyCode)}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Bỏ qua thông báo")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = pending.rawText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val opts = listOf(
                TransactionType.EXPENSE to "Chi",
                TransactionType.INCOME to "Thu",
                TransactionType.TRANSFER to "Nội bộ"
            )
            opts.forEachIndexed { i, (t, label) ->
                SegmentedButton(
                    selected = selectedType == t,
                    onClick = { selectedType = t },
                    shape = SegmentedButtonDefaults.itemShape(i, opts.size)
                ) {
                    Text(label)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Mô tả giao dịch") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (selectedType == TransactionType.TRANSFER) "Từ ví" else "Ví",
            style = MaterialTheme.typography.labelMedium
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            accounts.forEach { acc ->
                FilterChip(
                    selected = selectedAccountId == acc.id,
                    onClick = {
                        selectedAccountId = acc.id
                        if (selectedToAccountId == acc.id) {
                            selectedToAccountId = accounts.firstOrNull { it.id != acc.id }?.id ?: 0L
                        }
                    },
                    label = { Text(acc.name) }
                )
            }
        }

        if (selectedType == TransactionType.TRANSFER) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "Đến ví", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                accounts.filter { it.id != selectedAccountId }.forEach { acc ->
                    FilterChip(
                        selected = selectedToAccountId == acc.id,
                        onClick = { selectedToAccountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "Danh mục gợi ý", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                typedCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            ) {
                Text("Bỏ qua")
            }
            Button(
                onClick = {
                    onApprove(
                        pending,
                        selectedType,
                        selectedAccountId,
                        if (selectedType == TransactionType.TRANSFER) selectedToAccountId else null,
                        if (selectedType == TransactionType.TRANSFER) null else selectedCategoryId.takeIf { it > 0L },
                        noteText
                    )
                },
                enabled = selectedAccountId > 0L && (selectedType != TransactionType.TRANSFER || selectedToAccountId > 0L),
                modifier = Modifier.weight(1.6f)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Duyệt & Lưu")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NotificationSimulatorSheet(
    onDismiss: () -> Unit,
    onRun: (packageName: String, title: String, body: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedBank by remember { mutableStateOf(SupportedVietnameseBanks.banks.first()) }
    var titleText by remember(selectedBank) { mutableStateOf(selectedBank.sampleTitle) }
    var bodyText by remember(selectedBank) { mutableStateOf(selectedBank.sampleBody) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Giả lập thông báo ngân hàng VN",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Chọn ngân hàng có sẵn mẫu thật hoặc dán nguyên văn thông báo từ điện thoại bạn để kiểm tra bộ phân tích & chống quảng cáo:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SupportedVietnameseBanks.banks.forEach { bank ->
                    FilterChip(
                        selected = selectedBank.id == bank.id,
                        onClick = { selectedBank = bank },
                        label = { Text(bank.displayName) }
                    )
                }
            }

            // Quick spam/OTP test buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {
                        titleText = "Ưu đãi đặc biệt"
                        bodyText = "Hoàn ngay 500,000 VND khi mở thẻ tín dụng mới trong tháng này! Khám phá ngay."
                    },
                    label = { Text("Thử tin quảng cáo") }
                )
                AssistChip(
                    onClick = {
                        titleText = "Smart OTP"
                        bodyText = "Ma OTP xac thuc giao dich 500,000 VND la 839201. Khong chia se ma nay."
                    },
                    label = { Text("Thử tin OTP") }
                )
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("Tiêu đề thông báo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = bodyText,
                onValueChange = { bodyText = it },
                label = { Text("Nội dung thông báo") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Đóng")
                }
                Button(
                    onClick = {
                        onRun(selectedBank.packageNames.first(), titleText, bodyText)
                    },
                    enabled = bodyText.isNotBlank(),
                    modifier = Modifier.weight(1.5f).height(48.dp)
                ) {
                    Text("Chạy phân tích")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
