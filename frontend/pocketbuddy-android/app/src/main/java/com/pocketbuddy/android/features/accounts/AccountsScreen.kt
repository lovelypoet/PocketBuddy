package com.pocketbuddy.android.features.accounts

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.AccountWithBalance
import com.pocketbuddy.android.domain.parser.SupportedVietnameseBanks

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    accountsWithBalances: List<AccountWithBalance>,
    onSaveAccount: (
        existingId: Long,
        name: String,
        type: AccountType,
        initialBalance: Long,
        colorHex: Long,
        linkedPackageName: String?
    ) -> Unit,
    onArchiveAccount: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }

    val totalBalance = accountsWithBalances.sumOf { it.currentBalance }
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "accounts_total") {
            PocketCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tổng tài sản (${accountsWithBalances.size} ví)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = FormatUtils.formatVnd(totalBalance),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(onClick = { showCreateSheet = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Thêm ví")
                    }
                }
            }
        }

        items(items = accountsWithBalances, key = { "account_${it.account.id}" }) { item ->
            val acc = item.account
            val linkedBank = acc.linkedPackageName?.let { SupportedVietnameseBanks.findByPackage(it) }
            PocketCard(onClick = { editingAccount = acc }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryBadge(iconKey = acc.iconKey, colorHex = acc.colorHex)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = acc.type.displayNameVi,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (linkedBank != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = "Liên kết thông báo",
                                    tint = financeColors.transfer,
                                    modifier = Modifier.height(14.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = linkedBank.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = financeColors.transfer
                                )
                            }
                        }
                    }
                    Text(
                        text = FormatUtils.formatVnd(item.currentBalance),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (item.currentBalance < 0L) financeColors.expense else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showCreateSheet || editingAccount != null) {
        val current = editingAccount
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var name by remember(current) { mutableStateOf(current?.name.orEmpty()) }
        var type by remember(current) { mutableStateOf(current?.type ?: AccountType.BANK) }
        var initialBalanceText by remember(current) {
            mutableStateOf(current?.initialBalance?.takeIf { it != 0L }?.toString().orEmpty())
        }
        var linkedPackage by remember(current) { mutableStateOf(current?.linkedPackageName) }
        var colorHex by remember(current) { mutableLongStateOf(current?.colorHex ?: IconRegistry.selectableColors.first()) }

        ModalBottomSheet(
            onDismissRequest = {
                showCreateSheet = false
                editingAccount = null
            },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (current == null) "Thêm ví / tài khoản" else "Chỉnh sửa ví",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (current != null && accountsWithBalances.size > 1) {
                        IconButton(
                            onClick = {
                                onArchiveAccount(current.id)
                                editingAccount = null
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Lưu trữ ví",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên ví / ngân hàng") },
                    placeholder = { Text("VD: BIDV, ZaloPay, Quỹ dự phòng") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(text = "Loại tài khoản", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.entries.forEach { accType ->
                        FilterChip(
                            selected = type == accType,
                            onClick = { type = accType },
                            label = { Text(accType.displayNameVi) }
                        )
                    }
                }

                OutlinedTextField(
                    value = initialBalanceText,
                    onValueChange = { raw -> initialBalanceText = raw.filter { it.isDigit() || it == '-' }.take(13) },
                    label = { Text("Số dư ban đầu (VND)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Liên kết app ngân hàng (để tự nhận diện thông báo)",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = linkedPackage == null,
                        onClick = { linkedPackage = null },
                        label = { Text("Không liên kết") }
                    )
                    SupportedVietnameseBanks.banks.forEach { bank ->
                        val primaryPkg = bank.packageNames.first()
                        FilterChip(
                            selected = linkedPackage in bank.packageNames,
                            onClick = {
                                linkedPackage = primaryPkg
                                if (name.isBlank()) name = bank.displayName
                            },
                            label = { Text(bank.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showCreateSheet = false
                            editingAccount = null
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Hủy")
                    }
                    Button(
                        onClick = {
                            val balance = initialBalanceText.toLongOrNull() ?: 0L
                            onSaveAccount(
                                current?.id ?: 0L,
                                name,
                                type,
                                balance,
                                colorHex,
                                linkedPackage
                            )
                            showCreateSheet = false
                            editingAccount = null
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1.5f).height(48.dp)
                    ) {
                        Text(if (current == null) "Tạo ví" else "Lưu thay đổi")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
