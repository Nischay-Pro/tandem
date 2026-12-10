package app.tandemforactual.api.client

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CoinCatalogTest {
    private class Pages(
        private val pages: Map<Int, CryptoCoinPage>,
    ) : CryptoPriceSource {
        val asked = mutableListOf<Int>()

        override suspend fun coins(start: Int): CryptoCoinPage {
            asked += start
            return pages[start] ?: throw PriceException.RateLimited()
        }

        override suspend fun search(query: String): List<CryptoCoin> = error("not used")

        override suspend fun prices(ids: Set<String>): CryptoPrices = error("not used")
    }

    private fun coins(
        from: Int,
        count: Int,
    ) = (from until from + count).map { CryptoCoin("$it", "C$it", "Coin $it", it + 1) }

    private val week = 7 * 24 * 60 * 60 * 1000L

    @Test
    fun fetchesTheTopCoinsAPageAtATimeWithAPauseBetweenAndKeepsThemAWeek(): Unit =
        runBlocking {
            var now = 1_000L
            var pauses = 0
            val source =
                Pages(
                    mapOf(
                        0 to CryptoCoinPage(coins(0, 100), 100),
                        100 to CryptoCoinPage(coins(100, 100), 200),
                        200 to CryptoCoinPage(coins(199, 101), 300),
                        300 to CryptoCoinPage(coins(300, 100), 400),
                    ),
                )
            val catalog = CoinCatalog(null, { now }) { pauses++ }
            assertEquals(emptyList(), catalog.saved())
            val list = catalog.fresh(source)
            assertEquals(300, list.size)
            assertEquals(list.map { it.id }.distinct(), list.map { it.id })
            assertEquals(listOf(0, 100, 200), source.asked)
            assertEquals(2, pauses)
            now += week - 1
            assertEquals(list, catalog.fresh(source))
            assertEquals(list, catalog.saved())
            assertEquals(3, source.asked.size)
            now += 1
            catalog.fresh(source)
            assertEquals(6, source.asked.size)
        }

    @Test
    fun stopsAtTheLastPageOrAnEmptyOne(): Unit =
        runBlocking {
            val last = Pages(mapOf(0 to CryptoCoinPage(coins(0, 3), null)))
            assertEquals(coins(0, 3), CoinCatalog(null, { 0L }) {}.fresh(last))
            val empty = Pages(mapOf(0 to CryptoCoinPage(coins(0, 3), 3), 3 to CryptoCoinPage(emptyList(), 3)))
            assertEquals(coins(0, 3), CoinCatalog(null, { 0L }) {}.fresh(empty))
            assertEquals(listOf(0, 3), empty.asked)
        }

    @Test
    fun aFailedFetchKeepsWhatWasSaved(): Unit =
        runBlocking {
            val catalog = CoinCatalog(null, { 0L }) {}
            assertFailsWith<PriceException.RateLimited> { catalog.fresh(Pages(emptyMap())) }
            assertEquals(emptyList(), catalog.saved())
        }

    @Test
    fun keepsTheListInAFileBetweenLaunches(): Unit =
        runBlocking {
            val directory = Files.createTempDirectory("coins")
            val file = directory.resolve("cache/coins.json").toString()
            val source =
                Pages(
                    mapOf(0 to CryptoCoinPage(listOf(CryptoCoin("90", "BTC", "Bitcoin", 1), CryptoCoin("1", "X", "X", null)), null)),
                )
            CoinCatalog(file, { 5L }) {}.fresh(source)
            val reopened = CoinCatalog(file, { 6L }) {}
            assertEquals(listOf(CryptoCoin("90", "BTC", "Bitcoin", 1), CryptoCoin("1", "X", "X", null)), reopened.saved())
            assertEquals(reopened.saved(), reopened.fresh(source))
            assertEquals(1, source.asked.size)
            directory.toFile().deleteRecursively()
        }

    @Test
    fun anUnreadableFileIsIgnoredAndAFailedWriteStillGivesTheList(): Unit =
        runBlocking {
            val directory = Files.createTempDirectory("coins")
            val file = directory.resolve("coins.json")
            listOf(
                "not json",
                """{"savedAt":"x","coins":[]}""",
                """{"savedAt":1,"coins":[1]}""",
            ).forEach {
                Files.writeString(file, it)
                assertEquals(emptyList(), CoinCatalog(file.toString(), { 0L }) {}.saved(), it)
            }
            Files.delete(file)
            Files.createDirectory(file)
            val source = Pages(mapOf(0 to CryptoCoinPage(coins(0, 2), null)))
            assertEquals(coins(0, 2), CoinCatalog(file.toString(), { 0L }) {}.fresh(source))
            assertTrue(Files.isDirectory(file))
            directory.toFile().deleteRecursively()
        }
}
