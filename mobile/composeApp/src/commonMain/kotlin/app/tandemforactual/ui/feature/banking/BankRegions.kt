package app.tandemforactual.ui.feature.banking

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.ui.core.BRL_CURRENCY_CODE
import app.tandemforactual.ui.core.CAD_CURRENCY_CODE
import app.tandemforactual.ui.core.CZK_CURRENCY_CODE
import app.tandemforactual.ui.core.DKK_CURRENCY_CODE
import app.tandemforactual.ui.core.EUR_CURRENCY_CODE
import app.tandemforactual.ui.core.GBP_CURRENCY_CODE
import app.tandemforactual.ui.core.HUF_CURRENCY_CODE
import app.tandemforactual.ui.core.INR_CURRENCY_CODE
import app.tandemforactual.ui.core.NZD_CURRENCY_CODE
import app.tandemforactual.ui.core.PLN_CURRENCY_CODE
import app.tandemforactual.ui.core.SEK_CURRENCY_CODE
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.session_list_comma

private val CURRENCY_REGIONS =
    mapOf(
        USD_CURRENCY_CODE to Region.US,
        CAD_CURRENCY_CODE to Region.CA,
        EUR_CURRENCY_CODE to Region.EU,
        GBP_CURRENCY_CODE to Region.UK,
        BRL_CURRENCY_CODE to Region.BR,
        NZD_CURRENCY_CODE to Region.NZ,
        INR_CURRENCY_CODE to Region.IN,
        CZK_CURRENCY_CODE to Region.EU,
        DKK_CURRENCY_CODE to Region.EU,
        HUF_CURRENCY_CODE to Region.EU,
        PLN_CURRENCY_CODE to Region.EU,
        "RON" to Region.EU,
        SEK_CURRENCY_CODE to Region.EU,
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
