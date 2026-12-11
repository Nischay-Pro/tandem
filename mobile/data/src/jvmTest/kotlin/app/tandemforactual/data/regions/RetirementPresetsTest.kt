package app.tandemforactual.data.regions

import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.MovementKind
import app.tandemforactual.data.planning.PlanYearRoom
import app.tandemforactual.data.planning.RetirementContributions
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementRoom
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.planning.UkAllowanceInputs
import app.tandemforactual.data.planning.YearMovements
import app.tandemforactual.data.regions.au.pension.AgePensionRate
import app.tandemforactual.data.regions.au.pension.AuAgePension
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.nl.retirement.lijfrente.Lijfrente
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.TaperRule
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class RetirementPresetsTest {
    @Test
    fun ukAnnualAllowanceTapersAndStopsAtTheMpaa() {
        assertEquals(4_000_000, UkPension.limitFor(2022).limit.standardMinor)
        assertEquals(6_000_000, UkPension.limitFor(2026).limit.standardMinor)
        assertEquals(6_000_000, UkPension.taperedAllowance(2026, 19_000_000, 30_000_000))
        assertEquals(6_000_000, UkPension.taperedAllowance(2026, 25_000_000, 26_000_000))
        assertEquals(4_000_000, UkPension.taperedAllowance(2026, 30_000_000, 30_000_000))
        assertEquals(1_000_000, UkPension.taperedAllowance(2026, 40_000_000, 40_000_000))
        assertEquals(400_000, UkPension.taperedAllowance(2021, 40_000_000, 40_000_000))
        assertEquals(4_000_000, UkPension.taperedAllowance(2015, 40_000_000, 40_000_000))
        assertEquals(1_000_000, UkPension.moneyPurchaseAllowance(2015))
        assertEquals(400_000, UkPension.moneyPurchaseAllowance(2020))
        assertEquals(1_000_000, UkPension.moneyPurchaseAllowance(2026))
        assertEquals(6_000_000, UkPension.annualAllowance(2026, null, 30_000_000, false))
        assertEquals(6_000_000, UkPension.annualAllowance(2026, 30_000_000, null, false))
        assertEquals(1_000_000, UkPension.annualAllowance(2026, 30_000_000, 30_000_000, true))
        assertEquals(800_000, UkPension.netCost(1_000_000))
        assertEquals(CountedMoney.ALL, UkPension.counts)
        assertEquals(UkPension.id, Sipp.sharesRoomWith)
        assertEquals(UkPension.limits, Sipp.limits)
        assertEquals(10_000_000, UkPension.used(4_000_000, 6_000_000))
        assertEquals(4, Sipp.yearStartMonth)
        assertEquals(2025, Sipp.planYear("2026-03-31"))
    }

    @Test
    fun ukAllowanceInputsApplyToTheirYearAndTheMpaaFromThen() {
        val taper = UkAllowanceInputs(2026, 30_000_000, 30_000_000)
        assertTrue(taper.appliesTo(2026))
        assertFalse(taper.appliesTo(2027))
        assertEquals(4_000_000, taper.allowance(2026))
        assertEquals(6_000_000, taper.allowance(2027))
        val mpaa = UkAllowanceInputs(2025, mpaaFrom = 2025, reliefAtSource = true)
        assertTrue(mpaa.appliesTo(2026))
        assertFalse(mpaa.appliesTo(2024))
        assertFalse(UkAllowanceInputs(2026, 30_000_000).appliesTo(2026))
        assertEquals(1_000_000, mpaa.allowance(2026))
        assertEquals(mpaa, UkAllowanceInputs.fromJson(mpaa.toJson()))
        assertEquals(taper, UkAllowanceInputs.fromJson(taper.toJson()))
        assertNull(UkAllowanceInputs.fromJson(JsonObject(mapOf("mpaaFrom" to JsonPrimitive(2025)))))
        val profile = RetirementProfile(UkPension.id, ukAllowance = mpaa)
        assertEquals(profile, RetirementProfile.fromJson(UkPension.id, profile.toJson()))
    }

    @Test
    fun isasAndTheLifetimeIsaBonusAndCharge() {
        assertEquals(2_000_000, Isa.allowance(2026, 30))
        assertEquals(400_000, Lisa.allowance(2026, 30))
        assertEquals(100_000, Lisa.bonus(2026, 900_000))
        assertEquals(25_000, Lisa.bonus(2026, 100_000))
        assertEquals(0, Lisa.bonus(2026, -5_000))
        assertEquals(125_000, Lisa.withdrawalCharge(500_000))
        assertTrue(Lisa.canPayIn(49))
        assertFalse(Lisa.canPayIn(50))
        assertFalse(Lisa.canPayIn(17))
        val bonus = RetirementContributions.kind(AccountMovement("2026-06-01", 25_000, "HMRC", "Government bonus"), emptySet())
        assertEquals(MovementKind.GROWTH, bonus)
    }

    @Test
    fun ukStatePensionFollowsQualifyingYearsAndBirthYear() {
        assertEquals(24_130, UkStatePension.fullWeeklyIn(2026))
        assertEquals(23_025, UkStatePension.fullWeeklyIn(2025))
        assertEquals(15_565, UkStatePension.fullWeeklyIn(2010))
        assertEquals(24_130, UkStatePension.weekly(2026, 35))
        assertEquals(24_130, UkStatePension.weekly(2026, 40))
        assertEquals(13_788, UkStatePension.weekly(2026, 20))
        assertEquals(0, UkStatePension.weekly(2026, 9))
        assertEquals(104_563, UkStatePension.monthly(24_130))
        assertEquals(66, UkStatePension.age(1958))
        assertEquals(67, UkStatePension.age(1970))
        assertEquals(68, UkStatePension.age(1990))
    }

    @Test
    fun superCapsGuaranteeAndPreservationAge() {
        assertEquals(3_250_000, AuSuper.limitFor(2026).limit.standardMinor)
        assertEquals(3_000_000, AuSuper.limitFor(2025).limit.standardMinor)
        assertEquals(13_000_000, AuSuperNonConcessional.limitFor(2026).limit.standardMinor)
        assertEquals(10_000_000, AuSuperNonConcessional.limitFor(2017).limit.standardMinor)
        assertEquals(39_000_000, AuSuperNonConcessional.bringForwardCap(2026))
        assertEquals(1_200, AuSuper.guaranteeRate(2026))
        assertEquals(1_150, AuSuper.guaranteeRate(2024))
        assertEquals(950, AuSuper.guaranteeRate(2010))
        assertEquals(4_250_000, AuSuper.capWithCarryForward(2026, 1_000_000))
        assertEquals(3_250_000, AuSuper.capWithCarryForward(2026, -5))
        assertEquals(listOf(55, 55, 56, 58, 60, 60), listOf(1950, 1959, 1960, 1962, 1964, 1980).map(AuSuper::preservationAge))
        assertEquals(2025, AuSuper.planYear("2026-06-30"))
        assertEquals(2026, AuSuper.planYear("2026-07-01"))
        assertEquals(CountedMoney.EMPLOYER, AuSuper.counts)
        assertEquals(500_000, AuSuper.used(300_000, 500_000))
        val linked = emptySet<String>()
        assertEquals(MovementKind.EMPLOYER, RetirementContributions.kind(AccountMovement("2026-08-01", 90_000, "Salary sacrifice"), linked))
        assertEquals(MovementKind.EMPLOYER, RetirementContributions.kind(AccountMovement("2026-08-01", 90_000, "Super guarantee"), linked))
    }

    @Test
    fun agePensionRatesFillAMonthlyAmount() {
        assertEquals(AgePensionRate("2026-09-20", 123_770, 93_300), AuAgePension.rateOn("2026-12-10"))
        assertEquals(123_770, AuAgePension.rateOn("2026-01-01").singleMinor)
        assertEquals(268_168, AuAgePension.monthly(123_770))
    }

    @Test
    fun germanDutchAndGenericEuPlans() {
        assertEquals(210_000, Riester.allowance(2026, 40))
        assertEquals(3_082_600, Ruerup.allowance(2026, 40))
        assertEquals(2_652_800, Ruerup.limitFor(2023).limit.standardMinor)
        assertEquals(3_558_900, Lijfrente.allowance(2026, 40))
        assertEquals(listOf(3_455_000L, 3_607_700L, 3_579_800L), (2023..2025).map { Lijfrente.limitFor(it).limit.standardMinor })
        assertTrue((2023..2026).all { Lijfrente.limitFor(it).published })
        listOf(OccupationalPension, PrivatePension).forEach { plan ->
            assertTrue(plan.entersOwnLimits)
            assertFalse(plan.limitFor(2026).published)
            assertEquals(AnnualLimit(2026, 0), plan.limitFor(2026).limit)
            assertEquals(0, plan.allowance(2026, 40))
            assertEquals(Region.EU, plan.region)
        }
        assertFalse(Riester.entersOwnLimits)
        val custom = RetirementProfile(OccupationalPension.id, limitOverrides = mapOf(2026 to 500_000L))
        val years = mapOf(2026 to YearMovements(ownMinor = 200_000, employerMinor = 100_000))
        val room = RetirementRoom.forYear(OccupationalPension, custom, 2026, years, 2026)
        assertEquals(PlanYearRoom(500_000, 200_000, 100_000, 300_000), room)
        assertEquals("EUR", JurisdictionTimeline.currencyOf(Region.DE))
        assertEquals("EUR", JurisdictionTimeline.currencyOf(Region.NL))
        assertEquals("AUD", JurisdictionTimeline.currencyOf(Region.AU))
    }

    @Test
    fun roomUsesTheAllowanceFromYourOwnFigures() {
        val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))
        assertEquals(TaperRule(2023, 20_000_000, 26_000_000, 1_000_000), UkPension.tapers.last())
        val tapered = RetirementProfile(UkPension.id, ukAllowance = UkAllowanceInputs(2026, 30_000_000, 30_000_000))
        val taperedRoom = RetirementRoom.forYear(UkPension, tapered, 2026, years, 2026)
        assertEquals(PlanYearRoom(4_000_000, 1_000_000, 500_000, 2_500_000, true), taperedRoom)
        assertEquals(4_500_000, RetirementRoom.forYear(UkPension, tapered, 2025, mapOf(2025 to years.getValue(2026)), 2026).roomMinor)
        assertEquals(4_500_000, RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, years, 2026).roomMinor)
        val overridden = tapered.copy(limitOverrides = mapOf(2026 to 5_000_000L))
        val overriddenRoom = RetirementRoom.forYear(UkPension, overridden, 2026, years, 2026)
        assertEquals(PlanYearRoom(5_000_000, 1_000_000, 500_000, 3_500_000), overriddenRoom)
        val carried = RetirementProfile(AuSuper.id, roomStart = RoomStart(2026, 1_000_000))
        val superRoom = RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026)
        assertEquals(PlanYearRoom(4_250_000, 1_000_000, 500_000, 3_750_000, true), superRoom)
        assertEquals(2_500_000, RetirementRoom.forYear(AuSuper, carried, 2025, mapOf(2025 to years.getValue(2026)), 2026).roomMinor)
        val rrsp = RetirementProfile(Rrsp.id, rrspInputs = RrspInputs(10_000_000))
        assertTrue(RetirementRoom.forYear(Rrsp, rrsp, 2026, emptyMap(), 2026).carriesForward)
        assertFalse(RetirementRoom.forYear(Rrsp, rrsp, 2025, emptyMap(), 2026).carriesForward)
        assertEquals(750_000, RetirementRoom.forYear(Ira, RetirementProfile(Ira.id), 2026, emptyMap(), 2026).roomMinor)
    }

    @Test
    fun newCountriesListTheirPlansAndPensions() {
        assertEquals(listOf("uk-workplace-pension", "uk-sipp", "uk-isa", "uk-lisa"), RetirementPlans.forRegion(Region.UK).map { it.id })
        assertEquals(listOf("au-super-concessional", "au-super-non-concessional"), RetirementPlans.forRegion(Region.AU).map { it.id })
        assertEquals(listOf(66, 67, 68), PublicPensions.byId(UkStatePension.ID)!!.startAges)
        assertEquals(listOf(67), PublicPensions.byId(AuAgePension.ID)!!.startAges)
        assertEquals(listOf(63, 67), PublicPensions.byId("de-statutory-pension")!!.startAges)
        assertEquals(listOf(67), PublicPensions.byId("nl-aow")!!.startAges)
        val generic = PublicPensions.byId("eu-state-pension")!!
        assertTrue(generic.startAges.isEmpty())
        assertNull(generic.standardAge)
        assertEquals(listOf("eu-state-pension"), PublicPensions.forRegions(listOf(Region.EU)).map { it.id })
    }
}
