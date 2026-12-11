package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.ppf.Ppf
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_financial_year
import kotlin.test.Test
import kotlin.test.assertEquals

class PlanYearPillsTest {
    private fun steps(
        plan: RetirementPlan,
        today: String,
        vararg dates: String,
    ): List<Int> =
        earlierPlanYearSteps(
            listOf(RetirementProfile(plan.id, accountId = "acc")),
            mapOf("acc" to dates.map { AccountMovement(it, 100) }),
            today,
        )

    private fun fy(
        start: Int,
        end: String,
    ) = UiText.Resource(Res.string.retirement_financial_year, listOf(start.toString(), end))

    @Test
    fun australianStepsFollowTheJulyYear() {
        assertEquals(listOf(0, -1), steps(AuSuper, "2027-02-15", "2026-08-01", "2026-03-01", "2025-07-01", "2027-07-02"))
        assertEquals(listOf(0), steps(AuSuper, "2027-06-30", "2026-07-01"))
        assertEquals(listOf(0, -1), steps(AuSuper, "2027-06-30", "2026-06-30"))
        assertEquals(listOf(0, -1), steps(AuSuper, "2027-07-01", "2027-06-30"))
    }

    @Test
    fun indianStepsFollowTheAprilYear() {
        assertEquals(listOf(0, -1), steps(Ppf, "2027-03-31", "2026-03-31"))
        assertEquals(listOf(0), steps(Ppf, "2027-03-31", "2026-04-01"))
        assertEquals(listOf(0, -1), steps(Ppf, "2027-04-01", "2027-03-31"))
    }

    @Test
    fun ukStepsFollowTheSixthOfApril() {
        assertEquals(listOf(0, -1), steps(Isa, "2027-04-05", "2026-04-05"))
        assertEquals(listOf(0), steps(Isa, "2027-04-05", "2026-04-06"))
        assertEquals(listOf(0, -1), steps(Isa, "2027-04-06", "2027-04-05"))
    }

    @Test
    fun calendarStepsAndNoMovements() {
        assertEquals(listOf(0, -1, -3), steps(K401, "2027-02-15", "2026-12-31", "2024-01-01", "2027-01-01"))
        assertEquals(listOf(0), earlierPlanYearSteps(listOf(RetirementProfile(K401.id)), emptyMap(), "2027-02-15"))
    }

    @Test
    fun pillsShowThePlansOwnYear() {
        assertEquals(fy(2026, "27"), planYearPillLabel(listOf(AuSuper), "2027-02-15", 0))
        assertEquals(fy(2025, "26"), planYearPillLabel(listOf(AuSuper), "2027-02-15", -1))
        assertEquals(fy(2026, "27"), planYearPillLabel(listOf(AuSuper), "2027-06-30", 0))
        assertEquals(fy(2027, "28"), planYearPillLabel(listOf(AuSuper), "2027-07-01", 0))
        assertEquals(fy(2026, "27"), planYearPillLabel(listOf(Ppf), "2027-03-31", 0))
        assertEquals(fy(2027, "28"), planYearPillLabel(listOf(Ppf), "2027-04-01", 0))
        assertEquals(fy(2026, "27"), planYearPillLabel(listOf(Isa, Isa), "2027-04-05", 0))
        assertEquals(fy(2027, "28"), planYearPillLabel(listOf(Isa), "2027-04-06", 0))
        assertEquals(fy(2028, "29"), planYearPillLabel(listOf(Isa), "2027-04-06", 1))
        assertEquals(UiText.Plain("2027"), planYearPillLabel(listOf(K401), "2027-02-15", 0))
    }

    @Test
    fun mixedPlanYearsFallBackToTheCalendarYear() {
        assertEquals(UiText.Plain("2027"), planYearPillLabel(listOf(K401, AuSuper), "2027-02-15", 0))
        assertEquals(UiText.Plain("2026"), planYearPillLabel(listOf(Isa, Ppf), "2027-04-03", -1))
        assertEquals(UiText.Plain("2028"), planYearPillLabel(emptyList(), "2027-02-15", 1))
    }
}
