package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.ppf.Ppf
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_year_last
import app.tandemforactual.ui.generated.resources.retirement_year_next
import app.tandemforactual.ui.generated.resources.retirement_year_this
import app.tandemforactual.ui.generated.resources.retirement_years_ago
import kotlin.test.Test
import kotlin.test.assertEquals

class PlanYearPillsTest {
    private fun steps(
        plan: RetirementPlan,
        today: String,
        vararg dates: String,
    ): List<Int> =
        earlierPlanYearSteps(
            listOf(RetirementProfile(plan.id, accountIds = listOf("acc"))),
            mapOf("acc" to dates.map { AccountMovement(it, 100) }),
            today,
        )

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

    private fun span(
        plan: RetirementPlan,
        year: Int,
    ) = planYearSpan(plan, year).let { (start, end) -> listOf(start.year, start.month, start.day, end.year, end.month, end.day) }

    @Test
    fun pillsCountYearsFromNow() {
        assertEquals(UiText.Resource(Res.string.retirement_year_this), planYearPillLabel(0))
        assertEquals(UiText.Resource(Res.string.retirement_year_last), planYearPillLabel(-1))
        assertEquals(UiText.Resource(Res.string.retirement_year_next), planYearPillLabel(1))
        assertEquals(UiText.Plural(Res.plurals.retirement_years_ago, 2, listOf(2)), planYearPillLabel(-2))
        assertEquals(UiText.Plural(Res.plurals.retirement_years_ago, 5, listOf(5)), planYearPillLabel(-5))
    }

    @Test
    fun planYearsRunToTheDayBeforeTheNextOneStarts() {
        assertEquals(listOf(2025, 4, 6, 2026, 4, 5), span(Isa, 2025))
        assertEquals(listOf(2026, 7, 1, 2027, 6, 30), span(AuSuper, 2026))
        assertEquals(listOf(2026, 4, 1, 2027, 3, 31), span(Ppf, 2026))
        assertEquals(listOf(2026, 1, 1, 2026, 12, 31), span(K401, 2026))
        assertEquals(listOf(2027, 4, 6, 2028, 4, 5), span(Isa, Isa.planYear("2027-04-06")))
        assertEquals(listOf(2026, 4, 6, 2027, 4, 5), span(Isa, Isa.planYear("2027-04-05")))
        assertEquals(listOf(2026, 7, 1, 2027, 6, 30), span(AuSuper, AuSuper.planYear("2027-06-30")))
        assertEquals(listOf(2027, 7, 1, 2028, 6, 30), span(AuSuper, AuSuper.planYear("2027-07-01")))
        assertEquals(listOf(2026, 4, 1, 2027, 3, 31), span(Ppf, Ppf.planYear("2027-03-31")))
        assertEquals(listOf(2027, 4, 1, 2028, 3, 31), span(Ppf, Ppf.planYear("2027-04-01")))
        assertEquals(listOf(2026, 1, 1, 2026, 12, 31), span(K401, K401.planYear("2026-12-31")))
        assertEquals(listOf(2027, 1, 1, 2027, 12, 31), span(K401, K401.planYear("2027-01-01")))
        assertEquals(listOf(2026, 3, 3, 2027, 3, 1), span(Rrsp, 2026))
        assertEquals(listOf(2027, 3, 2, 2028, 2, 29), span(Rrsp, Rrsp.planYear("2028-02-29")))
    }
}
