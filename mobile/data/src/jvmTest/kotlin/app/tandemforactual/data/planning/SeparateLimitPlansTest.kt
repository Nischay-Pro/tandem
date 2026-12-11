package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.us.retirement.gov457b.Governmental457b
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeparateLimitPlansTest {
    private val years = mapOf(2026 to YearMovements(ownMinor = 600_000, employerMinor = 400_000))

    @Test
    fun a457bHasItsOwnDeferralLimitWithCatchUpsAndNoAdditionsCap() {
        assertEquals(Governmental457b, RetirementPlans.byId("us-457b"))
        assertTrue(Governmental457b.advanced)
        assertEquals(CountedMoney.ALL, Governmental457b.counts)
        assertEquals(2_350_000, Governmental457b.allowance(2025, 40))
        assertEquals(2_450_000, Governmental457b.allowance(2026, 40))
        assertEquals(3_250_000, Governmental457b.allowance(2026, 52))
        assertEquals(3_575_000, Governmental457b.allowance(2026, 61))
        assertEquals(3_725_000, Governmental457b.allowance(2027, 61))
        assertTrue(Governmental457b.limitFor(2027).published)
        assertNull(Governmental457b.limitFor(2027).limit.combinedMinor)
        val room = RetirementRoom.forYear(Governmental457b, RetirementProfile(Governmental457b.id), 2026, years, 2026)
        assertEquals(PlanYearRoom(2_450_000, 600_000, 400_000, 1_450_000), room)
        assertTrue(Governmental457b.matchesAccount("457(b) deferred compensation"))
        assertFalse(K401.matchesAccount("457(b) deferred compensation"))
    }

    @Test
    fun aDpspIsEmployerMoneyUpToHalfTheMoneyPurchaseLimit() {
        assertEquals(Dpsp, RetirementPlans.byId("ca-dpsp"))
        assertTrue(Dpsp in RetirementPlans.forRegion(Region.CA) && Dpsp.advanced)
        assertEquals(CountedMoney.EMPLOYER, Dpsp.counts)
        assertEquals(1_690_500, Dpsp.allowance(2025, 40))
        assertEquals(1_769_500, Dpsp.allowance(2026, 40))
        assertEquals(1_819_500, Dpsp.allowance(2027, 40))
        assertTrue(Dpsp.limitFor(2027).published)
        Dpsp.limits.forEach { assertEquals(Rpp.limitFor(it.year).limit.standardMinor, it.standardMinor * 2) }
        val room = RetirementRoom.forYear(Dpsp, RetirementProfile(Dpsp.id), 2026, years, 2026)
        assertEquals(PlanYearRoom(1_769_500, 0, 1_000_000, 769_500), room)
        assertTrue(Dpsp.matchesAccount("Company DPSP"))
        assertFalse(Rpp.matchesAccount("Deferred profit sharing plan"))
    }

    @Test
    fun bothEndWithTheEmployerWhenYouMove() {
        val steps = JurisdictionTimeline.review(Region.US, Region.CA, setOf("us-457b"))
        assertTrue(RelocationStep.EmployerPlanEnds("us-457b") in steps)
        assertTrue(RelocationStep.EmployerPlanEnds("ca-dpsp") in JurisdictionTimeline.review(Region.CA, Region.UK, setOf("ca-dpsp")))
    }
}
