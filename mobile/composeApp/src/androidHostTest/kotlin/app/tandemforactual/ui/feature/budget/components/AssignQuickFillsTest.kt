package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.LiveCategorySummary
import kotlin.test.Test
import kotlin.test.assertEquals

class AssignQuickFillsTest {
    @Test
    fun offersLastMonthCoveringOverspendingAndEverythingLeft() {
        val overspent = LiveCategorySummary("food", "Food", 200_00, -230_00, -30_00)
        assertEquals(
            listOf(
                AssignQuickFill.LAST_MONTH to 250_00L,
                AssignQuickFill.LAST_MONTH_SPENDING to 270_00L,
                AssignQuickFill.COVER_OVERSPENDING to 230_00L,
                AssignQuickFill.ALL_TO_BUDGET to 300_00L,
            ),
            assignQuickFills(overspent, 250_00, 270_00, 100_00),
        )
    }

    @Test
    fun leavesOutFillsWithNothingBehindThem() {
        val funded = LiveCategorySummary("rent", "Rent", 900_00, 0, 900_00)
        assertEquals(emptyList(), assignQuickFills(funded, null, 0, -5_00))
        assertEquals(emptyList(), assignQuickFills(funded, 0, null, null))
    }

    @Test
    fun toBudgetLeftFollowsTheTypedAmount() {
        assertEquals(100_00L, toBudgetLeft(100_00, 200_00, null))
        assertEquals(50_00L, toBudgetLeft(100_00, 200_00, 250_00))
        assertEquals(-20_00L, toBudgetLeft(100_00, 200_00, 320_00))
        assertEquals(150_00L, toBudgetLeft(100_00, 200_00, 150_00))
    }
}
