package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class RetirementSimulationTest {
    private fun scenario(
        currentAge: Int = 65,
        retirementAge: Int = 65,
        targetAge: Int = 74,
        savings: Long = 100_000,
        contribution: Long = 0,
        spending: Long = 10_000,
        incomes: List<RetirementIncome> = emptyList(),
        returnBasisPoints: Int = 250,
        volatility: Int = 0,
    ) = RetirementScenario(
        currentAge,
        retirementAge,
        targetAge,
        savings,
        contribution,
        spending,
        incomes,
        returnBasisPoints,
        volatility,
        250,
    )

    @Test
    fun withoutVolatilityMoneyLastsExactlyAsLongAsTheArithmeticSays() {
        val lasts = RetirementSimulations.simulate(scenario(), trials = 10)
        assertEquals((65..75).toList(), lasts.ages)
        assertEquals(1.0, lasts.successRate)
        assertNull(lasts.typicalDepletionAge)
        assertEquals(listOf(100_000L, 90_000L), lasts.p50.take(2))
        assertEquals(0, lasts.p50.last())
        assertEquals(lasts.p10, lasts.p90)

        val short = RetirementSimulations.simulate(scenario(targetAge = 75), trials = 10)
        assertEquals(0.0, short.successRate)
        assertEquals(75, short.typicalDepletionAge)
    }

    @Test
    fun contributionsGrowSavingsUntilRetirementAndIncomeCoversSpendingOnceItStarts() {
        val simulation =
            RetirementSimulations.simulate(
                scenario(
                    currentAge = 30,
                    retirementAge = 32,
                    targetAge = 35,
                    savings = 0,
                    contribution = 1_000,
                    spending = 800,
                    incomes = listOf(RetirementIncome(34, 600), RetirementIncome(90, 1_000_000)),
                ),
                trials = 3,
            )
        assertEquals(listOf(0L, 1_000L, 2_000L, 1_200L, 400L, 200L, 0L), simulation.p50)
        assertEquals(1.0, simulation.successRate)
    }

    @Test
    fun theSameSeedGivesTheSameBandsAndVolatilitySpreadsThem() {
        val risky =
            scenario(currentAge = 40, retirementAge = 65, targetAge = 95, savings = 200_000, contribution = 15_000, spending = 40_000)
        val first =
            RetirementSimulations.simulate(
                risky.copy(returnBasisPoints = 600, volatilityBasisPoints = 1_500),
                trials = 500,
                seed = 7,
            )
        val again =
            RetirementSimulations.simulate(
                risky.copy(returnBasisPoints = 600, volatilityBasisPoints = 1_500),
                trials = 500,
                seed = 7,
            )
        assertEquals(first, again)
        assertEquals(500, first.trials)
        assertTrue(first.successRate > 0.0 && first.successRate < 1.0)
        val atRetirement = first.ages.indexOf(65)
        assertTrue(first.p10[atRetirement] < first.p25[atRetirement])
        assertTrue(first.p25[atRetirement] < first.p50[atRetirement])
        assertTrue(first.p50[atRetirement] < first.p75[atRetirement])
        assertTrue(first.p75[atRetirement] < first.p90[atRetirement])
        assertTrue(first.typicalDepletionAge!! in 65..95)
    }

    @Test
    fun aTargetAgeAlreadyReachedSimulatesNoYears() {
        val simulation = RetirementSimulations.simulate(scenario(targetAge = 60))
        assertEquals(listOf(65), simulation.ages)
        assertEquals(listOf(100_000L), simulation.p90)
        assertEquals(RetirementSimulations.DEFAULT_TRIALS, simulation.trials)
    }

    @Test
    fun outlookRoundTripsAndFillsInDefaults() {
        val outlook = RetirementOutlook(67, 92, 4_000_000, 1_200_000, 650, 1_100, 300)
        assertEquals(outlook, RetirementOutlook.fromJson(outlook.toJson()))
        val minimal =
            JsonObject(
                mapOf(
                    "retirementAge" to JsonPrimitive(60),
                    "targetAge" to JsonPrimitive(90),
                    "yearlySpendingMinor" to JsonPrimitive(3_000_000),
                ),
            )
        assertEquals(RetirementOutlook(60, 90, 3_000_000, 0, 600, 1_200, 250), RetirementOutlook.fromJson(minimal))
        assertNull(RetirementOutlook.fromJson(JsonObject(mapOf("retirementAge" to JsonPrimitive(60)))))
        assertNull(RetirementOutlook.fromJson(JsonObject(emptyMap())))
        assertNull(RetirementOutlook.fromJson(JsonObject(mapOf("retirementAge" to JsonPrimitive(60), "targetAge" to JsonPrimitive(90)))))
        val scenario = outlook.scenario(40, 50_000, listOf(RetirementIncome(67, 1_000)))
        assertEquals(
            RetirementScenario(40, 67, 92, 50_000, 1_200_000, 4_000_000, listOf(RetirementIncome(67, 1_000)), 650, 1_100, 300),
            scenario,
        )
    }
}
