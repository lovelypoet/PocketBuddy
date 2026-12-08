package com.pocketbuddy.android.domain.parser

import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.TransactionType
import java.security.MessageDigest

data class SupportedBankInfo(
    val id: String,
    val displayName: String,
    val packageNames: Set<String>,
    val sampleTitle: String,
    val sampleBody: String,
    val walletCategory: AccountType = AccountType.BANK,
    val supportsCreditCard: Boolean = true
)

sealed interface BankParseResult {
    data class Parsed(
        val bankName: String,
        val packageName: String,
        val type: TransactionType,
        val amount: Long,
        val currencyCode: String = "VND",
        val merchantOrNote: String,
        val dedupHash: String
    ) : BankParseResult

    data class Ignored(val reason: String) : BankParseResult
}

object SupportedVietnameseBanks {
    val banks: List<SupportedBankInfo> = listOf(
        SupportedBankInfo(
            id = "vcb",
            displayName = "Vietcombank",
            packageNames = setOf("com.VCB", "com.vietcombank.digibank"),
            sampleTitle = "Biến động số dư",
            sampleBody = "SD TK 1012345678 -55,000 VND luc 07-12-2026 12:15:00. SD 12,450,000 VND. Ref MBVCB.88912. Thanh toan PHO THIN"
        ),
        SupportedBankInfo(
            id = "tcb",
            displayName = "Techcombank",
            packageNames = setOf("vn.com.techcombank.bb.app", "com.techcombank.mobile"),
            sampleTitle = "Thông báo biến động số dư",
            sampleBody = "- 65,000 VND\nTai khoan: 1903686868\nSo du: 5,200,000 VND\nMo ta: THANH TOAN HIGHLANDS COFFEE"
        ),
        SupportedBankInfo(
            id = "mb",
            displayName = "MB Bank",
            packageNames = setOf("com.mbmobile"),
            sampleTitle = "Biến động số dư",
            sampleBody = "TK 098xxx6868|GD: -120,000VND 07/12/26 08:30|SD: 4,850,000VND|ND: Thanh toan QR WINMART"
        ),
        SupportedBankInfo(
            id = "bidv",
            displayName = "BIDV",
            packageNames = setOf("com.vnpay.bidv"),
            sampleTitle = "BIDV SmartBanking",
            sampleBody = "Tai khoan thanh toan 215100012345 thay doi -85,000 VND luc 07/12/2026 18:10. So du: 3,400,000 VND. Noi dung: GRABFOOD"
        ),
        SupportedBankInfo(
            id = "vietinbank",
            displayName = "VietinBank",
            packageNames = setOf("com.vietinbank.ipay"),
            sampleTitle = "VietinBank iPay",
            sampleBody = "Thoi gian: 07/12/2026 09:00. Tai khoan: 108001234. Giao dich: +15,000,000 VND. So du: 22,000,000 VND. Noi dung: CONG TY CHUYEN LUONG THANG 12"
        ),
        SupportedBankInfo(
            id = "acb",
            displayName = "ACB",
            packageNames = setOf("mobile.acb.com.vn"),
            sampleTitle = "ACB ONE",
            sampleBody = "ACB: TK 8899123 - 95,000 VND luc 07/12/2026 19:20. So du 6,100,000 VND. GD: THANH TOAN TIEN DIEN EVN"
        ),
        SupportedBankInfo(
            id = "tpbank",
            displayName = "TPBank",
            packageNames = setOf("com.tpb.mb.gprsandroid"),
            sampleTitle = "TPBank Mobile",
            sampleBody = "(TPBank): 07/12/26 11:20 TK: xxxx1234 PS: -45,000 VND SD: 3,200,000 VND ND: TRA SUA PHUC LONG"
        ),
        SupportedBankInfo(
            id = "vpbank",
            displayName = "VPBank",
            packageNames = setOf("com.vnpay.vpbankonline", "com.vpbank.neo"),
            sampleTitle = "VPBank NEO",
            sampleBody = "TK 123456789 giam 150,000 VND luc 07/12/2026 17:45. So du 8,500,000 VND. Noi dung: DO XANG PETROLIMEX"
        ),
        SupportedBankInfo(
            id = "momo",
            displayName = "MoMo",
            packageNames = setOf("com.mservice.momotransfer"),
            sampleTitle = "Thanh toán thành công",
            sampleBody = "Bạn vừa thanh toán thành công 49.000đ tại Circle K. Số dư ví: 1.250.000đ.",
            walletCategory = AccountType.E_WALLET,
            supportsCreditCard = false
        ),
        SupportedBankInfo(
            id = "zalopay",
            displayName = "ZaloPay",
            packageNames = setOf("vn.com.vng.zalopay"),
            sampleTitle = "ZaloPay",
            sampleBody = "Bạn vừa nhận được 250.000đ từ NGUYEN MINH ANH. Lời nhắn: Chia tiền ăn trưa.",
            walletCategory = AccountType.E_WALLET,
            supportsCreditCard = false
        ),
        SupportedBankInfo(
            id = "shb",
            displayName = "SHB",
            packageNames = setOf("vn.shb.mbanking", "com.shb.mobile"),
            sampleTitle = "SHB Mobile",
            sampleBody = "TK 1001234567 GD: -75,000 VND luc 07/12/2026 11:45. SD: 6,200,000 VND. ND: THANH TOAN COM TRUA",
            walletCategory = AccountType.BANK,
            supportsCreditCard = true
        ),
        SupportedBankInfo(
            id = "bnp",
            displayName = "BNP Paribas (EUR)",
            packageNames = setOf("net.bnpparibas.mescomptes", "fr.bnpparibas.mescomptes"),
            sampleTitle = "BNP Paribas",
            sampleBody = "Vous avez reçu un virement instantané de 2.00 € de la part de M. GIA PHAM. Cette somme est disponible immédiatement.",
            walletCategory = AccountType.BANK,
            supportsCreditCard = true
        ),
        SupportedBankInfo(
            id = "revolut",
            displayName = "Revolut (EUR)",
            packageNames = setOf("com.revolut.revolut"),
            sampleTitle = "Revolut",
            sampleBody = "Paid €8.40 at Boulangerie Paul",
            walletCategory = AccountType.E_WALLET,
            supportsCreditCard = true
        ),
        SupportedBankInfo(
            id = "wise",
            displayName = "Wise (EUR)",
            packageNames = setOf("com.transferwise.android"),
            sampleTitle = "Wise",
            sampleBody = "You spent 19.90 EUR at SNCF Connect",
            walletCategory = AccountType.E_WALLET,
            supportsCreditCard = true
        )
    )

