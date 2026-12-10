@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.tandemforactual.api.client.ExchangeRateException
import app.tandemforactual.api.client.ExchangeRateSource
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.exchangeRate
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.ui.core.format.parseIsoDate
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.session.planning.LocalExchangeRateSource
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CancellationException

/** What finding a rate may use: whether fetching is on and the device online, the rate server, and the rates saved in Tandem. */
internal class RateLookupContext(
    val fetching: ExchangeRateFetching,
    val offline: Boolean,
    val openSource: (String) -> ExchangeRateSource,
    val savedRates: List<ExchangeRate>,
    val today: String,
)

/**
 * Finds the rate for the transaction's day: fetched when fetching is on and the device online, otherwise the rate saved
 * in Tandem for that day, if any. A rate the person typed, or the one kept with the transaction, is never replaced.
 */
internal suspend fun ForeignAmountEntry.findRate(
    state: AppState,
    account: TransactionCurrency,
    context: RateLookupContext,
) {
    val foreign = foreignTo(account) ?: return
    val date = state.transactionDate.takeIf { parseIsoDate(it) != null } ?: context.today
    val key = rateKeyFor(foreign, account.code, date)
    if (personChoseRate()) {
        if (rateKey != key) forgetFoundRate()
        return
    }
    if (origin == RateOrigin.FETCHED && rateKey == key) return
    if (!context.fetching.enabled || context.offline) {
        lookup = if (context.fetching.enabled) RateLookup.OFFLINE else RateLookup.OFF
        useSavedRate(foreign, account, date, key, context.savedRates)
    } else {
        lookup = RateLookup.LOADING
        try {
            val (rate, day) = fetchRate(context.openSource(context.fetching.server), foreign, account.code, date, context.today)
            lookup = RateLookup.IDLE
            useRate(rate, RateOrigin.FETCHED, key, day)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            lookup = RateLookup.FAILED
            useSavedRate(foreign, account, date, key, context.savedRates)
        }
    }
    if (lookup != RateLookup.IDLE && exchangeRate(rateText) == null) rateRequested = true
    if (!personChoseRate()) applyTo(state, account)
}

/** One [from] in [to] on [date], or the latest rate for today and later, with the day it's from. */
internal suspend fun fetchRate(
    source: ExchangeRateSource,
    from: String,
    to: String,
    date: String,
    today: String,
): Pair<String, String> {
    try {
        val day =
            if (date >= today) {
                source.latest(from, setOf(to))
            } else {
                source.range(from, setOf(to), weekBefore(date), date).lastOrNull { to in it.rates }
                    ?: throw ExchangeRateException.UnknownCurrency()
            }
        val rate = day.rates[to]?.let(::exchangeRate) ?: throw ExchangeRateException.BadResponse()
        return rate to day.date
    } finally {
        (source as? AutoCloseable)?.close()
    }
}

/** Looks the rate up whenever the currency, account or day changes, or the person asks; never while fetching is off. */
@Composable
internal fun ForeignRateLookupEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    entry: ForeignAmountEntry,
    account: TransactionCurrency,
) {
    val foreign = entry.foreignTo(account)
    val online by DeviceConnectivity.online.collectAsState()
    val openSource = LocalExchangeRateSource.current
    val fetching = state.exchangeRateFetching
    val saved = mobileSession.planning.exchangeRates
    LaunchedEffect(foreign, account, state.transactionDate, fetching.enabled, fetching.server, online, entry.lookupRequests) {
        entry.findRate(state, account, RateLookupContext(fetching, online == false, openSource, saved, platformTodayIsoDate()))
    }
}

private fun ForeignAmountEntry.personChoseRate(): Boolean =
    origin == RateOrigin.TYPED || origin == RateOrigin.CHARGED || origin == RateOrigin.KEPT

private fun ForeignAmountEntry.useSavedRate(
    foreign: String,
    account: TransactionCurrency,
    date: String,
    key: String,
    saved: List<ExchangeRate>,
) {
    val stored = rateBetween(foreign, account.code, saved, onOrBefore = date) ?: return
    val rate = exchangeRate(stored.rate) ?: return
    useRate(rate, RateOrigin.SAVED, key, stored.asOf)
}

private fun weekBefore(date: String): String = (1..7).fold(date) { day, _ -> previousIsoDate(day) ?: day }
