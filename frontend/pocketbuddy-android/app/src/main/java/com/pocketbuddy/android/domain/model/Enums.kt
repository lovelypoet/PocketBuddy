package com.pocketbuddy.android.domain.model

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class AccountType(val displayNameVi: String) {
    CASH("Tiền mặt"),
    BANK("Ngân hàng"),
    E_WALLET("Ví điện tử"),
    CREDIT_CARD("Thẻ tín dụng")
}

enum class TransactionSource {
    MANUAL,
    QUICK_TEXT,
    NOTIFICATION,
    VOICE,
    OCR
}

enum class PendingStatus {
    PENDING,
    APPROVED,
    DISMISSED
}

enum class ThemeMode(val displayNameVi: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Sáng"),
    DARK("Tối")
}

enum class OverallPeriodMode(val displayNameVi: String) {
    WEEK("Tuần"),
    MONTH("Tháng")
}
