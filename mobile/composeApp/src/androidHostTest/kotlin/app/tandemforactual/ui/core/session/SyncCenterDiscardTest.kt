package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.WaitingDiscardBlock
import app.tandemforactual.ui.core.session.budget.discardWaitingBudgetMutation
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.isSendingBudgetMutation
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.undoBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budget.waitingDiscardBlock
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.sync.discardOffReason
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_in_use
import app.tandemforactual.ui.generated.resources.session_discard_maybe_in_actual
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_discard_verify_failed
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
            assertNull(discardOffReason(queued, state, session))
            session.budgetQueue.sendingBudgetMutationOperationId = rename.operationId
            assertTrue(session.budgetQueue.isSendingBudgetMutation(rename.operationId))
            assertEquals(Res.string.session_discard_started_syncing, discardOffReason(queued, state, session))
            session.conflicts.discardWrite("budget-1", rename.operationId)
            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(QUEUED_STATUS, repository.findWrite(rename.operationId)?.status)
            session.budgetQueue.sendingBudgetMutationOperationId = null

            assertTrue(repository.beginBudgetMutation(rename.operationId))
            val sending = checkNotNull(repository.findWrite(rename.operationId))
            assertEquals(SENDING_STATUS, sending.status)
            assertEquals(Res.string.session_discard_started_syncing, discardOffReason(sending, state, session))

            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(uiText(Res.string.session_discard_started_syncing), session.transactionWriteMessage)
        }

    @Test
    fun readOnlyModeKeepsWaitingChanges() =
        runQueued(listOf(rename)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(rename.operationId))
            assertEquals(QUEUED_STATUS, queued.status)
            assertEquals(Res.string.session_read_only_mode, discardOffReason(queued, AppState().apply { lockEditing = true }, session))
            session.setReadOnlyMode(true)

            session.conflicts.discardWrite("budget-1", rename.operationId)

            assertEquals(listOf(rename.operationId), session.queuedIds())
            assertEquals(uiText(Res.string.session_read_only_mode), session.transactionWriteMessage)
            assertEquals(QUEUED_STATUS, repository.findWrite(rename.operationId)?.status)
        }

    @Test
    fun aChangeTandemTriedToSendStaysAfterTheQueueIsSavedAndReloaded() =
        runBlocking {
            val delete = move(BudgetReorderKind.DELETE_CATEGORY).copy(targetId = "groceries")
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val queue = BudgetReorderQueueState().enqueue(delete)
                repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(delete)), encodeBudgetReorderQueueMetadata(queue))
                val first = TandemMobileSession(TandemApiClient(), database, { 200L })
                assertTrue(first.budgetQueue.restoreBudgetReorderQueue())
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.returnBudgetMutationToQueue(delete.operationId, "network")
                first.budgetQueue.persistCurrentBudgetReorderQueue()
                first.stopWork()

                val session = TandemMobileSession(TandemApiClient(), database, { 200L })
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                val requeued = checkNotNull(repository.findWrite(delete.operationId))
                assertEquals(QUEUED_STATUS, requeued.status)
                assertEquals(1, requeued.attemptCount)
                assertEquals(Res.string.session_discard_maybe_in_actual, discardOffReason(requeued, AppState(), session))

                session.conflicts.discardWrite("budget-1", delete.operationId)

                assertEquals(listOf(delete.operationId), session.queuedIds())
                assertEquals(QUEUED_STATUS, repository.findWrite(delete.operationId)?.status)
                assertEquals(uiText(Res.string.session_discard_maybe_in_actual), session.transactionWriteMessage)

                session.budgetQueue.undoBudgetCategoryDelete("budget-1", delete.itemId, delete.operationId, null)

                assertEquals(delete.operationId, session.queuedIds().first())
                assertEquals(
                    BudgetReorderKind.RESTORE_CATEGORY,
                    session.budgetQueue.budgetReorderQueue.moves
                        .last()
                        .kind,
                )
                assertEquals(QUEUED_STATUS, repository.findWrite(delete.operationId)?.status)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aChangeIsKeptUntilTheQueueIsLoaded() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val queue = BudgetReorderQueueState().enqueue(rename)
                repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(rename)), encodeBudgetReorderQueueMetadata(queue))
                val session = TandemMobileSession(TandemApiClient(), database, { 200L })
                val queued = checkNotNull(repository.findWrite(rename.operationId))
                assertEquals(WaitingDiscardBlock.UNVERIFIED, session.budgetQueue.waitingDiscardBlock(queued, emptyList()))
                assertEquals(Res.string.session_discard_verify_failed, discardOffReason(queued, AppState(), session))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aChangeActualAppliedThatWaitsToRefreshCanNotBeDiscarded() {
        val applied = rename.copy(refreshOnly = true)
        val refresh = move(BudgetReorderKind.REFRESH_CATEGORY_CREATE, "power")
        runQueued(listOf(applied, refresh)) { session, repository ->
            listOf(applied, refresh).forEach { change ->
                val queued = checkNotNull(repository.findWrite(change.operationId))
                assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, session.budgetQueue.waitingDiscardBlock(queued, emptyList()))
            }
        }
    }

    @Test
    fun aNewCategoryThatAnotherChangeUsesCanNotBeDiscarded() {
        val create = move(BudgetReorderKind.CREATE_CATEGORY, "local-category-power").copy(name = "Power")
        val renameNew = move(BudgetReorderKind.RENAME_CATEGORY, "local-category-power").copy(name = "Electricity")
        runQueued(listOf(create, renameNew)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(create.operationId))
            assertEquals(Res.string.session_discard_in_use, discardOffReason(queued, AppState(), session))

            session.conflicts.discardWrite("budget-1", create.operationId)

            assertEquals(listOf(create.operationId, renameNew.operationId), session.queuedIds())
            assertEquals(uiText(Res.string.session_discard_in_use), session.transactionWriteMessage)
        }
    }

    @Test
    fun aNewCategoryAWaitingTransactionUsesCanNotBeDiscarded() {
        val create = move(BudgetReorderKind.CREATE_CATEGORY, "local-category-power").copy(name = "Power")
        runQueued(listOf(create)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(create.operationId))
            assertNull(session.budgetQueue.waitingDiscardBlock(queued, emptyList()))
            val transaction =
                queued.copy(
                    operationId = "transaction-write",
                    recordType = TRANSACTION_RECORD,
                    patchJson = """{"category":"local-category-power"}""",
                )
            assertEquals(WaitingDiscardBlock.IN_USE, session.budgetQueue.waitingDiscardBlock(queued, listOf(transaction)))
            val elsewhere = transaction.copy(budgetId = "budget-2")
            assertNull(session.budgetQueue.waitingDiscardBlock(queued, listOf(elsewhere, transaction.copy(status = "committed"))))
        }
    }

    @Test
    fun aChangeMissingFromThisDeviceIsReportedAsSyncing() =
        runQueued(listOf(rename)) { session, repository ->
            assertEquals(WaitingDiscardBlock.SENDING, session.budgetQueue.discardWaitingBudgetMutation(repository, "gone"))
        }

    @Test
    fun discardingAChangeNoLongerQueuedChangesNothing() {
        val queue = BudgetReorderQueueState().enqueue(rename)
        assertEquals(queue, queue.discardUnsentOperation("gone"))
    }
}
