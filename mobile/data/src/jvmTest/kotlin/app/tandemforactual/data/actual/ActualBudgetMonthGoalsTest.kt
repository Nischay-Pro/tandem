package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Actual's `envelope-budget-month` reads a category's `goal-<id>` cell, which its templates set, for expense categories only. */
class ActualBudgetMonthGoalsTest {
    @Test
    fun envelopeMonthsCarryEachExpenseCategorysGoalForItsMonthOnly() {
        val f = editsFixture()
        val groceries = f.id("categories", "Groceries")
        val dining = f.id("categories", "Dining")
        val income = f.id("categories", "Income")
        f.edits.setBudgetAmount(groceries, MONTH, 1_000)
        f.edits.setBudgetAmount(dining, MONTH, 2_000)
        f.edits.setBudgetCarryover(income, MONTH, true)
        f.db.execute("UPDATE zero_budgets SET goal = 12345 WHERE month = 202611 AND category = ?", groceries)
        f.db.execute("UPDATE zero_budgets SET goal = 999 WHERE month = 202611 AND category = ?", income)

        assertEquals(12_345L, f.category(MONTH, groceries).value("goal"))
        assertNull(f.category(MONTH, dining).value("goal"))
        assertNull(f.category(MONTH, income).value("goal"))
        assertNull(f.category("2026-12", groceries).value("goal"))
    }

    @Test
    fun trackingMonthsReadTheGoalFromTheTrackingBudgetsOwnRows() {
        val f = editsFixture("parity-tracking")
        val groceries = f.id("categories", "Groceries")
        f.edits.setBudgetAmount(groceries, MONTH, 7)
        f.db.execute("UPDATE reflect_budgets SET goal = 4200 WHERE month = 202611 AND category = ?", groceries)

        assertEquals(4_200L, f.category(MONTH, groceries).value("goal"))
        assertNull(f.category("2026-10", groceries).value("goal"))
    }
}

private const val MONTH = "2026-11"
