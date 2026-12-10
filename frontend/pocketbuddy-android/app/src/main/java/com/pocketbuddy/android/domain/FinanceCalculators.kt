package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

enum class ReconcileStrategy {
    ADJUSTMENT_TRANSACTION,
    INITIAL_BALANCE_ONLY
}

data class ReconcilePreview(
    val currentBalance: Long,
    val targetBalance: Long,
    val delta: Long,
    val adjustmentType: TransactionType?,
    val adjustmentAmount: Long
) {
    val hasDifference: Boolean
        get() = delta != 0L
}

/**
 * Pure-JVM calculator for wallet balance reconciliation (US-18).
 */
object WalletReconciliationCalculator {
    fun compute(currentBalance: Long, targetBalance: Long): ReconcilePreview {
        val delta = targetBalance - currentBalance
        val type = when {
            delta > 0L -> TransactionType.INCOME
            delta < 0L -> TransactionType.EXPENSE
            else -> null
        }
        return ReconcilePreview(
            currentBalance = currentBalance,
            targetBalance = targetBalance,
            delta = delta,
            adjustmentType = type,
            adjustmentAmount = abs(delta)
        )
    }

    /**
     * Computes the new opening/initial balance required so that the wallet's current balance
     * becomes [targetCurrentBalance] directly without re-subtracting past transactions or
     * creating a synthetic adjustment transaction.
     */
    fun adjustedInitialBalance(
        currentInitialBalance: Long,
        currentBalance: Long,
        targetCurrentBalance: Long
    ): Long {
        val delta = targetCurrentBalance - currentBalance
        return currentInitialBalance + delta
    }
}

enum class BudgetPacingState {
    NO_BUDGET,
    ON_TRACK,
    FAST_PACE,
    OVER_BUDGET
}

data class BudgetPacingSummary(
    val totalLimit: Long,
    val totalSpent: Long,
    val remaining: Long,
    val spentRatio: Float,
    val timeElapsedRatio: Float,
    val elapsedDays: Int,
    val totalDays: Int,
    val remainingDays: Int,
    val safeDailyAllowance: Long,
    val isCurrentMonth: Boolean,
    val state: BudgetPacingState
)

/**
 * Pure-JVM calculator for monthly budget pacing vs calendar days elapsed.
 */
object BudgetPacingCalculator {
    fun compute(
        selectedMonth: YearMonth,
        totalLimit: Long,
        totalSpent: Long,
        today: LocalDate = LocalDate.now()
    ): BudgetPacingSummary {
        val totalDays = selectedMonth.lengthOfMonth().coerceAtLeast(1)
        val currentYm = YearMonth.from(today)
        val isCurrentMonth = selectedMonth == currentYm

        val (elapsedDays, remainingDays) = when {
            selectedMonth.isBefore(currentYm) -> totalDays to 0
            selectedMonth.isAfter(currentYm) -> 0 to totalDays
            else -> {
                val elapsed = today.dayOfMonth.coerceIn(1, totalDays)
                val rem = (totalDays - elapsed + 1).coerceAtLeast(1)
                elapsed to rem
            }
        }

        val timeElapsedRatio = (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
        val spentRatio = if (totalLimit > 0L) (totalSpent.toFloat() / totalLimit.toFloat()).coerceAtLeast(0f) else 0f
        val remaining = totalLimit - totalSpent
        val safeDailyAllowance = if (remaining > 0L && remainingDays > 0) remaining / remainingDays else 0L

        val state = when {
            totalLimit <= 0L -> BudgetPacingState.NO_BUDGET
            totalSpent > totalLimit -> BudgetPacingState.OVER_BUDGET
            spentRatio >= 0.85f -> BudgetPacingState.FAST_PACE
            isCurrentMonth && spentRatio > (timeElapsedRatio + 0.12f) -> BudgetPacingState.FAST_PACE
            else -> BudgetPacingState.ON_TRACK
        }

        return BudgetPacingSummary(
            totalLimit = totalLimit,
            totalSpent = totalSpent,
            remaining = remaining,
            spentRatio = spentRatio,
            timeElapsedRatio = timeElapsedRatio,
            elapsedDays = elapsedDays,
            totalDays = totalDays,
            remainingDays = remainingDays,
            safeDailyAllowance = safeDailyAllowance,
            isCurrentMonth = isCurrentMonth,
            state = state
        )
    }
}
