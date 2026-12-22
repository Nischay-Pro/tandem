package app.tandemforactual.ui.feature.activity

import kotlin.test.Test
import kotlin.test.assertEquals

class RunningBalanceTest {
    @Test
    fun eachRowShowsTheBalanceRightAfterIt() {
        assertEquals(listOf(1_000L, 1_200L, 700L), runningBalances(listOf(-200L, 500L, -300L), 1_000))
        assertEquals(emptyList(), runningBalances(emptyList(), 1_000))
    }

    @Test
    fun aFutureDatedRowIsAlreadyInTheBalanceAsInActual() {
        assertEquals(listOf(50_000L, 100_000L, 101_000L), runningBalances(listOf(-50_000L, -1_000L, 2_000L), 50_000))
    }
}