    val allPackageNames: Set<String> = banks.flatMap { it.packageNames }.toSet()

    fun findByPackage(packageName: String): SupportedBankInfo? {
        return banks.firstOrNull { packageName in it.packageNames }
    }

    fun forWalletType(type: AccountType): List<SupportedBankInfo> = when (type) {
        AccountType.CASH -> emptyList()
        AccountType.BANK -> banks.filter { it.walletCategory == AccountType.BANK }
        AccountType.E_WALLET -> banks.filter { it.walletCategory == AccountType.E_WALLET }
        AccountType.CREDIT_CARD -> banks.filter { it.supportsCreditCard }
    }
}

object VietnameseBankNotificationParser {

    private val otpKeywords = listOf(
        "ma otp", "smart otp", "otp:", "otp la", "ma xac thuc", "verification code",
        "dang nhap thanh cong", "ma pin", "mat khau", "khong chia se ma",
        "cle digitale", "code de securite", "code de validation", "code secret",
        "valider votre operation", "authentification forte", "confirmer votre paiement"
    )

    private val promoKeywords = listOf(
        "uu dai", "khuyen mai", "giam ngay", "hoan ngay", "voucher", "mo the",
        "vay tieu dung", "lai suat", "quay thuong", "san deal", "flash sale",
        "co hoi trung", "qua tang len den", "hoan tien len den", "tich diem",
        "freeship", "tang ngay", "sinh nhat", "nhan ngay qua", "kham pha ngay",
        "dang ky ngay", "chuong trinh", "offre exclusive", "parrainage", "profitez de"
    )

    private val strongBankSignals = listOf(
        "sd tk", "gd:", "ps:", "so du:", "so du ", "bien dong so du",
        "thay doi", "tai khoan thanh toan", "giao dich:"
    )

