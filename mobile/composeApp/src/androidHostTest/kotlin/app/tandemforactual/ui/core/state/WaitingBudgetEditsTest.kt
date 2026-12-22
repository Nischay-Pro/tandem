package app.tandemforactual.ui.core.state

import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.enqueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The queue's waiting budget edits read through the shared model, as the budget screen reads them. */
class WaitingBudgetEditsTest {
    @Test
    fun aDeleteWithATransferMovesTheCategorysRows() {
        val waiting = queue(delete("gifts", "travel")).waitingEditsFor("budget", categories)

        assertEquals(mapOf("gifts" to "travel"), waiting.transfers)
        assertEquals(setOf("gifts"), waiting.categoryIds)
        assertEquals(emptyMap<String, String>(), waiting.groupOf)
    }

    @Test
    fun aDeleteUndoneByARestoreAndAnotherBudgetsQueueWaitNothing() {
        val restored =
            queue(
                delete("gifts", "travel"),
                mutation(BudgetReorderKind.RESTORE_CATEGORY, "gifts", null),
                mutation(BudgetReorderKind.RENAME_CATEGORY, "food", null),
            )

        assertEquals(emptySet<String>(), restored.waitingEditsFor("budget", categories).categoryIds)
        assertEquals(WaitingEdits(), restored.waitingEditsFor("nobody", categories))
        assertEquals(WaitingEdits(), queue(mutation(BudgetReorderKind.RENAME_CATEGORY, "food", null)).waitingEditsFor("budget", categories))
    }

    @Test
    fun aGroupDeleteReadsGroupsFromRecordsWithQueuedMoves() {
        val move = mutation(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "bonus", null).copy(parentGroupId = "fun")
        val elsewhere = delete("food", "travel").copy(budgetId = "other")
        val groupDelete = mutation(BudgetReorderKind.DELETE_CATEGORY_GROUP, "fun", "food")
        val waiting = queue(move, elsewhere, groupDelete).waitingEditsFor("budget", categories)

        assertEquals(setOf("travel", "gifts", "bonus"), waiting.categoryIds)
        assertEquals(mapOf("travel" to "food", "gifts" to "food", "bonus" to "food"), waiting.transfers)
        assertEquals(setOf("fun"), waiting.groupIds)
    }

    @Test
    fun recordMonthsReadOnlyTheWantedMonthsStillInTheBudget() {
        val months =
            listOf(
                record("budget-month", "2026-12", json = MONTH),
                record("budget-month", "2026-11", json = MONTH),
                record("budget-month", "2026-10", json = MONTH).copy(localDeleted = true),
                record("budget-month", "2026-09", json = MONTH).copy(remoteDeleted = true),
                record("budget-month", "2026-08", json = "not json"),
            )
        val waiting = queue(delete("gifts", "travel")).waitingEditsFor("budget", categories)

        assertEquals(listOf("2026-11", "2026-12"), WaitingEdits().recordMonths(months).map { it.first })
        assertEquals(listOf("2026-12"), WaitingEdits().recordMonths(months) { it == "2026-12" }.map { it.first })
        val december = waiting.recordMonths(months) { it == "2026-12" }.single()
        assertEquals("2026-12", december.first)
        assertEquals(listOf("travel"), december.second.categoryIdsOf())
    }

    private fun JsonObject.categoryIdsOf(): List<String?> =
        (this["categoryGroups"] as JsonArray)
            .flatMap { ((it as JsonObject)["categories"] as JsonArray) }
            .map { (it as JsonObject).stringValue("id") }

    private val categories =
        listOf(
            record("category", "travel", json = """{"id":"travel","cat_group":"fun"}"""),
            record("category", "gifts", json = """{"id":"gifts","cat_group":"fun"}"""),
            record("category", "bonus", json = """{"id":"bonus","cat_group":"income"}"""),
            record("category", "food", json = """{"id":"food","cat_group":"everyday"}"""),
        )

    private fun queue(vararg moves: QueuedBudgetReorder) = moves.fold(BudgetReorderQueueState()) { queue, next -> queue.enqueue(next) }

    private fun delete(
        category: String,
        transferTo: String?,
    ) = mutation(BudgetReorderKind.DELETE_CATEGORY, category, transferTo)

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

    private companion object {
        const val MONTH =
            """{"toBudget":0,"categoryGroups":[{"id":"fun","categories":[""" +
                """{"id":"gifts","budgeted":5000,"spent":-1000,"balance":4000},{"id":"travel","budgeted":1000,"spent":0,"balance":1000}]}]}"""
    }
}
