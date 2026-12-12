package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CanadaPlanRulesTest {
    @Test
    fun fhsaHasNoRoomFromTheYearYouTurn72EvenWithNothingEntered() {
        assertNull(AgeCutoff.of(Fhsa, 71))
        assertEquals(AgeCutoff.FHSA_AFTER_71, AgeCutoff.of(Fhsa, 72))
        assertNull(AgeCutoff.of(Fhsa, null))
        val profile = RetirementProfile(Fhsa.id, birthYear = 1955)
        val at71 = RetirementRoom.forYear(Fhsa, profile, 2026, emptyMap(), 2026)
        assertEquals(800_000, at71.roomMinor)
        assertFalse(at71.closed)
        val at72 = RetirementRoom.forYear(Fhsa, profile, 2027, emptyMap(), 2027)
        assertEquals(0, at72.allowanceMinor)
        assertEquals(0, at72.roomMinor)
        assertTrue(at72.closed)
    }

    @Test
    fun fhsaRoomStartsInTheYearItWasOpenedEvenWithNothingPaidIn() {
        val profile = RetirementProfile(Fhsa.id, fhsaOpenedYear = 2024)
        val before = RetirementRoom.forYear(Fhsa, profile, 2023, emptyMap(), 2023)
        assertEquals(0, before.roomMinor)
        assertFalse(before.closed)
        assertEquals(800_000, RetirementRoom.forYear(Fhsa, profile, 2024, emptyMap(), 2024).roomMinor)
        assertEquals(1_600_000, RetirementRoom.forYear(Fhsa, profile, 2025, emptyMap(), 2025).roomMinor)
        assertEquals(1_600_000, RetirementRoom.forYear(Fhsa, profile, 2026, emptyMap(), 2026).roomMinor)
    }

    @Test
    fun anOpeningYearWithNoDepositCarriesItsRoomIntoTheFirstYearWithOne() {
        val years = mapOf(2025 to YearMovements(ownMinor = 500_000))
        val opened = RetirementProfile(Fhsa.id, fhsaOpenedYear = 2024)
        assertEquals(1_100_000, RetirementRoom.forYear(Fhsa, opened, 2025, years, 2025).roomMinor)
        assertEquals(1_600_000, RetirementRoom.forYear(Fhsa, opened, 2026, years, 2026).roomMinor)
        assertEquals(300_000, RetirementRoom.forYear(Fhsa, RetirementProfile(Fhsa.id), 2025, years, 2025).roomMinor)
        val earlierDeposit = mapOf(2025 to YearMovements(ownMinor = 100_000))
        val late = RetirementProfile(Fhsa.id, fhsaOpenedYear = 2026)
        assertEquals(700_000, RetirementRoom.forYear(Fhsa, late, 2025, earlierDeposit, 2025).roomMinor)
    }

    @Test
    fun anFhsaOpenedInAYearClosesAfterItsFifteenthAnniversaryOrAt72() {
        val profile = RetirementProfile(Fhsa.id, fhsaOpenedYear = 2024)
        assertFalse(RetirementRoom.forYear(Fhsa, profile, 2039, emptyMap(), 2039).closed)
        val after = RetirementRoom.forYear(Fhsa, profile, 2040, emptyMap(), 2040)
        assertTrue(after.closed)
        assertEquals(0, after.roomMinor)
        val older = profile.copy(birthYear = 1954)
        assertEquals(1_600_000, RetirementRoom.forYear(Fhsa, older, 2025, emptyMap(), 2025).roomMinor)
        assertTrue(RetirementRoom.forYear(Fhsa, older, 2026, emptyMap(), 2026).closed)
    }

    @Test
    fun fhsaOpeningYearIsSaved() {
        val profile = RetirementProfile(Fhsa.id, fhsaOpenedYear = 2024)
        assertEquals(2024, RetirementProfile.fromJson(Fhsa.id, profile.toJson()).fhsaOpenedYear)
        assertNull(RetirementProfile.fromJson(Fhsa.id, RetirementProfile(Fhsa.id).toJson()).fhsaOpenedYear)
    }

    @Test
    fun rrspDepositsInTheFirst60DaysCountTowardTheYearBefore() {
        assertEquals(2025, Rrsp.planYear("2026-01-01"))
        assertEquals(2025, Rrsp.planYear("2026-03-02"))
        assertEquals(2026, Rrsp.planYear("2026-03-03"))
        assertEquals(2026, Rrsp.planYear("2026-12-31"))
        assertEquals(2026, Rrsp.planYear("2027-03-01"))
        assertEquals(2027, Rrsp.planYear("2027-03-02"))
        assertEquals(2027, Rrsp.planYear("2028-02-29"))
        assertEquals(2028, Rrsp.planYear("2028-03-01"))
        assertEquals(2019, Rrsp.planYear("2020-03-02"))
        assertEquals(2020, Rrsp.planYear("2020-03-03"))
        assertEquals(3 to 4, Rrsp.yearStart(2031))
        assertEquals(2026, GroupRrsp.planYear("2027-03-01"))
        assertEquals(3 to 2, GroupRrsp.yearStart(2027))
        assertEquals(2027, Rpp.planYear("2027-02-15"))
    }

    @Test
    fun aFebruaryRrspDepositUsesLastYearsRoom() {
        val movements = listOf(AccountMovement("2027-02-10", 300_000), AccountMovement("2027-03-05", 200_000))
        val years = RetirementContributions.byPlanYear(Rrsp, movements, emptyMap())
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 300_000), 2027 to YearMovements(ownMinor = 200_000)), years)
        val profile = RetirementProfile(Rrsp.id, rrspInputs = RrspInputs(10_000_000))
        val room = RetirementRoom.forYear(Rrsp, profile, 2026, years, Rrsp.planYear("2027-02-15"))
        assertEquals(1_800_000, room.allowanceMinor)
        assertEquals(1_500_000, room.roomMinor)
    }

    @Test
    fun employerDepositsIntoAGroupTfsaUseYourRoom() {
        assertEquals(CountedMoney.ALL, Tfsa.counts)
        val years = mapOf(2026 to YearMovements(ownMinor = 300_000, employerMinor = 200_000))
        val published = RetirementRoom.forYear(Tfsa, RetirementProfile(Tfsa.id), 2026, years, 2026)
        assertEquals(700_000, published.allowanceMinor)
        assertEquals(200_000, published.roomMinor)
        val started = RetirementProfile(Tfsa.id, roomStart = RoomStart(2026, 700_000))
        assertEquals(PlanYearRoom(700_000, 300_000, 200_000, 200_000, true), RetirementRoom.forYear(Tfsa, started, 2026, years, 2026))
        assertEquals(950_000, RetirementRoom.forYear(Tfsa, started, 2027, years, 2027).roomMinor)
    }
}
