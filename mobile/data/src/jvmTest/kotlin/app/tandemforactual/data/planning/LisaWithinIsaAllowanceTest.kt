package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import kotlin.test.Test
import kotlin.test.assertEquals

class LisaWithinIsaAllowanceTest {
    private val isa = RetirementProfile(Isa.id, accountIds = listOf("isa"))
    private val lisa = RetirementProfile(Lisa.id, accountIds = listOf("lisa"))
    private val planAccounts = RetirementContributions.linkedPlans(listOf(isa, lisa))

    private fun lisaRoom(
        intoIsa: Long,
        intoLisa: Long,
    ): Long {
        val movements =
            mapOf(
                "isa" to listOf(AccountMovement("2026-05-01", intoIsa, "Bank transfer")),
                "lisa" to listOf(AccountMovement("2026-05-10", intoLisa, "Bank transfer")),
            )
        val isaYears = RetirementContributions.acrossAccounts(Isa, listOf("isa", "lisa"), movements, planAccounts, UkPensionPayees())
        val lisaYears = RetirementContributions.acrossAccounts(Lisa, listOf("lisa"), movements, planAccounts, UkPensionPayees())
        val isaRoom = RetirementRoom.forYear(Isa, isa, 2026, isaYears, 2026)
        return RetirementRoom.within(RetirementRoom.forYear(Lisa, lisa, 2026, lisaYears, 2026), isaRoom).roomMinor
    }

    @Test
    fun aLifetimeIsaHasNoMoreRoomThanTheIsaAllowanceLeaves() {
        assertEquals(0, lisaRoom(1_900_000, 100_000))
        assertEquals(100_000, lisaRoom(1_800_000, 100_000))
        assertEquals(300_000, lisaRoom(1_500_000, 100_000))
    }

    @Test
    fun withoutAnIsaTheLifetimeIsaKeepsItsOwnRoom() {
        val room = PlanYearRoom(400_000, 100_000, 0, 300_000)
        assertEquals(room, RetirementRoom.within(room, null))
        assertEquals(room.copy(roomMinor = 50_000), RetirementRoom.within(room, PlanYearRoom(2_000_000, 1_950_000, 0, 50_000)))
        assertEquals(room.copy(roomMinor = 0), RetirementRoom.within(room, PlanYearRoom(2_000_000, 2_200_000, 0, -200_000)))
    }

    @Test
    fun anOversubscribedIsaLeavesTheLifetimeIsaAtZero() {
        assertEquals(0, lisaRoom(2_100_000, 100_000))
    }
}
