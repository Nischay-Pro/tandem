package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FhsaExcessAndAgeTest {
    @Test
    fun anExcessTakesRoomAwayFromTheNextYear() {
        val karla = mapOf(2026 to 1_300_000L)
        assertEquals(-500_000, Fhsa.roomLeft(2026, 2026, karla))
        assertEquals(300_000, Fhsa.roomLeft(2027, 2026, karla))
        assertEquals(1_100_000, Fhsa.roomLeft(2028, 2026, karla))
        assertEquals(800_000, Fhsa.roomLeft(2028, 2026, karla + (2027 to 300_000L)))
    }

    @Test
    fun anExcessLargerThanAYearsLimitLastsIntoTheYearAfter() {
        val over = mapOf(2026 to 2_000_000L)
        assertEquals(-400_000, Fhsa.roomLeft(2027, 2026, over))
        assertEquals(400_000, Fhsa.roomLeft(2028, 2026, over))
    }

    @Test
    fun anExcessIsAddedBackToTheLifetimeLimitLeft() {
        val history = mapOf(2023 to 800_000L, 2024 to 400_000L, 2025 to 200_000L, 2026 to 1_600_000L, 2027 to 900_000L)
        assertEquals(-100_000, Fhsa.roomLeft(2027, 2023, history))
        assertEquals(200_000, Fhsa.roomLeft(2028, 2023, history))
    }

    @Test
    fun anFhsaCantBeOpenedBefore18() {
        assertEquals(AgeCutoff.FHSA_BEFORE_18, AgeCutoff.of(Fhsa, 17))
        assertNull(AgeCutoff.of(Fhsa, 18))
        assertFalse(Fhsa.canPayIn(2026, 2026, 17))
        assertTrue(Fhsa.canPayIn(2026, 2026, 18))
        val teen = RetirementProfile(Fhsa.id, birthYear = 2009)
        val at17 = RetirementRoom.forYear(Fhsa, teen, 2026, emptyMap(), 2026)
        assertEquals(0, at17.roomMinor)
        assertTrue(at17.closed)
        assertEquals(800_000, RetirementRoom.forYear(Fhsa, teen, 2027, emptyMap(), 2027).roomMinor)
    }
}
