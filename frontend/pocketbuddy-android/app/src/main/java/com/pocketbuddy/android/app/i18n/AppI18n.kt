package com.pocketbuddy.android.app.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.LocalizedNames
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.ThemeMode

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.VI }

@Composable
fun tr(vi: String, en: String): String = LocalAppLanguage.current.tr(vi, en)

@Composable
fun localizedCategoryName(rawName: String): String =
    LocalizedNames.categoryName(rawName, LocalAppLanguage.current)

@Composable
fun localizedWalletName(rawName: String): String =
    LocalizedNames.walletName(rawName, LocalAppLanguage.current)

@Composable
fun AccountType.localizedLabel(): String =
    LocalizedNames.accountTypeName(this, LocalAppLanguage.current)

@Composable
fun ThemeMode.localizedLabel(): String =
    LocalizedNames.themeModeName(this, LocalAppLanguage.current)
