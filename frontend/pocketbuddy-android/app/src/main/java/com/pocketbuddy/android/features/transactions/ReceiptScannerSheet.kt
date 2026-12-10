package com.pocketbuddy.android.features.transactions

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.parser.EditableReceiptItem
import com.pocketbuddy.android.domain.parser.OcrTextLine
import com.pocketbuddy.android.domain.parser.ParsedReceiptItem
import com.pocketbuddy.android.domain.parser.ReceiptOcrParser
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
import com.pocketbuddy.android.domain.parser.ReceiptSplitCalculator
import com.pocketbuddy.android.domain.parser.ReceiptSplitMode
import com.pocketbuddy.android.domain.parser.ReceiptSplitSaveMode
import com.pocketbuddy.android.domain.parser.TotalDetectionMethod
import com.pocketbuddy.android.services.ReceiptOcrService
import com.pocketbuddy.android.services.ReceiptTranslationHelper
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScannerSheet(
    exchangeRatesToVnd: Map<String, Double>,
    onParseOcrLines: (List<OcrTextLine>) -> ReceiptParseResult,
    onApplyReceipt: (ReceiptParseResult) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var isProcessing by remember { mutableStateOf(false) }
    var isTranslatingOffline by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var parsedResult by remember { mutableStateOf<ReceiptParseResult?>(null) }
    var activeSampleTag by remember { mutableStateOf<String?>(null) }

    // Interactive item editing & group bill-splitting state
    var editableItems by remember { mutableStateOf<List<EditableReceiptItem>>(emptyList()) }
    var initialItemsSumMinor by remember { mutableLongStateOf(0L) }
    var splitMode by remember { mutableStateOf(ReceiptSplitMode.EVEN) }
    var groupSize by remember { mutableIntStateOf(1) }
    var saveMode by remember { mutableStateOf(ReceiptSplitSaveMode.MY_SHARE_ONLY) }
    var showAddItemRow by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf("") }
    var newItemPriceText by remember { mutableStateOf("") }
    var nextCustomItemSeq by remember { mutableIntStateOf(100) }

    fun loadParsedReceipt(parsed: ReceiptParseResult) {
        parsedResult = parsed
        val unpacked = ReceiptSplitCalculator.fromParsedItems(parsed.items)
        editableItems = unpacked
        initialItemsSumMinor = unpacked.sumOf { it.lineTotalMinor }
        splitMode = ReceiptSplitMode.EVEN
        groupSize = 1
        saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY
        showAddItemRow = false
        newItemName = ""
        newItemPriceText = ""
    }

    fun processImageUri(uri: Uri) {
        scope.launch {
            isProcessing = true
            errorMessage = null
            infoMessage = null
            activeSampleTag = null
            val ocrResult = ReceiptOcrService.extractLinesFromUri(context, uri)
            isProcessing = false
            ocrResult.fold(
                onSuccess = { lines ->
                    if (lines.isEmpty()) {
                        parsedResult = null
                        editableItems = emptyList()
                        errorMessage = lang.tr(
                            "Không tìm thấy chữ rõ ràng trên ảnh. Hãy chụp gần hóa đơn và đủ ánh sáng nhé.",
                            "No readable text detected. Try a sharper, well-lit photo of the receipt."
                        )
                    } else {
                        val parsed = onParseOcrLines(lines)
                        loadParsedReceipt(parsed)
                        if (!parsed.hasExtractedData) {
                            errorMessage = lang.tr(
                                "Đã đọc ${lines.size} dòng nhưng chưa nhận diện được tổng tiền. Bạn có thể chọn ảnh khác hoặc thử hóa đơn mẫu.",
                                "Read ${lines.size} lines but couldn't find a total. Try another photo or a sample receipt."
                            )
                        }
                    }
                },
                onFailure = {
                    parsedResult = null
                    editableItems = emptyList()
                    errorMessage = lang.tr(
                        "Bộ nhận diện ML Kit đang khởi tạo hoặc ảnh không hợp lệ. Vui lòng thử lại sau vài giây.",
                        "On-device ML Kit OCR is still initializing or the image couldn't be read. Please try again."
                    )
                }
            )
        }
    }

    fun runOfflineTranslation() {
        val current = parsedResult ?: return
        if (isTranslatingOffline || editableItems.isEmpty()) return
        scope.launch {
            isTranslatingOffline = true
            errorMessage = null
            infoMessage = null
            val snapshotForTranslation = current.copy(
                items = editableItems.map { item ->
                    ParsedReceiptItem(
                        name = item.name,
                        unitPriceMinor = item.unitPriceMinor,
                        quantity = item.safeQuantity.toDouble(),
                        originalName = item.originalName
                    )
                }
            )
            ReceiptTranslationHelper.translateReceiptOffline(snapshotForTranslation, lang).fold(
                onSuccess = { translated ->
                    parsedResult = current.copy(detectedLanguage = translated.detectedLanguage)
                    editableItems = editableItems.mapIndexed { idx, old ->
                        val tItem = translated.items.getOrNull(idx)
                        if (tItem != null) {
                            old.copy(name = tItem.name, originalName = tItem.originalName)
                        } else old
                    }
                    val translatedCount = translated.items.count { it.originalName != null }
                    val srcLangUpper = translated.detectedLanguage?.uppercase()
                    infoMessage = if (translatedCount > 0) {
                        lang.tr(
                            "Đã dịch trên máy $translatedCount món${srcLangUpper?.let { " ($it → VI)" } ?: ""} · 0đ, không gửi ảnh lên mạng!",
                            "Translated $translatedCount items on-device${srcLangUpper?.let { " ($it → EN)" } ?: ""} · 100% private!"
                        )
                    } else {
                        lang.tr(
                            "Tên món đã ở ngôn ngữ hiện tại hoặc chưa cần dịch thêm.",
                            "Item names are already in your current language."
                        )
                    }
                },
                onFailure = {
                    errorMessage = lang.tr(
                        "Cần có mạng ở lần đầu dịch mỗi ngoại ngữ để tải gói ML Kit (~30 MB), sau đó sẽ dịch 100% offline.",
                        "First-time translation for a language needs internet once to download the ~30 MB ML Kit pack, then works 100% offline."
                    )
                }
            )
            isTranslatingOffline = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            processImageUri(uri)
        }
    }

    val docScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val firstPageUri = scanResult?.pages?.firstOrNull()?.imageUri
            if (firstPageUri != null) {
                processImageUri(firstPageUri)
            }
        }
    }

    fun launchDocumentScanner() {
        val activity = context.findActivity()
        if (activity == null) {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            return
        }
        errorMessage = null
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE)
            .build()
        val scanner = GmsDocumentScanning.getClient(options)
        scanner.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                docScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener {
                errorMessage = lang.tr(
                    "Máy quét camera cần Google Play Services. Đã sẵn sàng nút Chọn ảnh từ thư viện hoặc thử hóa đơn mẫu bên dưới!",
                    "Camera scanner requires Google Play Services. You can pick from Gallery or try a sample receipt below!"
                )
            }
    }

    val splitSummary = parsedResult?.let { result ->
        ReceiptSplitCalculator.calculate(
            items = editableItems,
            baseBillTotalMinor = result.totalAmountMinor,
            initialItemsSumMinor = initialItemsSumMinor,
            mode = splitMode,
            groupSize = groupSize,
            saveMode = saveMode,
            currencyCode = result.currencyCode,
            lang = lang
        )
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
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            // Compact Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("Quét hóa đơn", "Scan receipt"),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = tr("Offline · 0đ", "On-device"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tr(
                            "Đọc bill, chỉnh số lượng, chia đầu người & dịch trên máy · VI, EN, FR, IT, DE, ES",
                            "On-device OCR, edit qty, split bills & translate · VI, EN, FR, IT, DE, ES"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Đóng", "Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Two Source Action Cards (Camera Document Scanner + Gallery Photo Picker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScannerSourceTile(
                        icon = Icons.Rounded.DocumentScanner,
                        title = tr("Chụp hóa đơn", "Scan camera"),
                        subtitle = tr("Tự căn chỉnh bill", "Auto-crop receipt"),
                        highlighted = true,
                        onClick = { launchDocumentScanner() },
                        modifier = Modifier.weight(1f)
                    )
                    ScannerSourceTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = tr("Chọn từ ảnh", "Pick photo"),
                        subtitle = tr("Ảnh bill có sẵn", "From gallery"),
                        highlighted = false,
                        onClick = {
                            errorMessage = null
                            infoMessage = null
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // 2. One-Tap Sample Receipts Row (WinMart VND, Carrefour FR, Esselunga IT)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Hoặc xem thử hóa đơn mẫu (thử sửa SL & chia bill):", "Or preview a sample receipt (try editing & splitting):"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SampleReceiptChip(
                            label = "WinMart+",
                            selected = activeSampleTag == "winmart",
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                activeSampleTag = "winmart"
                                loadParsedReceipt(onParseOcrLines(ReceiptOcrParser.sampleWinMartVndLines))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SampleReceiptChip(
                            label = "Carrefour (FR)",
                            selected = activeSampleTag == "carrefour",
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                activeSampleTag = "carrefour"
                                loadParsedReceipt(onParseOcrLines(ReceiptOcrParser.sampleCarrefourEurLines))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SampleReceiptChip(
                            label = "Esselunga (Ý)",
                            selected = activeSampleTag == "esselunga",
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                activeSampleTag = "esselunga"
                                loadParsedReceipt(onParseOcrLines(ReceiptOcrParser.sampleEsselungaItLines))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 3. Processing Indicator
                if (isProcessing) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = tr(
                                    "Đang đọc hóa đơn bằng ML Kit trên thiết bị...",
                                    "Running on-device ML Kit OCR..."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 4a. Info Banner
                infoMessage?.let { msg ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // 4b. Error Banner
                errorMessage?.let { msg ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF78350F)
                            )
                        }
                    }
                }

                // 5. Extracted Receipt Preview + Interactive Split & Quantity Editor Card
                if (parsedResult != null && splitSummary != null) {
                    val result = parsedResult!!
                    val summary = splitSummary
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Merchant + Currency + Language + Date
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = result.merchantName ?: tr("Hóa đơn đã quét", "Scanned receipt"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val dateStr = result.transactionDate?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                                        val subMeta = buildString {
                                            dateStr?.let { append(it) }
                                            result.suggestedCategory?.let { cat ->
                                                if (isNotEmpty()) append(" · ")
                                                append(localizedCategoryName(cat.name))
                                            }
                                            result.suggestedAccount?.let { acc ->
                                                if (isNotEmpty()) append(" · ")
                                                append(localizedWalletName(acc.name))
                                            }
                                        }
                                        if (subMeta.isNotBlank()) {
                                            Text(
                                                text = subMeta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    result.detectedLanguage?.takeIf { it.isNotBlank() }?.let { code ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = code.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = result.currencyCode,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            // Grand Total & Split Breakdown Strip
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (summary.isSplitActive) {
                                                tr("Tổng cả hóa đơn", "Full receipt total")
                                            } else {
                                                tr("Tổng hóa đơn", "Receipt total")
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (summary.billTotalMinor > 0L) {
                                                CurrencyConverter.formatMoney(summary.billTotalMinor, result.currencyCode)
                                            } else {
                                                tr("Chưa nhận diện", "Not detected")
                                            },
                                            style = if (summary.isSplitActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    if (summary.isSplitActive) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                    Text(
                                                        text = tr("Phần của tôi", "My share"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = CurrencyConverter.formatMoney(summary.myShareMinor, result.currencyCode),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            Surface(
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                    Text(
                                                        text = tr("Nhóm nợ / Khác", "Others' share"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = CurrencyConverter.formatMoney(summary.othersOweMinor, result.currencyCode),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFB45309)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (result.totalMethod == TotalDetectionMethod.SMART_MAX_AMOUNT) {
                                        Text(
                                            text = tr(
                                                "Ước tính từ số tiền lớn nhất hợp lệ (đã lọc tiền khách đưa/tiền thừa) — hãy kiểm tra lại nhé.",
                                                "Estimated from the largest valid amount (cash tendered/change excluded) — please double-check."
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFB45309)
                                        )
                                    }
                                }
                            }

                            // Group Bill Splitting Controls (Even ÷N & Itemized Per-Item Split)
                            if (summary.billTotalMinor > 0L) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                                Icon(
                                                    imageVector = Icons.Rounded.Group,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = tr("Chia bill nhóm", "Split bill"),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .padding(2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                SplitTabPill(
                                                    label = tr("Chia đều", "Split even"),
                                                    selected = splitMode == ReceiptSplitMode.EVEN,
                                                    onClick = { splitMode = ReceiptSplitMode.EVEN }
                                                )
                                                if (editableItems.isNotEmpty()) {
                                                    SplitTabPill(
                                                        label = tr("Từng món", "By item"),
                                                        selected = splitMode == ReceiptSplitMode.ITEMIZED,
                                                        onClick = {
                                                            splitMode = ReceiptSplitMode.ITEMIZED
                                                            if (groupSize < 2) groupSize = 2
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (splitMode == ReceiptSplitMode.EVEN) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    listOf(1, 2, 3, 4).forEach { count ->
                                                        QuickCountChip(
                                                            label = if (count == 1) tr("1 mình", "Solo") else "${count}p",
                                                            selected = groupSize == count,
                                                            onClick = { groupSize = count }
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    MiniStepButton(
                                                        icon = Icons.Rounded.Remove,
                                                        enabled = groupSize > 1,
                                                        onClick = { groupSize = (groupSize - 1).coerceAtLeast(1) }
                                                    )
                                                    Text(
                                                        text = "$groupSize",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    MiniStepButton(
                                                        icon = Icons.Rounded.Add,
                                                        enabled = groupSize < 20,
                                                        onClick = { groupSize = (groupSize + 1).coerceAtMost(20) }
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tr("Đặt nhanh:", "Quick set:"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    QuickCountChip(
                                                        label = tr("Tất cả ÷1", "All ÷1"),
                                                        selected = editableItems.all { it.included && it.sharedBy == 1 },
                                                        onClick = {
                                                            editableItems = editableItems.map { it.copy(included = true, sharedBy = 1) }
                                                        }
                                                    )
                                                    QuickCountChip(
                                                        label = tr("Chia 2", "All ÷2"),
                                                        selected = editableItems.isNotEmpty() && editableItems.all { it.included && it.sharedBy == 2 },
                                                        onClick = {
                                                            groupSize = 2
                                                            editableItems = editableItems.map { it.copy(included = true, sharedBy = 2) }
                                                        }
                                                    )
                                                    QuickCountChip(
                                                        label = tr("Chia 3", "All ÷3"),
                                                        selected = editableItems.isNotEmpty() && editableItems.all { it.included && it.sharedBy == 3 },
                                                        onClick = {
                                                            groupSize = 3
                                                            editableItems = editableItems.map { it.copy(included = true, sharedBy = 3) }
                                                        }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = tr(
                                                    "Bỏ tích món của người khác hoặc bấm nút ÷1/÷2/÷3 trên từng món chung.",
                                                    "Untick others' items or tap ÷1/÷2/÷3 on shared items below."
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        // Save Mode Toggle when Split is Active (My Share vs I Paid Full Bill)
                                        if (summary.isSplitActive) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Text(
                                                    text = tr("Ghi vào ví:", "Save to wallet:"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    SaveModeOptionChip(
                                                        title = tr("Phần của tôi", "My share only"),
                                                        amount = CurrencyConverter.formatMoney(summary.myShareMinor, result.currencyCode),
                                                        selected = saveMode == ReceiptSplitSaveMode.MY_SHARE_ONLY,
                                                        onClick = { saveMode = ReceiptSplitSaveMode.MY_SHARE_ONLY },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    SaveModeOptionChip(
                                                        title = tr("Tôi trả cả bill", "I paid full bill"),
                                                        amount = CurrencyConverter.formatMoney(summary.billTotalMinor, result.currencyCode),
                                                        selected = saveMode == ReceiptSplitSaveMode.I_PAID_FULL_BILL,
                                                        onClick = { saveMode = ReceiptSplitSaveMode.I_PAID_FULL_BILL },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                summary.generatedNote?.let { memo ->
                                                    Text(
                                                        text = tr("Ghi chú tự động: $memo", "Auto note: $memo"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Transparent Cross-Currency Wallet Conversion Notice
                            val matchedWallet = result.suggestedAccount
                            if (matchedWallet != null &&
                                summary.finalSaveAmountMinor > 0L &&
                                !matchedWallet.currencyCode.equals(result.currencyCode, ignoreCase = true)
                            ) {
                                val convertedMinor = CurrencyConverter.convert(
                                    amountMinor = summary.finalSaveAmountMinor,
                                    fromCode = result.currencyCode,
                                    toCode = matchedWallet.currencyCode,
                                    ratesToVnd = exchangeRatesToVnd
                                )
                                val walletDisplay = localizedWalletName(matchedWallet.name)
                                val convFmt = CurrencyConverter.formatMoney(convertedMinor, matchedWallet.currencyCode)
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CurrencyExchange,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = tr(
                                                "Sẽ quy đổi sang ví $walletDisplay (${matchedWallet.currencyCode}) ≈ $convFmt",
                                                "Will convert to $walletDisplay (${matchedWallet.currencyCode}) ≈ $convFmt"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Editable Line Items Section + Offline Translate + Add Missing Item
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr(
                                        "Danh sách món (${editableItems.size})",
                                        "Items (${editableItems.size})"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (editableItems.isNotEmpty()) {
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable(enabled = !isTranslatingOffline) {
                                                    runOfflineTranslation()
                                                },
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isTranslatingOffline) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(11.dp),
                                                        strokeWidth = 1.8.dp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Translate,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (isTranslatingOffline) tr("Đang dịch...", "...") else tr("Dịch", "Translate"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { showAddItemRow = !showAddItemRow },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = tr("Thêm món", "Add item"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            if (showAddItemRow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newItemName,
                                        onValueChange = { newItemName = it },
                                        placeholder = { Text(tr("Tên món", "Item name"), style = MaterialTheme.typography.bodySmall) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    OutlinedTextField(
                                        value = newItemPriceText,
                                        onValueChange = { newItemPriceText = it },
                                        placeholder = { Text(result.currencyCode, style = MaterialTheme.typography.bodySmall) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val parsedMinor = CurrencyConverter.parseMajorInputToMinor(newItemPriceText, result.currencyCode)
                                                val clean = newItemName.trim()
                                                if (clean.isNotEmpty() && parsedMinor != null && parsedMinor > 0L) {
                                                    editableItems = editableItems + EditableReceiptItem(
                                                        id = "custom_${nextCustomItemSeq++}",
                                                        name = clean,
                                                        unitPriceMinor = parsedMinor,
                                                        quantity = 1,
                                                        included = true,
                                                        sharedBy = 1
                                                    )
                                                    newItemName = ""
                                                    newItemPriceText = ""
                                                    showAddItemRow = false
                                                }
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = tr("Thêm", "Add"),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (editableItems.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    editableItems.forEach { item ->
                                        val isItemized = splitMode == ReceiptSplitMode.ITEMIZED
                                        val rowAlpha = if (!isItemized || item.included) 1f else 0.48f
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .alpha(rowAlpha),
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                // Top line: optional checkbox + name + total/share price
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        if (isItemized) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                                    .background(
                                                                        if (item.included) MaterialTheme.colorScheme.primary
                                                                        else MaterialTheme.colorScheme.surface
                                                                    )
                                                                    .clickable {
                                                                        editableItems = editableItems.map {
                                                                            if (it.id == item.id) it.copy(included = !it.included) else it
                                                                        }
                                                                    },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                if (item.included) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.Check,
                                                                        contentDescription = null,
                                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                                        modifier = Modifier.size(14.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = item.name,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Medium,
                                                                textDecoration = if (isItemized && !item.included) TextDecoration.LineThrough else TextDecoration.None,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (!item.originalName.isNullOrBlank() &&
                                                                !item.originalName.equals(item.name, ignoreCase = true)
                                                            ) {
                                                                Text(
                                                                    text = item.originalName,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                            text = if (isItemized && item.included && item.sharedBy > 1) {
                                                                CurrencyConverter.formatMoney(item.myShareMinor(), result.currencyCode)
                                                            } else {
                                                                CurrencyConverter.formatMoney(item.lineTotalMinor, result.currencyCode)
                                                            },
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isItemized && item.included && item.sharedBy > 1) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            }
                                                        )
                                                        if (isItemized && item.included && item.sharedBy > 1) {
                                                            Text(
                                                                text = "/ ${CurrencyConverter.formatMoney(item.lineTotalMinor, result.currencyCode)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }

                                                // Bottom control line: Quantity (- / +) + per-item ÷k pill + delete
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        MiniStepButton(
                                                            icon = Icons.Rounded.Remove,
                                                            enabled = item.safeQuantity > 1,
                                                            onClick = {
                                                                editableItems = editableItems.map {
                                                                    if (it.id == item.id) it.copy(quantity = (it.safeQuantity - 1).coerceAtLeast(1)) else it
                                                                }
                                                            }
                                                        )
                                                        Text(
                                                            text = "×${item.safeQuantity}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        MiniStepButton(
                                                            icon = Icons.Rounded.Add,
                                                            enabled = item.safeQuantity < 99,
                                                            onClick = {
                                                                editableItems = editableItems.map {
                                                                    if (it.id == item.id) it.copy(quantity = (it.safeQuantity + 1).coerceAtMost(99)) else it
                                                                }
                                                            }
                                                        )
                                                        if (item.safeQuantity > 1) {
                                                            Text(
                                                                text = "@ ${CurrencyConverter.formatMoney(item.unitPriceMinor, result.currencyCode)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }

                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        if (isItemized && item.included) {
                                                            val maxCycle = groupSize.coerceAtLeast(4).coerceAtMost(10)
                                                            Surface(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        val nextDiv = if (item.safeSharedBy >= maxCycle) 1 else item.safeSharedBy + 1
                                                                        editableItems = editableItems.map {
                                                                            if (it.id == item.id) it.copy(sharedBy = nextDiv) else it
                                                                        }
                                                                    },
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = if (item.safeSharedBy > 1) {
                                                                    MaterialTheme.colorScheme.primaryContainer
                                                                } else {
                                                                    MaterialTheme.colorScheme.surface
                                                                },
                                                                border = BorderStroke(
                                                                    1.dp,
                                                                    if (item.safeSharedBy > 1) MaterialTheme.colorScheme.primary
                                                                    else MaterialTheme.colorScheme.outlineVariant
                                                                )
                                                            ) {
                                                                Text(
                                                                    text = if (item.safeSharedBy == 1) {
                                                                        tr("Của tôi (÷1)", "Mine (÷1)")
                                                                    } else {
                                                                        tr("Chia ${item.safeSharedBy}", "÷${item.safeSharedBy}")
                                                                    },
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (item.safeSharedBy > 1) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                    },
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                        }
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = tr("Xóa món", "Remove item"),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .clickable {
                                                                    editableItems = editableItems.filterNot { it.id == item.id }
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Primary CTA when a receipt is ready
            if (parsedResult != null && splitSummary != null && (parsedResult!!.hasExtractedData || splitSummary.finalSaveAmountMinor > 0L)) {
                val result = parsedResult!!
                val summary = splitSummary
                val ctaAmountStr = if (summary.finalSaveAmountMinor > 0L) {
                    CurrencyConverter.formatMoney(summary.finalSaveAmountMinor, result.currencyCode)
                } else null
                val ctaLabel = when {
                    summary.isSplitActive && saveMode == ReceiptSplitSaveMode.MY_SHARE_ONLY && ctaAmountStr != null ->
                        tr("Điền phần tôi · $ctaAmountStr", "Fill my share · $ctaAmountStr")
                    summary.isSplitActive && saveMode == ReceiptSplitSaveMode.I_PAID_FULL_BILL && ctaAmountStr != null ->
                        tr("Điền trả hộ · $ctaAmountStr", "Fill full bill · $ctaAmountStr")
                    ctaAmountStr != null ->
                        tr("Điền vào giao dịch · $ctaAmountStr", "Fill transaction · $ctaAmountStr")
                    else -> tr("Điền vào giao dịch", "Fill transaction")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            val applied = ReceiptSplitCalculator.buildAppliedResult(
                                baseResult = result,
                                items = editableItems,
                                summary = summary,
                                mode = splitMode,
                                saveMode = saveMode,
                                groupSize = groupSize
                            )
                            onApplyReceipt(applied)
                        },
                        enabled = summary.finalSaveAmountMinor > 0L || result.hasExtractedData,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = ctaLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun QuickCountChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SaveModeOptionChip(
    title: String,
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniStepButton(
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun ScannerSourceTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SampleReceiptChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
