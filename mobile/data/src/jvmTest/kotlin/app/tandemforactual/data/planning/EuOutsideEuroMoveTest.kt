package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EuOutsideEuroMoveTest {
    private val outsideEuro =
        mapOf(
            Region.CZ to "CZK",
            Region.DK to "DKK",
            Region.HU to "HUF",
            Region.PL to "PLN",
            Region.RO to "RON",
            Region.SE to "SEK",
        )

    private fun currencySteps(
        from: Region?,
        to: Region,
    ) = JurisdictionTimeline.review(from, to, emptySet()).filterIsInstance<RelocationStep.NewCurrency>()

    @Test
    fun aMoveSuggestsTheCountrysOwnCurrency() {
        outsideEuro.forEach { (region, currency) ->
            assertEquals(currency, JurisdictionTimeline.currencyOf(region))
            assertEquals(listOf(RelocationStep.NewCurrency(currency)), currencySteps(Region.DE, region))
        }
        assertEquals(listOf(RelocationStep.NewCurrency("EUR")), currencySteps(Region.PL, Region.NL))
        assertEquals(listOf(RelocationStep.NewCurrency(null)), currencySteps(Region.SE, Region.EU))
    }

    @Test
    fun theyShareTheEusPlansAndPension() {
        outsideEuro.keys.forEach { assertEquals(Region.EU, it.planRegion) }
        assertEquals(Region.DE, Region.DE.planRegion)
        assertEquals(Region.EU, Region.EU.planRegion)
        val steps = JurisdictionTimeline.review(Region.DE, Region.PL, setOf("eu-occupational-pension"))
        assertTrue(steps.none { it is RelocationStep.EmployerPlanEnds })
        assertTrue(RelocationStep.ConsiderPlan("eu-private-pension") in steps)
    }
}
