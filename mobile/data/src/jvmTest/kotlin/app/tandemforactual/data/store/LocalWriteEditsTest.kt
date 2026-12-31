package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalWriteEditsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun discardingAQueuedEditAfterItIsRevertedRestoresTheActualSnapshot() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val original = transaction()
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(original))
                val queued = repository.enqueueWrite(updateRequest())

                val discarded = repository.discardWrite(queued.operation.operationId)
                val restored = repository.findRecord(BUDGET, "transaction", "txn-1")

                assertEquals("discarded", discarded.status)
                assertEquals(original.bodyJson, restored?.remoteJson)
                assertNull(restored?.localJson)
                assertEquals(listOf("discarded"), repository.readPendingWrites(BUDGET).map { it.status })
                assertFalse(repository.hasUnresolvedWrites())
            } finally {
                database.close()
            }
        }

    @Test
    fun editAfterPreSubmissionFailureKeepsOneIdempotentQueuedWrite() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val first = repository.enqueueWrite(updateRequest())
                val attempted = assertNotNull(repository.claimNextWrite(BUDGET))
                assertEquals(1, attempted.attemptCount)
                repository.returnWriteToQueue(attempted.operationId, "offline-before-send")

                val secondRequest =
                    updateRequest(
                        operationId = "op-2",
                        idempotencyKey = "key-2",
                        patch = """{"amount":1400,"notes":"revised"}""",
                        optimistic = """{"id":"txn-1","amount":1400,"notes":"revised"}""",
                    )
                val merged = repository.enqueueWrite(secondRequest)

                assertEquals(first.operation.operationId, merged.operation.operationId)
                assertEquals(first.operation.idempotencyKey, merged.operation.idempotencyKey)
                assertEquals(1, merged.operation.attemptCount)
                assertEquals("queued", merged.operation.status)
                assertEquals(secondRequest.patchJson, merged.operation.patchJson)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun offlineEditCanBeRevisedAcrossFieldsWithoutDroppingTheFirstChange() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val original =
                    transaction(
                        bodyJson = """{"id":"txn-1","amount":-1000,"notes":"before"}""",
                        amountMinor = -1000L,
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(original))

                val first =
                    repository.enqueueWrite(
                        updateRequest(
                            patch = """{"amount":-1200}""",
                            optimistic = """{"id":"txn-1","amount":-1200,"notes":"before"}""",
                            projection = LocalRecordProjection("2026-10-01", "checking", "food", "market", -1200L, null),
                            baseSnapshot = original.bodyJson,
                        ),
                    )
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue(sending.operationId, "offline-before-submission")

                // The edit form shows the local amount and builds its next patch against Actual's base.
                val revised =
                    updateRequest(
                        operationId = "op-2",
                        idempotencyKey = "key-2",
                        patch = """{"amount":-1200,"notes":"lunch"}""",
                        optimistic = """{"id":"txn-1","amount":-1200,"notes":"lunch"}""",
                        projection = LocalRecordProjection("2026-10-01", "checking", "food", "market", -1200L, null),
                        baseSnapshot = original.bodyJson,
                    )
                val merged = repository.enqueueWrite(revised)

                assertTrue(merged.replacedUnsent)
                assertEquals(first.operation.operationId, merged.operation.operationId)
                assertEquals(first.operation.idempotencyKey, merged.operation.idempotencyKey)
                assertEquals(1, merged.operation.attemptCount)
                assertEquals("queued", merged.operation.status)
                assertEquals(revised.patchJson, merged.operation.patchJson)
                assertEquals(revised.optimisticJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun revertingAnOfflineEditToActualDiscardsItAndRestoresTheRemoteOverlay() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val original = transaction()
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(original))
                val queued = repository.enqueueWrite(updateRequest())
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue(sending.operationId, "offline-before-submission")

                val discarded = repository.discardWrite(queued.operation.operationId)
                val restored = repository.findRecord(BUDGET, "transaction", "txn-1")

                assertEquals("discarded", discarded.status)
                assertEquals(original.bodyJson, restored?.remoteJson)
                assertNull(restored?.localJson)
                assertFalse(repository.hasUnresolvedWrites())
            } finally {
                database.close()
            }
        }

    @Test
    fun aDiscardedNewTransactionCanBeRestoredUntilSomethingElseClaimsItsRecord() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val created = repository.enqueueWrite(createRequest()).operation
                repository.discardWrite(created.operationId)
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)

                val restored = repository.restoreDiscardedCreate(created.operationId)
                val record = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-local"))

                assertEquals("queued", restored.status)
                assertNull(restored.lastErrorCode)
                assertEquals(created.optimisticJson, record.localJson)
                assertEquals(1200L, record.amountMinor)
                assertEquals("checking", record.accountId)
                assertFailsWith<InvalidLocalWriteException> { repository.restoreDiscardedCreate(created.operationId) }
                assertFailsWith<NoSuchElementException> { repository.restoreDiscardedCreate("missing") }

                repository.discardWrite(created.operationId)
                repository.enqueueWrite(createRequest(operationId = "create-op-2", idempotencyKey = "create-key-2"))
                assertFailsWith<LocalOperationConflictException> { repository.restoreDiscardedCreate(created.operationId) }

                val update = repository.enqueueWrite(updateRequest()).operation
                repository.discardWrite(update.operationId)
                assertFailsWith<InvalidLocalWriteException> { repository.restoreDiscardedCreate(update.operationId) }
                Unit
            } finally {
                database.close()
            }
        }

    @Test
    fun aRejectedNewTransactionSentAgainKeepsItsMarkToTeachCategories() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val created = repository.enqueueWrite(createRequest().teachingCategories()).operation
                repository.claimNextWrite(BUDGET)
                repository.markWriteRejected(created.operationId, INVALID_REQUEST)

                val queued = repository.retryRejectedCreate(created.operationId)

                assertTrue(queued.patchJson.teachesCategories())
            } finally {
                database.close()
            }
        }

    @Test
    fun aNewTransactionRejectedForItsWholeRecordCanBeSentAgain() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val created = repository.enqueueWrite(createRequest()).operation
                assertFailsWith<InvalidLocalWriteException> { repository.retryRejectedCreate(created.operationId) }
                repository.claimNextWrite(BUDGET)
                repository.markWriteUncertain(created.operationId, "process-restarted-during-send")
                repository.retryUncertainWrite(created.operationId)
                repository.claimNextWrite(BUDGET)
                val rejected = repository.markWriteRejected(created.operationId, INVALID_REQUEST)
                assertEquals(created.operationId, rejected.serverOperationId)
                assertTrue(rejected.isRetryableRejectedCreate())
                assertFalse(rejected.copy(lastErrorCode = "account-closed").isRetryableRejectedCreate())
                assertFalse(rejected.copy(action = LocalWriteAction.UPDATE.name).isRetryableRejectedCreate())
                assertFalse(rejected.copy(patchJson = """{"amount":1200}""").isRetryableRejectedCreate())
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)

                val queued = repository.retryRejectedCreate(created.operationId)

                assertEquals("queued", queued.status)
                assertNull(queued.lastErrorCode)
                assertNull(queued.serverOperationId)
                assertEquals("""{"amount":1200}""", queued.patchJson)
                val record = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-local"))
                assertEquals(created.optimisticJson, record.localJson)
                assertEquals(1200L, record.amountMinor)
                assertFailsWith<NoSuchElementException> { repository.retryRejectedCreate("missing") }
                assertEquals(created.operationId, repository.claimNextWrite(BUDGET)?.operationId)
            } finally {
                database.close()
            }
        }

    @Test
    fun editAfterRemotePullRebasesTheQueuedWriteOnTheNewRevision() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val first = repository.enqueueWrite(updateRequest())
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue(sending.operationId, "offline-before-send")
                val pulled =
                    transaction(
                        revision = "revision-2",
                        bodyJson =
                            """
                            {
                              "id":"txn-1",
                              "amount":1500,
                              "date":"2026-10-02",
                              "account":"checking",
                              "category":"food",
                              "payee":"market",
                              "month":"2026-10"
                            }
                            """.trimIndent(),
                        date = "2026-10-02",
                        amountMinor = 1500L,
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c2", listOf(pulled))

                val rebasedRequest =
                    updateRequest(
                        operationId = "op-rebased",
                        idempotencyKey = "key-rebased",
                        baseRevision = pulled.revision,
                        baseSnapshot = pulled.bodyJson,
                        patch = """{"amount":1400,"notes":"revised"}""",
                        optimistic = """{"id":"txn-1","amount":1400,"notes":"revised"}""",
                        projection = LocalRecordProjection("2026-10-02", "checking", "food", "market", 1400L, "2026-10"),
                    )
                val merged = repository.enqueueWrite(rebasedRequest)

                assertEquals(first.operation.operationId, merged.operation.operationId)
                assertEquals(pulled.revision, merged.operation.baseRevision)
                assertEquals(pulled.bodyJson, merged.operation.baseSnapshotJson)
                assertEquals(rebasedRequest.patchJson, merged.operation.patchJson)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun queuedCreateAfterPreSubmissionFailureKeepsItsTransactionAndOperationIds() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val firstRequest =
                    updateRequest(
                        operationId = "create-1",
                        idempotencyKey = "create-key-1",
                        recordId = "txn-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch =
                            """
                            {
                              "account":"checking",
                              "amount":1000,
                              "date":"2026-10-01",
                              "payee":null,
                              "category":null,
                              "notes":"before",
                              "cleared":false
                            }
                            """.trimIndent(),
                        optimistic =
                            """
                            {
                              "id":"txn-local",
                              "account":"checking",
                              "amount":1000,
                              "date":"2026-10-01",
                              "payee":null,
                              "category":null,
                              "notes":"before",
                              "cleared":false
                            }
                            """.trimIndent(),
                    )
                val first = repository.enqueueWrite(firstRequest)
                val sending = assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue(sending.operationId, "offline-before-send")
                val secondRequest =
                    firstRequest.copy(
                        operationId = "create-2",
                        idempotencyKey = "create-key-2",
                        patchJson = firstRequest.patchJson.replace("1000", "1500").replace("before", "corrected"),
                        optimisticJson = firstRequest.optimisticJson?.replace("1000", "1500")?.replace("before", "corrected"),
                    )

                val merged = repository.enqueueWrite(secondRequest)

                assertEquals("txn-local", merged.operation.recordId)
                assertEquals(first.operation.operationId, merged.operation.operationId)
                assertEquals(first.operation.idempotencyKey, merged.operation.idempotencyKey)
                assertEquals(1, merged.operation.attemptCount)
                assertEquals(secondRequest.patchJson, merged.operation.patchJson)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun sendingUncertainAndConflictedWritesBlockConsolidation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(), transaction(recordId = "txn-2"), transaction(recordId = "txn-3")),
                )
                val sending = repository.enqueueWrite(updateRequest(recordId = "txn-1"))
                repository.claimNextWrite(BUDGET)
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(updateRequest(operationId = "sending-edit", idempotencyKey = "sending-key"))
                }

                val uncertain = repository.enqueueWrite(updateRequest("uncertain-op", "uncertain-key", "txn-2"))
                assertEquals(uncertain.operation.operationId, repository.claimNextWrite(BUDGET)?.operationId)
                repository.markWriteUncertain(uncertain.operation.operationId, "network-timeout")
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(updateRequest("uncertain-edit", "uncertain-edit-key", "txn-2"))
                }

                val conflicted = repository.enqueueWrite(updateRequest("conflict-op", "conflict-key", "txn-3"))
                repository.claimNextWrite(BUDGET)
                val latest = transaction(recordId = "txn-3", revision = "revision-3")
                repository.markWriteConflict(conflicted.operation.operationId, "concurrent-edit", latest)
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(updateRequest("conflict-edit", "conflict-edit-key", "txn-3", baseRevision = "revision-3"))
                }
                assertEquals("sending", repository.findWrite(sending.operation.operationId)?.status)
                assertEquals("uncertain", repository.findWrite(uncertain.operation.operationId)?.status)
                assertEquals("conflict", repository.findWrite(conflicted.operation.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun ordinaryEditCannotReplaceAConflictedEdit() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val conflicted = repository.enqueueWrite(updateRequest())
                repository.claimNextWrite(BUDGET)
                val remote =
                    transaction(
                        recordId = "txn-1",
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1500}""",
                        amountMinor = 1500L,
                    )
                repository.markWriteConflict(conflicted.operation.operationId, "concurrent-edit", remote)

                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "ordinary-follow-up",
                            idempotencyKey = "ordinary-follow-up-key",
                            baseRevision = remote.revision,
                            baseSnapshot = remote.bodyJson,
                            patch = "{\"amount\":1700}",
                            optimistic = """{"id":"txn-1","amount":1700}""",
                            projection =
                                LocalRecordProjection(
                                    "2026-10-01",
                                    "checking",
                                    "food",
                                    "market",
                                    1700L,
                                    null,
                                ),
                        ),
                    )
                }
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "ordinary-delete",
                            idempotencyKey = "ordinary-delete-key",
                            action = LocalWriteAction.DELETE,
                            baseRevision = remote.revision,
                            baseSnapshot = remote.bodyJson,
                            patch = "{}",
                            optimistic = null,
                            projection = null,
                        ),
                    )
                }

                assertEquals("conflict", repository.findWrite(conflicted.operation.operationId)?.status)
                assertEquals(conflicted.operation.operationId, repository.readPendingWrites(BUDGET).single().operationId)
                assertEquals("""{"id":"txn-1","amount":1200}""", repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun aRejectedCreateGoesOnlyWithTheWriteThatReplacesItAndOnlyOnce() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val created = repository.enqueueWrite(createRequest()).operation
                val again = createRequest().copy(operationId = "second", idempotencyKey = "second", recordId = "txn-second")
                val replacing = again.copy(replacesRejectedOperationId = created.operationId)
                assertFailsWith<ReplacedWriteGoneException> { repository.enqueueWrite(replacing) }
                repository.claimNextWrite(BUDGET)
                repository.markWriteRejected(created.operationId, "account-closed")
                assertFailsWith<ReplacedWriteGoneException> { repository.enqueueWrite(replacing.copy(budgetId = "other")) }

                repository.enqueueWrite(replacing)

                assertEquals("discarded", repository.findWrite(created.operationId)?.status)
                val third = replacing.copy(operationId = "third", idempotencyKey = "third", recordId = "txn-third")
                assertFailsWith<ReplacedWriteGoneException> { repository.enqueueWrite(third) }
                assertNull(repository.findWrite("third"))
            } finally {
                database.close()
            }
        }
}