    private val expenseVerbs = listOf(
        "thanh toan thanh cong", "da thanh toan", "vua thanh toan", "thanh toan the",
        "thanh toan", "chuyen tien thanh cong", "chuyen khoan thanh cong", "da chuyen",
        "rut tien", "ghi no", "tru tien", "bi tru", "giam", "chi tieu",
        "paiement", "achat", "prelevement", "retrait", "virement effectue", "virement emis",
        "vous avez effectue", "vous avez envoye", "debite", "debit",
        "paid", "you spent", "spent"
    )

    private val incomeVerbs = listOf(
        "vua nhan duoc", "ban vua nhan", "da nhan duoc", "da nhan", "nhan duoc",
        "nhan tien", "ghi co", "duoc cong", "cong tien", "tang", "hoan tien thanh cong",
        "nap tien thanh cong", "tien ve",
        "vous avez recu", "recu un virement", "virement recu", "remboursement",
        "credite", "credit", "received", "you received"
    )

    // Foreign EUR/USD/GBP amounts: "-12,50 €", "2.00 €", "1 250,00 €", "€8.40", "19.90 EUR", "$25.00"
    // Note: uses (?![A-Za-z]) instead of \b? because Android ART ICU regex forbids quantifiers on \b (BUG-006)
    private val foreignAmountRegex = Regex(
        """(?i)([+-]?)\s*(?:(€|\$|£)\s*(\d{1,3}(?:[\s\u00A0,.]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)|(\d{1,3}(?:[\s\u00A0,.]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s*(€|eur|\$|usd|£|gbp))(?![A-Za-z])"""
    )

    // Removes remaining balance segment on the same line so we NEVER parse balance as transaction amount
    // (Uses horizontal whitespace [ \t] so "Biến động số dư\n- 65,000 VND" in Techcombank title+body is never eaten!)
    private val balanceSegmentRegex = Regex(
        """(?i)(?:so[ \t]*du(?:[ \t]*vi|[ \t]*tk|[ \t]*kha[ \t]*dung)?|số[ \t]*dư(?:[ \t]*ví|[ \t]*tk)?|\bsd\b(?:[ \t]*tk)?)[ \t]*[:.]?[ \t]*[+-]?[ \t]*\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?[ \t]*(?:vnd|vnđ|đ|d\b)?"""
    )

    // Signed amount: "-55,000 VND", "+ 15.000.000đ", "-120,000VND"
    private val signedAmountRegex = Regex(
        """(?i)([+-])\s*(\d{1,3}(?:[.,]\d{3})+|\d{4,12})(?:[.,]00)?\s*(?:vnd|vnđ|đ|d\b)"""
    )

    // Verb followed by amount: "giam 150,000 VND", "thanh toan thanh cong 49.000đ", "nhan duoc 250.000đ"
    private val verbAmountRegex = Regex(
        """(?i)(?:giam|giảm|tang|tăng|tru|trừ|cong|cộng|thanh\s*toan(?:\s*thanh\s*cong)?|thanh\s*toán(?:\s*thành\s*công)?|chuyen\s*tien(?:\s*thanh\s*cong)?|chuyển\s*tiền(?:\s*thành\s*công)?|nhan(?:\s*duoc)?|nhận(?:\s*được)?|rut\s*tien|rút\s*tiền|ghi\s*no|ghi\s*nợ|ghi\s*co|ghi\s*có|so\s*tien|số\s*tiền|giao\s*dich|giao\s*dịch)\s*[:.]?\s*([+-]?)\s*(\d{1,3}(?:[.,]\d{3})+|\d{4,12})(?:[.,]00)?\s*(?:vnd|vnđ|đ|d\b)"""
    )

    // Any currency-tagged amount after stripping remaining balance
    private val currencyAmountRegex = Regex(
        """(?i)(\d{1,3}(?:[.,]\d{3})+|\d{4,12})(?:[.,]00)?\s*(?:vnd|vnđ|đ|d\b)"""
    )

