package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.OnDeviceNaiveBayesCategorizer
import com.pocketbuddy.android.domain.SpokenAmountNormalizer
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
import kotlin.math.pow
import kotlin.math.roundToLong

data class QuickAddParseResult(
    val rawInput: String,
    val type: TransactionType,
    val amount: Long?,
    val currencyCode: String = "VND",
    val note: String,
    val suggestedCategory: CategoryEntity?,
    val suggestedAccount: AccountEntity?,
    val suggestedToAccount: AccountEntity? = null,
    val transactionTimeMillis: Long,
    val dateLabel: String,
    val source: TransactionSource = TransactionSource.QUICK_TEXT
) {
    val isReadyToSave: Boolean
        get() = (amount != null && amount > 0L) && (type != TransactionType.TRANSFER || suggestedToAccount != null)
}

object VietnameseQuickAddParser {

    private data class BuiltInCategoryHint(
        val categoryNameNormalized: String,
        val type: TransactionType,
        val keywords: List<String>
    )

    private val incomeKeywords = listOf(
        "luong", "thuong", "nhan duoc", "nhan tien", "duoc cho", "hoan tien",
        "cashback", "co tuc", "lai ngan hang", "lai tiet kiem", "ban do", "ban hang",
        "thu hoi", "tien ve", "freelance", "thu nhap", "duoc tang", "li xi",
        "salary", "paycheck", "bonus", "refund", "dividend", "interest", "income", "reimbursement"
    )

    private val transferCues = listOf(
        "chuyen sang", "chuyen qua", "chuyen vao", "chuyen den",
        "rut tu", "nap vao", "tu vi",
        "transfer to", "transfer from", "move to", "send to", "withdraw from", "top up"
    )

