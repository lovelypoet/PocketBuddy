package com.pocketbuddy.android.features.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.AccountDropdownSelector
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.ReconcileStrategy
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.WalletReconciliationCalculator
import com.pocketbuddy.android.domain.model.AccountType
import com.pocketbuddy.android.domain.model.AccountWithBalance
import kotlin.math.abs

/**
 * Wallet Balance Reconciliation Sheet (US-18 / Roadmap Phase 1 — Smart Experience).
 * Lets users enter their actual cash/bank balance, previews exact surplus/shortfall delta,
 * and applies either an adjustment transaction or a silent initial-balance alignment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileWalletSheet(
    accountsWithBalances: List<AccountWithBalance>,
    initialAccountId: Long? = null,
    onDismiss: () -> Unit,
    onConfirmReconcile: (
        accountId: Long,
        accountName: String,
        currencyCode: String,
        targetBalanceMinor: Long,
        strategy: ReconcileStrategy,
        note: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val financeColors = LocalFinanceColors.current

    var selectedAccountId by remember {
        mutableLongStateOf(initialAccountId ?: accountsWithBalances.firstOrNull()?.account?.id ?: 0L)
    }
    val selectedItem = accountsWithBalances.firstOrNull { it.account.id == selectedAccountId }
        ?: accountsWithBalances.firstOrNull()
        ?: return

    val account = selectedItem.account
    val currencyCode = account.currencyCode
    val currInfo = SupportedCurrencies.of(currencyCode)

    var actualBalanceText by remember(selectedAccountId) { mutableStateOf("") }
    var strategy by remember { mutableStateOf(ReconcileStrategy.INITIAL_BALANCE_ONLY) }
    var note by remember { mutableStateOf("") }

    val parsedTargetMinor = remember(actualBalanceText, currencyCode) {
        val trimmed = actualBalanceText.trim()
        if (trimmed.isEmpty()) null
        else {
            val isNegative = trimmed.startsWith("-")
            val unsigned = trimmed.removePrefix("-")
            val absMinor = CurrencyConverter.parseMajorInputToMinor(unsigned, currencyCode)
            absMinor?.let { if (isNegative) -it else it }
        }
    }

    val preview = parsedTargetMinor?.let {
        WalletReconciliationCalculator.compute(
            currentBalance = selectedItem.currentBalance,
            targetBalance = it
        )
    }
    val canConfirm = preview != null && preview.hasDifference

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            // Compact Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Đối soát số dư ví", "Reconcile wallet balance"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = tr(
                            "Khớp nhanh số dư trên app với số tiền thực tế hiện có",
                            "Align your app balance with your real cash or bank balance"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Đóng", "Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (scrollState.canScrollBackward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Wallet Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Chọn ví cần đối soát", "Select wallet"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AccountDropdownSelector(
                        accounts = accountsWithBalances.map { it.account },
                        selectedAccountId = account.id,
                        onSelectAccount = { selectedAccountId = it }
                    )
                }

                // 2. Current App Balance Summary Strip
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Số dư trên PocketBuddy", "Current app balance"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = CurrencyConverter.formatMoney(selectedItem.currentBalance, currencyCode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedItem.currentBalance < 0L) financeColors.expense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 3. Actual Balance Input (with live thousand-separator formatting)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Số dư thực tế hiện có", "Actual balance right now"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LargeBalanceInputField(
                        value = actualBalanceText,
                        onValueChange = { actualBalanceText = it },
                        currencyCode = currencyCode,
                        placeholder = if (currInfo.decimalDigits > 0) "0,00" else "0",
                        helperText = if (account.type == AccountType.CREDIT_CARD) {
                            tr(
                                "Nhập dấu trừ (-) phía trước nếu thẻ đang có dư nợ thực tế.",
                                "Include a minus sign (-) if your card currently carries a balance."
                            )
                        } else {
                            tr(
                                "Nhập đúng số tiền hiện đang có trong ví hoặc app ngân hàng.",
                                "Enter the exact amount currently in your wallet or bank app."
                            )
                        }
                    )
                }

                // 4. Live Delta Preview Banner
                if (preview != null) {
                    val (bgColor, accentColor, headline, subtitle) = when {
                        !preview.hasDifference -> QuadStyle(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.primary,
                            tr("Số dư đã khớp 100%", "Balance matches 100%"),
                            tr(
                                "Không có chênh lệch giữa ví thực tế và PocketBuddy.",
                                "No difference between your actual balance and PocketBuddy."
                            )
                        )
                        preview.delta > 0L -> QuadStyle(
                            financeColors.incomeContainer,
                            financeColors.income,
                            tr(
                                "Dư ${CurrencyConverter.formatMoney(preview.delta, currencyCode)} so với trên app",
                                "Actual balance is ${CurrencyConverter.formatMoney(preview.delta, currencyCode)} higher"
                            ),
                            tr(
                                "Chênh lệch +${CurrencyConverter.formatMoney(preview.delta, currencyCode)}.",
                                "Your real wallet holds more than the current app balance."
                            )
                        )
                        else -> QuadStyle(
                            financeColors.expenseContainer,
                            financeColors.expense,
                            tr(
                                "Thiếu ${CurrencyConverter.formatMoney(abs(preview.delta), currencyCode)} so với trên app",
                                "Actual balance is ${CurrencyConverter.formatMoney(abs(preview.delta), currencyCode)} lower"
                            ),
                            tr(
                                "Chênh lệch -${CurrencyConverter.formatMoney(abs(preview.delta), currencyCode)}.",
                                "Your real wallet holds less than the current app balance."
                            )
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (!preview.hasDifference) Icons.Rounded.CheckCircle else Icons.Rounded.Balance,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. Strategy Selector (Transparent accounting choice)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Cách ghi nhận chênh lệch", "How to record this difference"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ReconcileStrategyOption(
                        title = tr("Cập nhật thẳng số dư hiện tại (Khuyên dùng)", "Update current balance directly (Recommended)"),
                        subtitle = tr(
                            "Đặt ví về đúng số tiền vừa đếm, không tạo giao dịch giả và không làm lệch báo cáo Thu/Chi.",
                            "Sets your exact counted balance right away without adding fake income or expense entries."
                        ),
                        selected = strategy == ReconcileStrategy.INITIAL_BALANCE_ONLY,
                        onClick = { strategy = ReconcileStrategy.INITIAL_BALANCE_ONLY }
                    )
                    ReconcileStrategyOption(
                        title = tr("Tạo giao dịch điều chỉnh", "Record an adjustment"),
                        subtitle = tr(
                            "Ghi 1 khoản Thu/Chi điều chỉnh hôm nay vào mục Chi tiêu khác / Thu nhập khác (có tính vào báo cáo Thu/Chi).",
                            "Adds one adjustment entry today under Other Income / Other Expense (counted in reports)."
                        ),
                        selected = strategy == ReconcileStrategy.ADJUSTMENT_TRANSACTION,
                        onClick = { strategy = ReconcileStrategy.ADJUSTMENT_TRANSACTION }
                    )
                }

                // 6. Optional note when creating adjustment transaction
                AnimatedVisibility(visible = strategy == ReconcileStrategy.ADJUSTMENT_TRANSACTION) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Ghi chú đối soát (tùy chọn)", "Reconciliation note (optional)"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = {
                                Text(
                                    tr(
                                        "VD: Kiểm đếm tiền mặt cuối tuần...",
                                        "e.g., Weekend cash count"
                                    )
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
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            if (scrollState.canScrollForward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Sticky Single Primary Footer with explicit commitment summary
            val displayWalletName = localizedWalletName(account.name)
            val defaultReconcileNote = tr("Đối soát số dư ví", "Balance reconciliation")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (preview != null && preview.hasDifference) {
                    val footerSummary = when (strategy) {
                        ReconcileStrategy.ADJUSTMENT_TRANSACTION -> {
                            val formattedAdj = CurrencyConverter.formatMoney(preview.adjustmentAmount, currencyCode)
                            if (preview.delta > 0L) {
                                tr(
                                    "Sẽ tạo khoản thu điều chỉnh $formattedAdj (Thu nhập khác)",
                                    "Will add a $formattedAdj income adjustment (Other Income)"
                                )
                            } else {
                                tr(
                                    "Sẽ tạo khoản chi điều chỉnh $formattedAdj (Chi tiêu khác)",
                                    "Will add a $formattedAdj expense adjustment (Other Expense)"
                                )
                            }
                        }
                        ReconcileStrategy.INITIAL_BALANCE_ONLY -> tr(
                            "Sẽ cập nhật số dư ban đầu của ví $displayWalletName (không ghi Thu/Chi)",
                            "Will update $displayWalletName's starting balance (no income/expense added)"
                        )
                    }
                    Text(
                        text = footerSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        if (preview != null && preview.hasDifference) {
                            onConfirmReconcile(
                                account.id,
                                displayWalletName,
                                currencyCode,
                                preview.targetBalance,
                                strategy,
                                note.trim().takeIf { it.isNotBlank() } ?: defaultReconcileNote
                            )
                            onDismiss()
                        }
                    },
                    enabled = canConfirm,
                    shape = RoundedCornerShape(16.dp),
                    border = if (!canConfirm) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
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
                    Text(
                        text = if (preview != null && preview.hasDifference) {
                            tr(
                                "Điều chỉnh về ${CurrencyConverter.formatMoney(preview.targetBalance, currencyCode)}",
                                "Adjust to ${CurrencyConverter.formatMoney(preview.targetBalance, currencyCode)}"
                            )
                        } else {
                            tr("Xác nhận đối soát", "Confirm reconciliation")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ReconcileStrategyOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class QuadStyle<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
