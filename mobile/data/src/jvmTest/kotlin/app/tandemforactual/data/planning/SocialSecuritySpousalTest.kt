package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.pension.SpousalBenefit
import app.tandemforactual.data.regions.us.pension.SpousalReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SocialSecuritySpousalTest {
    @Test
    fun fullRetirementAgeFollowsTheBirthYear() {
        assertEquals(66 * 12, SocialSecurity.fullAgeMonths(1950))
        assertEquals(66 * 12, SocialSecurity.fullAgeMonths(1954))
        assertEquals(66 * 12 + 2, SocialSecurity.fullAgeMonths(1955))
        assertEquals(66 * 12 + 6, SocialSecurity.fullAgeMonths(1957))
        assertEquals(66 * 12 + 10, SocialSecurity.fullAgeMonths(1959))
        assertEquals(67 * 12, SocialSecurity.fullAgeMonths(1960))
        assertEquals(67 * 12, SocialSecurity.fullAgeMonths(1990))
        assertEquals(67 * 12, SocialSecurity.fullAgeMonths(null))
    }

    @Test
    fun earlyStartsReduceAndOnlyYourOwnBenefitEarnsCredits() {
        val full = 67 * 12
        assertEquals(2_520, SocialSecurity.ownFactor(62 * 12, full))
        assertEquals(2_340, SocialSecurity.spousalFactor(62 * 12, full))
        assertEquals(2_880, SocialSecurity.ownFactor(64 * 12, full))
        assertEquals(2_700, SocialSecurity.spousalFactor(64 * 12, full))
        assertEquals(3_000, SocialSecurity.spousalFactor(65 * 12, full))
        assertEquals(3_600, SocialSecurity.ownFactor(full, full))
        assertEquals(3_600, SocialSecurity.spousalFactor(full, full))
        assertEquals(4_464, SocialSecurity.ownFactor(70 * 12, full))
        assertEquals(4_464, SocialSecurity.ownFactor(71 * 12, full))
        assertEquals(4_752, SocialSecurity.ownFactor(70 * 12, 66 * 12))
        assertEquals(3_600, SocialSecurity.spousalFactor(70 * 12, full))
    }

    @Test
    fun withNoOwnBenefitTheSpousalPartIsReducedAtSixtyTwo() {
        assertEquals(
            SpousalBenefit(0, 78_000, 120_000, 67 * 12, 60, SpousalReason.REDUCED_EARLY, 62, 62),
            SocialSecurity.spousal(0, 62, 1965, 240_000, null),
        )
        assertEquals(78_000, SocialSecurity.spousal(0, 60, null, 240_000, null).totalMinor)
    }

    @Test
    fun yourOwnBenefitIsPaidFirstAndTopsUpToHalf() {
        val atFullAge = SocialSecurity.spousal(80_000, 67, 1965, 240_000, null)
        assertEquals(40_000, atFullAge.topUpMinor)
        assertEquals(120_000, atFullAge.totalMinor)
        assertEquals(SpousalReason.FULL_AT_FULL_AGE, atFullAge.reason)

        val early = SocialSecurity.spousal(56_000, 62, 1965, 240_000, null)
        assertEquals(26_000, early.topUpMinor)
        assertEquals(82_000, early.totalMinor)
        assertEquals(SpousalReason.REDUCED_EARLY, early.reason)
    }

    @Test
    fun noTopUpWhenYourOwnBenefitIsLarger() {
        val own = SocialSecurity.spousal(150_000, 67, 1965, 240_000, null)
        assertEquals(0, own.topUpMinor)
        assertEquals(150_000, own.totalMinor)
        assertEquals(SpousalReason.OWN_IS_LARGER, own.reason)
    }

    @Test
    fun theSpousalPartEarnsNoCreditsAfterFullRetirementAge() {
        val late = SocialSecurity.spousal(99_200, 70, 1965, 240_000, null)
        assertEquals(40_000, late.topUpMinor)
        assertEquals(139_200, late.totalMinor)
        assertEquals(0, late.monthsEarly)
        assertEquals(SpousalReason.NO_CREDITS_AFTER_FULL_AGE, late.reason)
        assertEquals(66 * 12 + 10, SocialSecurity.spousal(0, 67, 1959, 240_000, null).fullAgeMonths)
    }

    @Test
    fun theSpousalPartWaitsUntilTheSpouseIs62() {
        val waiting = SocialSecurity.spousal(56_000, 62, 1965, 240_000, 1968)
        assertTrue(waiting.waitsForSpouse)
        assertEquals(65, waiting.topUpAge)
        assertEquals(56_000, waiting.atStartMinor)
        assertEquals(24, waiting.monthsEarly)
        assertEquals(33_333, waiting.topUpMinor)
        assertEquals(89_333, waiting.totalMinor)
        assertEquals(SpousalReason.REDUCED_EARLY, waiting.reason)

        val afterFullAge = SocialSecurity.spousal(80_000, 67, 1965, 240_000, 1975)
        assertEquals(72, afterFullAge.topUpAge)
        assertEquals(40_000, afterFullAge.topUpMinor)
        assertEquals(SpousalReason.FULL_AT_FULL_AGE, afterFullAge.reason)

        val olderSpouse = SocialSecurity.spousal(56_000, 62, 1965, 240_000, 1960)
        assertFalse(olderSpouse.waitsForSpouse)
        assertEquals(82_000, olderSpouse.atStartMinor)
    }

    @Test
    fun aLaterSpousalPartIsExtraIncomeFromThatAge() {
        val estimates = listOf(PensionEstimate(SocialSecurity.ID, 56_000, 62), PensionEstimate("ca-cpp", 50_000, 65))
        val spouse = SpouseBenefit(240_000, 1968)
        assertEquals(estimates, withSpousalTopUp(estimates, spouse, MaritalStatus.MARRIED, 1965))
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 33_333, 65)),
            laterSpousalTopUps(estimates, spouse, MaritalStatus.MARRIED, 1965),
        )
        assertEquals(emptyList(), laterSpousalTopUps(estimates, SpouseBenefit(240_000, null), MaritalStatus.MARRIED, 1965))
        assertEquals(emptyList(), laterSpousalTopUps(estimates, spouse, MaritalStatus.SINGLE, 1965))
    }

    @Test
    fun onlyMarriedPeopleGetTheTopUp() {
        assertTrue(SocialSecurity.canClaimSpousal(MaritalStatus.MARRIED))
        assertTrue(SocialSecurity.canClaimSpousal(MaritalStatus.MARRIED_SEPARATELY))
        assertFalse(SocialSecurity.canClaimSpousal(MaritalStatus.SINGLE))
        assertFalse(SocialSecurity.canClaimSpousal(null))
        val estimates = listOf(PensionEstimate(SocialSecurity.ID, 80_000, 67), PensionEstimate("ca-cpp", 50_000, 65))
        val spouse = SpouseBenefit(240_000, null)
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 120_000, 67), PensionEstimate("ca-cpp", 50_000, 65)),
            withSpousalTopUp(estimates, spouse, MaritalStatus.MARRIED_SEPARATELY, 1965),
        )
        assertEquals(estimates, withSpousalTopUp(estimates, spouse, MaritalStatus.SINGLE, 1965))
        assertEquals(estimates, withSpousalTopUp(estimates, null, MaritalStatus.MARRIED, 1965))
    }

    @Test
    fun theSpouseAgeNeedsBothBirthYears() {
        assertEquals(59, SocialSecurity.spouseAgeAt(62, 1965, 1968))
        assertNull(SocialSecurity.spouseAgeAt(62, null, 1968))
        assertNull(SocialSecurity.spouseAgeAt(62, 1965, null))
    }

    @Test
    fun theSpouseBenefitIsOneTandemRecord(): Unit =
        runBlocking {
            assertNull(SpouseBenefit.fromJson(JsonObject(emptyMap())))
            assertNull(SpouseBenefit(240_000, null).toJson()[SpouseBenefit.BIRTH_YEAR])
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertNull(store.spouseBenefit().first())
                store.save(SpouseBenefit(240_000, 1968))
                assertEquals(SpouseBenefit(240_000, 1968), store.spouseBenefit().first())
                assertEquals(JsonPrimitive(1968), store.find(SpouseBenefit.ID)?.get(SpouseBenefit.BIRTH_YEAR))
                store.deleteSpouseBenefit()
                assertNull(store.spouseBenefit().first())
            } finally {
                database.close()
            }
        }
}
