package app.tandemforactual.data.store

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BudgetSyncUncertainWriteTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun anUncertainDeleteFoundConflictingWithARowActualAlreadyDeletedIsCommitted() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val delete = updateRequest(action = LocalWriteAction.DELETE, patch = "{}", optimistic = null)
                repository.enqueueWrite(delete)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(delete.operationId, "network-error")
                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.CONFLICT) }
                remote.transactionHandler = { _, _, _ -> null }

                val result =
                    coordinator.synchronize(BUDGET, sendQueuedWrites = false, reconcileUncertainOperationId = delete.operationId)

                assertEquals(1, result.writesCommitted)
                assertEquals(0, result.writesConflicted)
                assertEquals("committed", database.outboxDao().find(delete.operationId)?.status)
                assertTrue(repository.findRecord(BUDGET, "transaction", TXN)?.remoteDeleted == true)
            } finally {
                database.close()
            }
        }

    @Test
    fun statusOnlyCheckReconcilesOneUncertainWriteWithoutSendingQueuedWrites() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote =
                    FakeBudgetSyncRemote(
                        snapshot(records = listOf(transaction(), transaction("txn-2"))),
                    )
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val changeFeedReadsBeforeCheck = remote.changeRequests.size

                val uncertainRequest = updateRequest()
                val queuedRequest =
                    updateRequest(
                        operationId = "queued-operation",
                        idempotencyKey = "queued-key",
                        recordId = "txn-2",
                    ).copy(createdAtEpochMs = 200L)
                repository.enqueueWrite(uncertainRequest)
                repository.enqueueWrite(queuedRequest)
                assertEquals(uncertainRequest.operationId, repository.claimNextWrite(BUDGET)?.operationId)
                repository.markWriteUncertain(uncertainRequest.operationId, "network-error")
                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }

                val result =
                    coordinator.synchronize(
                        BUDGET,
                        encryptionPassword = "budget-secret",
                        sendQueuedWrites = false,
                        reconcileUncertainOperationId = uncertainRequest.operationId,
                    )

                assertEquals(1, result.writesCommitted)
                assertEquals(1, remote.operationPolls)
                assertEquals(listOf<String?>("budget-secret"), remote.operationPasswords)
                assertEquals(changeFeedReadsBeforeCheck + 2, remote.changeRequests.size)
                assertEquals(0, remote.submitCount)
                assertEquals("committed", database.outboxDao().find(uncertainRequest.operationId)?.status)
                assertEquals("queued", database.outboxDao().find(queuedRequest.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun statusOnlyCheckReportsLookupFailureAndKeepsTheOperationUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "network-error")
                remote.readOperationError = BudgetSyncRemoteException("http-503", 503)

                val result =
                    coordinator.synchronize(
                        BUDGET,
                        sendQueuedWrites = false,
                        reconcileUncertainOperationId = request.operationId,
                    )

                assertEquals(1, result.writesUncertain)
                assertEquals("http-503", result.operationStatusErrorCode)
                assertEquals("uncertain", database.outboxDao().find(request.operationId)?.status)
                assertEquals(1, remote.operationPolls)
                assertEquals(0, remote.submitCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun statusOnlyCheckKeepsSuccessfulUncertainStatusDistinctFromLookupFailure() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")
                remote.operationHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.UNCERTAIN, "claim-lease-expired")
                }

                val result =
                    coordinator.synchronize(
                        BUDGET,
                        sendQueuedWrites = false,
                        reconcileUncertainOperationId = request.operationId,
                    )

                val preserved = repository.findWrite(request.operationId)
                assertEquals(1, result.writesUncertain)
                assertEquals(null, result.operationStatusErrorCode)
                assertEquals("uncertain", preserved?.status)
                assertEquals("claim-lease-expired", preserved?.lastErrorCode)
                assertEquals(1, remote.operationPolls)
                assertEquals(0, remote.submitCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWriteRequiresExplicitRetryAndReusesItsIdempotencyIdentity() =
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
                remote.readOperationError = BudgetSyncRemoteException("http-404", 404)

                val uncertain = coordinator.synchronize(BUDGET)
                assertEquals(1, uncertain.writesUncertain)
                assertEquals(1, remote.submitCount)

                val queued = repository.retryUncertainWrite(request.operationId)
                assertEquals("queued", queued.status)
                assertEquals(request.operationId, queued.operationId)
                assertEquals(request.idempotencyKey, queued.idempotencyKey)
                remote.submitError = null
                remote.readOperationError = null
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }

                val retried = coordinator.synchronize(BUDGET)

                assertEquals(1, retried.writesCommitted)
                assertEquals(listOf(request.operationId, request.operationId), remote.submittedOperations.map { it.operationId })
                assertEquals(listOf(request.idempotencyKey, request.idempotencyKey), remote.submittedOperations.map { it.idempotencyKey })
                assertEquals(2, database.outboxDao().find(request.operationId)?.attemptCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWriteIsDiscardedLocallyOnlyAfterServerConfirmation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")
                remote.discardHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.REJECTED, "discarded-by-user")
                }

                val result = coordinator.discardUncertainWrite(BUDGET, request.operationId)

                assertEquals(RemoteOperationStatus.REJECTED, result.status)
                assertEquals("discarded-by-user", result.errorCode)
                assertEquals(1, remote.discardCount)
                assertEquals("discarded", repository.findWrite(request.operationId)?.status)
                assertNull(repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWriteDiscardRequiresMatchingLocalAndServerOperations() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)

                val missing =
                    runCatching { coordinator.discardUncertainWrite(BUDGET, "missing-operation") }
                        .exceptionOrNull()
                assertTrue(missing is NoSuchElementException)

                val request = updateRequest()
                repository.enqueueWrite(request)
                val queued =
                    runCatching { coordinator.discardUncertainWrite(BUDGET, request.operationId) }
                        .exceptionOrNull()
                assertTrue(queued is InvalidLocalWriteException)

                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")
                remote.discardHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.REJECTED, "discarded-by-user")
                        .copy(transactionId = "other-transaction")
                }
                val mismatch =
                    runCatching { coordinator.discardUncertainWrite(BUDGET, request.operationId) }
                        .exceptionOrNull()

                assertTrue(mismatch is BudgetSyncProtocolException)
                assertEquals("uncertain", repository.findWrite(request.operationId)?.status)
                assertEquals(1, remote.discardCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWriteRemainsLocalWhenServerCannotConfirmDiscard() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")
                remote.discardError = BudgetSyncRemoteException("network-error")

                val error =
                    runCatching { coordinator.discardUncertainWrite(BUDGET, request.operationId) }
                        .exceptionOrNull()

                assertTrue(error is BudgetSyncRemoteException)
                assertEquals(1, remote.discardCount)
                assertEquals("uncertain", repository.findWrite(request.operationId)?.status)
                assertEquals(
                    """{"id":"txn-1","amount":1200}""",
                    repository.findRecord(BUDGET, "transaction", TXN)?.localJson,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWriteRemainsLocalWhenServerReportsItStillUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")

                val result = coordinator.discardUncertainWrite(BUDGET, request.operationId)

                assertEquals(RemoteOperationStatus.UNCERTAIN, result.status)
                assertEquals("uncertain", repository.findWrite(request.operationId)?.status)
                assertEquals(
                    """{"id":"txn-1","amount":1200}""",
                    repository.findRecord(BUDGET, "transaction", TXN)?.localJson,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun statusCheckAppliesAServerConfirmedUncertainDiscard() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "claim-lease-expired")
                remote.operationHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.REJECTED, "discarded-by-user")
                }

                val result =
                    coordinator.synchronize(
                        BUDGET,
                        sendQueuedWrites = false,
                        reconcileUncertainOperationId = request.operationId,
                    )

                assertEquals(1, result.writesRejected)
                assertEquals("discarded", repository.findWrite(request.operationId)?.status)
                assertNull(repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun interruptedSendIsRecoveredAndPolledAfterDatabaseReopen() =
        runBlocking {
            val file = File.createTempFile("tandem-sync-", ".db")
            file.delete()
            val firstDatabase = persistentDatabase(file.absolutePath)
            var firstDatabaseClosed = false
            try {
                val firstRepository = LocalBudgetRepository(firstDatabase) { 100L }
                firstRepository.applyFullSnapshot(BUDGET, GENERATION, "1", null, listOf(transaction()))
                val request = updateRequest()
                firstRepository.enqueueWrite(request)
                firstRepository.claimNextWrite(BUDGET)
                firstDatabase.close()
                firstDatabaseClosed = true

                val reopenedDatabase = persistentDatabase(file.absolutePath)
                try {
                    val repository = LocalBudgetRepository(reopenedDatabase) { 200L }
                    val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                    remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.COMMITTED) }
                    remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }

                    val result = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET)

                    assertEquals(1, result.writesCommitted)
                    assertEquals(1, remote.operationPolls)
                    assertEquals(0, remote.submitCount)
                    assertEquals("committed", reopenedDatabase.outboxDao().find(request.operationId)?.status)
                    assertEquals(1, reopenedDatabase.outboxDao().find(request.operationId)?.attemptCount)
                    assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
                } finally {
                    reopenedDatabase.close()
                }
            } finally {
                if (!firstDatabaseClosed) {
                    firstDatabase.close()
                }
                File(file.absolutePath + "-wal").delete()
                File(file.absolutePath + "-shm").delete()
                file.delete()
            }
        }

    @Test
    fun statusOnlySyncRejectsInvalidOperationOptions() =
        runBlocking {
            val database = newDatabase()
            try {
                val coordinator =
                    BudgetSyncCoordinator(
                        LocalBudgetRepository(database) { 100L },
                        FakeBudgetSyncRemote(snapshot(records = emptyList())),
                    )

                val blankOperation =
                    runCatching {
                        coordinator.synchronize(BUDGET, reconcileUncertainOperationId = " ")
                    }.exceptionOrNull()
                val queuedWriteCheck =
                    runCatching {
                        coordinator.synchronize(BUDGET, reconcileUncertainOperationId = WRITE_OPERATION)
                    }.exceptionOrNull()

                assertEquals("Operation ID must not be blank", blankOperation?.message)
                assertEquals("A status-only check cannot send queued writes", queuedWriteCheck?.message)
            } finally {
                database.close()
            }
        }

    @Test
    fun statusCheckRequeuesAnUncertainWriteWhenTheServerStillReportsQueued() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(request.operationId, "status-check-needed")
                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.QUEUED) }

                val result =
                    coordinator.synchronize(
                        BUDGET,
                        sendQueuedWrites = false,
                        reconcileUncertainOperationId = request.operationId,
                    )

                assertEquals("queued", repository.findWrite(request.operationId)?.status)
                assertEquals(0, remote.submitCount)
                assertEquals(1, remote.operationPolls)
                assertEquals(0, result.writesUncertain)
            } finally {
                database.close()
            }
        }
}
