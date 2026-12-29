package app.tandemforactual.ui.feature.planning

import app.tandemforactual.ui.core.planning.debtPayoffExtraSteps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DebtPayoffChartSelectionTest {
    @Test
    fun chartIndicesMatchTodayAndEachMonthlyBalance() {
        val monthlyBalances = listOf(8_000L, 4_000L, 0L)

        assertEquals(10_000L, debtBalanceAtChartIndex(0, 10_000L, monthlyBalances))
        assertEquals(8_000L, debtBalanceAtChartIndex(1, 10_000L, monthlyBalances))
        assertEquals(4_000L, debtBalanceAtChartIndex(2, 10_000L, monthlyBalances))
        assertEquals(0L, debtBalanceAtChartIndex(3, 10_000L, monthlyBalances))
        assertNull(debtBalanceAtChartIndex(4, 10_000L, monthlyBalances))
        assertNull(debtBalanceAtChartIndex(null, 10_000L, monthlyBalances))
    }

    @Test
    fun extraPaymentStepsScaleWithTheMinimumsInAnyCurrency() {
        assertEquals(listOf(0L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L), debtPayoffExtraSteps(50_000L))
        assertEquals(listOf(0L, 200_000L, 400_000L, 1_000_000L, 2_000_000L, 4_000_000L), debtPayoffExtraSteps(3_000_000L))
        assertEquals(listOf(0L, 100L, 200L, 500L, 1_000L, 2_000L), debtPayoffExtraSteps(0L))
        assertEquals(listOf(0L, 100L, 200L, 500L, 1_000L, 2_000L), debtPayoffExtraSteps(1_999L))
        assertEquals(listOf(0L, 1_000L, 2_000L, 5_000L, 10_000L, 20_000L), debtPayoffExtraSteps(19_999L))
    }
}
