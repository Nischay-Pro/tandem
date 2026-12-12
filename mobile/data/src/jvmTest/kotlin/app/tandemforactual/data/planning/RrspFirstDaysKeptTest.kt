package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import kotlin.test.Test
import kotlin.test.assertEquals

class RrspFirstDaysKeptTest {
    private val withLastYearsLimit = RetirementProfile(Rrsp.id, limitOverrides = mapOf(2025 to 1_000_000))
    private val early = YearMovements(ownMinor = 300_000, firstDaysOwnMinor = 300_000)

    @Test
    fun aDepositSplitAcrossTheYearsKeepsOnlyItsOverflow() {
        val years = mapOf(2025 to YearMovements(ownMinor = 900_000), 2026 to early, 2027 to early)
        assertEquals(200_000, RetirementRoom.rrspFirstDaysKept(Rrsp, withLastYearsLimit, 2026, years, 2026))
    }

    @Test
    fun aDepositLastYearHadNoRoomForStaysWhole() {
        val years =
            mapOf(
                2025 to YearMovements(ownMinor = 1_000_000),
                2026 to YearMovements(300_000, 50_000, firstDaysOwnMinor = 300_000, firstDaysEmployerMinor = 50_000),
            )
        val group = withLastYearsLimit.copy(planId = GroupRrsp.id)
        assertEquals(350_000, RetirementRoom.rrspFirstDaysKept(GroupRrsp, group, 2026, years, 2026))
    }

    @Test
    fun withoutLastYearsFiguresEveryEarlyDepositStays() {
        val years = mapOf(2025 to YearMovements(), 2026 to early)
        assertEquals(300_000, RetirementRoom.rrspFirstDaysKept(Rrsp, RetirementProfile(Rrsp.id), 2026, years, 2026))
    }

    @Test
    fun depositsThatFitLastYearOrNoDepositsLeaveNothing() {
        val years = mapOf(2025 to YearMovements(), 2026 to early)
        assertEquals(0, RetirementRoom.rrspFirstDaysKept(Rrsp, withLastYearsLimit, 2026, years, 2026))
        assertEquals(0, RetirementRoom.rrspFirstDaysKept(Rrsp, withLastYearsLimit, 2024, years, 2026))
    }
}
