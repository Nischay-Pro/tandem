package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.api.client.PriceException
import app.tandemforactual.api.client.PriceSource
import app.tandemforactual.api.client.YahooPriceSource
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.ui.core.session.recoverExpected

/** Opens a price source; only used once the person turns investment prices on. */
internal val LocalPriceSource = staticCompositionLocalOf<() -> PriceSource> { { YahooPriceSource.connect() } }

/** How the last price lookup went. */
internal enum class PriceFetchProblem { UNREACHABLE, BUSY, UNREADABLE }

/** What a price lookup changed and what went wrong. */
internal data class PriceFetchResult(
    val updated: List<Holding>,
    val unknown: List<String>,
    val problem: PriceFetchProblem?,
)

/** Holdings whose name is a ticker and whose price wasn't set today; a price entered by hand today is kept. */
internal fun holdingsDueForPrice(
    holdings: List<Holding>,
    today: String,
): List<Holding> = holdings.filter { YahooPriceSource.isTicker(it.name) && it.pricedOn != today }

/**
 * Looks up each due holding's price, one ticker per request. A busy or unreachable server stops the lookup and keeps
 * the prices already saved.
 */
internal suspend fun fetchHoldingPrices(
    holdings: List<Holding>,
    source: PriceSource,
    accountCurrency: String,
    today: String,
): PriceFetchResult {
    val updated = mutableListOf<Holding>()
    val unknown = mutableListOf<String>()
    for (holding in holdingsDueForPrice(holdings, today)) {
        val problem =
            recoverExpected({ priceHolding(holding, source, accountCurrency, today, updated, unknown) }) { PriceFetchProblem.UNREACHABLE }
        if (problem != null) return PriceFetchResult(updated, unknown, problem)
    }
    return PriceFetchResult(updated, unknown, null)
}

private suspend fun priceHolding(
    holding: Holding,
    source: PriceSource,
    accountCurrency: String,
    today: String,
    updated: MutableList<Holding>,
    unknown: MutableList<String>,
): PriceFetchProblem? =
    try {
        val quote = source.quote(holding.name)
        updated +=
            holding.copy(
                priceMinor = quote.priceMinor,
                currency = quote.currency.takeIf { it != accountCurrency },
                pricedOn = today,
                priceFetched = true,
            )
        null
    } catch (_: PriceException.UnknownSymbol) {
        unknown += holding.name
        null
    } catch (_: PriceException.RateLimited) {
        PriceFetchProblem.BUSY
    } catch (_: PriceException.BadResponse) {
        PriceFetchProblem.UNREADABLE
    } catch (_: PriceException.Unreachable) {
        PriceFetchProblem.UNREACHABLE
    }

/**
 * Lookups already made this run, so leaving and reopening an account doesn't ask the server again, and a busy or
 * unreachable server isn't asked again until the next day.
 */
internal object PriceLookups {
    private val made = mutableSetOf<String>()
    private var pausedOn: String? = null

    /** True the first time [holdings] are due for a lookup [today], unless lookups are paused for today. */
    fun claim(
        holdings: List<Holding>,
        today: String,
    ): Boolean = pausedOn != today && made.add("$today:${holdings.map { it.id }.sorted().joinToString(",")}")

    /** Stops lookups for the rest of [today] after the server was busy or out of reach. */
    fun pause(today: String) {
        pausedOn = today
    }
}
