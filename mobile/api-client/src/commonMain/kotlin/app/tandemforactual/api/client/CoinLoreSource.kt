package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A coin CoinLore lists; [id] is CoinLore's own id and [rank] its place by market value. */
data class CryptoCoin(
    val id: String,
    val symbol: String,
    val name: String,
    val rank: Int?,
)

/** One page of coins by rank; [nextStart] is where the next page starts, or null after the last one. */
data class CryptoCoinPage(
    val coins: List<CryptoCoin>,
    val nextStart: Int?,
)

/** US dollar prices as exact decimals by coin id, as of [syncedAtEpochMillis]; [missing] holds ids the server doesn't know. */
data class CryptoPrices(
    val usd: Map<String, String>,
    val syncedAtEpochMillis: Long,
    val missing: Set<String>,
)

/** Coin lists and prices. Only coin ids and search text are sent. */
interface CryptoPriceSource {
    suspend fun coins(start: Int): CryptoCoinPage

    suspend fun search(query: String): List<CryptoCoin>

    /** Up to [CoinLoreSource.MAX_IDS] coins at once. */
    suspend fun prices(ids: Set<String>): CryptoPrices
}

/** CoinLore's free public API, which needs no key. Each call is one request and is never retried. */
class CoinLoreSource private constructor(
    private val http: HttpClient,
    @Suppress("UNUSED_PARAMETER") configured: Unit,
) : CryptoPriceSource,
    AutoCloseable {
    constructor(http: HttpClient) : this(http.config { limits() }, Unit)

    override fun close() = http.close()

    override suspend fun coins(start: Int): CryptoCoinPage {
        require(start >= 0) { "start must not be negative" }
        val body = request("tickers/", "start" to start.toString(), "limit" to MAX_IDS.toString())
        val coins = body["data"] as? JsonArray ?: throw PriceException.BadResponse()
        val next = ((body["meta"] as? JsonObject)?.get("next_start") as? JsonPrimitive)?.takeIf { !it.isString }
        return CryptoCoinPage(coins.map(::coin), next?.intOrNull)
    }

    override suspend fun search(query: String): List<CryptoCoin> {
        val text = query.trim().take(MAX_QUERY)
        if (text.isEmpty()) return emptyList()
        val coins = request("search/", "q" to text)["data"] as? JsonArray ?: throw PriceException.BadResponse()
        return coins.map(::coin)
    }

    override suspend fun prices(ids: Set<String>): CryptoPrices {
        require(ids.size in 1..MAX_IDS) { "Ask for 1 to $MAX_IDS coins at once" }
        if (ids.any { !COIN_ID.matches(it) }) throw PriceException.UnknownSymbol()
        val body = request("price/", "ids" to ids.sorted().joinToString(","), "vs" to "usd")
        val data = body["data"] as? JsonObject
        val synced = ((body["meta"] as? JsonObject)?.get("synced_at") as? JsonPrimitive)?.takeIf { it.isString }?.content
        val syncedAt = synced?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
        if (data == null || syncedAt == null) throw PriceException.BadResponse()
        val usd = usdPrices(data, ids)
        return CryptoPrices(usd, syncedAt, ids - usd.keys)
    }

    private fun usdPrices(
        data: JsonObject,
        ids: Set<String>,
    ): Map<String, String> =
        data.entries.associate { (id, entry) ->
            val price = (((entry as? JsonObject)?.get("prices") as? JsonObject)?.get("USD") as? JsonPrimitive)?.content
            if (id !in ids || price == null || !isPositiveDecimal(price)) throw PriceException.BadResponse()
            id to price
        }

    private suspend fun request(
        path: String,
        vararg parameters: Pair<String, String>,
    ): JsonObject {
        val (status, text) = fetch(path, parameters)
        statusFailure(status)?.let { throw it }
        return runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: throw PriceException.BadResponse()
    }

    private suspend fun fetch(
        path: String,
        parameters: Array<out Pair<String, String>>,
    ): Pair<HttpStatusCode, String> =
        runCatching {
            http
                .get("$DEFAULT_URL/$path") { parameters.forEach { (name, value) -> parameter(name, value) } }
                .let { it.status to it.bodyAsText() }
        }.getOrElse { error ->
            if (error is CancellationException || error !is Exception) throw error
            throw PriceException.Unreachable(error)
        }

    private fun statusFailure(status: HttpStatusCode): PriceException? =
        when {
            status == HttpStatusCode.TooManyRequests -> PriceException.RateLimited()
            status == HttpStatusCode.NotFound -> PriceException.UnknownSymbol()
            status.value >= SERVER_ERROR -> PriceException.Unreachable()
            !status.isSuccess() -> PriceException.BadResponse()
            else -> null
        }

    private fun coin(element: JsonElement): CryptoCoin {
        val row = element as? JsonObject ?: throw PriceException.BadResponse()
        val id = row.text("id")?.takeIf(COIN_ID::matches)
        val symbol = row.text("symbol")
        val name = row.text("name")
        if (id == null || symbol.isNullOrBlank() || name.isNullOrBlank()) throw PriceException.BadResponse()
        val rank = (row["rank"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        return CryptoCoin(id, symbol.trim(), name.trim(), rank)
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    companion object {
        const val DEFAULT_URL = "https://api.coinlore.net/api/v2"

        /** The most coins one price request or coin page holds. */
        const val MAX_IDS = 100
        private const val MAX_QUERY = 40
        private const val TIMEOUT_MILLIS = 15_000L
        private val COIN_ID = Regex("^[0-9]{1,12}$")
        private val DECIMAL = Regex("""^\d+(\.\d+)?([eE][+-]?\d+)?$""")

        private fun isPositiveDecimal(text: String): Boolean = DECIMAL.matches(text) && text.toDouble().let { it > 0.0 && it.isFinite() }

        /** A source using the platform's HTTP engine. */
        fun connect() = CoinLoreSource(HttpClient { limits() }, Unit)

        private fun HttpClientConfig<*>.limits() {
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
            }
        }
    }
}

private const val SERVER_ERROR = 500
