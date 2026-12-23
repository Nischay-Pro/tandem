package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueueStateChoicesTest {
    private val message = "Changed elsewhere".asUiText()

    private fun edit(
        kind: BudgetReorderKind,
        item: String,
        month: String? = "2026-11",
        undoes: String? = null,
    ) = QueuedBudgetReorder(
        "budget-1",
        "scope",
        kind,
        item,
        null,
        emptyList(),
        null,
        payloadJson = month?.let { """{"month":"$it"}""" },
        undoes = undoes,
    )

    private fun amount(
        category: String,
        month: String = "2026-11",
    ) = edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, category, month)

    private fun copy(month: String = "2026-11") = edit(BudgetReorderKind.COPY_BUDGET_MONTH, month, month)

    private fun queue(vararg edits: QueuedBudgetReorder) = edits.fold(BudgetReorderQueueState()) { queue, edit -> queue.enqueue(edit) }

    @Test
    fun onlyTheSameSingleThingReplacesAnEarlierEdit() {
        val food = amount("food")
        assertTrue(amount("food").replaces(food))
        assertFalse(amount("rent").replaces(food))
        assertFalse(amount("food", "2026-12").replaces(food))
        assertFalse(edit(BudgetReorderKind.SET_CATEGORY_CARRYOVER, "food").replaces(food))
        assertFalse(amount("food").copy(budgetId = "budget-2").replaces(food))
        assertFalse(copy().replaces(copy()))
        assertTrue(edit(BudgetReorderKind.SHOW_CATEGORY, "food", null).replaces(edit(BudgetReorderKind.HIDE_CATEGORY, "food", null)))
    }

    @Test
    fun editsOfAMonthStayBehindOneThatWritesSeveralOfItsAmounts() {
        assertTrue(amount("food").staysBehind(copy()))
        assertTrue(copy().staysBehind(amount("food")))
        assertFalse(amount("food").staysBehind(amount("rent")))
        assertFalse(amount("food", "2026-12").staysBehind(copy()))
        assertTrue(copy("2026-12").staysBehind(amount("food")), "copying reads the month before")
        assertTrue(amount("food").staysBehind(copy("2026-12")), "or the copy would read the later amount")
        assertFalse(edit(BudgetReorderKind.SET_CATEGORY_NOTE, "food", null).staysBehind(copy()))
        assertFalse(copy().copy(payloadJson = null).staysBehind(copy()))
    }

    @Test
    fun aStoppedEditWaitsWithTheMonthsEditsBehindItAndTheRestGoesOn() {
        val copy = copy()
        val food = amount("food")
        val note = edit(BudgetReorderKind.SET_CATEGORY_NOTE, "food", null)
        val stopped = queue(copy, food, note).stopForNewerChange(copy, message)

        assertEquals(listOf(copy), stopped.awaitingChoice)
        assertEquals(message, stopped.statusFor("budget-1", "scope").message)
        assertEquals(setOf(food), stopped.heldMoves())
        assertEquals(listOf(note, food), stopped.withUnheldFirst { true }?.moves)
        assertNull(stopped.withUnheldFirst { false })
        assertNull(queue(food).withUnheldFirst { true })

        val chosen = copy.copy(operationId = "chosen")
        val again = stopped.copy(moves = listOf(note, food)).enqueueChosen(copy.operationId, chosen)
        assertEquals(listOf(note, chosen, food), again.moves)
        assertEquals(emptySet(), again.heldMoves())
        assertEquals(emptySet(), stopped.discardOperation(copy.operationId).heldMoves())
    }

    private fun deleteInto(
        target: String?,
        kind: BudgetReorderKind = BudgetReorderKind.DELETE_CATEGORY,
    ) = edit(kind, "food", null).copy(targetId = target)

    private fun note() = edit(BudgetReorderKind.SET_CATEGORY_NOTE, "food", null)

    private fun templates() = edit(BudgetReorderKind.APPLY_GOAL_TEMPLATES, "2026-11")

    /** What still waits when [first] needs review and [later] were made after it. */
    private fun heldBehind(
        first: QueuedBudgetReorder,
        vararg later: QueuedBudgetReorder,
    ) = queue(first, *later).stopForNewerChange(first, message).heldMoves().toList()

    @Test
    fun anAmountMadeAfterADeleteIntoItsCategoryWaitsForTheDelete() {
        val rent = amount("rent", "2027-03")
        assertEquals(listOf(rent), heldBehind(deleteInto("rent"), rent))
        assertEquals(listOf(rent), heldBehind(deleteInto("rent", BudgetReorderKind.DELETE_CATEGORY_GROUP), rent))
        assertEquals(emptyList(), heldBehind(deleteInto(null), rent), "nothing is moved into another category")
        val type = edit(BudgetReorderKind.SET_BUDGET_TYPE, "budget-type", null)
        assertEquals(listOf(rent), heldBehind(type, rent))
        assertEquals(emptyList(), heldBehind(type, note()))
    }

    @Test
    fun aDeleteIntoAnotherCategoryWaitsBehindTheAmountsMadeBeforeIt() {
        val food = amount("food")
        val delete = deleteInto("rent")
        val restore = edit(BudgetReorderKind.RESTORE_CATEGORY, "food", null)
        assertEquals(listOf(food, delete, restore), heldBehind(copy(), food, delete, restore))
    }

    @Test
    fun templatesAndTheNotesTheyReadKeepTheirOrder() {
        val templates = templates()
        val note = note()
        assertEquals(listOf(templates, note), heldBehind(copy(), templates, note))
        assertEquals(listOf(templates), heldBehind(note, templates))
        assertEquals(emptyList(), heldBehind(copy(), note))
    }

    @Test
    fun noTwoEditsWaitForEachOther() {
        val kinds = listOf(copy(), copy("2026-12"), templates(), note(), amount("food"), amount("rent", "2026-12"), deleteInto("rent"))
        for (first in kinds) {
            for (second in kinds - first) {
                assertEquals(first.staysBehind(second), second.staysBehind(first), "${first.kind} and ${second.kind}")
                assertTrue(first !in queue(first, second).stopForNewerChange(first, message).heldMoves())
                assertEquals(emptySet(), queue(first, second).heldMoves(), "nothing waits once every choice is made")
            }
        }
    }

    @Test
    fun anUnsentDeleteOrTemplateIsTakenBackWhateverFollowsIt() {
        assertFalse(amount("rent").buildsOn(deleteInto("rent")))
        assertFalse(deleteInto("rent").buildsOn(amount("food")))
        assertFalse(note().buildsOn(templates()))
        assertTrue(templates().buildsOn(note()))
        assertTrue(amount("food").buildsOn(copy()))
    }

    @Test
    fun nobodyIsAskedAboutAnEditALaterOneReplacesOrTakesBack() {
        val first = amount("food")
        val second = amount("food")
        val replaced = queue(first, second).stopForNewerChange(first, message)
        assertEquals(listOf(second), replaced.moves)
        assertEquals(emptyList(), replaced.awaitingChoice)

        val move = edit(BudgetReorderKind.MOVE_BUDGET_MONEY, "a:b")
        val undo = edit(BudgetReorderKind.MOVE_BUDGET_MONEY, "b:a", undoes = move.operationId)
        val undone = queue(move, undo).stopForNewerChange(move, message)
        assertEquals(emptyList(), undone.moves + undone.awaitingChoice)

        val delete = edit(BudgetReorderKind.DELETE_CATEGORY, "food", null)
        val restore = edit(BudgetReorderKind.RESTORE_CATEGORY, "food", null)
        val kept = queue(delete, restore).stopForNewerChange(delete, message)
        assertEquals(emptyList(), kept.moves + kept.awaitingChoice)
        assertEquals(emptySet(), kept.deletedCategoryIdsFor("budget-1"))
    }

    @Test
    fun anEditALaterOneReplacesStillWaitsWhenAnEditInBetweenWorksFromIt() {
        val first = note()
        val templates = templates()
        val waiting = queue(first, templates, note()).stopForNewerChange(first, message)
        assertEquals(listOf(first), waiting.awaitingChoice)
        assertEquals(setOf(templates), waiting.heldMoves().intersect(setOf(templates)))

        val amount = amount("food")
        val unrelated = queue(first, amount, note()).stopForNewerChange(first, message)
        assertEquals(emptyList(), unrelated.awaitingChoice)
        assertEquals(2, unrelated.moves.size)
    }

    @Test
    fun aNewEditOfTheSameThingAnswersTheChoice() {
        val food = amount("food")
        val waiting = queue(food).stopForNewerChange(food, message)
        assertEquals(listOf(food), waiting.answeredBy(listOf(amount("rent"), amount("food"))))
        assertEquals(emptyList(), waiting.answeredBy(listOf(amount("rent"))))
        assertEquals(emptyList(), waiting.withoutChoice(food.operationId).awaitingChoice)
        assertEquals(
            listOf("later"),
            waiting.enqueueChosen(food.operationId, food.copy(operationId = "later")).moves.map { it.operationId },
        )
    }
}
