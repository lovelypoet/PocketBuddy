package com.pocketbuddy.android.features.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private data class DraftReceiptItem(
    val name: String,
    val unitPrice: Long,
    val quantity: Double = 1.0
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    exchangeRatesToVnd: Map<String, Double>,
    initialDetail: TransactionDetail? = null,
    prefillQuickAdd: QuickAddParseResult? = null,
    prefillDate: LocalDate? = null,
    onDismiss: () -> Unit,
    onSave: (
        existingId: Long,
        type: TransactionType,
        amount: Long,
        currencyCode: String,
        accountId: Long,
        toAccountId: Long?,
        toAmount: Long?,
        categoryId: Long?,
        merchantName: String?,
        note: String?,
        transactionTimeMillis: Long,
        source: TransactionSource,
        items: List<TransactionItemEntity>
    ) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialTx = initialDetail?.transaction

    var type by remember {
        mutableStateOf(initialTx?.type ?: prefillQuickAdd?.type ?: TransactionType.EXPENSE)
    }
    var selectedAccountId by remember {
        mutableLongStateOf(
            initialTx?.accountId
                ?: prefillQuickAdd?.suggestedAccount?.id
                ?: accounts.firstOrNull()?.id
                ?: 0L
        )
    }
    var selectedToAccountId by remember {
        mutableLongStateOf(
            initialTx?.toAccountId
                ?: prefillQuickAdd?.suggestedToAccount?.id
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id
                ?: 0L
        )
    }

    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val selectedToAccount = accounts.firstOrNull { it.id == selectedToAccountId }
    val activeCurrencyCode = selectedAccount?.currencyCode ?: initialTx?.currencyCode ?: prefillQuickAdd?.currencyCode ?: "VND"
    val activeCurrencyInfo = SupportedCurrencies.of(activeCurrencyCode)

    val crossCurrencyTarget = if (
        type == TransactionType.TRANSFER &&
        selectedAccount != null &&
        selectedToAccount != null &&
        !selectedAccount.currencyCode.equals(selectedToAccount.currencyCode, ignoreCase = true)
    ) selectedToAccount else null

    var amountText by remember {
        mutableStateOf(
            when {
                initialTx != null -> CurrencyConverter.formatMinorToEditableMajor(initialTx.amount, initialTx.currencyCode)
                prefillQuickAdd?.amount != null -> CurrencyConverter.formatMinorToEditableMajor(prefillQuickAdd.amount, prefillQuickAdd.currencyCode)
                else -> ""
            }
        )
    }
    var toAmountText by remember {
        mutableStateOf(
            if (initialTx?.toAmount != null && selectedToAccount != null) {
                CurrencyConverter.formatMinorToEditableMajor(initialTx.toAmount, selectedToAccount.currencyCode)
            } else ""
        )
    }

    val typedCategories = remember(categories, type) { categories.filter { it.type == type } }
    var selectedCategoryId by remember {
        mutableLongStateOf(
            initialTx?.categoryId
                ?: prefillQuickAdd?.suggestedCategory?.id
                ?: categories.firstOrNull { it.type == type }?.id
                ?: 0L
        )
    }
    var merchantName by remember { mutableStateOf(initialTx?.merchantName.orEmpty()) }
    var note by remember { mutableStateOf(initialTx?.note ?: prefillQuickAdd?.note.orEmpty()) }
    var transactionTimeMillis by remember {
        mutableLongStateOf(
            initialTx?.transactionTimeMillis
                ?: prefillQuickAdd?.transactionTimeMillis
                ?: prefillDate?.let { date ->
                    val time = if (date == LocalDate.now()) LocalTime.now() else LocalTime.of(12, 0)
                    FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, time))
                }
                ?: System.currentTimeMillis()
        )
    }
    var showReceiptItems by remember { mutableStateOf(initialDetail?.items?.isNotEmpty() == true) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val draftItems = remember {
        mutableStateListOf<DraftReceiptItem>().apply {
            initialDetail?.items?.forEach {
                add(DraftReceiptItem(it.itemName, it.unitPrice, it.quantity))
            }
        }
    }
    var newItemName by remember { mutableStateOf("") }
    var newItemPrice by remember { mutableStateOf("") }

    if (type != TransactionType.TRANSFER && typedCategories.none { it.id == selectedCategoryId }) {
        selectedCategoryId = typedCategories.firstOrNull()?.id ?: 0L
    }

    val parsedAmountMinor = CurrencyConverter.parseMajorInputToMinor(amountText, activeCurrencyCode) ?: 0L
    val autoConvertedToAmountMinor = if (crossCurrencyTarget != null && parsedAmountMinor > 0L) {
        CurrencyConverter.convert(parsedAmountMinor, activeCurrencyCode, crossCurrencyTarget.currencyCode, exchangeRatesToVnd)
    } else null
    val resolvedToAmountMinor = if (crossCurrencyTarget != null) {
        CurrencyConverter.parseMajorInputToMinor(toAmountText, crossCurrencyTarget.currencyCode) ?: autoConvertedToAmountMinor
    } else null

    val canSave = parsedAmountMinor > 0L && selectedAccountId > 0L &&
        (type != TransactionType.TRANSFER || (selectedToAccountId > 0L && selectedToAccountId != selectedAccountId))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialTx == null) "Thêm giao dịch" else "Sửa giao dịch",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (initialTx != null && onDelete != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Xóa giao dịch",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Transaction type selector
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf(
                    TransactionType.EXPENSE to "Chi tiêu",
                    TransactionType.INCOME to "Thu nhập",
                    TransactionType.TRANSFER to "Chuyển ví"
                )
                options.forEachIndexed { idx, (txType, label) ->
                    SegmentedButton(
                        selected = type == txType,
                        onClick = { type = txType },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            if (type == TransactionType.TRANSFER) {
                Text(
                    text = "Dịch chuyển tiền giữa các ví của bạn — không tính vào Tổng Thu/Chi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Amount input + currency-appropriate quick chips
            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    amountText = if (activeCurrencyInfo.decimalDigits > 0) {
                        raw.filter { it.isDigit() || it == '.' || it == ',' }.take(14)
                    } else {
                        raw.filter { it.isDigit() }.take(12)
                    }
                },
                label = { Text("Số tiền (${activeCurrencyInfo.code})") },
                placeholder = { Text(if (activeCurrencyInfo.decimalDigits > 0) "VD: 12.50" else "VD: 55000") },
                supportingText = {
                    if (parsedAmountMinor > 0L) {
                        Text(
                            CurrencyConverter.formatMoney(parsedAmountMinor, activeCurrencyCode),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (activeCurrencyInfo.decimalDigits > 0) KeyboardType.Decimal else KeyboardType.Number
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            val quickIncrements = if (activeCurrencyCode == "VND") {
                listOf(10_000L to "+10k", 50_000L to "+50k", 100_000L to "+100k", 500_000L to "+500k")
            } else if (activeCurrencyCode == "JPY") {
                listOf(500L to "+¥500", 1_000L to "+¥1k", 5_000L to "+¥5k")
            } else {
                listOf(
                    500L to "+5${activeCurrencyInfo.symbol}",
                    1_000L to "+10${activeCurrencyInfo.symbol}",
                    5_000L to "+50${activeCurrencyInfo.symbol}",
                    10_000L to "+100${activeCurrencyInfo.symbol}"
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                quickIncrements.forEach { (deltaMinor, label) ->
                    AssistChip(
                        onClick = {
                            amountText = CurrencyConverter.formatMinorToEditableMajor(
                                parsedAmountMinor + deltaMinor,
                                activeCurrencyCode
                            )
                        },
                        label = { Text(label) }
                    )
                }
                if (parsedAmountMinor > 0L) {
                    AssistChip(
                        onClick = { amountText = "" },
                        label = { Text("Xóa") }
                    )
                }
            }

            // Date quick toggles
            val selectedDate = FormatUtils.toLocalDate(transactionTimeMillis)
            val today = LocalDate.now()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Ngày giao dịch (${FormatUtils.formatDate(transactionTimeMillis)})",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        today to "Hôm nay",
                        today.minusDays(1) to "Hôm qua",
                        today.minusDays(2) to "Hôm kia"
                    ).forEach { (date, label) ->
                        FilterChip(
                            selected = selectedDate == date,
                            onClick = {
                                val time = if (date == today) LocalTime.now() else LocalTime.of(12, 0)
                                transactionTimeMillis = FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, time))
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Account selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (type == TransactionType.TRANSFER) "Từ ví" else "Ví / Tài khoản",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            label = { Text("${acc.name} (${acc.currencyCode})") }
                        )
                    }
                }
            }

            if (type == TransactionType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Đến ví", style = MaterialTheme.typography.labelLarge)
                    if (accounts.size < 2) {
                        Text(
                            text = "Bạn cần ít nhất 2 ví để thực hiện chuyển ví.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.filter { it.id != selectedAccountId }.forEach { acc ->
                                FilterChip(
                                    selected = selectedToAccountId == acc.id,
                                    onClick = { selectedToAccountId = acc.id },
                                    label = { Text("${acc.name} (${acc.currencyCode})") }
                                )
                            }
                        }
                    }
                }

                if (crossCurrencyTarget != null) {
                    val targetCurr = SupportedCurrencies.of(crossCurrencyTarget.currencyCode)
                    OutlinedTextField(
                        value = toAmountText,
                        onValueChange = { raw ->
                            toAmountText = if (targetCurr.decimalDigits > 0) {
                                raw.filter { it.isDigit() || it == '.' || it == ',' }.take(14)
                            } else {
                                raw.filter { it.isDigit() }.take(12)
                            }
                        },
                        label = { Text("Số tiền thực nhận (${targetCurr.code} - để trống dùng tỷ giá mặc định)") },
                        placeholder = {
                            val hint = autoConvertedToAmountMinor?.let {
                                CurrencyConverter.formatMoney(it, targetCurr.code)
                            } ?: "0"
                            Text("≈ $hint")
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (targetCurr.decimalDigits > 0) KeyboardType.Decimal else KeyboardType.Number
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                // Category selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Danh mục", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        typedCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                leadingIcon = {
                                    Icon(
                                        imageVector = IconRegistry.resolve(cat.iconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Ghi chú") },
                placeholder = {
                    Text(if (type == TransactionType.TRANSFER) "VD: Rút tiền mặt ATM, Đổi EUR sang VND..." else "VD: Ăn trưa, Đi siêu thị...")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Hide Merchant field in Transfer mode for cleaner UX
            if (type != TransactionType.TRANSFER) {
                OutlinedTextField(
                    value = merchantName,
                    onValueChange = { merchantName = it },
                    label = { Text("Cửa hàng / Đối tác (tùy chọn)") },
                    placeholder = { Text("VD: Highlands Coffee, Carrefour, WinMart") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (type == TransactionType.EXPENSE) {
                HorizontalDivider()
                TextButton(
                    onClick = { showReceiptItems = !showReceiptItems },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (draftItems.isEmpty()) "Tách món hàng trong hóa đơn (tùy chọn)"
                        else "Chi tiết hóa đơn (${draftItems.size} món)",
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showReceiptItems) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null
                    )
                }

                if (showReceiptItems) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        draftItems.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = CurrencyConverter.formatMoney(item.unitPrice, activeCurrencyCode),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                IconButton(onClick = { draftItems.removeAt(idx) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Xóa món")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newItemName,
                                onValueChange = { newItemName = it },
                                label = { Text("Tên món") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = newItemPrice,
                                onValueChange = { raw ->
                                    newItemPrice = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
                                },
                                label = { Text("Giá (${activeCurrencyInfo.symbol})") },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (activeCurrencyInfo.decimalDigits > 0) KeyboardType.Decimal else KeyboardType.Number
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val priceMinor = CurrencyConverter.parseMajorInputToMinor(newItemPrice, activeCurrencyCode) ?: 0L
                                    if (newItemName.isNotBlank() && priceMinor > 0L) {
                                        draftItems.add(DraftReceiptItem(newItemName.trim(), priceMinor))
                                        val sum = draftItems.sumOf { it.unitPrice }
                                        if (parsedAmountMinor == 0L || parsedAmountMinor < sum) {
                                            amountText = CurrencyConverter.formatMinorToEditableMajor(sum, activeCurrencyCode)
                                        }
                                        newItemName = ""
                                        newItemPrice = ""
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Thêm món")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Hủy")
                }
                Button(
                    onClick = {
                        val items = draftItems.map {
                            TransactionItemEntity(
                                transactionId = initialTx?.id ?: 0L,
                                itemName = it.name,
                                quantity = it.quantity,
                                unitPrice = it.unitPrice,
                                lineTotal = (it.unitPrice * it.quantity).toLong()
                            )
                        }
                        onSave(
                            initialTx?.id ?: 0L,
                            type,
                            parsedAmountMinor,
                            activeCurrencyCode,
                            selectedAccountId,
                            if (type == TransactionType.TRANSFER) selectedToAccountId else null,
                            if (crossCurrencyTarget != null) resolvedToAmountMinor else null,
                            if (type == TransactionType.TRANSFER) null else selectedCategoryId.takeIf { it > 0L },
                            if (type == TransactionType.TRANSFER) null else merchantName,
                            note,
                            transactionTimeMillis,
                            initialTx?.source ?: if (prefillQuickAdd != null) TransactionSource.QUICK_TEXT else TransactionSource.MANUAL,
                            items
                        )
                    },
                    enabled = canSave,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1.5f).height(48.dp)
                ) {
                    Text(if (initialTx == null) "Lưu giao dịch" else "Cập nhật")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm && initialTx != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Xóa giao dịch này?") },
            text = { Text("Số dư ví và báo cáo sẽ được cập nhật lại ngay lập tức. Hành động này không thể hoàn tác.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(initialTx.id)
                    }
                ) {
                    Text("Xóa", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}
