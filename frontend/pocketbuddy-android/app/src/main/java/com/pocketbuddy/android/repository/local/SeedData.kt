package com.pocketbuddy.android.repository.local

import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionType

object SeedData {
    val defaultAccounts: List<AccountEntity> = listOf(
        AccountEntity(
            name = "Tiền mặt",
            type = AccountType.CASH,
            initialBalance = 0L,
            iconKey = "payments",
            colorHex = 0xFF2E7D32
        ),
        AccountEntity(
            name = "Vietcombank",
            type = AccountType.BANK,
            initialBalance = 0L,
            iconKey = "account_balance",
            colorHex = 0xFF006B3F,
            linkedPackageName = "com.VCB"
        ),
        AccountEntity(
            name = "Techcombank",
            type = AccountType.BANK,
            initialBalance = 0L,
            iconKey = "account_balance",
            colorHex = 0xFFC62828,
            linkedPackageName = "vn.com.techcombank.bb.app"
        ),
        AccountEntity(
            name = "MB Bank",
            type = AccountType.BANK,
            initialBalance = 0L,
            iconKey = "account_balance",
            colorHex = 0xFF1565C0,
            linkedPackageName = "com.mbmobile"
        ),
        AccountEntity(
            name = "MoMo",
            type = AccountType.E_WALLET,
            initialBalance = 0L,
            iconKey = "account_balance_wallet",
            colorHex = 0xFFA50064,
            linkedPackageName = "com.mservice.momotransfer"
        )
    )

    val defaultCategories: List<CategoryEntity> = listOf(
        // Expense categories
        CategoryEntity(name = "Ăn uống", type = TransactionType.EXPENSE, iconKey = "restaurant", colorHex = 0xFFE67E22, isDefault = true, sortOrder = 1),
        CategoryEntity(name = "Cà phê & Đồ uống", type = TransactionType.EXPENSE, iconKey = "local_cafe", colorHex = 0xFF8D5524, isDefault = true, sortOrder = 2),
        CategoryEntity(name = "Di chuyển", type = TransactionType.EXPENSE, iconKey = "directions_car", colorHex = 0xFF2980B9, isDefault = true, sortOrder = 3),
        CategoryEntity(name = "Mua sắm", type = TransactionType.EXPENSE, iconKey = "shopping_bag", colorHex = 0xFF8E44AD, isDefault = true, sortOrder = 4),
        CategoryEntity(name = "Nhà ở & Hóa đơn", type = TransactionType.EXPENSE, iconKey = "home", colorHex = 0xFF16A085, isDefault = true, sortOrder = 5),
        CategoryEntity(name = "Giải trí", type = TransactionType.EXPENSE, iconKey = "movie", colorHex = 0xFFE84393, isDefault = true, sortOrder = 6),
        CategoryEntity(name = "Sức khỏe", type = TransactionType.EXPENSE, iconKey = "medical_services", colorHex = 0xFFD63031, isDefault = true, sortOrder = 7),
        CategoryEntity(name = "Giáo dục", type = TransactionType.EXPENSE, iconKey = "school", colorHex = 0xFF2C3E50, isDefault = true, sortOrder = 8),
        CategoryEntity(name = "Quà tặng & Hiếu hỉ", type = TransactionType.EXPENSE, iconKey = "card_giftcard", colorHex = 0xFF00B894, isDefault = true, sortOrder = 9),
        CategoryEntity(name = "Chi tiêu khác", type = TransactionType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF636E72, isDefault = true, sortOrder = 10),

        // Income categories
        CategoryEntity(name = "Lương", type = TransactionType.INCOME, iconKey = "work", colorHex = 0xFF1E8449, isDefault = true, sortOrder = 1),
        CategoryEntity(name = "Thưởng", type = TransactionType.INCOME, iconKey = "emoji_events", colorHex = 0xFFD4AC0D, isDefault = true, sortOrder = 2),
        CategoryEntity(name = "Đầu tư & Lãi", type = TransactionType.INCOME, iconKey = "trending_up", colorHex = 0xFF1F618D, isDefault = true, sortOrder = 3),
        CategoryEntity(name = "Hoàn tiền & Quà", type = TransactionType.INCOME, iconKey = "redeem", colorHex = 0xFF117A65, isDefault = true, sortOrder = 4),
        CategoryEntity(name = "Thu nhập khác", type = TransactionType.INCOME, iconKey = "attach_money", colorHex = 0xFF5D6D7E, isDefault = true, sortOrder = 5)
    )
}
