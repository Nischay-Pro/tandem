package app.tandemforactual.ui

import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.feature.retirement.searchRegions
import app.tandemforactual.ui.feature.retirement.suggestedRegions
import kotlin.test.Test
import kotlin.test.assertEquals

class CountryChoiceTest {
    private val available = listOf(Region.US, Region.CA, Region.IN)
    private val names = mapOf(Region.US to "United States", Region.CA to "Canada", Region.IN to "India")

    @Test
    fun suggestsWhereYouLivedThenTheBudgetCurrencySkippingPickedOnes() {
        assertEquals(listOf(Region.IN, Region.US), suggestedRegions(available, listOf(Region.IN, Region.UK), "usd", emptyList()))
        assertEquals(listOf(Region.US), suggestedRegions(available, listOf(Region.IN), "USD", listOf(Region.IN)))
        assertEquals(emptyList(), suggestedRegions(available, emptyList(), "JPY", emptyList()))
        listOf("CZK", "DKK", "HUF", "PLN", "RON", "SEK").forEach { code ->
            assertEquals(listOf(Region.EU), suggestedRegions(listOf(Region.DE, Region.EU), emptyList(), code.lowercase(), emptyList()))
        }
        assertEquals(listOf(Region.EU), suggestedRegions(listOf(Region.EU), listOf(Region.EU), "DKK", emptyList()))
        assertEquals(listOf(Region.EU, Region.US), suggestedRegions(listOf(Region.US, Region.EU), listOf(Region.PL), "usd", emptyList()))
    }

    @Test
    fun findsCountriesByNameCodeOrAccount() {
        assertEquals(listOf(Region.CA), searchRegions(available, "rrsp", names::getValue))
        assertEquals(listOf(Region.US), searchRegions(available, "401k", names::getValue))
        assertEquals(listOf(Region.IN), searchRegions(available, " ind ", names::getValue))
        assertEquals(emptyList(), searchRegions(available, "japan", names::getValue))
        assertEquals(emptyList(), searchRegions(available, "  ", names::getValue))
    }

    @Test
    fun findsTheEuByTheNameOfACountryUsingItsPlans() {
        val eu = listOf(Region.US, Region.EU)
        val name: (Region) -> String = { it.name.lowercase() + "land" }
        assertEquals(listOf(Region.EU), searchRegions(eu, "plland", name))
        assertEquals(listOf(Region.EU), searchRegions(eu, "seland", name))
        assertEquals(emptyList(), searchRegions(eu, "deland", name))
    }

    @Test
    fun matchesEuMemberCodesExactlyAndTheirNamesByWordPrefix() {
        val names =
            mapOf(
                Region.US to "United States",
                Region.DE to "Germany",
                Region.EU to "European Union",
                Region.CZ to "Czechia",
                Region.DK to "Denmark",
                Region.HU to "Hungary",
                Region.PL to "Poland",
                Region.RO to "Romania",
                Region.SE to "Sweden",
            )
        val name: (Region) -> String = { names[it] ?: it.name }
        val eu = listOf(Region.DE, Region.EU)
        assertEquals(listOf(Region.DE), searchRegions(eu, "de", name))
        assertEquals(listOf(Region.EU), searchRegions(eu, "pl", name))
        assertEquals(listOf(Region.EU), searchRegions(eu, "pol", name))
        assertEquals(listOf(Region.EU), searchRegions(eu, "swe", name))
        assertEquals(listOf(Region.EU), searchRegions(eu, "den", name))
        assertEquals(emptyList(), searchRegions(eu, "land", name))
        assertEquals(listOf(Region.US, Region.DE), searchRegions(listOf(Region.US) + eu, "de", name))
    }
}
