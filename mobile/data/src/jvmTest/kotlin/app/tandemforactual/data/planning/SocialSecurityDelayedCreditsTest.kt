package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.pension.SpousalReason
import kotlin.test.Test
import kotlin.test.assertEquals

class SocialSecurityDelayedCreditsTest {
    @Test
    fun claimingEarlyReducesBothParts() {
        val early = SocialSecurity.spousal(56_000, 62, 1965, 240_000, null)
        assertEquals(26_000, early.topUpMinor)
        assertEquals(82_000, early.totalMinor)
        assertEquals(SpousalReason.REDUCED_EARLY, early.reason)
    }

    @Test
    fun atFullRetirementAgeTheTotalIsHalfTheSpousesBenefit() {
        val atFullAge = SocialSecurity.spousal(80_000, 67, 1965, 240_000, null)
        assertEquals(40_000, atFullAge.topUpMinor)
        assertEquals(120_000, atFullAge.totalMinor)
    }

    @Test
    fun delayedCreditsAreTakenOffTheSpousalPart() {
        val oneYearLate = SocialSecurity.spousal(86_400, 68, 1965, 240_000, null)
        assertEquals(33_600, oneYearLate.topUpMinor)
        assertEquals(120_000, oneYearLate.totalMinor)
        assertEquals(SpousalReason.NO_CREDITS_AFTER_FULL_AGE, oneYearLate.reason)

        val atSeventy = SocialSecurity.spousal(99_200, 70, 1965, 240_000, null)
        assertEquals(20_800, atSeventy.topUpMinor)
        assertEquals(120_000, atSeventy.totalMinor)
    }

    @Test
    fun delayedCreditsLargerThanTheSpousalPartLeaveYourOwnBenefit() {
        val credits = SocialSecurity.spousal(124_000, 70, 1965, 240_000, null)
        assertEquals(0, credits.topUpMinor)
        assertEquals(124_000, credits.totalMinor)
        assertEquals(SpousalReason.NO_CREDITS_AFTER_FULL_AGE, credits.reason)
    }

    @Test
    fun withNoOwnBenefitWaitingPastFullAgeAddsNothing() {
        assertEquals(78_000, SocialSecurity.spousal(0, 62, 1965, 240_000, null).totalMinor)
        assertEquals(120_000, SocialSecurity.spousal(0, 67, 1965, 240_000, null).totalMinor)
        assertEquals(120_000, SocialSecurity.spousal(0, 70, 1965, 240_000, null).totalMinor)
    }

    @Test
    fun aLaterSpousalPartAlsoLosesTheDelayedCredits() {
        val estimates = listOf(PensionEstimate(SocialSecurity.ID, 99_200, 70))
        val spouse = SpouseBenefit(240_000, 1975)
        assertEquals(estimates, withSpousalTopUp(estimates, spouse, MaritalStatus.MARRIED, 1965))
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 20_800, 72)),
            laterSpousalTopUps(estimates, spouse, MaritalStatus.MARRIED, 1965),
        )
    }

    @Test
    fun withNoOwnBenefitTheLaterSpousalPartIsAllYouGet() {
        val estimates = listOf(PensionEstimate(SocialSecurity.ID, 0, 62))
        val spouse = SpouseBenefit(240_000, 1968)
        assertEquals(estimates, withSpousalTopUp(estimates, spouse, MaritalStatus.MARRIED, 1965))
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 100_000, 65)),
            laterSpousalTopUps(estimates, spouse, MaritalStatus.MARRIED, 1965),
        )
    }
}
