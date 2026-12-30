package app.tandemforactual.data.store

import app.tandemforactual.data.database.TandemDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalOperationQueuesTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun discardingAConflictedSkipDropsTheUnskipWaitingBehindIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val skip =
                    LocalScheduleActionOutboxItem(
                        operationId = "schedule-skip-1",
                        budgetId = BUDGET,
                        scheduleId = "schedule-1",
                        action = "skip",
                        payloadJson = """{"expectedNextDate":"2026-11-15"}""",
                        createdAtEpochMs = 100L,
                    )
                repository.enqueueScheduleAction(skip)
                assertTrue(repository.beginScheduleAction(skip.operationId))
                repository.markScheduleActionConflict(skip.operationId, "schedule_changed")
                repository.enqueueScheduleAction(skip.copy(operationId = "schedule-unskip-1", action = "unskip"))
                repository.enqueueScheduleAction(skip.copy(operationId = "other-unskip", scheduleId = "schedule-2", action = "unskip"))

                repository.discardWrite(skip.operationId)

                assertEquals("discarded", database.outboxDao().find("schedule-unskip-1")?.status)
                assertEquals(listOf("other-unskip"), repository.readScheduleActionQueue().map { it.operationId })
                repository.discardWrite("other-unskip")
                assertEquals("discarded", database.outboxDao().find("other-unskip")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun discardingASkipWhoseResultIsUnknownKeepsTheUnskipBehindIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val skip =
                    LocalScheduleActionOutboxItem(
                        operationId = "schedule-skip-1",
                        budgetId = BUDGET,
                        scheduleId = "schedule-1",
                        action = "skip",
                        payloadJson = """{"expectedNextDate":"2026-11-15"}""",
                        createdAtEpochMs = 100L,
                    )
                repository.enqueueScheduleAction(skip)
                assertTrue(repository.beginScheduleAction(skip.operationId))
                repository.markScheduleActionUncertain(skip.operationId, "operation_uncertain")
                repository.enqueueScheduleAction(skip.copy(operationId = "schedule-unskip-1", action = "unskip"))

                repository.discardWrite(skip.operationId)

                assertEquals("discarded", database.outboxDao().find(skip.operationId)?.status)
                assertEquals("queued", database.outboxDao().find("schedule-unskip-1")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun scheduleActionsQueueInOrderAndRetainIdempotency() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val post =
                    LocalScheduleActionOutboxItem(
                        operationId = "schedule-post-1",
                        budgetId = BUDGET,
                        scheduleId = "schedule-1",
                        action = "post",
                        payloadJson = """{"expectedNextDate":"2026-11-15"}""",
                        createdAtEpochMs = 100L,
                    )
                val created = repository.enqueueScheduleAction(post)
                val duplicate = repository.enqueueScheduleAction(post.copy(operationId = "schedule-post-duplicate"))

                assertEquals(created.operationId, duplicate.operationId)
                val followup =
                    repository.enqueueScheduleAction(
                        post.copy(operationId = "schedule-skip-2", action = "skip"),
                    )
                assertEquals(listOf("post", "skip"), repository.readScheduleActionQueue().map { it.action })
                assertTrue(repository.cancelQueuedScheduleAction(followup.operationId))
                assertEquals(listOf(created.operationId), repository.readScheduleActionQueue().map { it.operationId })

                assertTrue(repository.beginScheduleAction(created.operationId))
                repository.markScheduleActionConflict(created.operationId, "schedule_changed")
                val conflicted = assertNotNull(database.outboxDao().find(created.operationId))
                database.outboxDao().put(conflicted.copy(patchJson = "not-json"))
                assertFailsWith<LocalOperationConflictException> {
                    repository.enqueueScheduleAction(
                        post.copy(
                            operationId = "schedule-post-invalid-stale-date",
                            payloadJson = """{"expectedNextDate":"2026-12-15"}""",
                        ),
                    )
                    Unit
                }
                database.outboxDao().put(conflicted)
                assertFailsWith<LocalOperationConflictException> {
                    repository.enqueueScheduleAction(post.copy(operationId = "schedule-post-same-stale-date"))
                    Unit
                }
                val refreshedPost =
                    repository.enqueueScheduleAction(
                        post.copy(
                            operationId = "schedule-post-refreshed",
                            payloadJson = """{"expectedNextDate":"2026-12-15"}""",
                        ),
                    )

                assertEquals("schedule-post-refreshed", refreshedPost.operationId)
                assertEquals("discarded", database.outboxDao().find(created.operationId)?.status)
                assertEquals(listOf(refreshedPost.operationId), repository.readScheduleActionQueue().map { it.operationId })

                assertTrue(repository.beginScheduleAction(refreshedPost.operationId))
                repository.returnScheduleActionToQueue(refreshedPost.operationId, "network-error")
                assertFalse(repository.cancelQueuedScheduleAction(refreshedPost.operationId))
            } finally {
                database.close()
            }
        }

    @Test
    fun scheduleActionOutboxTracksRetriesUncertaintyRejectionAndServerConfirmation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val post =
                    repository.enqueueScheduleAction(
                        LocalScheduleActionOutboxItem(
                            operationId = "schedule-outbox-post",
                            budgetId = BUDGET,
                            scheduleId = "schedule-outbox-1",
                            action = "post",
                            payloadJson = """{"expectedNextDate":"2026-11-15"}""",
                            createdAtEpochMs = 100L,
                        ),
                    )

                assertTrue(repository.beginScheduleAction(post.operationId))
                assertEquals("queued", repository.returnScheduleActionToQueue(post.operationId, "network-error").status)
                assertTrue(repository.beginScheduleAction(post.operationId))
                assertEquals("uncertain", repository.markScheduleActionUncertain(post.operationId, "operation_uncertain").status)
                assertEquals("queued", repository.retryScheduleActionCheck(post.operationId).status)
                assertTrue(repository.beginScheduleAction(post.operationId))
                assertEquals("committed", repository.completeScheduleAction(post.operationId).status)

                val rejected =
                    repository.enqueueScheduleAction(
                        LocalScheduleActionOutboxItem(
                            operationId = "schedule-outbox-rejected",
                            budgetId = BUDGET,
                            scheduleId = "schedule-outbox-2",
                            action = "skip",
                            payloadJson = """{"expectedNextDate":"2026-11-16"}""",
                            createdAtEpochMs = 100L,
                        ),
                    )
                assertEquals("rejected", repository.markScheduleActionRejected(rejected.operationId, "invalid-schedule").status)
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetMutationQueueUsesTheRoomOutboxAndIsNotClaimedAsATransaction() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val first =
                    LocalBudgetMutationOutboxItem(
                        operationId = "budget-move-1",
                        budgetId = BUDGET,
                        action = "CATEGORY",
                        recordId = "category-1",
                        patchJson = """{"operationId":"budget-move-1"}""",
                        createdAtEpochMs = 100L,
                    )
                val second =
                    first.copy(
                        operationId = "budget-hide-2",
                        action = "HIDE_CATEGORY",
                        recordId = "category-2",
                        patchJson = """{"operationId":"budget-hide-2"}""",
                        createdAtEpochMs = 101L,
                    )

                repository.replaceBudgetMutationQueue(listOf(first, second), "{\"waitingForConnection\":true}")

                val saved = repository.readBudgetMutationQueue()
                assertEquals(listOf("budget-move-1", "budget-hide-2"), saved.items.map { it.operationId })
                assertEquals("{\"waitingForConnection\":true}", saved.metadataJson)
                assertEquals(2, repository.readPendingWrites(BUDGET).size)
                assertNull(repository.claimNextWrite(BUDGET))

                repository.replaceBudgetMutationQueue(listOf(second), "{\"waitingForConnection\":false}")
                val updated = repository.readBudgetMutationQueue()
                assertEquals(listOf("budget-hide-2"), updated.items.map { it.operationId })
                assertEquals("{\"waitingForConnection\":false}", updated.metadataJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetMutationOutboxPreservesUncertainConflictAndCommittedStates() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 300L }
                val mutation =
                    LocalBudgetMutationOutboxItem(
                        operationId = "budget-operation-1",
                        budgetId = BUDGET,
                        action = "RENAME_CATEGORY",
                        recordId = "category-1",
                        patchJson = """{"operationId":"budget-operation-1"}""",
                        createdAtEpochMs = 200L,
                    )
                repository.replaceBudgetMutationQueue(listOf(mutation), "{}")

                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                assertFalse(repository.beginBudgetMutation(mutation.operationId))
                assertFalse(repository.cancelQueuedBudgetMutation(mutation.operationId))
                assertTrue(repository.readBudgetMutationQueue().items.isEmpty())
                repository.markBudgetMutationUncertain(mutation.operationId, "network-error")
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(listOf(mutation.operationId), repository.readBudgetMutationQueue().items.map { it.operationId })

                repository.retryBudgetMutationAfterReview(mutation.operationId)
                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                repository.markBudgetMutationConflict(mutation.operationId, "http-409")
                assertEquals("conflict", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(listOf(mutation.operationId), repository.readBudgetMutationQueue().items.map { it.operationId })

                repository.retryBudgetMutationAfterReview(mutation.operationId)
                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                repository.completeBudgetMutation(mutation.operationId)
                val committed = database.outboxDao().find(mutation.operationId) ?: fail("Committed budget mutation was not saved")
                assertEquals("committed", committed.status)
                assertEquals(mutation.operationId, committed.serverOperationId)
                assertTrue(repository.readBudgetMutationQueue().items.isEmpty())

                val cancelled = mutation.copy(operationId = "budget-operation-cancelled")
                repository.replaceBudgetMutationQueue(listOf(cancelled), "{}")
                assertTrue(repository.cancelQueuedBudgetMutation(cancelled.operationId))
                assertNull(database.outboxDao().find(cancelled.operationId))
                assertFalse(repository.cancelQueuedBudgetMutation(cancelled.operationId))
                assertFalse(repository.cancelQueuedBudgetMutation(BUDGET_MUTATION_METADATA_OPERATION_ID))

                val retryLater = mutation.copy(operationId = "budget-operation-later", action = "CATEGORY")
                repository.replaceBudgetMutationQueue(listOf(retryLater), "{}")
                assertTrue(repository.beginBudgetMutation(retryLater.operationId))
                repository.returnBudgetMutationToQueue(retryLater.operationId, "retry-later")
                assertEquals("queued", database.outboxDao().find(retryLater.operationId)?.status)
                assertTrue(repository.beginBudgetMutation(retryLater.operationId))
                repository.markBudgetMutationRejected(retryLater.operationId, "http-400")
                assertFailsWith<InvalidLocalWriteException> { repository.completeBudgetMutation(retryLater.operationId) }
                assertEquals("rejected", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(listOf(retryLater.operationId), repository.budgetMutationsRejectedWith("http-400").map { it.operationId })
                assertTrue(repository.budgetMutationsRejectedWith("http-409").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun retryingRejectedBudgetMutationSupersedesItsKeyAndPersistsANewQueuedOperation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 400L }
                val rejected =
                    LocalBudgetMutationOutboxItem(
                        operationId = "budget-operation-rejected",
                        budgetId = BUDGET,
                        action = "RENAME_CATEGORY",
                        recordId = "category-1",
                        patchJson = """{"operationId":"budget-operation-rejected"}""",
                        createdAtEpochMs = 200L,
                    )
                repository.replaceBudgetMutationQueue(listOf(rejected), "{}")
                assertTrue(repository.beginBudgetMutation(rejected.operationId))
                repository.markBudgetMutationRejected(rejected.operationId, "operation_rejected")

                val replacement =
                    rejected.copy(
                        operationId = "budget-operation-retry",
                        patchJson = """{"operationId":"budget-operation-retry"}""",
                        createdAtEpochMs = 300L,
                    )
                repository.replaceBudgetMutationQueue(
                    items = listOf(replacement),
                    metadataJson = "{}",
                    supersededOperationIds = setOf(rejected.operationId),
                )

                assertEquals("superseded", database.outboxDao().find(rejected.operationId)?.status)
                val queued = database.outboxDao().find(replacement.operationId) ?: fail("Replacement operation was not saved")
                assertEquals("queued", queued.status)
                assertEquals("budget-mutation:${replacement.operationId}", queued.idempotencyKey)
                assertEquals(listOf(replacement.operationId), repository.readBudgetMutationQueue().items.map { it.operationId })
            } finally {
                database.close()
            }
        }

    @Test
    fun failedBudgetMutationReplacementKeepsRejectedRowAndUnrelatedQueueEntries() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 500L }
                val rejected =
                    LocalBudgetMutationOutboxItem(
                        operationId = "rename-rejected",
                        budgetId = BUDGET,
                        action = "RENAME_CATEGORY",
                        recordId = "category-1",
                        patchJson = """{"name":"Original"}""",
                        createdAtEpochMs = 100L,
                    )
                val unrelated =
                    LocalBudgetMutationOutboxItem(
                        operationId = "later-change",
                        budgetId = BUDGET,
                        action = "HIDE_CATEGORY",
                        recordId = "category-2",
                        patchJson = """{"hidden":true}""",
                        createdAtEpochMs = 101L,
                    )
                val laterQueued =
                    LocalBudgetMutationOutboxItem(
                        operationId = "another-later-change",
                        budgetId = BUDGET,
                        action = "HIDE_CATEGORY",
                        recordId = "category-3",
                        patchJson = """{"hidden":true}""",
                        createdAtEpochMs = 102L,
                    )
                repository.replaceBudgetMutationQueue(listOf(rejected, unrelated, laterQueued), "{}")
                assertTrue(repository.beginBudgetMutation(rejected.operationId))
                repository.markBudgetMutationRejected(rejected.operationId, "operation_rejected")
                repository.replaceBudgetMutationQueue(listOf(unrelated, laterQueued), "{}")

                assertFails<IllegalArgumentException> {
                    repository.replaceBudgetMutationQueue(
                        items =
                            listOf(
                                unrelated.copy(
                                    operationId = "rename-correction",
                                    patchJson = """{"name":"Corrected"}""",
                                    createdAtEpochMs = 100L,
                                ),
                                unrelated,
                            ),
                        metadataJson = "{}",
                        supersededOperationIds = setOf(rejected.operationId, laterQueued.operationId),
                    )
                }

                assertEquals("rejected", database.outboxDao().find(rejected.operationId)?.status)
                assertEquals("queued", database.outboxDao().find(unrelated.operationId)?.status)
                assertEquals(unrelated.patchJson, database.outboxDao().find(unrelated.operationId)?.patchJson)
                assertEquals("queued", database.outboxDao().find(laterQueued.operationId)?.status)
                assertNull(database.outboxDao().find("rename-correction"))
            } finally {
                database.close()
            }
        }

    @Test
    fun serverConfirmationCompletesAnUncertainBudgetMutation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 400L }
                val mutation =
                    LocalBudgetMutationOutboxItem(
                        operationId = "budget-operation-confirmed",
                        budgetId = BUDGET,
                        action = "RENAME_CATEGORY",
                        recordId = "category-1",
                        patchJson = """{"operationId":"budget-operation-confirmed"}""",
                        createdAtEpochMs = 200L,
                    )
                repository.replaceBudgetMutationQueue(listOf(mutation), "{}")
                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                repository.markBudgetMutationUncertain(mutation.operationId, "network-error")

                val completed = repository.completeBudgetMutationAfterConfirmation(mutation.operationId)

                assertEquals("committed", completed.status)
                assertEquals(mutation.operationId, completed.serverOperationId)
                assertNull(completed.lastErrorCode)
                assertTrue(repository.readBudgetMutationQueue().items.isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun syncRecoveryLeavesInFlightQueueRequestsToTheirQueues() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val mutation =
                    LocalBudgetMutationOutboxItem(
                        operationId = "budget-mutation-in-flight",
                        budgetId = BUDGET,
                        action = "CATEGORY",
                        recordId = "category-moved",
                        patchJson = """{"moves":[]}""",
                        createdAtEpochMs = 100L,
                    )
                repository.replaceBudgetMutationQueue(listOf(mutation), """{"operationOrder":["${mutation.operationId}"]}""")
                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                val scheduleAction =
                    repository.enqueueScheduleAction(
                        LocalScheduleActionOutboxItem(
                            operationId = "schedule-in-flight",
                            budgetId = BUDGET,
                            scheduleId = "schedule-1",
                            action = "skip",
                            payloadJson = """{"expectedNextDate":"2026-11-15"}""",
                            createdAtEpochMs = 100L,
                        ),
                    )
                assertTrue(repository.beginScheduleAction(scheduleAction.operationId))
                repository.enqueueWrite(updateRequest())
                assertNotNull(repository.claimNextWrite(BUDGET))

                // A sync started while queue-owned requests are in flight must not reclassify them.
                assertEquals(1, repository.recoverInterruptedSyncWrites())
                assertEquals("sending", database.outboxDao().find(mutation.operationId)?.status)
                assertEquals("sending", database.outboxDao().find(scheduleAction.operationId)?.status)
                // The schedule queue recovers only its own rows after a restart.
                assertEquals(1, repository.recoverInterruptedScheduleActions())
                assertEquals("queued", database.outboxDao().find(scheduleAction.operationId)?.status)
                assertEquals("sending", database.outboxDao().find(mutation.operationId)?.status)
                assertEquals("uncertain", repository.readPendingWrites(BUDGET).single { it.recordType == "transaction" }.status)

                // The reorder queue can still finish the request it owns.
                assertEquals("committed", repository.completeBudgetMutation(mutation.operationId).status)

                // After a real restart, the queue's own recovery marks a leftover send as uncertain.
                val leftover = mutation.copy(operationId = "budget-mutation-leftover", createdAtEpochMs = 101L)
                repository.replaceBudgetMutationQueue(listOf(leftover), """{"operationOrder":["${leftover.operationId}"]}""")
                assertTrue(repository.beginBudgetMutation(leftover.operationId))
                assertEquals(1, repository.recoverInterruptedBudgetMutations())
                val recovered = assertNotNull(database.outboxDao().find(leftover.operationId))
                assertEquals("uncertain", recovered.status)
                assertEquals("process-restarted-during-send", recovered.lastErrorCode)

                // A send the device's copy already applied goes back to the queue, so resending it only completes it.
                val applied = mutation.copy(operationId = "budget-mutation-applied", createdAtEpochMs = 102L)
                repository.replaceBudgetMutationQueue(listOf(applied), """{"operationOrder":["${applied.operationId}"]}""")
                assertTrue(repository.beginBudgetMutation(applied.operationId))
                assertEquals(0, repository.recoverInterruptedBudgetMutations { it.operationId == applied.operationId })
                val requeued = assertNotNull(database.outboxDao().find(applied.operationId))
                assertEquals("queued", requeued.status)
                assertEquals("process-restarted-during-send", requeued.lastErrorCode)

                // So does one the copy says it never saved.
                assertTrue(repository.beginBudgetMutation(applied.operationId))
                assertEquals(0, repository.recoverInterruptedBudgetMutations { false })
                assertEquals("queued", database.outboxDao().find(applied.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetMutationOutboxRecoversAcrossRestartAndDiscardsSafelyWhenClockMovesBackwards() =
        runBlocking {
            val databaseFile = File.createTempFile("tandem-budget-mutations-", ".db")
            databaseFile.delete()
            var clock = 500L
            val first =
                LocalBudgetMutationOutboxItem(
                    operationId = "budget-mutation-first",
                    budgetId = BUDGET,
                    action = "RENAME_CATEGORY",
                    recordId = "category-first",
                    patchJson = """{"name":"First"}""",
                    createdAtEpochMs = 100L,
                )
            val second =
                first.copy(
                    operationId = "budget-mutation-second",
                    action = "HIDE_CATEGORY",
                    recordId = "category-second",
                    patchJson = """{"hidden":true}""",
                    createdAtEpochMs = 101L,
                )
            val initialMetadata = mutationOrder(first.operationId, second.operationId)
            val postDiscardMetadata = mutationOrder(second.operationId)
            try {
                withPersistentRepository(databaseFile, { clock }) { database, repository ->
                    repository.replaceBudgetMutationQueue(listOf(first, second), initialMetadata)
                    assertTrue(repository.beginBudgetMutation(first.operationId))
                    assertEquals(1, database.outboxDao().find(first.operationId)?.attemptCount)
                }
                // A device clock can move backwards while a write is in flight.
                clock = 50L
                withPersistentRepository(databaseFile, { clock }) { database, repository ->
                    assertRecoveredAsUncertain(database, repository, first, second, initialMetadata)
                    discardAfterConflict(database, repository, first.operationId, second, postDiscardMetadata)
                }
                withPersistentRepository(databaseFile, { clock }) { database, repository ->
                    val recovered = repository.readBudgetMutationQueue()
                    assertEquals(listOf(second.operationId), recovered.items.map { it.operationId })
                    assertEquals(postDiscardMetadata, recovered.metadataJson)
                    assertEquals("discarded", database.outboxDao().find(first.operationId)?.status)
                    assertEquals("queued", database.outboxDao().find(second.operationId)?.status)
                }
            } finally {
                File(databaseFile.absolutePath + "-wal").delete()
                File(databaseFile.absolutePath + "-shm").delete()
                databaseFile.delete()
            }
        }

    private suspend fun withPersistentRepository(
        file: File,
        clock: () -> Long,
        block: suspend (TandemDatabase, LocalBudgetRepository) -> Unit,
    ) {
        val database = persistentDatabase(file.absolutePath)
        try {
            block(database, LocalBudgetRepository(database) { clock() })
        } finally {
            database.close()
        }
    }

    private suspend fun assertRecoveredAsUncertain(
        database: TandemDatabase,
        repository: LocalBudgetRepository,
        first: LocalBudgetMutationOutboxItem,
        second: LocalBudgetMutationOutboxItem,
        metadata: String,
    ) {
        assertEquals(1, repository.recoverInterruptedWrites())
        val recovered = repository.readBudgetMutationQueue()
        assertEquals(listOf(first.operationId, second.operationId), recovered.items.map { it.operationId })
        assertEquals(metadata, recovered.metadataJson)
        val uncertain = assertNotNull(database.outboxDao().find(first.operationId))
        assertEquals("uncertain", uncertain.status)
        assertEquals("budget-mutation:${first.operationId}", uncertain.idempotencyKey)
        assertEquals(first.patchJson, uncertain.patchJson)
        assertEquals(1, uncertain.attemptCount)
        assertEquals("process-restarted-during-send", uncertain.lastErrorCode)
        val stillQueued = assertNotNull(database.outboxDao().find(second.operationId))
        assertEquals("queued", stillQueued.status)
        assertEquals(second.patchJson, stillQueued.patchJson)
    }

    private suspend fun discardAfterConflict(
        database: TandemDatabase,
        repository: LocalBudgetRepository,
        operationId: String,
        remaining: LocalBudgetMutationOutboxItem,
        metadata: String,
    ) {
        repository.retryBudgetMutationAfterReview(operationId)
        assertTrue(repository.beginBudgetMutation(operationId))
        repository.markBudgetMutationConflict(operationId, "http-409")
        assertEquals("conflict", database.outboxDao().find(operationId)?.status)

        repository.discardWrite(operationId)
        repository.replaceBudgetMutationQueue(listOf(remaining), metadata)
        val queue = repository.readBudgetMutationQueue()
        assertEquals(listOf(remaining.operationId), queue.items.map { it.operationId })
        assertEquals(metadata, queue.metadataJson)
        assertEquals("discarded", database.outboxDao().find(operationId)?.status)
        assertEquals(0, repository.pruneTerminalWrites())
    }

    private fun mutationOrder(vararg operationIds: String): String =
        """{"waitingForConnection":true,"operationOrder":[${operationIds.joinToString(",") { "\"$it\"" }}]}"""
}
