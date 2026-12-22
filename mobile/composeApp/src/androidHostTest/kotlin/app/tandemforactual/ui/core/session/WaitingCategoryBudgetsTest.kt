package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.hasWaitingBudget
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WaitingCategoryBudgetsTest {
    private fun move(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget-1", "scope-$itemId", kind, itemId, null, emptyList(), null, payloadJson = payload)

    private fun amount(
        minor: Long,
        month: String = "2026-12",
    ) = move(BudgetReorderKind.SET_CATEGORY_AMOUNT, "gym", """{"month":"$month","amountMinor":$minor}""")

    private fun moveMoney(
        from: String,
        to: String,
        assignments: String = "",
    ) = move(
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        "$from:$to",
        """{"month":"2026-12","fromCategoryId":"$from","toCategoryId":"$to","amountMinor":500$assignments}""",
    )

    private fun waiting(
        vararg moves: QueuedBudgetReorder,
        budgetId: String = "budget-1",
        categoryId: String = "gym",
        unknown: QueuedBudgetReorder? = null,
    ): Boolean {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.budgetQueue.budgetReorderQueueState = moves.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
        session.pendingWrites =
            listOfNotNull(unknown).map { move ->
                pendingTransactionWrite(action = move.kind.name, status = UNCERTAIN_STATUS)
                    .copy(operationId = move.operationId, recordType = BUDGET_MUTATION_RECORD)
            }
        return session.budgetQueue.hasWaitingBudget(budgetId, setOf(categoryId, "spare"))
    }

    @Test
    fun aWaitingAmountCountsUntilItGoesBackToZeroInEveryMonth() {
        assertFalse(waiting())
        assertTrue(waiting(amount(500)))
        assertTrue(waiting(amount(-500)))
        assertFalse(waiting(amount(0)))
        assertTrue(waiting(amount(500, "2026-11"), amount(0)))
        assertFalse(waiting(amount(500), categoryId = "rent"))
        assertFalse(waiting(amount(500), budgetId = "budget-2"))
    }

    @Test
    fun anUnknownMoveCountsWhetherOrNotActualHasIt() {
        val out = moveMoney("gym", "rent")
        val back = moveMoney("rent", "gym")
        assertFalse(waiting(out, back))
        assertTrue(waiting(out, back, unknown = out), "without the unknown move the other leaves money there")
        assertTrue(waiting(out, unknown = out))
    }

    @Test
    fun templatesAndMovedMoneyCount() {
        val template =
            move(
                BudgetReorderKind.APPLY_BUDGET_TEMPLATE,
                "2026-12",
                """{"month":"2026-12","assignments":[{"categoryId":"gym","amountMinor":900}]}""",
            )
        assertTrue(waiting(template))
        assertTrue(waiting(moveMoney(TO_BUDGET_ID, "gym")))
        assertTrue(waiting(moveMoney("gym", "rent")))
        val undone = moveMoney("gym", TO_BUDGET_ID, ""","assignments":[{"categoryId":"gym","amountMinor":0}]""")
        assertFalse(waiting(moveMoney(TO_BUDGET_ID, "gym"), undone))
    }

    @Test
    fun aCategoryAnotherOneIsDeletedIntoCountsUnlessThatDeleteIsUndone() {
        val delete = move(BudgetReorderKind.DELETE_CATEGORY, "rent").copy(targetId = "gym")
        assertTrue(waiting(delete))
        assertFalse(waiting(delete, move(BudgetReorderKind.RESTORE_CATEGORY, "rent")))
        assertFalse(waiting(move(BudgetReorderKind.HIDE_CATEGORY, "gym")))
    }
}
