package com.pocketbuddy.android.features.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pocketbuddy.android.app.i18n.localizedLabel
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CurrencyDropdownField
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogMascot
import com.pocketbuddy.android.components.WalletTypeGrid2x2
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.LocalizedNames
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.features.auth.AuthMode
import com.pocketbuddy.android.services.BankNotificationListenerService

private const val TOTAL_STEPS = 5

private data class DraftOnboardingWallet(
    val existingId: Long = 0L,
    val name: String,
    val type: AccountType,
    val currencyCode: String,
    val initialBalanceMinor: Long,
    val colorHex: Long
)

private data class FinancialGoalOption(
    val id: String,
    val titleVi: String,
    val titleEn: String,
    val subtitleVi: String,
    val subtitleEn: String,
    val icon: ImageVector
)

private val financialGoalOptions = listOf(
    FinancialGoalOption(
        id = "TRACK_EXPENSES",
        titleVi = "Theo dõi chi tiêu hằng ngày",
        titleEn = "Track daily spending",
        subtitleVi = "Biết rõ dòng tiền mỗi ngày",
        subtitleEn = "See where your money goes daily",
        icon = Icons.Rounded.AutoGraph
    ),
    FinancialGoalOption(
        id = "MANAGE_BUDGET",
        titleVi = "Kiểm soát ngân sách tháng",
        titleEn = "Stay on monthly budgets",
        subtitleVi = "Nhắc nhẹ trước khi chạm hạn mức",
        subtitleEn = "Gentle alerts before overspending",
        icon = Icons.Rounded.PieChart
    ),
    FinancialGoalOption(
        id = "SAVE_MORE",
        titleVi = "Tiết kiệm nhiều hơn",
        titleEn = "Save more consistently",
        subtitleVi = "Tích lũy đều đặn cho mục tiêu",
        subtitleEn = "Grow savings step by step",
        icon = Icons.Rounded.Savings
    ),
    FinancialGoalOption(
        id = "MULTI_WALLET",
        titleVi = "Quản lý đa ví & đa tiền tệ",
        titleEn = "Manage multi-currency wallets",
        subtitleVi = "Theo dõi nhiều ví và ngoại tệ",
        subtitleEn = "Track wallets & currencies together",
        icon = Icons.Rounded.AccountBalanceWallet
    ),
    FinancialGoalOption(
        id = "BUILD_HABITS",
        titleVi = "Xây thói quen tài chính tốt",
        titleEn = "Build healthy money habits",
        subtitleVi = "Ghi chép nhanh gọn mỗi ngày",
        subtitleEn = "Quick daily tracking habits",
        icon = Icons.AutoMirrored.Rounded.TrendingUp
    )
)

private val quickCycleDays = listOf(1, 5, 15, 25)

