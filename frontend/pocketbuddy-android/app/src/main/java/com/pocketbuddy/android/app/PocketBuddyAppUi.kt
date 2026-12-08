package com.pocketbuddy.android.app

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.parser.QuickAddParseResult
import com.pocketbuddy.android.features.accounts.AccountsScreen
import com.pocketbuddy.android.features.budgets.BudgetsScreen
import com.pocketbuddy.android.features.home.HomeScreen
import com.pocketbuddy.android.features.inbox.BankInboxScreen
import com.pocketbuddy.android.features.onboarding.OnboardingScreen
import com.pocketbuddy.android.features.overall.OverallScreen
import com.pocketbuddy.android.features.settings.SettingsScreen
import com.pocketbuddy.android.features.transactions.TransactionEditorSheet
import com.pocketbuddy.android.features.transactions.TransactionsScreen
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class TopTab(
    val route: String,
    val label: String,
    val title: String,
    val icon: ImageVector
) {
    HOME("home", "Hôm nay", "PocketBuddy", Icons.Rounded.Home),
    OVERALL("overall", "Tổng quan", "Tổng quan chi tiêu", Icons.Rounded.CalendarMonth),
    TRANSACTIONS("transactions", "Giao dịch", "Lịch sử giao dịch", Icons.AutoMirrored.Rounded.ReceiptLong),
    BUDGETS("budgets", "Ngân sách", "Ngân sách tháng", Icons.Rounded.PieChart),
    ACCOUNTS("accounts", "Ví", "Ví & Tài khoản", Icons.Rounded.AccountBalanceWallet)
}

private const val ROUTE_INBOX = "inbox"
private const val ROUTE_SETTINGS = "settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketBuddyAppUi(
    viewModel: PocketBuddyViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopTab.HOME.route

    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val financialGoals by viewModel.financialGoals.collectAsStateWithLifecycle()
    val cycleStartDay by viewModel.cycleStartDay.collectAsStateWithLifecycle()
    val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle()
    val exchangeRatesToVnd by viewModel.exchangeRatesToVnd.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val overallPeriodMode by viewModel.overallPeriodMode.collectAsStateWithLifecycle()
    val selectedWeekStart by viewModel.selectedWeekStart.collectAsStateWithLifecycle()
    val selectedCalendarDate by viewModel.selectedCalendarDate.collectAsStateWithLifecycle()
    val selectedDayTransactions by viewModel.selectedDayTransactions.collectAsStateWithLifecycle()
    val todayTransactions by viewModel.todayTransactions.collectAsStateWithLifecycle()
    val todayDailyTarget by viewModel.todayDailyTarget.collectAsStateWithLifecycle()
    val overallSummary by viewModel.overallSummary.collectAsStateWithLifecycle()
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
    var editingTransaction by remember { mutableStateOf<TransactionDetail?>(null) }
    var prefillQuickAdd by remember { mutableStateOf<QuickAddParseResult?>(null) }
    var prefillDate by remember { mutableStateOf<LocalDate?>(null) }

    // Show 5-step MVP Onboarding Wizard on first launch (or when re-opened from Settings)
    when (onboardingCompleted) {
        null -> {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        false -> {
            OnboardingScreen(
                initialBaseCurrency = baseCurrency,
                initialUserName = userName,
                initialGoals = financialGoals,
                initialCycleStartDay = cycleStartDay,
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
        ROUTE_SETTINGS -> "Cài đặt"
        ROUTE_INBOX -> "Thông báo ngân hàng"
        TopTab.HOME.route -> if (userName.isNotBlank()) "Chào ${userName.trim()}!" else currentTab.title
        else -> currentTab.title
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
                                contentDescription = "Quay lại"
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
                                        contentDescription = "Hộp thư biến động ngân hàng"
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = "Hộp thư biến động ngân hàng"
                                )
                            }
                        }
                        IconButton(onClick = { navController.navigate(ROUTE_SETTINGS) }) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Cài đặt"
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
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(tab.icon, contentDescription = tab.label)
                                },
                                label = { Text(tab.label, maxLines = 1) }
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
                        prefillDate = null
                        showTransactionSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Thêm giao dịch mới")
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
                            prefillDate = null
                            showTransactionSheet = true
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
                        onPeriodModeChange = viewModel::setOverallPeriodMode,
                        onPreviousPeriod = viewModel::previousOverallPeriod,
                        onNextPeriod = viewModel::nextOverallPeriod,
                        onSelectCalendarDate = viewModel::selectCalendarDate,
                        onAddTransactionForDate = { date ->
                            editingTransaction = null
                            prefillQuickAdd = null
                            prefillDate = date
                            showTransactionSheet = true
                        },
                        onOpenCategoryTransactions = { catId ->
                            viewModel.setTransactionCategoryFilter(catId)
                            navigateToTab(TopTab.TRANSACTIONS.route)
                        },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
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
                            prefillDate = null
                            showTransactionSheet = true
                        },
                        onAddTransaction = {
                            editingTransaction = null
                            prefillQuickAdd = null
                            prefillDate = null
                            showTransactionSheet = true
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
                        userName = userName,
                        cycleStartDay = cycleStartDay,
                        themeMode = themeMode,
                        baseCurrency = baseCurrency,
                        exchangeRatesToVnd = exchangeRatesToVnd,
                        bankListenerEnabled = bankListenerEnabled,
                        debugLogEnabled = debugLogEnabled,
                        categories = categories,
                        onUpdateUserProfile = viewModel::updateUserProfile,
                        onThemeModeChange = viewModel::setThemeMode,
                        onBaseCurrencyChange = viewModel::setBaseCurrency,
                        onExchangeRateChange = viewModel::setExchangeRateToVnd,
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
            prefillDate = prefillDate,
            onDismiss = {
                showTransactionSheet = false
                editingTransaction = null
                prefillQuickAdd = null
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
                prefillDate = null
            },
            onDelete = { id ->
                viewModel.deleteTransaction(id)
                showTransactionSheet = false
                editingTransaction = null
                prefillDate = null
            }
        )
    }
}
