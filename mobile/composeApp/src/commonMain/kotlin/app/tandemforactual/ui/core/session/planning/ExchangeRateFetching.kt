package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.api.client.ExchangeRateDay
import app.tandemforactual.api.client.ExchangeRateException
import app.tandemforactual.api.client.ExchangeRateSource
import app.tandemforactual.api.client.FrankfurterRateSource
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.accountCurrencies
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.data.planning.deleteExchangeRate
import app.tandemforactual.data.planning.exchangeRates
import app.tandemforactual.data.planning.fetchedRateChanges
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.RATE_LIMITED_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_fx_bad_response
import app.tandemforactual.ui.generated.resources.session_fx_invalid_address
import app.tandemforactual.ui.generated.resources.session_fx_name_frankfurter
import app.tandemforactual.ui.generated.resources.session_fx_name_server
import app.tandemforactual.ui.generated.resources.session_fx_rate_limited
import app.tandemforactual.ui.generated.resources.session_fx_save_failed
import app.tandemforactual.ui.generated.resources.session_fx_subject_server
import app.tandemforactual.ui.generated.resources.session_fx_unknown_currency
import app.tandemforactual.ui.generated.resources.session_fx_unreachable
import kotlinx.coroutines.flow.first

/** Opens an exchange-rate source at a server address; blank means Frankfurter’s public server. */
internal val LocalExchangeRateSource = staticCompositionLocalOf<(String) -> ExchangeRateSource> { { FrankfurterRateSource.connect(it) } }

/** Whether Tandem fetches exchange rates, from which server, and how the last attempt went. Saved with the app's settings. */
data class ExchangeRateFetching(
    val enabled: Boolean = false,
    val server: String = "",
    val checked: String = "",
    val fetchedOn: String = "",
    /** Why the last fetch failed, as a short code, or empty when it worked. */
    val error: String = "",
) {
    fun toPreferences(): Map<String, String> =
        mapOf(ENABLED to enabled.toString(), SERVER to server, CHECKED to checked, FETCHED_ON to fetchedOn, ERROR to error)

    /**
     * Fetches the rates for [budgetId] unless that already happened under [key]. A failure keeps the stored rates and
     * is reported in plain words; one that may pass soon leaves [key] unchecked so the next sync tries again.
     */
    internal suspend fun update(
        planning: PlanningController,
        budgetId: String,
        budgetCurrency: String,
        source: (String) -> ExchangeRateSource,
        today: String,
        historyStart: String?,
        key: String,
    ): ExchangeRateFetching {
        if (!enabled || checked == key) return this
        return try {
            recoverExpected(
                {
                    val rates = source(server)
                    try {
                        planning.fetchExchangeRates(budgetId, budgetCurrency, rates, today, historyStart)
                    } finally {
                        (rates as? AutoCloseable)?.close()
                    }
                    copy(checked = key, fetchedOn = today, error = "")
                },
            ) { failed(it, key) }
        } catch (error: ExchangeRateException) {
            failed(error, key)
        }
    }

    private fun failed(
        error: Exception,
        key: String,
    ): ExchangeRateFetching {
        val transient = error is ExchangeRateException.Unreachable || error is ExchangeRateException.RateLimited
        return copy(checked = if (transient) checked else key, error = failureCode(error))
    }

    /** What went wrong with the last fetch, in plain words, or null when it worked. */
    internal fun errorMessage(): UiText? {
        val custom = server.isNotBlank()
        val name = uiText(if (custom) Res.string.session_fx_name_server else Res.string.session_fx_name_frankfurter)
        val subject = uiText(if (custom) Res.string.session_fx_subject_server else Res.string.session_fx_name_frankfurter)
        return when (error) {
            "" -> null
            UNREACHABLE -> uiText(Res.string.session_fx_unreachable, name)
            RATE_LIMITED -> uiText(Res.string.session_fx_rate_limited, subject)
            UNKNOWN_CURRENCY -> uiText(Res.string.session_fx_unknown_currency, subject)
            INVALID_ADDRESS -> uiText(Res.string.session_fx_invalid_address)
            BAD_RESPONSE -> uiText(Res.string.session_fx_bad_response, subject)
            else -> uiText(Res.string.session_fx_save_failed)
        }
    }

    companion object {
        const val ENABLED = "exchangeRatesEnabled"
        const val SERVER = "exchangeRatesServer"
        const val CHECKED = "exchangeRatesChecked"
        const val FETCHED_ON = "exchangeRatesFetchedOn"
        const val ERROR = "exchangeRatesError"
        const val SOURCE = "frankfurter"
        private const val UNREACHABLE = "unreachable"
        private const val RATE_LIMITED = RATE_LIMITED_ERROR_CODE
        private const val UNKNOWN_CURRENCY = "unknown_currency"
        private const val INVALID_ADDRESS = "invalid_address"
        private const val BAD_RESPONSE = "bad_response"
        private const val SAVE_FAILED = "save_failed"

        private fun failureCode(error: Exception): String =
            when (error) {
                is ExchangeRateException.Unreachable -> UNREACHABLE
                is ExchangeRateException.RateLimited -> RATE_LIMITED
                is ExchangeRateException.UnknownCurrency -> UNKNOWN_CURRENCY
                is ExchangeRateException.InvalidAddress -> INVALID_ADDRESS
                is ExchangeRateException.BadResponse -> BAD_RESPONSE
                else -> SAVE_FAILED
            }

        fun from(preferences: Map<String, String>) =
            ExchangeRateFetching(
                enabled = preferences[ENABLED]?.toBooleanStrictOrNull() ?: false,
                server = preferences[SERVER].orEmpty(),
                checked = preferences[CHECKED].orEmpty(),
                fetchedOn = preferences[FETCHED_ON].orEmpty(),
                error = preferences[ERROR].orEmpty(),
            )
    }
}

