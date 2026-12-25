package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertEquals

class CreatedIdsInQueueTest {
    private fun move(
        kind: BudgetReorderKind,
        id: String,
        targetId: String? = null,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget", "payees", kind, id, targetId, emptyList(), null, payloadJson = payload)

    @Test
    fun editsMadeAfterTheCreateFinishedPointAtTheRealPayee() {
        val before = move(BudgetReorderKind.RENAME_PAYEE, "payee-old")
        val merge = move(BudgetReorderKind.MERGE_PAYEE, "payee-old", "local-payee-1", """{"targetPayeeId":"local-payee-1"}""")
        val state = BudgetReorderQueueState(moves = listOf(before, merge))

        val next = state.withCreatedIds(mapOf("local-payee-1" to "payee-real"), previous = listOf(before))

        assertEquals(before, next.moves.first())
        assertEquals("payee-real", next.moves.last().targetId)
        assertEquals("""{"targetPayeeId":"payee-real"}""", next.moves.last().payloadJson)
    }

    @Test
    fun theQueueIsLeftAloneWhenNothingWasCreated() {
        val state = BudgetReorderQueueState(moves = listOf(move(BudgetReorderKind.RENAME_PAYEE, "local-payee-1")))

        assertEquals(state, state.withCreatedIds(emptyMap(), previous = emptyList()))
    }
}
