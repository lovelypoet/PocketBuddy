package com.pocketbuddy.android.features.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.CategoryIconGrid
import com.pocketbuddy.android.components.FrogMood
import com.pocketbuddy.android.components.LargeBalanceInputField
import com.pocketbuddy.android.components.MonthSelectorBar
import com.pocketbuddy.android.components.PocketCard
import com.pocketbuddy.android.components.PocketFrogEmptyStateCard
import com.pocketbuddy.android.components.PocketFrogMascot
import com.pocketbuddy.android.domain.BudgetPacingCalculator
import com.pocketbuddy.android.domain.BudgetPacingState
import com.pocketbuddy.android.domain.CurrencyConverter
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.SupportedCurrencies
import com.pocketbuddy.android.domain.model.BudgetProgress
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionType
import java.time.YearMonth
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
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
    var editingBudgetId by remember { mutableStateOf<Long?>(null) }
    var editingCategoryId by remember { mutableLongStateOf(0L) }
    var editingLimitText by remember { mutableStateOf("") }

    val totalLimit = budgets.sumOf { it.budget.limitAmount }
    val totalSpent = budgets.sumOf { it.spentAmount }
    val pacing = remember(selectedMonth, totalLimit, totalSpent) {
        BudgetPacingCalculator.compute(
            selectedMonth = selectedMonth,
            totalLimit = totalLimit,
            totalSpent = totalSpent
        )
    }
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current

    val openNewBudgetEditor: () -> Unit = {
        val budgetedCatIds = budgets.map { it.category.id }.toSet()
        val suggestedCategory = expenseCategories.firstOrNull { it.id !in budgetedCatIds }
            ?: expenseCategories.firstOrNull()
        editingBudgetId = null
        editingCategoryId = suggestedCategory?.id ?: 0L
        editingLimitText = ""
        showEditor = true
    }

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

        if (budgets.isEmpty()) {
            item(key = "budget_empty") {
                PocketFrogEmptyStateCard(
                    title = if (pacing.isCurrentMonth) {
                        tr("Chưa có ngân sách tháng này", "No budgets this month")
                    } else {
                        tr(
                            "Chưa có ngân sách ${FormatUtils.formatYearMonth(selectedMonth, lang)}",
                            "No budgets for ${FormatUtils.formatYearMonth(selectedMonth, lang)}"
                        )
                    },
                    subtitle = tr(
                        "Đặt hạn mức theo danh mục để theo dõi chi tiêu mỗi ngày.",
                        "Set category limits to stay on track with your daily spending."
                    ),
                    mood = FrogMood.DETECTIVE,
                    action = {
                        Button(
                            onClick = openNewBudgetEditor,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Tạo ngân sách", "Create budget"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
            }
        } else {
            item(key = "budget_overview") {
                val hasAnyOver = budgets.any { it.isOverBudget } || pacing.state == BudgetPacingState.OVER_BUDGET
                val frogBudgetMood = when {
                    hasAnyOver -> FrogMood.BROKE
                    pacing.state == BudgetPacingState.FAST_PACE -> FrogMood.WELCOME
                    else -> FrogMood.HAPPY
                }
                val (statusLabel, barColor, badgeBg) = when (pacing.state) {
                    BudgetPacingState.OVER_BUDGET -> Triple(tr("Vượt ngân sách", "Over budget"), financeColors.expense, financeColors.expenseContainer)
                    BudgetPacingState.FAST_PACE -> Triple(tr("Nhanh hơn tiến độ", "Ahead of pace"), financeColors.warning, financeColors.warningContainer)
                    else -> Triple(tr("Đúng tiến độ", "On track"), financeColors.income, MaterialTheme.colorScheme.surface)
                }

                // Harmonized Sage Hero Card matching AccountsScreen 9.1/10 visual system
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PocketFrogMascot(
                                mood = frogBudgetMood,
                                size = 56.dp,
                                showSparkles = false
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (pacing.remaining >= 0L) {
                                            tr("Còn lại trong ngân sách", "Budget remaining")
                                        } else {
                                            tr("Đã vượt ngân sách", "Over total budget")
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = CurrencyConverter.formatMoney(abs(pacing.remaining), baseCurrency),
                                    fontSize = 28.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pacing.remaining < 0L) financeColors.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = openNewBudgetEditor,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("Thêm", "Add"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Time-elapsed pacing progress bar with vertical "today" marker
                        BudgetPacingBar(
                            spentRatio = pacing.spentRatio,
                            timeElapsedRatio = if (pacing.isCurrentMonth) pacing.timeElapsedRatio else null,
                            barColor = barColor,
                            trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            markerColor = MaterialTheme.colorScheme.primary,
                            barHeight = 10.dp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr(
                                    "Đã chi ${CurrencyConverter.formatMoney(totalSpent, baseCurrency)} / ${CurrencyConverter.formatMoney(totalLimit, baseCurrency)}",
                                    "Spent ${CurrencyConverter.formatMoney(totalSpent, baseCurrency)} / ${CurrencyConverter.formatMoney(totalLimit, baseCurrency)}"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = barColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (pacing.isCurrentMonth) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(11.dp),
                                        shape = RoundedCornerShape(2.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {}
                                    Text(
                                        text = tr(
                                            "Đã dùng ${(pacing.spentRatio * 100f).roundToInt()}% · qua ${(pacing.timeElapsedRatio * 100f).roundToInt()}% tháng",
                                            "${(pacing.spentRatio * 100f).roundToInt()}% used · ${(pacing.timeElapsedRatio * 100f).roundToInt()}% of month"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    )
                                }
                                Text(
                                    text = if (pacing.safeDailyAllowance > 0L) {
                                        tr(
                                            "Có thể chi ~${CurrencyConverter.formatMoney(pacing.safeDailyAllowance, baseCurrency)}/ngày",
                                            "~${CurrencyConverter.formatMoney(pacing.safeDailyAllowance, baseCurrency)}/day available"
                                        )
                                    } else {
                                        tr("Đã hết hạn mức", "Limit reached")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pacing.safeDailyAllowance > 0L) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        financeColors.expense
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "budget_section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Theo danh mục (${budgets.size})", "By category (${budgets.size})"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = tr("Chạm thẻ để sửa", "Tap card to edit"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(items = budgets, key = { "budget_${it.budget.id}" }) { progress ->
                val (barColor, statusChipText, statusChipBg) = when {
                    progress.isOverBudget -> Triple(financeColors.expense, tr("Vượt mức", "Over limit"), financeColors.expenseContainer)
                    progress.isWarning -> Triple(financeColors.warning, tr("Sắp chạm", "Near limit"), financeColors.warningContainer)
                    else -> Triple(financeColors.income, tr("Trong hạn mức", "On budget"), financeColors.incomeContainer)
                }
                val catDailyAllowance = if (pacing.isCurrentMonth && progress.remainingAmount > 0L && pacing.remainingDays > 0) {
                    progress.remainingAmount / pacing.remainingDays
                } else 0L

                PocketCard(
                    onClick = {
                        editingBudgetId = progress.budget.id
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
                            colorHex = progress.category.colorHex,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = localizedCategoryName(progress.category.name),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${CurrencyConverter.formatMoney(progress.spentAmount, baseCurrency)} / ${CurrencyConverter.formatMoney(progress.budget.limitAmount, baseCurrency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${progress.percentInt}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusChipBg
                            ) {
                                Text(
                                    text = statusChipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = barColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    BudgetPacingBar(
                        spentRatio = progress.ratio,
                        timeElapsedRatio = if (pacing.isCurrentMonth) pacing.timeElapsedRatio else null,
                        barColor = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        markerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        barHeight = 8.dp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (progress.isOverBudget) {
                                tr(
                                    "Vượt ${CurrencyConverter.formatMoney(-progress.remainingAmount, baseCurrency)}",
                                    "Over by ${CurrencyConverter.formatMoney(-progress.remainingAmount, baseCurrency)}"
                                )
                            } else {
                                tr(
                                    "Còn lại ${CurrencyConverter.formatMoney(progress.remainingAmount, baseCurrency)}",
                                    "${CurrencyConverter.formatMoney(progress.remainingAmount, baseCurrency)} left"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = barColor
                        )
                        if (catDailyAllowance > 0L) {
                            Text(
                                text = tr(
                                    "~${CurrencyConverter.formatMoney(catDailyAllowance, baseCurrency)}/ngày",
                                    "~${CurrencyConverter.formatMoney(catDailyAllowance, baseCurrency)}/day"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        BudgetEditorSheet(
            selectedMonth = selectedMonth,
            baseCurrency = baseCurrency,
            expenseCategories = expenseCategories,
            existingBudgetId = editingBudgetId,
            initialCategoryId = editingCategoryId,
            initialLimitText = editingLimitText,
            onDismiss = { showEditor = false },
            onSave = { catId, limitMinor ->
                onSaveBudget(catId, limitMinor)
                showEditor = false
            },
            onDelete = editingBudgetId?.let { id ->
                {
                    onDeleteBudget(id)
                    showEditor = false
                }
            }
        )
    }
}

/**
 * Clean progress bar with an optional vertical "today" calendar marker to visualize budget pacing.
 */
@Composable
private fun BudgetPacingBar(
    spentRatio: Float,
    timeElapsedRatio: Float?,
    barColor: Color,
    trackColor: Color,
    markerColor: Color,
    barHeight: Dp,
    modifier: Modifier = Modifier
) {
    val clampedSpent = spentRatio.coerceIn(0f, 1f)
    val spentPct = (spentRatio * 100f).roundToInt()
    val a11yState = if (timeElapsedRatio != null) {
        tr(
            "Đã chi $spentPct% hạn mức, đã qua ${(timeElapsedRatio * 100f).roundToInt()}% thời gian tháng",
            "$spentPct% of budget used, ${(timeElapsedRatio * 100f).roundToInt()}% of month elapsed"
        )
    } else {
        tr("Đã chi $spentPct% hạn mức", "$spentPct% of budget used")
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight + 4.dp)
            .semantics { stateDescription = a11yState }
    ) {
        val barH = barHeight.toPx()
        val topOffset = (size.height - barH) / 2f
        val corner = CornerRadius(barH / 2f, barH / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, topOffset),
            size = Size(size.width, barH),
            cornerRadius = corner
        )
        if (clampedSpent > 0f) {
            val fillW = (size.width * clampedSpent).coerceAtLeast(barH)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(0f, topOffset),
                size = Size(fillW.coerceAtMost(size.width), barH),
                cornerRadius = corner
            )
        }
        if (timeElapsedRatio != null && timeElapsedRatio in 0.03f..0.97f) {
            val markerX = size.width * timeElapsedRatio
            drawLine(
                color = markerColor,
                start = Offset(markerX, 0f),
                end = Offset(markerX, size.height),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorSheet(
    selectedMonth: YearMonth,
    baseCurrency: String,
    expenseCategories: List<CategoryEntity>,
    existingBudgetId: Long?,
    initialCategoryId: Long,
    initialLimitText: String,
    onDismiss: () -> Unit,
    onSave: (categoryId: Long, limitAmountMinor: Long) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val currInfo = SupportedCurrencies.of(baseCurrency)
    val lang = LocalAppLanguage.current

    var selectedCategoryId by remember { mutableLongStateOf(initialCategoryId) }
    var limitText by remember { mutableStateOf(initialLimitText) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val parsedLimit = CurrencyConverter.parseMajorInputToMinor(limitText, baseCurrency) ?: 0L
    val daysInMonth = selectedMonth.lengthOfMonth().coerceAtLeast(1)
    val dailyEquivalent = if (parsedLimit > 0L) parsedLimit / daysInMonth else 0L
    val canSave = selectedCategoryId > 0L && parsedLimit > 0L

    val quickPresets = remember(baseCurrency, lang) {
        when (baseCurrency.uppercase()) {
            "VND" -> listOf(
                500_000L to "500k",
                1_000_000L to lang.tr("1tr", "1M"),
                2_000_000L to lang.tr("2tr", "2M"),
                5_000_000L to lang.tr("5tr", "5M")
            )
            "JPY" -> listOf(10_000L to "¥10k", 20_000L to "¥20k", 50_000L to "¥50k", 100_000L to "¥100k")
            else -> listOf(
                5_000L to "${currInfo.symbol}50",
                10_000L to "${currInfo.symbol}100",
                25_000L to "${currInfo.symbol}250",
                50_000L to "${currInfo.symbol}500"
            )
        }
    }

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
                        text = if (existingBudgetId == null) tr("Tạo ngân sách danh mục", "Create category budget") else tr("Sửa ngân sách", "Edit budget"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = FormatUtils.formatYearMonth(selectedMonth, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (existingBudgetId != null && onDelete != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = tr("Xóa ngân sách", "Delete budget"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("Đóng", "Close"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                // 1. Limit amount with LargeBalanceInputField + Quick Presets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Hạn mức cho danh mục", "Monthly limit"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LargeBalanceInputField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        currencyCode = baseCurrency,
                        placeholder = if (currInfo.decimalDigits > 0) "300" else "3.000.000",
                        helperText = if (dailyEquivalent > 0L) {
                            tr(
                                "Tương đương ~${CurrencyConverter.formatMoney(dailyEquivalent, baseCurrency)}/ngày trong $daysInMonth ngày",
                                "About ~${CurrencyConverter.formatMoney(dailyEquivalent, baseCurrency)}/day across $daysInMonth days"
                            )
                        } else {
                            tr(
                                "Nhập tổng số tiền tối đa bạn muốn chi trong tháng.",
                                "Enter the maximum amount you want to spend this month."
                            )
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPresets.forEach { (minorVal, label) ->
                            val isPresetSelected = parsedLimit == minorVal
                            val shape = RoundedCornerShape(10.dp)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(shape)
                                    .clickable {
                                        limitText = CurrencyConverter.formatMinorToEditableMajor(minorVal, baseCurrency)
                                    },
                                shape = shape,
                                color = if (isPresetSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = if (isPresetSelected) 1.5.dp else 1.dp,
                                    color = if (isPresetSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. 3-Column Visual Category Grid (reusing exact TransactionFormComponents grid!)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Chọn danh mục", "Select category"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    CategoryIconGrid(
                        categories = expenseCategories,
                        selectedCategoryId = selectedCategoryId,
                        onSelectCategory = { selectedCategoryId = it }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            if (scrollState.canScrollForward) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Sticky Single Primary Footer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                val selectedCatName = expenseCategories.firstOrNull { it.id == selectedCategoryId }?.let {
                    localizedCategoryName(it.name)
                }
                Button(
                    onClick = {
                        if (canSave) onSave(selectedCategoryId, parsedLimit)
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(16.dp),
                    border = if (!canSave) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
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
                        text = when {
                            existingBudgetId != null -> tr("Cập nhật ngân sách", "Update budget")
                            !selectedCatName.isNullOrBlank() -> tr("Lưu ngân sách $selectedCatName", "Save $selectedCatName budget")
                            else -> tr("Lưu hạn mức", "Save budget")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("Xóa ngân sách này?", "Delete this budget?")) },
            text = {
                Text(
                    tr(
                        "Hạn mức tháng của danh mục này sẽ được gỡ bỏ. Các giao dịch đã ghi vẫn được giữ nguyên.",
                        "This category's monthly limit will be removed. Your recorded transactions will not be affected."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text(tr("Xóa", "Delete"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("Hủy", "Cancel"))
                }
            }
        )
    }
}
