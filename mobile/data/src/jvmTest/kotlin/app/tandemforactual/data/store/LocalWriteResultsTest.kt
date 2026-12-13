package app.tandemforactual.data.store

import app.tandemforactual.data.database.TandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalWriteResultsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun uncertainAndRejectedWritesHaveDurableTerminalStates() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val uncertain = repository.enqueueWrite(updateRequest())
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteUncertain(uncertain.operation.operationId, "network-timeout")
                }
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(uncertain.operation.operationId, "network-timeout")
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)

                repository.markWriteRejected(uncertain.operation.operationId, "validation-rejected")
                val rejected = assertNotNull(database.outboxDao().find(uncertain.operation.operationId))
                assertEquals("rejected", rejected.status)
                assertEquals("validation-rejected", rejected.lastErrorCode)
                assertEquals("rejected", repository.readPendingWrites(BUDGET).single().status)
                assertNull(repository.claimNextWrite(BUDGET))
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteRejected(uncertain.operation.operationId, "replayed-rejection")
                }
                assertFails<NoSuchElementException> {
                    repository.markWriteUncertain("missing-operation", "network-timeout")
                }
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteRejected(uncertain.operation.operationId, "")
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun conflictsKeepTheLocalDraftAndRefreshTheRemoteBase() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val localProjection = LocalRecordProjection("2026-10-03", "savings", "rent", "landlord", 1200L, "2026-10")
                val queued = repository.enqueueWrite(updateRequest(projection = localProjection))
                repository.claimNextWrite(BUDGET)

                val remote =
                    transaction(
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1500,"notes":"web edit"}""",
                        date = "2026-10-04",
                        accountId = "remote-account",
                        categoryId = "remote-category",
                        payeeId = "remote-payee",
                        amountMinor = 1500L,
                    )
                val conflict = repository.markWriteConflict(queued.operation.operationId, "concurrent-edit", remote)
                val row = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))

                assertEquals("conflict", conflict.status)
                assertEquals("concurrent-edit", conflict.lastErrorCode)
                assertEquals(remote.bodyJson, row.remoteJson)
                assertEquals("""{"id":"txn-1","amount":1200}""", row.localJson)
                assertEquals(localProjection.recordDate, row.recordDate)
                assertEquals(localProjection.accountId, row.accountId)
                assertEquals(localProjection.categoryId, row.categoryId)
                assertEquals(localProjection.payeeId, row.payeeId)
                assertEquals(localProjection.amountMinor, row.amountMinor)
                assertEquals("txn-1", repository.findRecords(BUDGET, "transaction").single().recordId)
            } finally {
                database.close()
            }
        }

    @Test
    fun conflictCanBeResolvedByAWriteBasedOnTheLatestRemoteRevision() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val baseline =
                    transaction(
                        bodyJson =
                            """{"id":"txn-1","amount":1000,"date":"2026-10-01","account":"checking","category":"food","payee":"market","month":"2026-10"}""",
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(baseline))
                val conflicted = repository.enqueueWrite(updateRequest())
                repository.claimNextWrite(BUDGET)
                val remote =
                    transaction(
                        revision = "revision-2",
                        bodyJson =
                            """{"id":"txn-1","amount":1500,"date":"2026-10-02","account":"remote","category":"rent","payee":"landlord","month":"2026-10"}""",
                        date = "2026-10-02",
                        accountId = "remote",
                        categoryId = "rent",
                        payeeId = "landlord",
                        amountMinor = 1500L,
                    )
                repository.markWriteConflict(conflicted.operation.operationId, "concurrent-edit", remote)

                val resolutionRequest =
                    updateRequest(
                        operationId = "op-resolution",
                        idempotencyKey = "key-resolution",
                        baseRevision = remote.revision,
                        baseSnapshot = remote.bodyJson,
                        patch = "{\"amount\":1800}",
                        optimistic = """{"id":"txn-1","amount":1800}""",
                        projection = LocalRecordProjection("2026-10-02", "remote", "rent", "landlord", 1800L, "2026-10"),
                        supersedesConflictOperationId = conflicted.operation.operationId,
                    )
                val resolution = repository.enqueueWrite(resolutionRequest)

                assertEquals("superseded", database.outboxDao().find(conflicted.operation.operationId)?.status)
                assertEquals("queued", resolution.operation.status)
                assertEquals(remote.revision, resolution.operation.baseRevision)
                assertEquals(resolutionRequest.optimisticJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertEquals("op-resolution", repository.claimNextWrite(BUDGET)?.operationId)
            } finally {
                database.close()
            }
        }

    @Test
    fun rejectedEditsRestoreRemoteProjectionAndDoNotLeavePhantomCreates() =
        withRemoteTransaction { _, repository ->
            val update =
                repository.enqueueWrite(
                    updateRequest(
                        projection = LocalRecordProjection("2026-10-03", "savings", "rent", "landlord", 1200L, "2026-11"),
                    ),
                )
            repository.claimNextWrite(BUDGET)
            val rejectedUpdate = repository.markWriteRejected(update.operation.operationId, "validation-rejected")
            val restored = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))

            assertEquals("rejected", rejectedUpdate.status)
            assertNull(restored.localJson)
            assertFalse(restored.localDeleted)
            assertEquals("2026-10-01", restored.recordDate)
            assertEquals("checking", restored.accountId)
            assertEquals("food", restored.categoryId)
            assertEquals("market", restored.payeeId)
            assertEquals(1000L, restored.amountMinor)
            assertEquals("2026-10", restored.budgetMonth)

            val delete =
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-delete-rejected",
                        idempotencyKey = "key-delete-rejected",
                        action = LocalWriteAction.DELETE,
                        patch = "{}",
                        optimistic = null,
                        projection = null,
                        baseSnapshot = REMOTE_BODY,
                    ),
                )
            repository.claimNextWrite(BUDGET)
            repository.markWriteRejected(delete.operation.operationId, "validation-rejected")
            assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
        }

    @Test
    fun rejectedCreateLeavesNoPhantomRecord() =
        withRemoteTransaction { database, repository ->
            val create =
                updateRequest(
                    operationId = "op-create-rejected",
                    idempotencyKey = "key-create-rejected",
                    recordId = "txn-local",
                    action = LocalWriteAction.CREATE,
                    baseRevision = null,
                    baseSnapshot = null,
                    patch = "{\"amount\":700}",
                    optimistic = """{"id":"txn-local","amount":700}""",
                )
            repository.enqueueWrite(create)
            repository.claimNextWrite(BUDGET)
            repository.markWriteRejected(create.operationId, "validation-rejected")

            assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
            assertNull(repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)
            assertEquals("rejected", database.outboxDao().find(create.operationId)?.status)
        }

    private fun withRemoteTransaction(block: suspend (TandemDatabase, LocalBudgetRepository) -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction(bodyJson = REMOTE_BODY, budgetMonth = "2026-10")))
                block(database, repository)
            } finally {
                database.close()
            }
        }

    @Test
    fun uncertainWritesCanBeExplicitlyRetriedOrDiscarded() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val write = repository.enqueueWrite(updateRequest())
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(write.operation.operationId, "http-404")

                val retry = repository.retryUncertainWrite(write.operation.operationId)

                assertEquals("queued", retry.status)
                assertEquals(write.operation.operationId, retry.operationId)
                assertEquals(write.operation.idempotencyKey, retry.idempotencyKey)
                assertEquals(1, retry.attemptCount)

                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(write.operation.operationId, "network-error")
                val discarded = repository.discardWrite(write.operation.operationId)

                assertEquals("discarded", discarded.status)
                assertEquals("discarded-by-user", discarded.lastErrorCode)
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertEquals(1000L, repository.findRecords(BUDGET, "transaction").single().amountMinor)

                val deletedConflict =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "op-deleted-conflict",
                            idempotencyKey = "key-deleted-conflict",
                        ),
                    )
                repository.claimNextWrite(BUDGET)
                repository.markWriteConflict(deletedConflict.operation.operationId, "remote-deleted", null)
                repository.discardWrite(deletedConflict.operation.operationId)

                assertTrue(repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteDeleted == true)
                assertTrue(repository.findRecords(BUDGET, "transaction").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun optimisticIndexProjectionIsVisibleImmediatelyAndReplacedByCommittedServerProjection() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val localProjection = LocalRecordProjection("2026-10-03", "savings", "rent", "landlord", 1200L, "2026-10")
                val write =
                    repository.enqueueWrite(
                        updateRequest(
                            patch = """{"amount":1200,"date":"2026-10-03","category":"rent"}""",
                            optimistic = """{"id":"txn-1","amount":1200,"date":"2026-10-03","category":"rent"}""",
                            projection = localProjection,
                        ),
                    )

                assertTrue(repository.findRecords(BUDGET, "transaction", accountId = "checking").isEmpty())
                assertEquals(
                    listOf("txn-1"),
                    repository
                        .findRecords(
                            BUDGET,
                            "transaction",
                            accountId = "savings",
                            categoryId = "rent",
                            payeeId = "landlord",
                            fromDate = "2026-10-03",
                            throughDate = "2026-10-03",
                        ).map { it.recordId },
                )

                repository.claimNextWrite(BUDGET)
                val serverRecord =
                    transaction(
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1250}""",
                        date = "2026-10-04",
                        accountId = "actual-account",
                        categoryId = "actual-category",
                        payeeId = "actual-payee",
                        amountMinor = 1250L,
                    )
                repository.markWriteCommitted(write.operation.operationId, serverRecord)

                assertTrue(repository.findRecords(BUDGET, "transaction", accountId = "savings").isEmpty())
                assertEquals(
                    listOf("txn-1"),
                    repository
                        .findRecords(
                            BUDGET,
                            "transaction",
                            accountId = "actual-account",
                            categoryId = "actual-category",
                            payeeId = "actual-payee",
                            fromDate = "2026-10-04",
                            throughDate = "2026-10-04",
                        ).map { it.recordId },
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun committedUpdatesAndDeletesClearTheirOptimisticState() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val update = repository.enqueueWrite(updateRequest())
                repository.claimNextWrite(BUDGET)
                val applied =
                    transaction(
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1200}""",
                    )
                val committedUpdate = repository.markWriteCommitted(update.operation.operationId, applied)
                val updatedRecord = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals("committed", committedUpdate.status)
                assertEquals("op-1", committedUpdate.serverOperationId)
                assertEquals(applied.bodyJson, updatedRecord.remoteJson)
                assertNull(updatedRecord.localJson)
                assertFails<InvalidLocalWriteException> {
                    repository.markWriteCommitted(update.operation.operationId, applied)
                }

                val delete =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "op-delete",
                            idempotencyKey = "key-delete",
                            action = LocalWriteAction.DELETE,
                            patch = "{}",
                            optimistic = null,
                            projection = null,
                            baseRevision = "revision-2",
                            baseSnapshot = applied.bodyJson,
                        ),
                    )
                assertTrue(repository.findRecords(BUDGET, "transaction").isEmpty())
                repository.claimNextWrite(BUDGET)
                val committedDelete = repository.markWriteCommitted(delete.operation.operationId, null)
                val deletedRecord = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals("committed", committedDelete.status)
                assertTrue(deletedRecord.remoteDeleted)
                assertNull(deletedRecord.localJson)
                assertTrue(repository.findRecords(BUDGET, "transaction").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun committedWritesTakeTheServerProjectionInsteadOfTheOptimisticOne() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val update =
                    repository.enqueueWrite(
                        updateRequest(optimistic = """{"id":"txn-1","amount":1200,"notes":"draft","cleared":false}"""),
                    )
                repository.claimNextWrite(BUDGET)
                repository.markWriteCommitted(
                    update.operation.operationId,
                    transaction(
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1200,"notes":"set by rule","cleared":true}""",
                    ),
                )

                val record = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertNull(record.localJson)
                assertEquals("set by rule", record.notes)
                assertEquals(true, record.cleared)
            } finally {
                database.close()
            }
        }

    @Test
    fun resolvingAWriteKeepsTheOverlayOfANewerQueuedWrite() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val newerOptimistic = """{"id":"txn-1","amount":1500,"notes":"newer"}"""
                val newerProjection = LocalRecordProjection("2026-10-02", "checking", "food", "market", 1500L, null)

                val first = repository.enqueueWrite(updateRequest())
                repository.claimNextWrite(BUDGET)
                repository.returnWriteToQueue(first.operation.operationId, "network", appliedLocally = true)
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-2",
                        idempotencyKey = "key-2",
                        patch = "{\"amount\":1500}",
                        optimistic = newerOptimistic,
                        projection = newerProjection,
                    ),
                )
                assertEquals(first.operation.operationId, repository.claimNextWrite(BUDGET)?.operationId)
                repository.markWriteCommitted(
                    first.operation.operationId,
                    transaction(revision = "revision-2", bodyJson = """{"id":"txn-1","amount":1200}""", amountMinor = 1200L),
                )

                val afterCommit = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals(newerOptimistic, afterCommit.localJson)
                assertEquals(1500L, afterCommit.amountMinor)
                assertEquals("2026-10-02", afterCommit.recordDate)
                assertEquals("newer", afterCommit.notes)

                assertEquals("op-2", repository.claimNextWrite(BUDGET)?.operationId)
                repository.returnWriteToQueue("op-2", "network", appliedLocally = true)
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-3",
                        idempotencyKey = "key-3",
                        baseRevision = "revision-2",
                        baseSnapshot = """{"id":"txn-1","amount":1200}""",
                        patch = "{\"amount\":1700}",
                        optimistic = """{"id":"txn-1","amount":1700}""",
                        projection = LocalRecordProjection("2026-10-01", "checking", "food", "market", 1700L, null),
                    ),
                )
                assertEquals("op-2", repository.claimNextWrite(BUDGET)?.operationId)
                repository.markWriteRejected("op-2", "validation-rejected")

                val afterReject = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals("""{"id":"txn-1","amount":1700}""", afterReject.localJson)
                assertEquals(1700L, afterReject.amountMinor)
            } finally {
                database.close()
            }
        }
}

private const val REMOTE_BODY =
    """{"id":"txn-1","amount":1000,"date":"2026-10-01","account":"checking","category":"food","payee":"market","month":"2026-10"}"""
