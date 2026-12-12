package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals

class OverLimitAmountTest {
    private val isa = RetirementProfile(Isa.id)

    private fun isaStatus(paidIn: Long): RoomStatus {
        val room = RetirementRoom.forYear(Isa, isa, 2026, mapOf(2026 to YearMovements(ownMinor = paidIn)), 2026)
        return RoomStatus.of(Isa, isa, 2026, room, null)
    }

    @Test
    fun payingInPastTheLimitShowsHowFarOver() {
        assertEquals(RoomStatus.Over(150_000), isaStatus(2_150_000))
        assertEquals(RoomStatus.Open, isaStatus(2_000_000))
        assertEquals(RoomStatus.Open, isaStatus(1_000_000))
    }

    @Test
    fun theOverAmountIsWhatCountsPastTheAllowance() {
        assertEquals(50_000, RoomStatus.overBy(Isa, 2026, PlanYearRoom(400_000, 450_000, 0, 0), null))
        assertEquals(0, RoomStatus.overBy(Isa, 2026, PlanYearRoom(400_000, 400_000, 0, 0), null))
        assertEquals(30_000, RoomStatus.overBy(Isa, 2026, PlanYearRoom(0, 30_000, 0, 0), null))
    }

    @Test
    fun a401kIsOverWhenDeferralsPassTheLimitOrPay() {
        assertEquals(150_000, RoomStatus.overBy(K401, 2026, PlanYearRoom(2_450_000, 2_600_000, 0, 0), null))
        assertEquals(0, RoomStatus.overBy(K401, 2026, PlanYearRoom(2_450_000, 2_450_000, 900_000, 0), null))
        assertEquals(100_000, RoomStatus.overBy(K401, 2026, PlanYearRoom(2_450_000, 2_100_000, 0, 0), 2_000_000))
        assertEquals(150_000, K401.excess(2026, 2_450_000, 2_600_000, 0, null))
        assertEquals(0, K401.excess(2026, 2_450_000, 1_450_000, 0, null))
    }

    @Test
    fun theRoomLeftStaysAtZeroWhenOver() {
        assertEquals(0, K401.roomLeft(2026, 2_450_000, 2_600_000, 0, null))
    }
}
