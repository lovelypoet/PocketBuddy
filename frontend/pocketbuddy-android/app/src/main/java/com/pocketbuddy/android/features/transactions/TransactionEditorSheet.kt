package com.pocketbuddy.android.features.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.AccountDropdownSelector
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CategoryIconGrid
import com.pocketbuddy.android.components.FinancialCalculatorKeypad
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.components.TransferWalletPairCard
import com.pocketbuddy.android.domain.CalcKey
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FinancialCalculatorEvaluator
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionItemEntity
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

private data class DraftReceiptItem(
    val name: String,
    val unitPrice: Long,
    val quantity: Double = 1.0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    exchangeRatesToVnd: Map<String, Double>,
    initialDetail: TransactionDetail? = null,
    prefillQuickAdd: QuickAddParseResult? = null,
    prefillReceipt: ReceiptParseResult? = null,
    prefillDate: LocalDate? = null,
    onOpenReceiptScanner: (() -> Unit)? = null,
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
    val scrollState = rememberScrollState()
    val financeColors = LocalFinanceColors.current
    val initialTx = initialDetail?.transaction

    var type by remember {
        mutableStateOf(
            initialTx?.type
                ?: prefillQuickAdd?.type
                ?: if (prefillReceipt != null) TransactionType.EXPENSE else TransactionType.EXPENSE
        )
    }
    var selectedAccountId by remember {
        mutableLongStateOf(
            initialTx?.accountId
                ?: prefillQuickAdd?.suggestedAccount?.id
                ?: prefillReceipt?.suggestedAccount?.id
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
    val activeCurrencyCode = selectedAccount?.currencyCode
        ?: initialTx?.currencyCode
        ?: prefillQuickAdd?.currencyCode
        ?: prefillReceipt?.currencyCode
        ?: "VND"
    val activeCurrencyInfo = SupportedCurrencies.of(activeCurrencyCode)
    val allowDecimals = activeCurrencyInfo.decimalDigits > 0

    val crossCurrencyTarget = if (
        type == TransactionType.TRANSFER &&
        selectedAccount != null &&
        selectedToAccount != null &&
        !selectedAccount.currencyCode.equals(selectedToAccount.currencyCode, ignoreCase = true)
    ) selectedToAccount else null

    var amountExpr by remember {
        mutableStateOf(
            when {
                initialTx != null -> CurrencyConverter.formatMinorToEditableMajor(initialTx.amount, initialTx.currencyCode)
                prefillQuickAdd?.amount != null -> CurrencyConverter.formatMinorToEditableMajor(prefillQuickAdd.amount, prefillQuickAdd.currencyCode)
                prefillReceipt?.totalAmountMinor != null -> {
                    val convertedTotal = CurrencyConverter.convert(
                        amountMinor = prefillReceipt.totalAmountMinor,
                        fromCode = prefillReceipt.currencyCode,
                        toCode = activeCurrencyCode,
                        ratesToVnd = exchangeRatesToVnd
                    )
                    CurrencyConverter.formatMinorToEditableMajor(convertedTotal, activeCurrencyCode)
                }
                else -> ""
            }
        )
    }
    // Open built-in calculator by default on brand-new blank transaction for 0-extra-tap speed!
    var showCalculator by remember {
        mutableStateOf(initialTx == null && prefillQuickAdd?.amount == null && prefillReceipt?.totalAmountMinor == null)
    }

    // Explicit separation between Automatic Offline Estimate vs Manual Override for cross-currency transfers
    var customToAmountEnabled by remember { mutableStateOf(initialTx?.toAmount != null) }
    var toAmountText by remember {
        mutableStateOf(
            if (initialTx?.toAmount != null && selectedToAccount != null) {
                CurrencyConverter.formatMinorToEditableMajor(initialTx.toAmount, selectedToAccount.currencyCode)
                    .replace('.', ',')
            } else ""
        )
    }

    val typedCategories = remember(categories, type) { categories.filter { it.type == type } }
    var selectedCategoryId by remember {
        mutableLongStateOf(
            initialTx?.categoryId
                ?: prefillQuickAdd?.suggestedCategory?.id
                ?: prefillReceipt?.suggestedCategory?.id
                ?: categories.firstOrNull { it.type == type }?.id
                ?: 0L
        )
    }
    var merchantName by remember {
        mutableStateOf(initialTx?.merchantName ?: prefillReceipt?.merchantName.orEmpty())
    }
    var note by remember {
        mutableStateOf(initialTx?.note ?: prefillQuickAdd?.note ?: prefillReceipt?.suggestedNote.orEmpty())
    }
    var showCategoryGrid by remember { mutableStateOf(prefillReceipt == null) }
    var lastRemovedItem by remember { mutableStateOf<Pair<Int, DraftReceiptItem>?>(null) }
    var transactionTimeMillis by remember {
        mutableLongStateOf(
            initialTx?.transactionTimeMillis
                ?: prefillQuickAdd?.transactionTimeMillis
                ?: prefillReceipt?.transactionDate?.let { date ->
                    val time = if (date == LocalDate.now()) LocalTime.now() else LocalTime.of(12, 0)
                    FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, time))
                }
                ?: prefillDate?.let { date ->
                    val time = if (date == LocalDate.now()) LocalTime.now() else LocalTime.of(12, 0)
                    FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, time))
                }
                ?: System.currentTimeMillis()
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showExtraDetails by remember {
        mutableStateOf(
            !initialTx?.merchantName.isNullOrBlank() ||
                initialDetail?.items?.isNotEmpty() == true ||
                prefillReceipt != null
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val draftItems = remember {
        mutableStateListOf<DraftReceiptItem>().apply {
            initialDetail?.items?.forEach {
                add(DraftReceiptItem(it.itemName, it.unitPrice, it.quantity))
            }
            if (initialDetail == null && prefillReceipt != null) {
                prefillReceipt.items.forEach { item ->
                    val convertedPrice = CurrencyConverter.convert(
                        amountMinor = item.unitPriceMinor,
                        fromCode = prefillReceipt.currencyCode,
                        toCode = activeCurrencyCode,
                        ratesToVnd = exchangeRatesToVnd
                    )
                    add(DraftReceiptItem(item.name, convertedPrice, item.quantity))
                }
            }
        }
    }
    var newItemName by remember { mutableStateOf("") }
    var newItemPrice by remember { mutableStateOf("") }

    if (type != TransactionType.TRANSFER && typedCategories.none { it.id == selectedCategoryId }) {
        selectedCategoryId = typedCategories.firstOrNull()?.id ?: 0L
    }

    val hasCalcOperator = FinancialCalculatorEvaluator.hasOperator(amountExpr)
    val evaluatedMinor = FinancialCalculatorEvaluator.evaluateToMinor(amountExpr, activeCurrencyCode)
    val isDivisionByZero = amountExpr.contains("÷0") && FinancialCalculatorEvaluator.evaluateMajor(amountExpr) == null
    val parsedAmountMinor = evaluatedMinor ?: 0L

    val autoConvertedToAmountMinor = if (crossCurrencyTarget != null && parsedAmountMinor > 0L) {
        CurrencyConverter.convert(parsedAmountMinor, activeCurrencyCode, crossCurrencyTarget.currencyCode, exchangeRatesToVnd)
    } else null
    val resolvedToAmountMinor = if (crossCurrencyTarget != null) {
        if (customToAmountEnabled) {
            CurrencyConverter.parseMajorInputToMinor(toAmountText, crossCurrencyTarget.currencyCode)
                ?: autoConvertedToAmountMinor
        } else {
            autoConvertedToAmountMinor
        }
    } else null

    val canSave = parsedAmountMinor > 0L && selectedAccountId > 0L &&
        (type != TransactionType.TRANSFER || (selectedToAccountId > 0L && selectedToAccountId != selectedAccountId))

    val semanticAmountColor = when {
        amountExpr.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        type == TransactionType.INCOME -> financeColors.income
        type == TransactionType.TRANSFER -> financeColors.transfer
        else -> financeColors.expense
    }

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
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Compact Sticky Header (Cancel moved here as Close button to recover ~64dp vertical form space!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialTx == null) tr("Thêm giao dịch", "Add transaction") else tr("Sửa giao dịch", "Edit transaction"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (type == TransactionType.TRANSFER) {
                        Text(
                            text = tr(
                                "Không tính vào Thu/Chi · chỉ chuyển số dư ví",
                                "Excluded from income/expense · moves balance only"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (prefillReceipt != null && initialTx == null) {
                        Text(
                            text = tr(
                                "Đã điền từ hóa đơn · kiểm tra trước khi lưu",
                                "Filled from receipt · review before saving"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (initialTx == null && onOpenReceiptScanner != null) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenReceiptScanner),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = tr("Quét hóa đơn OCR", "Scan receipt OCR"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (prefillReceipt != null) tr("Quét lại", "Rescan") else tr("Quét bill", "Scan"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (initialTx != null && onDelete != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = tr("Xóa giao dịch", "Delete transaction"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Đóng", "Close"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (scrollState.canScrollBackward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Scrollable Form Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Unified 3-pill Type Selector (consistent semantic container fill across Expense/Income/Transfer)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    val options = listOf(
                        TransactionType.EXPENSE to tr("Chi tiêu", "Expense"),
                        TransactionType.INCOME to tr("Thu nhập", "Income"),
                        TransactionType.TRANSFER to tr("Chuyển ví", "Transfer")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        options.forEach { (txType, label) ->
                            val selected = type == txType
                            val activeBg = when {
                                !selected -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                txType == TransactionType.INCOME -> financeColors.incomeContainer
                                txType == TransactionType.TRANSFER -> financeColors.transferContainer
                                else -> financeColors.expenseContainer
                            }
                            val activeText = when {
                                !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                                txType == TransactionType.INCOME -> financeColors.income
                                txType == TransactionType.TRANSFER -> financeColors.transfer
                                else -> financeColors.expense
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable { type = txType },
                                shape = RoundedCornerShape(11.dp),
                                color = activeBg,
                                border = if (selected) {
                                    BorderStroke(1.dp, activeText.copy(alpha = 0.35f))
                                } else null
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = activeText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Compact Hero Amount Display + Built-in 5x4 Financial Calculator Keypad
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showCalculator = !showCalculator },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (showCalculator) 1.5.dp else 1.dp,
                            color = if (showCalculator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (hasCalcOperator) {
                                        FinancialCalculatorEvaluator.formatExpressionForDisplay(amountExpr)
                                    } else {
                                        tr("Số tiền", "Amount")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (hasCalcOperator) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (hasCalcOperator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Calculate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (showCalculator) tr("Ẩn máy tính", "Hide keypad") else tr("Máy tính", "Calculator"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val displayMainAmount = when {
                                    isDivisionByZero -> tr("Lỗi chia 0", "Can't divide by 0")
                                    amountExpr.isBlank() -> if (allowDecimals) "0,00" else "0"
                                    hasCalcOperator && parsedAmountMinor > 0L ->
                                        CurrencyConverter.formatMoney(parsedAmountMinor, activeCurrencyCode)
                                    !hasCalcOperator && allowDecimals && amountExpr.contains('.') ->
                                        "${FinancialCalculatorEvaluator.formatExpressionForDisplay(amountExpr)} ${activeCurrencyInfo.symbol}"
                                    parsedAmountMinor > 0L ->
                                        CurrencyConverter.formatMoney(parsedAmountMinor, activeCurrencyCode)
                                    else -> FinancialCalculatorEvaluator.formatExpressionForDisplay(amountExpr)
                                }
                                Text(
                                    text = displayMainAmount,
                                    fontSize = 27.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDivisionByZero) MaterialTheme.colorScheme.error else semanticAmountColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = activeCurrencyInfo.code,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showCalculator,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        FinancialCalculatorKeypad(
                            currencyCode = activeCurrencyCode,
                            hasOperator = hasCalcOperator,
                            onKey = { key ->
                                amountExpr = FinancialCalculatorEvaluator.applyKey(
                                    currentExpr = amountExpr,
                                    key = key,
                                    allowDecimals = allowDecimals
                                )
                            },
                            onQuickAddMinor = { deltaMinor ->
                                val nextMinor = parsedAmountMinor + deltaMinor
                                amountExpr = CurrencyConverter.formatMinorToEditableMajor(nextMinor, activeCurrencyCode)
                            },
                            onDone = { showCalculator = false }
                        )
                    }
                }

                // 3. Wallet Selector (Single Dropdown for Expense/Income, Paired Swap Card for Transfer!)
                if (type == TransactionType.TRANSFER) {
                    TransferWalletPairCard(
                        accounts = accounts,
                        fromAccountId = selectedAccountId,
                        toAccountId = selectedToAccountId,
                        onSelectFrom = { newFromId ->
                            selectedAccountId = newFromId
                            if (selectedToAccountId == newFromId) {
                                selectedToAccountId = accounts.firstOrNull { it.id != newFromId }?.id ?: 0L
                            }
                        },
                        onSelectTo = { selectedToAccountId = it },
                        onSwap = {
                            if (selectedToAccountId > 0L && selectedToAccountId != selectedAccountId) {
                                val oldFrom = selectedAccountId
                                selectedAccountId = selectedToAccountId
                                selectedToAccountId = oldFrom
                            }
                        }
                    )

                    if (crossCurrencyTarget != null) {
                        val targetCurr = SupportedCurrencies.of(crossCurrencyTarget.currencyCode)
                        val rateLabel = CurrencyConverter.formatExchangeRateLabel(
                            fromCode = activeCurrencyCode,
                            toCode = targetCurr.code,
                            ratesToVnd = exchangeRatesToVnd
                        )
                        if (!customToAmountEnabled) {
                            // Whole-card tappable Automatic Estimate Control with explicit "Ước tính" state badge
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (toAmountText.isBlank() && autoConvertedToAmountMinor != null) {
                                            toAmountText = CurrencyConverter
                                                .formatMinorToEditableMajor(autoConvertedToAmountMinor, targetCurr.code)
                                                .replace('.', ',')
                                        }
                                        customToAmountEnabled = true
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = tr("Số tiền nhận (${targetCurr.code})", "Recipient gets (${targetCurr.code})"),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Text(
                                                    text = tr("Ước tính", "Estimated"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = tr("Chỉnh sửa", "Edit"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = autoConvertedToAmountMinor?.let {
                                            CurrencyConverter.formatMoney(it, targetCurr.code)
                                        } ?: CurrencyConverter.formatMoney(0L, targetCurr.code),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = financeColors.transfer
                                    )
                                    Text(
                                        text = tr("Tỷ giá tham khảo: $rateLabel", "Reference rate: $rateLabel"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            // Manual Override Mode with explicit "Đã nhập thủ công" state badge
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = tr("Thực nhận (${targetCurr.code})", "Actual received (${targetCurr.code})"),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = financeColors.transferContainer
                                        ) {
                                            Text(
                                                text = tr("Đã nhập thủ công", "Manual"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = financeColors.transfer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = tr("Khôi phục tự động", "Reset to auto"),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                toAmountText = ""
                                                customToAmountEnabled = false
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                LargeBalanceInputField(
                                    value = toAmountText,
                                    onValueChange = { toAmountText = it },
                                    currencyCode = targetCurr.code,
                                    placeholder = if (targetCurr.decimalDigits > 0) "0,00" else "0",
                                    helperText = tr("Tỷ giá offline tham khảo: $rateLabel", "Offline reference rate: $rateLabel")
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Ví thanh toán", "Wallet"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        AccountDropdownSelector(
                            accounts = accounts,
                            selectedAccountId = selectedAccountId,
                            onSelectAccount = { newId ->
                                selectedAccountId = newId
                                if (selectedToAccountId == newId) {
                                    selectedToAccountId = accounts.firstOrNull { it.id != newId }?.id ?: 0L
                                }
                            }
                        )
                    }

                    // 4. Category Selector — compact selected pill when prefilled from OCR so receipt items stay above the fold!
                    val selectedCat = typedCategories.firstOrNull { it.id == selectedCategoryId }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr("Danh mục", "Category"),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (prefillReceipt != null || !showCategoryGrid) {
                                Text(
                                    text = if (showCategoryGrid) tr("Thu gọn", "Collapse") else tr("Đổi danh mục", "Change"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showCategoryGrid = !showCategoryGrid }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (showCategoryGrid || selectedCat == null) {
                            CategoryIconGrid(
                                categories = typedCategories,
                                selectedCategoryId = selectedCategoryId,
                                onSelectCategory = {
                                    selectedCategoryId = it
                                    if (prefillReceipt != null) showCategoryGrid = false
                                }
                            )
                        } else {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showCategoryGrid = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryBadge(
                                        iconKey = selectedCat.iconKey,
                                        colorHex = selectedCat.colorHex,
                                        size = 34.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = localizedCategoryName(selectedCat.name),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Compact Date Selector Row + Real Interactive Calendar Picker Chip
                val selectedDate = FormatUtils.toLocalDate(transactionTimeMillis)
                val today = LocalDate.now()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Ngày giao dịch", "Date"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDatePicker = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = tr("Chọn ngày khác", "Pick another date"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = FormatUtils.formatDate(transactionTimeMillis),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            today to tr("Hôm nay", "Today"),
                            today.minusDays(1) to tr("Hôm qua", "Yesterday"),
                            today.minusDays(2) to tr("Hôm kia", "2 days ago")
                        ).forEach { (date, label) ->
                            val isSelected = selectedDate == date
                            val shape = RoundedCornerShape(12.dp)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(shape)
                                    .clickable {
                                        val time = if (date == today) LocalTime.now() else LocalTime.of(12, 0)
                                        transactionTimeMillis = FormatUtils.localDateTimeToMillis(LocalDateTime.of(date, time))
                                    },
                                shape = shape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Note field
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Ghi chú", "Note"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = {
                            Text(
                                if (type == TransactionType.TRANSFER) {
                                    tr(
                                        "VD: Rút tiền mặt, Đổi EUR sang VND...",
                                        "e.g., ATM cash withdrawal, EUR to VND..."
                                    )
                                } else {
                                    tr(
                                        "VD: Ăn trưa, Cà phê sáng, Đi siêu thị...",
                                        "e.g., Lunch, Morning coffee, Groceries..."
                                    )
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
                }

                // 7. Progressive Disclosure: Extra Details (Merchant + Receipt Item Split) — hidden for Transfer
                if (type != TransactionType.TRANSFER) {
                    val optionalText = tr("Tùy chọn", "Optional")
                    val itemsCountLabel = tr(
                        "${draftItems.size} món",
                        if (draftItems.size == 1) "1 item" else "${draftItems.size} items"
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showExtraDetails = !showExtraDetails }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (type == TransactionType.EXPENSE) {
                                            tr("Cửa hàng & Tách món hóa đơn", "Merchant & Receipt split")
                                        } else {
                                            tr("Nguồn thu / Đối tác", "Income source / Payer")
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            if (merchantName.isNotBlank()) append(merchantName)
                                            if (draftItems.isNotEmpty()) {
                                                if (isNotEmpty()) append(" · ")
                                                append(itemsCountLabel)
                                            }
                                            if (isEmpty()) append(optionalText)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (showExtraDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = showExtraDetails) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = merchantName,
                                        onValueChange = { merchantName = it },
                                        placeholder = {
                                            Text(
                                                tr(
                                                    "VD: Highlands Coffee, Carrefour, WinMart",
                                                    "e.g., Starbucks, Carrefour, Amazon"
                                                )
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (type == TransactionType.EXPENSE) {
                                        if (draftItems.isNotEmpty()) {
                                            val itemsSubtotal = draftItems.sumOf { it.unitPrice }
                                            val matchesTotal = parsedAmountMinor > 0L && itemsSubtotal == parsedAmountMinor
                                            val subFmt = CurrencyConverter.formatMoney(itemsSubtotal, activeCurrencyCode)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 2.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tr(
                                                        "Tổng ${draftItems.size} món: $subFmt",
                                                        "${draftItems.size} items subtotal: $subFmt"
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (parsedAmountMinor > 0L) {
                                                    Text(
                                                        text = if (matchesTotal) {
                                                            tr("Khớp tổng tiền", "Matches total")
                                                        } else {
                                                            val delta = parsedAmountMinor - itemsSubtotal
                                                            val sign = if (delta > 0L) "+" else "-"
                                                            tr(
                                                                "Lệch $sign${CurrencyConverter.formatMoney(kotlin.math.abs(delta), activeCurrencyCode)}",
                                                                "Diff $sign${CurrencyConverter.formatMoney(kotlin.math.abs(delta), activeCurrencyCode)}"
                                                            )
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (matchesTotal) financeColors.income else MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                            }
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            draftItems.forEachIndexed { idx, item ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = item.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = CurrencyConverter.formatMoney(item.unitPrice, activeCurrencyCode),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    IconButton(
                                                        onClick = {
                                                            val removed = draftItems.removeAt(idx)
                                                            lastRemovedItem = idx to removed
                                                        },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Close,
                                                            contentDescription = tr("Xóa món", "Remove item"),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        lastRemovedItem?.let { (removedIdx, removedItem) ->
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = tr("Đã xóa \"${removedItem.name}\"", "Removed \"${removedItem.name}\""),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = tr("Hoàn tác", "Undo"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                val insertAt = removedIdx.coerceIn(0, draftItems.size)
                                                                draftItems.add(insertAt, removedItem)
                                                                lastRemovedItem = null
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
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
                                                placeholder = { Text(tr("Tên món", "Item name")) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier.weight(1.3f)
                                            )
                                            OutlinedTextField(
                                                value = newItemPrice,
                                                onValueChange = { raw ->
                                                    newItemPrice = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
                                                },
                                                placeholder = { Text(tr("Giá (${activeCurrencyInfo.symbol})", "Price (${activeCurrencyInfo.symbol})")) },
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = if (allowDecimals) KeyboardType.Decimal else KeyboardType.Number
                                                ),
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    val priceMinor = CurrencyConverter.parseMajorInputToMinor(newItemPrice, activeCurrencyCode) ?: 0L
                                                    if (newItemName.isNotBlank() && priceMinor > 0L) {
                                                        draftItems.add(DraftReceiptItem(newItemName.trim(), priceMinor))
                                                        val sum = draftItems.sumOf { it.unitPrice }
                                                        if (parsedAmountMinor == 0L || parsedAmountMinor < sum) {
                                                            amountExpr = CurrencyConverter.formatMinorToEditableMajor(sum, activeCurrencyCode)
                                                        }
                                                        newItemName = ""
                                                        newItemPrice = ""
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = tr("Thêm món", "Add item"))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            if (scrollState.canScrollForward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Streamlined Single-Action Sticky Footer (maximizes visible vertical form space)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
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
                            initialTx?.source
                                ?: prefillQuickAdd?.source
                                ?: if (prefillReceipt != null) TransactionSource.OCR else TransactionSource.MANUAL,
                            items
                        )
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(16.dp),
                    border = if (!canSave) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = when {
                            initialTx != null -> tr("Cập nhật giao dịch", "Update transaction")
                            type == TransactionType.TRANSFER -> tr("Lưu chuyển ví", "Save transfer")
                            else -> tr("Lưu giao dịch", "Save transaction")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val currentLocalDate = FormatUtils.toLocalDate(transactionTimeMillis)
        val initialPickerMillis = currentLocalDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialPickerMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtcMillis ->
                            val pickedDate = Instant.ofEpochMilli(pickedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val time = if (pickedDate == LocalDate.now()) LocalTime.now() else LocalTime.of(12, 0)
                            transactionTimeMillis = FormatUtils.localDateTimeToMillis(LocalDateTime.of(pickedDate, time))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(tr("Chọn", "Select"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(tr("Hủy", "Cancel"))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && initialTx != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("Xóa giao dịch này?", "Delete this transaction?")) },
            text = {
                Text(
                    tr(
                        "Số dư ví và báo cáo sẽ được cập nhật lại ngay lập tức. Hành động này không thể hoàn tác.",
                        "Wallet balances and reports will update immediately. This action cannot be undone."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(initialTx.id)
                    }
                ) {
                    Text(tr("Xóa", "Delete"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("Hủy", "Cancel"))
                }
            }
        )
    }
}
