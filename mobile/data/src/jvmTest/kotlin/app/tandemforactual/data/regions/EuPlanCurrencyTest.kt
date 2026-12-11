package app.tandemforactual.data.regions

import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import kotlin.test.Test
import kotlin.test.assertEquals

class EuPlanCurrencyTest {
    @Test
    fun genericEuPlansUseTheLocalCurrency() {
        listOf(OccupationalPension, PrivatePension).forEach { plan ->
            assertEquals("PLN", plan.currencyIn("PLN"))
            assertEquals("SEK", plan.currencyIn("SEK"))
            assertEquals("EUR", plan.currencyIn("EUR"))
        }
        assertEquals(listOf(OccupationalPension, PrivatePension), RetirementPlans.all.filter { it.usesLocalCurrency })
    }

    @Test
    fun countryPresetsKeepTheirOwnCurrency() {
        assertEquals("EUR", Riester.currencyIn("PLN"))
        assertEquals("USD", RetirementPlans.byId("us-401k")!!.currencyIn("EUR"))
    }

    @Test
    fun onlyTheGenericEuStatePensionUsesTheBudgetCurrency() {
        val eu = PublicPensions.byId("eu-state-pension")!!
        assertEquals("HUF", eu.currencyIn("HUF"))
        assertEquals("EUR", eu.currencyIn("EUR"))
        assertEquals("EUR", PublicPensions.byId("de-statutory-pension")!!.currencyIn("PLN"))
        assertEquals(listOf(eu), PublicPensions.all.filter { it.usesLocalCurrency })
    }
}