    private val merchantFieldRegexes = listOf(
        Regex("""(?i)de\s+la\s+part\s+de\s+(.+?)(?:\.\s+(?:Cette|Ce|Votre|Le|La|Solde|Montant)|\.?$|\n)"""),
        Regex("""(?i)(?:noi\s*dung|nội\s*dung|mo\s*ta|mô\s*tả|\bnd\b|\bgd\b|loi\s*nhan|lời\s*nhắn)\s*[:.]\s*([^|\n]+)"""),
        Regex("""(?i)Ref\s+[A-Za-z0-9._-]+\s*[.:,-]?\s*([^|\n]+)"""),
        Regex("""(?i)(?:tại|tai|cho|đến|den|từ|tu|chez|vers|at)\s+([^.\n|]+)""")
    )

    fun parse(
        packageName: String,
        title: String,
        body: String,
        allowUnknownPackage: Boolean = false
    ): BankParseResult {
        val bank = SupportedVietnameseBanks.findByPackage(packageName)
        if (bank == null && !allowUnknownPackage) {
            return BankParseResult.Ignored("Không nằm trong danh sách app ngân hàng/ví hỗ trợ")
        }

        val combinedOriginal = listOf(title.trim(), body.trim())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        if (combinedOriginal.isBlank()) {
            return BankParseResult.Ignored("Thông báo rỗng")
        }

        val normalized = FormatUtils.normalizeVietnamese(combinedOriginal)

        // 1. Block OTP & authentication notifications
        if (otpKeywords.any { normalized.contains(it) }) {
            return BankParseResult.Ignored("Thông báo OTP / bảo mật")
        }

        // 2. Block promo / marketing unless explicit strong balance-change format
        val hasStrongSignal = strongBankSignals.any { normalized.contains(it) }
        if (!hasStrongSignal && promoKeywords.any { normalized.contains(it) }) {
            return BankParseResult.Ignored("Thông báo quảng cáo / khuyến mãi")
        }

        // 3. Strip remaining balance segments ("SD: 12,450,000 VND", "So du: ...") carefully
        // Keep "SD TK <acct> -55,000 VND" intact because "SD TK <acct>" is account header, not balance!
        val bodyWithoutBalance = stripBalanceSegments(combinedOriginal)

        // 4. Extract amount + direction + currency (supports VND and foreign EUR/USD/GBP!)
        val extractedForeign = extractForeignAmount(bodyWithoutBalance, normalized)
        val extractedVnd = if (extractedForeign == null) {
            extractSignedAmount(bodyWithoutBalance)
                ?: extractVerbAmount(bodyWithoutBalance, normalized)
                ?: extractFallbackCurrencyAmount(bodyWithoutBalance, normalized, hasStrongSignal)
        } else null

        val (type, amount, currencyCode) = when {
            extractedForeign != null -> extractedForeign
            extractedVnd != null -> Triple(extractedVnd.first, extractedVnd.second, "VND")
            else -> return BankParseResult.Ignored("Không tìm thấy biến động số dư hợp lệ")
        }

        if (amount <= 0L) {
            return BankParseResult.Ignored("Số tiền không hợp lệ")
        }

        // 5. Extract merchant / description
        val bankName = bank?.displayName ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        val merchantOrNote = extractMerchantOrDescription(combinedOriginal)
            .ifBlank { "Giao dịch $bankName" }

        val dedupHash = computeDedupHash(
            packageName = packageName,
            type = type,
            amount = amount,
            normalizedSnippet = FormatUtils.normalizeVietnamese(body).take(80)
        )

        return BankParseResult.Parsed(
            bankName = bankName,
            packageName = packageName,
            type = type,
            amount = amount,
            currencyCode = currencyCode,
            merchantOrNote = merchantOrNote,
            dedupHash = dedupHash
        )
    }

    private fun stripBalanceSegments(text: String): String {
        // Protect VCB prefix "SD TK 1012345678 -55,000 VND" from being stripped as a balance field
        val protected = text.replace(Regex("""(?i)\bSD\s+TK\b"""), "ACCT_HEADER")
        val stripped = balanceSegmentRegex.replace(protected, " ")
        return stripped.replace("ACCT_HEADER", "SD TK")
    }

