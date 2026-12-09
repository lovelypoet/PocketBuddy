package com.pocketbuddy.android.features.transactions

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionType
import com.pocketbuddy.android.domain.parser.NoteBulkParseResult
import com.pocketbuddy.android.domain.parser.NoteImportEntry
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.format.DateTimeFormatter

data class NoteImportCommitItem(
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val accountId: Long,
    val categoryId: Long?,
    val note: String,
    val transactionTimeMillis: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteImportSheet(
    initialText: String = "",
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    baseCurrency: String,
    onParseText: (String) -> NoteBulkParseResult,
    onCreateCurrencyWallet: (currencyCode: String, onCreated: (Long) -> Unit) -> Unit,
    onCommitImport: (List<NoteImportCommitItem>) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val financeColors = LocalFinanceColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

    var rawText by rememberSaveable(initialText) { mutableStateOf(initialText) }
    var loadedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var showSkippedLines by remember { mutableStateOf(false) }

    val parseResult = remember(rawText, accounts, categories) {
        onParseText(rawText)
    }

    // Track per-entry user overrides (checked, categoryId, type)
    val checkedMap = remember { mutableStateMapOf<Int, Boolean>() }
    val categoryOverrideMap = remember { mutableStateMapOf<Int, Long?>() }
    val typeOverrideMap = remember { mutableStateMapOf<Int, TransactionType>() }

    // Default target wallet automatically prefers a wallet matching the note's dominant currency
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(parseResult.dominantCurrency, accounts) {
        val currentAcc = accounts.firstOrNull { it.id == selectedAccountId }
        val dominantMatch = accounts.firstOrNull {
            it.currencyCode.equals(parseResult.dominantCurrency, ignoreCase = true)
        }
        if (currentAcc == null || (!currentAcc.currencyCode.equals(parseResult.dominantCurrency, ignoreCase = true) && dominantMatch != null)) {
            selectedAccountId = dominantMatch?.id ?: accounts.firstOrNull()?.id
        }
    }

    // Initialize selection state when parsed text changes (auto-uncheck possible duplicates so user reviews them)
    LaunchedEffect(parseResult.entries) {
        checkedMap.clear()
        categoryOverrideMap.clear()
        typeOverrideMap.clear()
        parseResult.entries.forEach { entry ->
            checkedMap[entry.id] = !entry.isPossibleDuplicate
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val loaded = readTextFromUri(context, uri)
            if (loaded != null) {
                rawText = loaded.first
                loadedFileName = loaded.second
            } else {
                onShowMessage(
                    lang.tr(
                        "Không đọc được file ghi chú. Hãy chọn file .txt, .md hoặc .csv nhé!",
                        "Could not read note file. Please pick a .txt, .md, or .csv file!"
                    )
                )
            }
        }
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (!clip.isNullOrBlank()) {
            rawText = clip
            loadedFileName = null
        } else {
            onShowMessage(
                lang.tr("Khay nhớ tạm đang trống", "Clipboard is empty")
            )
        }
    }

    val selectedEntries = parseResult.entries.filter { checkedMap[it.id] == true }
    val duplicateCount = parseResult.entries.count { it.isPossibleDuplicate }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val hasMatchingCurrencyWallet = accounts.any {
        it.currencyCode.equals(parseResult.dominantCurrency, ignoreCase = true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = tr("Nhập từ ghi chú", "Import from notes"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "Chọn file .txt/.md hoặc dán danh sách chi tiêu",
                                "Pick a .txt/.md file or paste your expense note"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Đóng", "Close"))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Input Controls + Multi-line Text Area
                item(key = "note_input_card") {
                    PocketCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    filePickerLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tr("Chọn file", "Open file"),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = { pasteFromClipboard() },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tr("Dán nhanh", "Paste"),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                            if (rawText.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        rawText = ""
                                        loadedFileName = null
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = tr("Xóa nội dung", "Clear"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (!loadedFileName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = tr("Đang đọc file: $loadedFileName", "Loaded file: $loadedFileName"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = rawText,
                            onValueChange = { rawText = it },
                            placeholder = {
                                Text(
                                    text = tr(
                                        "29/10/2026\nTiền điện thoại: 12.99€\nTiền đi chợ: 13eu + 4.9eu\nMua thuốc: 72eu",
                                        "29/10/2026\nPhone bill: 12.99€\nGroceries: 13eu + 4.9eu\nCoffee 35k"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            },
                            minLines = 4,
                            maxLines = 7,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. Wallet Selection + Quick Currency Wallet Helper
                if (parseResult.entries.isNotEmpty() && accounts.isNotEmpty()) {
                    item(key = "wallet_selector_card") {
                        PocketCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tr("Lưu vào ví", "Save to wallet"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = tr(
                                            "Ghi chú: ${parseResult.dominantCurrency}",
                                            "Note: ${parseResult.dominantCurrency}"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(accounts, key = { it.id }) { acc ->
                                    val isSelected = acc.id == selectedAccount?.id
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedAccountId = acc.id },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = "${localizedWalletName(acc.name)} (${acc.currencyCode})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            if (!hasMatchingCurrencyWallet) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = tr(
                                                "Chưa có ví ${parseResult.dominantCurrency}. Có thể tạo nhanh để giữ nguyên tiền ${parseResult.dominantCurrency} hoặc tự quy đổi sang ${selectedAccount?.currencyCode ?: baseCurrency}.",
                                                "No ${parseResult.dominantCurrency} wallet yet. Create one to keep native ${parseResult.dominantCurrency} amounts, or auto-convert to ${selectedAccount?.currencyCode ?: baseCurrency}."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                onCreateCurrencyWallet(parseResult.dominantCurrency) { createdId ->
                                                    selectedAccountId = createdId
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = tr("Ví ${parseResult.dominantCurrency}", "${parseResult.dominantCurrency} wallet"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Preview Summary Banner
                if (parseResult.entries.isNotEmpty()) {
                    item(key = "preview_summary") {
                        val totalByCurrency = selectedEntries
                            .groupBy { it.currencyCode }
                            .mapValues { (_, list) ->
                                list.sumOf { e ->
                                    val t = typeOverrideMap[e.id] ?: e.type
                                    if (t == TransactionType.INCOME) e.amountMinor else -e.amountMinor
                                }
                            }
                        val allChecked = selectedEntries.size == parseResult.entries.size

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
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = tr(
                                            "Tìm thấy ${parseResult.entries.size} giao dịch · ${parseResult.detectedDateCount} ngày",
                                            "Found ${parseResult.entries.size} items · ${parseResult.detectedDateCount} dates"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val nextVal = !allChecked
                                        parseResult.entries.forEach { checkedMap[it.id] = nextVal }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (allChecked) tr("Bỏ chọn hết", "Uncheck all") else tr("Chọn tất cả", "Select all"),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            if (totalByCurrency.isNotEmpty()) {
                                val summaryText = totalByCurrency.entries.joinToString("  ·  ") { (code, net) ->
                                    val prefix = if (net > 0L) "+" else if (net < 0L) "-" else ""
                                    prefix + CurrencyConverter.formatMoney(kotlin.math.abs(net), code)
                                }
                                Text(
                                    text = tr(
                                        "Đã chọn ${selectedEntries.size}/${parseResult.entries.size}: $summaryText",
                                        "Selected ${selectedEntries.size}/${parseResult.entries.size}: $summaryText"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (duplicateCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFFF4E5),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = Color(0xFFB45309),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tr(
                                                "Phát hiện $duplicateCount dòng có thể trùng (tạm bỏ chọn sẵn — bạn có thể tick lại nếu muốn lưu).",
                                                "$duplicateCount possible duplicate(s) auto-unchecked — tick again if intentional."
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Interactive Preview Entry Rows
                    items(parseResult.entries, key = { it.id }) { entry ->
                        val isChecked = checkedMap[entry.id] == true
                        val activeType = typeOverrideMap[entry.id] ?: entry.type
                        val activeCatId = if (categoryOverrideMap.containsKey(entry.id)) {
                            categoryOverrideMap[entry.id]
                        } else {
                            entry.suggestedCategory?.id
                        }
                        val activeCategory = categories.firstOrNull { it.id == activeCatId }

                        NoteImportEntryRow(
                            entry = entry,
                            dateLabel = entry.date.format(dateFormatter),
                            checked = isChecked,
                            activeType = activeType,
                            activeCategory = activeCategory,
                            categories = categories.filter { it.type == activeType },
                            incomeColor = financeColors.income,
                            expenseColor = financeColors.expense,
                            onCheckedChange = { checkedMap[entry.id] = it },
                            onToggleType = {
                                val nextType = if (activeType == TransactionType.EXPENSE) {
                                    TransactionType.INCOME
                                } else {
                                    TransactionType.EXPENSE
                                }
                                typeOverrideMap[entry.id] = nextType
                                val fallbackCat = categories.firstOrNull { it.type == nextType }
                                categoryOverrideMap[entry.id] = fallbackCat?.id
                            },
                            onSelectCategory = { cat ->
                                categoryOverrideMap[entry.id] = cat.id
                            }
                        )
                    }
                }

                // 5. Optional Skipped Lines Info
                if (parseResult.skippedLines.isNotEmpty()) {
                    item(key = "skipped_lines") {
                        PocketCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSkippedLines = !showSkippedLines },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr(
                                        "Đã bỏ qua ${parseResult.skippedLines.size} dòng không có số tiền",
                                        "Skipped ${parseResult.skippedLines.size} line(s) without an amount"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = showSkippedLines) {
                                Column(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    parseResult.skippedLines.forEach { skipped ->
                                        Text(
                                            text = "L${skipped.lineNumber}: ${skipped.rawLine}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Footer Commit CTA
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(tr("Hủy", "Cancel"))
                }
                Button(
                    onClick = {
                        val targetAccountId = selectedAccount?.id ?: accounts.firstOrNull()?.id ?: return@Button
                        val commitItems = selectedEntries.map { entry ->
                            val type = typeOverrideMap[entry.id] ?: entry.type
                            val catId = if (categoryOverrideMap.containsKey(entry.id)) {
                                categoryOverrideMap[entry.id]
                            } else {
                                entry.suggestedCategory?.id
                            }
                            NoteImportCommitItem(
                                type = type,
                                amountMinor = entry.amountMinor,
                                currencyCode = entry.currencyCode,
                                accountId = targetAccountId,
                                categoryId = catId,
                                note = entry.note,
                                transactionTimeMillis = entry.transactionTimeMillis
                            )
                        }
                        onCommitImport(commitItems)
                        onDismiss()
                    },
                    enabled = selectedEntries.isNotEmpty() && accounts.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(
                        text = if (selectedEntries.isEmpty()) {
                            tr("Dán hoặc chọn file ghi chú", "Paste or open a note")
                        } else {
                            tr("Lưu ${selectedEntries.size} giao dịch", "Save ${selectedEntries.size} transactions")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteImportEntryRow(
    entry: NoteImportEntry,
    dateLabel: String,
    checked: Boolean,
    activeType: TransactionType,
    activeCategory: CategoryEntity?,
    categories: List<CategoryEntity>,
    incomeColor: Color,
    expenseColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    onToggleType: () -> Unit,
    onSelectCategory: (CategoryEntity) -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf(false) }
    val amountColor = if (activeType == TransactionType.INCOME) incomeColor else expenseColor
    val amountPrefix = if (activeType == TransactionType.INCOME) "+" else "-"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isPossibleDuplicate) Color(0xFFF59E0B).copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = amountPrefix + CurrencyConverter.formatMoney(entry.amountMinor, entry.currencyCode),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (checked) amountColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Meta chips: Date · Type toggle · Category dropdown · Duplicate badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleType),
                        shape = RoundedCornerShape(6.dp),
                        color = amountColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = if (activeType == TransactionType.INCOME) tr("Thu", "Income") else tr("Chi", "Expense"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = amountColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Box {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showCategoryMenu = true },
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 3.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeCategory?.let { localizedCategoryName(it.name) } ?: tr("Danh mục", "Category"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showCategoryMenu,
                            onDismissRequest = { showCategoryMenu = false }
                        ) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(localizedCategoryName(cat.name)) },
                                    onClick = {
                                        onSelectCategory(cat)
                                        showCategoryMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (entry.isPossibleDuplicate) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = tr("Trùng?", "Dup?"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun readTextFromUri(context: Context, uri: Uri): Pair<String, String?>? {
    return runCatching {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

        val text = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } ?: return null

        text to name
    }.getOrNull()
}
