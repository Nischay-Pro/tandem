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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class CoinLoreSourceTest {
    private class Server(
        private val status: HttpStatusCode = HttpStatusCode.OK,
        private val failure: Exception? = null,
        private val body: () -> String,
    ) {
        val seen = mutableListOf<HttpRequestData>()

        fun source() =
            CoinLoreSource(
                HttpClient(
                    MockEngine { request ->
                        seen += request
                        failure?.let { throw it }
                        respond(body(), status)
                    },
                ),
            )
    }

    private val tickers =
        """
        {"data":[
          {"id":"90","symbol":"BTC","name":"Bitcoin","nameid":"bitcoin","rank":1,"price_usd":"47322.88"},
          {"id":"80","symbol":" ETH ","name":"Ethereum","rank":"2"}
        ],"meta":{"start":0,"limit":2,"total":15045,"next_start":2}}
        """.trimIndent()

    @Test
    fun readsAPageOfCoinsByRank(): Unit =
        runBlocking {
            val server = Server { tickers }
            val page = server.source().coins(0)
            assertEquals(
                CryptoCoinPage(listOf(CryptoCoin("90", "BTC", "Bitcoin", 1), CryptoCoin("80", "ETH", "Ethereum", null)), 2),
                page,
            )
            assertEquals(
                "https://api.coinlore.net/api/v2/tickers/?start=0&limit=100",
                server.seen
                    .single()
                    .url
                    .toString(),
            )
            assertNull(server.seen.single().headers["Authorization"])
            assertEquals(CryptoCoinPage(emptyList(), null), Server { """{"data":[],"meta":{"next_start":null}}""" }.source().coins(100))
            assertEquals(CryptoCoinPage(emptyList(), null), Server { """{"data":[]}""" }.source().coins(100))
            assertFailsWith<IllegalArgumentException> { server.source().coins(-1) }
        }

    @Test
    fun searchesEveryCoinByNameOrSymbol(): Unit =
        runBlocking {
            val server =
                Server { """{"data":[{"id":"93841","symbol":"PEPE","name":"Pepe","nameid":"pepe","rank":35,"type":"coin"}]}""" }
            assertEquals(listOf(CryptoCoin("93841", "PEPE", "Pepe", 35)), server.source().search("  pepe "))
            assertEquals(
                "https://api.coinlore.net/api/v2/search/?q=pepe",
                server.seen
                    .single()
                    .url
                    .toString(),
            )
            assertEquals(emptyList(), server.source().search("   "))
            assertEquals(1, server.seen.size)
            assertFailsWith<PriceException.BadResponse> { Server { "{}" }.source().search("btc") }
        }

    @Test
    fun readsUsdPricesAndNamesCoinsItDoesNotKnow(): Unit =
        runBlocking {
            val server =
                Server {
                    """
                    {"data":{
                      "90":{"id":"90","symbol":"BTC","prices":{"USD":"47322.880526316"}},
                      "142887":{"id":"142887","symbol":"ABC","prices":{"USD":"1.0e-5"}}
                    },"meta":{"synced_at":"2026-12-10T21:09:01Z","vs":["USD"],"not_found":["99"]}}
                    """.trimIndent()
                }
            val prices = server.source().prices(setOf("90", "142887", "99"))
            assertEquals(
                CryptoPrices(mapOf("90" to "47322.880526316", "142887" to "1.0e-5"), 1_796_936_941_000, setOf("99")),
                prices,
            )
            assertEquals(
                "https://api.coinlore.net/api/v2/price/?ids=142887%2C90%2C99&vs=usd",
                server.seen
                    .single()
                    .url
                    .toString(),
            )
        }

    @Test
    fun checksCoinIdsBeforeAskingTheServer(): Unit =
        runBlocking {
            val server = Server { "{}" }
            assertFailsWith<PriceException.UnknownSymbol> { server.source().prices(setOf("btc")) }
            assertFailsWith<IllegalArgumentException> { server.source().prices(emptySet()) }
            assertFailsWith<IllegalArgumentException> { server.source().prices((1..101).map { it.toString() }.toSet()) }
            assertTrue(server.seen.isEmpty())
        }

    @Test
    fun mapsHttpStatusesToPlainErrors(): Unit =
        runBlocking {
            suspend fun failure(status: HttpStatusCode) =
                assertFailsWith<PriceException> { Server(status) { """{"error":{"code":"x"}}""" }.source().prices(setOf("90")) }
            assertTrue(failure(HttpStatusCode.TooManyRequests) is PriceException.RateLimited)
            assertTrue(failure(HttpStatusCode.NotFound) is PriceException.UnknownSymbol)
            assertTrue(failure(HttpStatusCode.BadGateway) is PriceException.Unreachable)
            assertTrue(failure(HttpStatusCode.BadRequest) is PriceException.BadResponse)
            assertEquals("The price server is busy. Try again later.", failure(HttpStatusCode.TooManyRequests).message)
        }

    @Test
    fun mapsNetworkFailuresToUnreachableAndKeepsCancellation(): Unit =
        runBlocking {
            val error = assertFailsWith<PriceException.Unreachable> { Server(failure = IOException("offline")) { "" }.source().coins(0) }
            assertTrue(error.cause is IOException)
            assertFailsWith<CancellationException> { Server(failure = CancellationException("stopped")) { "" }.source().coins(0) }
        }

    @Test
    fun rejectsMalformedPriceResponses(): Unit =
        runBlocking {
            val meta = """"meta":{"synced_at":"2026-12-10T21:09:01Z"}"""
            listOf(
                "not json",
                "[]",
                """{$meta}""",
                """{"data":{}}""",
                """{"data":{},"meta":{}}""",
                """{"data":{},"meta":{"synced_at":5}}""",
                """{"data":{},"meta":{"synced_at":"yesterday"}}""",
                """{"data":{"90":[]},$meta}""",
                """{"data":{"90":{"prices":[]}},$meta}""",
                """{"data":{"90":{"prices":{"EUR":"1"}}},$meta}""",
                """{"data":{"80":{"prices":{"USD":"1"}}},$meta}""",
                """{"data":{"90":{"prices":{"USD":"-1"}}},$meta}""",
                """{"data":{"90":{"prices":{"USD":"0"}}},$meta}""",
                """{"data":{"90":{"prices":{"USD":"1e999"}}},$meta}""",
                """{"data":{"90":{"prices":{"USD":"lots"}}},$meta}""",
            ).forEach { body ->
                assertFailsWith<PriceException.BadResponse>(body) { Server { body }.source().prices(setOf("90")) }
            }
        }

    @Test
    fun rejectsMalformedCoins(): Unit =
        runBlocking {
            listOf(
                """{"data":[1]}""",
                """{"data":[{"symbol":"BTC","name":"Bitcoin"}]}""",
                """{"data":[{"id":"x9","symbol":"BTC","name":"Bitcoin"}]}""",
                """{"data":[{"id":"90","name":"Bitcoin"}]}""",
                """{"data":[{"id":"90","symbol":" ","name":"Bitcoin"}]}""",
                """{"data":[{"id":"90","symbol":"BTC"}]}""",
                """{"data":[{"id":"90","symbol":"BTC","name":""}]}""",
                """{"data":{}}""",
            ).forEach { body ->
                assertFailsWith<PriceException.BadResponse>(body) { Server { body }.source().coins(0) }
            }
        }

    @Test
    fun connectsAndCloses() {
        CoinLoreSource.connect().close()
    }
}
