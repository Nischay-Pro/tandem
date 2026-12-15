package app.tandemforactual.ui

import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.feature.budget.StillToSpend
import app.tandemforactual.ui.feature.budget.billsStillDue
import app.tandemforactual.ui.feature.budget.canQuickAssign
import app.tandemforactual.ui.feature.budget.stillToSpend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StillToSpendTest {
    @Test
    fun isTheMonthsTotalBalanceSplitOverTheDaysToGo() {
        val calendar = MonthStart(1, previousWorkingDay = false)
        assertEquals(StillToSpend(400_00, 36_36, 11), stillToSpend(400_00, "2026-11-20", calendar))
        assertEquals(StillToSpend(400_00, 400_00, 1), stillToSpend(400_00, "2026-11-30", calendar))
        assertEquals(StillToSpend(-50_00, -50_00, 11), stillToSpend(-50_00, "2026-11-20", calendar))
        assertEquals(StillToSpend(400_00, 80_00, 5), stillToSpend(400_00, "2026-11-20", MonthStart(25, previousWorkingDay = false)))
    }

    @Test
    fun quickAssignOnlyForEmptyCategoriesWithHistory() {
        assertTrue(canQuickAssign(false, false, 0, 120_00, true))
        assertFalse(canQuickAssign(true, false, 0, 120_00, true))
        assertFalse(canQuickAssign(false, true, 0, 120_00, true))
        assertFalse(canQuickAssign(false, false, 50_00, 120_00, true))
        assertFalse(canQuickAssign(false, false, 0, 0, true))
        assertFalse(canQuickAssign(false, false, 0, 120_00, false))
    }

    @Test
    fun billsStillDueCountsOutflowsLeftThisMonth() {
        fun bill(
            date: String,
            amount: Long?,
        ) = LiveScheduleSummary("s$date$amount", "Bill", date, "\"$date\"", null, null, null, amount, null, "is", true)
        val schedules =
            listOf(
                bill("2026-11-25", -80_00),
                bill("2026-11-23", -20_00),
                bill("2026-11-10", -500_00),
                bill("2026-12-01", -90_00),
                bill("2026-11-28", 1_000_00),
                bill("2026-11-29", null),
            )
        assertEquals(BillsStillDue(600_00, 500_00), billsStillDue(schedules, "2026-11-23"))
        assertEquals(BillsStillDue(0, 0), billsStillDue(emptyList(), "2026-11-23"))
    }

    @Test
    fun billsStillDueCountsEveryOccurrenceLeftAndTheLargerEndOfARange() {
        val weekly =
            """{"start":"2026-11-02","frequency":"weekly","interval":1,"patterns":[],""" +
                """"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""
        val power = "\"2026-11-26\""
        val schedules =
            listOf(
                LiveScheduleSummary("gym", "Gym", "2026-11-23", weekly, null, null, null, -100_00, null, "is", true),
                LiveScheduleSummary("late", "Late", "2026-11-16", weekly, null, null, null, -10_00, null, "is", true),
                LiveScheduleSummary("power", "Power", "2026-11-26", power, null, null, null, null, -30_00L to -10_00L, "isbetween", true),
            )
        assertEquals(BillsStillDue(200_00 + 20_00 + 30_00, 10_00), billsStillDue(schedules, "2026-11-23"))
    }
}
