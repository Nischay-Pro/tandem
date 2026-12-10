package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.CoinCatalog
import app.tandemforactual.api.client.CryptoCoin
import app.tandemforactual.api.client.CryptoCoinPage
import app.tandemforactual.api.client.CryptoPriceSource
import app.tandemforactual.api.client.CryptoPrices
import app.tandemforactual.api.client.ExchangeRateDay
import app.tandemforactual.api.client.ExchangeRateSource
import app.tandemforactual.api.client.PriceException
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.newPlanningTestDatabase
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CryptoPriceUpdatesTest {
    private class Prices(
        private val answer: (Set<String>) -> CryptoPrices,
    ) : CryptoPriceSource {
        val asked = mutableListOf<Set<String>>()

        override suspend fun coins(start: Int): CryptoCoinPage = error("not used")

        override suspend fun search(query: String): List<CryptoCoin> = error("not used")

        override suspend fun prices(ids: Set<String>): CryptoPrices {
            asked += ids
            return answer(ids)
        }
    }

    private fun holding(
        id: String,
        coinId: String = id,
        pricedAt: Long? = null,
    ) = CryptoHolding(id, coinId, "S$id", "Coin $id", "1", null, null, pricedAt?.let { "1" }, pricedAt)

    @Test
    fun onlyListedCoinsWithAnOldOrMissingPriceAreDue() {
        val now = 20 * 60_000L
        val fresh = holding("a", pricedAt = now - 60_000)
        val stale = holding("b", pricedAt = now - 10 * 60_000)
        val never = holding("c")
        val typed = holding("d", coinId = "")
        assertEquals(listOf(stale, never), cryptoDueForPrice(listOf(fresh, stale, never, typed), now))
    }

    @Test
    fun asksAHundredCoinsAtATimeWithAPauseBetween(): Unit =
        runBlocking {
            val holdings = (1..150).map { holding("$it") } + holding("dup", coinId = "1")
            val source = Prices { ids -> CryptoPrices(ids.filter { it != "7" }.associateWith { "2.5" }, 42L, setOf("7")) }
            var pauses = 0
            val result = fetchCryptoPrices(holdings, source) { pauses++ }
            assertEquals(listOf(100, 50), source.asked.map { it.size })
            assertEquals(1, pauses)
            assertEquals(150, result.updated.size)
            assertTrue(result.updated.all { it.priceUsd == "2.5" && it.pricedAtEpochMillis == 42L })
            assertEquals(listOf("S7"), result.unknown)
            assertEquals(null, result.problem)
        }

    @Test
    fun aProblemStopsTheLookupAndKeepsWhatWasFound(): Unit =
        runBlocking {
            val holdings = (1..150).map { holding("$it") }

            suspend fun problem(error: Exception): CryptoPriceResult {
                var calls = 0
                val source =
                    Prices { ids ->
                        calls++
                        if (calls == 2) throw error
                        CryptoPrices(ids.associateWith { "1" }, 1L, emptySet())
                    }
                return fetchCryptoPrices(holdings, source) {}
            }
            assertEquals(CryptoPriceProblem.BUSY, problem(PriceException.RateLimited()).problem)
            assertEquals(CryptoPriceProblem.UNREADABLE, problem(PriceException.BadResponse()).problem)
            assertEquals(CryptoPriceProblem.UNREACHABLE, problem(PriceException.Unreachable(IOException())).problem)
            assertEquals(100, problem(PriceException.RateLimited()).updated.size)
            val unknown = problem(PriceException.UnknownSymbol())
            assertEquals(null, unknown.problem)
            assertEquals(50, unknown.unknown.size)
        }

    @Test
    fun lookupsWaitAMinuteAndAQuarterHourAfterAProblem() {
        var now = 1_000_000L
        val market = CryptoMarket({ error("not used") }, CoinCatalog(null, { now }) {}, { now })
        assertTrue(market.claim())
        assertFalse(market.claim())
        now += 60_000
        assertTrue(market.claim())
        market.pause()
        now += 14 * 60_000
        assertFalse(market.claim())
        now += 60_000
        assertTrue(market.claim())
        cryptoMarket(null)
    }

    @Test
    fun trackingCoinsAlsoFetchesTheUsDollarRate(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                checkNotNull(session.planning.writableStore("budget-1")).saveCryptoHolding(holding("90"))
                val asked = mutableListOf<Set<String>>()
                val source =
                    object : ExchangeRateSource {
                        override suspend fun latest(
                            base: String,
                            symbols: Set<String>,
                        ): ExchangeRateDay {
                            asked += symbols
                            return ExchangeRateDay("2026-12-10", base, symbols.associateWith { "1.1" })
                        }

                        override suspend fun range(
                            base: String,
                            symbols: Set<String>,
                            from: String,
                            to: String,
                        ): List<ExchangeRateDay> = emptyList()
                    }
                session.planning.fetchExchangeRates("budget-1", "EUR", source, "2026-12-10", null)
                assertEquals(listOf(setOf("USD")), asked)
            } finally {
                database.close()
            }
        }
}