@Composable
fun OnboardingScreen(
    appLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    initialBaseCurrency: String,
    initialUserName: String = "",
    initialGoals: Set<String> = emptySet(),
    initialCycleStartDay: Int = 1,
    existingAccounts: List<AccountEntity> = emptyList(),
    onOpenAuth: ((AuthMode) -> Unit)? = null,
    onFinish: (
        userName: String,
        goals: Set<String>,
        cycleStartDay: Int,
        baseCurrency: String,
        wallets: List<AccountEntity>,
        enableNotifications: Boolean,
        openFirstTransaction: Boolean
    ) -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var step by remember { mutableIntStateOf(0) }
    var userName by remember { mutableStateOf(initialUserName) }
    var selectedGoals by remember {
        mutableStateOf(
            initialGoals.ifEmpty { setOf("TRACK_EXPENSES") }
        )
    }
    var selectedBaseCurrency by remember { mutableStateOf(initialBaseCurrency) }
    var cycleStartDay by remember { mutableIntStateOf(initialCycleStartDay.coerceIn(1, 28)) }

    // Preload real existing wallets when reopening Onboarding; start clean (empty) on fresh install so no unwanted 0đ Cash wallet is forced
    val draftWallets = remember {
        mutableStateListOf<DraftOnboardingWallet>().apply {
            existingAccounts.forEach { acc ->
                add(
                    DraftOnboardingWallet(
                        existingId = acc.id,
                        name = acc.name,
                        type = acc.type,
                        currencyCode = acc.currencyCode,
                        initialBalanceMinor = acc.initialBalance,
                        colorHex = acc.colorHex
                    )
                )
            }
        }
    }

    var newWalletName by remember { mutableStateOf("") }
    var newWalletType by remember { mutableStateOf(AccountType.BANK) }
    var newWalletCurrency by remember { mutableStateOf(initialBaseCurrency) }
    var newWalletBalanceText by remember { mutableStateOf("") }

    // Sync real existing wallets if Room emits right after Onboarding opens
    LaunchedEffect(existingAccounts) {
        if (step == 0 && existingAccounts.isNotEmpty() && draftWallets.isEmpty()) {
            existingAccounts.forEach { acc ->
                draftWallets.add(
                    DraftOnboardingWallet(
                        existingId = acc.id,
                        name = acc.name,
                        type = acc.type,
                        currencyCode = acc.currencyCode,
                        initialBalanceMinor = acc.initialBalance,
                        colorHex = acc.colorHex
                    )
                )
            }
        }
    }

    fun commitDraftWalletIfFilled(): Boolean {
        val trimmed = newWalletName.trim()
        if (trimmed.isEmpty()) return false
        val balanceMinor = CurrencyConverter.parseMajorInputToMinor(
            newWalletBalanceText,
            newWalletCurrency
        ) ?: 0L
        val nextColor = IconRegistry.selectableColors[
            (draftWallets.size + 2) % IconRegistry.selectableColors.size
        ]
        draftWallets.add(
            DraftOnboardingWallet(
                name = trimmed,
                type = newWalletType,
                currencyCode = newWalletCurrency,
                initialBalanceMinor = balanceMinor,
                colorHex = nextColor
            )
        )
        newWalletName = ""
        newWalletBalanceText = ""
        return true
    }

    var enableNotiParser by remember { mutableStateOf(false) }
    var permissionGranted by remember {
        mutableStateOf(BankNotificationListenerService.isPermissionGranted(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = BankNotificationListenerService.isPermissionGranted(context)
                if (permissionGranted) enableNotiParser = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun finishOnboarding(openFirstTx: Boolean) {
        commitDraftWalletIfFilled()
        val effectiveWallets = if (draftWallets.isNotEmpty()) {
            draftWallets.toList()
        } else {
            // Only create default Cash (0) if the user left Step 4 completely blank
            listOf(
                DraftOnboardingWallet(
                    name = appLanguage.tr("Tiền mặt", "Cash"),
                    type = AccountType.CASH,
                    currencyCode = selectedBaseCurrency,
                    initialBalanceMinor = 0L,
                    colorHex = 0xFF2E7D32
                )
            )
        }
        val accounts = effectiveWallets.map { w ->
            AccountEntity(
                id = w.existingId,
                name = if (w.existingId > 0L) w.name else LocalizedNames.walletName(w.name, appLanguage),
                type = w.type,
                currencyCode = w.currencyCode,
                initialBalance = w.initialBalanceMinor,
                iconKey = when (w.type) {
                    AccountType.CASH -> "payments"
                    AccountType.BANK -> "account_balance"
                    AccountType.E_WALLET -> "account_balance_wallet"
                    AccountType.CREDIT_CARD -> "credit_card"
                },
                colorHex = w.colorHex,
                linkedPackageName = null
            )
        }
        onFinish(
            userName.trim(),
            selectedGoals,
            cycleStartDay,
            selectedBaseCurrency,
            accounts,
            enableNotiParser,
            openFirstTx
        )
    }

    val stickyStepTitle = when (step) {
        0 -> tr("Bước 1/$TOTAL_STEPS · Chào mừng", "Step 1/$TOTAL_STEPS · Welcome")
        1 -> tr("Bước 2/$TOTAL_STEPS · Mục tiêu tài chính", "Step 2/$TOTAL_STEPS · Financial goals")
        2 -> tr("Bước 3/$TOTAL_STEPS · Hồ sơ & Tiền tệ", "Step 3/$TOTAL_STEPS · Profile & Currency")
        3 -> tr("Bước 4/$TOTAL_STEPS · Tạo các ví của bạn", "Step 4/$TOTAL_STEPS · Set up your wallets")
        else -> tr("Bước 5/$TOTAL_STEPS · Sẵn sàng bắt đầu", "Step 5/$TOTAL_STEPS · Ready to go")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top 5-Segment Progress Bar + Skip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (i in 0 until TOTAL_STEPS) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (i <= step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
            if (step > 0 || onOpenAuth == null) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = tr("Bỏ qua", "Skip"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSkip)
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stickyStepTitle,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))

        // Animated Step Body (each step keeps its own clean scroll state)
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 4 } + fadeOut())
                }
            },
            label = "onboarding_step",
            modifier = Modifier.weight(1f)
        ) { activeStep ->
            val stepScroll = rememberScrollState()
            Column(modifier = Modifier.fillMaxSize()) {
                HorizontalDivider(
                    color = if (stepScroll.canScrollBackward) {
                        MaterialTheme.colorScheme.outlineVariant
                    } else {
                        MaterialTheme.colorScheme.background
                    }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(stepScroll)
                        .padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (activeStep) {
                        // STEP 1/5: WELCOME + LANGUAGE SWITCHER (Unified bright tone matching Steps 2-5!)
                        0 -> {
                            // Instant Language Selector Pill (VI | EN)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = tr("Ngôn ngữ", "Language"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    AppLanguage.entries.forEach { langOption ->
                                        val active = appLanguage == langOption
                                        val pillShape = RoundedCornerShape(10.dp)
                                        Surface(
                                            modifier = Modifier
                                                .clip(pillShape)
                                                .clickable { onLanguageChange(langOption) },
                                            shape = pillShape,
                                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            border = BorderStroke(
                                                width = if (active) 1.5.dp else 1.dp,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            )
                                        ) {
                                            Text(
                                                text = langOption.nativeLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(116.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketFrogMascot(
                                            mood = FrogMood.WELCOME,
                                            size = 102.dp,
                                            showSparkles = true,
                                            darkBackground = false,
                                            animateIdle = true
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = tr("Chào mừng đến PocketBuddy", "Welcome to PocketBuddy"),
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = tr(
                                            "Quản lý chi tiêu nhẹ nhàng, rõ ràng mỗi ngày.",
                                            "Calm, clear everyday money tracking."
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            OnboardingValueRow(
                                icon = Icons.Rounded.CloudSync,
                                title = tr("Riêng tư & đồng bộ đa thiết bị", "Private & ready to sync")
                            )
                            OnboardingValueRow(
                                icon = Icons.Rounded.AccountBalanceWallet,
                                title = tr("Quản lý đa ví & đa tiền tệ", "Multi-wallet & multi-currency")
                            )
                            OnboardingValueRow(
                                icon = Icons.Rounded.Speed,
                                title = tr("Ghi chi tiêu nhanh trong 5 giây", "Log expenses in 5 seconds")
                            )
                        }

                        // STEP 2/5: FINANCIAL GOALS (Multi-Select Personalization)
                        1 -> {
                            MascotStepPromptRow(
                                mood = FrogMood.DETECTIVE,
                                title = tr("Mục tiêu của bạn là gì?", "What are your goals?"),
                                subtitle = tr("Chọn một hoặc nhiều mục tiêu.", "Pick one or more goals.")
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                financialGoalOptions.forEach { goal ->
                                    val selected = goal.id in selectedGoals
                                    GoalOptionCard(
                                        option = goal,
                                        selected = selected,
                                        onClick = {
                                            selectedGoals = if (selected) {
                                                selectedGoals - goal.id
                                            } else {
                                                selectedGoals + goal.id
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // STEP 3/5: PROFILE & BASE CURRENCY
                        2 -> {
                            MascotStepPromptRow(
                                mood = FrogMood.WELCOME,
                                title = tr("Thiết lập cá nhân", "Personal setup"),
                                subtitle = tr("Có thể đổi lại sau trong Cài đặt.", "Change anytime in Settings.")
                            )

                            PocketCard {
                                Text(
                                    text = tr("Tên hiển thị (tùy chọn)", "Display name (optional)"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = userName,
                                    onValueChange = { userName = it.take(32) },
                                    placeholder = { Text(tr("Nhập tên của bạn...", "Enter your name...")) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            PocketCard {
                                Text(
                                    text = tr("Đơn vị tiền tệ chính", "Primary currency"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                CurrencyDropdownField(
                                    selectedCode = selectedBaseCurrency,
                                    onSelectCode = { code ->
                                        selectedBaseCurrency = code
                                        newWalletCurrency = code
                                    }
                                )
                            }

                            PocketCard {
                                Text(
                                    text = tr("Ngày bắt đầu chu kỳ tháng", "Monthly cycle start day"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickCycleDays.forEach { day ->
                                        val active = cycleStartDay == day
                                        val shape = RoundedCornerShape(12.dp)
                                        val label = tr("Ngày $day", "Day $day")
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(shape)
                                                .clickable { cycleStartDay = day },
                                            shape = shape,
                                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                width = if (active) 1.5.dp else 1.dp,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            )
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // STEP 4/5: CREATE YOUR WALLETS (9.1/10 Wallet Builder)
                        3 -> {
                            MascotStepPromptRow(
                                mood = FrogMood.WELCOME,
                                title = tr("Tạo các ví của bạn", "Set up your wallets"),
                                subtitle = tr(
                                    "Đặt tên ví, chọn tiền tệ và số dư ban đầu.",
                                    "Add your wallets with currency and balance."
                                )
                            )

                            if (draftWallets.isNotEmpty()) {
                                PocketCard {
                                    Text(
                                        text = tr(
                                            "Danh sách ví (${draftWallets.size})",
                                            "Your wallets (${draftWallets.size})"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    draftWallets.forEachIndexed { idx, w ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CategoryBadge(
                                                iconKey = when (w.type) {
                                                    AccountType.CASH -> "payments"
                                                    AccountType.BANK -> "account_balance"
                                                    AccountType.E_WALLET -> "account_balance_wallet"
                                                    AccountType.CREDIT_CARD -> "credit_card"
                                                },
                                                colorHex = w.colorHex,
                                                size = 36.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = localizedWalletName(w.name),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "${w.type.localizedLabel()} · ${w.currencyCode}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                CurrencyConverter.formatMoney(w.initialBalanceMinor, w.currencyCode),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (w.existingId == 0L) {
                                                IconButton(onClick = { draftWallets.removeAt(idx) }) {
                                                    Icon(Icons.Rounded.Close, contentDescription = tr("Xóa ví", "Remove wallet"))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            PocketCard {
                                Text(
                                    text = if (draftWallets.isEmpty()) {
                                        tr("Tạo ví đầu tiên", "Create your first wallet")
                                    } else {
                                        tr("Thêm ví khác", "Add another wallet")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(text = tr("Loại ví", "Wallet type"), style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.height(8.dp))
                                WalletTypeGrid2x2(
                                    selectedType = newWalletType,
                                    onSelectType = { pickedType ->
                                        val isDefaultCashName = newWalletName.trim().equals("Tiền mặt", ignoreCase = true) ||
                                            newWalletName.trim().equals("Cash", ignoreCase = true)
                                        if (pickedType == AccountType.CASH && newWalletName.isBlank()) {
                                            newWalletName = appLanguage.tr("Tiền mặt", "Cash")
                                        } else if (pickedType != AccountType.CASH && isDefaultCashName) {
                                            newWalletName = ""
                                        }
                                        newWalletType = pickedType
                                    }
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(text = tr("Tên ví", "Wallet name"), style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = newWalletName,
                                    onValueChange = { newWalletName = it },
                                    placeholder = {
                                        Text(
                                            when (newWalletType) {
                                                AccountType.CASH -> tr("VD: Tiền mặt, Quỹ chi tiêu...", "e.g., Cash, Daily wallet...")
                                                AccountType.BANK -> tr("VD: Tài khoản ngân hàng...", "e.g., Main bank account...")
                                                AccountType.E_WALLET -> tr("VD: Ví điện tử...", "e.g., Digital wallet...")
                                                AccountType.CREDIT_CARD -> tr("VD: Thẻ tín dụng...", "e.g., Credit card...")
                                            }
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(text = tr("Đơn vị tiền tệ", "Currency"), style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                CurrencyDropdownField(
                                    selectedCode = newWalletCurrency,
                                    onSelectCode = { newWalletCurrency = it }
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                val currInfo = SupportedCurrencies.of(newWalletCurrency)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = tr("Số dư ban đầu", "Initial balance"), style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = tr("Để trống = 0", "Blank = 0"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LargeBalanceInputField(
                                    value = newWalletBalanceText,
                                    onValueChange = { newWalletBalanceText = it },
                                    currencyCode = newWalletCurrency,
                                    placeholder = if (currInfo.decimalDigits > 0) "0,00" else "0",
                                    helperText = if (newWalletType == AccountType.CREDIT_CARD) {
                                        tr(
                                            "Nhập số âm nếu thẻ đang có dư nợ (VD: -2.000.000)",
                                            "Use a negative value if the card carries a balance (e.g., -250)"
                                        )
                                    } else null
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(
                                    onClick = { commitDraftWalletIfFilled() },
                                    enabled = newWalletName.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (newWalletName.isNotBlank()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("Thêm vào danh sách & tạo tiếp", "Add & create another"))
                                }
                            }
                        }

                        // STEP 5/5: READY TO GO + OPTIONAL BANK NOTIFICATION TOGGLE + AHA MOMENT!
                        else -> {
                            val financeColors = LocalFinanceColors.current
                            val greetingTitle = if (userName.isNotBlank()) {
                                tr("Sẵn sàng rồi, ${userName.trim()}!", "All set, ${userName.trim()}!")
                            } else {
                                tr("Mọi thứ đã sẵn sàng!", "You're all set!")
                            }

                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(120.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketFrogMascot(
                                            mood = FrogMood.HAPPY,
                                            size = 106.dp,
                                            showSparkles = true,
                                            darkBackground = false,
                                            animateIdle = true
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = greetingTitle,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = tr(
                                            "Bắt đầu quản lý tài chính nhẹ nhàng mỗi ngày.",
                                            "Start calm, clear money tracking today."
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val summaryCount = draftWallets.size.coerceAtLeast(1)
                                        SummaryHeroPill(
                                            tr(
                                                "$summaryCount ví",
                                                if (summaryCount == 1) "1 wallet" else "$summaryCount wallets"
                                            )
                                        )
                                        SummaryHeroPill(selectedBaseCurrency)
                                        SummaryHeroPill(tr("Chu kỳ ngày $cycleStartDay", "Cycle day $cycleStartDay"))
                                    }
                                }
                            }

                            // Progressive Optional Notification Parser Toggle (OFF by default)
                            PocketCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (enableNotiParser) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                        contentDescription = null,
                                        tint = if (enableNotiParser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr("Thông báo ngân hàng", "Bank notifications"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (permissionGranted && enableNotiParser) {
                                                tr("Đã bật · Duyệt trong Hộp thư", "Enabled · Review in Bank Inbox")
                                            } else {
                                                tr("Tùy chọn · Đọc biến động số dư", "Optional · Read balance alerts")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (permissionGranted && enableNotiParser) financeColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = enableNotiParser,
                                        onCheckedChange = { enableNotiParser = it },
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }

                                AnimatedVisibility(visible = enableNotiParser && !permissionGranted) {
                                    Column {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = {
                                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(tr("Cấp quyền đọc thông báo", "Notification access"), maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (stepScroll.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Navigation / Login-First & Aha Moment CTA
        if (step == 0 && onOpenAuth != null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { onOpenAuth(AuthMode.LOGIN) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Login,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("Đã có tài khoản? Đăng nhập", "Already have an account? Sign in"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { step += 1 },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = tr("Người mới · Bắt đầu thiết lập", "New here · Start setup"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else if (step < TOTAL_STEPS - 1) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step -= 1 },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text(tr("Quay lại", "Back"))
                        }
                    }
                    Button(
                        onClick = {
                            if (step == 3) {
                                commitDraftWalletIfFilled()
                            }
                            step += 1
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1.6f).height(52.dp)
                    ) {
                        val pendingWalletCount = draftWallets.size + if (step == 3 && newWalletName.isNotBlank()) 1 else 0
                        Text(
                            text = when {
                                step == 0 -> tr("Bắt đầu thiết lập", "Get started")
                                step == 3 && newWalletName.isNotBlank() -> tr(
                                    "Lưu ví & Tiếp tục ($pendingWalletCount ví)",
                                    "Save & Continue ($pendingWalletCount)"
                                )
                                step == 3 && draftWallets.isNotEmpty() -> tr(
                                    "Tiếp tục (${draftWallets.size} ví)",
                                    "Continue (${draftWallets.size})"
                                )
                                step == 3 -> tr("Dùng ví Tiền mặt (0đ)", "Use default Cash (0)")
                                else -> tr("Tiếp tục", "Continue")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            // Final Ready-to-Go Footer with Aha Moment primary action!
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { finishOnboarding(openFirstTx = true) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Ghi giao dịch đầu tiên", "Log first transaction"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (onOpenAuth != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            finishOnboarding(openFirstTx = false)
                            onOpenAuth(AuthMode.SIGN_UP)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("Tạo tài khoản / Đăng nhập đồng bộ Cloud", "Sign up / Sign in for Cloud Sync"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Quay lại", "Back"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { step -= 1 }
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                    )
                    Text(
                        text = tr("Vào màn Hôm nay →", "Go to Today →"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { finishOnboarding(openFirstTx = false) }
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MascotStepPromptRow(
    mood: FrogMood,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PocketFrogMascot(
            mood = mood,
            size = 74.dp,
            showSparkles = false,
            animateIdle = true
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GoalOptionCard(
    option: FinancialGoalOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr(option.titleVi, option.titleEn),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tr(option.subtitleVi, option.subtitleEn),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = tr("Đã chọn", "Selected"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SummaryHeroPill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun OnboardingValueRow(
    icon: ImageVector,
    title: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
