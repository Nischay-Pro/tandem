package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.eps.Eps
import app.tandemforactual.data.regions.us.retirement.dcfsa.DependentCareFsa
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RetirementCountedMoneyTest {
    private val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))

    private fun room(
        plan: RetirementPlan,
        profile: RetirementProfile = RetirementProfile(plan.id),
        movements: Map<Int, YearMovements> = years,
    ) = RetirementRoom.forYear(plan, profile, 2026, movements, 2026)

    @Test
    fun employerMoneyUsesRoomWhereTheLimitCountsIt() {
        listOf(Hsa, DependentCareFsa, Rrsp, GroupRrsp, Rpp).forEach { assertEquals(CountedMoney.ALL, it.counts) }
        val small = mapOf(2026 to YearMovements(ownMinor = 200_000, employerMinor = 150_000))
        assertEquals(PlanYearRoom(440_000, 200_000, 150_000, 90_000), room(Hsa, movements = small))
        assertEquals(PlanYearRoom(750_000, 200_000, 150_000, 400_000), room(DependentCareFsa, movements = small))
        assertEquals(PlanYearRoom(3_381_000, 1_000_000, 500_000, 1_881_000), room(GroupRrsp))
        assertEquals(PlanYearRoom(3_539_000, 1_000_000, 500_000, 2_039_000), room(Rpp))
        val rrsp = RetirementProfile(Rrsp.id, rrspInputs = mapOf(2026 to RrspInputs(10_000_000)))
        assertEquals(PlanYearRoom(1_800_000, 1_000_000, 500_000, 300_000, true), room(Rrsp, rrsp))
    }

    @Test
    fun epsCountsOnlyTheEmployerShareUnderTheWageCeiling() {
        assertEquals(CountedMoney.EMPLOYER, Eps.counts)
        assertEquals(200, Eps.used(300, 200))
        assertEquals(PlanYearRoom(2_038_600, 0, 1_500_000, 538_600), room(Eps))
        assertEquals(1_500_000, Eps.allowance(2025, 30))
        assertEquals(2_038_600, Eps.allowance(2026, 30))
        assertTrue(Eps.limitFor(2027).published)
        assertEquals(2_499_600, Eps.allowance(2027, 30))
        assertEquals(2026, Eps.planYear("2027-03-31"))
    }

    @Test
    fun plansWithTheirOwnLimitsAreNotSuggested() {
        assertFalse(K401.matchesAccount("457(b) deferred compensation"))
        assertTrue(K401.matchesAccount("403(b)"))
        assertFalse(Rpp.matchesAccount("Company DPSP"))
        assertTrue(Rpp.matchesAccount("Company RPP"))
    }
}
