package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class BudgetSyncWriteTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun outboxClaimIsScopedToTheRequestedBudget() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applyFullSnapshot(BUDGET, GENERATION, "1", null, listOf(transaction()))
                repository.applyFullSnapshot("budget-2", GENERATION, "1", null, listOf(transaction().copy(budgetId = "budget-2")))
                val queued = updateRequest().copy(budgetId = "budget-2", operationId = "93cc8887-fdc8-4d80-af19-8354fbfac606")
                repository.enqueueWrite(queued)
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))

                val result = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET)

                assertEquals(0, result.writesCommitted)
                assertEquals(0, remote.submitCount)
                assertEquals("queued", repository.readPendingWrites("budget-2").single().status)
            } finally {
                database.close()
            }
        }

    @Test
    fun ambiguousPostIsPolledAfterReconnectWithoutReposting() =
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

                val disconnected = coordinator.synchronize(BUDGET)

                assertEquals(1, disconnected.writesUncertain)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(1, remote.submitCount)

                remote.submitError = null
                remote.readOperationError = null
                remote.operationHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.COMMITTED)
                }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }

                val reconnected = coordinator.synchronize(BUDGET)

                assertEquals(1, reconnected.writesCommitted)
                assertEquals(1, remote.submitCount)
                assertEquals(2, remote.operationPolls)
                assertEquals(listOf(BUDGET, BUDGET), remote.operationBudgets)
                assertEquals("committed", database.outboxDao().find(request.operationId)?.status)
                assertEquals(1, database.outboxDao().find(request.operationId)?.attemptCount)
                assertNull(repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
                assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
            } finally {
                database.close()
            }
        }

    @Test
    fun transactionWritesWaitForAPayeeOrAccountStillBeingCreated() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                repository.enqueueWrite(updateRequest())
                val create = LocalBudgetMutationOutboxItem("create-payee-1", BUDGET, "CREATE_PAYEE", "payee-new", "{}", 50L)
                repository.replaceBudgetMutationQueue(listOf(create, create.copy(operationId = "other", budgetId = "budget-2")), "{}")
                assertTrue(repository.hasPendingRecordCreate(BUDGET))

                assertEquals(0, coordinator.synchronize(BUDGET).writesCommitted)
                assertEquals(0, remote.submitCount)
                assertEquals("queued", repository.readPendingWrites(BUDGET).single { it.recordType == "transaction" }.status)

                repository.replaceBudgetMutationQueue(listOf(create.copy(operationId = "other", budgetId = "budget-2")), "{}")
                assertFalse(repository.hasPendingRecordCreate(BUDGET))
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                assertEquals(1, coordinator.synchronize(BUDGET).writesCommitted)
            } finally {
                database.close()
            }
        }

    @Test
    fun aCreateQueuedWhileTheSyncIsSendingHoldsTheWritesThatFollowIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction("txn-1"), transaction("txn-2"))))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                repository.enqueueWrite(updateRequest(operationId = "op-a", idempotencyKey = "key-a", recordId = "txn-1"))
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                remote.submitHandler = { operation ->
                    if (operation.operationId == "op-a") {
                        val create = LocalBudgetMutationOutboxItem("create-payee", BUDGET, "CREATE_PAYEE", "local-payee-1", "{}", 50L)
                        repository.replaceBudgetMutationQueue(listOf(create), "{}")
                        repository.enqueueWrite(
                            updateRequest(
                                operationId = "op-b",
                                idempotencyKey = "key-b",
                                recordId = "txn-2",
                                patch = """{"payee":"local-payee-1"}""",
                            ),
                        )
                    }
                    operationResult(operation.operationId, RemoteOperationStatus.COMMITTED)
                }

                val result = coordinator.synchronize(BUDGET)

                assertEquals(1, result.writesCommitted)
                assertEquals(1, remote.submitCount)
                assertEquals("queued", database.outboxDao().find("op-b")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aCreateWaitingOnReviewHoldsBackOnlyWritesThatUseIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val create = LocalBudgetMutationOutboxItem("create-payee-1", BUDGET, "CREATE_PAYEE", "payee-new", "{}", 50L)
                repository.replaceBudgetMutationQueue(listOf(create), "{}")
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find(create.operationId)).copy(status = "uncertain"))
                repository.enqueueWrite(updateRequest(patch = """{"payee":"payee-new"}"""))
                assertTrue(repository.hasPendingRecordCreate(BUDGET))
                assertEquals(0, coordinator.synchronize(BUDGET).writesCommitted)

                outbox.put(checkNotNull(outbox.find(WRITE_OPERATION)).copy(patchJson = "{\"amount\":1200}"))
                assertFalse(repository.hasPendingRecordCreate(BUDGET))
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                assertEquals(1, coordinator.synchronize(BUDGET).writesCommitted)
            } finally {
                database.close()
            }
        }

    @Test
    fun aWriteTheCopyHoldsCanBeDroppedWhenItCanNeverUpload() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                repository.enqueueWrite(updateRequest())
                remote.submitError = BudgetSyncRemoteException("file_has_reset", 400, awaitingUpload = true)
                assertFailsWith<BudgetSyncRemoteException> { coordinator.synchronize(BUDGET) }
                assertFailsWith<InvalidLocalWriteException> { repository.discardWrite(WRITE_OPERATION) }

                assertEquals("discarded", repository.discardWrite(WRITE_OPERATION, evenIfApplied = true).status)
            } finally {
                database.close()
            }
        }

    @Test
    fun writeSavedLocallyButNotUploadedStaysQueued() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                val awaiting = BudgetSyncRemoteException("invalid_credentials", 400, awaitingUpload = true)
                assertFalse(awaiting.isDefinitiveClientError)
                assertTrue(awaiting.isRetryableBeforeSubmission)
                remote.submitError = awaiting

                assertFailsWith<BudgetSyncRemoteException> { coordinator.synchronize(BUDGET) }

                val pending = repository.readPendingWrites(BUDGET).single()
                assertEquals("queued", pending.status)
                assertEquals("invalid_credentials", pending.lastErrorCode)
                assertEquals(0, remote.operationPolls)
                assertEquals(WRITE_OPERATION, pending.serverOperationId)
                assertFailsWith<InvalidLocalWriteException> { repository.discardWrite(WRITE_OPERATION) }

                val next =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "write-2",
                            idempotencyKey = "write-key-2",
                            patch = "{\"amount\":1500}",
                            optimistic = """{"id":"$TXN","amount":1500}""",
                        ),
                    )
                assertFalse(next.replacedUnsent)
                assertEquals(listOf(WRITE_OPERATION, "write-2"), repository.readPendingWrites(BUDGET).map { it.operationId })

                remote.submitError = null
                remote.submittedOperations.clear()
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1500L) }
                assertEquals(2, coordinator.synchronize(BUDGET).writesCommitted)
                assertEquals(listOf(WRITE_OPERATION, "write-2"), remote.submittedOperations.map { it.operationId })
            } finally {
                database.close()
            }
        }

    @Test
    fun separateCoordinatorWaitsInsteadOfRecoveringAnotherCoordinatorsActiveSend() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val foregroundCoordinator = BudgetSyncCoordinator(repository, remote)
                val backgroundCoordinator = BudgetSyncCoordinator(repository, remote)
                foregroundCoordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)

                val submitStarted = CompletableDeferred<Unit>()
                val finishSubmit = CompletableDeferred<Unit>()
                remote.submitHandler = { operation ->
                    submitStarted.complete(Unit)
                    finishSubmit.await()
                    operationResult(operation.operationId, RemoteOperationStatus.COMMITTED)
                }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                val foreground = async { foregroundCoordinator.synchronize(BUDGET) }
                submitStarted.await()

                val background = async { backgroundCoordinator.synchronize(BUDGET) }
                yield()
                assertEquals("sending", repository.readPendingWrites(BUDGET).single().status)

                finishSubmit.complete(Unit)
                assertEquals(1, foreground.await().writesCommitted)
                assertEquals(0, background.await().writesCommitted)
                assertEquals("committed", database.outboxDao().find(request.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun conflictKeepsLocalDraftAndStoresLatestRemoteSnapshot() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitHandler =
                    { operation ->
                        RemoteOperationResult(
                            operationId = operation.operationId,
                            budgetId = BUDGET,
                            transactionId = operation.recordId,
                            status = RemoteOperationStatus.CONFLICT,
                            errorCode = "field-conflict",
                            conflictType = "same-field-edit",
                            conflictingFields = listOf("amount", "category"),
                        )
                    }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1500L) }

                val result = coordinator.synchronize(BUDGET)

                assertEquals(1, result.writesConflicted)
                val conflictedWrite = database.outboxDao().find(request.operationId)
                assertEquals("conflict", conflictedWrite?.status)
                assertEquals(
                    LocalWriteConflictDetails("field-conflict", "same-field-edit", listOf("amount", "category")),
                    parseLocalWriteConflictDetails(conflictedWrite?.lastErrorCode),
                )
                assertEquals(request.optimisticJson, repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
                assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
            } finally {
                database.close()
            }
        }

    @Test
    fun duplicateLocalCreateUsesTheDurableCreateEndpointOnce() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request =
                    updateRequest(
                        operationId = CREATE_OPERATION,
                        idempotencyKey = "create-key",
                        recordId = "tandem:8c88495a-65d9-4531-8392-93bff2c65374",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch =
                            """{"account":"checking","amount":1200,"date":"2026-10-01","payee":null,"category":null,"notes":"","cleared":false}""",
                        optimistic =
                            """{"id":"tandem:8c88495a-65d9-4531-8392-93bff2c65374","amount":1200}""",
                    )
                val first = repository.enqueueWrite(request)
                val duplicate = repository.enqueueWrite(request)
                assertFalse(first.replayed)
                assertTrue(duplicate.replayed)
                remote.submitHandler = { operation ->
                    RemoteOperationResult(
                        operation.operationId,
                        BUDGET,
                        operation.recordId,
                        RemoteOperationStatus.COMMITTED,
                        null,
                    )
                }
                remote.transactionHandler = { _, transactionId, _ ->
                    remoteTransaction(transactionId, "revision-2", 1200L)
                }

                val result = coordinator.synchronize(BUDGET)

                assertEquals(1, result.writesCommitted)
                assertEquals(1, remote.submitCount)
                assertEquals("committed", database.outboxDao().find(CREATE_OPERATION)?.status)
                assertEquals(
                    "tandem:8c88495a-65d9-4531-8392-93bff2c65374",
                    repository.findRecord(BUDGET, "transaction", request.recordId)?.recordId,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteMeetingARowActualAlreadyDeletedIsCommittedWithoutAReview() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val delete = updateRequest(action = LocalWriteAction.DELETE, patch = "{}", optimistic = null)
                repository.enqueueWrite(delete)
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.CONFLICT) }
                remote.transactionHandler = { _, _, _ -> null }

                val summary = coordinator.synchronize(BUDGET)

                assertEquals(0, summary.writesConflicted)
                assertEquals(1, summary.writesCommitted)
                assertEquals("committed", database.outboxDao().find(delete.operationId)?.status)
                assertTrue(repository.findRecord(BUDGET, "transaction", TXN)?.remoteDeleted == true)
            } finally {
                database.close()
            }
        }

    @Test
    fun pendingPostIsPolledAndConflictWithoutRemoteRecordKeepsTheDraft() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.QUEUED) }
                remote.operationHandler = { operationId ->
                    operationResult(operationId, RemoteOperationStatus.APPLYING, "unsafe error code")
                }

                val pending = coordinator.synchronize(BUDGET)

                assertEquals(1, pending.writesUncertain)
                assertEquals("remote-error", repository.readPendingWrites(BUDGET).single().lastErrorCode)
                assertEquals(1, remote.operationPolls)

                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.APPLYING) }
                val stillPending = coordinator.synchronize(BUDGET)
                assertEquals(1, stillPending.writesUncertain)
                assertEquals("remote-operation-pending", repository.readPendingWrites(BUDGET).single().lastErrorCode)

                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.CONFLICT) }
                remote.transactionHandler = { _, _, _ -> null }

                val conflict = coordinator.synchronize(BUDGET)

                assertEquals(1, conflict.writesConflicted)
                assertEquals("remote-conflict", repository.readPendingWrites(BUDGET).single().lastErrorCode)
                assertEquals(request.optimisticJson, repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun rejectedWriteAndCommittedDeleteReachTheirTerminalStates() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val update = updateRequest()
                repository.enqueueWrite(update)
                remote.submitError = BudgetSyncRemoteException("bad-request", 422)

                val rejected = coordinator.synchronize(BUDGET)

                assertEquals(1, rejected.writesRejected)
                assertEquals("bad-request", repository.readPendingWrites(BUDGET).single().lastErrorCode)

                val delete =
                    updateRequest(
                        operationId = "b35a8f22-5b97-4d4c-a235-f9219bdb3a10",
                        idempotencyKey = "delete-key",
                        action = LocalWriteAction.DELETE,
                        patch = "{}",
                        optimistic = null,
                    )
                repository.enqueueWrite(delete)
                remote.submitError = null
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }

                val committed = coordinator.synchronize(BUDGET)

                assertEquals(1, committed.writesCommitted)
                assertEquals("committed", database.outboxDao().find(delete.operationId)?.status)
                assertTrue(repository.findRecord(BUDGET, "transaction", TXN)?.remoteDeleted == true)
            } finally {
                database.close()
            }
        }

    @Test
    fun authenticationAndScopeFailuresKeepTheDraftQueuedForRetry() =
        runBlocking {
            listOf(401, 403, 404).forEach { status ->
                val database = newDatabase()
                try {
                    val repository = LocalBudgetRepository(database) { 100L }
                    val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                    val coordinator = BudgetSyncCoordinator(repository, remote)
                    coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                    val request = updateRequest()
                    repository.enqueueWrite(request)
                    remote.submitError = BudgetSyncRemoteException("http-$status", status)

                    val error = runCatching { coordinator.synchronize(BUDGET) }.exceptionOrNull()
                    val queued = repository.readPendingWrites(BUDGET).single()

                    assertTrue(error is BudgetSyncRemoteException)
                    assertEquals("http-$status", queued.lastErrorCode)
                    assertEquals("queued", queued.status)
                    assertEquals(1, queued.attemptCount)
                    assertEquals(request.optimisticJson, repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
                    assertEquals(BudgetSyncStatus.FAILED.name, repository.readSyncState(BUDGET)?.status)
                    assertEquals(0, remote.operationPolls)

                    remote.submitError = null
                    remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }
                    remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }
                    val retried = coordinator.synchronize(BUDGET)

                    assertEquals(1, retried.writesCommitted)
                    assertEquals(2, remote.submitCount)
                    assertEquals("committed", database.outboxDao().find(request.operationId)?.status)
                    assertNull(repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
                } finally {
                    database.close()
                }
            }
        }

    @Test
    fun mismatchedSubmitAndMissingCommittedReadbackAreResolvedByPolling() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val first = updateRequest()
                repository.enqueueWrite(first)
                remote.submitHandler = { operation ->
                    operationResult("different-operation", RemoteOperationStatus.COMMITTED)
                }
                remote.operationHandler = { _ -> operationResult("different-operation", RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, transactionId, _ -> remoteTransaction(transactionId, "revision-2", 1200L) }

                val uncertain = coordinator.synchronize(BUDGET)

                assertEquals(1, uncertain.writesUncertain)
                assertEquals("uncertain", database.outboxDao().find(first.operationId)?.status)

                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.COMMITTED) }
                val recovered = coordinator.synchronize(BUDGET)

                assertEquals(1, recovered.writesCommitted)
                assertEquals(2, remote.operationPolls)

                val second =
                    updateRequest(
                        operationId = "7642c03b-008f-42e6-bd0d-f9b4973d92ba",
                        idempotencyKey = "second-key",
                        baseRevision = "revision-2",
                    )
                repository.enqueueWrite(second)
                remote.submitHandler = { operation -> operationResult(operation.operationId, RemoteOperationStatus.COMMITTED) }
                remote.transactionHandler = { _, _, _ -> null }
                remote.operationHandler = { operationId -> operationResult(operationId, RemoteOperationStatus.REJECTED) }

                val rejected = coordinator.synchronize(BUDGET)

                assertEquals(1, rejected.writesRejected)
                assertEquals("remote-rejected", database.outboxDao().find(second.operationId)?.lastErrorCode)
            } finally {
                database.close()
            }
        }
}
