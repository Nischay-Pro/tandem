package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import kotlin.test.Test
import kotlin.test.assertEquals

class CopyLastMonthPreviewTest {
    private fun month(
        food: Long,
        rent: Long,
        salary: Long,
    ) = LiveBudgetMonthSummary(
        toBudgetMinor = 0,
        incomeAvailableMinor = 0,
        totalBudgetedMinor = 0,
        totalSpentMinor = 0,
        groups =
            listOf(
                LiveCategoryGroupSummary(
                    "bills",
                    "Bills",
                    listOf(LiveCategorySummary("food", "Food", food, 0, 0), LiveCategorySummary("rent", "Rent", rent, 0, 0)),
                ),
                LiveCategoryGroupSummary(
                    "income",
                    "Income",
                    listOf(LiveCategorySummary("salary", "Salary", salary, 0, 0)),
                    isIncome = true,
                ),
            ),
    )

    @Test
    fun countsTheCategoriesThatChangeAndTheBudgetedTotalBeforeAndAfter() {
        val preview = copyLastMonthPreview(month(100, 500, 0), month(150, 500, 900), includeIncome = false)

        assertEquals(CopyLastMonthPreview(changed = 1, beforeMinor = 600, afterMinor = 650), preview)
    }

    @Test
    fun aTrackingBudgetCopiesIncomeToo() {
        val preview = copyLastMonthPreview(month(100, 500, 0), month(100, 500, 900), includeIncome = true)

        assertEquals(CopyLastMonthPreview(changed = 1, beforeMinor = 600, afterMinor = 1_500), preview)
    }

    @Test
    fun aMonthThatAlreadyMatchesChangesNothing() {
        assertEquals(CopyLastMonthPreview(0, 600, 600), copyLastMonthPreview(month(100, 500, 0), month(100, 500, 0), includeIncome = false))
    }
}
