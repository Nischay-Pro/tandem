package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.isSendingBudgetMutation
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.sync.canDiscardBudgetMutation
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncCenterDiscardTest {
    private fun move(
        kind: BudgetReorderKind,
        itemId: String = "food",
    ) = QueuedBudgetReorder("budget-1", "category-$itemId", kind, itemId, null, emptyList(), null)

    private val rename = move(BudgetReorderKind.RENAME_CATEGORY, "rent").copy(name = "Housing")

    private fun runQueued(
        moves: List<QueuedBudgetReorder>,
        block: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 200L }
            val queue = moves.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
            repository.replaceBudgetMutationQueue(moves.map(::budgetMutationItem), encodeBudgetReorderQueueMetadata(queue))
            val session = TandemMobileSession(TandemApiClient(), database, { 200L })
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            block(session, repository)
            session.stopWork()
        } finally {
            database.close()
        }
    }

    private suspend fun LocalBudgetRepository.awaitStored(operationIds: List<String>) =
        withTimeout(5_000) {
            while (readBudgetMutationQueue().items.map { it.operationId } != operationIds) delay(10)
        }

    private fun TandemMobileSession.queuedIds() = budgetQueue.budgetReorderQueue.moves.map { it.operationId }

    @Test
    fun discardingOneWaitingChangeTakesOnlyThatChange() {
        val hide = move(BudgetReorderKind.HIDE_CATEGORY)
        runQueued(listOf(hide, rename)) { session, repository ->
            assertEquals(listOf(rename), session.budgetQueue.discardedWith(rename.operationId))

            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(listOf(hide.operationId), session.queuedIds())
            assertEquals(emptyList(), session.budgetQueue.discardedWith(rename.operationId))
            repository.awaitStored(listOf(hide.operationId))
        }
    }

    @Test
    fun discardingTheLastWaitingChangeEmptiesTheQueue() =
        runQueued(listOf(rename)) { session, repository ->
            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(emptyList(), session.queuedIds())
            val queue = session.budgetQueue.budgetReorderQueue
            assertEquals(0, queue.statusFor("budget-1", rename.scopeId).pendingCount)
            repository.awaitStored(emptyList())
        }

    @Test
    fun discardingAWaitingDeleteAtTheHeadTakesItsUndoToo() {
        val delete = move(BudgetReorderKind.DELETE_CATEGORY).copy(targetId = "groceries")
        val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
        runQueued(listOf(delete, restore, rename)) { session, repository ->
            assertEquals(listOf(delete, restore), session.budgetQueue.discardedWith(delete.operationId))

            session.conflicts.discardWrite("budget-1", delete.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(emptySet(), session.budgetQueue.budgetReorderQueue.deletedCategoryIdsFor("budget-1"))
            repository.awaitStored(listOf(rename.operationId))
        }
    }

    @Test
    fun discardingAWaitingGroupCreateTakesTheChangesThatNeedIt() {
        val create =
            QueuedBudgetReorder("budget-1", "groups", BudgetReorderKind.CREATE_CATEGORY_GROUP, "local-bills", null, emptyList(), null)
                .copy(name = "Bills")
        val inGroup =
            move(BudgetReorderKind.CREATE_CATEGORY, "local-power")
                .copy(scopeId = "local-bills", name = "Power", parentGroupId = "local-bills")
        runQueued(listOf(rename, create, inGroup)) { session, repository ->
            assertEquals(listOf(create, inGroup), session.budgetQueue.discardedWith(create.operationId))

            session.conflicts.discardWrite("budget-1", create.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            repository.awaitStored(listOf(rename.operationId))
        }
    }

    @Test
    fun aChangeBeingSentCanNotBeDiscarded() =
        runQueued(listOf(rename)) { session, repository ->
            val state = AppState()
            val queued = checkNotNull(repository.findWrite(rename.operationId))
            assertTrue(canDiscardBudgetMutation(queued, state, session))
            session.budgetQueue.sendingBudgetMutationOperationId = rename.operationId
            assertTrue(session.budgetQueue.isSendingBudgetMutation(rename.operationId))
            assertFalse(canDiscardBudgetMutation(queued, state, session))
            session.budgetQueue.sendingBudgetMutationOperationId = null

            assertTrue(repository.beginBudgetMutation(rename.operationId))
            val sending = checkNotNull(repository.findWrite(rename.operationId))
            assertEquals(SENDING_STATUS, sending.status)
            assertFalse(canDiscardBudgetMutation(sending, state, session))

            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(uiText(Res.string.session_discard_started_syncing), session.transactionWriteMessage)
        }

    @Test
    fun readOnlyModeKeepsWaitingChanges() =
        runQueued(listOf(rename)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(rename.operationId))
            assertEquals(QUEUED_STATUS, queued.status)
            assertFalse(canDiscardBudgetMutation(queued, AppState().apply { lockEditing = true }, session))
            session.setReadOnlyMode(true)

            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(uiText(Res.string.session_read_only_mode), session.transactionWriteMessage)
            assertEquals(QUEUED_STATUS, repository.findWrite(rename.operationId)?.status)
        }

    @Test
    fun discardingAChangeNoLongerQueuedChangesNothing() {
        val queue = BudgetReorderQueueState().enqueue(rename)
        assertEquals(queue, queue.discardUnsentOperation("gone"))
    }
}
