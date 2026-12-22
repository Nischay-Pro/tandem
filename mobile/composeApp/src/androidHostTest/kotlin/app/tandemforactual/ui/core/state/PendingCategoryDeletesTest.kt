package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.CategoryBudgetMove
import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.enqueue
import kotlin.test.Test
import kotlin.test.assertEquals

/** Queued category and group deletes read for counting and reports as Actual's delete handlers leave the budget. */
class PendingCategoryDeletesTest {
    @Test
    fun aDeleteWithATransferMovesTheCategorysRowsAndBudget() {
        assertEquals(
            PendingCategoryDeletes(
                mapOf("gifts" to "travel"),
                setOf("gifts"),
                emptySet(),
                listOf(CategoryBudgetMove(setOf("gifts"), "travel")),
            ),
            pendingCategoryDeletes(listOf(delete("gifts", "travel")), groupOf, setOf("bonus")),
        )
    }

    @Test
    fun aDeleteWithoutATransferOnlyTakesTheCategoryAway() {
        assertEquals(
            PendingCategoryDeletes(categoryIds = setOf("gifts")),
            pendingCategoryDeletes(listOf(delete("gifts", null)), groupOf, setOf("bonus")),
        )
    }

    @Test
    fun anIncomeCategorysRowsMoveButItsBudgetStaysPut() {
        val deletes = pendingCategoryDeletes(listOf(delete("bonus", "salary")), groupOf, setOf("bonus"))

        assertEquals(mapOf("bonus" to "salary"), deletes.transfers)
        assertEquals(listOf(CategoryBudgetMove(emptySet(), "salary")), deletes.budgetMoves)
    }

    @Test
    fun aGroupDeleteMovesWhatTheGroupStillHoldsAndSendsOnEarlierDeletes() {
        val deletes = pendingCategoryDeletes(listOf(delete("gifts", "party"), deleteGroup("fun", "food")), groupOf, setOf("bonus"))

        assertEquals(mapOf("gifts" to "food", "party" to "food", "travel" to "food"), deletes.transfers)
        assertEquals(setOf("gifts", "party", "travel"), deletes.categoryIds)
        assertEquals(setOf("fun"), deletes.groupIds)
        assertEquals(
            listOf(CategoryBudgetMove(setOf("gifts"), "party"), CategoryBudgetMove(setOf("party", "travel"), "food")),
            deletes.budgetMoves,
        )
    }

    @Test
    fun aDeleteUndoneByARestoreAndOtherEditsMoveNothing() {
        val restore = mutation(BudgetReorderKind.RESTORE_CATEGORY, "gifts", null)
        val rename = mutation(BudgetReorderKind.RENAME_CATEGORY, "food", null)
        val queued = listOf(delete("gifts", "travel"), restore, rename)

        assertEquals(PendingCategoryDeletes(), pendingCategoryDeletes(queued, groupOf, emptySet()))
    }

    @Test
    fun theQueueReadsGroupsFromRecordsWithQueuedMovesAndOnlyItsOwnBudget() {
        val move = mutation(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "bonus", null).copy(parentGroupId = "fun")
        val elsewhere = delete("food", "travel").copy(budgetId = "other")
        val state =
            listOf(move, elsewhere, deleteGroup("fun", "food")).fold(BudgetReorderQueueState()) { queue, next -> queue.enqueue(next) }
        val categories =
            listOf(
                record("category", "travel", json = """{"id":"travel","cat_group":"fun"}"""),
                record("category", "bonus", json = """{"id":"bonus","cat_group":"income"}"""),
                record("category", "food", json = """{"id":"food","cat_group":"everyday"}"""),
            )
        val deletes = state.pendingCategoryDeletesFor("budget", categories)

        assertEquals(setOf("travel", "bonus"), deletes.categoryIds)
        assertEquals(listOf(CategoryBudgetMove(setOf("travel", "bonus"), "food")), deletes.budgetMoves)
        assertEquals(PendingCategoryDeletes(), state.pendingCategoryDeletesFor("nobody", categories))
    }

    @Test
    fun aCategorysOwnIncomeFlagKeepsItsBudgetWhateverItsGroup() {
        val state =
            listOf(
                delete("refund", "rent"),
                delete("bonus", "salary"),
            ).fold(BudgetReorderQueueState()) { queue, next -> queue.enqueue(next) }
        val categories =
            listOf(
                record("category", "refund", json = """{"id":"refund","cat_group":"everyday","is_income":1}"""),
                record("category", "bonus", json = """{"id":"bonus","cat_group":"income"}"""),
            )

        val deletes = state.pendingCategoryDeletesFor("budget", categories)

        assertEquals(listOf(CategoryBudgetMove(emptySet(), "rent"), CategoryBudgetMove(setOf("bonus"), "salary")), deletes.budgetMoves)
    }

    private val groupOf = mapOf("gifts" to "fun", "party" to "fun", "travel" to "fun", "food" to "everyday", "bonus" to "income")

    private fun delete(
        category: String,
        transferTo: String?,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY, category, transferTo)

    private fun deleteGroup(
        group: String,
        transferTo: String?,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY_GROUP, group, transferTo)

    private fun mutation(
        kind: BudgetReorderKind,
        itemId: String,
        targetId: String?,
    ) = QueuedBudgetReorder(
        budgetId = "budget",
        scopeId = "budget-2026-12",
        kind = kind,
        itemId = itemId,
        targetId = targetId,
        desiredOrder = emptyList(),
        encryptionPassword = null,
    )
}
