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

enum class TotalDetectionMethod {
    KEYWORD_MATCH,
    ITEM_SUM,
    SMART_MAX_AMOUNT,
    NONE
}

data class ParsedReceiptItem(
    val name: String,
    val unitPriceMinor: Long,
    val quantity: Double = 1.0,
    val originalName: String? = null
)

data class ReceiptParseResult(
    val merchantName: String?,
    val currencyCode: String,
    val totalAmountMinor: Long?,
    val transactionDate: LocalDate?,
    val items: List<ParsedReceiptItem>,
    val suggestedCategory: CategoryEntity?,
    val suggestedAccount: AccountEntity?,
    val rawLineCount: Int,
    val totalMethod: TotalDetectionMethod = TotalDetectionMethod.NONE,
    val detectedLanguage: String? = null,
    val suggestedNote: String? = null
) {
    val hasExtractedData: Boolean
        get() = (totalAmountMinor != null && totalAmountMinor > 0L) || items.isNotEmpty() || !merchantName.isNullOrBlank()
}

/**
 * Pure-Kotlin 2D Spatial Receipt Parser.
 *
 * Groups OCR bounding-box lines by vertical alignment (`centerY`) into horizontal receipt rows,
 * sorts tokens left-to-right, identifies currency (`VND`, `EUR`, `USD`, `GBP`, `JPY`),
 * extracts merchant, date, grand total (Tier 1 multilingual keywords -> Tier 2 item sum ->
 * Tier 3 filtered Smart Max-Amount fallback), and itemized line items across VI/EN/FR/IT/DE/ES.
 */
object ReceiptOcrParser {

