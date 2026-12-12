package app.tandemforactual.ui.feature.banking

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.session_list_comma

private val CURRENCY_REGIONS =
    mapOf(
        "USD" to Region.US,
        "CAD" to Region.CA,
        "EUR" to Region.EU,
        "GBP" to Region.UK,
        "BRL" to Region.BR,
        "NZD" to Region.NZ,
        "INR" to Region.IN,
        "CZK" to Region.EU,
        "DKK" to Region.EU,
        "HUF" to Region.EU,
        "PLN" to Region.EU,
        "RON" to Region.EU,
        "SEK" to Region.EU,
    )

/** Where the budget's banks most likely are, from its currency; empty when the currency doesn't say. */
internal fun homeBankRegions(currencyCode: String?): Set<Region> =
    setOfNotNull(CURRENCY_REGIONS[currencyCode?.uppercase()]).let { if (it.isEmpty()) it else it + Region.GLOBAL }

/** Providers serving [home], or already linked, first; the rest. Everything is shown when [home] is unknown. */
internal fun splitBankProviders(
    providers: List<BankProvider>,
    home: Set<Region>,
    linkedSources: Set<String>,
): Pair<List<BankProvider>, List<BankProvider>> =
    if (home.isEmpty()) {
        providers to emptyList()
    } else {
        providers.partition { provider -> provider.source in linkedSources || provider.regions.any { it in home } }
    }

/** The regions a provider serves as one heading, such as “United States and Canada”. */
internal fun bankRegionList(names: List<String>): UiText {
    val parts = names.map { it.asUiText() }
    if (parts.size < 2) return parts.firstOrNull() ?: "".asUiText()
    val leading = parts.dropLast(1).reduce { joined, next -> uiText(Res.string.session_list_comma, joined, next) }
    return uiText(Res.string.session_list_and, leading, parts.last())
}
