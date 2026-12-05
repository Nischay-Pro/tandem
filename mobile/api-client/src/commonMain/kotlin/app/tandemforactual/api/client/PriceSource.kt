package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** One unit of [symbol] costs [priceMinor] hundredths of [currency], as last traded at [tradedAtEpochSeconds]. */
data class PriceQuote(
    val symbol: String,
    val priceMinor: Long,
    val currency: String,
    val tradedAtEpochSeconds: Long,
)

/** Latest market prices for tickers. Only the ticker is sent. */
interface PriceSource {
    suspend fun quote(symbol: String): PriceQuote
}

sealed class PriceException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Unreachable(
        cause: Throwable? = null,
    ) : PriceException("Couldn’t reach the price server. Check your connection and try again.", cause)

    class RateLimited : PriceException("The price server is busy. Try again later.")

    class UnknownSymbol : PriceException("The price server doesn’t know this ticker.")

    class BadResponse : PriceException("The price server sent a response Tandem couldn’t read.")
}

/** Delayed quotes from Yahoo Finance's public chart endpoint, which needs no key, cookie or crumb. One ticker per request, never retried. */
class YahooPriceSource private constructor(
    private val http: HttpClient,
    private val root: String,
    @Suppress("UNUSED_PARAMETER") configured: Unit,
) : PriceSource,
    AutoCloseable {
    constructor(http: HttpClient, baseUrl: String = DEFAULT_URL) : this(http.config { limits() }, baseUrl.trimEnd('/'), Unit)

    override fun close() = http.close()

    override suspend fun quote(symbol: String): PriceQuote {
        val ticker = symbol.trim().uppercase()
        if (!isTicker(ticker)) throw PriceException.UnknownSymbol()
        val (status, text) =
            try {
                http
                    .get("$root/v8/finance/chart/${ticker.encodeURLPathPart()}") {
                        parameter("range", "1d")
                        parameter("interval", "1d")
                    }.let { it.status to it.bodyAsText() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw PriceException.Unreachable(error)
            }
        when {
            status == HttpStatusCode.TooManyRequests -> throw PriceException.RateLimited()
            status == HttpStatusCode.NotFound -> throw PriceException.UnknownSymbol()
            status.value >= 500 -> throw PriceException.Unreachable()
            !status.isSuccess() -> throw PriceException.BadResponse()
        }
        return parse(ticker, text)
    }

    private fun parse(
        ticker: String,
        text: String,
    ): PriceQuote {
        val chart = (runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.get("chart") as? JsonObject
        val results = chart?.get("result") as? JsonArray ?: throw PriceException.BadResponse()
        val meta = (results.firstOrNull() as? JsonObject)?.get("meta") as? JsonObject ?: throw PriceException.UnknownSymbol()
        val price = (meta["regularMarketPrice"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        val time = (meta["regularMarketTime"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
        val quoted = (meta["currency"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (price == null || !price.isFinite() || price <= 0 || time == null || time < 0 || quoted == null) {
            throw PriceException.BadResponse()
        }
        val (currency, divisor) = SUBUNITS[quoted] ?: (quoted.uppercase() to 1.0)
        if (!CURRENCY.matches(currency)) throw PriceException.BadResponse()
        val minor = (price / divisor * HUNDREDTHS).roundToLong()
        if (minor <= 0) throw PriceException.BadResponse()
        return PriceQuote(ticker, minor, currency, time)
    }

    companion object {
        const val DEFAULT_URL = "https://query2.finance.yahoo.com"
        private const val TIMEOUT_MILLIS = 10_000L
        private const val HUNDREDTHS = 100.0
        private val TICKER = Regex("^[A-Z0-9^][A-Z0-9.=^-]{0,19}$")
        private val CURRENCY = Regex("^[A-Z]{3}$")

        /** Exchanges that quote in a currency's hundredth part, such as London in pence. */
        private val SUBUNITS =
            mapOf(
                "GBp" to ("GBP" to 100.0),
                "GBX" to ("GBP" to 100.0),
                "ZAc" to ("ZAR" to 100.0),
                "ILA" to ("ILS" to 100.0),
            )

        /** Whether [symbol] looks like a ticker this source can look up, rather than a fund's name. */
        fun isTicker(symbol: String): Boolean = TICKER.matches(symbol.trim().uppercase())

        /** A source using the platform's HTTP engine. */
        fun connect() = YahooPriceSource(HttpClient { limits() }, DEFAULT_URL.trimEnd('/'), Unit)

        private fun HttpClientConfig<*>.limits() {
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
            }
        }
    }
}
