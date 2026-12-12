package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomCutoffStatusTest {
    private val room = PlanYearRoom(700_000, 0, 0, 0)

    private fun status(
        plan: RetirementPlan,
        birthYear: Int?,
        planRoom: PlanYearRoom = room,
    ): RoomStatus = RoomStatus.of(plan, RetirementProfile(plan.id, birthYear = birthYear), 2026, planRoom, null)

    @Test
    fun everyAgeCutoffReplacesTheRoom() {
        assertEquals(RoomStatus.Cutoff(AgeCutoff.TFSA_BEFORE_18), status(Tfsa, 2010))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.LISA_BEFORE_18), status(Lisa, 2010))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.LISA_FROM_50), status(Lisa, 1975))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.RRSP_AFTER_71), status(Rrsp, 1950))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.RRSP_AFTER_71), status(GroupRrsp, 1950))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.FHSA_BEFORE_18), status(Fhsa, 2010))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.FHSA_AFTER_71), status(Fhsa, 1950))
        assertEquals(RoomStatus.Cutoff(AgeCutoff.SUPER_AFTER_75), status(AuSuperNonConcessional, 1950))
    }

    @Test
    fun aCutoffWinsOverPayingIn() {
        assertEquals(RoomStatus.Cutoff(AgeCutoff.LISA_FROM_50), status(Lisa, 1975, PlanYearRoom(400_000, 500_000, 0, 0)))
    }

    @Test
    fun aClosedPlanSaysSoWithoutAnAge() {
        assertEquals(RoomStatus.Closed, status(Fhsa, null, PlanYearRoom(0, 0, 0, 0, carriesForward = true, closed = true)))
    }

    @Test
    fun withinTheAgesTheRoomShows() {
        assertEquals(RoomStatus.Open, status(Tfsa, 1990))
        assertEquals(RoomStatus.Open, status(Rrsp, null))
    }
}