    private val builtInCategoryHints: List<BuiltInCategoryHint> = listOf(
        // Expense categories
        BuiltInCategoryHint(
            categoryNameNormalized = "ca phe & do uong",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "cafe", "ca phe", "cf", "coffee", "latte", "espresso", "cappuccino", "tea", "drinks", "drink", "bar",
                "tra sua", "trasua", "highlands",
                "phuc long", "starbucks", "katinat", "phe la", "the coffee house", "tch",
                "cong ca phe", "sinh to", "nuoc ep", "tra chanh", "tra dao", "matcha",
                "bia", "beer", "nhau", "nuoc ngot", "sting", "coca"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "an uong",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "an sang", "an trua", "an toi", "an vat", "an dem", "an uong",
                "breakfast", "lunch", "dinner", "brunch", "food", "meal", "restaurant", "bakery", "snack", "groceries", "grocery",
                "pho", "bun", "com", "banh mi", "banh cuon", "xoi", "chao", "mi",
                "hu tieu", "lau", "nuong", "bbq", "sushi", "pizza", "burger", "ga ran",
                "kfc", "lotteria", "jollibee", "mcdonald", "do an", "grabfood", "shopeefood",
                "beamin", "di cho", "tien di cho", "di an", "rau", "thit", "ca", "trung", "kebab", "tacos", "taco", "trai cay", "hoa qua", "sua", "banh"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "di chuyen",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "xang", "do xang", "grab", "be", "xanh sm", "xanhsm", "taxi", "xe om",
                "uber", "lyft", "bolt", "train", "flight", "subway", "fuel", "parking", "transport", "commute",
                "gui xe", "ve xe", "xe buyt", "bus", "metro", "tau", "ve may bay",
                "sua xe", "thay nhot", "rua xe", "cau duong", "etc", "vetc", "epass", "di lai"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "mua sam",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "shopee", "lazada", "tiki", "tiktok shop", "sieu thi", "winmart", "vinmart",
                "amazon", "shopping", "clothes", "shoes", "supermarket", "carrefour", "mall", "ikea",
                "bach hoa xanh", "circle k", "gs25", "familymart", "ministop", "coopmart",
                "aeon", "uniqlo", "zara", "quan ao", "giay", "dep", "tui", "mua sam",
                "my pham", "skincare", "do gia dung", "mua ao", "mua quan", "mua do", "may say", "chao", "noi", "mu", "non", "mua dien thoai", "tem", "gui tem"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "nha o & hoa don",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "tien nha", "tien tro", "thue nha", "thue phong", "phong tro", "reserve phong", "dat coc phong", "coc phong", "bao hiem nha", "tien dien", "dien",
                "rent", "electricity", "water bill", "phone bill", "bill", "utility", "subscription",
                "tien nuoc", "nuoc", "wifi", "internet", "mang", "fpt", "vnpt", "viettel",
                "4g", "5g", "nap card", "nap dien thoai", "tien dien thoai", "cuoc dien thoai", "forfait", "phi quan ly", "phi chung cu",
                "hoa don", "gas", "rac", "icloud", "youtube premium", "netflix", "spotify", "chatgpt"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "giai tri",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "xem phim", "cgv", "lotte cinema", "galaxy", "bhd", "ve phim",
                "movie", "cinema", "hotel", "travel", "concert", "ticket", "entertainment",
                "game", "steam", "nap game", "bida", "bowling", "karaoke", "du lich",
                "khach san", "homestay", "resort", "ve ca nhac", "giai tri"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "suc khoe",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "thuoc", "nha thuoc", "long chau", "pharmacity", "kham benh", "benh vien",
                "pharmacy", "doctor", "hospital", "dentist", "medicine", "fitness", "health", "haircut", "insurance",
                "bac si", "nha khoa", "rang", "gym", "tap gym", "yoga", "cau long", "da bong", "bong da", "quy bong da",
                "pickleball", "boi", "cat toc", "spa", "suc khoe", "bao hiem"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "giao duc",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "hoc phi", "sach", "vo", "khoa hoc", "udemy", "coursera", "ielts",
                "tuition", "book", "books", "course", "education", "stationery",
                "tieng anh", "van phong pham", "in an", "photo", "giao duc"
            )
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "qua tang & hieu hi",
            type = TransactionType.EXPENSE,
            keywords = listOf(
                "mung cuoi", "dam cuoi", "sinh nhat", "tang qua", "qua tang", "li xi",
                "gift", "gifts", "birthday", "wedding", "charity", "donation",
                "tu thien", "ung ho", "bieu", "cho bo me", "gui gia dinh", "mua qua", "qua cho", "cho me", "cho bo", "cho ngy", "do cho ngy"
            )
        ),

