package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RetirementSimulationEdgesTest {
    private fun scenario(
        currentAge: Int,
        retirementAge: Int,
        targetAge: Int,
        savings: Long,
        contribution: Long,
        spending: Long,
        returnBasisPoints: Int,
    ) = RetirementScenario(currentAge, retirementAge, targetAge, savings, contribution, spending, emptyList(), returnBasisPoints, 0, 0)

    @Test
    fun theTargetAgeYearsSpendingIsPaidToo() {
        val exact = RetirementSimulations.simulate(scenario(65, 65, 65, 10_000, 0, 10_000, 0), trials = 1)
        assertEquals(listOf(65, 66), exact.ages)
        assertEquals(listOf(10_000L, 0L), exact.p50)
        assertEquals(1.0, exact.successRate)
        assertNull(exact.typicalDepletionAge)

        val short = RetirementSimulations.simulate(scenario(65, 65, 65, 9_999, 0, 10_000, 0), trials = 1)
        assertEquals(0.0, short.successRate)
        assertEquals(65, short.typicalDepletionAge)
    }

    @Test
    fun anOverdrawnStartIsADebtThatSavingsPayOffWithoutGrowingIt() {
        val simulation = RetirementSimulations.simulate(scenario(40, 42, 42, -50_000, 30_000, 10_000, 1_000), trials = 1)
        assertEquals(listOf(40, 41, 42, 43), simulation.ages)
        assertEquals(listOf(-50_000L, -20_000L, 10_000L, 0L), simulation.p50)
        assertEquals(1.0, simulation.successRate)
        assertNull(simulation.typicalDepletionAge)
    }

    @Test
    fun spendingFromAnOverdrawnStartRunsShortAtOnce() {
        val simulation = RetirementSimulations.simulate(scenario(65, 65, 66, -1_000, 0, 500, 1_000), trials = 1)
        assertEquals(listOf(-1_000L, 0L, 0L), simulation.p50)
        assertEquals(0.0, simulation.successRate)
        assertEquals(65, simulation.typicalDepletionAge)
    }
}
