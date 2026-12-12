package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.RetirementPlans

private val currencyRegions =
    mapOf(
        "USD" to Region.US,
        "CAD" to Region.CA,
        "GBP" to Region.UK,
        "EUR" to Region.EU,
        "BRL" to Region.BR,
        "NZD" to Region.NZ,
        "INR" to Region.IN,
        "AUD" to Region.AU,
        "CZK" to Region.CZ,
        "DKK" to Region.DK,
        "HUF" to Region.HU,
        "PLN" to Region.PL,
        "RON" to Region.RO,
        "SEK" to Region.SE,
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

private fun squash(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

private const val MAX_SUGGESTED = 3
