package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceCalculatorsTest {

    @Test
    fun `reconcile computes surplus as INCOME adjustment`() {
        val preview = WalletReconciliationCalculator.compute(
            currentBalance = 1_000_000L,
            targetBalance = 1_250_000L
        )
        assertTrue(preview.hasDifference)
        assertEquals(250_000L, preview.delta)
        assertEquals(TransactionType.INCOME, preview.adjustmentType)
        assertEquals(250_000L, preview.adjustmentAmount)
    }

    @Test
    fun `reconcile computes shortfall as EXPENSE adjustment`() {
        val preview = WalletReconciliationCalculator.compute(
            currentBalance = 500_000L,
            targetBalance = 380_000L
        )
        assertTrue(preview.hasDifference)
        assertEquals(-120_000L, preview.delta)
        assertEquals(TransactionType.EXPENSE, preview.adjustmentType)
        assertEquals(120_000L, preview.adjustmentAmount)
    }

    @Test
    fun `reconcile handles matching balance and negative credit card balances`() {
        val matched = WalletReconciliationCalculator.compute(200_000L, 200_000L)
        assertFalse(matched.hasDifference)
        assertNull(matched.adjustmentType)
        assertEquals(0L, matched.adjustmentAmount)

        // Credit card debt went from -1,000,000 to -1,350,000 -> extra 350,000 expense
        val creditDelta = WalletReconciliationCalculator.compute(-1_000_000L, -1_350_000L)
        assertEquals(-350_000L, creditDelta.delta)
        assertEquals(TransactionType.EXPENSE, creditDelta.adjustmentType)
        assertEquals(350_000L, creditDelta.adjustmentAmount)
    }

    @Test
    fun `adjustedInitialBalance updates current balance directly without re-subtracting past expenses`() {
        // Wallet started at 0 EUR, has -500.00 EUR in past expenses -> currentBalance = -500.00 EUR (-50_000)
        val pastNetTransactions = -50_000L
        val oldInitial = 0L
        val oldCurrent = oldInitial + pastNetTransactions

        // User recounts wallet and sets current actual balance to 200.00 EUR (20_000)
        val newInitial = WalletReconciliationCalculator.adjustedInitialBalance(
            currentInitialBalance = oldInitial,
            currentBalance = oldCurrent,
            targetCurrentBalance = 20_000L
        )
        assertEquals(70_000L, newInitial)
        // New current balance is EXACTLY 200.00 EUR (NOT -300.00 EUR)
        assertEquals(20_000L, newInitial + pastNetTransactions)
        // Subsequent new expense of -15.00 EUR subtracts cleanly from 200.00 -> 185.00 EUR
        assertEquals(18_500L, newInitial + pastNetTransactions - 1_500L)
    }

    @Test
    fun `budget pacing identifies ON_TRACK and safe daily allowance mid-month`() {
        val today = LocalDate.of(2026, 12, 11) // 11/31 days elapsed (~35.5%), 21 days remaining incl today
        val summary = BudgetPacingCalculator.compute(
            selectedMonth = YearMonth.of(2026, 12),
            totalLimit = 3_100_000L,
            totalSpent = 1_000_000L, // ~32.3% spent
            today = today
        )
        assertEquals(BudgetPacingState.ON_TRACK, summary.state)
        assertEquals(11, summary.elapsedDays)
        assertEquals(21, summary.remainingDays)
        assertEquals(2_100_000L, summary.remaining)
        assertEquals(100_000L, summary.safeDailyAllowance)
    }

    @Test
    fun `budget pacing warns FAST_PACE when spending significantly outpaces month progress`() {
        val today = LocalDate.of(2026, 12, 6) // 6/31 (~19.4% time elapsed)
        val summary = BudgetPacingCalculator.compute(
            selectedMonth = YearMonth.of(2026, 12),
            totalLimit = 3_000_000L,
            totalSpent = 1_500_000L, // 50% spent already!
            today = today
        )
        assertEquals(BudgetPacingState.FAST_PACE, summary.state)
        assertTrue(summary.spentRatio > summary.timeElapsedRatio)
    }

    @Test
    fun `budget pacing marks OVER_BUDGET and handles past months cleanly`() {
        val today = LocalDate.of(2026, 12, 8)
        val over = BudgetPacingCalculator.compute(
            selectedMonth = YearMonth.of(2026, 12),
            totalLimit = 2_000_000L,
            totalSpent = 2_450_000L,
            today = today
        )
        assertEquals(BudgetPacingState.OVER_BUDGET, over.state)
        assertEquals(-450_000L, over.remaining)
        assertEquals(0L, over.safeDailyAllowance)

        val past = BudgetPacingCalculator.compute(
            selectedMonth = YearMonth.of(2026, 11),
            totalLimit = 2_000_000L,
            totalSpent = 1_500_000L,
            today = today
        )
        assertFalse(past.isCurrentMonth)
        assertEquals(30, past.elapsedDays)
        assertEquals(0, past.remainingDays)
        assertEquals(1f, past.timeElapsedRatio)
        assertEquals(BudgetPacingState.ON_TRACK, past.state)
    }
}
