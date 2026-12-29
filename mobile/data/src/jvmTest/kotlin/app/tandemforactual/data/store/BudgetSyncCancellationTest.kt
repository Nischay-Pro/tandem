package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetSyncStateEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class BudgetSyncCancellationTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun cancellationDuringSubmitAndPollLeavesWritesUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val synced = repository.readSyncState(BUDGET)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitError = CancellationException("cancelled")

                val duringSubmit = runCatching { coordinator.synchronize(BUDGET) }.exceptionOrNull()

                assertTrue(duringSubmit is CancellationException)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(synced, repository.readSyncState(BUDGET))

                val secondDatabase = newDatabase()
                try {
                    val secondRepository = LocalBudgetRepository(secondDatabase) { 100L }
                    val secondRemote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                    val secondCoordinator = BudgetSyncCoordinator(secondRepository, secondRemote)
                    secondCoordinator.synchronize(BUDGET, sendQueuedWrites = false)
                    secondRepository.enqueueWrite(request)
                    secondRemote.submitError = BudgetSyncRemoteException("network-error")
                    secondRemote.readOperationError = CancellationException("cancelled while polling")

                    val duringPoll = runCatching { secondCoordinator.synchronize(BUDGET) }.exceptionOrNull()

                    assertTrue(duringPoll is CancellationException)
                    assertEquals("uncertain", secondRepository.readPendingWrites(BUDGET).single().status)
                    assertEquals("sync-cancelled-during-poll", secondRepository.readPendingWrites(BUDGET).single().lastErrorCode)

                    secondRemote.readOperationError = BudgetSyncRemoteException("temporarily-unavailable", 503)
                    val failedRecovery = secondCoordinator.synchronize(BUDGET)
                    assertEquals(1, failedRecovery.writesUncertain)

                    secondRemote.readOperationError = CancellationException("cancelled during recovery")
                    val duringRecovery = runCatching { secondCoordinator.synchronize(BUDGET) }.exceptionOrNull()
                    assertTrue(duringRecovery is CancellationException)
                    assertEquals("uncertain", secondRepository.readPendingWrites(BUDGET).single().status)
                } finally {
                    secondDatabase.close()
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun realJobCancellationPersistsUncertaintyAndNextSyncRecoversIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val synced = repository.readSyncState(BUDGET)
                val request = updateRequest()
                repository.enqueueWrite(request)
                val submitStarted = CompletableDeferred<Unit>()
                remote.submitHandler = {
                    submitStarted.complete(Unit)
                    awaitCancellation()
                }

                val job = launch { coordinator.synchronize(BUDGET) }
                submitStarted.await()
                job.cancelAndJoin()

                val interrupted = repository.readPendingWrites(BUDGET).single()
                assertEquals("uncertain", interrupted.status)
                assertEquals("sync-cancelled-during-send", interrupted.lastErrorCode)
                assertEquals(synced, repository.readSyncState(BUDGET))

                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                val recovered = coordinator.synchronize(BUDGET)

                assertEquals(1, recovered.writesCommitted)
                assertEquals(1, remote.submitCount)
                assertEquals(1, remote.operationPolls)
                assertEquals("committed", database.outboxDao().find(request.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun cancellationDuringCommittedReadbackLeavesTheWriteUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, _, _ -> throw CancellationException("cancelled during readback") }

                val error = runCatching { coordinator.synchronize(BUDGET) }.exceptionOrNull()

                assertTrue(error is CancellationException)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals("sync-cancelled-during-resolution", repository.readPendingWrites(BUDGET).single().lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun cancellationDuringPolledReadbackLeavesTheWriteUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitError = BudgetSyncRemoteException("network-error")
                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, _, _ -> throw CancellationException("cancelled during polled readback") }

                val error = runCatching { coordinator.synchronize(BUDGET) }.exceptionOrNull()

                assertTrue(error is CancellationException)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals("sync-cancelled-during-resolution", repository.readPendingWrites(BUDGET).single().lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun aStoppedSyncPutsBackTheStateFromBeforeItHoweverOftenItIsStopped() =
        runBlocking {
            val states =
                listOf(
                    state(BudgetSyncStatus.READY, synced = 50L, error = null),
                    state(BudgetSyncStatus.FAILED, synced = 50L, error = "network-error"),
                    state(BudgetSyncStatus.FAILED, synced = null, error = "sync-request-failed"),
                    state(BudgetSyncStatus.NEEDS_FULL_SYNC, synced = 50L, error = "generation-changed"),
                    state(BudgetSyncStatus.NEEDS_FULL_SYNC, synced = 50L, error = "cursor-mismatch"),
                )
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                states.forEach { before ->
                    database.budgetSyncStateDao().put(before)
                    repeat(2) {
                        stopASync(repository)

                        assertEquals(before.copy(lastAttemptAtEpochMs = 100L), repository.readSyncState(BUDGET))
                    }
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun aStoppedFirstSyncLeavesNoStateBehind() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.markSyncFailed(BUDGET, "sync-cancelled")
                assertNull(repository.readSyncState(BUDGET))

                repeat(2) { stopASync(repository) }

                assertNull(repository.readSyncState(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun aSyncStoppedAfterTheAppDiedInOnePutsBackTheStateFromBeforeBoth() =
        runBlocking {
            val before = state(BudgetSyncStatus.FAILED, synced = 50L, error = "network-error")
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                database.budgetSyncStateDao().put(before)
                repository.markSyncStarted(BUDGET)

                stopASync(repository)

                assertEquals(before.copy(lastAttemptAtEpochMs = 100L), repository.readSyncState(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun aSyncStoppedWhileDownloadingTheBudgetAgainStillNeedsToDownloadIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val downloading = CompletableDeferred<Unit>()
                remote.changeHandler = { budgetId, generation, cursor, _, _ ->
                    val moved = checkNotNull(repository.readSyncState(budgetId)).copy(cursor = "moved")
                    database.budgetSyncStateDao().put(moved)
                    RemoteBudgetChangePage(budgetId, generation, cursor, cursor, cursor, false, false, emptyList())
                }
                remote.snapshotHandler = { _, _ ->
                    downloading.complete(Unit)
                    awaitCancellation()
                }

                val job = launch { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }
                downloading.await()
                job.cancelAndJoin()

                assertEquals(BudgetSyncStatus.NEEDS_FULL_SYNC.name, repository.readSyncState(BUDGET)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aDownloadTheServerFlagsAsNeededIsStillNeededAfterItIsStopped() = downloadStoppedThenFinished(GENERATION, resetRequired = true)

    @Test
    fun aDownloadForANewGenerationIsStillNeededAfterItIsStopped() = downloadStoppedThenFinished(GENERATION_2, resetRequired = false)

    private fun downloadStoppedThenFinished(
        generation: String,
        resetRequired: Boolean,
    ): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                remote.changeHandler = { _, _, _, _, _ ->
                    changePage(generation, current = "5", through = "5", next = "5", resetRequired = resetRequired)
                }
                repeat(2) {
                    val downloading = CompletableDeferred<Unit>()
                    remote.snapshotHandler = { _, _ ->
                        downloading.complete(Unit)
                        awaitCancellation()
                    }
                    val job = launch { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }
                    downloading.await()
                    job.cancelAndJoin()

                    val stopped = repository.readSyncState(BUDGET)
                    assertEquals(BudgetSyncStatus.NEEDS_FULL_SYNC.name, stopped?.status)
                    assertEquals("generation-changed", stopped?.lastErrorCode)
                }
                remote.snapshotHandler = { _, _ ->
                    snapshot(generation, "5", listOf(transaction(generation = generation)))
                }

                coordinator.synchronize(BUDGET, sendQueuedWrites = false)

                val finished = repository.readSyncState(BUDGET)
                assertEquals(BudgetSyncStatus.READY.name, finished?.status)
                assertNull(finished?.lastErrorCode)
            } finally {
                database.close()
            }
        }

    /** Starts a sync and stops it while it waits for the server. */
    private suspend fun CoroutineScope.stopASync(repository: LocalBudgetRepository) {
        val waiting = CompletableDeferred<Unit>()
        val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
        remote.snapshotHandler = { _, _ ->
            waiting.complete(Unit)
            awaitCancellation()
        }
        remote.changeHandler = { _, _, _, _, _ ->
            waiting.complete(Unit)
            awaitCancellation()
        }
        val job = launch { BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false) }
        waiting.await()
        assertEquals(BudgetSyncStatus.SYNCING.name, repository.readSyncState(BUDGET)?.status)
        job.cancelAndJoin()
    }

    private fun state(
        status: BudgetSyncStatus,
        synced: Long?,
        error: String?,
    ) = BudgetSyncStateEntity(BUDGET, if (synced == null) "" else GENERATION, synced?.let { "c1" }, status.name, 10L, synced, error)
}
