package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.planning.ExchangeRate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class MonteCarloCardsTest {
    @Test
    fun eachPlanMatchesActualsSimulationExactly() {
        GOLDEN.forEach { golden ->
            val outcome = simulateMonteCarlo(meta(golden.meta), Mulberry32(MONTE_CARLO_SEED))
            assertEquals(golden.successRate, outcome.successRate, golden.meta)
            assertEquals(golden.tenthYear, outcome.bands[10].values(), golden.meta)
            assertEquals(golden.lastYear, outcome.bands.last().values(), golden.meta)
        }
    }

    @Test
    fun actualsRandomNumbersAndTheirUseAreReproduced() {
        val random = Mulberry32(MONTE_CARLO_SEED)
        assertEquals(listOf(0.07329497812315822, 0.7034119898453355, 0.9028560190927237), List(3) { random.next() })
        val fixed = simulateMonteCarlo(meta("""{"simulationCount":1000,"inflationMean":null}"""), MonteCarloRandom { 0.5 })
        assertEquals(0.0, fixed.successRate)
        assertEquals(List(5) { 12_953_634L }, fixed.bands[10].values().drop(1))
    }

    @Test
    fun aGrossUpThatNeverSettlesStopsAfterActualsFortySteps() {
        assertEquals(41.0, solveGross(1.0) { it })
        assertEquals(2.0, solveGross(1.0) { 1.0 })
        assertEquals(3.0, percentileOfSorted(doubleArrayOf(1.0, 3.0, 5.0), 0.5))
        assertEquals(2.0, percentileOfSorted(doubleArrayOf(1.0, 3.0), 0.5))
    }

    @Test
    fun aTargetMixSplitTopsUpWhatRoundingLeftBehind() {
        val pots = MonteCarloPots(listOf(potStarting(9398.34), potStarting(3061.89)), 60.0, MonteCarloStrategy.TARGET_MIX)
        pots.balances[0] = 8355.04
        pots.balances[1] = 4475.29
        pots.split(9964.37, 1, pots.accessible(1))
        assertEquals(listOf(6193.341018006891, 3771.028981993109), pots.takes.toList())
        pots.split(0.0, 1, 1.0)
        assertTrue(pots.takes.all { it == 0.0 })
    }

    @Test
    fun customMixesCountOnlyWhenTheyAddUpToAWhole() {
        val mix = DEFAULT_POT.investment.copy(allocation = MonteCarloAllocation.CUSTOM_MIX, stocks = 0.7, bonds = 0.3, cash = -1.0)
        val total = 0.7 + 0.3
        assertEquals(MonteCarloWeights(0.7 / total, 0.3 / total, 0.0), assetWeights(mix))
        assertNull(assetWeights(mix.copy(bonds = 0.2)))
        assertNull(assetWeights(mix.copy(stocks = Double.NaN)))
        assertNull(assetWeights(mix.copy(allocation = MonteCarloAllocation.CUSTOM)))
        assertEquals(MonteCarloWeights(1.0, 0.0, 0.0), assetWeights(mix.copy(allocation = MonteCarloAllocation.EQUITY_100)))
    }

    @Test
    fun savedSettingsAreReadWithActualsDefaults() {
        val defaults = monteCarloCardMeta(null)
        assertEquals(DEFAULT_MONTE_CARLO_POTS, defaults.pots)
        assertEquals(listOf(MonteCarloSpendingPhase(null, 2_000_000.0)), defaults.spendingPhases)
        assertEquals(0.025, defaults.inflationMean)
        assertEquals(MonteCarloRuleType.NONE, defaults.rule.type)
        assertEquals(60.0 to 90.0, defaults.currentAge to defaults.targetAge)
        val odd =
            meta(
                """
                {"pots":[7,{"id":"","accountId":"acct","isSurplus":true}],"withdrawalStrategy":3,"returnModel":null,
                "withdrawalRule":{"type":"guardrails","floorPct":null,"ceilingPct":"x"},"lumpSums":[{"amount":5}],
                "taxModel":"bands","inflationMean":null,"incomeStreams":[{}],"taxBands":[{"rate":0.2}]}
                """,
            )
        assertEquals(listOf("pot-1", "pot-2"), odd.pots.map { it.id })
        assertEquals("acct", odd.pots[1].accountId)
        assertEquals(MonteCarloStrategy.PROPORTIONAL, odd.strategy)
        assertEquals(MonteCarloReturnModel.NORMAL, odd.returnModel)
        assertEquals(0.0 to 0.2, odd.rule.floorPct to odd.rule.ceilingPct)
        assertTrue(odd.lumpSums.isEmpty())
        assertNull(odd.inflationMean)
        assertEquals("income-1", odd.incomeStreams.single().id)
        assertEquals(listOf(MonteCarloTaxBand(0.0, 0.2)), odd.taxBands)
        assertEquals(MonteCarloRuleType.OTHER, meta("""{"withdrawalRule":{"type":"spend-it-all"}}""").rule.type)
    }

    @Test
    fun linkedPotsStartFromTheirAccountsAndResultsAreKept() {
        val cards = MonteCarloCards(ActualRelease.ACTUAL_26_12)
        val linked = meta("""{"simulationCount":1000,"pots":[{"id":"a","accountId":"save"},{"id":"b","accountId":"loan"}]}""")
        val card = cards.card(linked, budget(), USD)
        val expected = linked.copy(pots = linked.pots.map { it.copy(startingBalance = if (it.id == "a") 1_200_000.0 else 0.0) })
        val direct = simulateMonteCarlo(expected, Mulberry32(MONTE_CARLO_SEED))
        assertEquals(jsPermille(direct.successRate), card.successPermille)
        assertEquals(direct.bands, card.bands)
        assertEquals(60.0 to 90.0, card.startAge to card.endAge)
        assertTrue(card.missingRates.isEmpty())
        assertSame(card.bands, cards.card(linked, budget(), USD).bands)
    }

    @Test
    fun aLinkedAccountWithoutARateKeepsTheSavedBalanceAndNamesItsCurrency() {
        val rates = CountingCurrency("USD", listOf(ExchangeRate("EUR", "USD", "2", "2025-01-01")))
        val currencies = SummaryCurrencies(rates, mapOf("save" to "EUR", "loan" to "GBP"))
        val saved =
            meta(
                """
                {"simulationCount":1000,"pots":[{"id":"a","accountId":"save"},
                {"id":"b","accountId":"loan","startingBalance":5}]}
                """,
            )
        val card = MonteCarloCards(ActualRelease.ACTUAL_26_12).card(saved, budget(), currencies)
        val expected = saved.copy(pots = saved.pots.map { if (it.id == "a") it.copy(startingBalance = 2_400_000.0) else it })
        assertEquals(simulateMonteCarlo(expected, Mulberry32(MONTE_CARLO_SEED)).bands, card.bands)
        assertEquals(setOf("GBP"), card.missingRates)
    }

    @Test
    fun onActual2611TheSpendingFloorLiftsACheaperPhaseAboveItsPlan() {
        val floored =
            meta(
                """
                {"simulationCount":1000,"withdrawalRule":{"type":"guardrails"},"minimumSpending":3000000,
                "spendingPhases":[{"id":"a","annualWithdrawal":2000000}]}
                """,
            )
        val card = MonteCarloCards(ActualRelease.ACTUAL_26_11).card(floored, budget(), USD)
        assertEquals(211L, card.successPermille)
        assertEquals(listOf(10L, 15527080L, 21834187L, 30521259L, 42103476L, 55255962L), card.bands[10].values())
        assertEquals(listOf(30L, 0L, 0L, 0L, 0L, 23725228L), card.bands.last().values())
        assertEquals(772L, MonteCarloCards(ActualRelease.ACTUAL_26_12).card(floored, budget(), USD).successPermille)
    }

    @Test
    fun incomeThatExactlyCoversSpendingAndContributionsLeavesLockedPotsAloneFrom271() {
        val covered =
            meta(
                """
                {"simulationCount":1000,"currentAge":40,"targetAge":70,"inflationMean":0.03,"inflationStdDev":0.02,
                "spendingPhases":[{"id":"a","annualWithdrawal":2000000}],
                "incomeStreams":[{"id":"income-1","annualAmount":3000000,"taxRate":0.1}],
                "contributions":[{"potId":"pot-1","annualAmount":700000,"sourceIncomeStreamId":"income-1"}],
                "pots":[{"id":"pot-1","accessAge":120}]}
                """,
            )
        assertNoiseIsNothingFrom271(covered)
    }

    @Test
    fun aPotRefilledToThePennyByContributionsFundsSpendingFrom271() {
        val refilled =
            meta(
                """
                {"simulationCount":1000,"inflationMean":0.03,"inflationStdDev":0.02,
                "spendingPhases":[{"id":"a","annualWithdrawal":2000000}],
                "contributions":[{"potId":"pot-1","annualAmount":1234567},{"potId":"pot-1","annualAmount":765433}],
                "pots":[{"id":"pot-1","startingBalance":0,"allocationPreset":"custom","expectedReturnMean":0,"returnStdDev":0}]}
                """,
            )
        assertNoiseIsNothingFrom271(refilled)
    }

    @Test
    fun aWithdrawalIsNeverMoreThanThePotsHold() {
        assertEquals(100.0, grossWithdrawal(100.000000001, 100.0, taxed = false) { error("Untaxed needs no gross-up") })
        assertEquals(100.0, grossWithdrawal(90.0, 100.0, taxed = true) { 100.000000001 })
        assertEquals(90.0, grossWithdrawal(90.0, 100.0, taxed = false) { 95.0 })
    }

    private fun assertNoiseIsNothingFrom271(plan: MonteCarloCardMeta) {
        fun success(release: ActualRelease) = MonteCarloCards(release).card(plan, budget(), USD).successPermille
        assertTrue(success(ActualRelease.ACTUAL_26_11) < 1000L)
        assertTrue(success(ActualRelease.ACTUAL_26_12) < 1000L)
        assertEquals(1000L, success(ActualRelease.ACTUAL_27_1))
    }

    private fun MonteCarloBand.values() = listOf(year.toLong(), p10, p25, p50, p75, p90)

    private fun potStarting(balance: Double) = DEFAULT_POT.copy(startingBalance = balance)

    private fun jsPermille(rate: Double) = jsMathRound(rate * 1000).toLong()

    private fun meta(text: String) = monteCarloCardMeta(Json.parseToJsonElement(text.trimIndent()) as JsonObject)

    private fun budget() =
        FormulaBudget(
            TRANSACTIONS.map(::json),
            emptyList(),
            emptyList(),
            emptyList(),
            listOf(json("""{"id":"save"}"""), json("""{"id":"loan"}""")),
            emptyList(),
            today = "2026-03-20",
        )

    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    private class Golden(
        val meta: String,
        val successRate: Double,
        val tenthYear: List<Long>,
        val lastYear: List<Long>,
    )

    private companion object {
        val USD = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())
        val TRANSACTIONS =
            listOf(
                """{"id":"s1","account":"save","amount":1000000,"date":"2025-10-05"}""",
                """{"id":"s2","account":"save","amount":200000,"date":"2027-01-01"}""",
                """{"id":"s3","account":"save","amount":-99,"date":"2026-01-01","isParent":true}""",
                """{"id":"l1","account":"loan","amount":-500000,"date":"2025-10-05"}""",
            )

        /** Plans worked out by Actual 26.12's own simulation, with its success rate and the 10th and last years' spread. */
        val GOLDEN =
            listOf(
                Golden(
                    "{}",
                    0.7674,
                    listOf(10L, 25429817L, 33164450L, 43047131L, 55560089L, 70133485L),
                    listOf(30L, 0L, 1458718L, 21250885L, 52591882L, 94658990L),
                ),
                Golden(
                    """
                    {"currentAge":55,"targetAge":95,"simulationCount":2000,"returnModel":"historical-bootstrap",
                    "inflationMean":0.03,"inflationStdDev":0.01}
                """,
                    0.8275,
                    listOf(10L, 31074458L, 42038990L, 57768846L, 76905939L, 99740986L),
                    listOf(40L, 0L, 22546627L, 101254876L, 244470765L, 482285172L),
                ),
                Golden(
                    """
                    {"returnModel":"historical-block-bootstrap","historicalBlockLength":5,"simulationCount":1500,
                    "pots":[{"id":"a","startingBalance":30000000,"allocationPreset":"equity-80"},{"id":"b",
                    "startingBalance":20000000,"allocationPreset":"custom-mix","allocationStocks":0.5,
                    "allocationBonds":0.3,"allocationCash":0.2,"accessAge":65}],"withdrawalStrategy":"sequential"}
                """,
                    0.924,
                    listOf(10L, 30508204L, 42394730L, 58523790L, 79116043L, 97704596L),
                    listOf(30L, 4658829L, 28993865L, 75815991L, 155995457L, 279965462L),
                ),
                Golden(
                    """
                    {"returnModel":"historical-sequence","inflationMean":null,"pots":[{"id":"s","isSurplus":true},
                    {"id":"p","startingBalance":60000000,"allocationPreset":"custom","expectedReturnMean":0.05,
                    "returnStdDev":0.12}],"withdrawalStrategy":"best-performer",
                    "withdrawalRule":{"type":"guardrails"},"minimumSpending":1500000}
                """,
                    0.9795918367346939,
                    listOf(10L, 36132259L, 45611642L, 61567754L, 81472937L, 99833461L),
                    listOf(30L, 26632025L, 48438166L, 70285125L, 120268113L, 176620408L),
                ),
                Golden(
                    """
                    {"simulationCount":1000,"withdrawalStrategy":"target-mix","withdrawalRule":{"type":"ratcheting",
                    "consecutiveYears":2},"pots":[{"id":"x","startingBalance":40000000},{"id":"y",
                    "startingBalance":10000000,"allocationPreset":"cash","annualFeeRate":0.01,
                    "annualFeeFixed":10000,"feeAdjustsWithInflation":true}],"spendingPhases":[{"id":"1",
                    "annualWithdrawal":2500000},{"id":"2","fromAge":75,"annualWithdrawal":1800000}],
                    "incomeStreams":[{"id":"pension","fromAge":67,"annualAmount":900000,"taxRate":0.2}],
                    "contributions":[{"id":"c","potId":"x","toAge":64,"annualAmount":500000,
                    "sourceIncomeStreamId":null}]}
                """,
                    0.924,
                    listOf(10L, 24758278L, 32162353L, 41133365L, 52891311L, 66586287L),
                    listOf(30L, 2810157L, 16846564L, 35312103L, 63087724L, 98863460L),
                ),
                Golden(
                    """
                    {"simulationCount":1000,"taxModel":"bands","taxBands":[{"id":"b1","from":1250000,"rate":0.2},
                    {"id":"b2","from":5000000,"rate":0.4}],"withdrawalRule":{"type":"floor-ceiling"},
                    "pots":[{"id":"s","isSurplus":true},{"id":"pen","startingBalance":70000000,
                    "taxableFraction":0.75,"accessAge":57.4,"investmentPhases":[{"id":"g","fromAge":70,
                    "transition":"gradual","allocationPreset":"equity-40"},{"id":"h","fromAge":80,
                    "allocationPreset":"cash"}]}],"incomeStreams":[{"id":"job","toAge":64,"annualAmount":6000000,
                    "taxableFraction":1}],"contributions":[{"id":"sac","potId":"pen","annualAmount":800000,
                    "sourceIncomeStreamId":"job","beforeTax":true},{"id":"post","potId":"pen","annualAmount":300000,
                    "sourceIncomeStreamId":"job"}],"lumpSums":[{"id":"l","age":66,"amount":5000000,
                    "taxableFraction":0.5,"sourcePotId":"pen"},{"id":"m","age":62,"amount":2000000}],
                    "currentAge":58,"spendingPhases":[{"id":"w","annualWithdrawal":0},{"id":"r","fromAge":65,
                    "annualWithdrawal":4000000}]}
                """,
                    0.954,
                    listOf(10L, 79961627L, 91879493L, 111700037L, 137225659L, 163980354L),
                    listOf(32L, 15968045L, 43525894L, 86133322L, 142018966L, 231485203L),
                ),
                Golden(
                    """
                    {"simulationCount":1200,"inflationStdDev":0,"withdrawalRule":{"type":"boundaries"},
                    "minimumSpending":2500000,"pots":[{"id":"a","startingBalance":30000000,"withdrawalTaxRate":0.3},
                    {"id":"b","startingBalance":15000000,"withdrawalTaxRate":0.1}],"lumpSums":[{"id":"q","age":63,
                    "amount":10000000,"taxRate":0.25}],"spendingPhases":[{"id":"p","annualWithdrawal":3500000},
                    {"id":"q","fromAge":70,"annualWithdrawal":1000000}]}
                """,
                    0.04833333333333333,
                    listOf(10L, 0L, 0L, 2192574L, 8857563L, 15780590L),
                    listOf(30L, 0L, 0L, 0L, 0L, 0L),
                ),
                Golden(
                    """
                    {"returnModel":"mystery","taxModel":"weird","withdrawalRule":{"type":null},
                    "minimumSpending":100,"simulationCount":1000,"pots":[{"id":"a","allocationPreset":"nonsense",
                    "withdrawalTaxRate":0.2}]}
                """,
                    0.774,
                    listOf(10L, 25063536L, 32696061L, 43623880L, 55978598L, 68181454L),
                    listOf(30L, 0L, 2305476L, 21253719L, 52581344L, 99848195L),
                ),
                Golden(
                    """
                    {"simulationCount":1000,"returnModel":"historical-bootstrap","pots":[{"id":"z",
                    "startingBalance":5000000,"allocationPreset":"equity-100","investmentPhases":[{"id":"old",
                    "fromAge":50,"allocationPreset":"equity-40"},{"id":"glide","fromAge":70,"transition":"gradual",
                    "allocationPreset":"custom","expectedReturnMean":0.02}]}],"contributions":[{"id":"k",
                    "potId":"gone","annualAmount":100}],"incomeStreams":[{"id":"i","annualAmount":3000000,
                    "adjustsWithInflation":false}],"spendingPhases":[{"id":"a","annualWithdrawal":2500000}]}
                """,
                    0.03,
                    listOf(10L, 2356010L, 3365172L, 4843643L, 6176035L, 7588763L),
                    listOf(30L, 0L, 0L, 0L, 0L, 0L),
                ),
                Golden(
                    """
                    {"simulationCount":1000,"pots":[{"id":"a","startingBalance":1000000}],"lumpSums":[{"id":"big",
                    "age":61,"amount":90000000}],"spendingPhases":[{"annualWithdrawal":0}]}
                """,
                    0.0,
                    listOf(10L, 0L, 0L, 0L, 0L, 0L),
                    listOf(30L, 0L, 0L, 0L, 0L, 0L),
                ),
                Golden(
                    """
                    {"simulationCount":1000,"withdrawalRule":{"type":"guardrails"},"minimumSpending":3000000,
                    "spendingPhases":[{"id":"a","annualWithdrawal":2000000}]}
                """,
                    0.772,
                    listOf(10L, 24872903L, 32279302L, 43337283L, 55255292L, 67494902L),
                    listOf(30L, 0L, 1902308L, 20139001L, 46771525L, 76584877L),
                ),
            )
    }
}
