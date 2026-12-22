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
    ) = BudgetWidgetText(name, "242.06", "Ready to assign", "5,686.50", "Spent this month", message)

    @Test
    fun aWidgetWithRoomKeepsTheNameAndBothAmounts() {
        val plan = planBudget(usual, text(), 340f, 120f)

        assertFalse(plan.short)
        assertEquals(24f, plan.ready.sp)
        assertNotNull(plan.spent)
    }

    @Test
    fun aShortWidgetLeavesOutTheNameInsteadOfCuttingTheAmount() {
        val narrow = planBudget(usual, text(), 232f, 93f)
        assertTrue(narrow.short && narrow.labels)
        assertEquals(24f, narrow.ready.sp)
        assertNull(narrow.spent)

        val wide = planBudget(usual, text(), 260f, 93f)
        assertTrue(wide.short && wide.labels)
        assertNotNull(wide.spent)
    }

    @Test
    fun aNameThatWrapsTooFarIsLeftOut() {
        assertTrue(planBudget(usual, text(name = "Household budget ".repeat(9)), 340f, 120f).short)
    }

    @Test
    fun aMessageIsMeasuredToo() {
        assertFalse(planBudget(usual, text(message = "Locked"), 180f, 110f).short)
        assertTrue(planBudget(usual, text(message = "Open Tandem to see what is ready to assign"), 180f, 110f).short)
    }

    @Test
    fun aVeryLargeFontDropsTheLabelsAndStillShowsTheWholeAmount() {
        val plan = planBudget(FixedWidthMeasure(2f), text(), 232f, 93f)

        assertTrue(plan.short)
        assertFalse(plan.labels)
        assertEquals("242.06", plan.ready.text)
        assertTrue(plan.ready.heightDp <= 93f - 30f)
    }
}
