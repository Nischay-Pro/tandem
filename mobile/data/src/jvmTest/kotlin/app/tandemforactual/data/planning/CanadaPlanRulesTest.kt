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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
    fun theFirst60DaysEndOnTheSixtiethDayOrTheMondayAfterIt() {
        assertEquals("2026-03-02", Rrsp.firstDaysDeadline(2026))
        assertEquals("2027-03-01", Rrsp.firstDaysDeadline(2027))
        assertEquals("2028-02-29", Rrsp.firstDaysDeadline(2028))
        assertEquals("2020-03-02", Rrsp.firstDaysDeadline(2020))
        assertEquals("2031-03-03", Rrsp.firstDaysDeadline(2031))
        assertTrue(Rrsp.inFirstDays("2026-03-02"))
        assertFalse(Rrsp.inFirstDays("2026-03-03"))
        assertTrue(Rrsp.inFirstDays("2027-03-01"))
        assertFalse(Rrsp.inFirstDays("2027-03-02"))
        assertTrue(Rrsp.inFirstDays("2028-02-29"))
        assertFalse(Rrsp.inFirstDays("2028-03-01"))
        assertEquals(2027, Rrsp.planYear("2027-02-15"))
        assertEquals(2027, GroupRrsp.planYear("2027-01-01"))
        assertEquals(2027, Rpp.planYear("2027-02-15"))
    }

    @Test
    fun earlyDepositsBeyondLastYearsRoomCountThisYear() {
        val movements =
            listOf(
                AccountMovement("2024-06-01", 100_000),
                AccountMovement("2026-06-30", 1_800_000),
                AccountMovement("2027-01-15", 150_000),
                AccountMovement("2027-01-31", 1_000, notes = "Interest"),
                AccountMovement("2027-02-15", 100_000, notes = "Employer match"),
                AccountMovement("2027-03-02", 50_000),
            )
        val years = RetirementContributions.byPlanYear(GroupRrsp, movements, emptyMap())
        assertEquals(
            YearMovements(200_000, 100_000, 1_000, firstDaysOwnMinor = 150_000, firstDaysEmployerMinor = 100_000),
            years[2027],
        )
        val profile = RetirementProfile(GroupRrsp.id, limitOverrides = mapOf(2026 to 1_800_000))
        assertEquals(PlanYearRoom(1_800_000, 1_800_000, 0, 0), RetirementRoom.forYear(GroupRrsp, profile, 2026, years, 2027))
        val now = RetirementRoom.forYear(GroupRrsp, profile, 2027, years, 2027)
        assertEquals(200_000, now.yoursMinor)
        assertEquals(100_000, now.employerMinor)
        assertEquals(3_239_000, now.roomMinor)
    }

    private val fullBy2026December =
        listOf(
            AccountMovement("2026-06-30", 1_800_000),
            AccountMovement("2027-01-15", 150_000),
            AccountMovement("2027-02-15", 100_000, notes = "Employer match"),
        )

    @Test
    fun earlyDepositsAreMeasuredAgainstLastYearsRoomFromTheNotice() {
        val years = RetirementContributions.byPlanYear(GroupRrsp, fullBy2026December, emptyMap())
        val profile = RetirementProfile(GroupRrsp.id, rrspInputs = mapOf(2026 to RrspInputs(10_000_000)))
        assertEquals(PlanYearRoom(1_800_000, 1_800_000, 0, 0, true), RetirementRoom.forYear(GroupRrsp, profile, 2026, years, 2027))
        val now = RetirementRoom.forYear(GroupRrsp, profile, 2027, years, 2027)
        assertEquals(PlanYearRoom(3_539_000, 150_000, 100_000, 3_289_000), now)
    }

    @Test
    fun eachYearKeepsItsOwnNoticeSoEarlyDepositsCountOnce() {
        val movements = listOf(AccountMovement("2026-06-30", 1_550_000), AccountMovement("2027-02-10", 250_000))
        val years = RetirementContributions.byPlanYear(Rrsp, movements, emptyMap())
        val notices = mapOf(2026 to RrspInputs(10_000_000), 2027 to RrspInputs(10_000_000))
        val profile = RetirementProfile(Rrsp.id, rrspInputs = notices)
        assertEquals(PlanYearRoom(1_800_000, 1_800_000, 0, 0, true), RetirementRoom.forYear(Rrsp, profile, 2026, years, 2027))
        assertEquals(PlanYearRoom(1_800_000, 0, 0, 1_800_000, true), RetirementRoom.forYear(Rrsp, profile, 2027, years, 2027))
        assertEquals(profile, RetirementProfile.fromJson(Rrsp.id, profile.toJson()))
    }

    @Test
    fun noticeFiguresForALaterYearAreIgnored() {
        val profile = RetirementProfile(Rrsp.id, rrspInputs = mapOf(2027 to RrspInputs(10_000_000)))
        assertEquals(PlanYearRoom(3_539_000, 0, 0, 3_539_000), RetirementRoom.forYear(Rrsp, profile, 2027, emptyMap(), 2026))
    }

    @Test
    fun noticeFiguresWithoutAYearAreDropped() {
        val body =
            JsonObject(
                mapOf(
                    "rrsp" to
                        JsonObject(
                            mapOf(
                                "earnedIncomeMinor" to JsonPrimitive(5),
                                "2025" to JsonPrimitive(5),
                                "2026" to JsonObject(emptyMap()),
                                "2027" to JsonObject(mapOf("earnedIncomeMinor" to JsonPrimitive(5))),
                            ),
                        ),
                ),
            )
        assertEquals(mapOf(2027 to RrspInputs(5)), RetirementProfile.fromJson(Rrsp.id, body).rrspInputs)
        assertTrue(RetirementProfile.fromJson(Rrsp.id, RetirementProfile(Rrsp.id).toJson()).rrspInputs.isEmpty())
    }

    @Test
    fun earlyDepositsStayInTheirYearWhenLastYearsRoomIsUnknown() {
        val years = RetirementContributions.byPlanYear(Rrsp, fullBy2026December, emptyMap())
        val profile = RetirementProfile(Rrsp.id)
        assertEquals(PlanYearRoom(3_381_000, 1_800_000, 0, 1_581_000), RetirementRoom.forYear(Rrsp, profile, 2026, years, 2027))
        assertEquals(PlanYearRoom(3_539_000, 150_000, 100_000, 3_289_000), RetirementRoom.forYear(Rrsp, profile, 2027, years, 2027))
    }

    @Test
    fun earlyDepositsFillWhatsLeftOfLastYearsRoomFirst() {
        val movements =
            listOf(
                AccountMovement("2026-06-30", 1_500_000),
                AccountMovement("2027-01-10", 200_000),
                AccountMovement("2027-02-10", 300_000, notes = "Employer match"),
            )
        val years = RetirementContributions.byPlanYear(Rrsp, movements, emptyMap())
        val profile = RetirementProfile(Rrsp.id, limitOverrides = mapOf(2026 to 1_800_000))
        assertEquals(PlanYearRoom(1_800_000, 1_700_000, 100_000, 0), RetirementRoom.forYear(Rrsp, profile, 2026, years, 2027))
        val now = RetirementRoom.forYear(Rrsp, profile, 2027, years, 2027)
        assertEquals(0, now.yoursMinor)
        assertEquals(200_000, now.employerMinor)
        assertEquals(3_339_000, now.roomMinor)
    }

    @Test
    fun nothingCountsBackIntoTheYearYouTurn71() {
        val movements = listOf(AccountMovement("2026-06-01", 1_000_000), AccountMovement("2027-01-20", 500_000))
        val years = RetirementContributions.byPlanYear(Rrsp, movements, emptyMap())
        val profile = RetirementProfile(Rrsp.id, birthYear = 1955, limitOverrides = mapOf(2026 to 1_800_000))
        val at71 = RetirementRoom.forYear(Rrsp, profile, 2026, years, 2027)
        assertEquals(1_000_000, at71.yoursMinor)
        assertEquals(800_000, at71.roomMinor)
        val at72 = RetirementRoom.forYear(Rrsp, profile, 2027, years, 2027)
        assertEquals(500_000, at72.yoursMinor)
        assertEquals(0, at72.roomMinor)
        assertEquals(AgeCutoff.RRSP_AFTER_71, AgeCutoff.of(Rrsp, profile.ageIn(2027)))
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
