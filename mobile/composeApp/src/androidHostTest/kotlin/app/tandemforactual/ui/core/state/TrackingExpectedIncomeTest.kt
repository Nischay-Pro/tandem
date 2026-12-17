package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Expected income in a tracking budget is the sheet's `total-budget-income`: the income group's shown categories, hidden group or not. */
class TrackingExpectedIncomeTest {
    @Test
    fun expectedIncomeCountsTheIncomeGroupEvenWhenItIsHidden() {
        val summary = requireNotNull(liveBudgetMonthSummary(month(hidden = true), emptyList(), emptyList()))
        val figures = trackingMonthFigures(summary.groups, summary)

        assertEquals(listOf("home"), summary.groups.map { it.id })
        assertEquals(5_000L, summary.totalBudgetIncomeMinor)
        assertEquals(5_000L, figures.expectedIncomeMinor)
        assertEquals(2_500L, figures.plannedSavingsMinor)
    }

    @Test
    fun aPendingIncomePlanChangesExpectedIncomeButNotBudgetedSpending() {
        listOf(false, true).forEach { hidden ->
            val summary =
                requireNotNull(
                    liveBudgetMonthSummary(month(hidden), emptyList(), emptyList(), pendingBudgetMutations = listOf(raise("salary"))),
                )

            assertEquals(6_000L, summary.totalBudgetIncomeMinor)
            assertEquals(2_500L, summary.totalBudgetedMinor)
            assertEquals(3_500L, trackingMonthFigures(summary.groups, summary).plannedSavingsMinor)
        }
    }

    @Test
    fun aPendingPlanForAHiddenIncomeCategoryLeavesExpectedIncomeAlone() {
        val summary =
            requireNotNull(
                liveBudgetMonthSummary(
                    month(hidden = false, salaryHidden = true),
                    emptyList(),
                    emptyList(),
                    pendingBudgetMutations = listOf(raise("salary")),
                ),
            )

        assertEquals(5_000L, summary.totalBudgetIncomeMinor)
    }

    private fun raise(category: String) =
        QueuedBudgetReorder(
            budgetId = "budget",
            scopeId = "budget-2026-11",
            kind = BudgetReorderKind.SET_CATEGORY_AMOUNT,
            itemId = category,
            targetId = null,
            desiredOrder = emptyList(),
            encryptionPassword = null,
            payloadJson = """{"month":"2026-11","amountMinor":6000}""",
        )

    @Test
    fun anEnvelopeMonthHasNoBudgetedIncomeTotal() {
        val envelope =
            record(
                type = "budget-month",
                id = "2026-11",
                json = """{"month":"2026-11","toBudget":0,"categoryGroups":[{"id":"income","is_income":true,"categories":[]}]}""",
            )

        assertNull(liveBudgetMonthSummary(envelope, emptyList(), emptyList())?.totalBudgetIncomeMinor)
    }

    private fun month(
        hidden: Boolean,
        salaryHidden: Boolean = false,
    ) = record(
        type = "budget-month",
        id = "2026-11",
        json =
            """{"month":"2026-11","toBudget":null,"totalBudgeted":2500,"totalSpent":-2000,"totalIncome":4500,""" +
                """"categoryGroups":[{"id":"income","is_income":true,"hidden":$hidden,"budgeted":5000,"received":4500,""" +
                """"categories":[{"id":"salary","hidden":$salaryHidden,"budgeted":5000,"received":4500,"balance":500}]},{"id":"home",""" +
                """"is_income":false,"categories":[{"id":"rent","budgeted":2500,"spent":-2000,"balance":500}]}]}""",
    )
}
