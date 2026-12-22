package app.tandemforactual.ui.feature.reports

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a dashboard or custom report read is shown only for the budget it was read from. */
class DashboardBudgetTest {
    @Test
    fun aDashboardBudgetReadForTheOldBudgetIsNotShownAfterASwitch() {
        val read = "home" to "home's figures"

        assertEquals("home's figures", read.forBudget("home"))
        assertNull(read.forBudget("work"))
        assertNull(null.forBudget<String>("home"))
    }

    @Test
    fun aCustomReportKeepsItsLastFiguresForTheSameBudgetWhileTheNextWalkRuns() {
        val walked = "home" to "budgets before the edit"

        assertEquals("budgets before the edit", walked.forBudget("home"))
        assertNull(walked.forBudget("work"))
    }
}
