package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.PriceException
import app.tandemforactual.api.client.PriceQuote
import app.tandemforactual.api.client.PriceSource
import app.tandemforactual.data.planning.Holding
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class HoldingPricesTest {
    private val today = "2026-12-05"

    private class FakePrices(
        private val answers: Map<String, () -> PriceQuote>,
    ) : PriceSource {
        val asked = mutableListOf<String>()

        override suspend fun quote(symbol: String): PriceQuote {
            asked += symbol
            return answers.getValue(symbol)()
        }
    }

    private fun holding(
        id: String,
        name: String,
        pricedOn: String? = null,
    ) = Holding(id, "brokerage", name, "1", 0, pricedOn = pricedOn)

    @Test
    fun onlyTickersNotPricedTodayAreDue() {
        val due = holding("a", "AAPL", "2026-12-04")
        val holdings = listOf(due, holding("b", "Vanguard All World"), holding("c", "MSFT", today))
        assertEquals(listOf(due), holdingsDueForPrice(holdings, today))
    }

    @Test
    fun savesFetchedPricesAndNamesUnknownTickers(): Unit =
        runBlocking {
            val prices =
                FakePrices(
                    mapOf(
                        "AAPL" to { PriceQuote("AAPL", 34_587, "USD", 0) },
                        "VWRL.L" to { PriceQuote("VWRL.L", 11_234, "EUR", 0) },
                        "NOPE" to { throw PriceException.UnknownSymbol() },
                    ),
                )
            val holdings = listOf(holding("a", "AAPL"), holding("b", "NOPE"), holding("c", "VWRL.L"))
            val result = fetchHoldingPrices(holdings, prices, "EUR", today)
            assertEquals(
                listOf(
                    holding("a", "AAPL", today).copy(priceMinor = 34_587, currency = "USD", priceFetched = true),
                    holding("c", "VWRL.L", today).copy(priceMinor = 11_234, priceFetched = true),
                ),
                result.updated,
            )
            assertEquals(listOf("NOPE"), result.unknown)
            assertEquals(null, result.problem)
        }

    @Test
    fun aServerProblemStopsTheLookupAndKeepsWhatWorked(): Unit =
        runBlocking {
            suspend fun problemWith(error: Exception): Pair<PriceFetchResult, List<String>> {
                val prices = FakePrices(mapOf("AAPL" to { PriceQuote("AAPL", 1, "USD", 0) }, "MSFT" to { throw error }))
                val result =
                    fetchHoldingPrices(listOf(holding("a", "AAPL"), holding("b", "MSFT"), holding("c", "TSLA")), prices, "USD", today)
                return result to prices.asked
            }
            val (busy, asked) = problemWith(PriceException.RateLimited())
            assertEquals(PriceFetchProblem.BUSY, busy.problem)
            assertEquals(1, busy.updated.size)
            assertEquals(listOf("AAPL", "MSFT"), asked)
            assertEquals(PriceFetchProblem.UNREADABLE, problemWith(PriceException.BadResponse()).first.problem)
            assertEquals(PriceFetchProblem.UNREACHABLE, problemWith(PriceException.Unreachable()).first.problem)
        }

    @Test
    fun eachSetOfHoldingsIsLookedUpOnceADay() {
        val holdings = listOf(holding("z-claim", "AAPL"), holding("y-claim", "MSFT"))
        assertTrue(PriceLookups.claim(holdings, today))
        assertFalse(PriceLookups.claim(holdings.reversed(), today))
        assertTrue(PriceLookups.claim(holdings, "2026-12-06"))
        PriceLookups.pause("2026-12-07")
        assertFalse(PriceLookups.claim(holdings, "2026-12-07"))
        assertTrue(PriceLookups.claim(holdings, "2026-12-08"))
    }
}
