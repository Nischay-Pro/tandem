package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.AUD_CURRENCY_CODE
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

private val currencyRegions =
    mapOf(
        USD_CURRENCY_CODE to Region.US,
        CAD_CURRENCY_CODE to Region.CA,
        GBP_CURRENCY_CODE to Region.UK,
        EUR_CURRENCY_CODE to Region.EU,
        BRL_CURRENCY_CODE to Region.BR,
        NZD_CURRENCY_CODE to Region.NZ,
        INR_CURRENCY_CODE to Region.IN,
        AUD_CURRENCY_CODE to Region.AU,
        CZK_CURRENCY_CODE to Region.CZ,
        DKK_CURRENCY_CODE to Region.DK,
        HUF_CURRENCY_CODE to Region.HU,
        PLN_CURRENCY_CODE to Region.PL,
        "RON" to Region.RO,
        SEK_CURRENCY_CODE to Region.SE,
    )

/** Where you've lived first, then the budget's currency, leaving out countries already picked. */
internal fun suggestedRegions(
    available: List<Region>,
    lived: List<Region>,
    currencyCode: String,
    picked: List<Region>,
): List<Region> =
    (lived + listOfNotNull(currencyRegions[currencyCode.uppercase()]))
        .map { it.planRegion }
        .distinct()
        .filter { it in available && it !in picked }
        .take(MAX_SUGGESTED)

/** Matches a country by name, short code or one of its accounts, so "rrsp" finds Canada and "pol" or "pl" the European Union. */
internal fun searchRegions(
    available: List<Region>,
    query: String,
    name: (Region) -> String,
): List<Region> {
    val words = query.split(' ').map(::squash).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val codes = Region.entries.map { it.name.lowercase() }.toSet()
    return available.filter { region ->
        val text = squash(name(region) + region.name + RetirementPlans.forRegion(region).joinToString("") { it.displayName })
        val members = Region.entries.filter { it != region && it.planRegion == region }
        words.all { word -> word in text || members.any { matchesMember(it, word, word in codes, name) } }
    }
}

private fun matchesMember(
    country: Region,
    word: String,
    isCode: Boolean,
    name: (Region) -> String,
): Boolean =
    if (isCode) {
        country.name.equals(word, ignoreCase = true)
    } else {
        name(country).split(' ', '-').any { squash(it).startsWith(word) }
    }

private fun squash(text: String): String = normalisedText(text).filter { it.isLetterOrDigit() }

private const val MAX_SUGGESTED = 3
