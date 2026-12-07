package com.pocketbuddy.android.features.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.ui.text.input.KeyboardType
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.ThemeMode
import com.pocketbuddy.android.domain.model.TransactionType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    baseCurrency: String,
    exchangeRatesToVnd: Map<String, Double>,
    bankListenerEnabled: Boolean,
    debugLogEnabled: Boolean,
    categories: List<CategoryEntity>,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBaseCurrencyChange: (String) -> Unit,
    onExchangeRateChange: (String, Double) -> Unit,
    onBankListenerEnabledChange: (Boolean) -> Unit,
    onDebugLogEnabledChange: (Boolean) -> Unit,
    onAddCategory: (name: String, type: TransactionType, iconKey: String, colorHex: Long) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: (String) -> Unit,
    onReopenOnboarding: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCategoryManager by remember { mutableStateOf(false) }
    var showRatesSheet by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Không mở được file đích")
                }.onSuccess {
                    onShowMessage("Đã xuất file sao lưu JSON thành công")
                }.onFailure { err ->
                    onShowMessage("Lỗi xuất file: ${err.message}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Không đọc được file")
                }.onSuccess { content ->
                    onImportJson(content)
                }.onFailure { err ->
                    onShowMessage("Lỗi đọc file: ${err.message}")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "settings_theme") {
            PocketCard {
                Text(
                    text = "Giao diện",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                        ) {
                            Text(mode.displayNameVi, maxLines = 1)
                        }
                    }
                }
            }
        }

        item(key = "settings_currency") {
            PocketCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CurrencyExchange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tiền tệ chính & Tỷ giá offline",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Mỗi ví giữ nguyên đơn vị riêng (VD: SHB dùng VND, BNP Paribas dùng EUR); Tổng tài sản & Tổng quan quy đổi về tiền tệ chính.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SupportedCurrencies.all.forEach { curr ->
                        FilterChip(
                            selected = baseCurrency == curr.code,
                            onClick = { onBaseCurrencyChange(curr.code) },
                            label = { Text("${curr.code} (${curr.symbol})") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showRatesSheet = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Chỉnh tỷ giá quy đổi (1 EUR = ${FormatUtils.formatVnd((exchangeRatesToVnd["EUR"] ?: 27500.0).toLong())})")
                }
            }
        }

        item(key = "settings_bank") {
            PocketCard {
                Text(
                    text = "Tự động bắt thông báo ngân hàng",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lắng nghe biến động số dư", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Đẩy giao dịch mới vào Hộp thư chờ duyệt (không tự ý ghi đè)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = bankListenerEnabled, onCheckedChange = onBankListenerEnabledChange)
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ghi nhật ký Debug thông báo", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Lưu 60 thông báo ngân hàng gần nhất trên máy để kiểm tra mẫu Regex",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = debugLogEnabled, onCheckedChange = onDebugLogEnabledChange)
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mở cài đặt Quyền truy cập thông báo (Android)")
                }
            }
        }

        item(key = "settings_categories") {
            PocketCard(onClick = { showCategoryManager = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quản lý danh mục Thu / Chi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Hiện có ${categories.size} danh mục · chạm để thêm danh mục riêng",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "settings_backup") {
            PocketCard {
                Text(
                    text = "Sao lưu & Khôi phục dữ liệu (Offline JSON)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Toàn bộ dữ liệu tài chính chỉ lưu cục bộ trong SQLite trên điện thoại của bạn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("pocketbuddy-backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Xuất JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Khôi phục")
                    }
                }
            }
        }

        item(key = "settings_about") {
            PocketCard {
                Text(
                    text = "PocketBuddy Android v1.0.0",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Ứng dụng quản lý thu chi cá nhân đa ví & đa tiền tệ Offline-first · Kotlin & Jetpack Compose.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onReopenOnboarding,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mở lại màn hình Thiết lập ban đầu (Onboarding)")
                }
            }
        }
    }

    if (showRatesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var eurText by remember { mutableStateOf((exchangeRatesToVnd["EUR"] ?: 27500.0).toLong().toString()) }
        var usdText by remember { mutableStateOf((exchangeRatesToVnd["USD"] ?: 25500.0).toLong().toString()) }
        var gbpText by remember { mutableStateOf((exchangeRatesToVnd["GBP"] ?: 32000.0).toLong().toString()) }
        var jpyText by remember { mutableStateOf((exchangeRatesToVnd["JPY"] ?: 170.0).toLong().toString()) }

        ModalBottomSheet(
            onDismissRequest = { showRatesSheet = false },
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
                    text = "Tỷ giá quy đổi offline (so với VND)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = eurText,
                    onValueChange = { raw -> eurText = raw.filter { it.isDigit() }.take(8) },
                    label = { Text("1 EUR = ? VND") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = usdText,
                    onValueChange = { raw -> usdText = raw.filter { it.isDigit() }.take(8) },
                    label = { Text("1 USD = ? VND") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gbpText,
                    onValueChange = { raw -> gbpText = raw.filter { it.isDigit() }.take(8) },
                    label = { Text("1 GBP = ? VND") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jpyText,
                    onValueChange = { raw -> jpyText = raw.filter { it.isDigit() }.take(6) },
                    label = { Text("1 JPY = ? VND") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showRatesSheet = false },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Hủy")
                    }
                    Button(
                        onClick = {
                            eurText.toDoubleOrNull()?.let { onExchangeRateChange("EUR", it) }
                            usdText.toDoubleOrNull()?.let { onExchangeRateChange("USD", it) }
                            gbpText.toDoubleOrNull()?.let { onExchangeRateChange("GBP", it) }
                            jpyText.toDoubleOrNull()?.let { onExchangeRateChange("JPY", it) }
                            showRatesSheet = false
                        },
                        modifier = Modifier.weight(1.4f).height(48.dp)
                    ) {
                        Text("Lưu tỷ giá")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showCategoryManager) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var newName by remember { mutableStateOf("") }
        var newType by remember { mutableStateOf(TransactionType.EXPENSE) }
        var newIconKey by remember { mutableStateOf(IconRegistry.selectableCategoryIcons.first().first) }
        var newColorHex by remember { mutableLongStateOf(IconRegistry.selectableColors.first()) }

        ModalBottomSheet(
            onDismissRequest = { showCategoryManager = false },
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
                    text = "Quản lý danh mục",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(TransactionType.EXPENSE to "Chi tiêu", TransactionType.INCOME to "Thu nhập").forEachIndexed { i, (t, lbl) ->
                        SegmentedButton(
                            selected = newType == t,
                            onClick = { newType = t },
                            shape = SegmentedButtonDefaults.itemShape(i, 2)
                        ) {
                            Text(lbl)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Tên danh mục mới") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onAddCategory(newName, newType, newIconKey, newColorHex)
                                newName = ""
                            }
                        },
                        enabled = newName.isNotBlank()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Thêm")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconRegistry.selectableCategoryIcons.take(10).forEach { (key, label) ->
                        FilterChip(
                            selected = newIconKey == key,
                            onClick = { newIconKey = key },
                            leadingIcon = {
                                Icon(IconRegistry.resolve(key), contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(label) }
                        )
                    }
                }

                HorizontalDivider()

                categories.filter { it.type == newType }.forEach { cat ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge(iconKey = cat.iconKey, colorHex = cat.colorHex, size = 34.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(cat.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (!cat.isDefault) {
                            IconButton(onClick = { onDeleteCategory(cat) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Xóa danh mục",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