        // Income categories
        BuiltInCategoryHint(
            categoryNameNormalized = "luong",
            type = TransactionType.INCOME,
            keywords = listOf("luong", "salary", "paycheck", "ung luong", "freelance", "project")
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "thuong",
            type = TransactionType.INCOME,
            keywords = listOf("thuong", "bonus", "kpi", "hoa hong", "commission")
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "dau tu & lai",
            type = TransactionType.INCOME,
            keywords = listOf("co tuc", "dividend", "stock", "investment", "interest", "chung khoan", "lai", "tiet kiem", "crypto", "dau tu", "vang")
        ),
        BuiltInCategoryHint(
            categoryNameNormalized = "hoan tien & qua",
            type = TransactionType.INCOME,
            keywords = listOf("hoan tien", "refund", "reimbursement", "cashback", "duoc cho", "duoc tang", "li xi", "qua")
        )
    )

    private val accountAliases: Map<String, List<String>> = mapOf(
        "vietcombank" to listOf("vcb", "vietcombank"),
        "techcombank" to listOf("tcb", "techcombank", "techcom"),
        "mb bank" to listOf("mbbank", "mb bank", "mb"),
        "mb" to listOf("mbbank", "mb bank", "mb"),
        "shb" to listOf("shb", "shb bank"),
        "bnp paribas" to listOf("bnp", "bnp paribas", "paribas"),
        "revolut" to listOf("revolut"),
        "wise" to listOf("wise"),
        "bidv" to listOf("bidv"),
        "vietinbank" to listOf("vietinbank", "vietin", "ipay"),
        "acb" to listOf("acb"),
        "tpbank" to listOf("tpbank", "tpb"),
        "vpbank" to listOf("vpbank", "vpb", "vpbank neo"),
        "momo" to listOf("momo"),
        "zalopay" to listOf("zalopay", "zalo pay"),
        "tien mat" to listOf("tien mat", "cash", "vi tien mat"),
        "cash" to listOf("cash", "tien mat", "vi tien mat")
    )

    // Matches foreign currency amounts like "4.5€", "€12,50", "12.5 eur", "25 euro", "$15.20", "20 usd", "£10"
    private val foreignPrefixRegex = Regex(
        pattern = """(?<![a-z0-9/])([+-]?)\s*(€|\$|£|¥)\s*(\d+(?:[.,]\d{1,2})?)(?![a-z0-9/])""",
        option = RegexOption.IGNORE_CASE
    )
    private val foreignSuffixRegex = Regex(
        pattern = """(?<![a-z0-9/])([+-]?)\s*(\d+(?:[.,]\d{1,2})?)\s*(€|euros|euro|eur|eu|\$|usd|£|gbp|¥|jpy)(?![a-z0-9/])""",
        option = RegexOption.IGNORE_CASE
    )

    // Matches Vietnamese amounts with explicit units (supports "1tr2", "1.5tr", "2 triệu rưỡi", "45k", "45k5", "150.000đ", "350 cành")
    private val unitAmountRegex = Regex(
        pattern = """(?<![a-z0-9/])([+-]?)\s*(\d+(?:[.,]\d+)?)\s*(tr|triệu|trieu|củ|cu|m|k|nghìn|nghin|ngàn|ngan|cành|canh|xị|xi|đ|d|vnd|vnđ)\s*(\d{1,3}|rưỡi|ruoi)?(?![a-z0-9/])""",
        option = RegexOption.IGNORE_CASE
    )

    // Matches formatted thousands like 150.000 or 1,250,000 or plain integers >= 1000
    private val plainAmountRegex = Regex(
        pattern = """(?<![a-z0-9/])([+-]?)\s*(\d{1,3}(?:[.,]\d{3})+|\d{4,10})(?![a-z0-9/])""",
        option = RegexOption.IGNORE_CASE
    )

    private val explicitDateRegex = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")

    private val dateKeywordPattern = Regex(
        """\b(hôm qua|hom qua|tối qua|toi qua|sáng qua|sang qua|trưa qua|trua qua|chiều qua|chieu qua|hôm kia|hom kia|hôm nay|hom nay|sáng nay|sang nay|trưa nay|trua nay|chiều nay|chieu nay|tối nay|toi nay|yesterday|today)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        input: String,
        categories: List<CategoryEntity>,
        accounts: List<AccountEntity>,
        learnedRules: List<KeywordRuleEntity> = emptyList(),
        history: List<TransactionDetail> = emptyList(),
        source: TransactionSource = TransactionSource.QUICK_TEXT,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): QuickAddParseResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return QuickAddParseResult(
                rawInput = input,
                type = TransactionType.EXPENSE,
                amount = null,
                note = "",
                suggestedCategory = null,
                suggestedAccount = accounts.firstOrNull(),
                transactionTimeMillis = FormatUtils.localDateTimeToMillis(now, zoneId),
                dateLabel = "Hôm nay",
                source = source
            )
        }

        // 0. Normalize spoken VI/EN number phrases (e.g. "năm mươi lăm nghìn" -> "55k", "four point five euros" -> "4.5 eur")
        val normalizedSpoken = SpokenAmountNormalizer.normalizeSpokenText(trimmed)

        // 1. Extract date/time first and strip it from text used for amount scanning
        val (resolvedDateTime, dateLabel, textWithoutDate) = extractDate(normalizedSpoken, now)

        // 2. Extract amount(s) — checks foreign currencies (€, EUR, $, USD, £, ¥) first, then Vietnamese VND units
        val (totalAmount, detectedCurrency, explicitSign, textWithoutAmount) = extractAmountWithCurrency(textWithoutDate)

        val normalizedFull = FormatUtils.normalizeVietnamese(normalizedSpoken)
        val normalizedRemainder = FormatUtils.normalizeVietnamese(textWithoutAmount)

        // 3. Detect mentioned accounts (supports Transfer when 2 accounts + transfer cue)
        val matchedAccounts = findMentionedAccounts(normalizedFull, accounts)
        val isTransferCue = transferCues.any { containsWholePhrase(normalizedFull, it) }

        val detectedType = when {
            isTransferCue && matchedAccounts.size >= 2 -> TransactionType.TRANSFER
            explicitSign == '+' -> TransactionType.INCOME
            explicitSign == '-' -> TransactionType.EXPENSE
            incomeKeywords.any { containsWholePhrase(normalizedFull, it) } -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val suggestedAccount = matchedAccounts.firstOrNull()
            ?: accounts.firstOrNull { it.currencyCode.equals(detectedCurrency, ignoreCase = true) }
            ?: accounts.firstOrNull()
        val resolvedCurrency = detectedCurrency ?: suggestedAccount?.currencyCode ?: "VND"
        val suggestedToAccount = if (detectedType == TransactionType.TRANSFER) {
            matchedAccounts.getOrNull(1) ?: accounts.firstOrNull { it.id != suggestedAccount?.id }
        } else {
            null
        }

        // 4. Predict category (user-learned rules -> direct name -> on-device Naive Bayes -> built-in dictionary)
        val suggestedCategory = if (detectedType == TransactionType.TRANSFER) {
            null
        } else {
            predictCategory(
                normalizedText = normalizedRemainder.ifBlank { normalizedFull },
                type = detectedType,
                categories = categories,
                learnedRules = learnedRules,
                history = history
            )
        }

        // 5. Build clean note
        val cleanNote = cleanNoteText(textWithoutAmount)
            .ifBlank { suggestedCategory?.name ?: trimmed }

        return QuickAddParseResult(
            rawInput = input,
            type = detectedType,
            amount = totalAmount,
            currencyCode = resolvedCurrency,
            note = cleanNote,
            suggestedCategory = suggestedCategory,
            suggestedAccount = suggestedAccount,
            suggestedToAccount = suggestedToAccount,
            transactionTimeMillis = FormatUtils.localDateTimeToMillis(resolvedDateTime, zoneId),
            dateLabel = dateLabel,
            source = source
        )
    }

    fun predictCategory(
        normalizedText: String,
        type: TransactionType,
        categories: List<CategoryEntity>,
        learnedRules: List<KeywordRuleEntity>,
        history: List<TransactionDetail> = emptyList(),
        fallbackToDefault: Boolean = true
    ): CategoryEntity? {
        val typedCategories = categories.filter { it.type == type }
        if (typedCategories.isEmpty()) return null
        val byId = typedCategories.associateBy { it.id }

        // Priority 1: User-learned rules (longest keyword match, then highest usageCount)
        val learnedMatch = learnedRules
            .filter { it.type == type && byId.containsKey(it.categoryId) }
            .filter { it.keyword.isNotBlank() && containsWholePhrase(normalizedText, it.keyword) }
            .maxWithOrNull(compareBy<KeywordRuleEntity> { it.keyword.length }.thenBy { it.usageCount })
        if (learnedMatch != null) {
            return byId[learnedMatch.categoryId]
        }

        // Priority 2: Direct match against user's category names
        val directNameMatch = typedCategories.firstOrNull { cat ->
            val normCat = FormatUtils.normalizeVietnamese(cat.name)
            normCat.length >= 3 && containsWholePhrase(normalizedText, normCat)
        }
        if (directNameMatch != null) return directNameMatch

        // Priority 3: On-Device Multinomial Naive Bayes trained from user's local transaction history
        if (history.size >= 2) {
            val nbPrediction = OnDeviceNaiveBayesCategorizer.predictCategory(
                normalizedText = normalizedText,
                type = type,
                categories = typedCategories,
                history = history
            )
            if (nbPrediction != null) return nbPrediction
        }

        // Priority 4: Built-in Vietnamese & English financial keyword dictionary
        var bestCategory: CategoryEntity? = null
        var bestScore = 0
        for (hint in builtInCategoryHints) {
            if (hint.type != type) continue
            val matchedKeyword = hint.keywords
                .filter { containsWholePhrase(normalizedText, it) }
                .maxByOrNull { it.length }
            if (matchedKeyword != null && matchedKeyword.length > bestScore) {
                val matchedCat = typedCategories.firstOrNull {
                    FormatUtils.normalizeVietnamese(it.name) == hint.categoryNameNormalized
                }
                if (matchedCat != null) {
                    bestCategory = matchedCat
                    bestScore = matchedKeyword.length
                }
            }
        }

        return bestCategory ?: if (fallbackToDefault) typedCategories.lastOrNull() else null
    }

    private fun extractDate(
        text: String,
        now: LocalDateTime
    ): Triple<LocalDateTime, String, String> {
        var remaining = text
        var dateTime = now
        var label = "Hôm nay"

        val keywordMatch = dateKeywordPattern.find(remaining)
        if (keywordMatch != null) {
            val kw = FormatUtils.normalizeVietnamese(keywordMatch.value)
            when {
                kw.contains("hom kia") -> {
                    dateTime = LocalDateTime.of(now.toLocalDate().minusDays(2), LocalTime.of(12, 0))
                    label = "Hôm kia"
                }
                kw.contains("qua") || kw == "yesterday" -> {
                    val time = when {
                        kw.contains("sang") -> LocalTime.of(8, 0)
                        kw.contains("trua") -> LocalTime.of(12, 0)
                        kw.contains("chieu") -> LocalTime.of(16, 0)
                        kw.contains("toi") -> LocalTime.of(20, 0)
                        else -> LocalTime.of(12, 0)
                    }
                    dateTime = LocalDateTime.of(now.toLocalDate().minusDays(1), time)
                    label = "Hôm qua"
                }
                kw.contains("nay") || kw == "today" -> {
                    val time = when {
                        kw.contains("sang") -> LocalTime.of(8, 0)
                        kw.contains("trua") -> LocalTime.of(12, 0)
                        kw.contains("chieu") -> LocalTime.of(16, 0)
                        kw.contains("toi") -> LocalTime.of(20, 0)
                        else -> now.toLocalTime()
                    }
                    dateTime = LocalDateTime.of(now.toLocalDate(), time)
                    label = "Hôm nay"
                }
            }
            remaining = remaining.removeRange(keywordMatch.range).trim()
            return Triple(dateTime, label, remaining)
        }

        val explicitMatch = explicitDateRegex.find(remaining)
        if (explicitMatch != null) {
            val day = explicitMatch.groupValues[1].toIntOrNull()
            val month = explicitMatch.groupValues[2].toIntOrNull()
            val yearRaw = explicitMatch.groupValues[3].toIntOrNull()
            val year = when {
                yearRaw == null -> now.year
                yearRaw < 100 -> 2000 + yearRaw
                else -> yearRaw
            }
            if (day != null && month != null && month in 1..12 && day in 1..31) {
                val parsedDate = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                if (parsedDate != null) {
                    dateTime = LocalDateTime.of(parsedDate, now.toLocalTime())
                    label = String.format("%02d/%02d/%d", parsedDate.dayOfMonth, parsedDate.monthValue, parsedDate.year)
                    remaining = remaining.removeRange(explicitMatch.range).trim()
                }
            }
        }

        return Triple(dateTime, label, remaining)
    }

    private data class AmountExtraction(
        val amountMinor: Long?,
        val currencyCode: String?,
        val sign: Char?,
        val cleanedText: String
    )

    private fun extractAmountWithCurrency(text: String): AmountExtraction {
        val foreignPrefixMatches = foreignPrefixRegex.findAll(text).toList()
        val foreignSuffixMatches = foreignSuffixRegex.findAll(text).toList()
        if (foreignPrefixMatches.isNotEmpty() || foreignSuffixMatches.isNotEmpty()) {
            val allForeign = buildList {
                foreignPrefixMatches.forEach { m ->
                    add(Triple(m.range, m.groupValues[1], m.groupValues[2] to m.groupValues[3]))
                }
                foreignSuffixMatches.forEach { m ->
                    if (foreignPrefixMatches.none { pm -> pm.range.first <= m.range.last && m.range.first <= pm.range.last }) {
                        add(Triple(m.range, m.groupValues[1], m.groupValues[3] to m.groupValues[2]))
                    }
                }
            }.sortedBy { it.first.first }

            var sumMinor = 0L
            var firstSign: Char? = null
            var detectedCode = "EUR"
            var cleaned = text

            for ((idx, item) in allForeign.withIndex()) {
                val (_, signStr, symAndNum) = item
                if (idx == 0 && signStr.isNotEmpty()) firstSign = signStr[0]
                val (sym, numStr) = symAndNum
                val code = mapCurrencySymbolToCode(sym)
                detectedCode = code
                val factor = if (code == "JPY") 1.0 else 100.0
                val major = numStr.replace(',', '.').toDoubleOrNull() ?: 0.0
                sumMinor += (major * factor).roundToLong()
            }
            for ((range, _, _) in allForeign.asReversed()) {
                cleaned = cleaned.removeRange(range)
            }
            cleaned = cleaned.replace(Regex("\\s*\\+\\s*"), " ").trim()
            return AmountExtraction(sumMinor.takeIf { it > 0L }, detectedCode, firstSign, cleaned)
        }

        val (vndAmount, sign, cleaned) = extractAmount(text)
        return AmountExtraction(vndAmount, if (vndAmount != null) "VND" else null, sign, cleaned)
    }

    private fun mapCurrencySymbolToCode(token: String): String = when (token.lowercase()) {
        "€", "eur", "euro", "euros", "eu" -> "EUR"
        "$", "usd" -> "USD"
        "£", "gbp" -> "GBP"
        "¥", "jpy" -> "JPY"
        else -> "VND"
    }

    private fun extractAmount(text: String): Triple<Long?, Char?, String> {
        val unitMatches = unitAmountRegex.findAll(text).toList()
        if (unitMatches.isNotEmpty()) {
            var sum = 0L
            var firstSign: Char? = null
            var cleaned = text

            for ((idx, m) in unitMatches.withIndex()) {
                val signStr = m.groupValues[1]
                if (idx == 0 && signStr.isNotEmpty()) {
                    firstSign = signStr[0]
                }
                val value = parseUnitAmount(
                    numberPart = m.groupValues[2],
                    unitPart = m.groupValues[3],
                    trailingPart = m.groupValues[4]
                )
                if (value != null && value > 0L) {
                    sum += value
                }
            }

            // Remove matched amount spans from right to left
            for (m in unitMatches.asReversed()) {
                cleaned = cleaned.removeRange(m.range)
            }
            cleaned = cleaned.replace(Regex("\\s*\\+\\s*"), " ").trim()
            return Triple(sum.takeIf { it > 0L }, firstSign, cleaned)
        }

        // Mask out contextual non-money numbers like "tháng 12", "ngày 5", "quận 1", "tuần 4", "week 2"
        val masked = text.replace(
            Regex("""\b(tháng|thang|ngày|ngay|tuần|tuan|week|quận|quan|lần|lan|số|so)\s+\d{1,2}\b""", RegexOption.IGNORE_CASE)
        ) { match -> " ".repeat(match.value.length) }

        val plainMatches = plainAmountRegex.findAll(masked).toList()
        if (plainMatches.isNotEmpty()) {
            var sum = 0L
            var firstSign: Char? = null
            var cleaned = text

            for ((idx, m) in plainMatches.withIndex()) {
                val signStr = m.groupValues[1]
                if (idx == 0 && signStr.isNotEmpty()) {
                    firstSign = signStr[0]
                }
                val digitsOnly = m.groupValues[2].replace(".", "").replace(",", "")
                val parsed = digitsOnly.toLongOrNull()
                if (parsed != null && parsed >= 1_000L) {
                    sum += parsed
                }
            }

            for (m in plainMatches.asReversed()) {
                val digitsOnly = m.groupValues[2].replace(".", "").replace(",", "")
                if ((digitsOnly.toLongOrNull() ?: 0L) >= 1_000L) {
                    cleaned = cleaned.removeRange(m.range)
                }
            }
            cleaned = cleaned.replace(Regex("\\s*\\+\\s*"), " ").trim()
            return Triple(sum.takeIf { it > 0L }, firstSign, cleaned)
        }

        return Triple(null, null, text)
    }

    private fun parseUnitAmount(numberPart: String, unitPart: String, trailingPart: String): Long? {
        val unitNorm = FormatUtils.normalizeVietnamese(unitPart)
        val multiplier = when (unitNorm) {
            "tr", "trieu", "cu", "m" -> 1_000_000L
            "k", "nghin", "ngan", "canh" -> 1_000L
            "xi" -> 100_000L
            "d", "vnd" -> 1L
            else -> return null
        }

        // If unit is đ/vnd, dots/commas are thousands separators (e.g., 45.000đ or 1,250,000 VND)
        if (multiplier == 1L) {
            val cleanDigits = numberPart.replace(".", "").replace(",", "")
            return cleanDigits.toLongOrNull()
        }

        val hasDecimal = numberPart.contains('.') || numberPart.contains(',')
        val baseDouble = numberPart.replace(',', '.').toDoubleOrNull() ?: return null
        var result = (baseDouble * multiplier).roundToLong()

        if (!hasDecimal && trailingPart.isNotBlank()) {
            val trailNorm = FormatUtils.normalizeVietnamese(trailingPart)
            result += when {
                trailNorm == "ruoi" -> multiplier / 2L
                trailNorm.all { it.isDigit() } -> {
                    val divisor = 10.0.pow(trailNorm.length.toDouble())
                    ((trailNorm.toLong() / divisor) * multiplier).roundToLong()
                }
                else -> 0L
            }
        }
        return result
    }

    private fun findMentionedAccounts(
        normalizedText: String,
        accounts: List<AccountEntity>
    ): List<AccountEntity> {
        val hits = mutableListOf<Pair<Int, AccountEntity>>()
        for (account in accounts) {
            val normName = FormatUtils.normalizeVietnamese(account.name)
            val candidates = buildList {
                add(normName)
                accountAliases[normName]?.let { addAll(it) }
            }
            val firstIndex = candidates
                .mapNotNull { alias -> findWholePhraseIndex(normalizedText, alias) }
                .minOrNull()
            if (firstIndex != null) {
                hits += firstIndex to account
            }
        }
        return hits.sortedBy { it.first }.map { it.second }.distinctBy { it.id }
    }

    private fun cleanNoteText(raw: String): String {
        return raw
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ',', '.', ':', ';', '+')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        return findWholePhraseIndex(haystack, needle) != null
    }

    private fun findWholePhraseIndex(haystack: String, needle: String): Int? {
        if (needle.isBlank()) return null
        val escaped = Regex.escape(needle)
        val match = Regex("""(?<![a-z0-9])$escaped(?![a-z0-9])""").find(haystack)
        return match?.range?.first
    }
}
