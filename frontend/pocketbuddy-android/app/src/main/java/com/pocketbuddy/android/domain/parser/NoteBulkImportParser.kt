package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.KeywordRuleEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionSource
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToLong

data class NoteImportEntry(
    val id: Int,
    val lineNumber: Int,
    val rawLine: String,
    val date: LocalDate,
    val transactionTimeMillis: Long,
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val note: String,
    val suggestedCategory: CategoryEntity?,
    val suggestedAccount: AccountEntity?,
    val isPossibleDuplicate: Boolean = false
)

enum class NoteSkipReason {
    NO_AMOUNT
}

data class NoteSkippedLine(
    val lineNumber: Int,
    val rawLine: String,
    val reason: NoteSkipReason = NoteSkipReason.NO_AMOUNT
)

data class NoteBulkParseResult(
    val entries: List<NoteImportEntry>,
    val skippedLines: List<NoteSkippedLine>,
    val dominantCurrency: String,
    val detectedDateCount: Int
)

/**
 * Parses multi-line personal expense notes (copied from Notes apps or loaded from .txt/.md/.csv files).
 *
 * Supports:
 * - Standalone date headers (e.g. `29/10/2026`, `3/10/2026`, `09/12`, `2026-10-29`, `7.10.2026`, `Hôm qua`)
 * - Inline dates on the same line (e.g. `09/12 ăn sáng bánh mì 25k`)
 * - Multi-currency units (`12.99€`, `24eu`, `13eu + 4.9eu`, `55k`, `1tr2`, `$15`, `£8`)
 * - Parenthetical memos (`(Có 2 ce + Hùng nợ 27)`) preserved in note without polluting amount/sign parsing
 * - Unitless decimal/small amounts (`Đi chợ tuần 4: 18.9`) inheriting the note's dominant currency
 * - Duplicate flagging (within the same note and against existing local transaction history)
 */
object NoteBulkImportParser {

    private val leadingBulletRegex = Regex("""^\s*(?:[•*–—]|-(?=\s+\D)|\d+[.)]\s+)\s*""")
    private val parenRegex = Regex("""\([^)]*\)""")