/**
 * Fetches today's rates from the budget's currency to each account currency and, for crypto holdings, to US dollars,
 * and the budget's history for a currency with no fetched rates yet. Only month-ends and the newest rate are kept, and
 * a rate entered by hand is never replaced. Nothing is fetched while the budget is read-only.
 */
internal suspend fun PlanningController.fetchExchangeRates(
    budgetId: String,
    budgetCurrency: String,
    source: ExchangeRateSource,
    today: String,
    historyStart: String?,
) {
    if (writeLock.reasonFor(budgetId) != null) return
    val store = planningStore(budgetId) ?: return
    val foreign = foreignCurrenciesFor(store, budgetCurrency)
    if (foreign.isEmpty()) return
    val stored = store.exchangeRates().first()
    val unfetched = foreign.filter { code -> stored.none { it.fetched && it.from == budgetCurrency && it.to == code } }.toSet()
    val history =
        if (unfetched.isNotEmpty() && historyStart != null && historyStart < today) {
            fetchPerCurrencyFallback(unfetched) { codes -> source.range(budgetCurrency, codes, historyStart, today) }
        } else {
            emptyList()
        }
    val latest = fetchPerCurrencyFallback(foreign) { codes -> listOf(source.latest(budgetCurrency, codes)) }
    if (history.isEmpty() && latest.isEmpty()) throw ExchangeRateException.UnknownCurrency()
    val changes = fetchedRateChanges((history + latest).flatMap { it.toRates() }, stored)
    changes.remove.forEach { store.deleteExchangeRate(it) }
    changes.save.forEach { store.save(it) }
}

private suspend fun foreignCurrenciesFor(
    store: app.tandemforactual.data.planning.PlanningStore,
    budgetCurrency: String,
): Set<String> {
    val crypto = if (store.cryptoHoldings().first().isEmpty()) emptyList() else listOf(CryptoMath.USD)
    return (store.accountCurrencies().first().map { it.currency } + crypto)
        .filter { it.isNotBlank() && it != budgetCurrency }
        .toSet()
}

private suspend fun <T> fetchPerCurrencyFallback(
    currencies: Set<String>,
    request: suspend (Set<String>) -> List<T>,
): List<T> =
    try {
        request(currencies)
    } catch (_: ExchangeRateException.UnknownCurrency) {
        if (currencies.size <= 1) return emptyList()
        currencies.flatMap { code ->
            try {
                request(setOf(code))
            } catch (_: ExchangeRateException.UnknownCurrency) {
                emptyList()
            }
        }
    }

private fun ExchangeRateDay.toRates() =
    rates.map { (code, rate) -> ExchangeRate(base, code, rate, date, source = ExchangeRateFetching.SOURCE) }
