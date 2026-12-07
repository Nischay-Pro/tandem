package app.tandemforactual.data.store

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.database.AppPreferenceEntity
import app.tandemforactual.data.database.BudgetRecordDisplayMetadataMigration
import app.tandemforactual.data.database.BudgetRecordParentMetadataMigration
import app.tandemforactual.data.database.BudgetRecordSearchMetadataMigration
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LocalBudgetRepositoryTest {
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
                        payloadJson = "{\"expectedNextDate\":\"2026-11-15\"}",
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
                            payloadJson = "{\"expectedNextDate\":\"2026-12-15\"}",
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
                            payloadJson = "{\"expectedNextDate\":\"2026-12-15\"}",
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
                            payloadJson = "{\"expectedNextDate\":\"2026-11-15\"}",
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
                            payloadJson = "{\"expectedNextDate\":\"2026-11-16\"}",
                            createdAtEpochMs = 100L,
                        ),
                    )
                assertEquals("rejected", repository.markScheduleActionRejected(rejected.operationId, "invalid-schedule").status)
            } finally {
                database.close()
            }
        }

    @Test
    fun localBudgetDataGuardDetectsCachedSnapshotState() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }

                assertFalse(repository.hasAnyLocalBudgetData())
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                assertTrue(repository.hasAnyLocalBudgetData())
            } finally {
                database.close()
            }
        }

    @Test
    fun unresolvedWriteGuardTracksEveryNonterminalOutboxState() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val unresolvedStatuses = listOf("queued", "sending", "uncertain", "conflict", "rejected")

                unresolvedStatuses.forEachIndexed { index, status ->
                    val write =
                        repository.enqueueWrite(
                            createRequest(
                                operationId = "guard-$status",
                                idempotencyKey = "guard-key-$status",
                                recordId = "guard-record-$index",
                            ),
                        )
                    val queuedEntity = assertNotNull(database.outboxDao().find(write.operation.operationId))
                    database.outboxDao().put(
                        queuedEntity.copy(
                            status = status,
                            attemptCount = if (status == "queued") 0 else 1,
                        ),
                    )

                    assertTrue(repository.hasUnresolvedWrites(), "$status must block clearing local data")

                    database.outboxDao().put(queuedEntity.copy(status = "committed"))
                    assertFalse(repository.hasUnresolvedWrites(), "committed write must not block clearing local data")
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun clearingLocalDataRemovesInternalPreferencesAndPreservesUserPreferences() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val preferences = database.appPreferenceDao()
                preferences.putAll(
                    listOf(
                        AppPreferenceEntity(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "queued-reorders"),
                    ),
                )
                repository.clearAllLocalData()
                assertTrue(preferences.readAll().isEmpty())

                preferences.putAll(
                    listOf(
                        AppPreferenceEntity("theme", "dark"),
                        AppPreferenceEntity(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "queued-reorders"),
                    ),
                )
                repository.applySnapshot(BUDGET, GENERATION, "1", listOf(transaction()))
                val planning = PlanningStore(database.planningRecordDao(), BUDGET, PlanningCipher(PlanningCipher.newKey())) { 1L }
                planning.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
                repository.clearAllLocalData()
                assertEquals(listOf(AppPreferenceEntity("theme", "dark")), preferences.readAll())
                assertFalse(database.budgetSyncStateDao().hasAnyBudgetData())
                assertTrue(database.planningRecordDao().all(BUDGET).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun unsentWritesComeBackQueuedForReplay() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 500L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(operationId = "replay-1", idempotencyKey = "replay-key-1"))
                val queued = repository.budgetWrites(BUDGET).single()
                val outbox = database.outboxDao()
                outbox.put(queued.copy(status = "uncertain", attemptCount = 2, serverOperationId = "s", lastErrorCode = "e"))
                outbox.put(queued.copy(operationId = "sent", idempotencyKey = "sent-key", status = "committed"))

                val replay = repository.unsentWrites(BUDGET)
                assertEquals(listOf("replay-1"), replay.map { it.operationId })
                assertEquals(
                    queued.copy(
                        status = "queued",
                        attemptCount = 0,
                        serverOperationId = null,
                        lastErrorCode = null,
                        updatedAtEpochMs = 500L,
                    ),
                    replay.single(),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun removingABudgetCanKeepItsReplayInTheSameStep() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 300L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(operationId = "keep-1", idempotencyKey = "keep-key-1"))
                val replay = repository.unsentWrites(BUDGET)

                repository.removeBudget(BUDGET, keeping = replay)

                assertFalse(repository.hasCachedSnapshot(BUDGET))
                assertEquals(replay, repository.budgetWrites(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun aBudgetMovesItsWritesAndLeavesNoCopyBehind() =
        runBlocking {
            val source = newDatabase()
            val target = newDatabase()
            try {
                val repository = LocalBudgetRepository(source) { 200L }
                val destination = LocalBudgetRepository(target) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(operationId = "move-1", idempotencyKey = "move-key-1"))

                val writes = repository.budgetWrites(BUDGET)
                destination.importBudgetWrites(writes)
                destination.importBudgetWrites(writes)
                repository.removeBudget(BUDGET)

                assertFailsWith<InvalidLocalWriteException> { repository.removeBudget(" ") }
                assertFailsWith<InvalidLocalWriteException> { repository.budgetWrites("") }
                assertEquals(listOf("move-1"), destination.readPendingWrites(BUDGET).map { it.operationId })
                assertTrue(repository.budgetWrites(BUDGET).isEmpty())
                assertFalse(repository.hasCachedSnapshot(BUDGET))
            } finally {
                source.closeDatabase()
                target.close()
            }
        }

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
                        patchJson = "{\"operationId\":\"budget-move-1\"}",
                        createdAtEpochMs = 100L,
                    )
                val second =
                    first.copy(
                        operationId = "budget-hide-2",
                        action = "HIDE_CATEGORY",
                        recordId = "category-2",
                        patchJson = "{\"operationId\":\"budget-hide-2\"}",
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
                        patchJson = "{\"operationId\":\"budget-operation-1\"}",
                        createdAtEpochMs = 200L,
                    )
                repository.replaceBudgetMutationQueue(listOf(mutation), "{}")

                assertTrue(repository.beginBudgetMutation(mutation.operationId))
                assertFalse(repository.beginBudgetMutation(mutation.operationId))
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

                val retryLater = mutation.copy(operationId = "budget-operation-later", action = "CATEGORY")
                repository.replaceBudgetMutationQueue(listOf(retryLater), "{}")
                assertTrue(repository.beginBudgetMutation(retryLater.operationId))
                repository.returnBudgetMutationToQueue(retryLater.operationId, "retry-later")
                assertEquals("queued", database.outboxDao().find(retryLater.operationId)?.status)
                assertTrue(repository.beginBudgetMutation(retryLater.operationId))
                repository.markBudgetMutationRejected(retryLater.operationId, "http-400")
                assertEquals("rejected", repository.readPendingWrites(BUDGET).single().status)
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
                        patchJson = "{\"operationId\":\"budget-operation-rejected\"}",
                        createdAtEpochMs = 200L,
                    )
                repository.replaceBudgetMutationQueue(listOf(rejected), "{}")
                assertTrue(repository.beginBudgetMutation(rejected.operationId))
                repository.markBudgetMutationRejected(rejected.operationId, "operation_rejected")

                val replacement =
                    rejected.copy(
                        operationId = "budget-operation-retry",
                        patchJson = "{\"operationId\":\"budget-operation-retry\"}",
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
                        patchJson = "{\"operationId\":\"budget-operation-confirmed\"}",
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
                            payloadJson = "{\"expectedNextDate\":\"2026-11-15\"}",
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
                assertEquals("uncertain", database.outboxDao().find(scheduleAction.operationId)?.status)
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
            val firstOperationId = "budget-mutation-first"
            val secondOperationId = "budget-mutation-second"
            val first =
                LocalBudgetMutationOutboxItem(
                    operationId = firstOperationId,
                    budgetId = BUDGET,
                    action = "RENAME_CATEGORY",
                    recordId = "category-first",
                    patchJson = """{"name":"First"}""",
                    createdAtEpochMs = 100L,
                )
            val second =
                first.copy(
                    operationId = secondOperationId,
                    action = "HIDE_CATEGORY",
                    recordId = "category-second",
                    patchJson = """{"hidden":true}""",
                    createdAtEpochMs = 101L,
                )
            val initialMetadata =
                """{"waitingForConnection":true,"operationOrder":["$firstOperationId","$secondOperationId"]}"""
            val postDiscardMetadata =
                """{"waitingForConnection":true,"operationOrder":["$secondOperationId"]}"""

            try {
                val initialDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    val repository = LocalBudgetRepository(initialDatabase) { clock }
                    repository.replaceBudgetMutationQueue(listOf(first, second), initialMetadata)
                    assertTrue(repository.beginBudgetMutation(firstOperationId))
                    assertEquals(1, initialDatabase.outboxDao().find(firstOperationId)?.attemptCount)
                } finally {
                    initialDatabase.close()
                }

                // A device clock can move backwards while a write is in flight.
                clock = 50L
                val reopenedDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    val repository = LocalBudgetRepository(reopenedDatabase) { clock }
                    assertEquals(1, repository.recoverInterruptedWrites())

                    val recovered = repository.readBudgetMutationQueue()
                    assertEquals(listOf(firstOperationId, secondOperationId), recovered.items.map { it.operationId })
                    assertEquals(initialMetadata, recovered.metadataJson)
                    val uncertain = assertNotNull(reopenedDatabase.outboxDao().find(firstOperationId))
                    assertEquals("uncertain", uncertain.status)
                    assertEquals("budget-mutation:$firstOperationId", uncertain.idempotencyKey)
                    assertEquals(first.patchJson, uncertain.patchJson)
                    assertEquals(1, uncertain.attemptCount)
                    assertEquals("process-restarted-during-send", uncertain.lastErrorCode)
                    val stillQueued = assertNotNull(reopenedDatabase.outboxDao().find(secondOperationId))
                    assertEquals("queued", stillQueued.status)
                    assertEquals(second.patchJson, stillQueued.patchJson)

                    repository.retryBudgetMutationAfterReview(firstOperationId)
                    assertTrue(repository.beginBudgetMutation(firstOperationId))
                    repository.markBudgetMutationConflict(firstOperationId, "http-409")
                    assertEquals("conflict", reopenedDatabase.outboxDao().find(firstOperationId)?.status)

                    repository.discardWrite(firstOperationId)
                    repository.replaceBudgetMutationQueue(listOf(second), postDiscardMetadata)
                    val remaining = repository.readBudgetMutationQueue()
                    assertEquals(listOf(secondOperationId), remaining.items.map { it.operationId })
                    assertEquals(postDiscardMetadata, remaining.metadataJson)
                    assertEquals("discarded", reopenedDatabase.outboxDao().find(firstOperationId)?.status)
                    assertEquals(0, repository.pruneTerminalWrites())
                } finally {
                    reopenedDatabase.close()
                }

                val afterDiscardDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    val repository = LocalBudgetRepository(afterDiscardDatabase) { clock }
                    val recovered = repository.readBudgetMutationQueue()
                    assertEquals(listOf(secondOperationId), recovered.items.map { it.operationId })
                    assertEquals(postDiscardMetadata, recovered.metadataJson)
                    assertEquals("discarded", afterDiscardDatabase.outboxDao().find(firstOperationId)?.status)
                    assertEquals("queued", afterDiscardDatabase.outboxDao().find(secondOperationId)?.status)
                } finally {
                    afterDiscardDatabase.close()
                }
            } finally {
                File(databaseFile.absolutePath + "-wal").delete()
                File(databaseFile.absolutePath + "-shm").delete()
                databaseFile.delete()
            }
        }

    @Test
    fun remapPendingCategoryReferencesRewritesMatchingQueuedTransactionsOnly() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-remap", categoryId = "temporary-category"),
                        transaction(recordId = "txn-keep", categoryId = "other-category"),
                    ),
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-remap",
                        idempotencyKey = "key-remap",
                        recordId = "txn-remap",
                        patch = """{"category":"temporary-category"}""",
                        optimistic = """{"id":"txn-remap","amount":1200,"category":"temporary-category"}""",
                        projection =
                            LocalRecordProjection(
                                recordDate = "2026-10-01",
                                accountId = "checking",
                                categoryId = "temporary-category",
                                payeeId = "market",
                                amountMinor = 1200L,
                                budgetMonth = null,
                            ),
                    ),
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-keep",
                        idempotencyKey = "key-keep",
                        recordId = "txn-keep",
                        patch = """{"category":"other-category"}""",
                        optimistic = """{"id":"txn-keep","amount":1200,"category":"other-category"}""",
                        projection =
                            LocalRecordProjection(
                                recordDate = "2026-10-01",
                                accountId = "checking",
                                categoryId = "other-category",
                                payeeId = "market",
                                amountMinor = 1200L,
                                budgetMonth = null,
                            ),
                    ),
                )

                assertEquals(
                    1,
                    repository.remapPendingCategoryReferences(
                        BUDGET,
                        "temporary-category",
                        "actual-category",
                    ),
                )
                val remapped = repository.findWrite("op-remap")
                assertNotNull(remapped)
                assertEquals("""{"category":"actual-category"}""", remapped.patchJson)
                assertEquals(
                    """{"id":"txn-remap","amount":1200,"category":"actual-category"}""",
                    remapped.optimisticJson,
                )
                assertEquals("actual-category", remapped.optimisticCategoryId)
                assertEquals(
                    "actual-category",
                    repository.findRecord(BUDGET, "transaction", "txn-remap")?.categoryId,
                )
                val unchanged = repository.findWrite("op-keep")
                assertNotNull(unchanged)
                assertEquals("""{"category":"other-category"}""", unchanged.patchJson)
                assertEquals("other-category", unchanged.optimisticCategoryId)
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingPayeeReferencesRewritesQueuedTransactionsAfterOfflinePayeeCreate() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-payee", payeeId = "temporary-payee"),
                        transaction(recordId = "txn-other-payee", payeeId = "other-payee"),
                    ),
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-payee-remap",
                        idempotencyKey = "key-payee-remap",
                        recordId = "txn-payee",
                        patch = """{"payee":"temporary-payee"}""",
                        optimistic = """{"id":"txn-payee","amount":1200,"payee":"temporary-payee"}""",
                        projection =
                            LocalRecordProjection(
                                recordDate = "2026-10-01",
                                accountId = "checking",
                                categoryId = "food",
                                payeeId = "temporary-payee",
                                amountMinor = 1200L,
                                budgetMonth = null,
                            ),
                    ),
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-other-payee",
                        idempotencyKey = "key-other-payee",
                        recordId = "txn-other-payee",
                        patch = """{"payee":"other-payee"}""",
                        optimistic = """{"id":"txn-other-payee","amount":1200,"payee":"other-payee"}""",
                        projection =
                            LocalRecordProjection(
                                recordDate = "2026-10-01",
                                accountId = "checking",
                                categoryId = "food",
                                payeeId = "other-payee",
                                amountMinor = 1200L,
                                budgetMonth = null,
                            ),
                    ),
                )

                assertEquals(1, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))

                val remapped = repository.findWrite("op-payee-remap")
                assertNotNull(remapped)
                assertEquals("""{"payee":"actual-payee"}""", remapped.patchJson)
                assertEquals("""{"id":"txn-payee","amount":1200,"payee":"actual-payee"}""", remapped.optimisticJson)
                assertEquals("actual-payee", remapped.optimisticPayeeId)
                assertEquals("actual-payee", repository.findRecord(BUDGET, "transaction", "txn-payee")?.payeeId)
                assertEquals("other-payee", repository.findWrite("op-other-payee")?.optimisticPayeeId)
            } finally {
                database.close()
            }
        }

    @Test
    fun saveLocalPayeeCreatesAndUpdatesTheLocalPayeeRecord() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }

                repository.saveLocalPayee(BUDGET, "temporary-payee", "Corner Market")
                val created = assertNotNull(repository.findRecord(BUDGET, "payee", "temporary-payee"))
                assertEquals("{\"id\":\"temporary-payee\",\"name\":\"Corner Market\"}", created.localJson)
                assertEquals("Corner Market", created.displayName)
                assertFalse(created.localDeleted)
                assertFalse(created.remoteDeleted)

                repository.saveLocalPayee(BUDGET, "temporary-payee", "Corner Market Grocery")
                val updated = assertNotNull(repository.findRecord(BUDGET, "payee", "temporary-payee"))
                assertEquals("{\"id\":\"temporary-payee\",\"name\":\"Corner Market Grocery\"}", updated.localJson)
                assertEquals("Corner Market Grocery", updated.displayName)
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingAccountReferencesRewritesQueuedTransactionsAfterOfflineAccountCreate() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "txn-account", accountId = "temporary-account")),
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-account-remap",
                        idempotencyKey = "key-account-remap",
                        recordId = "txn-account",
                        patch = """{"account":"temporary-account"}""",
                        optimistic = """{"id":"txn-account","amount":1200,"account":"temporary-account"}""",
                        projection =
                            LocalRecordProjection(
                                recordDate = "2026-10-01",
                                accountId = "temporary-account",
                                categoryId = "food",
                                payeeId = null,
                                amountMinor = 1200L,
                                budgetMonth = null,
                            ),
                    ),
                )

                assertEquals(1, repository.remapPendingAccountReferences(BUDGET, "temporary-account", "actual-account"))

                val remapped = repository.findWrite("op-account-remap")
                assertNotNull(remapped)
                assertEquals("""{"account":"actual-account"}""", remapped.patchJson)
                assertEquals("""{"id":"txn-account","amount":1200,"account":"actual-account"}""", remapped.optimisticJson)
                assertEquals("actual-account", remapped.optimisticAccountId)
                assertEquals("actual-account", repository.findRecord(BUDGET, "transaction", "txn-account")?.accountId)
            } finally {
                database.close()
            }
        }

    @Test
    fun accountBalanceThroughADateCountsQueuedEditsButNotLaterRows() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(amountMinor = -200L),
                        transaction(recordId = "txn-2", date = "2026-12-01", amountMinor = 900L),
                    ),
                )
                repository.enqueueWrite(createRequest(amountMinor = -50L))

                assertEquals(-250L, repository.observeAccountBalanceThrough(BUDGET, "checking", "2026-11-25").first())
                assertEquals(650L, repository.observeAccountBalanceThrough(BUDGET, "checking", "2026-12-31").first())
                assertEquals(0L, repository.observeAccountBalanceThrough(BUDGET, "missing-account", "2026-12-31").first())
                assertEquals(-250L, repository.readAccountBalance(BUDGET, "checking", "2026-11-25"))
                assertEquals(650L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun clearedAccountBalanceAggregatesOnlyVisibleClearedTransactions() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(bodyJson = "{\"id\":\"txn-1\",\"amount\":-200,\"cleared\":true}", amountMinor = -200L),
                        transaction(
                            recordId = "txn-2",
                            bodyJson = "{\"id\":\"txn-2\",\"amount\":500,\"cleared\":false}",
                            amountMinor = 500L,
                        ),
                    ),
                )

                assertEquals(-200L, repository.observeClearedAccountBalance(BUDGET, "checking").first())
                assertEquals(0L, repository.observeClearedAccountBalance(BUDGET, "missing-account").first())
            } finally {
                database.close()
            }
        }

    @Test
    fun findRecordsByIdsBatchesLargeSelectionsAndReturnsOnlyVisibleRows() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val records = (0 until 405).map { index -> transaction(recordId = "txn-$index") }
                repository.applySnapshot(BUDGET, GENERATION, "c1", records)

                val selectedIds = records.map { it.recordId } + listOf("txn-1", "missing")
                val found = repository.findRecordsByIds(BUDGET, "transaction", selectedIds)

                assertEquals(405, found.size)
                assertEquals(records.map { it.recordId }.toSet(), found.map { it.recordId }.toSet())
                assertTrue(repository.findRecordsByIds(BUDGET, "transaction", emptyList()).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun displayMetadataMigrationBackfillsLocalAndRemoteBodiesAndSkipsInvalidJson() =
        runBlocking {
            val connection = BundledSQLiteDriver().open(":memory:")
            try {
                connection
                    .prepare(
                        "CREATE TABLE budget_records (recordId TEXT, localJson TEXT, remoteJson TEXT, displayName TEXT, notes TEXT)",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('local', '{"name":"Device name","notes":"Local note"}', '{"name":"Server name"}', NULL, NULL)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('remote', NULL, '{"name":"Server name","notes":"Server note"}', NULL, NULL)""",
                    ).use { it.step() }
                connection.prepare("INSERT INTO budget_records VALUES ('invalid', 'not-json', NULL, NULL, NULL)").use { it.step() }

                BudgetRecordDisplayMetadataMigration().onPostMigrate(connection)

                val statement = connection.prepare("SELECT recordId, displayName, notes FROM budget_records ORDER BY recordId")
                val metadata =
                    buildList {
                        statement.use {
                            while (it.step()) {
                                add(
                                    Triple(
                                        it.getText(0),
                                        if (it.isNull(1)) null else it.getText(1),
                                        if (it.isNull(2)) null else it.getText(2),
                                    ),
                                )
                            }
                        }
                    }
                assertEquals(
                    listOf(
                        Triple("invalid", null, null),
                        Triple("local", "Device name", "Local note"),
                        Triple("remote", "Server name", "Server note"),
                    ),
                    metadata,
                )
            } finally {
                connection.close()
            }
        }

    @Test
    fun roomMigrationsFromEverySavedVersionPreserveBudgetMutationOutboxRows() =
        runBlocking {
            for (schemaVersion in 1..8) {
                val databaseFile = File.createTempFile("tandem-schema-$schemaVersion-", ".db")
                databaseFile.delete()
                try {
                    createLegacyDatabaseWithBudgetMutation(schemaVersion, databaseFile.absolutePath)

                    val migratedDatabase = persistentDatabase(databaseFile.absolutePath)
                    try {
                        val repository = LocalBudgetRepository(migratedDatabase) { 1_000L }
                        val restored = repository.readBudgetMutationQueue()
                        val operation = assertNotNull(migratedDatabase.outboxDao().find("migration-budget-write"))

                        assertEquals(listOf("migration-budget-write"), restored.items.map { it.operationId }, "schema $schemaVersion")
                        assertEquals("{\"operationOrder\":[\"migration-budget-write\"]}", restored.metadataJson)
                        assertEquals("uncertain", operation.status)
                        assertEquals("budget-mutation:migration-budget-write", operation.idempotencyKey)
                        assertEquals("{\"name\":\"Needs review\"}", operation.patchJson)
                        assertEquals(2, operation.attemptCount)
                        assertEquals("network-timeout", operation.lastErrorCode)
                    } finally {
                        migratedDatabase.close()
                    }
                } finally {
                    File(databaseFile.absolutePath + "-wal").delete()
                    File(databaseFile.absolutePath + "-shm").delete()
                    databaseFile.delete()
                }
            }
        }

    @Test
    fun searchMetadataMigrationBackfillsTransactionFlagsAndSkipsInvalidJson() =
        runBlocking {
            val connection = BundledSQLiteDriver().open(":memory:")
            try {
                connection
                    .prepare(
                        "CREATE TABLE budget_records (recordId TEXT, recordType TEXT, localJson TEXT, remoteJson TEXT, cleared INTEGER, reconciled INTEGER, approved INTEGER, matched INTEGER, transfer INTEGER)",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('local', 'transaction', '{"cleared":"reconciled","approved":true,"matched":false,"transfer_id":"other"}', '{"cleared":false}', NULL, NULL, NULL, NULL, NULL)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('remote', 'transaction', NULL, '{"cleared":false,"reconciled":false,"approved":false,"matched":true,"is_transfer":false}', NULL, NULL, NULL, NULL, NULL)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        "INSERT INTO budget_records VALUES ('invalid', 'transaction', 'not-json', NULL, NULL, NULL, NULL, NULL, NULL)",
                    ).use {
                        it.step()
                    }

                BudgetRecordSearchMetadataMigration().onPostMigrate(connection)

                val statement =
                    connection.prepare(
                        "SELECT recordId, cleared, reconciled, approved, matched, transfer FROM budget_records ORDER BY recordId",
                    )
                val metadata =
                    buildList {
                        statement.use {
                            while (it.step()) {
                                add(
                                    listOf(
                                        it.getText(0),
                                        if (it.isNull(1)) null else it.getLong(1).toString(),
                                        if (it.isNull(2)) null else it.getLong(2).toString(),
                                        if (it.isNull(3)) null else it.getLong(3).toString(),
                                        if (it.isNull(4)) null else it.getLong(4).toString(),
                                        if (it.isNull(5)) null else it.getLong(5).toString(),
                                    ),
                                )
                            }
                        }
                    }
                assertEquals(
                    listOf(
                        listOf("invalid", null, null, null, null, null),
                        listOf("local", "1", "1", "1", "0", "1"),
                        listOf("remote", "0", "0", "0", "1", "0"),
                    ),
                    metadata,
                )
            } finally {
                connection.close()
            }
        }

    @Test
    fun parentMetadataMigrationChecksLocalAndRemoteJsonAndSkipsMalformedBodies() =
        runBlocking {
            val connection = BundledSQLiteDriver().open(":memory:")
            try {
                connection
                    .prepare(
                        "CREATE TABLE budget_records (recordId TEXT, recordType TEXT, localJson TEXT, remoteJson TEXT, isParent INTEGER)",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('remote-parent', 'transaction', '{"amount":-500}', '{"is_parent":true}', 0)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('local-parent', 'transaction', '{"isParent":true}', NULL, 0)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('ordinary', 'transaction', '{"is_parent":false}', NULL, 1)""",
                    ).use { it.step() }
                connection
                    .prepare(
                        "INSERT INTO budget_records VALUES ('invalid', 'transaction', 'not-json', NULL, 1)",
                    ).use { it.step() }
                connection
                    .prepare(
                        """INSERT INTO budget_records VALUES ('category', 'category', '{"is_parent":true}', NULL, 0)""",
                    ).use { it.step() }

                BudgetRecordParentMetadataMigration().onPostMigrate(connection)

                val statement = connection.prepare("SELECT recordId, isParent FROM budget_records ORDER BY recordId")
                val metadata =
                    buildList {
                        statement.use {
                            while (it.step()) add(it.getText(0) to it.getLong(1).toInt())
                        }
                    }
                assertEquals(
                    listOf("category" to 0, "invalid" to 0, "local-parent" to 1, "ordinary" to 0, "remote-parent" to 1),
                    metadata,
                )
            } finally {
                connection.close()
            }
        }

    @Test
    fun searchableTransactionProjectionUsesCachedColumnsForRemoteAndLocalRecords() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(
                            recordId = "remote",
                            bodyJson =
                                """{"cleared":"reconciled","approved":true,"matched":false,"transfer_id":"other","notes":"remote note","is_parent":true}""",
                        ),
                    ),
                )

                assertEquals(
                    listOf("remote", "2026-10-01", "checking", "food", "market", 1000L, "remote note", true, true, true, false, true, true),
                    repository.observeSearchableTransactions(BUDGET).first().single().let {
                        listOf(
                            it.recordId,
                            it.recordDate,
                            it.accountId,
                            it.categoryId,
                            it.payeeId,
                            it.amountMinor,
                            it.notes,
                            it.cleared,
                            it.reconciled,
                            it.approved,
                            it.matched,
                            it.transfer,
                            it.isParent,
                        )
                    },
                )

                repository.enqueueWrite(
                    updateRequest(
                        recordId = "remote",
                        optimistic =
                            """{"id":"remote","cleared":false,"reconciled":false,"approved":false,"matched":true,"isTransfer":false,"notes":"local note","isParent":false}""",
                    ),
                )
                val local = repository.observeSearchableTransactions(BUDGET).first().single()
                assertEquals("local note", local.notes)
                assertEquals(false, local.cleared)
                assertEquals(false, local.reconciled)
                assertEquals(false, local.approved)
                assertEquals(true, local.matched)
                assertEquals(false, local.transfer)
                assertEquals(false, local.isParent)

                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c2",
                    listOf(transaction(recordId = "remote", bodyJson = """{"isParent":true}""")),
                )
                assertEquals(
                    false,
                    repository
                        .observeSearchableTransactions(BUDGET)
                        .first()
                        .single()
                        .isParent,
                )

                repository.enqueueWrite(createRequest(optimistic = """{"id":"txn-local","amount":1200,"isParent":true}"""))
                assertEquals(
                    true,
                    repository
                        .observeSearchableTransactions(BUDGET)
                        .first()
                        .single { it.recordId == "txn-local" }
                        .isParent,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun cachedBudgetIdsIncludeSnapshotsAfterFailedRefreshAndSortByLastSuccessfulSync() =
        runBlocking {
            val database = newDatabase()
            try {
                var now = 100L
                val repository = LocalBudgetRepository(database) { now }
                repository.applySnapshot("older-budget", GENERATION, "c1", emptyList())
                now = 200L
                repository.applySnapshot("newer-budget", GENERATION, "c1", emptyList())
                now = 300L
                repository.markSyncFailed("newer-budget", "connection-lost")
                val newestState = assertNotNull(database.budgetSyncStateDao().find("newer-budget"))
                database.budgetSyncStateDao().put(newestState.copy(cursor = null))

                assertTrue(repository.hasCachedSnapshot("newer-budget"))
                assertEquals(listOf("newer-budget", "older-budget"), repository.findCachedBudgetIds())
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetDisplaySettingsPersistAcrossSnapshotsAndIncrementalSync() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val canadaSettings =
                    BudgetDisplaySettings(
                        currencyCode = "CAD",
                        currencySymbol = "CA$",
                        currencyFractionDigits = 2,
                        numberFormat = "comma-dot",
                        hideFraction = true,
                        currencySymbolPosition = "after",
                        currencySpaceBetweenAmountAndSymbol = true,
                    )
                val usaSettings = canadaSettings.copy(currencyCode = "USD")
                assertEquals(
                    FullSnapshotResult.APPLIED,
                    repository.applyFullSnapshot(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        cursor = "c1",
                        expectedCheckpoint = null,
                        records = listOf(transaction()),
                        displaySettings = canadaSettings,
                    ),
                )
                assertEquals(canadaSettings, repository.readBudgetDisplaySettings(BUDGET))
                assertEquals(1L, repository.countVisibleRecords(BUDGET, "transaction"))

                assertEquals(
                    ChangePageResult.APPLIED,
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = emptyList(),
                            displaySettings = usaSettings,
                        ),
                    ),
                )

                assertEquals(usaSettings, LocalBudgetRepository(database) { 200L }.readBudgetDisplaySettings(BUDGET))

                assertEquals(
                    FullSnapshotResult.APPLIED,
                    repository.applyFullSnapshot(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        cursor = "c3",
                        expectedCheckpoint = BudgetSyncCheckpoint(GENERATION, "c2"),
                        records = listOf(transaction()),
                    ),
                )
                assertEquals(usaSettings, repository.readBudgetDisplaySettings(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun pagedSnapshotStaysStagedUntilAtomicFinalizeAndRemovesMissingRecords() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "1",
                    listOf(transaction(), transaction(recordId = "old-record")),
                )
                val settings =
                    BudgetDisplaySettings(
                        currencyCode = "JPY",
                        currencySymbol = "¥",
                        currencyFractionDigits = 0,
                        numberFormat = "comma-dot",
                        hideFraction = false,
                        currencySymbolPosition = "before",
                        currencySpaceBetweenAmountAndSymbol = false,
                    )
                repository.storeBudgetDisplaySettings(BUDGET, GENERATION, settings)
                val expectedCheckpoint = assertNotNull(repository.readSyncCheckpoint(BUDGET))
                val nextGeneration = "bcbf9837-9e95-4c34-86f4-2f90cdce943e"
                val incoming =
                    listOf(
                        transaction(generation = nextGeneration, revision = "new-r1"),
                        transaction(recordId = "new-record", generation = nextGeneration, revision = "new-r2"),
                    )
                repository.beginPagedSnapshot(BUDGET, nextGeneration, "9", expectedCheckpoint)
                repository.stageSnapshotPage(BUDGET, nextGeneration, "9", incoming.take(1))
                repository.stageSnapshotPage(BUDGET, nextGeneration, "9", incoming.drop(1))

                assertEquals(listOf("old-record", "txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId }.sorted())
                assertEquals(
                    FullSnapshotResult.APPLIED,
                    repository.finishPagedSnapshot(BUDGET, nextGeneration, "9", null),
                )
                assertEquals(listOf("new-record", "txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId }.sorted())
                assertEquals(settings, repository.readBudgetDisplaySettings(BUDGET))
                assertEquals(nextGeneration, repository.readSyncCheckpoint(BUDGET)?.generation)
                assertNull(database.budgetSnapshotDao().findProgress(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun stagedSnapshotRejectsWrongGenerationsAndDuplicateRecords() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.beginPagedSnapshot(BUDGET, GENERATION, "1", null)

                val wrongGeneration =
                    runCatching {
                        repository.stageSnapshotPage(
                            BUDGET,
                            GENERATION,
                            "1",
                            listOf(transaction(generation = "generation-2")),
                        )
                    }.exceptionOrNull()
                val duplicateRecords =
                    runCatching {
                        repository.stageSnapshotPage(
                            BUDGET,
                            GENERATION,
                            "1",
                            listOf(transaction("duplicate"), transaction("duplicate")),
                        )
                    }.exceptionOrNull()

                assertEquals("A record generation must match its snapshot page", wrongGeneration?.message)
                assertEquals("A snapshot page cannot contain duplicate records", duplicateRecords?.message)
            } finally {
                database.close()
            }
        }

    @Test
    fun legacyUnclearedStateMapsToFalse() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "1",
                    listOf(transaction(bodyJson = """{"cleared":"uncleared"}""")),
                )

                assertEquals(
                    false,
                    repository
                        .observeSearchableTransactions(BUDGET)
                        .first()
                        .single()
                        .cleared,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun pagedSnapshotWithAStaleCheckpointIsDiscardedWithoutReplacingTheCache() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "1", listOf(transaction()))
                val expectedCheckpoint = assertNotNull(repository.readSyncCheckpoint(BUDGET))
                val nextGeneration = "bcbf9837-9e95-4c34-86f4-2f90cdce943e"
                repository.beginPagedSnapshot(BUDGET, nextGeneration, "9", expectedCheckpoint)
                repository.stageSnapshotPage(
                    BUDGET,
                    nextGeneration,
                    "9",
                    listOf(transaction(recordId = "replacement", generation = nextGeneration)),
                )
                repository.applyChangePage(
                    BudgetChangePage(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        fromCursor = "1",
                        nextCursor = "2",
                        changes = emptyList(),
                    ),
                )

                assertEquals(
                    FullSnapshotResult.STALE_CHECKPOINT,
                    repository.finishPagedSnapshot(BUDGET, nextGeneration, "9", null),
                )
                assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun selectedMonthLookupReturnsOnlyItsRecordAndDisplayMetadataTracksTheActiveJson() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val october =
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "budget-month",
                        recordId = "2026-10",
                        revision = "october-r1",
                        bodyJson = """{"month":"2026-10","categoryGroups":[]}""",
                        generation = GENERATION,
                        recordDate = "2026-10-01",
                    )
                val september = october.copy(recordId = "2026-09", revision = "september-r1", recordDate = "2026-09-01")
                val namedTransaction =
                    transaction(
                        bodyJson = """{"id":"txn-1","name":"Corner Market","notes":"weekly groceries","amount":1000}""",
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(october, september, namedTransaction))

                assertEquals(listOf("2026-10", "2026-09"), repository.findRecordIds(BUDGET, "budget-month"))
                assertEquals("2026-10", repository.observeRecord(BUDGET, "budget-month", "2026-10").first()?.recordId)
                val synced = repository.findRecord(BUDGET, "transaction", "txn-1")
                assertEquals("Corner Market", synced?.displayName)
                assertEquals("weekly groceries", synced?.notes)

                repository.enqueueWrite(
                    updateRequest(
                        optimistic = """{"id":"txn-1","name":"Corner Market","notes":"hardware store","amount":1200}""",
                    ),
                )
                val local = repository.findRecord(BUDGET, "transaction", "txn-1")
                assertEquals("Corner Market", local?.displayName)
                assertEquals("hardware store", local?.notes)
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
                    "{\"id\":\"txn-1\",\"amount\":1200}",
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
    fun persistedStatusNamesRemainStableForQueueRecovery() {
        assertEquals(
            listOf("IDLE", "SYNCING", "READY", "NEEDS_FULL_SYNC", "FAILED"),
            BudgetSyncStatus.entries.map { it.name },
        )
        assertEquals(
            listOf("QUEUED", "SENDING", "UNCERTAIN", "CONFLICT", "COMMITTED", "REJECTED", "SUPERSEDED", "DISCARDED"),
            LocalWriteStatus.entries.map { it.name },
        )
        assertEquals(listOf("CREATE", "UPDATE", "DELETE"), LocalWriteAction.entries.map { it.name })
    }

    @Test
    fun outboxStatusesSurviveReopenAndOnlyReviewableWritesCanBeDiscarded() =
        runBlocking {
            val databaseFile = File.createTempFile("tandem-outbox-statuses-", ".db")
            databaseFile.delete()
            val persistedStatuses =
                listOf(
                    "queued" to "queued",
                    "sending" to "sending",
                    "uncertain" to "uncertain",
                    "conflict" to "conflict",
                    "rejected" to "rejected",
                    "committed" to "committed",
                    "discarded" to "discarded",
                    "superseded" to "superseded",
                )
            try {
                val firstDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    persistedStatuses.forEach { (operationId, status) ->
                        firstDatabase.outboxDao().put(
                            outboxOperation(
                                operationId = "op-$operationId",
                                idempotencyKey = "key-$operationId",
                                recordId = "txn-$operationId",
                                status = status,
                                attemptCount = if (status == "queued") 0 else 1,
                            ),
                        )
                    }
                } finally {
                    firstDatabase.close()
                }

                val reopenedDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    val repository = LocalBudgetRepository(reopenedDatabase) { 200L }

                    for ((operationId, status) in persistedStatuses) {
                        assertEquals(
                            status,
                            repository.findWrite("op-$operationId")?.status,
                            "$operationId status after reopen",
                        )
                    }

                    val discardableStatuses = setOf("queued", "uncertain", "conflict", "rejected")
                    for ((operationId, status) in persistedStatuses) {
                        val id = "op-$operationId"
                        if (status in discardableStatuses) {
                            assertEquals("discarded", repository.discardWrite(id).status, id)
                        } else {
                            assertFails<InvalidLocalWriteException> { repository.discardWrite(id) }
                            assertEquals(status, repository.findWrite(id)?.status, "$id must remain unchanged")
                        }
                    }
                } finally {
                    reopenedDatabase.close()
                }
            } finally {
                File(databaseFile.absolutePath + "-wal").delete()
                File(databaseFile.absolutePath + "-shm").delete()
                databaseFile.delete()
            }
        }

    @Test
    fun terminalWriteRetentionPrunesOnlyExpiredHistoryAndKeepsUnresolvedWrites() =
        runBlocking {
            val database = newDatabase()
            try {
                val nowEpochMs = 20_000_000_000L
                val repository = LocalBudgetRepository(database) { nowEpochMs }
                val cutoff = nowEpochMs - TERMINAL_OUTBOX_RETENTION_MILLIS
                val expiredTerminalStatuses =
                    listOf(
                        "expired-committed" to LocalWriteStatus.COMMITTED,
                        "expired-discarded" to LocalWriteStatus.DISCARDED,
                        "expired-superseded" to LocalWriteStatus.SUPERSEDED,
                    )
                val retainedStatuses =
                    listOf(
                        "boundary-committed" to LocalWriteStatus.COMMITTED,
                        "recent-committed" to LocalWriteStatus.COMMITTED,
                        "queued" to LocalWriteStatus.QUEUED,
                        "sending" to LocalWriteStatus.SENDING,
                        "uncertain" to LocalWriteStatus.UNCERTAIN,
                        "conflict" to LocalWriteStatus.CONFLICT,
                        "rejected" to LocalWriteStatus.REJECTED,
                    )

                for ((id, status) in expiredTerminalStatuses + retainedStatuses) {
                    val recordId = "txn-$id"
                    repository.enqueueWrite(createRequest(operationId = id, idempotencyKey = "key-$id", recordId = recordId))
                    val queued = assertNotNull(database.outboxDao().find(id))
                    val updatedAtEpochMs =
                        when {
                            id.startsWith("expired-") -> cutoff - 1L
                            id == "boundary-committed" -> cutoff
                            id == "recent-committed" -> nowEpochMs
                            else -> cutoff - 1L
                        }
                    database.outboxDao().put(
                        queued.copy(status = status.name.lowercase(), updatedAtEpochMs = updatedAtEpochMs),
                    )
                }
                repository.replaceBudgetMutationQueue(emptyList(), "{\"sequence\":9}")
                val metadata = database.outboxDao().findByRecordType("budget-mutation-metadata").single()
                database.outboxDao().put(metadata.copy(updatedAtEpochMs = cutoff - 1L))

                assertEquals(3, repository.pruneTerminalWrites(nowEpochMs))
                for ((id, _) in expiredTerminalStatuses) {
                    assertNull(database.outboxDao().find(id), "$id should be pruned")
                }
                for ((id, _) in retainedStatuses) {
                    assertNotNull(database.outboxDao().find(id), "$id should be preserved")
                }
                assertNotNull(database.outboxDao().find(metadata.operationId), "budget queue metadata should be preserved")
                Unit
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
                        optimistic = "{\"id\":\"txn-local\",\"amount\":1000}",
                    )
                repository.enqueueWrite(first)
                val replacement =
                    first.copy(
                        operationId = "create-2",
                        idempotencyKey = "create-key-2",
                        patchJson = "{\"amount\":1500}",
                        optimisticJson = "{\"id\":\"txn-local\",\"amount\":1500}",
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
                        baseSnapshot = "{\"id\":\"txn-2\",\"amount\":1000}",
                        optimistic = "{\"id\":\"txn-2\",\"amount\":1200}",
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
                assertEquals("{\"id\":\"txn-1\",\"amount\":1200}", repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
                assertEquals("{\"id\":\"txn-2\",\"amount\":1200}", repository.findRecord(BUDGET, "transaction", "txn-2")?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun fullSnapshotRejectsWrongGenerationAndDuplicateRecordsAtomically() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))

                assertFails<InvalidLocalWriteException> {
                    repository.applySnapshot(BUDGET, "generation-2", "c2", listOf(transaction()))
                }
                assertFails<InvalidLocalWriteException> {
                    repository.applySnapshot(
                        BUDGET,
                        GENERATION,
                        "c3",
                        listOf(transaction(), transaction(revision = "revision-duplicate")),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.applySnapshot(
                        BUDGET,
                        GENERATION,
                        "c4",
                        listOf(transaction().copy(budgetId = "another-budget")),
                    )
                }

                assertEquals(transaction().bodyJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteJson)
                assertEquals("c1", repository.readSyncState(BUDGET)?.cursor)
            } finally {
                database.close()
            }
        }

    @Test
    fun pendingWritesSurviveDatabaseReopenAndSendingWritesBecomeUncertain() =
        runBlocking {
            val databaseFile = File.createTempFile("tandem-budget-", ".db")
            databaseFile.delete()
            try {
                val firstDatabase = persistentDatabase(databaseFile.absolutePath)
                val firstRepository = LocalBudgetRepository(firstDatabase) { 100L }
                firstRepository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val write = firstRepository.enqueueWrite(updateRequest())
                firstRepository.claimNextWrite(BUDGET)
                firstDatabase.close()

                val reopenedDatabase = persistentDatabase(databaseFile.absolutePath)
                try {
                    val reopenedRepository = LocalBudgetRepository(reopenedDatabase) { 200L }
                    assertEquals("c1", reopenedRepository.readSyncState(BUDGET)?.cursor)
                    assertEquals("sending", reopenedRepository.readPendingWrites(BUDGET).single().status)
                    assertEquals(1, reopenedRepository.recoverInterruptedWrites())

                    val recovered = reopenedRepository.readPendingWrites(BUDGET).single()
                    assertEquals(write.operation.operationId, recovered.operationId)
                    assertEquals("uncertain", recovered.status)
                    assertEquals(
                        "{\"id\":\"txn-1\",\"amount\":1200}",
                        reopenedRepository.findRecords(BUDGET, "transaction").single().localJson,
                    )
                } finally {
                    reopenedDatabase.close()
                }
            } finally {
                File(databaseFile.absolutePath + "-wal").delete()
                File(databaseFile.absolutePath + "-shm").delete()
                databaseFile.delete()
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

                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(updateRequest(recordId = "missing"))
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(operationId = "stale", idempotencyKey = "stale-key", baseRevision = "revision-old"),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "duplicate-create",
                            idempotencyKey = "duplicate-create-key",
                            action = LocalWriteAction.CREATE,
                            baseRevision = null,
                            baseSnapshot = null,
                            optimistic = "{\"id\":\"txn-1\",\"amount\":2000}",
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "create-without-projection",
                            idempotencyKey = "create-without-projection-key",
                            recordId = "txn-new",
                            action = LocalWriteAction.CREATE,
                            baseRevision = null,
                            baseSnapshot = null,
                            optimistic = "{\"id\":\"txn-new\",\"amount\":1000}",
                            projection = null,
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "invalid-delete-projection",
                            idempotencyKey = "invalid-delete-projection-key",
                            action = LocalWriteAction.DELETE,
                            optimistic = null,
                            projection = LocalRecordProjection(null, null, null, null, null, null),
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "invalid-delete",
                            idempotencyKey = "invalid-delete-key",
                            action = LocalWriteAction.DELETE,
                        ),
                    )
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

    @Test
    fun nonTransactionDeletesAndUnknownRecordDeletesCreateTombstones() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                val result =
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes =
                                listOf(
                                    BudgetChange.Delete(BUDGET, "category", "category-gone", "category-rev-1"),
                                    BudgetChange.Delete(BUDGET, "transaction", "transaction-gone", "transaction-rev-1"),
                                ),
                        ),
                    )

                assertEquals(ChangePageResult.APPLIED, result)
                assertTrue(assertNotNull(repository.findRecord(BUDGET, "category", "category-gone")).remoteDeleted)
                assertTrue(assertNotNull(repository.findRecord(BUDGET, "transaction", "transaction-gone")).remoteDeleted)
            } finally {
                database.close()
            }
        }

    @Test
    fun invalidChangePagesAndIdentifiersAreRejectedBeforeApplying() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))

                assertFails<InvalidLocalWriteException> {
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = listOf(transactionChange().copy(record = transaction().copy(budgetId = "other-budget"))),
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> {
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = listOf(transactionChange(generation = "other-generation")),
                        ),
                    )
                }
                assertFails<InvalidLocalWriteException> { repository.markSyncFailed(BUDGET, " ") }
                assertEquals("c1", repository.readSyncState(BUDGET)?.cursor)
                assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
            } finally {
                database.close()
            }
        }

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
                        patch = "{\"amount\":1300,\"notes\":\"coffee\"}",
                        optimistic = "{\"id\":\"txn-1\",\"amount\":1300,\"notes\":\"coffee\"}",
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
                        patch = "{\"amount\":1400,\"notes\":\"revised\"}",
                        optimistic = "{\"id\":\"txn-1\",\"amount\":1400,\"notes\":\"revised\"}",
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
                        patch = "{\"amount\":1400,\"notes\":\"revised\"}",
                        optimistic = "{\"id\":\"txn-1\",\"amount\":1400,\"notes\":\"revised\"}",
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

                val uncertain =
                    repository.enqueueWrite(
                        updateRequest(
                            recordId = "txn-2",
                            operationId = "uncertain-op",
                            idempotencyKey = "uncertain-key",
                        ),
                    )
                val uncertainClaim = repository.claimNextWrite(BUDGET)
                assertEquals(uncertain.operation.operationId, uncertainClaim?.operationId)
                repository.markWriteUncertain(uncertain.operation.operationId, "network-timeout")
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            recordId = "txn-2",
                            operationId = "uncertain-edit",
                            idempotencyKey = "uncertain-edit-key",
                        ),
                    )
                }

                val conflicted =
                    repository.enqueueWrite(
                        updateRequest(recordId = "txn-3", operationId = "conflict-op", idempotencyKey = "conflict-key"),
                    )
                repository.claimNextWrite(BUDGET)
                repository.markWriteConflict(
                    conflicted.operation.operationId,
                    "concurrent-edit",
                    transaction(recordId = "txn-3", revision = "revision-3"),
                )
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(
                        updateRequest(
                            recordId = "txn-3",
                            operationId = "conflict-edit",
                            idempotencyKey = "conflict-edit-key",
                            baseRevision = "revision-3",
                        ),
                    )
                }
                assertEquals("sending", repository.findWrite(sending.operation.operationId)?.status)
                assertEquals("uncertain", repository.findWrite(uncertain.operation.operationId)?.status)
                assertEquals("conflict", repository.findWrite(conflicted.operation.operationId)?.status)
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

    @Test
    fun claimedWritesBecomeUncertainAfterRestartAndBlockLaterWrites() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest())

                val claim = assertNotNull(repository.claimNextWrite(BUDGET))
                assertEquals("sending", claim.status)
                assertEquals(1, claim.attemptCount)
                assertNull(repository.claimNextWrite(BUDGET))
                assertEquals(1, repository.recoverInterruptedWrites())

                val uncertain = repository.readPendingWrites(BUDGET).single()
                assertEquals("uncertain", uncertain.status)
                assertEquals("key-1", uncertain.idempotencyKey)
                assertNull(repository.claimNextWrite(BUDGET))
                assertFails<LocalOperationConflictException> {
                    repository.enqueueWrite(updateRequest(operationId = "op-2", idempotencyKey = "key-2"))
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
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1500,\"notes\":\"web edit\"}",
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
                assertEquals("{\"id\":\"txn-1\",\"amount\":1200}", row.localJson)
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
                        optimistic = "{\"id\":\"txn-1\",\"amount\":1800}",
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
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1500}",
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
                            optimistic = "{\"id\":\"txn-1\",\"amount\":1700}",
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
                assertEquals("{\"id\":\"txn-1\",\"amount\":1200}", repository.findRecord(BUDGET, "transaction", "txn-1")?.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun rejectedEditsRestoreRemoteProjectionAndDoNotLeavePhantomCreates() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remoteBody =
                    """{"id":"txn-1","amount":1000,"date":"2026-10-01","account":"checking","category":"food","payee":"market","month":"2026-10"}"""
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(bodyJson = remoteBody, budgetMonth = "2026-10")),
                )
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
                            baseSnapshot = remoteBody,
                        ),
                    )
                repository.claimNextWrite(BUDGET)
                repository.markWriteRejected(delete.operation.operationId, "validation-rejected")
                assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })

                val create =
                    updateRequest(
                        operationId = "op-create-rejected",
                        idempotencyKey = "key-create-rejected",
                        recordId = "txn-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch = "{\"amount\":700}",
                        optimistic = "{\"id\":\"txn-local\",\"amount\":700}",
                    )
                repository.enqueueWrite(create)
                repository.claimNextWrite(BUDGET)
                repository.markWriteRejected(create.operationId, "validation-rejected")

                assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)
                assertEquals("rejected", database.outboxDao().find(create.operationId)?.status)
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
                            patch = "{\"amount\":1200,\"date\":\"2026-10-03\",\"category\":\"rent\"}",
                            optimistic = "{\"id\":\"txn-1\",\"amount\":1200,\"date\":\"2026-10-03\",\"category\":\"rent\"}",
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
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1250}",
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
    fun remoteDeleteConflictsWithAnUnsentEditButKeepsItsDraftVisible() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest())

                val result =
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = listOf(BudgetChange.Delete(BUDGET, "transaction", "txn-1", "r2")),
                        ),
                    )

                val record = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals(ChangePageResult.APPLIED, result)
                assertTrue(record.remoteDeleted)
                assertTrue(record.localJson != null)
                assertEquals("conflict", repository.readPendingWrites(BUDGET).single().status)
                assertEquals(listOf("txn-1"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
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
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1200}",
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

    @Test
    fun cursorAndGenerationDivergenceRequireAFullSnapshotWithoutApplyingChanges() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val first =
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = null,
                            nextCursor = "c1",
                            changes = listOf(transactionChange()),
                        ),
                    )
                assertEquals(ChangePageResult.APPLIED, first)
                assertEquals("c1", repository.readSyncState(BUDGET)?.cursor)

                val cursorMismatch =
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "old-cursor",
                            nextCursor = "c2",
                            changes = listOf(transactionChange(recordId = "should-not-apply")),
                        ),
                    )
                assertEquals(ChangePageResult.NEEDS_FULL_SYNC, cursorMismatch)
                assertNull(repository.findRecord(BUDGET, "transaction", "should-not-apply"))
                assertEquals(BudgetSyncStatus.NEEDS_FULL_SYNC.name, repository.readSyncState(BUDGET)?.status)

                repository.applySnapshot(BUDGET, GENERATION, "c3", listOf(transaction()))
                val generationChange =
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = "restored-generation",
                            fromCursor = "c3",
                            nextCursor = "c4",
                            changes = listOf(transactionChange(recordId = "also-not-applied", generation = "restored-generation")),
                        ),
                    )
                assertEquals(ChangePageResult.NEEDS_FULL_SYNC, generationChange)
                assertNull(repository.findRecord(BUDGET, "transaction", "also-not-applied"))
            } finally {
                database.close()
            }
        }

    @Test
    fun fullSnapshotBatchUpsertPreservesLocalOverlayAndProjection() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val localProjection = LocalRecordProjection("2026-10-03", "savings", "rent", "landlord", 1200L, "2026-10")
                val localWrite =
                    updateRequest(
                        patch = "{\"amount\":1200}",
                        optimistic = "{\"id\":\"txn-1\",\"amount\":1200}",
                        projection = localProjection,
                    )
                repository.enqueueWrite(localWrite)

                val updatedRemote =
                    transaction(
                        revision = "revision-2",
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1500}",
                        date = "2026-10-04",
                        accountId = "remote-account",
                        categoryId = "remote-category",
                        payeeId = "remote-payee",
                        amountMinor = 1500L,
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c2", listOf(updatedRemote, transaction(recordId = "txn-2")))

                val row = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertEquals(updatedRemote.bodyJson, row.remoteJson)
                assertEquals(localWrite.optimisticJson, row.localJson)
                assertEquals(localProjection.recordDate, row.recordDate)
                assertEquals(localProjection.accountId, row.accountId)
                assertEquals(localProjection.categoryId, row.categoryId)
                assertEquals(localProjection.payeeId, row.payeeId)
                assertEquals(localProjection.amountMinor, row.amountMinor)
                assertEquals(localProjection.budgetMonth, row.budgetMonth)
                assertEquals(listOf("txn-1", "txn-2"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun staleFullSnapshotCannotOverwriteChangesAppliedAfterItsRequestStarted() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                val requestCheckpoint = assertNotNull(repository.readSyncCheckpoint(BUDGET))
                val incrementalRecord =
                    transaction(
                        revision = "revision-2",
                        bodyJson = "{\"id\":\"txn-1\",\"amount\":1100}",
                    )
                assertEquals(
                    ChangePageResult.APPLIED,
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = listOf(BudgetChange.Upsert(incrementalRecord)),
                        ),
                    ),
                )

                val staleResult =
                    repository.applyFullSnapshot(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        cursor = "c1",
                        expectedCheckpoint = requestCheckpoint,
                        records = listOf(transaction()),
                    )

                assertEquals(FullSnapshotResult.STALE_CHECKPOINT, staleResult)
                assertEquals(incrementalRecord.bodyJson, repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteJson)
                assertEquals("c2", repository.readSyncState(BUDGET)?.cursor)
            } finally {
                database.close()
            }
        }

    @Test
    fun fullSnapshotTombstonesMissingRowsAndPreservesPendingCreation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest())
                repository.applySnapshot(BUDGET, "restored-generation", "c2", emptyList())

                val deletedRemote = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-1"))
                assertTrue(deletedRemote.remoteDeleted)
                assertNull(deletedRemote.remoteJson)
                assertEquals("conflict", repository.readPendingWrites(BUDGET).single().status)
                assertEquals("{\"id\":\"txn-1\",\"amount\":1200}", deletedRemote.localJson)

                val create =
                    updateRequest(
                        operationId = "create-1",
                        idempotencyKey = "create-key",
                        recordId = "txn-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch = "{\"amount\":2500}",
                        optimistic = "{\"id\":\"txn-local\",\"amount\":2500}",
                    )
                repository.enqueueWrite(create)
                repository.applySnapshot(BUDGET, "restored-generation", "c3", emptyList())

                val pendingCreate = repository.readPendingWrites(BUDGET).single { it.operationId == "create-1" }
                val localCreate = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-local"))
                assertEquals(
                    listOf("txn-1", "txn-local"),
                    repository.findRecords(BUDGET, "transaction").map { it.recordId },
                )
                assertEquals("queued", pendingCreate.status)
                assertFalse(localCreate.remoteDeleted)
            } finally {
                database.close()
            }
        }

    @Test
    fun fullSnapshotTombstonesMissingRowsWithinTheSameGeneration() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val staleTransactions = (0..500).map { index -> transaction(recordId = "txn-stale-$index") }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "txn-kept"), transaction(recordId = "txn-removed")) + staleTransactions,
                )
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "edit-removed",
                        idempotencyKey = "edit-removed-key",
                        recordId = "txn-removed",
                    ),
                )

                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c2",
                    listOf(transaction(recordId = "txn-kept", revision = "revision-2")),
                )

                val removed = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-removed"))
                assertTrue(removed.remoteDeleted)
                assertNull(removed.remoteJson)
                assertNotNull(removed.localJson)
                assertEquals("conflict", repository.readPendingWrites(BUDGET).single().status)
                assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", "txn-kept")?.remoteRevision)
                assertTrue(assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-stale-0")).remoteDeleted)
                assertTrue(assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-stale-500")).remoteDeleted)
                assertEquals(listOf("txn-kept", "txn-removed"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun syncIndicatorsPreserveTheLastSuccessfulCursorAndRecordErrors() =
        runBlocking {
            val database = newDatabase()
            try {
                var now = 10L
                val repository = LocalBudgetRepository(database) { now }
                repository.markSyncStarted(BUDGET)
                assertEquals(BudgetSyncStatus.SYNCING.name, repository.readSyncState(BUDGET)?.status)
                assertNull(repository.readSyncState(BUDGET)?.lastSyncedAtEpochMs)

                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                now = 30L
                repository.markSyncStarted(BUDGET)
                repository.markSyncFailed(BUDGET, "network-unavailable")

                val state = assertNotNull(repository.readSyncState(BUDGET))
                assertEquals(BudgetSyncStatus.FAILED.name, state.status)
                assertEquals("network-unavailable", state.lastErrorCode)
                assertEquals("c1", state.cursor)
                assertEquals(10L, state.lastSyncedAtEpochMs)
                assertEquals(30L, state.lastAttemptAtEpochMs)
            } finally {
                database.close()
            }
        }

    @Test
    fun transactionPagesContinueAfterTheDateAndIdCursor() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-a", date = "2026-10-03"),
                        transaction(recordId = "txn-b", date = "2026-10-03"),
                        transaction(recordId = "txn-c", date = "2026-10-02"),
                        transaction(recordId = "txn-d", date = "2026-10-02"),
                        transaction(recordId = "txn-e", date = "2026-10-01"),
                        transaction(recordId = "txn-f", date = null),
                        transaction(recordId = "txn-g", date = null),
                    ),
                )

                assertEquals(7, repository.findTransactionPage(BUDGET).size)
                val first = repository.findTransactionPage(BUDGET, limit = 2)
                val second =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = first.last().recordDate,
                        cursorId = first.last().recordId,
                        limit = 2,
                    )
                val third =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = second.last().recordDate,
                        cursorId = second.last().recordId,
                        limit = 2,
                    )
                val fourth =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = third.last().recordDate,
                        cursorId = third.last().recordId,
                        limit = 2,
                    )

                assertEquals(listOf("txn-a", "txn-b"), first.map { it.recordId })
                assertEquals(listOf("txn-c", "txn-d"), second.map { it.recordId })
                assertEquals(listOf("txn-e", "txn-f"), third.map { it.recordId })
                assertEquals(listOf("txn-g"), fourth.map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun uncategorizedObservationCoversEveryTransactionButTransfersAndSplitParents() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val waiting = (1..60).map { transaction(recordId = "txn-$it", categoryId = null, date = "2026-0${1 + it % 9}-01") }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    waiting +
                        listOf(
                            transaction(recordId = "categorized"),
                            transaction(
                                recordId = "transfer",
                                categoryId = null,
                                bodyJson = "{\"id\":\"transfer\",\"transfer_id\":\"other\"}",
                            ),
                            transaction(recordId = "parent", categoryId = null, bodyJson = "{\"id\":\"parent\",\"is_parent\":true}"),
                        ),
                )

                val observed = repository.observeUncategorizedTransactions(BUDGET).first()
                assertEquals(observed, repository.findUncategorizedTransactions(BUDGET))

                assertEquals(waiting.map { it.recordId }.toSet(), observed.map { it.recordId }.toSet())
                assertEquals(observed.sortedByDescending { it.recordDate }.map { it.recordDate }, observed.map { it.recordDate })
            } finally {
                database.close()
            }
        }

    @Test
    fun localRecordsSupportLiveObservationAndIndexedFilters() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(
                            recordId = "txn-a",
                            accountId = "checking",
                            categoryId = "food",
                            payeeId = "market",
                            date = "2026-10-02",
                        ),
                        transaction(
                            recordId = "txn-b",
                            accountId = "checking",
                            categoryId = "rent",
                            payeeId = "landlord",
                            date = "2026-10-01",
                        ),
                    ),
                )

                val filtered =
                    repository.findRecords(
                        BUDGET,
                        "transaction",
                        accountId = "checking",
                        categoryId = "food",
                        payeeId = "market",
                        fromDate = "2026-10-01",
                        throughDate = "2026-10-31",
                    )
                val observed = repository.observeRecords(BUDGET, "transaction").first()
                val observedRecent = repository.observeRecentRecords(BUDGET, "transaction", limit = 1).first()
                val observedAccountRecent = repository.observeRecentTransactionsForAccount(BUDGET, "checking", limit = 1).first()
                val observedAccountOlder =
                    repository.observeRecentTransactionsForAccount(BUDGET, "checking", limit = 1, offset = 1).first()
                val observedCount = repository.observeVisibleRecordCount(BUDGET, "transaction").first()
                val recent = repository.findRecentRecords(BUDGET, "transaction", limit = 1)
                assertEquals(listOf("txn-a"), filtered.map { it.recordId })
                assertEquals(listOf("txn-a", "txn-b"), observed.map { it.recordId })
                assertEquals(listOf("txn-a"), observedRecent.map { it.recordId })
                assertEquals(listOf("txn-a"), observedAccountRecent.map { it.recordId })
                assertEquals(listOf("txn-b"), observedAccountOlder.map { it.recordId })
                assertEquals(2L, observedCount)
                assertEquals(listOf("txn-a"), recent.map { it.recordId })
                assertFails<IllegalArgumentException> { repository.findRecentRecords(BUDGET, "transaction", limit = 0) }
                assertEquals("food", repository.latestCategoryForPayee(BUDGET, "market"))
                assertEquals("rent", repository.latestCategoryForPayee(BUDGET, "landlord"))
                assertEquals(null, repository.latestCategoryForPayee(BUDGET, "stranger"))
                assertFails<IllegalArgumentException> { repository.latestCategoryForPayee(BUDGET, " ") }
                assertEquals(listOf("market", "landlord"), repository.recentPayeeIds(BUDGET, 5))
                assertEquals(listOf("market"), repository.recentPayeeIds(BUDGET, 1))
                assertFails<IllegalArgumentException> { repository.recentPayeeIds(BUDGET, 0) }
                assertFails<IllegalArgumentException> { repository.recentPayeeIds(" ", 5) }

                repository.enqueueWrite(updateRequest(recordId = "txn-a"))
                assertEquals(1, repository.observePendingWrites(BUDGET).first().size)
                repository.markSyncStarted(BUDGET)
                assertEquals(BudgetSyncStatus.SYNCING.name, repository.observeSyncState(BUDGET).first()?.status)
            } finally {
                database.close()
            }
        }

    private fun newDatabase(): TandemDatabase =
        openTandemDatabase(
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setQueryCoroutineContext(Dispatchers.IO),
        )

    private suspend fun LocalBudgetRepository.applySnapshot(
        budgetId: String,
        generation: String,
        cursor: String,
        records: List<RemoteBudgetRecord>,
    ): FullSnapshotResult =
        applyFullSnapshot(
            budgetId = budgetId,
            generation = generation,
            cursor = cursor,
            expectedCheckpoint = readSyncCheckpoint(budgetId),
            records = records,
        )

    private fun persistentDatabase(path: String): TandemDatabase =
        openTandemDatabase(
            Room
                .databaseBuilder<TandemDatabase>(name = path)
                .setQueryCoroutineContext(Dispatchers.IO),
        )

    private fun createLegacyDatabaseWithBudgetMutation(
        schemaVersion: Int,
        path: String,
    ) {
        val schemaFile =
            listOf(
                File("schemas/app.tandemforactual.data.database.TandemDatabase/$schemaVersion.json"),
                File("data/schemas/app.tandemforactual.data.database.TandemDatabase/$schemaVersion.json"),
                File("mobile/data/schemas/app.tandemforactual.data.database.TandemDatabase/$schemaVersion.json"),
            ).firstOrNull(File::isFile) ?: error("Room schema $schemaVersion.json was not found")
        val schema =
            Json
                .parseToJsonElement(schemaFile.readText())
                .jsonObject
                .getValue("database")
                .jsonObject
        val connection = BundledSQLiteDriver().open(path)
        try {
            val entities = schema.getValue("entities").jsonArray
            entities.forEach { entityValue ->
                val entity = entityValue.jsonObject
                val tableName = entity.getValue("tableName").jsonPrimitive.content
                val createTable =
                    entity
                        .getValue("createSql")
                        .jsonPrimitive
                        .content
                        .replace("\${TABLE_NAME}", tableName)
                connection.prepare(createTable).use { it.step() }
                entity["indices"]?.jsonArray?.forEach { indexValue ->
                    val createIndex =
                        indexValue
                            .jsonObject
                            .getValue("createSql")
                            .jsonPrimitive
                            .content
                            .replace("\${TABLE_NAME}", tableName)
                    connection.prepare(createIndex).use { it.step() }
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { query ->
                connection.prepare(query.jsonPrimitive.content).use { it.step() }
            }
            connection
                .prepare(
                    """
                    INSERT INTO sync_outbox (
                        operationId, idempotencyKey, budgetId, recordType, recordId, action,
                        baseRevision, baseSnapshotJson, patchJson, optimisticJson,
                        optimisticRecordDate, optimisticAccountId, optimisticCategoryId, optimisticPayeeId,
                        optimisticAmountMinor, optimisticBudgetMonth, status, attemptCount,
                        serverOperationId, lastErrorCode, createdAtEpochMs, updatedAtEpochMs
                    ) VALUES (
                        'migration-budget-write', 'budget-mutation:migration-budget-write', '$BUDGET',
                        'budget-mutation', 'category-migration', 'RENAME_CATEGORY', NULL, NULL,
                        '{"name":"Needs review"}', NULL, NULL, NULL, NULL, NULL, NULL, NULL,
                        'uncertain', 2, NULL, 'network-timeout', 100, 150
                    )
                    """.trimIndent(),
                ).use { it.step() }
            connection
                .prepare(
                    """
                    INSERT INTO sync_outbox (
                        operationId, idempotencyKey, budgetId, recordType, recordId, action,
                        baseRevision, baseSnapshotJson, patchJson, optimisticJson,
                        optimisticRecordDate, optimisticAccountId, optimisticCategoryId, optimisticPayeeId,
                        optimisticAmountMinor, optimisticBudgetMonth, status, attemptCount,
                        serverOperationId, lastErrorCode, createdAtEpochMs, updatedAtEpochMs
                    ) VALUES (
                        'tandem-budget-mutation-metadata', 'tandem-budget-mutation-metadata-v1',
                        '__tandem_budget_mutation_metadata__', 'budget-mutation-metadata',
                        '__queue__', 'METADATA', NULL, NULL,
                        '{"operationOrder":["migration-budget-write"]}', NULL, NULL, NULL, NULL, NULL, NULL, NULL,
                        'committed', 0, NULL, NULL, 100, 100
                    )
                    """.trimIndent(),
                ).use { it.step() }
            connection.prepare("PRAGMA user_version = $schemaVersion").use { it.step() }
        } finally {
            connection.close()
        }
    }

    private fun outboxOperation(
        operationId: String,
        idempotencyKey: String,
        recordId: String,
        status: String,
        attemptCount: Int,
    ): OutboxOperationEntity =
        OutboxOperationEntity(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            action = LocalWriteAction.UPDATE.name,
            baseRevision = "revision-1",
            baseSnapshotJson = "{}",
            patchJson = "{}",
            optimisticJson = "{}",
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = status,
            attemptCount = attemptCount,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
        )

    private fun transaction(
        recordId: String = "txn-1",
        revision: String = "revision-1",
        bodyJson: String = "{\"id\":\"$recordId\",\"amount\":1000}",
        generation: String = GENERATION,
        date: String? = "2026-10-01",
        accountId: String? = "checking",
        categoryId: String? = "food",
        payeeId: String? = "market",
        amountMinor: Long = 1000L,
        budgetMonth: String? = null,
    ): RemoteBudgetRecord =
        RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            revision = revision,
            bodyJson = bodyJson,
            generation = generation,
            recordDate = date,
            accountId = accountId,
            categoryId = categoryId,
            payeeId = payeeId,
            amountMinor = amountMinor,
            budgetMonth = budgetMonth,
        )

    private fun transactionChange(
        recordId: String = "txn-1",
        generation: String = GENERATION,
    ): BudgetChange.Upsert = BudgetChange.Upsert(transaction(recordId = recordId, generation = generation))

    private fun updateRequest(
        operationId: String = "op-1",
        idempotencyKey: String = "key-1",
        recordId: String = "txn-1",
        action: LocalWriteAction = LocalWriteAction.UPDATE,
        baseRevision: String? = "revision-1",
        baseSnapshot: String? = "{\"id\":\"$recordId\",\"amount\":1000}",
        patch: String = "{\"amount\":1200}",
        optimistic: String? = "{\"id\":\"$recordId\",\"amount\":1200}",
        projection: LocalRecordProjection? =
            LocalRecordProjection(
                recordDate = "2026-10-01",
                accountId = "checking",
                categoryId = "food",
                payeeId = "market",
                amountMinor = 1200L,
                budgetMonth = null,
            ),
        supersedesConflictOperationId: String? = null,
    ): LocalWriteRequest =
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            action = action,
            baseRevision = baseRevision,
            baseSnapshotJson = baseSnapshot,
            patchJson = patch,
            optimisticJson = optimistic,
            optimisticProjection = projection,
            createdAtEpochMs = 100L,
            supersedesConflictOperationId = supersedesConflictOperationId,
        )

    private fun createRequest(
        operationId: String = "create-op-1",
        idempotencyKey: String = "create-key-1",
        recordId: String = "txn-local",
        optimistic: String = """{"id":"$recordId","amount":1200}""",
        amountMinor: Long = 1200L,
    ): LocalWriteRequest =
        updateRequest(
            operationId = operationId,
            idempotencyKey = idempotencyKey,
            recordId = recordId,
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshot = null,
            patch = optimistic,
            optimistic = optimistic,
            projection =
                LocalRecordProjection(
                    recordDate = "2026-10-01",
                    accountId = "checking",
                    categoryId = "food",
                    payeeId = "market",
                    amountMinor = amountMinor,
                    budgetMonth = null,
                ),
        )

    private suspend inline fun <reified T : Throwable> assertFails(noinline block: suspend () -> Any?) {
        try {
            block()
            fail("Expected ${T::class.simpleName}")
        } catch (error: Throwable) {
            if (error !is T) throw error
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val GENERATION = "generation-1"
    }
}