    private data class OcrRow(
        val lines: List<OcrTextLine>,
        val avgCenterY: Float,
        val maxHeight: Int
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
    private val timeRegex = Regex("""(?<![0-9])\d{1,2}:\d{2}(?::\d{2})?(?![0-9])""")
    private val longCodeRegex = Regex("""(?<![0-9])\d{8,}(?![0-9])""")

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

    // Multi-word strong total keywords (substring match)
    private val strongTotalPhrases = listOf(
        // Vietnamese
        "tong cong", "tong thanh toan", "thanh toan", "phai tra", "tong tien",
        "cong tien hang", "tong hoa don",
        // French
        "total ttc", "net a payer", "total a payer", "montant total", "montant a payer", "a payer",
        // Italian
        "totale complessivo", "totale euro", "totale eur", "importo pagato",
        "importo totale", "totale dovuto", "totale da pagare",
        // German
        "gesamtbetrag", "zu zahlen", "endbetrag", "rechnungsbetrag", "summe eur",
        // Spanish
        "importe total", "total a pagar", "total pagar",
        // English
        "grand total", "amount due", "balance due", "total due", "amount paid"
    )

    // Single-word total keywords (strict word-boundary match so "subtotale" won't match "totale")
    private val strongTotalWords = listOf(
        "total", "totale", "gesamt", "summe"
    )

    private val excludedTotalPhrases = listOf(
        "subtotal", "sub total", "sub-total", "sous-total", "sous total",
        "subtotale", "sub-totale", "zwischensumme", "imponibile",
        "tam tinh", "tong sl", "tong so luong", "total qty", "total items", "so luong",
        "totale iva", "totale sconto", "totale punti", "totale articoli", "totale pezzi",
        "total tva", "totale contanti",
        "tien khach", "khach dua", "tien thua", "tra lai", "thoi lai",
        "a rendre", "monnaie rendue"
    )

    private val excludedTotalWords = listOf(
        "contanti", "contante", "resto", "especes", "rendu",
        "gegeben", "ruckgeld", "efectivo", "cambio", "change", "tendered", "netto"
    )

    // Rows that must NEVER be selected as Tier 3 Smart Max-Amount (cash tendered, change, tax, fiscal IDs)
    private val smartMaxExcludedPhrases = listOf(
        "tien khach", "khach dua", "tien mat", "tien thua", "tra lai", "thoi lai",
        "subtotal", "sub total", "sub-total", "sous-total", "sous total",
        "subtotale", "sub-totale", "zwischensumme", "imponibile",
        "giam gia", "chiet khau", "khuyen mai", "diem tich", "tich diem",
        "ma so thue", "partita iva", "p.iva", "codice fiscale", "c.f.",
        "documento commerciale", "a rendre", "sans contact", "kartenzahlung", "barzahlung",
        "so dien thoai", "dien thoai", "hotline", "so hd", "ma gd", "so phieu"
    )

    private val smartMaxExcludedWords = listOf(
        "contanti", "contante", "resto", "especes", "rendu", "monnaie",
        "gegeben", "ruckgeld", "efectivo", "cambio", "change", "cash", "tendered",
        "iva", "tva", "vat", "tax", "thue", "gtgt", "mwst", "ust",
        "sconto", "discount", "remise", "rabatt", "descuento", "voucher", "saving", "points",
        "mst", "siret", "cif", "nif", "tel", "sdt", "fax", "netto"
    )

    // Unambiguous multi-character phrases that mark non-item rows
    private val nonItemPhrases = listOf(
        "tong cong", "tong tien", "tong thanh toan", "thanh toan", "phai tra", "tam tinh",
        "subtotal", "sub-total", "sous-total", "subtotale", "sub-totale", "zwischensumme",
        "net a payer", "a payer", "totale complessivo", "importo pagato", "importo totale",
        "gesamtbetrag", "zu zahlen", "endbetrag", "importe total", "total a pagar",
        "tien khach", "khach dua", "tien mat", "tien thua", "tra lai", "thoi lai",
        "sans contact", "a rendre", "monnaie rendue", "carte bancaire",
        "partita iva", "p.iva", "codice fiscale", "documento commerciale", "pagobancomat",
        "barzahlung", "ec-karte", "kartenzahlung", "ust-id", "kassenbon", "vielen dank",
        "giam gia", "chiet khau", "khuyen mai", "discount", "saving", "voucher",
        "diem tich", "tich diem", "points", "member",
        "hoa don", "phieu thanh toan", "phieu tinh tien", "receipt", "invoice", "scontrino", "factura",
        "ma so thue", "siret", "hotline", "dien thoai",
        "cam on", "hen gap lai", "merci", "thank you", "welcome", "grazie", "arrivederci", "gracias", "vuelva pronto",
        "thu ngan", "cashier", "quay", "so hd", "operatore",
        "ten hang", "don gia", "thanh tien", "so luong", "dvt"
    )

    // Short tokens matched with strict word boundaries so e.g. "OLIVA" is NOT matched by "iva"!
    private val nonItemWords = listOf(
        "total", "totale", "gesamt", "summe", "imponibile", "netto",
        "contanti", "contante", "resto", "bancomat", "carta", "pagamento",
        "especes", "rendu", "monnaie", "cb", "visa", "mastercard", "cash", "card", "bank", "change", "tendered",
        "gegeben", "ruckgeld", "efectivo", "cambio", "tarjeta", "pagado",
        "vat", "tva", "iva", "thue", "tax", "gtgt", "mwst", "ust", "aliquota",
        "sconto", "risparmio", "omaggio", "remise", "reduction", "rabatt", "descuento", "ahorro",
        "mst", "tel", "sdt", "cif", "nif", "cassa", "danke",
        "ngay", "gio", "date", "time", "sl", "qty", "price"
    )

    private val headerSkipPhrases = listOf(
        "hoa don", "phieu thanh toan", "phieu tinh tien", "receipt", "invoice",
        "documento commerciale", "scontrino", "kassenbon", "factura",
        "ma so thue", "partita iva", "p.iva", "codice fiscale", "siret",
        "hotline", "dc:", "dia chi", "address", "thu ngan", "cashier", "so hd"
    )

    private val headerSkipWords = listOf(
        "mst", "sdt", "tel", "ngay", "date", "gio", "quay", "cassa", "cif", "nif"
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
                rawLineCount = 0,
                totalMethod = TotalDetectionMethod.NONE
            )
        }

        val heights = cleanLines.map { it.height }.sorted()
        val medianHeight = heights[heights.size / 2]
        val rows = groupIntoRows(cleanLines, medianHeight)
        val allText = rows.joinToString("\n") { it.fullText }
        val currencyCode = detectCurrency(allText, defaultCurrency)
        val merchant = extractMerchant(rows)
        val date = extractDate(rows)

        // Tier 1: Strong multilingual Total keyword match (bottom-up)
        val tier1Total = extractTotal(rows, currencyCode)

        // Extract line items using Tier 1 total as sanity upper bound if available
        val items = extractLineItems(rows, currencyCode, merchant, tier1Total, medianHeight)
        val itemsSum = items.sumOf { it.unitPriceMinor }.takeIf { it > 0L }

