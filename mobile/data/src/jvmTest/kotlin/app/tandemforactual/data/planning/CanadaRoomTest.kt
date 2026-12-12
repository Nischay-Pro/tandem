package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
        assertTrue(paid.closed)
        assertFalse(RetirementRoom.forYear(Fhsa, RetirementProfile(Fhsa.id), 2025, years, 2026).closed)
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
        val profile = RetirementProfile(GroupRrsp.id, rrspInputs = mapOf(2026 to RrspInputs(10_000_000, 600_000, 100_000)))
        val years = mapOf(2026 to YearMovements(ownMinor = 300_000))
        val room = RetirementRoom.forYear(GroupRrsp, profile, 2026, years, 2026)
        assertEquals(1_300_000, room.allowanceMinor)
        assertEquals(1_000_000, room.roomMinor)
        assertTrue(room.carriesForward)
        val earlier = RetirementRoom.forYear(GroupRrsp, profile, 2025, emptyMap(), 2026)
        assertEquals(GroupRrsp.limitFor(2025).limit.standardMinor, earlier.allowanceMinor)
        assertFalse(earlier.carriesForward)
    }

    @Test
    fun fhsaContributionsBeforeAYearCountTowardTheLifetimeLimit() {
        val history = mapOf(2027 to 1_600_000L)
        assertEquals(800_000, Fhsa.roomLeft(2028, 2027, history, 2027, 1_600_000))
        assertEquals(0, Fhsa.roomLeft(2028, 2027, history, 2027, 1_600_000, 2027 to 2_400_000L))
        val profile = RetirementProfile(Fhsa.id, fhsaContributedBefore = RoomStart(2027, 3_500_000))
        val room = RetirementRoom.forYear(Fhsa, profile, 2027, emptyMap(), 2027)
        assertEquals(500_000, room.allowanceMinor)
        assertEquals(500_000, room.roomMinor)
        assertFalse(room.closed)
    }

    @Test
    fun fhsaFiguresFromCraAreSaved() {
        val profile = RetirementProfile(Fhsa.id, roomStart = RoomStart(2026, 500_000), fhsaContributedBefore = RoomStart(2026, 1_000_000))
        val read = RetirementProfile.fromJson(Fhsa.id, profile.toJson())
        assertEquals(profile.roomStart, read.roomStart)
        assertEquals(profile.fhsaContributedBefore, read.fhsaContributedBefore)
        assertNull(RetirementProfile.fromJson(Fhsa.id, RetirementProfile(Fhsa.id).toJson()).fhsaContributedBefore)
        assertNull(RoomStart.fromJson(JsonObject(mapOf("amountMinor" to JsonPrimitive(1)))))
        assertNull(RoomStart.fromJson(JsonObject(mapOf("year" to JsonPrimitive(2026)))))
    }
}
