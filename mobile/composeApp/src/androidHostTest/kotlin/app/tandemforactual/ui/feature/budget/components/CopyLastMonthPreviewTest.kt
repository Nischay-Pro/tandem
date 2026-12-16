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
        val preview = copyLastMonthPreview(month(100, 500, 0), mapOf("food" to 150L, "rent" to 500L), includeIncome = false)

        assertEquals(CopyLastMonthPreview(changed = 1, beforeMinor = 600, afterMinor = 650), preview)
    }

    @Test
    fun aCategoryTheCopyDoesNotWriteKeepsItsAmount() {
        val preview = copyLastMonthPreview(month(100, 500, 0), mapOf("food" to 100L), includeIncome = false)

        assertEquals(CopyLastMonthPreview(changed = 0, beforeMinor = 600, afterMinor = 600), preview)
    }

    @Test
    fun aTrackingBudgetCountsIncomeToo() {
        val preview = copyLastMonthPreview(month(100, 500, 0), mapOf("salary" to 900L), includeIncome = true)

        assertEquals(CopyLastMonthPreview(changed = 1, beforeMinor = 600, afterMinor = 1_500), preview)
    }
}