        // Tier 2 (item sum) & Tier 3 (Smart Max-Amount fallback for blurry/unlabelled totals)
        val (resolvedTotal, totalMethod) = when {
            tier1Total != null && tier1Total > 0L -> tier1Total to TotalDetectionMethod.KEYWORD_MATCH
            else -> {
                val smartMax = extractSmartMaxAmount(rows, currencyCode, medianHeight)
                when {
                    items.size >= 2 && itemsSum != null && (smartMax == null || itemsSum >= smartMax) ->
                        itemsSum to TotalDetectionMethod.ITEM_SUM
                    smartMax != null && smartMax > 0L && (itemsSum == null || smartMax > itemsSum) ->
                        smartMax to TotalDetectionMethod.SMART_MAX_AMOUNT
                    itemsSum != null ->
                        itemsSum to TotalDetectionMethod.ITEM_SUM
                    else ->
                        null to TotalDetectionMethod.NONE
                }
            }
        }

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
            rawLineCount = cleanLines.size,
            totalMethod = totalMethod
        )
    }

    private fun groupIntoRows(lines: List<OcrTextLine>, medianHeight: Int): List<OcrRow> {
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
                avgCenterY = ordered.map { it.centerY }.average().toFloat(),
                maxHeight = ordered.maxOf { it.height }
            )
        }
    }

    private fun detectCurrency(allText: String, defaultCurrency: String): String {
        val norm = FormatUtils.normalizeVietnamese(allText)
        return when {
            allText.contains('€') || containsWord(norm, "eur") || containsWord(norm, "euro") ||
                containsWord(norm, "ttc") || containsWord(norm, "tva") || containsWord(norm, "iva") ||
                containsWord(norm, "mwst") || norm.contains("totale complessivo") ||
                norm.contains("scontrino") || norm.contains("kassenbon") ||
                norm.contains("importe total") -> "EUR"
            allText.contains('£') || containsWord(norm, "gbp") -> "GBP"
            allText.contains('¥') || containsWord(norm, "jpy") -> "JPY"
            allText.contains('$') || containsWord(norm, "usd") -> "USD"
            allText.contains('đ', ignoreCase = true) || containsWord(norm, "vnd") ||
                norm.contains("tong cong") || norm.contains("thanh toan") ||
                vndGroupedPriceRegex.containsMatchIn(allText) -> "VND"
            else -> SupportedCurrencies.of(defaultCurrency).code
        }
    }

    private fun extractMerchant(rows: List<OcrRow>): String? {
        for (row in rows.take(5)) {
            val text = row.fullText.trim()
            if (text.length < 3 || text.length > 48) continue
            val norm = FormatUtils.normalizeVietnamese(text)
            if (headerSkipPhrases.any { norm.contains(it) }) continue
            if (headerSkipWords.any { containsWord(norm, it) }) continue
            // Skip lines that are mostly digits, dates, or punctuation
            val letterCount = text.count { it.isLetter() }
            if (letterCount < 3 || letterCount * 2 < text.replace(" ", "").length) continue
            // Skip street addresses (VI/FR/IT/DE/ES)
            if (norm.startsWith("so ") || norm.contains("phuong ") || norm.contains("quan ") ||
                norm.contains("rue ") || norm.contains("avenue ") || norm.contains("boulevard ") ||
                norm.startsWith("via ") || norm.contains("piazza ") || norm.contains("corso ") ||
                norm.contains("str.") || norm.contains("strasse ") || norm.startsWith("calle ")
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
            if (excludedTotalPhrases.any { norm.contains(it) }) continue
            if (excludedTotalWords.any { containsWord(norm, it) }) continue
            val isTotalRow = strongTotalPhrases.any { norm.contains(it) } ||
                strongTotalWords.any { containsWord(norm, it) }
            if (!isTotalRow) continue

            val pricesOnRow = extractPrices(rows[i].fullText, currencyCode)
            if (pricesOnRow.isNotEmpty()) {
                return pricesOnRow.last().amountMinor
            }
            // Some receipts print TOTAL on one line and the bold number on the next row
            if (i + 1 < rows.size) {
                val nextNorm = FormatUtils.normalizeVietnamese(rows[i + 1].fullText)
                val nextIsExcluded = excludedTotalPhrases.any { nextNorm.contains(it) } ||
                    excludedTotalWords.any { containsWord(nextNorm, it) }
                if (!nextIsExcluded) {
                    val nextPrices = extractPrices(rows[i + 1].fullText, currencyCode)
                    if (nextPrices.isNotEmpty()) {
                        return nextPrices.last().amountMinor
                    }
                }
            }
        }
        return null
    }

    /**
     * Tier 3 Smart Max-Amount Fallback:
     * Only invoked when Tier 1 multilingual total keywords didn't match (e.g., blurred/crumpled TOTAL label).
     * Filters out Cash Tendered, Change, Tax/VAT, Discount, Subtotal, Dates, Timestamps, and Fiscal IDs/Barcodes,
     * then selects the largest safe monetary candidate (tie-breaking by taller font height and lower receipt position).
     */
    private fun extractSmartMaxAmount(
        rows: List<OcrRow>,
        currencyCode: String,
        medianHeight: Int
    ): Long? {
        data class Candidate(
            val amountMinor: Long,
            val isTallFont: Boolean,
            val rowIndex: Int
        )

        val candidates = mutableListOf<Candidate>()
        for (i in rows.indices) {
            val row = rows[i]
            val text = row.fullText
            val norm = FormatUtils.normalizeVietnamese(text)
            if (norm.isBlank()) continue
            if (smartMaxExcludedPhrases.any { norm.contains(it) }) continue
            if (smartMaxExcludedWords.any { containsWord(norm, it) }) continue
            if (dateDmyRegex.containsMatchIn(text) || dateYmdRegex.containsMatchIn(text)) continue
            if (longCodeRegex.containsMatchIn(text)) continue
            // Skip pure timestamp rows without currency cues
            if (timeRegex.containsMatchIn(text) && !text.contains('€') && !text.contains('$') && !text.contains('đ', ignoreCase = true)) {
                continue
            }

            val prices = extractPrices(text, currencyCode)
            if (prices.isEmpty()) continue
            val rowMax = prices.maxOf { it.amountMinor }
            if (rowMax <= 0L) continue

            candidates += Candidate(
                amountMinor = rowMax,
                isTallFont = row.maxHeight >= (medianHeight * 1.15f),
                rowIndex = i
            )
        }

        if (candidates.isEmpty()) return null
        return candidates
            .sortedWith(
                compareByDescending<Candidate> { it.amountMinor }
                    .thenByDescending { it.isTallFont }
                    .thenByDescending { it.rowIndex }
            )
            .first()
            .amountMinor
    }

    private fun extractLineItems(
        rows: List<OcrRow>,
        currencyCode: String,
        merchantName: String?,
        grandTotalMinor: Long?,
        medianHeight: Int
    ): List<ParsedReceiptItem> {
        val normMerchant = merchantName?.let { FormatUtils.normalizeVietnamese(it) }.orEmpty()
        val items = mutableListOf<ParsedReceiptItem>()

        for (row in rows) {
            // Double-height bold thermal font rows are headers or Grand Totals, never normal line items
            if (row.maxHeight >= (medianHeight * 1.30f)) continue
            val text = row.fullText
            val norm = FormatUtils.normalizeVietnamese(text)
            if (norm.isBlank()) continue
            if (normMerchant.isNotEmpty() && norm == normMerchant) continue
            if (nonItemPhrases.any { norm.contains(it) }) continue
            if (nonItemWords.any { containsWord(norm, it) }) continue
            // Skip lines that look like pure dates or phone numbers/barcodes
            if (dateDmyRegex.containsMatchIn(text) || dateYmdRegex.containsMatchIn(text)) continue
            if (longCodeRegex.containsMatchIn(text)) continue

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
     * Built-in realistic 2D OCR bounding-box samples (Vietnamese WinMart VND, French Carrefour EUR,
     * and Italian Esselunga EUR) so users can preview multilingual 2D extraction & translation in 1 tap.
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

    val sampleEsselungaItLines: List<OcrTextLine> = listOf(
        OcrTextLine("ESSELUNGA MILANO", 120, 40, 660, 82),
        OcrTextLine("Via Lorenteggio 219", 150, 96, 610, 124),
        OcrTextLine("P.IVA 01255720169", 160, 134, 580, 160),
        OcrTextLine("DOCUMENTO COMMERCIALE", 120, 170, 640, 198),
        OcrTextLine("09/12/2026 19:22", 40, 208, 390, 236),
        OcrTextLine("Olio Extra Vergine d'Oliva", 40, 260, 500, 290),
        OcrTextLine("6,50 €", 620, 262, 740, 292),
        OcrTextLine("Acqua Naturale 1.5L", 40, 308, 460, 338),
        OcrTextLine("1,45 €", 620, 310, 740, 340),
        OcrTextLine("Prosciutto Crudo Parma", 40, 356, 480, 386),
        OcrTextLine("4,20 €", 620, 358, 740, 388),
        OcrTextLine("Pasta Barilla Rigatoni", 40, 404, 470, 434),
        OcrTextLine("2,20 €", 620, 406, 740, 436),
        OcrTextLine("SUBTOTALE", 40, 462, 260, 490),
        OcrTextLine("14,35 €", 600, 464, 740, 492),
        OcrTextLine("TOTALE COMPLESSIVO", 40, 512, 420, 552),
        OcrTextLine("14,35 €", 580, 514, 740, 554),
        OcrTextLine("CONTANTI", 40, 568, 240, 596),
        OcrTextLine("20,00 €", 600, 570, 740, 598),
        OcrTextLine("RESTO", 40, 612, 200, 640),
        OcrTextLine("5,65 €", 620, 614, 740, 642),
        OcrTextLine("IVA 10% 1,30", 40, 658, 310, 684),
        OcrTextLine("GRAZIE E ARRIVEDERCI", 150, 710, 620, 738)
    )
}
