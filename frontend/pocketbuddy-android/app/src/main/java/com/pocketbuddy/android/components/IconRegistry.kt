package com.pocketbuddy.android.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.pocketbuddy.android.domain.AppLanguage

object IconRegistry {
    val selectableCategoryIcons: List<Pair<String, String>> = listOf(
        "restaurant" to "Ăn uống",
        "local_cafe" to "Đồ uống",
        "directions_car" to "Di chuyển",
        "shopping_bag" to "Mua sắm",
        "home" to "Nhà cửa",
        "movie" to "Giải trí",
        "medical_services" to "Sức khỏe",
        "school" to "Học tập",
        "card_giftcard" to "Quà tặng",
        "pets" to "Thú cưng",
        "fitness_center" to "Thể thao",
        "flight" to "Du lịch",
        "savings" to "Tiết kiệm",
        "work" to "Công việc",
        "trending_up" to "Đầu tư"
    )

    fun iconLabel(key: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.VI -> selectableCategoryIcons.firstOrNull { it.first == key }?.second ?: key
        AppLanguage.EN -> when (key) {
            "restaurant" -> "Dining"
            "local_cafe" -> "Drinks"
            "directions_car" -> "Transport"
            "shopping_bag" -> "Shopping"
            "home" -> "Home"
            "movie" -> "Entertainment"
            "medical_services" -> "Health"
            "school" -> "Education"
            "card_giftcard" -> "Gifts"
            "pets" -> "Pets"
            "fitness_center" -> "Fitness"
            "flight" -> "Travel"
            "savings" -> "Savings"
            "work" -> "Work"
            "trending_up" -> "Investing"
            else -> key
        }
    }

    val selectableColors: List<Long> = listOf(
        0xFF263D35,
        0xFFE67E22,
        0xFF8D5524,
        0xFF2980B9,
        0xFF8E44AD,
        0xFF16A085,
        0xFFE84393,
        0xFFD63031,
        0xFF1E8449,
        0xFFD4AC0D,
        0xFF006B3F,
        0xFFA50064
    )

    fun resolve(key: String?): ImageVector = when (key) {
        "restaurant" -> Icons.Rounded.Restaurant
        "local_cafe" -> Icons.Rounded.LocalCafe
        "directions_car" -> Icons.Rounded.DirectionsCar
        "shopping_bag" -> Icons.Rounded.ShoppingBag
        "home" -> Icons.Rounded.Home
        "movie" -> Icons.Rounded.Movie
        "medical_services" -> Icons.Rounded.MedicalServices
        "school" -> Icons.Rounded.School
        "card_giftcard" -> Icons.Rounded.CardGiftcard
        "pets" -> Icons.Rounded.Pets
        "fitness_center" -> Icons.Rounded.FitnessCenter
        "flight" -> Icons.Rounded.Flight
        "savings" -> Icons.Rounded.Savings
        "work" -> Icons.Rounded.Work
        "emoji_events" -> Icons.Rounded.EmojiEvents
        "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
        "redeem" -> Icons.Rounded.Redeem
        "attach_money" -> Icons.Rounded.AttachMoney
        "payments" -> Icons.Rounded.Payments
        "account_balance" -> Icons.Rounded.AccountBalance
        "account_balance_wallet" -> Icons.Rounded.AccountBalanceWallet
        "credit_card" -> Icons.Rounded.CreditCard
        "swap_horiz" -> Icons.Rounded.SwapHoriz
        "more_horiz" -> Icons.Rounded.MoreHoriz
        else -> Icons.Rounded.Category
    }
}
