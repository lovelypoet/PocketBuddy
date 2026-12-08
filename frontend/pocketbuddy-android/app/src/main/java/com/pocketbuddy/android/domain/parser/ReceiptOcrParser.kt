package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.LocalDate
import kotlin.math.abs

/**
 * Platform-independent 2D bounding-box text line extracted from on-device OCR (ML Kit).
 * Keeping this pure Kotlin allows exhaustive JVM unit testing of 2D row reconstruction.
 */
data class OcrTextLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

data class ParsedReceiptItem(
    val name: String,
    val unitPriceMinor: Long,
    val quantity: Double = 1.0
)

data class ReceiptParseResult(
    val merchantName: String?,
    val currencyCode: String,
    val totalAmountMinor: Long?,
    val transactionDate: LocalDate?,
    val items: List<ParsedReceiptItem>,
    val suggestedCategory: CategoryEntity?,
    val suggestedAccount: AccountEntity?,
    val rawLineCount: Int
) {
    val hasExtractedData: Boolean
        get() = (totalAmountMinor != null && totalAmountMinor > 0L) || items.isNotEmpty() || !merchantName.isNullOrBlank()
}

/**
 * Pure-Kotlin 2D Spatial Receipt Parser.
 *
 * Groups OCR bounding-box lines by vertical alignment (`centerY`) into horizontal receipt rows,
 * sorts tokens left-to-right, identifies currency (`VND`, `EUR`, `USD`, `GBP`, `JPY`),
 * extracts merchant, date, grand total, and itemized line items while filtering VAT/change/footer noise.
 */
object ReceiptOcrParser {

    private data class OcrRow(
        val lines: List<OcrTextLine>,
        val avgCenterY: Float
    ) {
        val fullText: String = lines.joinToString(" ") { it.text.trim() }.replace(Regex("""\s+"""), " ").trim()
    }

    private data class ExtractedPrice(
        val amountMinor: Long,
        val matchRange: IntRange
    )

    // Note: Avoid \b? or quantified zero-width assertions (Android ART ICU compatibility)
    private val dateDmyRegex = Regex("""(?<![0-9])(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})(?![0-9])""")
    private val dateYmdRegex = Regex("""(?<![0-9])(20\d{2})[/.\-](\d{1,2})[/.\-](\d{1,2})(?![0-9])""")