    // Standalone date header lines
    private val dmyHeaderRegex = Regex(
        """^(?:(?:ngày|ngay|date)\s+)?(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{2,4}))?\s*:?\s*(?:\([^)]*\))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val isoHeaderRegex = Regex(
        """^(?:(?:ngày|ngay|date)\s+)?(\d{4})[/.\-](\d{1,2})[/.\-](\d{1,2})\s*:?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val relativeHeaderRegex = Regex(
        """^(hôm nay|hom nay|hôm qua|hom qua|hôm kia|hom kia|today|yesterday)\s*:?\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Inline date prefix or token on a transaction line
    private val inlineIsoDateRegex = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
    private val inlineDmyDateRegex = Regex("""\b(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{2,4}))?\b""")

    // Explicit currency cues used to infer the note's dominant currency
    private val eurCueRegex = Regex("""(?<![a-z0-9/])(?:€\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:€|euros|euro|eur|eu)(?![a-z0-9/]))""", RegexOption.IGNORE_CASE)
    private val usdCueRegex = Regex("""(?<![a-z0-9/])(?:\$\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:\$|usd)(?![a-z0-9/]))""", RegexOption.IGNORE_CASE)
    private val gbpCueRegex = Regex("""(?<![a-z0-9/])(?:£\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:£|gbp)(?![a-z0-9/]))""", RegexOption.IGNORE_CASE)
    private val jpyCueRegex = Regex("""(?<![a-z0-9/])(?:¥\s*\d|\d+(?:[.,]\d{1,2})?\s*(?:¥|jpy)(?![a-z0-9/]))""", RegexOption.IGNORE_CASE)
    private val vndCueRegex = Regex("""(?<![a-z0-9/])\d+(?:[.,]\d+)?\s*(?:tr|triệu|trieu|củ|cu|k|nghìn|nghin|ngàn|ngan|đ|vnd|vnđ)(?![a-z0-9/])""", RegexOption.IGNORE_CASE)

    // Contextual non-money ordinal phrases ("tuần 4", "week 2", "tháng 10")
    private val contextualOrdinalRegex = Regex(
        """\b(tuần|tuan|week|tháng|thang|ngày|ngay|quận|quan|lần|lan|số|so|bước|buoc)\s+\d{1,2}\b""",
        RegexOption.IGNORE_CASE
    )

    // Unitless number or sum of numbers (e.g. "18.9", "13 + 4.9", "25")
    private val unitlessExpressionRegex = Regex(
        """([+-]?)\s*(\d+(?:[.,]\d{1,2})?)(?:\s*\+\s*(\d+(?:[.,]\d{1,2})?))*"""
    )
    private val unitlessSingleNumberRegex = Regex("""\d+(?:[.,]\d{1,2})?""")

    private data class DuplicateSignature(
        val date: LocalDate,
        val amountMinor: Long,
        val currencyCode: String,
        val normalizedNote: String
    )

    fun parse(
        rawText: String,
        categories: List<CategoryEntity>,
        accounts: List<AccountEntity>,
        learnedRules: List<KeywordRuleEntity> = emptyList(),
        history: List<TransactionDetail> = emptyList(),
        defaultCurrency: String = "VND",
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): NoteBulkParseResult {
        if (rawText.isBlank()) {
            return NoteBulkParseResult(
                entries = emptyList(),
                skippedLines = emptyList(),
                dominantCurrency = defaultCurrency,
                detectedDateCount = 0
            )
        }

        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val dominantCurrency = detectDominantCurrency(lines, defaultCurrency)

        val existingSignatures = history.mapTo(HashSet()) { detail ->
            val tx = detail.transaction
            DuplicateSignature(
                date = FormatUtils.toLocalDate(tx.transactionTimeMillis, zoneId),
                amountMinor = tx.amount,
                currencyCode = tx.currencyCode.uppercase(),
                normalizedNote = FormatUtils.normalizeVietnamese(tx.note.orEmpty())
            )
        }
        val batchSignatures = HashSet<DuplicateSignature>()

        var activeDate: LocalDate = now.toLocalDate()
        val seenDates = LinkedHashSet<LocalDate>()
        val perDateSequence = HashMap<LocalDate, Int>()
        val entries = mutableListOf<NoteImportEntry>()
        val skipped = mutableListOf<NoteSkippedLine>()
        var nextId = 1

        for ((idx, originalLine) in lines.withIndex()) {
            val lineNumber = idx + 1
            val trimmed = originalLine.trim()
            if (trimmed.isEmpty()) continue

            // 1. Check standalone date header line
            val headerDate = tryParseDateHeader(trimmed, now.toLocalDate())
            if (headerDate != null) {
                activeDate = headerDate
                seenDates += headerDate
                continue
            }

            // 2. Strip leading bullet markers (keep leading '+' if it indicates income)
            val withoutBullet = leadingBulletRegex.replace(trimmed, "").trim()
            if (withoutBullet.isEmpty()) continue

            // 3. Extract inline date (if any) before inspecting amounts
            val (inlineDate, withoutInlineDate) = extractInlineDate(withoutBullet, now.toLocalDate())
            val lineDate = inlineDate ?: activeDate
            seenDates += lineDate

            // 4. Separate parenthetical memos "(...)" so notes like "(Có 2 ce + Hùng nợ 27)"
            //    or "( Hùng nợ 18.9)" never pollute amount or sign detection, yet stay preserved in the final note.
            val parenNotes = parenRegex.findAll(withoutInlineDate)
                .map { normalizeParenthetical(it.value) }
                .filter { it.isNotBlank() }
                .toList()
            val coreText = parenRegex.replace(withoutInlineDate, " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

            if (coreText.isEmpty()) {
                skipped += NoteSkippedLine(lineNumber, trimmed)
                continue
            }

            val seq = perDateSequence[lineDate] ?: 0
            val lineTime = LocalTime.of(12, 0).plusMinutes((seq % 600).toLong())
            val lineDateTime = LocalDateTime.of(lineDate, lineTime)

            // 5. Primary parse using VietnameseQuickAddParser (handles explicit currency, sums, categories, wallets)
            val quick = VietnameseQuickAddParser.parse(
                input = coreText,
                categories = categories,
                accounts = accounts,
                learnedRules = learnedRules,
                history = history,
                source = TransactionSource.QUICK_TEXT,
                now = lineDateTime,
                zoneId = zoneId
            )

            val resolvedAmount: Long
            val resolvedCurrency: String
            val resolvedType: TransactionType
            val resolvedCoreNote: String
            val resolvedCategory: CategoryEntity?
            val resolvedAccount: AccountEntity?

            if (quick.amount != null && quick.amount > 0L) {
                resolvedAmount = quick.amount
                resolvedCurrency = quick.currencyCode
                resolvedType = if (quick.type == TransactionType.TRANSFER) TransactionType.EXPENSE else quick.type
                resolvedCoreNote = quick.note
                resolvedCategory = quick.suggestedCategory
                resolvedAccount = quick.suggestedAccount
            } else {
                // 6. Fallback: unitless decimal/small amount inheriting the note's dominant currency
                //    (e.g. "Đi chợ tuần 4: 18.9" in an EUR note -> 18.90 EUR)
                val fallback = tryExtractUnitlessAmount(coreText, dominantCurrency)
                if (fallback == null) {
                    skipped += NoteSkippedLine(lineNumber, trimmed)
                    continue
                }
                val (minorAmt, explicitSign, remainder) = fallback
                resolvedAmount = minorAmt
                resolvedCurrency = dominantCurrency
                val normRemainder = FormatUtils.normalizeVietnamese(remainder.ifBlank { coreText })
                resolvedType = when {
                    explicitSign == '+' -> TransactionType.INCOME
                    explicitSign == '-' -> TransactionType.EXPENSE
                    else -> quick.type.takeIf { it != TransactionType.TRANSFER } ?: TransactionType.EXPENSE
                }
                resolvedCoreNote = cleanNote(remainder).ifBlank { cleanNote(coreText) }
                resolvedCategory = VietnameseQuickAddParser.predictCategory(
                    normalizedText = normRemainder,
                    type = resolvedType,
                    categories = categories,
                    learnedRules = learnedRules,
                    history = history
                )
                resolvedAccount = accounts.firstOrNull { it.currencyCode.equals(resolvedCurrency, ignoreCase = true) }
                    ?: quick.suggestedAccount
                    ?: accounts.firstOrNull()
            }

            perDateSequence[lineDate] = seq + 1

            val finalNote = buildString {
                append(cleanNote(resolvedCoreNote))
                if (parenNotes.isNotEmpty()) {
                    if (isNotEmpty()) append(' ')
                    append(parenNotes.joinToString(" "))
                }
            }.ifBlank { resolvedCategory?.name ?: trimmed }

            val signature = DuplicateSignature(
                date = lineDate,
                amountMinor = resolvedAmount,
                currencyCode = resolvedCurrency.uppercase(),
                normalizedNote = FormatUtils.normalizeVietnamese(finalNote)
            )
            val isDuplicate = signature in existingSignatures || !batchSignatures.add(signature)

            entries += NoteImportEntry(
                id = nextId++,
                lineNumber = lineNumber,
                rawLine = trimmed,
                date = lineDate,
                transactionTimeMillis = FormatUtils.localDateTimeToMillis(lineDateTime, zoneId),
                type = resolvedType,
                amountMinor = resolvedAmount,
                currencyCode = resolvedCurrency,
                note = finalNote,
                suggestedCategory = resolvedCategory,
                suggestedAccount = resolvedAccount,
                isPossibleDuplicate = isDuplicate
            )
        }

        return NoteBulkParseResult(
            entries = entries,
            skippedLines = skipped,
            dominantCurrency = dominantCurrency,
            detectedDateCount = seenDates.size
        )
    }

    private fun detectDominantCurrency(lines: List<String>, fallback: String): String {
        val counts = linkedMapOf(
            "EUR" to 0,
            "USD" to 0,
            "GBP" to 0,
            "JPY" to 0,
            "VND" to 0
        )
        for (line in lines) {
            val outsideParens = parenRegex.replace(line, " ")
            counts["EUR"] = (counts["EUR"] ?: 0) + eurCueRegex.findAll(outsideParens).count()
            counts["USD"] = (counts["USD"] ?: 0) + usdCueRegex.findAll(outsideParens).count()
            counts["GBP"] = (counts["GBP"] ?: 0) + gbpCueRegex.findAll(outsideParens).count()
            counts["JPY"] = (counts["JPY"] ?: 0) + jpyCueRegex.findAll(outsideParens).count()
            counts["VND"] = (counts["VND"] ?: 0) + vndCueRegex.findAll(outsideParens).count()
        }
        val best = counts.maxByOrNull { it.value }
        return if (best != null && best.value > 0) best.key else fallback
    }

    internal fun tryParseDateHeader(trimmedLine: String, today: LocalDate): LocalDate? {
        val rel = relativeHeaderRegex.matchEntire(trimmedLine)
        if (rel != null) {
            val norm = FormatUtils.normalizeVietnamese(rel.groupValues[1])
            return when {
                norm.contains("hom kia") -> today.minusDays(2)
                norm.contains("hom qua") || norm == "yesterday" -> today.minusDays(1)
                else -> today
            }
        }

        val iso = isoHeaderRegex.matchEntire(trimmedLine)
        if (iso != null) {
            val y = iso.groupValues[1].toIntOrNull() ?: return null
            val m = iso.groupValues[2].toIntOrNull() ?: return null
            val d = iso.groupValues[3].toIntOrNull() ?: return null
            return runCatching { LocalDate.of(y, m, d) }.getOrNull()
        }

        val dmy = dmyHeaderRegex.matchEntire(trimmedLine)
        if (dmy != null) {
            val d = dmy.groupValues[1].toIntOrNull() ?: return null
            val m = dmy.groupValues[2].toIntOrNull() ?: return null
            val yRaw = dmy.groupValues[3].toIntOrNull()
            val y = when {
                yRaw == null -> today.year
                yRaw < 100 -> 2000 + yRaw
                else -> yRaw
            }
            if (m in 1..12 && d in 1..31) {
                return runCatching { LocalDate.of(y, m, d) }.getOrNull()
            }
        }

        return null
    }

    private fun extractInlineDate(line: String, today: LocalDate): Pair<LocalDate?, String> {
        val isoMatch = inlineIsoDateRegex.find(line)
        if (isoMatch != null) {
            val y = isoMatch.groupValues[1].toIntOrNull()
            val m = isoMatch.groupValues[2].toIntOrNull()
            val d = isoMatch.groupValues[3].toIntOrNull()
            if (y != null && m != null && d != null) {
                val parsed = runCatching { LocalDate.of(y, m, d) }.getOrNull()
                if (parsed != null) {
                    return parsed to line.removeRange(isoMatch.range).trim()
                }
            }
        }

        // Only match inline d/M(/yyyy) when separated by '/' or '-' (never '.' so decimals like "18.9" aren't mistaken for Sept 18!)
        val slashDateRegex = Regex("""\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b""")
        val dmyMatch = slashDateRegex.find(line)
        if (dmyMatch != null) {
            val d = dmyMatch.groupValues[1].toIntOrNull()
            val m = dmyMatch.groupValues[2].toIntOrNull()
            val yRaw = dmyMatch.groupValues[3].toIntOrNull()
            val y = when {
                yRaw == null -> today.year
                yRaw < 100 -> 2000 + yRaw
                else -> yRaw
            }
            if (d != null && m != null && m in 1..12 && d in 1..31) {
                val parsed = runCatching { LocalDate.of(y, m, d) }.getOrNull()
                if (parsed != null) {
                    return parsed to line.removeRange(dmyMatch.range).trim()
                }
            }
        }

        return null to line
    }

    private data class UnitlessMatch(
        val amountMinor: Long,
        val sign: Char?,
        val remainingText: String
    )

    private fun tryExtractUnitlessAmount(coreText: String, currencyCode: String): UnitlessMatch? {
        // Mask out contextual ordinals like "tuần 4", "week 2", "tháng 10"
        val masked = contextualOrdinalRegex.replace(coreText) { m -> " ".repeat(m.value.length) }

        // Prefer number(s) after the last ':' (e.g. "Đi chợ tuần 4: 18.9" or "Đi chợ: 13 + 4.9")
        val colonIdx = masked.lastIndexOf(':')
        val targetMatch = if (colonIdx >= 0 && colonIdx + 1 < masked.length) {
            val afterColon = masked.substring(colonIdx + 1)
            unitlessExpressionRegex.find(afterColon)?.let { m ->
                (colonIdx + 1 + m.range.first)..(colonIdx + 1 + m.range.last) to m
            }
        } else {
            null
        } ?: unitlessExpressionRegex.findAll(masked).lastOrNull()?.let { m ->
            m.range to m
        } ?: return null

        val (span, match) = targetMatch
        val exprText = coreText.substring(span)
        val firstSign = match.groupValues[1].firstOrNull()
        val nums = unitlessSingleNumberRegex.findAll(exprText)
            .mapNotNull { it.value.replace(',', '.').toDoubleOrNull() }
            .toList()
        if (nums.isEmpty()) return null

        val sumMajor = nums.sum()
        if (sumMajor <= 0.0) return null

        val minorAmount = when (currencyCode.uppercase()) {
            "VND" -> {
                // Only treat plain VND numbers >= 1000 as money (avoid turning "2 cái áo" into 2 VND)
                if (sumMajor >= 1_000.0) sumMajor.roundToLong() else return null
            }
            "JPY" -> sumMajor.roundToLong()
            else -> (sumMajor * 100.0).roundToLong()
        }
        if (minorAmount <= 0L) return null

        val remaining = coreText.removeRange(span).trim()
        return UnitlessMatch(minorAmount, firstSign, remaining)
    }

    private fun normalizeParenthetical(raw: String): String {
        val inner = raw.removePrefix("(").removeSuffix(")").replace(Regex("""\s+"""), " ").trim()
        return if (inner.isEmpty()) "" else "($inner)"
    }

    private fun cleanNote(raw: String): String {
        return raw
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ',', '.', ':', ';', '+')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
