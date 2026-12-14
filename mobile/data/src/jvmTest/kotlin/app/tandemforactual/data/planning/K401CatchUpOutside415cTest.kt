package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.regions.us.retirement.k401.MatchBand
import app.tandemforactual.data.regions.us.retirement.k401.MatchTier
import kotlin.test.Test
import kotlin.test.assertEquals

class K401CatchUpOutside415cTest {
    private fun room(
        birthYear: Int,
        salaryMinor: Long?,
        ownMinor: Long,
        employerMinor: Long,
    ) = RetirementRoom.forYear(
        K401,
        RetirementProfile(K401.id, birthYear = birthYear, salaryMinor = salaryMinor),
        2026,
        mapOf(2026 to YearMovements(ownMinor = ownMinor, employerMinor = employerMinor)),
        2026,
    )

    @Test
    fun employerMoneyPastTheLimitLeavesCatchUpAt55() {
        assertEquals(PlanYearRoom(3_250_000, 0, 7_500_000, 800_000), room(1971, 20_000_000, 0, 7_500_000))
        assertEquals(PlanYearRoom(3_250_000, 500_000, 7_500_000, 300_000), room(1971, 20_000_000, 500_000, 7_500_000))
        assertEquals(PlanYearRoom(3_250_000, 800_000, 7_500_000, 0), room(1971, 20_000_000, 800_000, 7_500_000))
    }

    @Test
    fun employerMoneyPastTheLimitLeavesSuperCatchUpAt61() {
        assertEquals(PlanYearRoom(3_575_000, 0, 7_500_000, 1_125_000), room(1965, 20_000_000, 0, 7_500_000))
        assertEquals(PlanYearRoom(3_575_000, 1_125_000, 7_500_000, 0), room(1965, 20_000_000, 1_125_000, 7_500_000))
    }

    @Test
    fun employerMoneyPastPayLeavesCatchUpWithinPay() {
        assertEquals(PlanYearRoom(3_250_000, 0, 3_000_000, 800_000), room(1971, 2_000_000, 0, 3_000_000))
        assertEquals(PlanYearRoom(3_250_000, 800_000, 3_000_000, 0), room(1971, 2_000_000, 800_000, 3_000_000))
        assertEquals(PlanYearRoom(2_450_000, 0, 3_000_000, 0), room(1986, 2_000_000, 0, 3_000_000))
        assertEquals(500_000, K401.roomLeft(2026, 3_250_000, 0, 3_000_000, 500_000))
    }

    @Test
    fun theNormalCaseIsUnchanged() {
        assertEquals(PlanYearRoom(3_250_000, 500_000, 1_000_000, 2_750_000), room(1971, 10_000_000, 500_000, 1_000_000))
        assertEquals(PlanYearRoom(3_250_000, 0, 7_000_000, 1_000_000), room(1971, 10_000_000, 0, 7_000_000))
        assertEquals(PlanYearRoom(3_250_000, 2_000_000, 6_000_000, 0), room(1971, 20_000_000, 2_000_000, 6_000_000))
    }

    @Test
    fun withoutASalaryOnlyTheDollarLimitsApply() {
        assertEquals(PlanYearRoom(3_250_000, 0, 7_500_000, 800_000), room(1971, null, 0, 7_500_000))
        assertEquals(PlanYearRoom(2_450_000, 0, 0, 2_450_000), room(1986, null, 0, 0))
        assertEquals(800_000, K401.roomLeft(2026, 3_250_000, 0, 7_500_000, null))
    }

    @Test
    fun fullMatchAtStopsAtDollarCapAndHandlesZeroRateTiers() {
        val leadingZeroAndCapped =
            EmployerMatch(
                tiers =
                    listOf(
                        MatchTier(0, MatchBand.PERCENT_OF_SALARY, 100),
                        MatchTier(5_000, MatchBand.PERCENT_OF_SALARY, 600),
                        MatchTier(0, MatchBand.PERCENT_OF_SALARY, 200),
                    ),
                capMinor = 300_000L,
            )
        assertEquals(800_000L, leadingZeroAndCapped.fullMatchAt(20_000_000L))
        assertEquals(300_000L, leadingZeroAndCapped.on(800_000L, 20_000_000L))
        assertEquals(0L, leadingZeroAndCapped.copy(capMinor = 0L).fullMatchAt(20_000_000L))
        assertEquals(0L, leadingZeroAndCapped.fullMatchAt(0L))
        val trailingZero =
            EmployerMatch(
                tiers =
                    listOf(
                        MatchTier(5_000, MatchBand.PERCENT_OF_SALARY, 400),
                        MatchTier(0, MatchBand.PERCENT_OF_SALARY, 200),
                    ),
            )
        assertEquals(800_000L, trailingZero.fullMatchAt(20_000_000L))
        assertEquals(5_500_000L, K401.withinAdditionsLimit(2026, 2_450_000L, 5_500_000L, 30_000_000L, catchUpMinor = 800_000L))
    }
}
