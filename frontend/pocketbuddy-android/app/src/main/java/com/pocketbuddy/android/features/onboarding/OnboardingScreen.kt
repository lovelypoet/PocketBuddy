package com.pocketbuddy.android.features.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.app.theme.PocketCream
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CurrencyDropdownField
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.WalletTypeGrid2x2
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.services.BankNotificationListenerService

private data class DraftOnboardingWallet(
    val name: String,
    val type: AccountType,
    val currencyCode: String,
    val initialBalanceMinor: Long,
    val colorHex: Long
)

@Composable
fun OnboardingScreen(
    initialBaseCurrency: String,
    onFinish: (baseCurrency: String, wallets: List<AccountEntity>, enableNotifications: Boolean) -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by remember { mutableIntStateOf(0) }
    var selectedBaseCurrency by remember { mutableStateOf(initialBaseCurrency) }

    // Default starts with 1 clean Cash wallet; user freely adds their own (e.g., SHB, MB, BNP Paribas EUR...)
    val draftWallets = remember {
        mutableStateListOf(
            DraftOnboardingWallet(
                name = "Tiền mặt",
                type = AccountType.CASH,
                currencyCode = initialBaseCurrency,
                initialBalanceMinor = 0L,
                colorHex = 0xFF2E7D32
            )
        )
    }

    var newWalletName by remember { mutableStateOf("") }
    var newWalletType by remember { mutableStateOf(AccountType.BANK) }
    var newWalletCurrency by remember { mutableStateOf(initialBaseCurrency) }
    var newWalletBalanceText by remember { mutableStateOf("") }

    var enableNotiParser by remember { mutableStateOf(false) }
    var permissionGranted by remember {
        mutableStateOf(BankNotificationListenerService.isPermissionGranted(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = BankNotificationListenerService.isPermissionGranted(context)
                if (permissionGranted) enableNotiParser = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top Step Bar + Skip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 0..2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (i <= step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            TextButton(onClick = onSkip) {
                Text("Bỏ qua")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Sticky Step Context Header — remains visible while scrolling form body
        val onboardingScrollState = rememberScrollState()
        val stickyStepSubtitle = when (step) {
            0 -> "Bước 1/3 · Giới thiệu & Tiền tệ chính"
            1 -> "Bước 2/3 · Tạo các ví bạn đang sử dụng"
            else -> "Bước 3/3 · Đọc thông báo (Tùy chọn)"
        }
        Text(
            text = stickyStepSubtitle,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(
            color = if (onboardingScrollState.canScrollBackward) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.background
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(onboardingScrollState)
                .padding(top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (step) {
                0 -> {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = PocketForest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(22.dp)) {
                            Text(
                                text = "POCKETBUDDY",
                                style = MaterialTheme.typography.labelMedium,
                                color = PocketSage
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Kiểm soát dòng tiền theo cách của riêng bạn",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = PocketCream
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Thiết lập nhanh trong 30 giây — mọi dữ liệu chỉ lưu ngay trên điện thoại của bạn.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PocketSage.copy(alpha = 0.9f)
                            )
                        }
                    }

                    OnboardingValueRow(
                        icon = Icons.Rounded.Lock,
                        title = "100% Offline & Riêng tư",
                        subtitle = "Không ép đăng nhập, không liên kết hay đăng nhập vào tài khoản ngân hàng."
                    )
                    OnboardingValueRow(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "Tự do đa ví & đa tiền tệ",
                        subtitle = "Quản lý cùng lúc Tiền mặt, SHB, MB (VND) lẫn BNP Paribas (EUR) trong một nơi."
                    )
                    OnboardingValueRow(
                        icon = Icons.Rounded.Speed,
                        title = "Ghi nhanh trong 5 giây",
                        subtitle = "Gõ tự nhiên kiểu \"phở 55k\", \"cafe 4.5€\" hoặc bấm + ghi tay tức thì."
                    )

                    PocketCard {
                        Text(
                            text = "Chọn đơn vị tiền tệ chính cho báo cáo tổng",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Mỗi ví vẫn có thể dùng đơn vị tiền tệ riêng (VND, EUR, USD...) và tự quy đổi về tiền tệ chính khi xem Tổng quan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        CurrencyDropdownField(
                            selectedCode = selectedBaseCurrency,
                            onSelectCode = { code ->
                                selectedBaseCurrency = code
                                newWalletCurrency = code
                                if (draftWallets.size == 1 && draftWallets[0].name == "Tiền mặt") {
                                    draftWallets[0] = draftWallets[0].copy(currencyCode = code)
                                }
                            }
                        )
                    }
                }

                1 -> {
                    Text(
                        text = "Tạo các ví bạn đang sử dụng",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tự đặt tên ngân hàng hoặc ví của riêng bạn (VD: SHB, MB, BNP Paribas...) kèm loại tiền và số dư hiện tại. Bạn có thể sửa hoặc thêm sau bất cứ lúc nào.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Current draft wallets
                    PocketCard {
                        Text(
                            text = "Danh sách ví sẽ khởi tạo (${draftWallets.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        draftWallets.forEachIndexed { idx, w ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryBadge(
                                    iconKey = when (w.type) {
                                        AccountType.CASH -> "payments"
                                        AccountType.BANK -> "account_balance"
                                        AccountType.E_WALLET -> "account_balance_wallet"
                                        AccountType.CREDIT_CARD -> "credit_card"
                                    },
                                    colorHex = w.colorHex,
                                    size = 36.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(w.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${w.type.displayNameVi} · ${w.currencyCode}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    CurrencyConverter.formatMoney(w.initialBalanceMinor, w.currencyCode),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (draftWallets.size > 1) {
                                    IconButton(onClick = { draftWallets.removeAt(idx) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Xóa ví")
                                    }
                                }
                            }
                        }
                    }

                    // Inline add wallet form (aligned with AccountsScreen)
                    PocketCard {
                        Text(
                            text = "Thêm ví của bạn",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Tên ví",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = newWalletName,
                            onValueChange = { newWalletName = it },
                            placeholder = {
                                Text(
                                    when (newWalletType) {
                                        AccountType.CASH -> "Ví dụ: Tiền mặt, Quỹ đi chợ..."
                                        AccountType.BANK -> "Ví dụ: SHB, MB, BNP Paribas..."
                                        AccountType.E_WALLET -> "Ví dụ: MoMo, ZaloPay, Revolut..."
                                        AccountType.CREDIT_CARD -> "Ví dụ: Thẻ Visa VIB..."
                                    }
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Loại ví",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        WalletTypeGrid2x2(
                            selectedType = newWalletType,
                            onSelectType = { newWalletType = it }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Đơn vị tiền tệ",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        CurrencyDropdownField(
                            selectedCode = newWalletCurrency,
                            onSelectCode = { newWalletCurrency = it }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val currInfo = SupportedCurrencies.of(newWalletCurrency)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Số dư ban đầu",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Để trống = 0",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LargeBalanceInputField(
                            value = newWalletBalanceText,
                            onValueChange = { newWalletBalanceText = it },
                            currencyCode = newWalletCurrency,
                            placeholder = if (currInfo.decimalDigits > 0) "0,00" else "0",
                            helperText = if (newWalletType == AccountType.CREDIT_CARD) {
                                "Nhập số âm nếu thẻ đang có dư nợ (VD: -2.000.000)"
                            } else null
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = {
                                if (newWalletName.isNotBlank()) {
                                    val balanceMinor = CurrencyConverter.parseMajorInputToMinor(
                                        newWalletBalanceText,
                                        newWalletCurrency
                                    ) ?: 0L
                                    val nextColor = IconRegistry.selectableColors[
                                        (draftWallets.size + 2) % IconRegistry.selectableColors.size
                                    ]
                                    draftWallets.add(
                                        DraftOnboardingWallet(
                                            name = newWalletName.trim(),
                                            type = newWalletType,
                                            currencyCode = newWalletCurrency,
                                            initialBalanceMinor = balanceMinor,
                                            colorHex = nextColor
                                        )
                                    )
                                    newWalletName = ""
                                    newWalletBalanceText = ""
                                }
                            },
                            enabled = newWalletName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (newWalletName.isNotBlank()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Thêm vào danh sách ví")
                        }
                    }
                }

                2 -> {
                    val financeColors = LocalFinanceColors.current
                    Text(
                        text = "Đọc thông báo biến động số dư (Tùy chọn)",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tính năng này hoàn toàn không bắt buộc — mặc định đang TẮT để bạn tự kiểm soát dòng tiền thủ công nếu muốn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    PocketCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Minh bạch về cách hoạt động",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "• PocketBuddy KHÔNG kết nối hay đăng nhập vào tài khoản ngân hàng.\n• Nếu bật, app chỉ đọc nội dung thông báo nổ trên máy để tách số tiền (chặn OTP & quảng cáo) và đưa vào Hộp thư chờ bạn duyệt 1 chạm.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bật tự động đọc thông báo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (permissionGranted) "Máy đã cấp quyền Notification Access" else "Có thể bật hoặc tắt lại bất kỳ lúc nào trong Cài đặt",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (permissionGranted) financeColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = enableNotiParser, onCheckedChange = { enableNotiParser = it })
                        }

                        if (enableNotiParser && !permissionGranted) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Mở Cài đặt quyền truy cập thông báo")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Mẹo Android 13+ cài APK ngoài: mở Thông tin app → ⋮ → Cho phép cài đặt bị hạn chế trước khi gạt bật.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (permissionGranted && enableNotiParser) {
                        PocketCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = financeColors.income
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Đã sẵn sàng! Bạn có thể chọn ứng dụng cần đọc thông báo cho từng ví sau trong mục Ví.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom Navigation Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("Quay lại")
                }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step += 1
                    } else {
                        val accounts = draftWallets.map { w ->
                            AccountEntity(
                                name = w.name,
                                type = w.type,
                                currencyCode = w.currencyCode,
                                initialBalance = w.initialBalanceMinor,
                                iconKey = when (w.type) {
                                    AccountType.CASH -> "payments"
                                    AccountType.BANK -> "account_balance"
                                    AccountType.E_WALLET -> "account_balance_wallet"
                                    AccountType.CREDIT_CARD -> "credit_card"
                                },
                                colorHex = w.colorHex,
                                linkedPackageName = null
                            )
                        }
                        onFinish(selectedBaseCurrency, accounts, enableNotiParser)
                    }
                },
                modifier = Modifier.weight(1.6f).height(50.dp)
            ) {
                Text(
                    text = when (step) {
                        0 -> "Tiếp tục"
                        1 -> "Tiếp tục (${draftWallets.size} ví)"
                        else -> "Bắt đầu dùng PocketBuddy"
                    }
                )
            }
        }
    }
}

@Composable
private fun OnboardingValueRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    PocketCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
