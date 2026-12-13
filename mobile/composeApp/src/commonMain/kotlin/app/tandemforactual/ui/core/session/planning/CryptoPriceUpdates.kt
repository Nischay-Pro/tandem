package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.api.client.CoinCatalog
import app.tandemforactual.api.client.CoinLoreSource
import app.tandemforactual.api.client.CryptoPriceSource
import app.tandemforactual.api.client.CryptoPrices
import app.tandemforactual.api.client.PriceException
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.session.recoverExpected
import kotlin.time.Clock
import kotlinx.coroutines.delay

/**
 * Crypto prices from CoinLore: how to reach it, the kept coin list, and when it may be asked again. CoinLore asks for
 * about one request a second at most and its prices change every few minutes, so lookups are spaced well apart.
 */
class CryptoMarket(
    internal val open: () -> CryptoPriceSource,
    internal val catalog: CoinCatalog,
    internal val now: () -> Long,
) {
    private var nextLookupAt = 0L

    /** True when a price lookup may start now; it then holds off the next one for a minute. */
    internal fun claim(): Boolean {
        val at = now()
        if (at < nextLookupAt) return false
        nextLookupAt = at + RETRY_MILLIS
        return true
    }

    /** Holds off lookups for a while after CoinLore was busy or out of reach. */
    internal fun pause() {
        nextLookupAt = now() + PAUSE_MILLIS
    }

    internal companion object {
        const val RETRY_MILLIS = MILLIS_PER_MINUTE
        const val PAUSE_MILLIS = 15 * MILLIS_PER_MINUTE

        /** A price older than this is looked up again. */
        const val FRESH_MILLIS = 10 * MILLIS_PER_MINUTE
        const val SPACING_MILLIS = 1_100L
    }
}

/** CoinLore with the coin list kept in [coinListFile], or in memory only when it is null. */
fun cryptoMarket(coinListFile: String?): CryptoMarket {
    val now = { Clock.System.now().toEpochMilliseconds() }
    return CryptoMarket({ CoinLoreSource.connect() }, CoinCatalog(coinListFile, now) { delay(CryptoMarket.SPACING_MILLIS) }, now)
}

/** Crypto prices for the app, set by the platform when it has somewhere to keep the coin list. */
val LocalCryptoMarket = staticCompositionLocalOf { cryptoMarket(null) }

/** How the last price lookup went. */
internal enum class CryptoPriceProblem { UNREACHABLE, BUSY, UNREADABLE }

/** What a price lookup changed, the coins CoinLore doesn't know, and what went wrong. */
internal data class CryptoPriceResult(
    val updated: List<CryptoHolding>,
    val unknown: List<String>,
    val problem: CryptoPriceProblem?,
)

/** Holdings picked from CoinLore's list whose last price is missing or older than ten minutes. */
internal fun cryptoDueForPrice(
    holdings: List<CryptoHolding>,
    nowMillis: Long,
): List<CryptoHolding> =
    holdings.filter { it.coinId.isNotBlank() && nowMillis - (it.pricedAtEpochMillis ?: 0L) >= CryptoMarket.FRESH_MILLIS }

/**
 * Looks up the prices of [holdings], up to a hundred coins per request with [pause] between requests. A problem stops
 * the lookup and keeps the prices already saved.
 */
internal suspend fun fetchCryptoPrices(
    holdings: List<CryptoHolding>,
    source: CryptoPriceSource,
    pause: suspend () -> Unit,
): CryptoPriceResult {
    val updated = mutableListOf<CryptoHolding>()
    val unknown = mutableListOf<String>()
    var problem: CryptoPriceProblem? = null
    val batches =
        holdings
            .map { it.coinId }
            .distinct()
            .chunked(CoinLoreSource.MAX_IDS)
    for ((index, ids) in batches.withIndex()) {
        if (index > 0) pause()
        val lookup = lookUpPrices(source, ids.toSet())
        problem = lookup.problem
        if (problem != null) break
        holdings.filter { it.coinId in ids }.forEach { holding ->
            val price = lookup.prices?.usd?.get(holding.coinId)
            if (lookup.prices == null || price == null) {
                unknown += holding.symbol
            } else {
                updated += holding.copy(priceUsd = price, pricedAtEpochMillis = lookup.prices.syncedAtEpochMillis)
            }
        }
    }
    return CryptoPriceResult(updated, if (problem == null) unknown.distinct() else unknown, problem)
}

private class PriceLookup(
    val prices: CryptoPrices?,
    val problem: CryptoPriceProblem?,
)

private suspend fun lookUpPrices(
    source: CryptoPriceSource,
    ids: Set<String>,
): PriceLookup = recoverExpected({ lookUpOrExplain(source, ids) }) { PriceLookup(null, CryptoPriceProblem.UNREACHABLE) }

private suspend fun lookUpOrExplain(
    source: CryptoPriceSource,
    ids: Set<String>,
): PriceLookup =
    try {
        PriceLookup(source.prices(ids), null)
    } catch (error: PriceException) {
        when (error) {
            is PriceException.UnknownSymbol -> PriceLookup(null, null)
            is PriceException.RateLimited -> PriceLookup(null, CryptoPriceProblem.BUSY)
            is PriceException.BadResponse -> PriceLookup(null, CryptoPriceProblem.UNREADABLE)
            is PriceException.Unreachable -> PriceLookup(null, CryptoPriceProblem.UNREACHABLE)
        }
    }
