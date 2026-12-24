package app.tandemforactual.ui

import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.completePayeeCreate
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.encodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.enqueue
import kotlin.test.Test
import kotlin.test.assertEquals

class QueuedPayeeCreateRemapTest {
    private fun move(
        kind: BudgetReorderKind,
        id: String,
        name: String? = null,
        targetId: String? = null,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget", "payees", kind, id, targetId, emptyList(), null, name = name, payloadJson = payload)

    private val create = move(BudgetReorderKind.CREATE_PAYEE, "local-payee-1", "Pay56A")

    private fun queued(vararg later: QueuedBudgetReorder): BudgetReorderQueueState {
        var state = BudgetReorderQueueState().enqueue(create)
        later.forEach { state = state.enqueue(it) }
        return state
    }

    @Test
    fun aRenameQueuedBehindTheCreateFollowsTheServerId() {
        val rename = move(BudgetReorderKind.RENAME_PAYEE, "local-payee-1", "Pay56AC", payload = """{"name":"Pay56AC"}""")

        val done = queued(rename).completePayeeCreate(create, "server-1", refreshFailed = false, message = null)

        assertEquals(listOf("server-1"), done.moves.map { it.itemId })
        assertEquals(BudgetReorderKind.RENAME_PAYEE, done.moves.single().kind)
    }

    @Test
    fun aDeleteAndTwoRenamesQueuedBehindTheCreateAllFollowTheServerId() {
        val done =
            queued(
                move(BudgetReorderKind.RENAME_PAYEE, "local-payee-1", "First"),
                move(BudgetReorderKind.RENAME_PAYEE, "local-payee-1", "Second"),
                move(BudgetReorderKind.DELETE_PAYEE, "local-payee-1"),
            ).completePayeeCreate(create, "server-1", refreshFailed = false, message = null)

        assertEquals(List(3) { "server-1" }, done.moves.map { it.itemId })
        assertEquals(listOf("First", "Second", null), done.moves.map { it.name })
    }

    @Test
    fun aMergeNamingTheNewPayeeAsTargetFollowsTheServerId() {
        val merge =
            move(
                BudgetReorderKind.MERGE_PAYEE,
                "payee-old",
                targetId = "local-payee-1",
                payload = """{"action":"merge","targetPayeeId":"local-payee-1"}""",
            )

        val done = queued(merge).completePayeeCreate(create, "server-1", refreshFailed = false, message = null)

        assertEquals("server-1", done.moves.single().targetId)
        assertEquals("""{"action":"merge","targetPayeeId":"server-1"}""", done.moves.single().payloadJson)
        assertEquals("payee-old", done.moves.single().itemId)
    }

    @Test
    fun theRemappedQueueSurvivesARestartBeforeAndAfterTheCreate() {
        val rename = move(BudgetReorderKind.RENAME_PAYEE, "local-payee-1", "Pay56AC")
        val before = decodeBudgetReorderQueue(encodeBudgetReorderQueue(queued(rename)))

        val done = before.completePayeeCreate(before.moves.first(), "server-1", refreshFailed = true, message = null)
        val after = decodeBudgetReorderQueue(encodeBudgetReorderQueue(done))

        assertEquals(listOf("server-1"), after.moves.map { it.itemId })
        assertEquals("Pay56AC", after.moves.single().name)
    }

    @Test
    fun aCreateThatIsNotFirstInTheQueueChangesNothing() {
        val other = move(BudgetReorderKind.RENAME_PAYEE, "payee-x", "X")
        val state = BudgetReorderQueueState().enqueue(other).enqueue(create)

        assertEquals(state, state.completePayeeCreate(create, "server-1", refreshFailed = false, message = null))
    }
}
