package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class HoldingsTest {
    private val fund = Holding("h1", "brokerage", "VWRL", "10.5", 100_000, 10_000, "USD", "2026-12-04", priceFetched = true)

    @Test
    fun keepsHoldingsAsJson() {
        assertEquals(fund, Holding.fromJson("h1", fund.toJson()))
        val bare = Holding.fromJson("h2", JsonObject(emptyMap()))
        assertEquals(Holding("h2", "", "", "0", 0), bare)
        assertEquals(bare, Holding.fromJson("h2", bare.toJson()))
        assertNull(Holding.fromJson("h3", JsonObject(mapOf("currency" to JsonPrimitive(" ")))).currency)
    }

    @Test
    fun unitsThatArentANonNegativeNumberCountAsNone() {
        assertEquals(10.5, fund.unitCount)
        assertEquals(0.0, fund.copy(units = "lots").unitCount)
        assertEquals(0.0, fund.copy(units = "-2").unitCount)
        assertEquals(0.0, fund.copy(units = "Infinity").unitCount)
    }

    @Test
    fun valuesHoldingsInTheAccountCurrencyLargestFirst() {
        val bond = Holding("h2", "brokerage", "Bond", "2", 30_000, 20_000)
        val cash = Holding("h3", "brokerage", "Cash", "1", 5_000)
        val alpha = Holding("h4", "brokerage", "alpha", "1", 5_000)
        val summary = HoldingsMath.summary(listOf(cash, bond, alpha), "EUR", "EUR", emptyList())
        assertEquals(listOf("Bond", "alpha", "Cash"), summary.values.map { it.holding.name })
        assertEquals(HoldingValue(bond, 40_000, atCost = false), summary.values.first())
        assertEquals(true, summary.values.last().atCost)
        assertEquals(50_000, summary.totalMinor)
        assertEquals(40_000, summary.costMinor)
        assertEquals(10_000, summary.gainMinor)
        assertEquals(2_500, summary.gainBasisPoints)
        assertEquals(8_000, summary.allocationBasisPoints(summary.values.first()))
        assertEquals(10_000L, summary.values.first().gainMinor)
        assertEquals(15_000L, summary.reconciliationMinor(35_000))
        assertNull(summary.reconciliationMinor(50_000))
    }

    @Test
    fun convertsForeignPricesAndLeavesOutThoseWithNoRate() {
        val rates = listOf(ExchangeRate("EUR", "USD", "1.25", "2026-12-01"))
        val summary = HoldingsMath.summary(listOf(fund, fund.copy(id = "h2", name = "Gold", currency = "XAU")), "EUR", "EUR", rates)
        val gold = summary.values.single { it.holding.name == "Gold" }
        assertNull(gold.valueMinor)
        assertNull(gold.gainMinor)
        assertEquals(0, summary.allocationBasisPoints(gold))
        assertEquals(84_000, summary.totalMinor)
        assertEquals(100_000, summary.costMinor)
        assertEquals(setOf("XAU"), summary.missingRates)
        assertNull(summary.reconciliationMinor(0))
    }

    @Test
    fun emptyHoldingsHaveNoGainShare() {
        val summary = HoldingsMath.summary(emptyList(), "EUR", "EUR", emptyList())
        assertNull(summary.gainBasisPoints)
        assertEquals(-100L, summary.reconciliationMinor(100))
    }

    @Test
    fun convertsThroughTheBudgetCurrencyWhenNeitherSideIsIt() {
        val rates = listOf(ExchangeRate("EUR", "USD", "1.25", "2026-12-01"), ExchangeRate("EUR", "GBP", "0.5", "2026-12-01"))
        assertEquals(400L, HoldingsMath.convertBetween(1_000, "USD", "GBP", "EUR", rates))
        assertEquals(1_250L, HoldingsMath.convertBetween(1_000, "EUR", "USD", "EUR", rates))
        assertEquals(1_000L, HoldingsMath.convertBetween(1_000, "USD", "USD", "EUR", rates))
        assertNull(HoldingsMath.convertBetween(1_000, "EUR", "JPY", "EUR", rates))
        assertNull(HoldingsMath.convertBetween(1_000, "JPY", "EUR", "EUR", rates))
        assertNull(HoldingsMath.convertBetween(1_000, "JPY", "GBP", "EUR", rates))
        assertNull(HoldingsMath.convertBetween(1_000, "USD", "JPY", "EUR", rates))
    }
}
