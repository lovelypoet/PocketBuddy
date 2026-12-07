package com.pocketbuddy.android.domain.model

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
        get() = (ratio * 100f).toInt()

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
