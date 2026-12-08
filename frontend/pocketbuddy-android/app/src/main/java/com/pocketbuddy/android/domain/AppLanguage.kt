package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.ThemeMode

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val shortLabel: String
) {
    VI("vi", "Tiếng Việt", "VI"),
    EN("en", "English", "EN");

    fun tr(vi: String, en: String): String = if (this == EN) en else vi

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: VI
    }
}

/**
 * Translates built-in seeded category/wallet/enum names seamlessly when switching VI <-> EN,
 * while leaving user-renamed or custom entities untouched.
 */
object LocalizedNames {
    private val defaultCategoryViToEn: Map<String, String> = mapOf(
        "Ăn uống" to "Food & Dining",
        "Cà phê & Đồ uống" to "Coffee & Drinks",
        "Di chuyển" to "Transport",
        "Mua sắm" to "Shopping",
        "Nhà ở & Hóa đơn" to "Housing & Bills",
        "Giải trí" to "Entertainment",
        "Sức khỏe" to "Health",
        "Giáo dục" to "Education",
        "Quà tặng & Hiếu hỉ" to "Gifts",
        "Chi tiêu khác" to "Other Expense",
        "Lương" to "Salary",
        "Thưởng" to "Bonus",
        "Đầu tư & Lãi" to "Investments",
        "Hoàn tiền & Quà" to "Refund & Gifts",
        "Thu nhập khác" to "Other Income"
    )

    private val defaultCategoryEnToVi: Map<String, String> =
        defaultCategoryViToEn.entries.associate { (vi, en) -> en to vi }

    fun categoryName(rawName: String, lang: AppLanguage): String {
        val trimmed = rawName.trim()
        return when (lang) {
            AppLanguage.EN -> defaultCategoryViToEn[trimmed] ?: trimmed
            AppLanguage.VI -> defaultCategoryEnToVi[trimmed] ?: trimmed
        }
    }

    fun walletName(rawName: String, lang: AppLanguage): String {
        val trimmed = rawName.trim()
        return when {
            lang == AppLanguage.EN && trimmed.equals("Tiền mặt", ignoreCase = true) -> "Cash"
            lang == AppLanguage.VI && trimmed.equals("Cash", ignoreCase = true) -> "Tiền mặt"
            else -> trimmed
        }
    }

    fun accountTypeName(type: AccountType, lang: AppLanguage): String = when (lang) {
        AppLanguage.VI -> type.displayNameVi
        AppLanguage.EN -> when (type) {
            AccountType.CASH -> "Cash"
            AccountType.BANK -> "Bank"
            AccountType.E_WALLET -> "E-Wallet"
            AccountType.CREDIT_CARD -> "Credit Card"
        }
    }

    fun themeModeName(mode: ThemeMode, lang: AppLanguage): String = when (lang) {
        AppLanguage.VI -> mode.displayNameVi
        AppLanguage.EN -> when (mode) {
            ThemeMode.SYSTEM -> "System"
            ThemeMode.LIGHT -> "Light"
            ThemeMode.DARK -> "Dark"
        }
    }

    fun currencyShortName(code: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.VI -> when (code.uppercase()) {
            "VND" -> "Việt Nam đồng"
            "EUR" -> "Euro"
            "USD" -> "Đô la Mỹ"
            "GBP" -> "Bảng Anh"
            "JPY" -> "Yên Nhật"
            else -> code
        }
        AppLanguage.EN -> when (code.uppercase()) {
            "VND" -> "Vietnamese Dong"
            "EUR" -> "Euro"
            "USD" -> "US Dollar"
            "GBP" -> "British Pound"
            "JPY" -> "Japanese Yen"
            else -> code
        }
    }
}
