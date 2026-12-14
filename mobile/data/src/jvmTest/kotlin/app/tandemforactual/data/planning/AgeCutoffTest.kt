package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgeCutoffTest {
    @Test
    fun cutoffsFollowTheAgeReachedInTheYear() {
        assertNull(AgeCutoff.of(Rrsp, null))
        assertEquals(AgeCutoff.TFSA_BEFORE_18, AgeCutoff.of(Tfsa, 17))
        assertNull(AgeCutoff.of(Tfsa, 18))
        assertEquals(AgeCutoff.LISA_BEFORE_18, AgeCutoff.of(Lisa, 17))
        assertEquals(AgeCutoff.LISA_FROM_50, AgeCutoff.of(Lisa, 50))
        assertNull(AgeCutoff.of(Lisa, 30))
        assertNull(AgeCutoff.of(Rrsp, 71))
        assertEquals(AgeCutoff.RRSP_AFTER_71, AgeCutoff.of(Rrsp, 72))
        assertEquals(AgeCutoff.RRSP_AFTER_71, AgeCutoff.of(GroupRrsp, 72))
        assertNull(AgeCutoff.of(GroupRrsp, 40))
        assertNull(AgeCutoff.of(AuSuperNonConcessional, 75))
        assertEquals(AgeCutoff.SUPER_AFTER_75, AgeCutoff.of(AuSuperNonConcessional, 76))
        assertNull(AgeCutoff.of(Isa, 90))
    }

    @Test
    fun rrspAndGroupRrspHaveNoRoomAfterTheYearYouTurn71() {
        listOf(Rrsp, GroupRrsp).forEach { plan ->
            val profile = RetirementProfile(plan.id, birthYear = 1955)
            assertEquals(3_381_000, RetirementRoom.forYear(plan, profile, 2026, emptyMap(), 2026).roomMinor)
            assertEquals(0, RetirementRoom.forYear(plan, profile, 2027, emptyMap(), 2027).roomMinor)
        }
    }

    @Test
    fun tfsaAddsNoRoomBeforeTheYearYouTurn18() {
        val profile = RetirementProfile(Tfsa.id, birthYear = 2010)
        assertEquals(0, RetirementRoom.forYear(Tfsa, profile, 2027, emptyMap(), 2027).roomMinor)
        assertEquals(750_000, RetirementRoom.forYear(Tfsa, profile.copy(birthYear = 2009), 2027, emptyMap(), 2027).roomMinor)
        assertEquals(0, Tfsa.roomLeft(2027, 2026, 0, emptyMap(), emptyMap(), 2010))
        assertEquals(750_000, Tfsa.roomLeft(2027, 2026, 0, emptyMap(), emptyMap(), 2009))
        val started = profile.copy(roomStart = RoomStart(2026, 0))
        assertEquals(0, RetirementRoom.forYear(Tfsa, started, 2027, emptyMap(), 2027).roomMinor)
        assertTrue(Tfsa.accrues(null))
    }

    @Test
    fun nonConcessionalSuperClosesOnceYouAreSurelyPast75() {
        val profile = RetirementProfile(AuSuperNonConcessional.id, birthYear = 1951)
        assertEquals(13_000_000, RetirementRoom.forYear(AuSuperNonConcessional, profile, 2026, emptyMap(), 2026).roomMinor)
        assertEquals(0, RetirementRoom.forYear(AuSuperNonConcessional, profile.copy(birthYear = 1950), 2026, emptyMap(), 2026).roomMinor)
    }

    @Test
    fun socialSecurityFullAgeCoversEveryBirthYear() {
        assertEquals(65 * 12, SocialSecurity.fullAgeMonths(1937))
        assertEquals(65 * 12 + 2, SocialSecurity.fullAgeMonths(1938))
        assertEquals(65 * 12 + 10, SocialSecurity.fullAgeMonths(1942))
        assertEquals(66 * 12, SocialSecurity.fullAgeMonths(1943))
        assertEquals(65, SocialSecurity.fullAgeYears(1930))
        assertEquals(66, SocialSecurity.fullAgeYears(1940))
        assertEquals(66, SocialSecurity.fullAgeYears(1950))
        assertEquals(67, SocialSecurity.fullAgeYears(1957))
        assertEquals(67, SocialSecurity.fullAgeYears(null))
    }

    @Test
    fun ukStatePensionAgeTakesTheLaterAgeInChangeOverYears() {
        assertEquals(66, UkStatePension.age(1959))
        assertEquals(67, UkStatePension.age(1960))
        assertEquals(67, UkStatePension.age(1976))
        assertEquals(68, UkStatePension.age(1977))
        assertTrue(UkStatePension.inChangeOver(1960))
        assertTrue(UkStatePension.inChangeOver(1961))
        assertTrue(UkStatePension.inChangeOver(1977))
        assertTrue(UkStatePension.inChangeOver(1978))
        assertFalse(UkStatePension.inChangeOver(1962))
        assertFalse(UkStatePension.inChangeOver(1979))
    }

    @Test
    fun publicPensionStartAgesFollowTheBirthYear() {
        val social = PublicPensions.byId(SocialSecurity.ID)!!
        val uk = PublicPensions.byId(UkStatePension.ID)!!
        val cpp = PublicPensions.byId("ca-cpp")!!
        assertEquals(67, social.standardAgeFor(null))
        assertEquals(66, social.standardAgeFor(1950))
        assertEquals(listOf(62, 66, 70), social.startAgesFor(1950))
        assertEquals(listOf(62, 67, 70), social.startAgesFor(1990))
        assertEquals(listOf(67, 68), uk.startAgesFor(1970))
        assertEquals(listOf(68), uk.startAgesFor(1990))
        assertEquals(listOf(66, 67, 68), uk.startAgesFor(null))
        assertEquals(65, cpp.standardAgeFor(1970))
        assertEquals(listOf(60, 65, 70), cpp.startAgesFor(1970))
    }
}
