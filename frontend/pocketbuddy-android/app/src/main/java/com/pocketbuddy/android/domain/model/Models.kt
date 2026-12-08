package com.pocketbuddy.android.domain.model

import java.time.LocalDate
import kotlin.math.roundToInt

data class AccountWithBalance(
    val account: AccountEntity,
    val currentBalance: Long
)

data class TransactionDetail(
    val transaction: TransactionEntity,
    val account: AccountEntity?,
    val toAccount: AccountEntity?,
    val category: CategoryEntity?,
    val items: List<TransactionItemEntity> = emptyList()
)

data class CategorySpending(
    val category: CategoryEntity,
    val totalAmount: Long,
    val percentage: Float,
    val transactionCount: Int
)

data class BudgetProgress(
    val budget: BudgetEntity,
    val category: CategoryEntity,
    val spentAmount: Long
) {
    val ratio: Float
        get() = if (budget.limitAmount <= 0L) 0f else spentAmount.toFloat() / budget.limitAmount.toFloat()

    val clampedProgress: Float
        get() = ratio.coerceIn(0f, 1f)

    val percentInt: Int
        get() = (ratio * 100f).roundToInt()

    val remainingAmount: Long
        get() = budget.limitAmount - spentAmount

    val isWarning: Boolean
        get() = ratio >= 0.8f && ratio <= 1.0f

    val isOverBudget: Boolean
        get() = ratio > 1.0f
}

data class MonthlySummary(
    val yearMonth: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val categoryBreakdown: List<CategorySpending>
) {
    val netFlow: Long get() = totalIncome - totalExpense
}

data class DailyCashflow(
    val date: LocalDate,
    val totalIncome: Long = 0L,
    val totalExpense: Long = 0L,
    val transactionCount: Int = 0
) {
    val netFlow: Long get() = totalIncome - totalExpense
    val hasActivity: Boolean get() = transactionCount > 0
}

data class PeriodSummary(
    val mode: OverallPeriodMode,
    val periodLabel: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalIncome: Long,
    val totalExpense: Long,
    val categoryBreakdown: List<CategorySpending>,
    val dailyCashflows: Map<LocalDate, DailyCashflow>
) {
    val netFlow: Long get() = totalIncome - totalExpense
}

data class DailyTargetStatus(
    val todayExpense: Long,
    val todayIncome: Long,
    val monthlyBudgetTotal: Long,
    val monthlySpentBeforeToday: Long,
    val dailyTargetAmount: Long,
    val remainingDaysInMonth: Int
) {
    val hasBudget: Boolean get() = monthlyBudgetTotal > 0L

    val remainingToday: Long get() = dailyTargetAmount - todayExpense

    val ratio: Float
        get() = if (dailyTargetAmount <= 0L) {
            if (todayExpense > 0L) 1.1f else 0f
        } else {
            todayExpense.toFloat() / dailyTargetAmount.toFloat()
        }

    val clampedProgress: Float get() = ratio.coerceIn(0f, 1f)

    val isWarning: Boolean get() = hasBudget && ratio >= 0.8f && ratio <= 1.0f

    val isOverTarget: Boolean get() = hasBudget && (dailyTargetAmount <= 0L || todayExpense > dailyTargetAmount)
}
