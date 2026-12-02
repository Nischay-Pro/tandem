package app.tandemforactual.ui.feature.activity

import kotlin.test.Test
import kotlin.test.assertEquals

class RunningBalanceTest {
    @Test
    fun eachRowShowsTheBalanceRightAfterIt() {
        val rows = listOf("2026-12-01" to -200L, "2026-11-30" to 500L, "2026-11-29" to -300L)
        assertEquals(listOf(1_000L, 1_200L, 700L), runningBalances(rows, 1_000, "2026-12-02"))
        assertEquals(emptyList(), runningBalances(emptyList(), 1_000, "2026-12-02"))
    }

    @Test
    fun futureDatedRowsSitOnTopOfTodaysBalance() {
        val rows = listOf("2026-12-09" to -50_000L, "2026-12-02" to -1_000L, "2026-11-30" to 2_000L)
        assertEquals(listOf(50_000L, 100_000L, 101_000L), runningBalances(rows, 100_000, "2026-12-02"))
    }
}