    private fun extractForeignAmount(
        textWithoutBalance: String,
        normalizedFull: String
    ): Triple<TransactionType, Long, String>? {
        val match = foreignAmountRegex.find(textWithoutBalance) ?: return null
        val sign = match.groupValues[1]
        val symbol = match.groupValues[2].ifEmpty { match.groupValues[5] }
        val numStr = match.groupValues[3].ifEmpty { match.groupValues[4] }
        if (symbol.isBlank() || numStr.isBlank()) return null

        val code = when (symbol.lowercase()) {
            "€", "eur" -> "EUR"
            "$", "usd" -> "USD"
            "£", "gbp" -> "GBP"
            else -> return null
        }
        val cleanedNum = numStr.replace("\u00A0", "").replace(" ", "")
        val minor = CurrencyConverter.parseMajorInputToMinor(cleanedNum, code) ?: return null
        if (minor <= 0L) return null

        val hasIncomeVerb = incomeVerbs.any { normalizedFull.contains(it) }
        val hasExpenseVerb = expenseVerbs.any { normalizedFull.contains(it) }
        if (sign.isEmpty() && !hasIncomeVerb && !hasExpenseVerb) return null

        val type = when {
            sign == "+" -> TransactionType.INCOME
            sign == "-" -> TransactionType.EXPENSE
            hasIncomeVerb && !hasExpenseVerb -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
        return Triple(type, minor, code)
    }

    private fun extractSignedAmount(text: String): Pair<TransactionType, Long>? {
        val match = signedAmountRegex.find(text) ?: return null
        val sign = match.groupValues[1]
        val amount = parseVndDigits(match.groupValues[2]) ?: return null
        val type = if (sign == "+") TransactionType.INCOME else TransactionType.EXPENSE
        return type to amount
    }

    private fun extractVerbAmount(text: String, normalizedFull: String): Pair<TransactionType, Long>? {
        val match = verbAmountRegex.find(text) ?: return null
        val sign = match.groupValues[1]
        val amount = parseVndDigits(match.groupValues[2]) ?: return null
        val fullPhraseNorm = FormatUtils.normalizeVietnamese(match.value)

        val type = when {
            sign == "+" -> TransactionType.INCOME
            sign == "-" -> TransactionType.EXPENSE
            incomeVerbs.any { fullPhraseNorm.contains(it) } -> TransactionType.INCOME
            expenseVerbs.any { fullPhraseNorm.contains(it) } -> TransactionType.EXPENSE
            incomeVerbs.any { normalizedFull.contains(it) } -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
        return type to amount
    }

    private fun extractFallbackCurrencyAmount(
        textWithoutBalance: String,
        normalizedFull: String,
        hasStrongSignal: Boolean
    ): Pair<TransactionType, Long>? {
        val hasIncomeVerb = incomeVerbs.any { normalizedFull.contains(it) }
        val hasExpenseVerb = expenseVerbs.any { normalizedFull.contains(it) }
        if (!hasStrongSignal && !hasIncomeVerb && !hasExpenseVerb) {
            return null
        }
        val match = currencyAmountRegex.find(textWithoutBalance) ?: return null
        val amount = parseVndDigits(match.groupValues[1]) ?: return null
        val type = if (hasIncomeVerb && !hasExpenseVerb) TransactionType.INCOME else TransactionType.EXPENSE
        return type to amount
    }

    private fun extractMerchantOrDescription(text: String): String {
        for (regex in merchantFieldRegexes) {
            val match = regex.find(text)
            if (match != null) {
                val raw = match.groupValues[1]
                    .replace(Regex("""(?i)\b(số\s*dư|so\s*du|sd)\b.*$"""), "")
                    .replace(Regex("""\s+"""), " ")
                    .trim(' ', '.', ',', ':', '-', '|')
                // Skip if captured match is just the signed transaction amount (e.g. "GD: -120,000VND")
                if (raw.isNotBlank() && !raw.matches(Regex("""^[+-]?\s*[\d.,]+\s*(?:vnd|vnđ|đ|d).*$""", RegexOption.IGNORE_CASE))) {
                    return raw.take(80)
                }
            }
        }
        return ""
    }

    private fun parseVndDigits(raw: String): Long? {
        val digitsOnly = raw.replace(".", "").replace(",", "")
        return digitsOnly.toLongOrNull()
    }

    fun computeDedupHash(
        packageName: String,
        type: TransactionType,
        amount: Long,
        normalizedSnippet: String
    ): String {
        val input = "$packageName|${type.name}|$amount|$normalizedSnippet"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
