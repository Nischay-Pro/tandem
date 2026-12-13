package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.api.client.ExchangeRateSource
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching

/** What finding a rate may use: whether fetching is on and the device online, the rate server, and the rates saved in Tandem. */
internal class RateLookupContext(
    val fetching: ExchangeRateFetching,
    val offline: Boolean,
    val openSource: (String) -> ExchangeRateSource,
    val savedRates: List<ExchangeRate>,
    val today: String,
)
