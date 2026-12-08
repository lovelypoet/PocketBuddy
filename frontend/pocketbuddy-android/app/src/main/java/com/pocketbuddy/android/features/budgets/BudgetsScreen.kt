package com.pocketbuddy.android.features.budgets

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.MonthSelectorBar
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.PocketFrogMascot
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetsScreen(
    selectedMonth: YearMonth,
    baseCurrency: String = "VND",
    budgets: List<BudgetProgress>,
    categories: List<CategoryEntity>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveBudget: (categoryId: Long, limitAmount: Long) -> Unit,
    onDeleteBudget: (budgetId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val expenseCategories = remember(categories) {
        categories.filter { it.type == TransactionType.EXPENSE }
    }
    var showEditor by remember { mutableStateOf(false) }
    var editingCategoryId by remember { mutableLongStateOf(0L) }
    var editingLimitText by remember { mutableStateOf("") }

    val totalLimit = budgets.sumOf { it.budget.limitAmount }
    val totalSpent = budgets.sumOf { it.spentAmount }
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "budget_month_bar") {
            MonthSelectorBar(
                yearMonth = selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth
            )
        }

        item(key = "budget_overview") {
            val hasOverBudget = budgets.any { it.isOverBudget } || (totalLimit > 0L && totalSpent > totalLimit)
            val frogBudgetMood = when {
                totalLimit <= 0L -> FrogMood.WELCOME
                hasOverBudget -> FrogMood.BROKE
                totalSpent < (totalLimit * 0.8f) -> FrogMood.HAPPY
                else -> FrogMood.WELCOME
            }
            PocketCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (totalLimit > 0L) {
                            PocketFrogMascot(
                                mood = frogBudgetMood,
                                size = 58.dp,
                                showSparkles = false
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column {
                            Text(
                                text = "Tổng ngân sách đã đặt",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = CurrencyConverter.formatMoney(totalLimit, baseCurrency),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            editingCategoryId = expenseCategories.firstOrNull()?.id ?: 0L
                            editingLimitText = ""
                            showEditor = true
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đặt hạn mức")
                    }
                }

                if (totalLimit > 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val overallRatio = (totalSpent.toFloat() / totalLimit.toFloat()).coerceIn(0f, 1f)
                    val barColor = when {
                        totalSpent > totalLimit -> financeColors.expense
                        totalSpent >= (totalLimit * 0.8f) -> financeColors.warning
                        else -> financeColors.income
                    }
                    LinearProgressIndicator(
                        progress = { overallRatio },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Đã chi: ${CurrencyConverter.formatMoney(totalSpent, baseCurrency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (totalSpent <= totalLimit) {
                                "Còn lại: ${CurrencyConverter.formatMoney(totalLimit - totalSpent, baseCurrency)}"
                            } else {
                                "Vượt ${CurrencyConverter.formatMoney(totalSpent - totalLimit, baseCurrency)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = barColor
                        )
                    }
                }
            }
        }

        if (budgets.isEmpty()) {
            item(key = "budget_empty") {
                PocketFrogEmptyStateCard(
                    title = "Chưa có ngân sách cho ${FormatUtils.formatYearMonth(selectedMonth)}",
                    subtitle = "Đặt hạn mức cho Ăn uống, Cà phê hay Mua sắm để PocketBuddy nhắc bạn trước khi cháy ví!",
                    mood = FrogMood.DETECTIVE
                )
            }
        } else {
            items(items = budgets, key = { "budget_${it.budget.id}" }) { progress ->
                val barColor = when {
                    progress.isOverBudget -> financeColors.expense
                    progress.isWarning -> financeColors.warning
                    else -> financeColors.income
                }
                PocketCard(
                    onClick = {
                        editingCategoryId = progress.category.id
                        editingLimitText = CurrencyConverter.formatMinorToEditableMajor(progress.budget.limitAmount, baseCurrency)
                        showEditor = true
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge(
                            iconKey = progress.category.iconKey,
                            colorHex = progress.category.colorHex
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = progress.category.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (progress.isWarning || progress.isOverBudget) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = "Cảnh báo ngân sách",
                                        tint = barColor,
                                        modifier = Modifier.height(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${CurrencyConverter.formatMoney(progress.spentAmount, baseCurrency)} / ${CurrencyConverter.formatMoney(progress.budget.limitAmount, baseCurrency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${progress.percentInt}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                        IconButton(onClick = { onDeleteBudget(progress.budget.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Xóa ngân sách",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress.clampedProgress },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (progress.isOverBudget) {
                            "Đã vượt ngân sách ${CurrencyConverter.formatMoney(-progress.remainingAmount, baseCurrency)}"
                        } else if (progress.isWarning) {
                            "Sắp chạm hạn mức · còn ${CurrencyConverter.formatMoney(progress.remainingAmount, baseCurrency)}"
                        } else {
                            "Còn lại ${CurrencyConverter.formatMoney(progress.remainingAmount, baseCurrency)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = barColor
                    )
                }
            }
        }
    }

    if (showEditor) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val currInfo = SupportedCurrencies.of(baseCurrency)
        val parsedLimit = CurrencyConverter.parseMajorInputToMinor(editingLimitText, baseCurrency) ?: 0L
        ModalBottomSheet(
            onDismissRequest = { showEditor = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Đặt ngân sách · ${FormatUtils.formatYearMonth(selectedMonth)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(text = "Chọn danh mục chi tiêu", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    expenseCategories.forEach { cat ->
                        FilterChip(
                            selected = editingCategoryId == cat.id,
                            onClick = { editingCategoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }

                OutlinedTextField(
                    value = editingLimitText,
                    onValueChange = { raw ->
                        editingLimitText = if (currInfo.decimalDigits > 0) {
                            raw.filter { it.isDigit() || it == '.' || it == ',' }.take(14)
                        } else {
                            raw.filter { it.isDigit() }.take(12)
                        }
                    },
                    label = { Text("Hạn mức tháng (${currInfo.code})") },
                    placeholder = { Text(if (currInfo.decimalDigits > 0) "VD: 300" else "VD: 3000000") },
                    supportingText = {
                        if (parsedLimit > 0L) Text(CurrencyConverter.formatMoney(parsedLimit, baseCurrency))
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (currInfo.decimalDigits > 0) KeyboardType.Decimal else KeyboardType.Number
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showEditor = false },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Hủy")
                    }
                    Button(
                        onClick = {
                            if (editingCategoryId > 0L && parsedLimit > 0L) {
                                onSaveBudget(editingCategoryId, parsedLimit)
                                showEditor = false
                            }
                        },
                        enabled = editingCategoryId > 0L && parsedLimit > 0L,
                        modifier = Modifier.weight(1.5f).height(48.dp)
                    ) {
                        Text("Lưu hạn mức")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
