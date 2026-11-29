package app.tandemforactual.ui.feature.planning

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
}
