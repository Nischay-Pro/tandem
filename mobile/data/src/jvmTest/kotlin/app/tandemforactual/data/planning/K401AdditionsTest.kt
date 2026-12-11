package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class K401AdditionsTest {
    private val match = EmployerMatch.simple(10_000, 600)

    private fun room(
        salaryMinor: Long?,
        ownMinor: Long,
        employerMinor: Long = 0,
    ) = RetirementRoom.forYear(
        K401,
        RetirementProfile(K401.id, salaryMinor = salaryMinor, match = match),
        2026,
        mapOf(2026 to YearMovements(ownMinor = ownMinor, employerMinor = employerMinor)),
        2026,
    )

    @Test
    fun depositsCountAsYoursUntilEmployerMoneyPosts() {
        assertEquals(PlanYearRoom(2_450_000, 600_000, 0, 1_850_000), room(10_000_000, 600_000))
        assertEquals(0, RetirementRoom.employerThrough(mapOf(2026 to YearMovements(ownMinor = 600_000)), 2026))
        val years = mapOf(2025 to YearMovements(employerMinor = 200_000), 2026 to YearMovements(employerMinor = 300_000))
        assertEquals(200_000, RetirementRoom.employerThrough(years, 2025))
        assertEquals(500_000, RetirementRoom.employerThrough(years, 2026))
    }

    @Test
    fun theDeferralLimitCountsOnlyYourOwnDeferrals() {
        assertEquals(PlanYearRoom(2_450_000, 1_000_000, 1_000_000, 1_450_000), room(20_000_000, 1_000_000, 1_000_000))
    }

    @Test
    fun additionsAreCappedAtTheLowerOfTheDollarLimitAndPay() {
        assertEquals(7_000_000, K401.additionsLimit(2025, null))
        assertEquals(7_200_000, K401.additionsLimit(2026, null))
        assertEquals(7_500_000, K401.additionsLimit(2027, null))
        assertEquals(7_200_000, K401.additionsLimit(2026, 10_000_000))
        assertEquals(3_000_000, K401.additionsLimit(2026, 3_000_000))
        assertEquals(550_000, K401.withinAdditionsLimit(2026, 2_450_000, 1_000_000, 3_000_000))
        assertEquals(100_000, K401.roomLeft(2026, 2_450_000, 2_000_000, 900_000, 3_000_000))
        assertEquals(750_000, K401.roomLeft(2026, 3_250_000, 2_500_000, 500_000, 3_000_000))
        assertEquals(PlanYearRoom(2_450_000, 2_000_000, 900_000, 100_000), room(3_000_000, 2_000_000, 900_000))
        assertEquals(PlanYearRoom(2_450_000, 2_000_000, 900_000, 450_000), room(null, 2_000_000, 900_000))
    }

    @Test
    fun theCapFallsBackToTheYearlySalaryInDollars() {
        val noSalary = RetirementProfile(K401.id)
        val dollars = Salary(3_000_000, "USD")
        val withMatch = RetirementProfile(K401.id, salaryMinor = 5_000_000)
        assertEquals(PlanPay(5_000_000, PaySource.MATCH), RetirementRoom.k401Pay(withMatch, dollars))
        assertEquals(PlanPay(3_000_000, PaySource.YEARLY), RetirementRoom.k401Pay(noSalary, dollars))
        assertNull(RetirementRoom.k401Pay(noSalary, Salary(3_000_000, "CAD")))
        assertNull(RetirementRoom.k401Pay(noSalary, null))
        val years = mapOf(2026 to YearMovements(ownMinor = 2_000_000, employerMinor = 900_000))
        assertEquals(100_000, RetirementRoom.forYear(K401, noSalary, 2026, years, 2026, yearlySalary = dollars).roomMinor)
        val loonies = Salary(3_000_000, "CAD")
        assertEquals(450_000, RetirementRoom.forYear(K401, noSalary, 2026, years, 2026, yearlySalary = loonies).roomMinor)
    }

    @Test
    fun theMatchStopsAtPay() {
        val everything = EmployerMatch.simple(10_000, 10_000)
        assertEquals(500_000, K401.match(2026, 40, 2_000_000, 1_500_000, everything).employerMinor)
    }
}
