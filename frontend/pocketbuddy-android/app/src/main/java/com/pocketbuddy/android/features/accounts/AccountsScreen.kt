package com.pocketbuddy.android.features.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedLabel
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CurrencyDropdownField
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.WalletTypeGrid2x2
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.LocalizedNames
import com.pocketbuddy.android.domain.ReconcileStrategy
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.WalletReconciliationCalculator
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.parser.SupportedVietnameseBanks

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    accountsWithBalances: List<AccountWithBalance>,
    baseCurrency: String,
    exchangeRatesToVnd: Map<String, Double>,
    onSaveAccount: (
        existingId: Long,
        name: String,
        type: AccountType,
        currencyCode: String,
        initialBalance: Long,
        colorHex: Long,
        linkedPackageName: String?
    ) -> Unit,
    onArchiveAccount: (Long) -> Unit,
    onReconcileAccount: (
        accountId: Long,
        accountName: String,
        currencyCode: String,
        targetBalanceMinor: Long,
        strategy: ReconcileStrategy,
        note: String?
    ) -> Unit = { _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var editingAccount by remember { mutableStateOf<AccountWithBalance?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var reconcileAccountId by remember { mutableStateOf<Long?>(null) }
    var showReconcileSheet by remember { mutableStateOf(false) }

    val totalInBaseCurrency = remember(accountsWithBalances, baseCurrency, exchangeRatesToVnd) {
        accountsWithBalances.sumOf { item ->
            CurrencyConverter.convert(
                amountMinor = item.currentBalance,
                fromCode = item.account.currencyCode,
                toCode = baseCurrency,
                ratesToVnd = exchangeRatesToVnd
            )
        }
    }

    val hasForeignCurrency = remember(accountsWithBalances, baseCurrency) {
        accountsWithBalances.any { !it.account.currencyCode.equals(baseCurrency, ignoreCase = true) }
    }

    val nonZeroTotalsByCurrency = remember(accountsWithBalances) {
        accountsWithBalances
            .groupBy { it.account.currencyCode }
            .mapValues { (_, list) -> list.sumOf { it.currentBalance } }
            .filterValues { it != 0L }
    }

    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "accounts_total") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Tổng tài sản", "Total assets"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            val walletCountLabel = tr(
                                "${accountsWithBalances.size} ví",
                                if (accountsWithBalances.size == 1) "1 wallet" else "${accountsWithBalances.size} wallets"
                            )
                            Text(
                                text = if (hasForeignCurrency) {
                                    tr(
                                        "$walletCountLabel · quy đổi $baseCurrency",
                                        "$walletCountLabel · converted to $baseCurrency"
                                    )
                                } else {
                                    "$walletCountLabel · $baseCurrency"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.68f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = CurrencyConverter.formatMoney(totalInBaseCurrency, baseCurrency),
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (hasForeignCurrency && nonZeroTotalsByCurrency.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr("Theo tiền tệ: ", "By currency: ") + nonZeroTotalsByCurrency.entries.joinToString("  ·  ") { (code, sum) ->
                                CurrencyConverter.formatMoney(sum, code)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { showCreateSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("Thêm ví", "Add wallet"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (accountsWithBalances.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        reconcileAccountId = accountsWithBalances.firstOrNull()?.account?.id
                                        showReconcileSheet = true
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Balance,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tr("Đối soát", "Reconcile"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        items(items = accountsWithBalances, key = { "account_${it.account.id}" }) { item ->
            val acc = item.account
            val matchedApp = acc.linkedPackageName?.let { SupportedVietnameseBanks.findByPackage(it) }
            val showConverted = !acc.currencyCode.equals(baseCurrency, ignoreCase = true)
            val convertedBase = if (showConverted) {
                CurrencyConverter.convert(item.currentBalance, acc.currencyCode, baseCurrency, exchangeRatesToVnd)
            } else 0L

            PocketCard(onClick = { editingAccount = item }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryBadge(iconKey = acc.iconKey, colorHex = acc.colorHex, size = 44.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedWalletName(acc.name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val typeLabel = acc.type.localizedLabel()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "$typeLabel · ${acc.currencyCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (matchedApp != null) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = tr("Đang đọc thông báo", "Alerts enabled"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = CurrencyConverter.formatMoney(item.currentBalance, acc.currencyCode),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.currentBalance < 0L) financeColors.expense else MaterialTheme.colorScheme.onSurface
                        )
                        if (showConverted) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "≈ ${CurrencyConverter.formatMoney(convertedBase, baseCurrency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReconcileSheet && accountsWithBalances.isNotEmpty()) {
        ReconcileWalletSheet(
            accountsWithBalances = accountsWithBalances,
            initialAccountId = reconcileAccountId,
            onDismiss = { showReconcileSheet = false },
            onConfirmReconcile = onReconcileAccount
        )
    }

    if (showCreateSheet || editingAccount != null) {
        val currentItem = editingAccount
        val current = currentItem?.account
        val defaultNewType = remember(accountsWithBalances) {
            if (accountsWithBalances.any { it.account.type == AccountType.CASH }) {
                AccountType.BANK
            } else {
                AccountType.CASH
            }
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scrollState = rememberScrollState()

        var name by remember(current, lang) {
            mutableStateOf(current?.let { LocalizedNames.walletName(it.name, lang) }.orEmpty())
        }
        var type by remember(current) { mutableStateOf(current?.type ?: defaultNewType) }
        var currencyCode by remember(current) { mutableStateOf(current?.currencyCode ?: baseCurrency) }
        var balanceText by remember(currentItem) {
            mutableStateOf(
                currentItem?.let {
                    CurrencyConverter.formatMinorToEditableMajor(it.currentBalance, it.account.currencyCode)
                }.orEmpty()
            )
        }
        var editBalanceStrategy by remember(currentItem) {
            mutableStateOf(ReconcileStrategy.INITIAL_BALANCE_ONLY)
        }
        var linkedPackage by remember(current) { mutableStateOf(current?.linkedPackageName) }
        var parserEnabled by remember(current) { mutableStateOf(current?.linkedPackageName != null) }
        var showArchiveConfirm by remember(current) { mutableStateOf(false) }
        var colorHex by remember(current) {
            mutableLongStateOf(
                current?.colorHex ?: IconRegistry.selectableColors[accountsWithBalances.size % IconRegistry.selectableColors.size]
            )
        }

        val currInfo = SupportedCurrencies.of(currencyCode)
        val compatibleApps = remember(type) { SupportedVietnameseBanks.forWalletType(type) }

        val namePlaceholder = when (type) {
            AccountType.CASH -> tr("VD: Tiền mặt, Quỹ chi tiêu...", "e.g., Cash, Daily wallet...")
            AccountType.BANK -> tr("VD: Tài khoản ngân hàng...", "e.g., Main bank account...")
            AccountType.E_WALLET -> tr("VD: Ví điện tử...", "e.g., Digital wallet...")
            AccountType.CREDIT_CARD -> tr("VD: Thẻ tín dụng...", "e.g., Credit card...")
        }

        val parsedTargetBalanceMinor = remember(balanceText, currencyCode) {
            CurrencyConverter.parseMajorInputToMinor(balanceText, currencyCode) ?: 0L
        }
        val editingBalanceDelta = if (currentItem != null) {
            parsedTargetBalanceMinor - currentItem.currentBalance
        } else {
            0L
        }

        val balanceHelperText = when {
            type == AccountType.CREDIT_CARD -> tr(
                "Nhập số âm nếu thẻ đang có dư nợ (VD: -2.000.000)",
                "Use a negative value if the card carries a balance (e.g., -250)"
            )
            currentItem != null -> tr(
                "Nhập đúng số tiền bạn vừa đếm được — ví sẽ cập nhật thẳng mà không trừ lại các khoản chi cũ.",
                "Enter your actual counted balance — updates directly without re-subtracting past expenses."
            )
            else -> null
        }

        val parserSectionTitle = when (type) {
            AccountType.BANK -> tr("Đọc thông báo ngân hàng", "Parse bank notifications")
            AccountType.E_WALLET -> tr("Đọc thông báo ví điện tử", "Parse e-wallet notifications")
            AccountType.CREDIT_CARD -> tr("Đọc thông báo biến động thẻ", "Parse card alert notifications")
            AccountType.CASH -> ""
        }

        ModalBottomSheet(
            onDismissRequest = {
                showCreateSheet = false
                editingAccount = null
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = {
                BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Sticky Header — always visible even when body scrolls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (current == null) tr("Thêm ví mới", "Add new wallet") else tr("Chỉnh sửa ví", "Edit wallet"),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (current == null) {
                                tr("Quản lý tài chính theo cách của bạn.", "Track balances across currencies your way.")
                            } else {
                                tr("Cập nhật tên, loại ví hoặc số dư hiện tại.", "Update name, wallet type, or current balance.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (current != null && accountsWithBalances.size > 1) {
                        IconButton(onClick = { showArchiveConfirm = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = tr("Lưu trữ ví", "Archive wallet"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                if (scrollState.canScrollBackward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Scrollable Form Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (current != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    reconcileAccountId = current.id
                                    editingAccount = null
                                    showCreateSheet = false
                                    showReconcileSheet = true
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Balance,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("Đối soát số dư thực tế", "Reconcile actual balance"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = tr(
                                            "Khớp nhanh nếu số dư lệch với thực tế",
                                            "Quickly align if your real balance differs"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }
                    }

                    // 1. Wallet Name
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Tên ví", "Wallet name"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = {
                                Text(
                                    text = namePlaceholder,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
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
                    }

                    // 2. Wallet Type 2x2 Grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("Loại ví", "Wallet type"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        WalletTypeGrid2x2(
                            selectedType = type,
                            onSelectType = { newType ->
                                type = newType
                                val allowed = SupportedVietnameseBanks.forWalletType(newType)
                                if (newType == AccountType.CASH) {
                                    linkedPackage = null
                                    parserEnabled = false
                                } else if (linkedPackage != null && allowed.none { linkedPackage in it.packageNames }) {
                                    linkedPackage = null
                                    parserEnabled = false
                                }
                            }
                        )
                    }

                    // 3. Currency Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Đơn vị tiền tệ", "Currency"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        CurrencyDropdownField(
                            selectedCode = currencyCode,
                            onSelectCode = { currencyCode = it }
                        )
                    }

                    // 4. Current / Opening Balance (Large Font + Direct Balance Alignment)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (currentItem != null) {
                                    tr("Số dư hiện tại", "Current balance")
                                } else {
                                    tr("Số dư ban đầu", "Initial balance")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = tr("Để trống = 0", "Blank = 0"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LargeBalanceInputField(
                            value = balanceText,
                            onValueChange = { balanceText = it },
                            currencyCode = currencyCode,
                            placeholder = if (currInfo.decimalDigits > 0) "0,00" else "0",
                            helperText = balanceHelperText
                        )

                        AnimatedVisibility(visible = currentItem != null && editingBalanceDelta != 0L) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("Cập nhật số dư hiện tại", "Updating current balance"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = CurrencyConverter.formatMoney(
                                                amountMinor = editingBalanceDelta,
                                                currencyCode = currencyCode,
                                                showSign = true
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { editBalanceStrategy = ReconcileStrategy.INITIAL_BALANCE_ONLY }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = editBalanceStrategy == ReconcileStrategy.INITIAL_BALANCE_ONLY,
                                            onClick = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tr("Chốt thẳng mốc số dư (Khuyên dùng)", "Update balance directly (Recommended)"),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = tr(
                                                    "Không tạo giao dịch giả, giữ nguyên báo cáo Thu/Chi.",
                                                    "No fake transaction, keeps reports clean."
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { editBalanceStrategy = ReconcileStrategy.ADJUSTMENT_TRANSACTION }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = editBalanceStrategy == ReconcileStrategy.ADJUSTMENT_TRANSACTION,
                                            onClick = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = tr(
                                                "Ghi nhận chênh lệch vào Thu/Chi tháng này",
                                                "Record difference in this month's Income/Expense"
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Progressive Disclosure: Switch-gated compact bank/e-wallet selector (hidden for CASH)
                    AnimatedVisibility(
                        visible = type != AccountType.CASH && compatibleApps.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val matchedApp = linkedPackage?.let { SupportedVietnameseBanks.findByPackage(it) }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (parserEnabled) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            val next = !parserEnabled
                                            parserEnabled = next
                                            if (!next) {
                                                linkedPackage = null
                                            } else if (linkedPackage == null) {
                                                val autoMatch = compatibleApps.firstOrNull { app ->
                                                    name.isNotBlank() && (
                                                        app.displayName.contains(name.trim(), ignoreCase = true) ||
                                                            name.trim().contains(app.id, ignoreCase = true)
                                                        )
                                                }
                                                linkedPackage = (autoMatch ?: compatibleApps.first()).packageNames.first()
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (parserEnabled) {
                                            Icons.Rounded.NotificationsActive
                                        } else {
                                            Icons.Rounded.NotificationsNone
                                        },
                                        contentDescription = null,
                                        tint = if (parserEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = parserSectionTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (parserEnabled && matchedApp != null) {
                                                tr("Đang khớp: ${matchedApp.displayName}", "Matched: ${matchedApp.displayName}")
                                            } else {
                                                tr("Tùy chọn · Đang tắt (tự ghi tay)", "Optional · Off (manual entry)")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (parserEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = parserEnabled,
                                        onCheckedChange = { checked ->
                                            parserEnabled = checked
                                            if (!checked) {
                                                linkedPackage = null
                                            } else if (linkedPackage == null) {
                                                val autoMatch = compatibleApps.firstOrNull { app ->
                                                    name.isNotBlank() && (
                                                        app.displayName.contains(name.trim(), ignoreCase = true) ||
                                                            name.trim().contains(app.id, ignoreCase = true)
                                                        )
                                                }
                                                linkedPackage = (autoMatch ?: compatibleApps.first()).packageNames.first()
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }

                                AnimatedVisibility(visible = parserEnabled) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = tr(
                                                "Chỉ đọc văn bản thông báo trên máy để gợi ý khớp ví — KHÔNG kết nối hay đăng nhập tài khoản.",
                                                "Only reads on-device notification text to suggest matching this wallet — NEVER connects to or logs in to your bank."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            compatibleApps.forEach { bank ->
                                                val primaryPkg = bank.packageNames.first()
                                                val isSelected = linkedPackage in bank.packageNames
                                                CompactBankOptionPill(
                                                    label = bank.displayName,
                                                    selected = isSelected,
                                                    onClick = { linkedPackage = primaryPkg }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (scrollState.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Sticky Bottom CTA + Secondary Cancel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            val finalLinkedPkg = if (type == AccountType.CASH || !parserEnabled) null else linkedPackage
                            if (currentItem == null || current == null) {
                                onSaveAccount(
                                    0L,
                                    name,
                                    type,
                                    currencyCode,
                                    parsedTargetBalanceMinor,
                                    colorHex,
                                    finalLinkedPkg
                                )
                            } else {
                                val delta = parsedTargetBalanceMinor - currentItem.currentBalance
                                val resolvedInitialBalance = if (
                                    delta != 0L && editBalanceStrategy == ReconcileStrategy.INITIAL_BALANCE_ONLY
                                ) {
                                    WalletReconciliationCalculator.adjustedInitialBalance(
                                        currentInitialBalance = current.initialBalance,
                                        currentBalance = currentItem.currentBalance,
                                        targetCurrentBalance = parsedTargetBalanceMinor
                                    )
                                } else {
                                    current.initialBalance
                                }
                                onSaveAccount(
                                    current.id,
                                    name,
                                    type,
                                    currencyCode,
                                    resolvedInitialBalance,
                                    colorHex,
                                    finalLinkedPkg
                                )
                                if (delta != 0L && editBalanceStrategy == ReconcileStrategy.ADJUSTMENT_TRANSACTION) {
                                    onReconcileAccount(
                                        current.id,
                                        LocalizedNames.walletName(name.trim().ifBlank { current.name }, lang),
                                        currencyCode,
                                        parsedTargetBalanceMinor,
                                        ReconcileStrategy.ADJUSTMENT_TRANSACTION,
                                        lang.tr("Đối soát số dư ví", "Balance reconciliation")
                                    )
                                }
                            }
                            showCreateSheet = false
                            editingAccount = null
                        },
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        border = if (name.isBlank()) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (current == null) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (current == null) tr("Tạo ví", "Create wallet") else tr("Lưu thay đổi", "Save changes"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    TextButton(
                        onClick = {
                            showCreateSheet = false
                            editingAccount = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("Hủy", "Cancel"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (showArchiveConfirm && current != null) {
            val walletDisplayName = localizedWalletName(current.name)
            AlertDialog(
                onDismissRequest = { showArchiveConfirm = false },
                title = { Text(tr("Lưu trữ ví \"$walletDisplayName\"?", "Archive \"$walletDisplayName\"?")) },
                text = {
                    Text(
                        tr(
                            "Ví sẽ được ẩn khỏi danh sách hoạt động nhưng lịch sử giao dịch trước đây vẫn được giữ nguyên.",
                            "This wallet will be hidden from active lists, while your transaction history stays intact."
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onArchiveAccount(current.id)
                            showArchiveConfirm = false
                            editingAccount = null
                        }
                    ) {
                        Text(tr("Lưu trữ", "Archive"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showArchiveConfirm = false }) {
                        Text(tr("Hủy", "Cancel"))
                    }
                }
            )
        }
    }
}

@Composable
private fun CompactBankOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = Modifier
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
