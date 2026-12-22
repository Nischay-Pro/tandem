package app.tandemforactual.api.client

import app.tandemforactual.data.json.longOrNull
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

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

/**
 * Delayed quotes from Yahoo Finance's public chart endpoint, which needs no key, cookie or crumb.
 * One ticker per request, never retried.
 */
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
        val (status, text) = fetch(ticker)
        statusFailure(status)?.let { throw it }
        return parse(ticker, text)
    }

    private suspend fun fetch(ticker: String): Pair<HttpStatusCode, String> =
        requestWork(PriceException::Unreachable) {
            http
                .get("$root/v8/finance/chart/${ticker.encodeURLPathPart()}") {
                    parameter("range", "1d")
                    parameter("interval", "1d")
                }.let { it.status to it.bodyAsText() }
        }

    private fun statusFailure(status: HttpStatusCode): PriceException? =
        when {
            status == HttpStatusCode.TooManyRequests -> PriceException.RateLimited()
            status == HttpStatusCode.NotFound -> PriceException.UnknownSymbol()
            status.value >= HttpStatusCode.InternalServerError.value -> PriceException.Unreachable()
            !status.isSuccess() -> PriceException.BadResponse()
            else -> null
        }

    private fun parse(
        ticker: String,
        text: String,
    ): PriceQuote {
        val meta = quoteMeta(text)
        val price =
            (meta["regularMarketPrice"] as? JsonPrimitive)
                ?.takeIf { !it.isString }
                ?.doubleOrNull
                ?.takeIf { it.isFinite() && it > 0 }
        val time = (meta["regularMarketTime"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it >= 0 }
        val quoted = (meta["currency"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (price == null || time == null || quoted == null) throw PriceException.BadResponse()
        val (currency, divisor) = SUBUNITS[quoted] ?: (quoted.uppercase() to 1.0)
        val minor = (price / divisor * HUNDREDTHS).roundToLong()
        if (!CURRENCY.matches(currency) || minor <= 0) throw PriceException.BadResponse()
        return PriceQuote(ticker, minor, currency, time)
    }

    private fun quoteMeta(text: String): JsonObject {
        val chart = (runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.get("chart") as? JsonObject
        val results = chart?.get("result") as? JsonArray ?: throw PriceException.BadResponse()
        return (results.firstOrNull() as? JsonObject)?.get("meta") as? JsonObject ?: throw PriceException.UnknownSymbol()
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

private val DECIMAL = Regex("""^\d+(\.\d+)?([eE][+-]?\d+)?$""")

internal fun isPositiveDecimal(text: String): Boolean = DECIMAL.matches(text) && text.toDouble().let { it > 0.0 && it.isFinite() }
