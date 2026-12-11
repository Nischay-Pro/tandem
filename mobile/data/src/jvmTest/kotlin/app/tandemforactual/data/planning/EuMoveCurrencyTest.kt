package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EuMoveCurrencyTest {
    private fun currencySteps(
        from: Region?,
        to: Region,
    ) = JurisdictionTimeline.review(from, to, emptySet()).filterIsInstance<RelocationStep.NewCurrency>()

    @Test
    fun anotherEuCountryNamesNoCurrency() {
        assertNull(JurisdictionTimeline.currencyOf(Region.EU))
        assertEquals(listOf(RelocationStep.NewCurrency(null)), currencySteps(Region.US, Region.EU))
        assertEquals(listOf(RelocationStep.NewCurrency(null)), currencySteps(Region.DE, Region.EU))
        assertEquals(listOf(RelocationStep.NewCurrency(null)), currencySteps(null, Region.EU))
    }

    @Test
    fun euroCountriesKeepTheEuro() {
        assertEquals(listOf(RelocationStep.NewCurrency("EUR")), currencySteps(Region.EU, Region.DE))
        assertEquals(emptyList(), currencySteps(Region.DE, Region.NL))
    }
}
