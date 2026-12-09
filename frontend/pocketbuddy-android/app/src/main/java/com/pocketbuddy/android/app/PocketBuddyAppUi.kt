package com.pocketbuddy.android.app

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.facebook.CallbackManager
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
import com.pocketbuddy.android.features.accounts.AccountsScreen
import com.pocketbuddy.android.features.auth.AuthMode
import com.pocketbuddy.android.features.auth.AuthScreen
import com.pocketbuddy.android.features.auth.SocialAuthProvider
import com.pocketbuddy.android.features.budgets.BudgetsScreen
import com.pocketbuddy.android.features.home.HomeScreen
import com.pocketbuddy.android.features.inbox.BankInboxScreen
import com.pocketbuddy.android.features.onboarding.OnboardingScreen
import com.pocketbuddy.android.features.overall.OverallScreen
import com.pocketbuddy.android.features.settings.SettingsScreen
import com.pocketbuddy.android.features.transactions.NoteImportSheet
import com.pocketbuddy.android.features.transactions.ReceiptScannerSheet
import com.pocketbuddy.android.features.transactions.TransactionEditorSheet
import com.pocketbuddy.android.features.transactions.TransactionsScreen
import com.pocketbuddy.android.services.SocialAuthHelper
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class TopTab(
    val route: String,
    val labelVi: String,
    val labelEn: String,
    val titleVi: String,
    val titleEn: String,
    val icon: ImageVector
) {
    HOME("home", "Hôm nay", "Today", "PocketBuddy", "PocketBuddy", Icons.Rounded.Home),
    OVERALL("overall", "Tổng quan", "Overview", "Tổng quan chi tiêu", "Spending Overview", Icons.Rounded.CalendarMonth),
    TRANSACTIONS("transactions", "Giao dịch", "Activity", "Lịch sử giao dịch", "Activity", Icons.AutoMirrored.Rounded.ReceiptLong),
    BUDGETS("budgets", "Ngân sách", "Budgets", "Ngân sách tháng", "Monthly Budgets", Icons.Rounded.PieChart),
    ACCOUNTS("accounts", "Ví", "Wallets", "Ví & Tài khoản", "Wallets & Accounts", Icons.Rounded.AccountBalanceWallet);

    fun label(lang: AppLanguage): String = lang.tr(labelVi, labelEn)
    fun title(lang: AppLanguage): String = lang.tr(titleVi, titleEn)
}

