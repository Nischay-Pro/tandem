package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.markScheduleActionUncertain
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Discarding a rejected or unconfirmed change removes it from this device, whatever kind it is. */
@RunWith(RobolectricTestRunner::class)
class RejectedChangeDiscardTest {
    private fun withSession(block: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                block(TandemMobileSession(TandemApiClient(), database, { 200L }), repository)
            } finally {
                database.close()
            }
        }

    /** A queue save finishing late would delete the row the next round writes straight into the database. */
    private suspend fun TandemMobileSession.discardAndAwaitQueueSave(operationId: String) {
        val job = sessionScope.coroutineContext.job
        val running = job.children.toSet()
        conflicts.discardWrite("budget-1", operationId)
        (job.children.toSet() - running).forEach { it.join() }
    }

    private fun schedule(
        id: String,
        action: String,
    ) = LocalScheduleActionOutboxItem(
        operationId = id,
        budgetId = "budget-1",
        scheduleId = "schedule-1",
        action = action,
        payloadJson = """{"expectedNextDate":"2026-11-15"}""",
        createdAtEpochMs = 100L,
    )

    @Test
    fun everyKindOfScheduleChangeIsRemovedWhateverItsStatus() =
        withSession { session, repository ->
            listOf("skip", "post", "unskip", "unpost", "edit", "delete", "complete", "restart").forEach { action ->
                listOf("uncertain", "rejected").forEach { status ->
                    val id = "$action-$status"
                    repository.enqueueScheduleAction(schedule(id, action))
                    assertTrue(repository.beginScheduleAction(id))
                    if (status == "uncertain") {
                        repository.markScheduleActionUncertain(id, "operation_uncertain")
                    } else {
                        repository.markScheduleActionRejected(id, "invalid_request")
                    }

                    session.conflicts.discardWrite("budget-1", id)

                    assertEquals("discarded", repository.findWrite(id)?.status, id)
                }
            }
        }

    @Test
    fun everyKindOfBudgetChangeIsRemovedWhateverItsStatus() =
        withSession { session, repository ->
            BudgetReorderKind.entries
                .filter { it != BudgetReorderKind.SET_ORDER }
                .forEach { kind ->
                    listOf("uncertain", "rejected").forEach { status ->
                        val move = QueuedBudgetReorder("budget-1", "scope-$kind", kind, "item-$kind", null, emptyList(), null)
                        val id = move.operationId
                        val queue = BudgetReorderQueueState().enqueue(move)
                        repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(move)), encodeBudgetReorderQueueMetadata(queue))
                        assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                        assertTrue(repository.beginBudgetMutation(id))
                        if (status == "uncertain") {
                            repository.markBudgetMutationUncertain(id, "operation_uncertain")
                        } else {
                            repository.markBudgetMutationRejected(id, "invalid_request")
                        }

                        session.discardAndAwaitQueueSave(id)

                        assertEquals("discarded", repository.findWrite(id)?.status, "$kind $status")
                    }
                }
        }

    @Test
    fun discardingAnUnconfirmedSkipKeepsTheUnskipBehindIt() =
        withSession { session, repository ->
            repository.enqueueScheduleAction(schedule("skip-1", "skip"))
            assertTrue(repository.beginScheduleAction("skip-1"))
            repository.markScheduleActionUncertain("skip-1", "operation_uncertain")
            repository.enqueueScheduleAction(schedule("unskip-1", "unskip"))

            session.conflicts.discardWrite("budget-1", "skip-1")

            assertEquals("queued", repository.findWrite("unskip-1")?.status)
        }
}
