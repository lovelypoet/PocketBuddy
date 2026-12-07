package com.pocketbuddy.android.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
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
import com.pocketbuddy.android.features.dashboard.DashboardScreen
import com.pocketbuddy.android.features.inbox.BankInboxScreen
import com.pocketbuddy.android.features.settings.SettingsScreen
import com.pocketbuddy.android.features.transactions.TransactionEditorSheet
import com.pocketbuddy.android.features.transactions.TransactionsScreen
import kotlinx.coroutines.launch

private enum class TopTab(
    val route: String,
    val label: String,
    val title: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Tổng quan", "PocketBuddy", Icons.Rounded.Home),
    TRANSACTIONS("transactions", "Giao dịch", "Lịch sử giao dịch", Icons.AutoMirrored.Rounded.ReceiptLong),
    BUDGETS("budgets", "Ngân sách", "Ngân sách tháng", Icons.Rounded.PieChart),
    ACCOUNTS("accounts", "Ví", "Ví & Tài khoản", Icons.Rounded.AccountBalanceWallet),
    INBOX("inbox", "Hộp thư", "Thông báo ngân hàng", Icons.Rounded.Inbox)
}

private const val ROUTE_SETTINGS = "settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketBuddyAppUi(
    viewModel: PocketBuddyViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopTab.DASHBOARD.route

    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val accountsWithBalances by viewModel.accountsWithBalances.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val monthlySummary by viewModel.monthlySummary.collectAsStateWithLifecycle()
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

    val isSettingsRoute = currentRoute == ROUTE_SETTINGS
    val currentTab = TopTab.entries.firstOrNull { it.route == currentRoute } ?: TopTab.DASHBOARD
    val showFab = currentRoute == TopTab.DASHBOARD.route || currentRoute == TopTab.TRANSACTIONS.route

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
                        text = if (isSettingsRoute) "Cài đặt" else currentTab.title,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (isSettingsRoute) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Quay lại"
                            )
                        }
                    }
                },
                actions = {
                    if (!isSettingsRoute) {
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
            if (!isSettingsRoute) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                if (tab == TopTab.INBOX && pendingCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(if (pendingCount > 9) "9+" else pendingCount.toString()) }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label, maxLines = 1) }
                        )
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
                        showTransactionSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Thêm giao dịch mới")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = TopTab.DASHBOARD.route
            ) {
                composable(TopTab.DASHBOARD.route) {
                    DashboardScreen(
                        selectedMonth = selectedMonth,
                        accountsWithBalances = accountsWithBalances,
                        monthlySummary = monthlySummary,
                        recentTransactions = transactions,
                        pendingCount = pendingCount,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onParseQuickAdd = viewModel::parseQuickAdd,
                        onSaveQuickAdd = viewModel::saveQuickAdd,
                        onEditQuickAdd = { parsed ->
                            editingTransaction = null
                            prefillQuickAdd = parsed
                            showTransactionSheet = true
                        },
                        onOpenInbox = { navigateToTab(TopTab.INBOX.route) },
                        onOpenAllTransactions = { navigateToTab(TopTab.TRANSACTIONS.route) },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
                            showTransactionSheet = true
                        }
                    )
                }

                composable(TopTab.TRANSACTIONS.route) {
                    TransactionsScreen(
                        transactions = transactions,
                        accounts = accountsWithBalances.map { it.account },
                        onSelectTransaction = { detail ->
                            editingTransaction = detail
                            prefillQuickAdd = null
                            showTransactionSheet = true
                        }
                    )
                }

                composable(TopTab.BUDGETS.route) {
                    BudgetsScreen(
                        selectedMonth = selectedMonth,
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
                        onSaveAccount = viewModel::saveAccount,
                        onArchiveAccount = viewModel::archiveAccount
                    )
                }

                composable(TopTab.INBOX.route) {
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
                        themeMode = themeMode,
                        bankListenerEnabled = bankListenerEnabled,
                        debugLogEnabled = debugLogEnabled,
                        categories = categories,
                        onThemeModeChange = viewModel::setThemeMode,
                        onBankListenerEnabledChange = viewModel::setBankListenerEnabled,
                        onDebugLogEnabledChange = viewModel::setDebugLogEnabled,
                        onAddCategory = viewModel::saveCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onExportJson = viewModel::exportBackupJson,
                        onImportJson = viewModel::importBackupJson,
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
            initialDetail = editingTransaction,
            prefillQuickAdd = prefillQuickAdd,
            onDismiss = {
                showTransactionSheet = false
                editingTransaction = null
                prefillQuickAdd = null
            },
            onSave = { existingId, type, amount, accountId, toAccountId, categoryId, merchant, note, timeMillis, source, items ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = toAccountId,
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
            },
            onDelete = { id ->
                viewModel.deleteTransaction(id)
                showTransactionSheet = false
                editingTransaction = null
            }
        )
    }
}
