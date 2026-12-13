package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitError = CancellationException("cancelled")

                val duringSubmit = runCatching { coordinator.synchronize(BUDGET) }.exceptionOrNull()

                assertTrue(duringSubmit is CancellationException)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals("sync-cancelled", repository.readSyncState(BUDGET)?.lastErrorCode)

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
                assertEquals("sync-cancelled", repository.readSyncState(BUDGET)?.lastErrorCode)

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
}