    private val decimalPriceRegex = Regex(
        """(?<![0-9])(?:[€$£]\s*)?(\d{1,5})[.,](\d{2})(?:\s*(?:€|eur|\$|usd|£|gbp))?(?![0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val vndGroupedPriceRegex = Regex(
        """(?<![0-9])(\d{1,3}(?:[.,]\d{3})+)(?:\s*(?:đ|d|vnd|vnđ))?(?![0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val vndSuffixedPlainRegex = Regex(
        """(?<![0-9])(\d{4,9})\s*(?:đ|vnd|vnđ)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val jpyPriceRegex = Regex(
        """(?<![0-9])(?:¥\s*)?(\d{1,3}(?:,\d{3})+|\d{2,7})(?:\s*(?:¥|jpy))?(?![0-9])""",
        RegexOption.IGNORE_CASE
    )

    private val strongTotalKeywords = listOf(
        "tong cong", "tong thanh toan", "thanh toan", "phai tra", "tong tien",
        "cong tien hang", "tong hoa don", "total ttc", "net a payer", "montant total",
        "grand total", "amount due", "balance due", "total due", "total"
    )

    private val excludedTotalKeywords = listOf(
        "subtotal", "sub total", "sub-total", "sous-total", "sous total",
        "tam tinh", "tong sl", "tong so luong", "total qty", "total items", "so luong"
    )

    private val nonItemKeywords = listOf(
        "tong cong", "tong tien", "tong thanh toan", "thanh toan", "phai tra", "tam tinh",
        "total", "subtotal", "sub-total", "sous-total", "net a payer",
        "tien khach", "khach dua", "tien mat", "tien thua", "tra lai", "thoi lai",
        "change", "cash", "card", "visa", "mastercard", "cb ", "sans contact", "bank",
        "vat", "tva", "thue", "tax", "gtgt",
        "giam gia", "chiet khau", "khuyen mai", "discount", "saving", "voucher",
        "diem tich", "tich diem", "points", "member",
        "hoa don", "phieu thanh toan", "phieu tinh tien", "receipt", "invoice",
        "mst", "ma so thue", "siret", "hotline", "tel", "sdt", "dien thoai",
        "cam on", "hen gap lai", "merci", "thank you", "welcome",
        "ngay", "gio", "date", "time", "thu ngan", "cashier", "quay", "so hd",
        "ten hang", "don gia", "thanh tien", "so luong", "sl ", "dvt", "qty", "price"
    )

    private val headerSkipKeywords = listOf(
        "hoa don", "phieu thanh toan", "phieu tinh tien", "receipt", "invoice",
        "mst", "ma so thue", "siret", "sdt", "tel", "hotline", "dc:", "dia chi",
        "address", "ngay", "date", "gio", "thu ngan", "cashier", "quay", "so hd"
    )

    fun parse(
        lines: List<OcrTextLine>,
        categories: List<CategoryEntity>,
        accounts: List<AccountEntity>,
        learnedRules: List<KeywordRuleEntity> = emptyList(),
        history: List<TransactionDetail> = emptyList(),
        defaultCurrency: String = "VND"
    ): ReceiptParseResult {
        val cleanLines = lines.filter { it.text.isNotBlank() }
        if (cleanLines.isEmpty()) {
            return ReceiptParseResult(
                merchantName = null,
                currencyCode = defaultCurrency,
                totalAmountMinor = null,
                transactionDate = null,
                items = emptyList(),
                suggestedCategory = null,
                suggestedAccount = accounts.firstOrNull { it.currencyCode.equals(defaultCurrency, ignoreCase = true) }
                    ?: accounts.firstOrNull(),
                rawLineCount = 0
            )
        }

        val rows = groupIntoRows(cleanLines)
        val allText = rows.joinToString("\n") { it.fullText }
        val currencyCode = detectCurrency(allText, defaultCurrency)
        val merchant = extractMerchant(rows)
        val date = extractDate(rows)
        val total = extractTotal(rows, currencyCode)
        val items = extractLineItems(rows, currencyCode, merchant, total)
        val resolvedTotal = total ?: items.sumOf { it.unitPriceMinor }.takeIf { it > 0L }

        val merchantCategory = merchant?.takeIf { it.isNotBlank() }?.let { m ->
            VietnameseQuickAddParser.predictCategory(
                normalizedText = FormatUtils.normalizeVietnamese(m),
                type = TransactionType.EXPENSE,
                categories = categories,
                learnedRules = learnedRules,
                history = history,
                fallbackToDefault = false
            )
        }
        val categoryPrompt = buildString {
            merchant?.let { append(it).append(' ') }
            items.take(6).forEach { append(it.name).append(' ') }
        }.trim()
        val normalizedPrompt = FormatUtils.normalizeVietnamese(categoryPrompt.ifBlank { allText })
        val suggestedCategory = merchantCategory ?: VietnameseQuickAddParser.predictCategory(
            normalizedText = normalizedPrompt,
            type = TransactionType.EXPENSE,
            categories = categories,
            learnedRules = learnedRules,
            history = history,
            fallbackToDefault = true
        )
        val suggestedAccount = accounts.firstOrNull { it.currencyCode.equals(currencyCode, ignoreCase = true) }
            ?: accounts.firstOrNull()

        return ReceiptParseResult(
            merchantName = merchant,
            currencyCode = currencyCode,
            totalAmountMinor = resolvedTotal,
            transactionDate = date,
            items = items,
            suggestedCategory = suggestedCategory,
            suggestedAccount = suggestedAccount,
            rawLineCount = cleanLines.size
        )
    }

    private fun groupIntoRows(lines: List<OcrTextLine>): List<OcrRow> {
        val heights = lines.map { it.height }.sorted()
        val medianHeight = heights[heights.size / 2]
        val yTolerance = (medianHeight * 0.65f).coerceAtLeast(8f)

        val sortedByY = lines.sortedBy { it.centerY }
        val buckets = mutableListOf<MutableList<OcrTextLine>>()

        for (line in sortedByY) {
            val target = buckets.lastOrNull()?.let { bucket ->
                val avgY = bucket.map { it.centerY }.average().toFloat()
                if (abs(line.centerY - avgY) <= yTolerance) bucket else null
            }
            if (target != null) {
                target.add(line)
            } else {
                buckets.add(mutableListOf(line))
            }
        }

        return buckets.map { bucket ->
            val ordered = bucket.sortedBy { it.left }
            OcrRow(
                lines = ordered,
                avgCenterY = ordered.map { it.centerY }.average().toFloat()
            )
        }
    }

    private fun detectCurrency(allText: String, defaultCurrency: String): String {
        val norm = FormatUtils.normalizeVietnamese(allText)
        return when {
            allText.contains('€') || containsWord(norm, "eur") || containsWord(norm, "euro") ||
                containsWord(norm, "ttc") || containsWord(norm, "tva") -> "EUR"
            allText.contains('£') || containsWord(norm, "gbp") -> "GBP"
            allText.contains('¥') || containsWord(norm, "jpy") -> "JPY"
            allText.contains('$') || containsWord(norm, "usd") -> "USD"
            allText.contains('đ', ignoreCase = true) || containsWord(norm, "vnd") ||
                containsWord(norm, "tong cong") || containsWord(norm, "thanh toan") ||
                vndGroupedPriceRegex.containsMatchIn(allText) -> "VND"
            else -> SupportedCurrencies.of(defaultCurrency).code
        }
    }

    private fun extractMerchant(rows: List<OcrRow>): String? {
        for (row in rows.take(5)) {
            val text = row.fullText.trim()
            if (text.length < 3 || text.length > 48) continue
            val norm = FormatUtils.normalizeVietnamese(text)
            if (headerSkipKeywords.any { norm.contains(it) }) continue
            // Skip lines that are mostly digits, dates, or punctuation
            val letterCount = text.count { it.isLetter() }
            if (letterCount < 3 || letterCount * 2 < text.replace(" ", "").length) continue
            // Skip street addresses
            if (norm.startsWith("so ") || norm.contains("phuong ") || norm.contains("quan ") ||
                norm.contains("rue ") || norm.contains("avenue ") || norm.contains("boulevard ")
            ) continue
            return prettifyMerchant(text)
        }
        return null
    }

    private fun prettifyMerchant(raw: String): String {
        val cleaned = raw.replace(Regex("""[=*#_~]{2,}"""), "").trim()
        val isAllUpper = cleaned.any { it.isLetter() } && cleaned.filter { it.isLetter() }.all { it.isUpperCase() }
        if (!isAllUpper) return cleaned
        return cleaned.split(" ").joinToString(" ") { word ->
            if (word.length <= 2 && word.all { it.isUpperCase() }) word
            else word.lowercase().replaceFirstChar { it.titlecase() }
        }
    }

    private fun extractDate(rows: List<OcrRow>): LocalDate? {
        for (row in rows) {
            val text = row.fullText
            dateYmdRegex.find(text)?.let { m ->
                val y = m.groupValues[1].toIntOrNull()
                val mo = m.groupValues[2].toIntOrNull()
                val d = m.groupValues[3].toIntOrNull()
                if (y != null && mo != null && d != null && y in 2015..2035 && mo in 1..12 && d in 1..31) {
                    runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { return it }
                }
            }
            dateDmyRegex.find(text)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                val mo = m.groupValues[2].toIntOrNull()
                val yRaw = m.groupValues[3].toIntOrNull()
                val y = when {
                    yRaw == null -> null
                    yRaw < 100 -> 2000 + yRaw
                    else -> yRaw
                }
                if (y != null && mo != null && d != null && y in 2015..2035 && mo in 1..12 && d in 1..31) {
                    runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractTotal(rows: List<OcrRow>, currencyCode: String): Long? {
        // Scan bottom-up so the final Grand Total beats earlier subtotals
        for (i in rows.lastIndex downTo 0) {
            val norm = FormatUtils.normalizeVietnamese(rows[i].fullText)
            if (excludedTotalKeywords.any { norm.contains(it) }) continue
            val isTotalRow = strongTotalKeywords.any { kw ->
                if (kw == "total") containsWord(norm, "total") else norm.contains(kw)
            }
            if (!isTotalRow) continue

            val pricesOnRow = extractPrices(rows[i].fullText, currencyCode)
            if (pricesOnRow.isNotEmpty()) {
                return pricesOnRow.last().amountMinor
            }
            // Some receipts print TOTAL on one line and the bold number on the next row
            if (i + 1 < rows.size) {
                val nextPrices = extractPrices(rows[i + 1].fullText, currencyCode)
                if (nextPrices.isNotEmpty()) {
                    return nextPrices.last().amountMinor
                }
            }
        }
        return null
    }

    private fun extractLineItems(
        rows: List<OcrRow>,
        currencyCode: String,
        merchantName: String?,
        grandTotalMinor: Long?
    ): List<ParsedReceiptItem> {
        val normMerchant = merchantName?.let { FormatUtils.normalizeVietnamese(it) }.orEmpty()
        val items = mutableListOf<ParsedReceiptItem>()

        for (row in rows) {
            val text = row.fullText
            val norm = FormatUtils.normalizeVietnamese(text)
            if (norm.isBlank()) continue
            if (normMerchant.isNotEmpty() && norm == normMerchant) continue
            if (nonItemKeywords.any { kw -> norm.contains(kw) }) continue
            // Skip lines that look like pure dates or phone numbers
            if (dateDmyRegex.containsMatchIn(text) || dateYmdRegex.containsMatchIn(text)) continue

            val prices = extractPrices(text, currencyCode)
            if (prices.isEmpty()) continue

            val rightmost = prices.last()
            if (rightmost.amountMinor <= 0L) continue
            // Sanity check: single line item shouldn't exceed grandTotal when grandTotal is known
            if (grandTotalMinor != null && grandTotalMinor > 0L && rightmost.amountMinor > grandTotalMinor) continue

            // Extract item name to the left of the first price token on the row
            val firstPriceStart = prices.first().matchRange.first
            var rawName = text.substring(0, firstPriceStart).trim()

            // Parse optional quantity prefix/suffix like "2x ", "x2 ", "2 x "
            var qtyPrefix: String? = null
            val qtyLeadMatch = Regex("""^(\d{1,2})\s*[xX×]\s+""").find(rawName)
            if (qtyLeadMatch != null) {
                val qtyVal = qtyLeadMatch.groupValues[1].toIntOrNull() ?: 1
                if (qtyVal > 1) qtyPrefix = "${qtyVal}× "
                rawName = rawName.removeRange(qtyLeadMatch.range).trim()
            } else {
                val qtyTrailMatch = Regex("""\s+[xX×]?\s*(\d{1,2})\s*$""").find(rawName)
                if (qtyTrailMatch != null && prices.size >= 2) {
                    val qtyVal = qtyTrailMatch.groupValues[1].toIntOrNull() ?: 1
                    if (qtyVal > 1) qtyPrefix = "${qtyVal}× "
                    rawName = rawName.removeRange(qtyTrailMatch.range).trim()
                }
            }

            // Strip leading line index or short SKU (e.g. "1. ", "01 ")
            rawName = rawName
                .replace(Regex("""^\d{1,2}[.)]\s+"""), "")
                .replace(Regex("""[.:;\-–]+$"""), "")
                .trim()

            val letterCount = rawName.count { it.isLetter() }
            if (rawName.length < 2 || letterCount < 2) continue

            val finalName = if (qtyPrefix != null) "$qtyPrefix$rawName" else rawName
            items += ParsedReceiptItem(
                name = finalName,
                unitPriceMinor = rightmost.amountMinor,
                quantity = 1.0
            )
        }
        return items
    }

    private fun extractPrices(text: String, currencyCode: String): List<ExtractedPrice> {
        val results = mutableListOf<ExtractedPrice>()
        when (currencyCode.uppercase()) {
            "VND" -> {
                val grouped = vndGroupedPriceRegex.findAll(text).toList()
                for (m in grouped) {
                    val digits = m.groupValues[1].replace(".", "").replace(",", "")
                    val value = digits.toLongOrNull() ?: continue
                    if (value in 1_000L..500_000_000L) {
                        results += ExtractedPrice(value, m.range)
                    }
                }
                val suffixed = vndSuffixedPlainRegex.findAll(text).toList()
                for (m in suffixed) {
                    if (results.any { it.matchRange.first <= m.range.last && m.range.first <= it.matchRange.last }) continue
                    val value = m.groupValues[1].toLongOrNull() ?: continue
                    if (value in 1_000L..500_000_000L) {
                        results += ExtractedPrice(value, m.range)
                    }
                }
            }
            "JPY" -> {
                for (m in jpyPriceRegex.findAll(text)) {
                    val digits = m.groupValues[1].replace(",", "")
                    val value = digits.toLongOrNull() ?: continue
                    if (value in 50L..5_000_000L) {
                        results += ExtractedPrice(value, m.range)
                    }
                }
            }
            else -> {
                // EUR, USD, GBP (2 decimal digits)
                for (m in decimalPriceRegex.findAll(text)) {
                    val major = m.groupValues[1].toLongOrNull() ?: continue
                    val minor = m.groupValues[2].toLongOrNull() ?: continue
                    val totalMinor = major * 100L + minor
                    if (totalMinor in 1L..50_000_000L) {
                        results += ExtractedPrice(totalMinor, m.range)
                    }
                }
            }
        }
        return results.sortedBy { it.matchRange.first }
    }

    private fun containsWord(haystack: String, word: String): Boolean {
        val escaped = Regex.escape(word)
        return Regex("""(?<![a-z0-9])$escaped(?![a-z0-9])""").containsMatchIn(haystack)
    }

    /**
     * Built-in realistic 2D OCR bounding-box samples (Vietnamese WinMart VND & French Carrefour EUR)
     * so users & reviewers can preview 2D line-item extraction in 1 tap without needing a paper receipt.
     */
    val sampleWinMartVndLines: List<OcrTextLine> = listOf(
        OcrTextLine("WinMart+ Cầu Giấy", 120, 40, 680, 82),
        OcrTextLine("PHIẾU THANH TOÁN", 200, 96, 600, 128),
        OcrTextLine("Ngày: 08/12/2026 11:42", 40, 140, 460, 170),
        OcrTextLine("Sữa tươi Vinamilk 1L", 40, 200, 460, 232),
        OcrTextLine("36.000", 610, 203, 740, 234),
        OcrTextLine("Thịt ba chỉ MeatDeli", 40, 250, 470, 282),
        OcrTextLine("89.000", 610, 252, 740, 284),
        OcrTextLine("Rau cải ngọt hữu cơ", 40, 300, 460, 332),
        OcrTextLine("22.000", 610, 302, 740, 333),
        OcrTextLine("2x Bánh mì sandwich", 40, 350, 460, 382),
        OcrTextLine("38.000", 610, 351, 740, 383),
        OcrTextLine("TỔNG CỘNG", 40, 420, 310, 456),
        OcrTextLine("185.000 đ", 560, 422, 740, 458),
        OcrTextLine("Tiền khách đưa", 40, 470, 340, 500),
        OcrTextLine("200.000", 600, 472, 740, 502),
        OcrTextLine("Tiền thừa", 40, 515, 260, 545),
        OcrTextLine("15.000", 620, 517, 740, 547),
        OcrTextLine("Cảm ơn quý khách!", 180, 580, 620, 610)
    )

    val sampleCarrefourEurLines: List<OcrTextLine> = listOf(
        OcrTextLine("CARREFOUR EXPRESS PARIS", 90, 40, 710, 82),
        OcrTextLine("14 Rue de Tolbiac 75013", 140, 96, 660, 126),
        OcrTextLine("Date: 08/12/2026 18:15", 40, 140, 430, 170),
        OcrTextLine("Baguette Tradition", 40, 200, 440, 230),
        OcrTextLine("1,40 €", 620, 202, 740, 232),
        OcrTextLine("Lait Bio Demi-Ecreme", 40, 248, 470, 278),
        OcrTextLine("1,85 €", 620, 250, 740, 280),
        OcrTextLine("2x Avocats Hass", 40, 296, 420, 326),
        OcrTextLine("3,50 €", 620, 298, 740, 328),
        OcrTextLine("Cafe Espresso Grains", 40, 344, 470, 374),
        OcrTextLine("4,25 €", 620, 346, 740, 376),
        OcrTextLine("TOTAL TTC", 40, 412, 290, 448),
        OcrTextLine("11,00 €", 590, 414, 740, 450),
        OcrTextLine("TVA 5.5%", 40, 464, 240, 492),
        OcrTextLine("0,57 €", 620, 466, 740, 494),
        OcrTextLine("CB SANS CONTACT", 40, 510, 360, 540),
        OcrTextLine("11,00 €", 590, 512, 740, 542),
        OcrTextLine("MERCI DE VOTRE VISITE", 160, 575, 640, 605)
    )
}
