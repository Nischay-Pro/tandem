package app.tandemforactual.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetWidgetPlanTest {
    private val usual = FixedWidthMeasure(1f)

    private fun text(
        name: String = "Home",
        message: String? = null,
        ready: String = "242.06",
    ) = BudgetWidgetText(name, ready, "Ready to assign", "5,686.50", "Spent this month", message)

    @Test
    fun aWidgetWithRoomKeepsTheNameAndBothAmounts() {
        val plan = planBudget(usual, text(), 340f, 120f)

        assertEquals(BudgetWidgetSize.MEDIUM, plan.size)
        assertEquals(24f, plan.ready.sp)
        assertNotNull(plan.spent)
    }

    @Test
    fun aShortWidgetLeavesOutTheNameInsteadOfCuttingTheAmount() {
        val narrow = planBudget(usual, text(), 232f, 93f)
        assertNull(narrow.size)
        assertTrue(narrow.labels && narrow.addButton)
        assertEquals(24f, narrow.ready.sp)
        assertNull(narrow.spent)

        val wide = planBudget(usual, text(), 260f, 93f)
        assertNull(wide.size)
        assertTrue(wide.labels && wide.addButton)
        assertNotNull(wide.spent)
    }

    @Test
    fun aNameThatWrapsTooFarIsLeftOut() {
        assertNull(planBudget(usual, text(name = "Household budget ".repeat(9)), 340f, 120f).size)
    }

    @Test
    fun aMessageIsMeasuredToo() {
        assertEquals(BudgetWidgetSize.SMALL, planBudget(usual, text(message = "Locked"), 180f, 110f).size)
        assertNull(planBudget(usual, text(message = LONG_MESSAGE), 180f, 110f).size)
    }

    @Test
    fun aVeryLargeFontDropsTheLabelsAndStillShowsTheWholeAmount() {
        val plan = planBudget(FixedWidthMeasure(2f), text(), 232f, 93f)

        assertNull(plan.size)
        assertTrue(plan.addButton)
        assertFalse(plan.labels)
        assertEquals("242.06", plan.ready.text)
        assertTrue(plan.ready.heightDp <= 93f - 30f)
    }

    @Test
    fun aVeryLongAmountInAVeryLargeFontLosesTheAddButtonBeforeAnyDigit() {
        val plan = planBudget(FixedWidthMeasure(2f), text(ready = "-$12,345,678,901.23"), 180f, 93f)

        assertFalse(plan.addButton)
        assertEquals("-$12,345,678,901.23", plan.ready.spoken)
        assertTrue(plan.ready.heightDp <= 93f - 30f)
    }

    @Test
    fun aLongMessageInAVeryLargeFontShrinksUntilItShowsWhole() {
        val large = FixedWidthMeasure(2f)
        val plan = planBudget(large, text(message = LONG_MESSAGE), 180f, 93f)

        assertFalse(plan.addButton)
        assertTrue(plan.messageSp < MESSAGE_SP)
        assertTrue(large.heightDp(LONG_MESSAGE, plan.messageSp, bold = false, widthDp = 180f - 30f) <= 93f - 30f)
    }

    @Test
    fun aTallWidgetWithALargerFontKeepsTheNameByMovingTheAmountsSideBySide() {
        assertEquals(BudgetWidgetSize.LARGE, planBudget(usual, text(), 250f, 200f).size)

        val plan = planBudget(FixedWidthMeasure(1.3f), text(), 250f, 200f)
        assertEquals(BudgetWidgetSize.MEDIUM, plan.size)
        assertNotNull(plan.spent)
    }

    private companion object {
        const val LONG_MESSAGE = "Open Tandem to see what is ready to assign"
    }
}
