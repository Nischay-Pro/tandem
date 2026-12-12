package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.us.retirement.k401.K401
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
}
