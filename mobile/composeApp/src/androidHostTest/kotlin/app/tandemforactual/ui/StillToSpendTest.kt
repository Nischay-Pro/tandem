package app.tandemforactual.ui

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedAccount
import app.tandemforactual.data.counting.CountedCategory
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.feature.budget.StillToSpend
import app.tandemforactual.ui.feature.budget.billsStillDue
import app.tandemforactual.ui.feature.budget.canQuickAssign
import app.tandemforactual.ui.feature.budget.spendingCategoryIds
import app.tandemforactual.ui.feature.budget.stillToSpend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StillToSpendTest {
    private fun category(balance: Long) = LiveCategorySummary("c$balance", "C", 0, 0, balance)

    @Test
    fun addsWhatIsLeftInExpenseCategoriesOnly() {
        val groups =
            listOf(
                LiveCategoryGroupSummary("g", "Living", listOf(category(300_00), category(-50_00), category(100_00))),
                LiveCategoryGroupSummary("i", "Income", listOf(category(5_000_00)), isIncome = true),
            )
        val spending = setOf("c30000", "c-5000", "c10000", "c500000")
        assertEquals(StillToSpend(400_00, 36_36, 11), stillToSpend(groups, spending, "2026-11-20"))
        assertEquals(StillToSpend(400_00, 400_00, 1), stillToSpend(groups, spending, "2026-11-30"))
        assertEquals(StillToSpend(300_00, 300_00, 1), stillToSpend(groups, setOf("c30000"), "2026-11-30"))
    }

    @Test
    fun categoriesThatSpentInThePastYearAreTheOnesThatSpend() {
        fun row(
            id: String,
            category: String,
            date: String,
            amount: Long,
        ) = CountedTransaction(id, "checking", date, amount, category, null, isParent = false, startingBalance = false)
        val counting =
            AppCounting(
                CountingBook(
                    mapOf("checking" to CountedAccount("checking", false, false, AccountClass.EVERYDAY, null)),
                    listOf("food", "emergency", "old").associateWith { CountedCategory(it, false, false, false) },
                    listOf(
                        row("a", "food", "2026-03-02", -1_000),
                        row("b", "emergency", "2026-10-01", 50_000),
                        row("c", "old", "2025-10-01", -2_000),
                    ),
                ),
                CountingCurrency("USD", emptyList()),
                CountingOptions(),
                MonthStart(1, previousWorkingDay = false),
            )
        assertEquals(setOf("food"), spendingCategoryIds(counting, "2026-11-20"))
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
