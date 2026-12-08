package com.pocketbuddy.android.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.localizedLabel
import com.pocketbuddy.android.app.i18n.localizedWalletName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.domain.CalcKey
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity

/**
 * Built-in Financial Calculator Keypad (+ − × ÷ 000 / , =) tailored for VND & multi-currency entry.
 * Layout:
 * - Dedicated top quick-add shortcut strip (+10k, +50k, +100k, +500k) separated from editing controls
 * - 5-column × 4-row tactile grid (all keys >= 48dp height) with fixed bottom-right '=' / 'Xong' button
 */
@Composable
fun FinancialCalculatorKeypad(
    currencyCode: String,
    hasOperator: Boolean,
    onKey: (CalcKey) -> Unit,
    onQuickAddMinor: (Long) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currInfo = SupportedCurrencies.of(currencyCode)
    val allowDecimals = currInfo.decimalDigits > 0

    val quickIncrements = remember(currencyCode) {
        when (currencyCode.uppercase()) {
            "VND" -> listOf(10_000L to "+10k", 50_000L to "+50k", 100_000L to "+100k", 500_000L to "+500k")
            "JPY" -> listOf(500L to "+¥500", 1_000L to "+¥1k", 5_000L to "+¥5k", 10_000L to "+¥10k")
            else -> listOf(
                200L to "+2${currInfo.symbol}",
                500L to "+5${currInfo.symbol}",
                1_000L to "+10${currInfo.symbol}",
                5_000L to "+50${currInfo.symbol}"
            )
        }
    }

    val keyHeight = 48.dp
    val gridGap = 6.dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(gridGap)
        ) {
            // Dedicated Quick-Increment Strip (lighter borderless pills so digits stay visually primary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                quickIncrements.forEach { (deltaMinor, label) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onQuickAddMinor(deltaMinor) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Rows 1 & 2: [7 8 9 ÷ C] and [4 5 6 × ⌫]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                CalcKeyButton(label = "7", onClick = { onKey(CalcKey.D7) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "8", onClick = { onKey(CalcKey.D8) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "9", onClick = { onKey(CalcKey.D9) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "÷", isOperator = true, onClick = { onKey(CalcKey.DIV) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "C", isDanger = true, onClick = { onKey(CalcKey.CLEAR) }, modifier = Modifier.weight(1f).height(keyHeight))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                CalcKeyButton(label = "4", onClick = { onKey(CalcKey.D4) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "5", onClick = { onKey(CalcKey.D5) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "6", onClick = { onKey(CalcKey.D6) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcKeyButton(label = "×", isOperator = true, onClick = { onKey(CalcKey.MUL) }, modifier = Modifier.weight(1f).height(keyHeight))
                CalcBackspaceButton(onClick = { onKey(CalcKey.BACKSPACE) }, modifier = Modifier.weight(1f).height(keyHeight))
            }

            // Rows 3 & 4 paired with tall bottom-right '=' / 'Xong' button (102dp tall!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                Column(
                    modifier = Modifier.weight(4f),
                    verticalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gridGap)
                    ) {
                        CalcKeyButton(label = "1", onClick = { onKey(CalcKey.D1) }, modifier = Modifier.weight(1f).height(keyHeight))
                        CalcKeyButton(label = "2", onClick = { onKey(CalcKey.D2) }, modifier = Modifier.weight(1f).height(keyHeight))
                        CalcKeyButton(label = "3", onClick = { onKey(CalcKey.D3) }, modifier = Modifier.weight(1f).height(keyHeight))
                        CalcKeyButton(label = "−", isOperator = true, onClick = { onKey(CalcKey.SUB) }, modifier = Modifier.weight(1f).height(keyHeight))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gridGap)
                    ) {
                        if (allowDecimals) {
                            CalcKeyButton(label = "0", onClick = { onKey(CalcKey.D0) }, modifier = Modifier.weight(2f).height(keyHeight))
                            CalcKeyButton(label = ",", onClick = { onKey(CalcKey.DECIMAL) }, modifier = Modifier.weight(1f).height(keyHeight))
                        } else {
                            CalcKeyButton(label = "000", onClick = { onKey(CalcKey.TRIPLE_ZERO) }, modifier = Modifier.weight(1f).height(keyHeight))
                            CalcKeyButton(label = "0", onClick = { onKey(CalcKey.D0) }, modifier = Modifier.weight(2f).height(keyHeight))
                        }
                        CalcKeyButton(label = "+", isOperator = true, onClick = { onKey(CalcKey.ADD) }, modifier = Modifier.weight(1f).height(keyHeight))
                    }
                }

                // Fixed bottom-right Forest Primary Equals / Done button
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (hasOperator) onKey(CalcKey.EQUALS) else onDone()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (hasOperator) "=" else tr("Xong", "Done"),
                            fontSize = if (hasOperator) 24.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKeyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOperator: Boolean = false,
    isDanger: Boolean = false
) {
    val bgColor = when {
        isOperator -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isOperator) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        isDanger -> MaterialTheme.colorScheme.error
        isOperator -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = if (isOperator) 21.sp else 17.sp,
                fontWeight = if (isOperator || isDanger) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CalcBackspaceButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = tr("Xóa lùi", "Backspace"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Inline expandable Wallet Selector with CategoryBadge, currency pill & Forest checkmark.
 * Uses smooth inline expansion inside the card instead of PopupWindow/ExposedDropdownMenuBox
 * so it never suffers from double-toggle or ModalBottomSheet popup clipping across Android OEMs.
 */
@Composable
fun AccountDropdownSelector(
    accounts: List<AccountEntity>,
    selectedAccountId: Long,
    onSelectAccount: (Long) -> Unit,
    placeholder: String? = null,
    modifier: Modifier = Modifier
) {
    val resolvedPlaceholder = placeholder ?: tr("Chọn ví", "Select wallet")
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.id == selectedAccountId }
    val canExpand = accounts.size > 1 || (accounts.isNotEmpty() && selected == null)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canExpand) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected != null) {
                    val walletLabel = localizedWalletName(selected.name)
                    val typeLabel = selected.type.localizedLabel()
                    val showTypeSubtitle = !walletLabel.trim().equals(typeLabel.trim(), ignoreCase = true)
                    CategoryBadge(iconKey = selected.iconKey, colorHex = selected.colorHex, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = walletLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showTypeSubtitle) {
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = selected.currencyCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Text(
                        text = resolvedPlaceholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (canExpand) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) tr("Thu gọn danh sách ví", "Collapse wallets") else tr("Mở danh sách ví", "Expand wallets"),
                        tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded && accounts.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    accounts.forEachIndexed { idx, acc ->
                        val isSelected = acc.id == selectedAccountId
                        val accLabel = localizedWalletName(acc.name)
                        val accTypeLabel = acc.type.localizedLabel()
                        val showTypeSubtitle = !accLabel.trim().equals(accTypeLabel.trim(), ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    onSelectAccount(acc.id)
                                    expanded = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryBadge(iconKey = acc.iconKey, colorHex = acc.colorHex, size = 30.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = accLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (showTypeSubtitle) {
                                    Text(
                                        text = accTypeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = acc.currencyCode,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = tr("Đang chọn", "Selected"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (idx < accounts.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Paired From -> To wallet transfer card with a clear labeled Swap button & lighter visual framing.
 */
@Composable
fun TransferWalletPairCard(
    accounts: List<AccountEntity>,
    fromAccountId: Long,
    toAccountId: Long,
    onSelectFrom: (Long) -> Unit,
    onSelectTo: (Long) -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = tr("Từ ví", "From wallet"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            AccountDropdownSelector(
                accounts = accounts,
                selectedAccountId = fromAccountId,
                onSelectAccount = onSelectFrom,
                placeholder = tr("Chọn ví nguồn", "Select source wallet")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Đến ví", "To wallet"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (accounts.size >= 2) {
                    val swapCd = tr("Đổi ví nguồn và ví nhận", "Swap source and destination wallets")
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSwap)
                            .semantics { contentDescription = swapCd },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tr("Đảo chiều", "Swap"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            if (accounts.size < 2) {
                Text(
                    text = tr(
                        "Bạn cần tạo ít nhất 2 ví trong mục Ví để thực hiện chuyển ví.",
                        "Create at least 2 wallets in the Wallets tab to make a transfer."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                AccountDropdownSelector(
                    accounts = accounts.filter { it.id != fromAccountId },
                    selectedAccountId = toAccountId,
                    onSelectAccount = onSelectTo,
                    placeholder = tr("Chọn ví đích", "Select destination wallet")
                )
            }
        }
    }
}

/**
 * Visual Icon Grid for quick category selection:
 * - Zero ellipsis truncation (2-line wrapped labels with uniform card heights)
 * - Explicit Forest checkmark indicator on selected category
 */
@Composable
fun CategoryIconGrid(
    categories: List<CategoryEntity>,
    selectedCategoryId: Long,
    onSelectCategory: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val columns = 3
    val rows = remember(categories) { categories.chunked(columns) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        rows.forEach { rowCats ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                rowCats.forEach { cat ->
                    val selected = cat.id == selectedCategoryId
                    val shape = RoundedCornerShape(14.dp)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .clip(shape)
                            .clickable { onSelectCategory(cat.id) },
                        shape = shape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            }
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = tr("Đã chọn", "Selected"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 5.dp, end = 5.dp)
                                        .size(14.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.Center)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CategoryBadge(
                                    iconKey = cat.iconKey,
                                    colorHex = cat.colorHex,
                                    size = 28.dp
                                )
                                Text(
                                    text = localizedCategoryName(cat.name),
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                repeat(columns - rowCats.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
