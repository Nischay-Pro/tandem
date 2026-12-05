package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class YahooPriceSourceTest {
    private class Server(
        private val status: HttpStatusCode = HttpStatusCode.OK,
        private val failure: Exception? = null,
        private val body: () -> String,
    ) {
        val seen = mutableListOf<HttpRequestData>()

        fun source(baseUrl: String = YahooPriceSource.DEFAULT_URL) =
            YahooPriceSource(
                HttpClient(
                    MockEngine { request ->
                        seen += request
                        failure?.let { throw it }
                        respond(body(), status)
                    },
                ),
                baseUrl,
            )
    }

    private fun chart(
        price: String = "345.87",
        currency: String = "\"USD\"",
        time: String = "1796418001",
    ) =
        """{"chart":{"result":[{"meta":{"currency":$currency,"symbol":"AAPL","regularMarketTime":$time,"regularMarketPrice":$price}}],"error":null}}"""

    @Test
    fun readsTheLatestPriceAndSendsOnlyTheTicker(): Unit =
        runBlocking {
            val server = Server { chart() }
            assertEquals(PriceQuote("AAPL", 34_587, "USD", 1_796_418_001), server.source().quote(" aapl "))
            val request = server.seen.single()
            assertEquals("https://query2.finance.yahoo.com/v8/finance/chart/AAPL?range=1d&interval=1d", request.url.toString())
            assertNull(request.headers["Authorization"])
            assertNull(request.headers["Cookie"])
        }

    @Test
    fun turnsPenceAndOtherSubunitsIntoTheirCurrency(): Unit =
        runBlocking {
            assertEquals(PriceQuote("VWRL.L", 11_234, "GBP", 1_796_418_001), Server { chart("11234", "\"GBp\"") }.source().quote("VWRL.L"))
            assertEquals("GBP", Server { chart("100", "\"GBX\"") }.source().quote("A").currency)
            assertEquals("ZAR", Server { chart("100", "\"ZAc\"") }.source().quote("A").currency)
            assertEquals("ILS", Server { chart("100", "\"ILA\"") }.source().quote("A").currency)
            assertEquals("EUR", Server { chart("1", "\"eur\"") }.source().quote("A").currency)
        }

    @Test
    fun encodesTheTickerIntoThePathOfASelfHostedServer(): Unit =
        runBlocking {
            val server = Server { chart() }
            server.source("https://prices.example.com/").quote("^GSPC")
            server.source("https://prices.example.com").quote("BTC-EUR")
            assertEquals(
                listOf(
                    "https://prices.example.com/v8/finance/chart/%5EGSPC?range=1d&interval=1d",
                    "https://prices.example.com/v8/finance/chart/BTC-EUR?range=1d&interval=1d",
                ),
                server.seen.map { it.url.toString() },
            )
        }

    @Test
    fun refusesNamesThatArentTickersWithoutAsking(): Unit =
        runBlocking {
            val server = Server { chart() }
            listOf("", "Vanguard All World", "A/B", "-AB", "ABCDEFGHIJKLMNOPQRSTU").forEach { name ->
                assertFailsWith<PriceException.UnknownSymbol>(name) { server.source().quote(name) }
                assertFalse(YahooPriceSource.isTicker(name), name)
            }
            assertTrue(server.seen.isEmpty())
            assertTrue(YahooPriceSource.isTicker("brk-b"))
            YahooPriceSource.connect().close()
            YahooPriceSource(HttpClient(MockEngine { respond("") })).close()
        }

    @Test
    fun mapsHttpStatusesToPlainErrors(): Unit =
        runBlocking {
            suspend fun failure(status: HttpStatusCode) = assertFailsWith<PriceException> { Server(status) { "{}" }.source().quote("AAPL") }
            assertTrue(failure(HttpStatusCode.TooManyRequests) is PriceException.RateLimited)
            assertTrue(failure(HttpStatusCode.NotFound) is PriceException.UnknownSymbol)
            assertTrue(failure(HttpStatusCode.BadGateway) is PriceException.Unreachable)
            assertTrue(failure(HttpStatusCode.Forbidden) is PriceException.BadResponse)
            assertEquals("The price server is busy. Try again later.", failure(HttpStatusCode.TooManyRequests).message)
            assertEquals("The price server doesn’t know this ticker.", failure(HttpStatusCode.NotFound).message)
            assertEquals("The price server sent a response Tandem couldn’t read.", failure(HttpStatusCode.Forbidden).message)
        }

    @Test
    fun mapsNetworkFailuresToUnreachableAndKeepsCancellation(): Unit =
        runBlocking {
            val error =
                assertFailsWith<PriceException.Unreachable> { Server(failure = IOException("offline")) { "" }.source().quote("AAPL") }
            assertEquals("Couldn’t reach the price server. Check your connection and try again.", error.message)
            assertTrue(error.cause is IOException)
            assertFailsWith<CancellationException> { Server(failure = CancellationException("stopped")) { "" }.source().quote("AAPL") }
        }

    @Test
    fun anEmptyResultMeansAnUnknownTicker(): Unit =
        runBlocking {
            listOf(
                """{"chart":{"result":[],"error":null}}""",
                """{"chart":{"result":[1]}}""",
                """{"chart":{"result":[{}]}}""",
            ).forEach { body ->
                assertFailsWith<PriceException.UnknownSymbol>(body) { Server { body }.source().quote("AAPL") }
            }
        }

    @Test
    fun rejectsMalformedResponses(): Unit =
        runBlocking {
            listOf(
                "not json",
                "[]",
                "{}",
                """{"chart":1}""",
                """{"chart":{"result":null}}""",
                chart(price = "\"345.87\""),
                chart(price = "{}"),
                chart(price = "null"),
                chart(price = "0"),
                chart(price = "-1"),
                chart(price = "1e999"),
                chart(price = "0.001"),
                chart(time = "\"1796418001\""),
                chart(time = "{}"),
                chart(time = "1.5"),
                chart(time = "-1"),
                chart(currency = "1"),
                chart(currency = "{}"),
                chart(currency = "\"US\""),
            ).forEach { body ->
                assertFailsWith<PriceException.BadResponse>(body) { Server { body }.source().quote("AAPL") }
            }
        }
}
