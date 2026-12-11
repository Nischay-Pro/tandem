package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CanadaRoomTest {
    @Test
    fun fhsaRoomStartsNoEarlierThan2023() {
        assertEquals(800_000, Fhsa.roomLeft(2023, 2021, emptyMap()))
        assertEquals(0, Fhsa.roomLeft(2022, 2021, emptyMap()))
        val years = mapOf(2021 to YearMovements(ownMinor = 100_000), 2023 to YearMovements(ownMinor = 200_000))
        val room = RetirementRoom.forYear(Fhsa, RetirementProfile(Fhsa.id), 2023, years, 2023)
        assertEquals(800_000, room.allowanceMinor)
        assertEquals(600_000, room.roomMinor)
    }

    @Test
    fun fhsaParticipationEndsAfterTheFifteenthAnniversaryOrAge71() {
        assertTrue(Fhsa.canPayIn(2038, 2023, 40))
        assertFalse(Fhsa.canPayIn(2039, 2023, 40))
        assertTrue(Fhsa.canPayIn(2038, 2020, null))
        assertTrue(Fhsa.canPayIn(2026, 2023, 71))
        assertFalse(Fhsa.canPayIn(2026, 2023, 72))
        val profile = RetirementProfile(Fhsa.id, birthYear = 1950)
        val years = mapOf(2025 to YearMovements(ownMinor = 50_000))
        val paid = RetirementRoom.forYear(Fhsa, profile, 2025, years, 2026)
        assertEquals(0, paid.allowanceMinor)
        assertEquals(0, paid.roomMinor)
        assertEquals(50_000, paid.yoursMinor)
        assertEquals(0, RetirementRoom.forYear(Fhsa, profile, 2026, years, 2026).roomMinor)
    }

    @Test
    fun fhsaRoomFromCraBelowTheYearlyLimitIsWhatIsLeftForLife() {
        assertEquals(300_000, Fhsa.roomLeft(2027, 2024, mapOf(2026 to 200_000L), 2026, 500_000))
        assertEquals(0, Fhsa.roomLeft(2028, 2024, mapOf(2026 to 200_000L, 2027 to 300_000L), 2026, 500_000))
        assertEquals(1_600_000, Fhsa.roomLeft(2027, 2026, emptyMap(), 2026, 800_000))
        val profile = RetirementProfile(Fhsa.id, roomStart = RoomStart(2026, 500_000))
        assertEquals(500_000, RetirementRoom.forYear(Fhsa, profile, 2027, emptyMap(), 2027).roomMinor)
    }

    @Test
    fun groupRrspOnItsOwnUsesRoomFromTheNoticeOfAssessment() {
        val profile = RetirementProfile(GroupRrsp.id, rrspInputs = RrspInputs(10_000_000, 600_000, 100_000))
        val years = mapOf(2026 to YearMovements(ownMinor = 300_000))
        val room = RetirementRoom.forYear(GroupRrsp, profile, 2026, years, 2026)
        assertEquals(1_300_000, room.allowanceMinor)
        assertEquals(1_000_000, room.roomMinor)
        assertTrue(room.carriesForward)
        val earlier = RetirementRoom.forYear(GroupRrsp, profile, 2025, emptyMap(), 2026)
        assertEquals(GroupRrsp.limitFor(2025).limit.standardMinor, earlier.allowanceMinor)
        assertFalse(earlier.carriesForward)
    }
}
