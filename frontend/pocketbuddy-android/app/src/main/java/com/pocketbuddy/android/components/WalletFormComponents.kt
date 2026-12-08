package com.pocketbuddy.android.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedLabel
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.domain.LocalizedNames
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountType

/**
 * 2x2 selectable card grid with Material Icons and active check badge for Wallet Type selection.
 */
@Composable
fun WalletTypeGrid2x2(
    selectedType: AccountType,
    onSelectType: (AccountType) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        AccountType.CASH to AccountType.BANK,
        AccountType.E_WALLET to AccountType.CREDIT_CARD
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { (left, right) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WalletTypeCard(
                    type = left,
                    selected = selectedType == left,
                    onClick = { onSelectType(left) },
                    modifier = Modifier.weight(1f)
                )
                WalletTypeCard(
                    type = right,
                    selected = selectedType == right,
                    onClick = { onSelectType(right) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WalletTypeCard(
    type: AccountType,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val icon: ImageVector = when (type) {
        AccountType.CASH -> Icons.Rounded.Payments
        AccountType.BANK -> Icons.Rounded.AccountBalance
        AccountType.E_WALLET -> Icons.Rounded.AccountBalanceWallet
        AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
    }

    Surface(
        modifier = modifier
            .height(82.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = tr("Đã chọn", "Selected"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = type.localizedLabel(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * Clean Material 3 Dropdown selector for currency (e.g., "VN  VND – Việt Nam Đồng").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyDropdownField(
    selectedCode: String,
    onSelectCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val current = SupportedCurrencies.of(selectedCode)
    val lang = LocalAppLanguage.current

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = "${current.code} – ${LocalizedNames.currencyShortName(current.code, lang)}",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            leadingIcon = {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currencyRegionTag(current.code),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        ) {
            SupportedCurrencies.all.forEach { curr ->
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${currencyRegionTag(curr.code)}  ${curr.code} – ${LocalizedNames.currencyShortName(curr.code, lang)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (curr.code == selectedCode) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = curr.symbol,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    onClick = {
                        onSelectCode(curr.code)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Prominent large-font balance input with crisp currency code suffix.
 */
@Composable
fun LargeBalanceInputField(
    value: String,
    onValueChange: (String) -> Unit,
    currencyCode: String,
    placeholder: String = "0",
    helperText: String? = null,
    modifier: Modifier = Modifier
) {
    val currInfo = SupportedCurrencies.of(currencyCode)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = { raw ->
                    val filtered = if (currInfo.decimalDigits > 0) {
                        raw.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }.take(15)
                    } else {
                        raw.filter { it.isDigit() || it == '-' }.take(13)
                    }
                    onValueChange(filtered)
                },
                placeholder = {
                    Text(
                        text = placeholder,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
                    )
                },
                textStyle = TextStyle(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (currInfo.decimalDigits > 0) KeyboardType.Decimal else KeyboardType.Number
                ),
                visualTransformation = remember(currInfo.decimalDigits) {
                    ThousandGroupedVisualTransformation(allowDecimals = currInfo.decimalDigits > 0)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currInfo.code,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (!helperText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun currencyRegionTag(code: String): String = when (code.uppercase()) {
    "VND" -> "VN"
    "EUR" -> "EU"
    "USD" -> "US"
    "GBP" -> "GB"
    "JPY" -> "JP"
    else -> code
}

/**
 * Cursor-safe visual grouping transformation for live monetary inputs (e.g., "1350000" -> "1.350.000").
 */
internal class ThousandGroupedVisualTransformation(
    private val allowDecimals: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val isNegative = raw.startsWith("-")
        val body = if (isNegative) raw.substring(1) else raw

        val sepIdx = if (allowDecimals) {
            body.indexOfFirst { it == ',' || it == '.' }
        } else {
            -1
        }
        val intPart = if (sepIdx >= 0) body.substring(0, sepIdx) else body
        val fracPart = if (sepIdx >= 0) body.substring(sepIdx).replace('.', ',') else ""

        // Only group pure digit integer parts so user-typed dots won't double-group
        val canGroup = intPart.length > 3 && intPart.all { it.isDigit() }
        if (!canGroup && fracPart.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val out = StringBuilder()
        val origToTrans = IntArray(raw.length + 1)
        val transToOrigList = ArrayList<Int>(raw.length + 8)

        var origPos = 0
        if (isNegative) {
            origToTrans[0] = 0
            out.append('-')
            transToOrigList.add(0)
            origPos = 1
        }

        val intStartOrig = origPos
        if (canGroup) {
            for (i in intPart.indices) {
                origToTrans[intStartOrig + i] = out.length
                if (i > 0 && (intPart.length - i) % 3 == 0) {
                    out.append('.')
                    transToOrigList.add(intStartOrig + i)
                }
                out.append(intPart[i])
                transToOrigList.add(intStartOrig + i)
            }
        } else {
            for (i in intPart.indices) {
                origToTrans[intStartOrig + i] = out.length
                out.append(intPart[i])
                transToOrigList.add(intStartOrig + i)
            }
        }

        val fracStartOrig = intStartOrig + intPart.length
        for (i in fracPart.indices) {
            origToTrans[fracStartOrig + i] = out.length
            out.append(fracPart[i])
            transToOrigList.add(fracStartOrig + i)
        }

        origToTrans[raw.length] = out.length
        transToOrigList.add(raw.length)

        val formatted = out.toString()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, raw.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToOrigList[offset.coerceIn(0, formatted.length)]
            }
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}
