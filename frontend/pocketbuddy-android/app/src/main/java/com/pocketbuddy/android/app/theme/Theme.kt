package com.pocketbuddy.android.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.domain.model.ThemeMode

// Unified calm green-neutral brand palette (harmonized across backgrounds, sheets, active states)
val PocketSage = Color(0xFFE4F2EB)
val PocketMint = Color(0xFF9AC5AF)
val PocketCream = Color(0xFFF5F8F6)
val PocketForest = Color(0xFF1F4E3D)
val PocketForestLight = Color(0xFF2D6A54)
val PocketSurfaceLight = Color(0xFFFFFFFF)

val PocketDarkBg = Color(0xFF0F1613)
val PocketDarkSurface = Color(0xFF17221D)
val PocketDarkSurfaceVariant = Color(0xFF203029)

data class FinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardBorder: Color
)

val LightFinanceColors = FinanceColors(
    income = Color(0xFF1B7A46),
    incomeContainer = Color(0xFFE1F4E9),
    expense = Color(0xFFC44536),
    expenseContainer = Color(0xFFFAE4E1),
    transfer = Color(0xFF2463A6),
    transferContainer = Color(0xFFE1EEFB),
    warning = Color(0xFFB7791F),
    warningContainer = Color(0xFFFAF0D7),
    cardBorder = Color(0xFFD4E3DA)
)

val DarkFinanceColors = FinanceColors(
    income = Color(0xFF72DA9E),
    incomeContainer = Color(0xFF1A3A29),
    expense = Color(0xFFF49084),
    expenseContainer = Color(0xFF3E201D),
    transfer = Color(0xFF88BAF4),
    transferContainer = Color(0xFF1B2F45),
    warning = Color(0xFFF3C66E),
    warningContainer = Color(0xFF3B2F18),
    cardBorder = Color(0x4DA8CDB5)
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

private val LightColorScheme = lightColorScheme(
    primary = PocketForest,
    onPrimary = Color.White,
    primaryContainer = PocketSage,
    onPrimaryContainer = PocketForest,
    secondary = PocketForestLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAF4EE),
    onSecondaryContainer = PocketForest,
    tertiary = Color(0xFF34735C),
    onTertiary = Color.White,
    background = PocketCream,
    onBackground = Color(0xFF142921),
    surface = PocketSurfaceLight,
    onSurface = Color(0xFF142921),
    surfaceVariant = Color(0xFFECF3EF),
    onSurfaceVariant = Color(0xFF51665D),
    outline = PocketMint,
    outlineVariant = Color(0xFFD8E5DE),
    error = Color(0xFFC44536),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = PocketMint,
    onPrimary = Color(0xFF10221C),
    primaryContainer = Color(0xFF233B32),
    onPrimaryContainer = PocketSage,
    secondary = PocketSage,
    onSecondary = Color(0xFF162922),
    secondaryContainer = PocketDarkSurfaceVariant,
    onSecondaryContainer = PocketSage,
    tertiary = Color(0xFF8CC4A3),
    onTertiary = Color(0xFF10221C),
    background = PocketDarkBg,
    onBackground = Color(0xFFECF3EE),
    surface = PocketDarkSurface,
    onSurface = Color(0xFFECF3EE),
    surfaceVariant = PocketDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFAEC2B8),
    outline = Color(0xFF476358),
    outlineVariant = Color(0xFF2B3E36),
    error = Color(0xFFF49084),
    onError = Color(0xFF4A140F)
)

private val PocketTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun PocketBuddyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val financeColors = if (useDark) DarkFinanceColors else LightFinanceColors

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PocketTypography,
            content = content
        )
    }
}
