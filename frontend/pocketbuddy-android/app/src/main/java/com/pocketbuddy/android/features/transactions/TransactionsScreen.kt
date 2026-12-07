package com.pocketbuddy.android.features.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.PocketCard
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
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAccountFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeCategory = remember(categories, selectedCategoryFilterId) {
        categories.firstOrNull { it.id == selectedCategoryFilterId }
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Tìm theo ghi chú, cửa hàng, danh mục...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Xóa tìm kiếm")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeCategory != null) {
                    item(key = "active_cat_filter") {
                        FilterChip(
                            selected = true,
                            onClick = onClearCategoryFilter,
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Bỏ lọc danh mục") },
                            label = { Text("Danh mục: ${activeCategory.name}") }
                        )
                    }
                }
                item(key = "type_all") {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text("Tất cả") }
                    )
                }
                item(key = "type_expense") {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.EXPENSE.name,
                        onClick = { selectedTypeFilter = TransactionType.EXPENSE.name },
                        label = { Text("Chi tiêu") }
                    )
                }
                item(key = "type_income") {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.INCOME.name,
                        onClick = { selectedTypeFilter = TransactionType.INCOME.name },
                        label = { Text("Thu nhập") }
                    )
                }
                item(key = "type_transfer") {
                    FilterChip(
                        selected = selectedTypeFilter == TransactionType.TRANSFER.name,
                        onClick = { selectedTypeFilter = TransactionType.TRANSFER.name },
                        label = { Text("Chuyển ví") }
                    )
                }
                items(items = accounts, key = { "acc_filter_${it.id}" }) { acc ->
                    FilterChip(
                        selected = selectedAccountFilterId == acc.id,
                        onClick = {
                            selectedAccountFilterId = if (selectedAccountFilterId == acc.id) null else acc.id
                        },
                        label = { Text(acc.name) }
                    )
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                PocketCard {
                    Text(
                        text = if (transactions.isEmpty()) {
                            "Chưa có lịch sử giao dịch. Bấm nút + ở góc phải dưới để ghi lại khoản đầu tiên."
                        } else {
                            "Không tìm thấy giao dịch phù hợp bộ lọc."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        text = "+${CurrencyConverter.formatCompactMoney(dayIncome, baseCurrency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = financeColors.income
                                    )
                                }
                                if (dayExpense > 0L) {
                                    Text(
                                        text = "-${CurrencyConverter.formatCompactMoney(dayExpense, baseCurrency)}",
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
