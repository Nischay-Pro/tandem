package app.tandemforactual.data.planning

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RetirementSimulationMathsTest {
    private fun scenario(
        currentAge: Int,
        retirementAge: Int,
        targetAge: Int,
        savings: Long,
        contribution: Long,
        spending: Long,
        returnBasisPoints: Int,
        volatility: Int,
        inflation: Int,
    ) = RetirementScenario(
        currentAge,
        retirementAge,
        targetAge,
        savings,
        contribution,
        spending,
        emptyList(),
        returnBasisPoints,
        volatility,
        inflation,
    )

    @Test
    fun contributionsArriveAfterTheYearsGrowthAndSpendingLeavesBeforeIt() {
        val saving = RetirementSimulations.simulate(scenario(40, 42, 41, 1_000_000, 100_000, 0, 1_000, 0, 0), trials = 1)
        assertEquals(listOf(1_000_000L, 1_200_000L, 1_420_000L), saving.p50)

        val spending = RetirementSimulations.simulate(scenario(65, 65, 66, 1_000_000, 0, 100_000, 1_000, 0, 0), trials = 1)
        assertEquals(listOf(1_000_000L, 990_000L, 979_000L), spending.p50)

        val real = RetirementSimulations.simulate(scenario(40, 65, 40, 1_000_000, 0, 0, 500, 0, 500), trials = 1)
        assertEquals(1_000_000L, real.p50.last())
    }

    @Test
    fun retiringAt65From40Saves25TimesAndPlanningTo95PaysEveryYearThroughIt() {
        val working = RetirementSimulations.simulate(scenario(40, 65, 95, 0, 100, 1, 0, 0, 0), trials = 1)
        assertEquals((40..96).toList(), working.ages)
        assertEquals(2_500L, working.p50[working.ages.indexOf(65)])

        val lasts = RetirementSimulations.simulate(scenario(65, 65, 95, 310_000, 0, 10_000, 0, 0, 0), trials = 1)
        assertEquals(1.0, lasts.successRate)
        assertEquals(0L, lasts.p50.last())
        assertNull(lasts.typicalDepletionAge)

        val short = RetirementSimulations.simulate(scenario(65, 65, 95, 309_999, 0, 10_000, 0, 0, 0), trials = 1)
        assertEquals(0.0, short.successRate)
        assertEquals(95, short.typicalDepletionAge)
    }

    @Test
    fun yearlyReturnsMatchTheStatedMeanAndSwingsAndNeverLoseEverything() {
        val returns = YearlyReturns(scenario(40, 65, 95, 0, 0, 0, 600, 1_200, 0))
        val draws = (1L..20L).flatMap { seed -> Random(seed).let { random -> List(5_000) { returns.next(random) } } }
        val mean = draws.average()
        val deviation = sqrt(draws.sumOf { (it - mean) * (it - mean) } / (draws.size - 1))
        assertTrue(abs(mean - 1.06) < 0.002, "mean $mean")
        assertTrue(abs(deviation - 0.12) < 0.002, "deviation $deviation")

        val wild = YearlyReturns(scenario(40, 65, 95, 0, 0, 0, 0, 10_000, 0))
        val random = Random(1)
        assertTrue(List(10_000) { wild.next(random) }.all { it > 0 })
    }

    @Test
    fun theMedianPathCompoundsAtTheLognormalMedianAfterInflation() {
        val simulation = RetirementSimulations.simulate(scenario(64, 70, 64, 1_000_000, 0, 0, 600, 1_200, 250), trials = 20_001)
        val median = 1.06 / sqrt(1 + 0.12 * 0.12 / (1.06 * 1.06)) / 1.025
        assertTrue(abs(simulation.p50.last() / 1_000_000.0 - median) < 0.004, "median ${simulation.p50.last()}")
    }
}
