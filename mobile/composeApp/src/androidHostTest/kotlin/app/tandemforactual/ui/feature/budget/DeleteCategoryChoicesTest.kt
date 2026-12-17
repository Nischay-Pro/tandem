package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.feature.budget.components.deleteDestinationChoices
import app.tandemforactual.ui.feature.budget.components.deleteNeedsTransfer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeleteCategoryChoicesTest {
    @Test
    fun onlyACategoryWithSomethingToMoveAsksWhereItGoes() {
        assertNull(deleteNeedsTransfer(UsageState.Checking))
        assertTrue(deleteNeedsTransfer(UsageState.Unavailable) == true)
        assertTrue(deleteNeedsTransfer(UsageState.Ready(RecordUsage(transactions = 2))) == true)
        assertTrue(deleteNeedsTransfer(UsageState.Ready(RecordUsage(budgetedMonths = 1))) == true)
        assertFalse(deleteNeedsTransfer(UsageState.Ready(RecordUsage(rules = 3))) == true)
    }

    @Test
    fun destinationsAreGroupedWithLeaveUnassignedFirst() {
        val (values, groups) =
            deleteDestinationChoices(
                listOf("Bills" to category("rent", "Rent", 120_00), "Food" to category("eat", "Eating out", -5_00)),
                "Leave unassigned",
            )
        assertEquals(
            listOf(SelectorItem("", "Leave unassigned"), SelectorItem("rent", "Rent", 120_00), SelectorItem("eat", "Eating out", -5_00)),
            values,
        )
        assertEquals(listOf("Bills", "Food"), groups.map { it.title })
        assertEquals(listOf("rent"), groups.first().items.map { it.id })
        assertTrue(groups.all { it.searchByTitle })
    }

    private fun category(
        id: String,
        name: String,
        balance: Long,
    ) = LiveCategorySummary(id, name, assignedMinor = 0, activityMinor = 0, balanceMinor = balance)
}
