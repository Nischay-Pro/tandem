package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        val steps = JurisdictionTimeline.review(null, Region.PL, setOf("eu-occupational-pension", "eu-private-pension"))
        assertTrue(steps.none { it is RelocationStep.EmployerPlanEnds || it is RelocationStep.ReviewContributions })
        assertTrue(steps.none { it is RelocationStep.ConsiderPlan })
        assertTrue(RelocationStep.ConsiderPlan("eu-private-pension") in JurisdictionTimeline.review(Region.DE, Region.SE, emptySet()))
    }

    @Test
    fun anEmployerPensionEndsWhenYouMoveToAnotherEuCountry() {
        val held = setOf("eu-occupational-pension", "eu-private-pension")
        listOf(Region.PL to Region.SE, Region.EU to Region.RO, Region.DE to Region.PL).forEach { (from, to) ->
            val steps = JurisdictionTimeline.review(from, to, held)
            assertTrue(RelocationStep.EmployerPlanEnds("eu-occupational-pension") in steps)
            assertTrue(steps.none { it is RelocationStep.ReviewContributions })
        }
        assertTrue(JurisdictionTimeline.review(Region.SE, Region.SE, held).none { it is RelocationStep.EmployerPlanEnds })
        assertTrue(JurisdictionTimeline.review(Region.CA, Region.US, setOf("us-401k")).none { it is RelocationStep.EmployerPlanEnds })
        listOf(Region.EU, Region.PL).forEach { to ->
            val fromOutside = JurisdictionTimeline.review(Region.US, to, held)
            assertTrue(fromOutside.none { it is RelocationStep.EmployerPlanEnds || it is RelocationStep.ReviewContributions })
        }
    }

    @Test
    fun euMembersAreTheEuAndItsCountries() {
        listOf(Region.EU, Region.DE, Region.NL, Region.PL, Region.SE).forEach { assertTrue(it.isEuMember) }
        listOf(Region.US, Region.UK, Region.GLOBAL).forEach { assertFalse(it.isEuMember) }
    }

    @Test
    fun livingThereCountsAsTheEuForPlansAndSettings() {
        val periods =
            listOf(
                JurisdictionPeriod("a", PeriodKind.RESIDENCE, Region.PL, "2024-01"),
                JurisdictionPeriod("b", PeriodKind.RESIDENCE, Region.EU, "2024-01"),
                JurisdictionPeriod("c", PeriodKind.RESIDENCE, Region.DE, "2020-01", "2023-12"),
            )
        assertEquals(listOf(Region.EU), JurisdictionTimeline.planRegionsLivedIn(periods, "2025-06"))
        assertEquals(listOf(Region.DE), JurisdictionTimeline.planRegionsLivedIn(periods, "2022-06"))
        assertFalse(JurisdictionTimeline.livesOutside(periods, Region.EU, "2025-06"))
        assertTrue(JurisdictionTimeline.livesOutside(periods, Region.DE, "2025-06"))
        assertFalse(JurisdictionTimeline.livesOutside(periods, Region.DE, "2019-06"))
        assertEquals(listOf("US", "EU"), JurisdictionTimeline.regionsWith(listOf("US"), Region.PL))
        assertEquals(listOf("EU"), JurisdictionTimeline.regionsWith(listOf("EU"), Region.SE))
        assertEquals(listOf("EU", "DE"), JurisdictionTimeline.regionsWith(listOf("EU"), Region.DE))
    }
}
