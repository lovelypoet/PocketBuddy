package com.pocketbuddy.android.features.inbox

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.AccountDropdownSelector
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CategoryIconGrid
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.TransferWalletPairCard
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.NotificationDebugLogEntity
import com.pocketbuddy.android.domain.model.PendingNotificationEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.SupportedVietnameseBanks
import com.pocketbuddy.android.services.BankNotificationListenerService

@OptIn(ExperimentalMaterial3Api::class)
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (permissionGranted) financeColors.incomeContainer else financeColors.warningContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (permissionGranted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = if (permissionGranted) financeColors.income else financeColors.warning,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (permissionGranted) {
                                tr("Đã bật quyền đọc thông báo ngân hàng", "Bank notification access enabled")
                            } else {
                                tr("Chưa cấp quyền đọc thông báo", "Notification access not granted")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (permissionGranted) {
                                tr(
                                    "Chỉ đọc thông báo trên máy (không đăng nhập ngân hàng). Hỗ trợ 14 mẫu VN & quốc tế.",
                                    "On-device alert parsing only (no bank login). Supports 14 VN & international templates."
                                )
                            } else {
                                tr(
                                    "Tùy chọn: chỉ đọc nội dung thông báo trên máy để gợi ý vào Hộp thư (KHÔNG đăng nhập ngân hàng).",
                                    "Optional: reads notification text locally to draft entries in Inbox (NO bank login)."
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (permissionGranted) {
                            tr("Mở cài đặt quyền thông báo", "Notification access settings")
                        } else {
                            tr("Cấp quyền đọc thông báo", "Grant notification access")
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Section Header: Pending Inbox
        item(key = "inbox_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Chờ duyệt (${pendingNotifications.size})", "Pending (${pendingNotifications.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showSimulator = true }) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Thử mẫu", "Try sample"))
                    }
                    TextButton(onClick = { showDebugLogs = !showDebugLogs }) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (showDebugLogs) tr("Ẩn log", "Hide log")
                            else tr("Log (${debugLogs.size})", "Log (${debugLogs.size})")
                        )
                    }
                }
            }
        }

        if (pendingNotifications.isEmpty()) {
            item(key = "inbox_empty") {
                PocketFrogEmptyStateCard(
                    title = tr("Hộp thư ngân hàng đang trống", "Your Bank Inbox is clear"),
                    subtitle = tr(
                        "Khi có biến động số dư từ ngân hàng/ví (đã chặn OTP & quảng cáo), giao dịch sẽ hiện ở đây chờ bạn duyệt 1 chạm.",
                        "Incoming bank & e-wallet balance alerts (with OTPs and promos filtered out) will wait here for 1-tap approval."
                    ),
                    mood = FrogMood.DETECTIVE,
                    action = {
                        OutlinedButton(
                            onClick = { showSimulator = true },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Giả lập thông báo ngân hàng", "Simulate a bank alert"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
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

        // Debug Log Viewer
        if (showDebugLogs) {
            item(key = "debug_log_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Nhật ký xử lý thông báo gần nhất", "Recent notification parser log"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (debugLogs.isNotEmpty()) {
                        IconButton(onClick = onClearDebugLogs) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = tr("Xóa nhật ký", "Clear logs"))
                        }
                    }
                }
            }

            if (debugLogs.isEmpty()) {
                item(key = "debug_log_empty") {
                    PocketCard {
                        Text(
                            text = tr("Chưa có log thông báo nào được ghi lại.", "No notification logs recorded yet."),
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
    var expandCategories by remember(pending.id) { mutableStateOf(false) }
    val defaultNote = tr("Giao dịch ${pending.bankName}", "${pending.bankName} transaction")
    var noteText by remember(pending.id) {
        mutableStateOf(pending.parsedMerchant ?: defaultNote)
    }

    val selectedCategory = typedCategories.firstOrNull { it.id == selectedCategoryId } ?: typedCategories.firstOrNull()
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
                    text = tr(
                        "${pending.bankName} · Nhận lúc ${FormatUtils.formatDateTime(pending.receivedAtMillis)}",
                        "${pending.bankName} · Received ${FormatUtils.formatDateTime(pending.receivedAtMillis)}"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$sign${CurrencyConverter.formatMoney(pending.parsedAmount, pending.currencyCode)}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Text(
                text = pending.rawText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Unified 3-pill Type Selector matching TransactionEditorSheet
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            val opts = listOf(
                TransactionType.EXPENSE to tr("Chi tiêu", "Expense"),
                TransactionType.INCOME to tr("Thu nhập", "Income"),
                TransactionType.TRANSFER to tr("Chuyển ví", "Transfer")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                opts.forEach { (t, label) ->
                    val active = selectedType == t
                    val activeBg = when {
                        !active -> Color.Transparent
                        t == TransactionType.INCOME -> financeColors.incomeContainer
                        t == TransactionType.TRANSFER -> financeColors.transferContainer
                        else -> financeColors.expenseContainer
                    }
                    val activeText = when {
                        !active -> MaterialTheme.colorScheme.onSurfaceVariant
                        t == TransactionType.INCOME -> financeColors.income
                        t == TransactionType.TRANSFER -> financeColors.transfer
                        else -> financeColors.expense
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { selectedType = t },
                        shape = RoundedCornerShape(9.dp),
                        color = activeBg,
                        border = if (active) BorderStroke(1.dp, activeText.copy(alpha = 0.35f)) else null
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = activeText
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text(tr("Mô tả giao dịch", "Description")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedType == TransactionType.TRANSFER) {
            TransferWalletPairCard(
                accounts = accounts,
                fromAccountId = selectedAccountId,
                toAccountId = selectedToAccountId,
                onSelectFrom = { newFrom ->
                    selectedAccountId = newFrom
                    if (selectedToAccountId == newFrom) {
                        selectedToAccountId = accounts.firstOrNull { it.id != newFrom }?.id ?: 0L
                    }
                },
                onSelectTo = { selectedToAccountId = it },
                onSwap = {
                    if (selectedToAccountId > 0L && selectedToAccountId != selectedAccountId) {
                        val old = selectedAccountId
                        selectedAccountId = selectedToAccountId
                        selectedToAccountId = old
                    }
                }
            )
        } else {
            Text(
                text = tr("Ví áp dụng", "Wallet"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            AccountDropdownSelector(
                accounts = accounts,
                selectedAccountId = selectedAccountId,
                onSelectAccount = { selectedAccountId = it }
            )
            val chosenAcc = accounts.firstOrNull { it.id == selectedAccountId }
            if (chosenAcc != null && chosenAcc.linkedPackageName != pending.packageName) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Kiểm tra lại ví trước khi duyệt (chưa gắn tự động với ${pending.bankName}).",
                        "Double-check the wallet before approving (not yet linked to ${pending.bankName})."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = tr("Danh mục gợi ý", "Suggested category"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            // Sleek compact selected-category row that expands full 3-col CategoryIconGrid on tap
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expandCategories = !expandCategories },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (expandCategories) 1.5.dp else 1.dp,
                    color = if (expandCategories) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedCategory != null) {
                        CategoryBadge(
                            iconKey = selectedCategory.iconKey,
                            colorHex = selectedCategory.colorHex,
                            size = 30.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = localizedCategoryName(selectedCategory.name),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = tr("Chọn danh mục", "Select category"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Icon(
                        imageVector = if (expandCategories) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = tr("Đổi danh mục", "Change category"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = expandCategories) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    CategoryIconGrid(
                        categories = typedCategories,
                        selectedCategoryId = selectedCategoryId,
                        onSelectCategory = {
                            selectedCategoryId = it
                            expandCategories = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(tr("Bỏ qua", "Skip"), fontWeight = FontWeight.SemiBold)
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.6f)
                    .height(46.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("Duyệt & Lưu", "Approve & Save"), fontWeight = FontWeight.Bold)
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
    val scrollState = rememberScrollState()
    var selectedBank by remember { mutableStateOf(SupportedVietnameseBanks.banks.first()) }
    var titleText by remember(selectedBank) { mutableStateOf(selectedBank.sampleTitle) }
    var bodyText by remember(selectedBank) { mutableStateOf(selectedBank.sampleBody) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Giả lập thông báo ngân hàng", "Bank alert simulator"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Kiểm tra bộ phân tích 14 ngân hàng & ví điện tử · chặn OTP/quảng cáo",
                            "Test parser across 14 banks & e-wallets · blocks OTPs & promos"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Đóng", "Close"))
                }
            }

            if (scrollState.canScrollBackward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedVietnameseBanks.banks.forEach { bank ->
                        val selected = selectedBank.id == bank.id
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedBank = bank },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = bank.displayName.substringBefore(" ("),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Quick Spam / OTP safety tests
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            titleText = "Ưu đãi đặc biệt"
                            bodyText = "Hoàn ngay 500,000 VND khi mở thẻ tín dụng mới trong tháng này! Khám phá ngay."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Thử tin quảng cáo", "Test promo"), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            titleText = "Smart OTP"
                            bodyText = "Ma OTP xac thuc giao dich 500,000 VND la 839201. Khong chia se ma nay."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("Thử tin OTP", "Test OTP"), style = MaterialTheme.typography.labelMedium)
                    }
                }

                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(tr("Tiêu đề thông báo", "Notification title")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = bodyText,
                    onValueChange = { bodyText = it },
                    label = { Text(tr("Nội dung thông báo", "Notification body")) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (scrollState.canScrollForward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Sticky Single CTA Footer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Button(
                    onClick = {
                        onRun(selectedBank.packageNames.first(), titleText, bodyText)
                    },
                    enabled = bodyText.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = tr("Chạy phân tích", "Run parser"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
