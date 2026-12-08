package com.pocketbuddy.android.features.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.TransactionRow
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.AccountEntity
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType

@Composable
fun TransactionsScreen(
    transactions: List<TransactionDetail>,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    baseCurrency: String = "VND",
    exchangeRatesToVnd: Map<String, Double> = SupportedCurrencies.defaultRatesToVnd,
    selectedCategoryFilterId: Long?,
    onClearCategoryFilter: () -> Unit,
    onSelectTransaction: (TransactionDetail) -> Unit,
    onAddTransaction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAccountFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeCategory = remember(categories, selectedCategoryFilterId) {
        categories.firstOrNull { it.id == selectedCategoryFilterId }
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        selectedTypeFilter != null ||
        selectedAccountFilterId != null ||
        activeCategory != null

    val clearAllFilters: () -> Unit = {
        searchQuery = ""
        selectedTypeFilter = null
        selectedAccountFilterId = null
        if (activeCategory != null) onClearCategoryFilter()
    }

    val filtered = remember(transactions, searchQuery, selectedTypeFilter, selectedAccountFilterId, selectedCategoryFilterId) {
        val normQuery = FormatUtils.normalizeVietnamese(searchQuery)
        transactions.filter { detail ->
            val tx = detail.transaction
            val matchesType = selectedTypeFilter == null || tx.type.name == selectedTypeFilter
            val matchesAccount = selectedAccountFilterId == null ||
                tx.accountId == selectedAccountFilterId ||
                tx.toAccountId == selectedAccountFilterId
            val matchesCategory = selectedCategoryFilterId == null || tx.categoryId == selectedCategoryFilterId
            val matchesQuery = normQuery.isBlank() || listOfNotNull(
                tx.note,
                tx.merchantName,
                detail.category?.name,
                detail.account?.name
            ).any { FormatUtils.normalizeVietnamese(it).contains(normQuery) }
            matchesType && matchesAccount && matchesCategory && matchesQuery
        }
    }

    val groupedByDay = remember(filtered) {
        filtered.groupBy { FormatUtils.toLocalDate(it.transaction.transactionTimeMillis) }
            .entries
            .sortedByDescending { it.key }
    }

    val financeColors = LocalFinanceColors.current

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Crisp white search field matching calm Forest-Sage design system
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Tìm ghi chú, cửa hàng, danh mục...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Xóa tìm kiếm",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Streamlined pill filter row (Type + optional Wallet filters)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeCategory != null) {
                    item(key = "active_cat_filter") {
                        TransactionFilterPill(
                            label = activeCategory.name,
                            selected = true,
                            showClearIcon = true,
                            onClick = onClearCategoryFilter
                        )
                    }
                }
                item(key = "type_all") {
                    TransactionFilterPill(
                        label = "Tất cả",
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null }
                    )
                }
                item(key = "type_expense") {
                    TransactionFilterPill(
                        label = "Chi tiêu",
                        selected = selectedTypeFilter == TransactionType.EXPENSE.name,
                        onClick = { selectedTypeFilter = TransactionType.EXPENSE.name }
                    )
                }
                item(key = "type_income") {
                    TransactionFilterPill(
                        label = "Thu nhập",
                        selected = selectedTypeFilter == TransactionType.INCOME.name,
                        onClick = { selectedTypeFilter = TransactionType.INCOME.name }
                    )
                }
                item(key = "type_transfer") {
                    TransactionFilterPill(
                        label = "Chuyển ví",
                        selected = selectedTypeFilter == TransactionType.TRANSFER.name,
                        onClick = { selectedTypeFilter = TransactionType.TRANSFER.name }
                    )
                }
                if (accounts.size > 1) {
                    item(key = "wallet_divider") {
                        Surface(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        ) {}
                    }
                    items(items = accounts, key = { "acc_filter_${it.id}" }) { acc ->
                        TransactionFilterPill(
                            label = acc.name,
                            selected = selectedAccountFilterId == acc.id,
                            onClick = {
                                selectedAccountFilterId = if (selectedAccountFilterId == acc.id) null else acc.id
                            }
                        )
                    }
                }
            }

            if (transactions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasActiveFilters) {
                            "${filtered.size} kết quả"
                        } else {
                            "${transactions.size} giao dịch"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasActiveFilters) {
                        Text(
                            text = "Xóa bộ lọc",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = clearAllFilters)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (transactions.isEmpty()) {
                    PocketFrogEmptyStateCard(
                        title = "Chưa có giao dịch nào",
                        subtitle = "Thêm khoản chi, thu nhập hoặc chuyển ví đầu tiên.",
                        mood = FrogMood.DETECTIVE,
                        action = onAddTransaction?.let { addAction ->
                            {
                                Button(
                                    onClick = addAction,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Thêm giao dịch", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    )
                } else {
                    PocketFrogEmptyStateCard(
                        title = "Không tìm thấy giao dịch",
                        subtitle = "Thử đổi từ khóa tìm kiếm hoặc bỏ bớt bộ lọc đang chọn nhé.",
                        mood = FrogMood.DETECTIVE,
                        action = {
                            OutlinedButton(
                                onClick = clearAllFilters,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Xóa tất cả bộ lọc", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = groupedByDay,
                    key = { "day_${it.key}" }
                ) { (date, dayItems) ->
                    val dayExpense = dayItems
                        .filter { it.transaction.type == TransactionType.EXPENSE }
                        .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, baseCurrency, exchangeRatesToVnd) }
                    val dayIncome = dayItems
                        .filter { it.transaction.type == TransactionType.INCOME }
                        .sumOf { CurrencyConverter.convert(it.transaction.amount, it.transaction.currencyCode, baseCurrency, exchangeRatesToVnd) }

                    PocketCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = FormatUtils.formatDayGroupHeader(date),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (dayIncome > 0L) {
                                    Text(
                                        text = "Thu +${CurrencyConverter.formatMoney(dayIncome, baseCurrency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = financeColors.income
                                    )
                                }
                                if (dayExpense > 0L) {
                                    Text(
                                        text = "Chi -${CurrencyConverter.formatMoney(dayExpense, baseCurrency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = financeColors.expense
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        dayItems.forEachIndexed { idx, detail ->
                            TransactionRow(
                                detail = detail,
                                onClick = { onSelectTransaction(detail) }
                            )
                            if (idx < dayItems.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    showClearIcon: Boolean = false
) {
    val shape = RoundedCornerShape(12.dp)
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
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                if (showClearIcon) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Bỏ lọc",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
