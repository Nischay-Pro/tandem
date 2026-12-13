package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalWriteEnqueueTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun queuedDeletesConsolidateAndUnknownQueuedActionsAreRejected() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val firstDelete =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "delete-1",
                            idempotencyKey = "delete-key-1",
                            action = LocalWriteAction.DELETE,
                            patch = "{}",
                            optimistic = null,
                            projection = null,
                        ),
                    )
                val mergedDelete =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "delete-2",
                            idempotencyKey = "delete-key-2",
                            action = LocalWriteAction.DELETE,
                            patch = "{}",
                            optimistic = null,
                            projection = null,
                        ),
                    )

                assertEquals(firstDelete.operation.operationId, mergedDelete.operation.operationId)
                assertTrue(mergedDelete.replacedUnsent)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }

            val unknownActionDatabase = newDatabase()
            try {
                val repository = LocalBudgetRepository(unknownActionDatabase) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val first = repository.enqueueWrite(updateRequest())
                unknownActionDatabase.outboxDao().put(first.operation.copy(action = "unknown"))

                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "after-unknown-action",
                            idempotencyKey = "after-unknown-action-key",
                        ),
                    )
                }
            } finally {
                unknownActionDatabase.close()
            }
        }

    @Test
    fun writeCannotClaimToSupersedeAConflictThatDoesNotExist() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))

                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            supersedesConflictOperationId = "missing-conflict",
                        ),
                    )
                }
                assertTrue(repository.readPendingWrites(BUDGET).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun writesAreOptimisticDurableAndIdempotent() =
        runBlocking {
            val database = newDatabase()
            try {
                var now = 100L
                val repository = LocalBudgetRepository(database) { now }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))

                val request = updateRequest()
                val first = repository.enqueueWrite(request)
                assertFalse(first.replayed)
                assertFalse(first.replacedUnsent)
                assertEquals("queued", first.operation.status)
                assertEquals(first.operation, repository.findWrite(request.operationId))
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
                assertEquals("food", first.operation.optimisticCategoryId)
                assertEquals(
                    """{"id":"txn-1","amount":1200}""",
                    repository.findRecords(BUDGET, "transaction").single().localJson,
                )
                assertEquals(transaction().bodyJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteJson)

                now = 200L
                val replay = repository.enqueueWrite(request)
                assertTrue(replay.replayed)
                assertEquals(100L, replay.operation.createdAtEpochMs)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun unsentCreateCanBeEditedWithoutCreatingAnotherOutboxEntry() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val first =
                    updateRequest(
                        operationId = "create-1",
                        idempotencyKey = "create-key-1",
                        recordId = "txn-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch = "{\"amount\":1000}",
                        optimistic = """{"id":"txn-local","amount":1000}""",
                    )
                repository.enqueueWrite(first)
                val replacement =
                    first.copy(
                        operationId = "create-2",
                        idempotencyKey = "create-key-2",
                        patchJson = "{\"amount\":1500}",
                        optimisticJson = """{"id":"txn-local","amount":1500}""",
                    )

                val result = repository.enqueueWrite(replacement)

                assertTrue(result.replacedUnsent)
                assertEquals("create-1", result.operation.operationId)
                assertEquals("create-key-1", result.operation.idempotencyKey)
                assertEquals(listOf("create-1"), repository.readPendingWrites(BUDGET).map { it.operationId })
                assertEquals(replacement.optimisticJson, repository.findRecords(BUDGET, "transaction").single().localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun batchEnqueueValidatesAndAppliesAllWritesAtomically() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(), transaction(recordId = "txn-2")),
                )
                val first = updateRequest(operationId = "batch-1", idempotencyKey = "batch-key-1")
                val second =
                    updateRequest(
                        operationId = "batch-2",
                        idempotencyKey = "batch-key-2",
                        recordId = "txn-2",
                        baseSnapshot = """{"id":"txn-2","amount":1000}""",
                        optimistic = """{"id":"txn-2","amount":1200}""",
                    )

                assertFails<IllegalArgumentException> {
                    repository.enqueueWrites(listOf(first, second.copy(recordId = first.recordId)))
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrites(listOf(first, second.copy(baseRevision = "stale")))
                }
                assertTrue(repository.readPendingWrites(BUDGET).isEmpty())
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-2")?.localJson)

                val results = repository.enqueueWrites(listOf(first, second))

                assertEquals(2, results.size)
                assertFails<LocalIdempotencyConflictException> {
                    repository.enqueueWrites(listOf(first.copy(idempotencyKey = "different-key")))
                }
                assertEquals(setOf("batch-1", "batch-2"), repository.readPendingWrites(BUDGET).map { it.operationId }.toSet())
                assertEquals("""{"id":"txn-1","amount":1200}""", repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertEquals("""{"id":"txn-2","amount":1200}""", repository.findRecord(BUDGET, "transaction", "txn-2")?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun queuedWritesUseOperationIdAsTheTieBreakerForPerRecordOrdering() =
        runBlocking {
            val database = newDatabase()
            try {
                val outbox = database.outboxDao()
                val queuedBeforeLaterBlocker =
                    outboxOperation(
                        operationId = "op-02",
                        idempotencyKey = "key-02",
                        recordId = "txn-tie",
                        status = "queued",
                        attemptCount = 0,
                    )
                outbox.insert(queuedBeforeLaterBlocker)
                outbox.insert(
                    queuedBeforeLaterBlocker.copy(
                        operationId = "op-10",
                        idempotencyKey = "key-10",
                        status = "uncertain",
                        attemptCount = 1,
                    ),
                )
                outbox.insert(
                    outboxOperation(
                        operationId = "op-22",
                        idempotencyKey = "key-22",
                        recordId = "txn-blocked",
                        status = "queued",
                        attemptCount = 0,
                    ),
                )
                outbox.insert(
                    outboxOperation(
                        operationId = "op-11",
                        idempotencyKey = "key-11",
                        recordId = "txn-blocked",
                        status = "uncertain",
                        attemptCount = 1,
                    ),
                )

                assertEquals("op-02", outbox.findNextQueued(BUDGET)?.operationId)
                assertEquals(1, outbox.markSending("op-02", 200L))
                assertNull(outbox.findNextQueued(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun invalidWriteBasesAndRemoteIdentitiesAreRejectedWithoutChangingCachedData() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))

                invalidWrites().forEach { request ->
                    assertFails<InvalidLocalWriteException> { repository.enqueueWrite(request) }
                }

                val queued = repository.enqueueWrite(updateRequest())
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteConflict(queued.operation.operationId, "", transaction())
                }
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteConflict(queued.operation.operationId, "conflict", transaction())
                }
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteCommitted(queued.operation.operationId, transaction())
                }
                repository.claimNextWrite(BUDGET)
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteConflict(queued.operation.operationId, "concurrent-edit", transaction(recordId = "other"))
                }
                assertEquals(transaction().bodyJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteJson)
                assertEquals("sending", database.outboxDao().find(queued.operation.operationId)?.status)
            } finally {
                database.close()
            }
        }

    private fun invalidWrites(): List<LocalWriteRequest> =
        listOf(
            updateRequest(recordId = "missing"),
            updateRequest(operationId = "stale", idempotencyKey = "stale-key", baseRevision = "revision-old"),
            updateRequest(
                operationId = "duplicate-create",
                idempotencyKey = "duplicate-create-key",
                action = LocalWriteAction.CREATE,
                baseRevision = null,
                baseSnapshot = null,
                optimistic = """{"id":"txn-1","amount":2000}""",
            ),
            updateRequest(
                operationId = "create-without-projection",
                idempotencyKey = "create-without-projection-key",
                recordId = "txn-new",
                action = LocalWriteAction.CREATE,
                baseRevision = null,
                baseSnapshot = null,
                optimistic = """{"id":"txn-new","amount":1000}""",
                projection = null,
            ),
            updateRequest(
                operationId = "invalid-delete-projection",
                idempotencyKey = "invalid-delete-projection-key",
                action = LocalWriteAction.DELETE,
                optimistic = null,
                projection = LocalRecordProjection(null, null, null, null, null, null),
            ),
            updateRequest(operationId = "invalid-delete", idempotencyKey = "invalid-delete-key", action = LocalWriteAction.DELETE),
        )

    @Test
    fun queuedEditsConsolidateAndRebaseOnTheLatestSnapshot() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest())

                val replacement =
                    updateRequest(
                        operationId = "op-2",
                        idempotencyKey = "key-2",
                        patch = """{"amount":1300,"notes":"coffee"}""",
                        optimistic = """{"id":"txn-1","amount":1300,"notes":"coffee"}""",
                    )
                val result = repository.enqueueWrite(replacement)

                assertTrue(result.replacedUnsent)
                assertEquals("op-1", result.operation.operationId)
                assertEquals("key-1", result.operation.idempotencyKey)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
                assertEquals(replacement.optimisticJson, repository.findRecords(BUDGET, "transaction").single().localJson)

                assertEquals(replacement.patchJson, repository.findWrite("op-1")?.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun queuedCreateCanBeEditedAfterFailedSendWithoutChangingItsDuplicateGuardId() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val first = repository.enqueueWrite(createRequest())
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue(sending.operationId, "offline-before-send")

                val replacement =
                    createRequest(
                        operationId = "create-op-2",
                        idempotencyKey = "create-key-2",
                        optimistic = """{"id":"txn-local","amount":1450,"notes":"corrected"}""",
                        amountMinor = 1450L,
                    )
                val merged = repository.enqueueWrite(replacement)

                assertTrue(merged.replacedUnsent)
                assertEquals(first.operation.operationId, merged.operation.operationId)
                assertEquals(first.operation.idempotencyKey, merged.operation.idempotencyKey)
                assertEquals(1, merged.operation.attemptCount)
                assertEquals("queued", merged.operation.status)
                assertEquals(replacement.optimisticJson, merged.operation.patchJson)
                assertEquals(replacement.optimisticJson, repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)
                assertEquals(listOf(first.operation.operationId), repository.readPendingWrites(BUDGET).map { it.operationId })
            } finally {
                database.close()
            }
        }

    @Test
    fun createCannotBeEditedWhileItsFirstSendIsInFlightOrUncertain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val first = repository.enqueueWrite(createRequest())
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                assertEquals(first.operation.operationId, sending.operationId)

                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(createRequest("create-op-2", "create-key-2"))
                }
                repository.returnWriteToQueue(sending.operationId, "offline-before-send")
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(sending.operationId, "operation-uncertain")

                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(createRequest("create-op-3", "create-key-3"))
                }
                assertEquals("uncertain", repository.findWrite(sending.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun changedIdempotencyPayloadAndInvalidJsonAreRejected() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest())

                val changedPayload = updateRequest(patch = "{\"amount\":9999}")
                assertFails<LocalIdempotencyConflictException> { repository.enqueueWrite(changedPayload) }
                val changedProjection =
                    updateRequest(
                        projection = LocalRecordProjection("2026-10-01", "checking", "rent", "market", 1200L, null),
                    )
                assertFails<LocalIdempotencyConflictException> { repository.enqueueWrite(changedProjection) }
                val malformed = updateRequest(patch = "[]")
                assertFails<InvalidLocalWriteException> { repository.enqueueWrite(malformed) }
                val syntacticallyMalformed = updateRequest(patch = "{")
                assertFails<InvalidLocalWriteException> { repository.enqueueWrite(syntacticallyMalformed) }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "create-with-base",
                            idempotencyKey = "create-with-base-key",
                            action = LocalWriteAction.CREATE,
                            baseRevision = "revision-1",
                            baseSnapshot = transaction().bodyJson,
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "create-without-record",
                            idempotencyKey = "create-without-record-key",
                            action = LocalWriteAction.CREATE,
                            baseRevision = null,
                            baseSnapshot = null,
                            optimistic = null,
                        ),
                    )
                }
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }
}
