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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.parser.OcrTextLine
import com.pocketbuddy.android.domain.parser.ReceiptOcrParser
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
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
    val financeColors = LocalFinanceColors.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var isProcessing by remember { mutableStateOf(false) }
    var isTranslatingOffline by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var parsedResult by remember { mutableStateOf<ReceiptParseResult?>(null) }
    var activeSampleTag by remember { mutableStateOf<String?>(null) }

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
                        errorMessage = lang.tr(
                            "Không tìm thấy chữ rõ ràng trên ảnh. Hãy chụp gần hóa đơn và đủ ánh sáng nhé.",
                            "No readable text detected. Try a sharper, well-lit photo of the receipt."
                        )
                    } else {
                        val parsed = onParseOcrLines(lines)
                        parsedResult = parsed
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
        if (isTranslatingOffline || current.items.isEmpty()) return
        scope.launch {
            isTranslatingOffline = true
            errorMessage = null
            infoMessage = null
            ReceiptTranslationHelper.translateReceiptOffline(current, lang).fold(
                onSuccess = { translated ->
                    parsedResult = translated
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
                            "Đọc tổng tiền & dịch tên món 100% trên máy · Hỗ trợ VI, EN, FR, IT, DE, ES",
                            "100% private on-device OCR & translation · Supports VI, EN, FR, IT, DE, ES"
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
                    .heightIn(max = 550.dp)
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
                        text = tr("Hoặc xem thử hóa đơn mẫu (kèm dịch Offline):", "Or preview a multilingual sample receipt:"),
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
                                parsedResult = onParseOcrLines(ReceiptOcrParser.sampleWinMartVndLines)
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
                                parsedResult = onParseOcrLines(ReceiptOcrParser.sampleCarrefourEurLines)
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
                                parsedResult = onParseOcrLines(ReceiptOcrParser.sampleEsselungaItLines)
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

                // 4a. Info Banner (translation feedback)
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

                // 5. Extracted Receipt Preview Card
                parsedResult?.let { result ->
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
                            // Merchant + Currency + Detected Language + Date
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

                            // Grand Total Strip
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("Tổng hóa đơn", "Receipt total"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = result.totalAmountMinor?.let {
                                                CurrencyConverter.formatMoney(it, result.currencyCode)
                                            } ?: tr("Chưa nhận diện", "Not detected"),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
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

                            // Transparent Cross-Currency Wallet Conversion Notice
                            val matchedWallet = result.suggestedAccount
                            if (matchedWallet != null &&
                                result.totalAmountMinor != null &&
                                !matchedWallet.currencyCode.equals(result.currencyCode, ignoreCase = true)
                            ) {
                                val convertedMinor = CurrencyConverter.convert(
                                    amountMinor = result.totalAmountMinor,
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

                            // Extracted Line Items List + 1-Tap Offline ML Kit Translate
                            if (result.items.isNotEmpty()) {
                                val itemsSum = result.items.sumOf { it.unitPriceMinor }
                                val isExactMatch = result.totalAmountMinor != null && itemsSum == result.totalAmountMinor
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr(
                                            "Đã nhận diện ${result.items.size} món",
                                            "Extracted items (${result.items.size})"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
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
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isTranslatingOffline) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(12.dp),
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
                                                    text = if (isTranslatingOffline) {
                                                        tr("Đang dịch...", "Translating...")
                                                    } else {
                                                        tr("Dịch tên món", "Translate")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isExactMatch) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                                contentDescription = null,
                                                tint = if (isExactMatch) financeColors.income else Color(0xFFB45309),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isExactMatch) {
                                                    tr("Khớp tổng", "Matched")
                                                } else {
                                                    tr("Kiểm tra", "Check")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isExactMatch) financeColors.income else Color(0xFFB45309)
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    result.items.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (item.originalName != null) FontWeight.Medium else FontWeight.Normal,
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
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = CurrencyConverter.formatMoney(item.unitPriceMinor, result.currencyCode),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Primary CTA when a receipt is ready
            if (parsedResult != null && parsedResult!!.hasExtractedData) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tr(
                            "Kiểm tra nhanh cửa hàng & từng món — bạn có thể chỉnh sửa chi tiết ở bước tiếp theo.",
                            "Quickly verify merchant & items — you can edit every detail on the next step."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { parsedResult?.let(onApplyReceipt) },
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
                            text = tr("Điền vào giao dịch", "Fill transaction"),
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