private const val ROUTE_INBOX = "inbox"
private const val ROUTE_SETTINGS = "settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketBuddyAppUi(
    viewModel: PocketBuddyViewModel,
    sharedNoteText: String? = null,
    onConsumeSharedNote: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopTab.HOME.route

    val appLanguage = LocalAppLanguage.current
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val financialGoals by viewModel.financialGoals.collectAsStateWithLifecycle()
    val cycleStartDay by viewModel.cycleStartDay.collectAsStateWithLifecycle()
    val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle()
    val exchangeRatesToVnd by viewModel.exchangeRatesToVnd.collectAsStateWithLifecycle()
    val exchangeRatesUpdatedAtMillis by viewModel.exchangeRatesUpdatedAtMillis.collectAsStateWithLifecycle()
    val isSyncingRates by viewModel.isSyncingRates.collectAsStateWithLifecycle()
    val authSession by viewModel.authSession.collectAsStateWithLifecycle()
    val lastCloudSyncAtMillis by viewModel.lastCloudSyncAtMillis.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val authErrorMessage by viewModel.authErrorMessage.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val overallPeriodMode by viewModel.overallPeriodMode.collectAsStateWithLifecycle()
    val selectedWeekStart by viewModel.selectedWeekStart.collectAsStateWithLifecycle()
    val selectedCalendarDate by viewModel.selectedCalendarDate.collectAsStateWithLifecycle()
    val selectedDayTransactions by viewModel.selectedDayTransactions.collectAsStateWithLifecycle()
    val todayTransactions by viewModel.todayTransactions.collectAsStateWithLifecycle()
    val todayDailyTarget by viewModel.todayDailyTarget.collectAsStateWithLifecycle()
    val overallSummary by viewModel.overallSummary.collectAsStateWithLifecycle()
    val smartInsights by viewModel.smartInsights.collectAsStateWithLifecycle()
    val txCategoryFilterId by viewModel.txCategoryFilterId.collectAsStateWithLifecycle()
    val accountsWithBalances by viewModel.accountsWithBalances.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val pendingNotifications by viewModel.pendingNotifications.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val debugLogs by viewModel.debugLogs.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val bankListenerEnabled by viewModel.bankListenerEnabled.collectAsStateWithLifecycle()
    val debugLogEnabled by viewModel.debugLogEnabled.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showTransactionSheet by remember { mutableStateOf(false) }
    var showReceiptScanner by remember { mutableStateOf(false) }
    var showNoteImportSheet by remember { mutableStateOf(false) }
    var noteImportInitialText by remember { mutableStateOf("") }
    var editingTransaction by remember { mutableStateOf<TransactionDetail?>(null) }
    var prefillQuickAdd by remember { mutableStateOf<QuickAddParseResult?>(null) }
    var prefillReceipt by remember { mutableStateOf<ReceiptParseResult?>(null) }
    var prefillDate by remember { mutableStateOf<LocalDate?>(null) }
    var authOverlayMode by remember { mutableStateOf<AuthMode?>(null) }

    LaunchedEffect(sharedNoteText) {
        if (!sharedNoteText.isNullOrBlank()) {
            noteImportInitialText = sharedNoteText
            showNoteImportSheet = true
            if (onboardingCompleted == false) {
                viewModel.skipOnboarding()
            }
            onConsumeSharedNote()
        }
    }

    // Full-screen Login / Sign Up UI overlay wired live to PocketBuddy.Api (/api/auth)
    if (authOverlayMode != null) {
        val authSnackbarHost = remember { SnackbarHostState() }
        val context = LocalContext.current
        val activity = remember(context) { context.findComponentActivity() }
        val fbCallbackManager = remember { CallbackManager.Factory.create() }
        fun showAuthPreviewToast(vi: String, en: String) {
            coroutineScope.launch {
                authSnackbarHost.showSnackbar(appLanguage.tr(vi, en))
            }
        }
        fun finishAuthSuccess() {
            authOverlayMode = null
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AuthScreen(
                initialMode = authOverlayMode!!,
                isLoading = isAuthLoading,
                serverError = authErrorMessage,
                onClearServerError = viewModel::clearAuthError,
                onLanguageChange = viewModel::setAppLanguage,
                onBack = {
                    viewModel.clearAuthError()
                    authOverlayMode = null
                },
                onContinueOffline = {
                    viewModel.clearAuthError()
                    authOverlayMode = null
                    if (onboardingCompleted == false) {
                        viewModel.skipOnboarding()
                    }
                },
                onPhoneLogin = {
                    showAuthPreviewToast(
                        "Đăng nhập bằng SĐT đang được phát triển — hãy dùng tab Email nhé!",
                        "Phone sign-in is coming soon — please use the Email tab!"
                    )
                },
                onEmailLogin = { payload ->
                    viewModel.loginWithEmail(
                        email = payload.email,
                        password = payload.password,
                        onSuccess = ::finishAuthSuccess
                    )
                },
                onSignUp = { payload ->
                    viewModel.registerWithEmail(
                        fullName = payload.fullName,
                        email = payload.email,
                        password = payload.password,
                        onSuccess = ::finishAuthSuccess
                    )
                },
                onSocialLogin = { provider, _ ->
                    val hostActivity = activity
                    if (hostActivity == null) {
                        showAuthPreviewToast(
                            "Không thể mở cửa sổ đăng nhập trên màn hình này.",
                            "Unable to launch sign-in from this screen."
                        )
                    } else {
                        viewModel.clearAuthError()
                        when (provider) {
                            SocialAuthProvider.GMAIL -> {
                                coroutineScope.launch {
                                    SocialAuthHelper.requestGoogleIdToken(hostActivity, appLanguage).fold(
                                        onSuccess = { idToken ->
                                            viewModel.loginWithGoogleIdToken(
                                                idToken = idToken,
                                                onSuccess = ::finishAuthSuccess
                                            )
                                        },
                                        onFailure = { err ->
                                            viewModel.setAuthError(
                                                err.message ?: appLanguage.tr("Đăng nhập Google thất bại.", "Google sign-in failed.")
                                            )
                                        }
                                    )
                                }
                            }
                            SocialAuthProvider.FACEBOOK -> {
                                SocialAuthHelper.requestFacebookAccessToken(
                                    activity = hostActivity,
                                    callbackManager = fbCallbackManager,
                                    lang = appLanguage
                                ) { tokenResult ->
                                    tokenResult.fold(
                                        onSuccess = { accessToken ->
                                            viewModel.loginWithFacebookAccessToken(
                                                accessToken = accessToken,
                                                onSuccess = ::finishAuthSuccess
                                            )
                                        },
                                        onFailure = { err ->
                                            viewModel.setAuthError(
                                                err.message ?: appLanguage.tr("Đăng nhập Facebook thất bại.", "Facebook login failed.")
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                onVerifyOtp = { _, _, _ ->
                    showAuthPreviewToast(
                        "Xác thực OTP SMS đang được phát triển — hãy dùng tab Email nhé!",
                        "SMS OTP verification is coming soon — please use the Email tab!"
                    )
                },
                onRequestPasswordReset = { _ ->
                    showAuthPreviewToast(
                        "Tính năng đặt lại mật khẩu qua Email sẽ sớm mở trên máy chủ.",
                        "Email password reset will be enabled on the server soon."
                    )
                }
            )
            SnackbarHost(
                hostState = authSnackbarHost,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
        return
    }

    // Show 5-step MVP Onboarding Wizard on first launch (or when re-opened from Settings)
    when (onboardingCompleted) {
        null -> {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        false -> {
            val hasRealExistingWallets = transactions.isNotEmpty() ||
                accountsWithBalances.size > 1 ||
                accountsWithBalances.any { it.account.initialBalance != 0L }
            val onboardingExistingAccounts = if (hasRealExistingWallets) {
                accountsWithBalances.map { it.account.copy(initialBalance = it.currentBalance) }
            } else {
                emptyList()
            }
            OnboardingScreen(
                appLanguage = appLanguage,
                onLanguageChange = viewModel::setAppLanguage,
                initialBaseCurrency = baseCurrency,
                initialUserName = userName,
                initialGoals = financialGoals,
                initialCycleStartDay = cycleStartDay,
                existingAccounts = onboardingExistingAccounts,
                onOpenAuth = if (authSession == null) { mode -> authOverlayMode = mode } else null,
                onFinish = { name, goals, cycleDay, currency, wallets, enableNoti, openFirstTx ->
                    viewModel.completeOnboarding(
                        userName = name,
                        financialGoals = goals,
                        cycleStartDay = cycleDay,
                        chosenBaseCurrency = currency,
                        wallets = wallets,
                        enableNotificationListener = enableNoti
                    )
                    if (openFirstTx) {
                        editingTransaction = null
                        prefillQuickAdd = null
                        prefillReceipt = null
                        prefillDate = null
                        showTransactionSheet = true
                    }
                },
                onSkip = viewModel::skipOnboarding
            )
            return
        }
        true -> Unit
    }

    val isSubScreen = currentRoute == ROUTE_SETTINGS || currentRoute == ROUTE_INBOX
    val currentTab = TopTab.entries.firstOrNull { it.route == currentRoute } ?: TopTab.HOME
    val topBarTitle = when (currentRoute) {
        ROUTE_SETTINGS -> tr("Cài đặt", "Settings")
        ROUTE_INBOX -> tr("Thông báo ngân hàng", "Bank Inbox")
        TopTab.HOME.route -> if (userName.isNotBlank()) {
            tr("Chào ${userName.trim()}!", "Hi ${userName.trim()}!")
        } else {
            currentTab.title(appLanguage)
        }
        else -> currentTab.title(appLanguage)
    }
    val showFab = currentRoute == TopTab.HOME.route ||
        (currentRoute == TopTab.TRANSACTIONS.route && transactions.isNotEmpty())

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (isSubScreen) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("Quay lại", "Back")
                            )
                        }
                    }
                },
                actions = {
                    if (!isSubScreen) {
                        IconButton(onClick = { navController.navigate(ROUTE_INBOX) }) {
                            if (pendingCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge { Text(if (pendingCount > 9) "9+" else pendingCount.toString()) }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = tr("Hộp thư biến động ngân hàng", "Bank Inbox")
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = tr("Hộp thư biến động ngân hàng", "Bank Inbox")
                                )
                            }
                        }
                        IconButton(onClick = { navController.navigate(ROUTE_SETTINGS) }) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = tr("Cài đặt", "Settings")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (!isSubScreen) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        TopTab.entries.forEach { tab ->
                            val tabLabel = tab.label(appLanguage)
                            val isSelected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(tab.icon, contentDescription = tabLabel)
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        letterSpacing = (-0.2).sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (showFab) {
                FloatingActionButton(
                    onClick = {
                        editingTransaction = null
                        prefillQuickAdd = null
                        prefillReceipt = null
                        prefillDate = null
                        showTransactionSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("Thêm giao dịch mới", "Add transaction"))
                }
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    actionColor = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = TopTab.HOME.route
            ) {
                composable(TopTab.HOME.route) {
                    HomeScreen(
                        dailyTarget = todayDailyTarget,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        accountsWithBalances = accountsWithBalances,
                        todayTransactions = todayTransactions,
                        pendingCount = pendingCount,
                        financialGoals = financialGoals,
                        onParseQuickAdd = viewModel::parseQuickAdd,
                        onSaveQuickAdd = viewModel::saveQuickAdd,
                        onEditQuickAdd = { parsed ->
                            editingTransaction = null
                            prefillQuickAdd = parsed
                            prefillReceipt = null
                            prefillDate = null
                            showTransactionSheet = true
                        },
                        onOpenReceiptScanner = { showReceiptScanner = true },
                        onOpenNoteImport = {
                            noteImportInitialText = ""
                            showNoteImportSheet = true
                        },
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onOpenBudgets = { navigateToTab(TopTab.BUDGETS.route) },
                        onOpenInbox = { navController.navigate(ROUTE_INBOX) },
                        onOpenAllTransactions = {
                            viewModel.setTransactionCategoryFilter(null)
                            navigateToTab(TopTab.TRANSACTIONS.route)
                        },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
                            prefillReceipt = null
                            prefillDate = null
                            showTransactionSheet = true
                        }
                    )
                }

                composable(TopTab.OVERALL.route) {
                    OverallScreen(
                        periodMode = overallPeriodMode,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        selectedMonth = selectedMonth,
                        selectedWeekStart = selectedWeekStart,
                        selectedCalendarDate = selectedCalendarDate,
                        selectedDayTransactions = selectedDayTransactions,
                        overallSummary = overallSummary,
                        smartInsights = smartInsights,
                        onPeriodModeChange = viewModel::setOverallPeriodMode,
                        onPreviousPeriod = viewModel::previousOverallPeriod,
                        onNextPeriod = viewModel::nextOverallPeriod,
                        onSelectCalendarDate = viewModel::selectCalendarDate,
                        onAddTransactionForDate = { date ->
                            editingTransaction = null
                            prefillQuickAdd = null
                            prefillReceipt = null
                            prefillDate = date
                            showTransactionSheet = true
                        },
                        onOpenCategoryTransactions = { catId ->
                            viewModel.setTransactionCategoryFilter(catId)
                            navigateToTab(TopTab.TRANSACTIONS.route)
                        },
                        onOpenAllTransactions = {
                            viewModel.setTransactionCategoryFilter(null)
                            navigateToTab(TopTab.TRANSACTIONS.route)
                        },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
                            prefillReceipt = null
                            prefillDate = null
                            showTransactionSheet = true
                        }
                    )
                }

                composable(TopTab.TRANSACTIONS.route) {
                    TransactionsScreen(
                        transactions = transactions,
                        accounts = accountsWithBalances.map { it.account },
                        categories = categories,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        selectedCategoryFilterId = txCategoryFilterId,
                        onClearCategoryFilter = { viewModel.setTransactionCategoryFilter(null) },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
                            prefillReceipt = null
                            prefillDate = null
                            showTransactionSheet = true
                        },
                        onAddTransaction = {
                            editingTransaction = null
                            prefillQuickAdd = null
                            prefillReceipt = null
                            prefillDate = null
                            showTransactionSheet = true
                        },
                        onOpenNoteImport = {
                            noteImportInitialText = ""
                            showNoteImportSheet = true
                        }
                    )
                }

                composable(TopTab.BUDGETS.route) {
                    BudgetsScreen(
                        selectedMonth = selectedMonth,
                        baseCurrency = baseCurrency,
                        budgets = budgets,
                        categories = categories,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onSaveBudget = viewModel::saveBudget,
                        onDeleteBudget = viewModel::deleteBudget
                    )
                }

                composable(TopTab.ACCOUNTS.route) {
                    AccountsScreen(
                        accountsWithBalances = accountsWithBalances,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        onSaveAccount = viewModel::saveAccount,
                        onArchiveAccount = viewModel::archiveAccount,
                        onReconcileAccount = viewModel::reconcileAccountBalance
                    )
                }

                composable(ROUTE_INBOX) {
                    BankInboxScreen(
                        pendingNotifications = pendingNotifications,
                        debugLogs = debugLogs,
                        accounts = accountsWithBalances.map { it.account },
                        categories = categories,
                        bankListenerEnabled = bankListenerEnabled,
                        onApprove = viewModel::approvePendingNotification,
                        onDismissPending = viewModel::dismissPendingNotification,
                        onSimulateNotification = { pkg, title, body ->
                            viewModel.simulateBankNotification(pkg, title, body)
                        },
                        onClearDebugLogs = viewModel::clearDebugLogs
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        appLanguage = appLanguage,
                        userName = userName,
                        cycleStartDay = cycleStartDay,
                        themeMode = themeMode,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        exchangeRatesUpdatedAtMillis = exchangeRatesUpdatedAtMillis,
                        isSyncingRates = isSyncingRates,
                        authSession = authSession,
                        lastCloudSyncAtMillis = lastCloudSyncAtMillis,
                        isAuthLoading = isAuthLoading,
                        bankListenerEnabled = bankListenerEnabled,
                        debugLogEnabled = debugLogEnabled,
                        categories = categories,
                        onLanguageChange = viewModel::setAppLanguage,
                        onUpdateUserProfile = viewModel::updateUserProfile,
                        onThemeModeChange = viewModel::setThemeMode,
                        onBaseCurrencyChange = viewModel::setBaseCurrency,
                        onExchangeRateChange = viewModel::setExchangeRateToVnd,
                        onRefreshExchangeRates = { viewModel.refreshExchangeRates(showFeedback = true) },
                        onBankListenerEnabledChange = viewModel::setBankListenerEnabled,
                        onDebugLogEnabledChange = viewModel::setDebugLogEnabled,
                        onSaveCategory = viewModel::saveCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onInspectBackupJson = viewModel::inspectBackupJson,
                        onExportJson = viewModel::exportBackupJson,
                        onImportJson = viewModel::importBackupJson,
                        onReopenOnboarding = {
                            navController.popBackStack()
                            viewModel.reopenOnboarding()
                        },
                        onOpenAuth = { mode ->
                            viewModel.clearAuthError()
                            authOverlayMode = mode
                        },
                        onSyncCloudProfile = { viewModel.syncCloudProfile(silent = false) },
                        onLogout = viewModel::logout,
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }
        }
    }

    if (showTransactionSheet) {
        TransactionEditorSheet(
            accounts = accountsWithBalances.map { it.account },
            categories = categories,
            exchangeRatesToVnd = exchangeRatesToVnd,
            initialDetail = editingTransaction,
            prefillQuickAdd = prefillQuickAdd,
            prefillReceipt = prefillReceipt,
            prefillDate = prefillDate,
            onOpenReceiptScanner = {
                showTransactionSheet = false
                prefillQuickAdd = null
                prefillReceipt = null
                prefillDate = null
                showReceiptScanner = true
            },
            onDismiss = {
                showTransactionSheet = false
                editingTransaction = null
                prefillQuickAdd = null
                prefillReceipt = null
                prefillDate = null
            },
            onSave = { existingId, type, amount, currencyCode, accountId, toAccountId, toAmount, categoryId, merchant, note, timeMillis, source, items ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    type = type,
                    amount = amount,
                    currencyCode = currencyCode,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    toAmount = toAmount,
                    categoryId = categoryId,
                    merchantName = merchant,
                    note = note,
                    transactionTimeMillis = timeMillis,
                    source = source,
                    items = items
                )
                showTransactionSheet = false
                editingTransaction = null
                prefillQuickAdd = null
                prefillReceipt = null
                prefillDate = null
            },
            onDelete = { id ->
                viewModel.deleteTransaction(id)
                showTransactionSheet = false
                editingTransaction = null
                prefillReceipt = null
                prefillDate = null
            }
        )
    }

    if (showReceiptScanner) {
        ReceiptScannerSheet(
            exchangeRatesToVnd = exchangeRatesToVnd,
            onParseOcrLines = viewModel::parseReceiptOcrLines,
            onApplyReceipt = { result ->
                showReceiptScanner = false
                editingTransaction = null
                prefillQuickAdd = null
                prefillDate = null
                prefillReceipt = result
                showTransactionSheet = true
            },
            onDismiss = { showReceiptScanner = false }
        )
    }

    if (showNoteImportSheet) {
        NoteImportSheet(
            initialText = noteImportInitialText,
            accounts = accountsWithBalances.map { it.account },
            categories = categories,
            baseCurrency = baseCurrency,
            onParseText = viewModel::parseNoteBulkImport,
            onCreateCurrencyWallet = viewModel::createQuickCurrencyWallet,
            onCommitImport = viewModel::saveNoteImportBatch,
            onShowMessage = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            },
            onDismiss = {
                showNoteImportSheet = false
                noteImportInitialText = ""
            }
        )
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
