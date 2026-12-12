package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals

class K401CompensationCapTest {
    private fun room(
        birthYear: Int,
        salaryMinor: Long?,
        ownMinor: Long,
        employerMinor: Long = 0,
    ) = RetirementRoom.forYear(
        K401,
        RetirementProfile(K401.id, birthYear = birthYear, salaryMinor = salaryMinor),
        2026,
        mapOf(2026 to YearMovements(ownMinor = ownMinor, employerMinor = employerMinor)),
        2026,
    )

    @Test
    fun catchUpAt55CannotTakeDeferralsPastPay() {
        assertEquals(PlanYearRoom(3_250_000, 0, 0, 2_000_000), room(1971, 2_000_000, 0))
        assertEquals(PlanYearRoom(3_250_000, 1_500_000, 0, 500_000), room(1971, 2_000_000, 1_500_000))
        assertEquals(PlanYearRoom(3_250_000, 2_000_000, 0, 0), room(1971, 2_000_000, 2_000_000))
    }

    @Test
    fun superCatchUpAt61CannotTakeDeferralsPastPay() {
        assertEquals(PlanYearRoom(3_575_000, 0, 0, 1_500_000), room(1965, 1_500_000, 0))
        assertEquals(PlanYearRoom(3_575_000, 1_000_000, 300_000, 2_000_000), room(1965, 3_000_000, 1_000_000, 300_000))
        assertEquals(PlanYearRoom(3_575_000, 0, 1_000_000, 3_000_000), room(1965, 3_000_000, 0, 1_000_000))
        assertEquals(PlanYearRoom(3_575_000, 0, 2_000_000, 2_125_000), room(1965, 3_000_000, 0, 2_000_000))
    }

    @Test
    fun aNormalSalaryKeepsTheFullAllowance() {
        assertEquals(PlanYearRoom(3_250_000, 0, 0, 3_250_000), room(1971, 10_000_000, 0))
        assertEquals(PlanYearRoom(2_450_000, 600_000, 600_000, 1_850_000), room(1986, 10_000_000, 600_000, 600_000))
    }

    @Test
    fun withoutASalaryOnlyTheDollarLimitsApply() {
        assertEquals(PlanYearRoom(3_250_000, 0, 0, 3_250_000), room(1971, null, 0))
        assertEquals(PlanYearRoom(3_250_000, 1_000_000, 0, 2_250_000), room(1971, null, 1_000_000))
        assertEquals(3_250_000, K401.roomLeft(2026, 3_250_000, 0, 0, null))
    }
}
