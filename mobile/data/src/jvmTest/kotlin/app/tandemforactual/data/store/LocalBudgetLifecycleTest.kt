package app.tandemforactual.data.store

import app.tandemforactual.data.database.AppPreferenceEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.data.database.closeDatabase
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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.rules.Timeout

private const val SECRET_PAYEE = "Quietly Erased Bakery"

class LocalBudgetLifecycleTest : LocalBudgetRepositoryFixtures() {
    /** A test that hangs fails here, with where it's stuck, instead of holding up the whole run. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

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
    fun unsentWritesKeepTheirReviewStateForReplay() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 500L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(operationId = "replay-1", idempotencyKey = "replay-key-1"))
                val queued = repository.budgetWrites(BUDGET).single()
                val outbox = database.outboxDao()
                val waiting = queued.copy(attemptCount = 2, lastErrorCode = "retry-later")
                val uncertain = queued.copy(operationId = "u", idempotencyKey = "u-key", status = "uncertain", lastErrorCode = "e")
                val sending = queued.copy(operationId = "s", idempotencyKey = "s-key", status = "sending")
                val conflict = queued.copy(operationId = "c", idempotencyKey = "c-key", status = "conflict", lastErrorCode = "e")
                val rejected = queued.copy(operationId = "r", idempotencyKey = "r-key", status = "rejected", lastErrorCode = "e")
                val edit = queued.copy(operationId = "b", idempotencyKey = "b-key", recordType = BUDGET_MUTATION_RECORD_TYPE)
                val applied = edit.copy(operationId = "a", idempotencyKey = "a-key", attemptCount = 1, lastErrorCode = "file_has_reset")
                val notApplied = applied.copy(operationId = "n", idempotencyKey = "n-key")
                val untried = edit.copy(operationId = "q", idempotencyKey = "q-key")
                val edits = listOf(edit.copy(status = "uncertain"), applied, notApplied, untried)
                val cutOff = notApplied.copy(operationId = "k", idempotencyKey = "k-key", lastErrorCode = "process-restarted-during-send")
                val stored = listOf(waiting, uncertain, sending, conflict, rejected, cutOff) + edits
                stored.forEach { outbox.put(it) }
                outbox.put(queued.copy(operationId = "sent", idempotencyKey = "sent-key", status = "committed"))

                val asked = mutableListOf<String>()
                val replay =
                    repository
                        .unsentWrites(BUDGET) {
                            asked += it.operationId
                            it.operationId == "a"
                        }.associateBy { it.operationId }
                assertEquals(setOf("replay-1", "u", "s", "c", "r", "b", "a", "n", "q", "k"), replay.keys)
                assertEquals(setOf("replay-1", "a", "n", "k"), asked.toSet(), "only a tried change can have been applied")
                assertEquals(waiting.copy(updatedAtEpochMs = 500L), replay["replay-1"])
                assertEquals(uncertain.copy(updatedAtEpochMs = 500L), replay["u"])
                assertEquals(
                    sending.copy(status = "uncertain", lastErrorCode = "process-restarted-during-send", updatedAtEpochMs = 500L),
                    replay["s"],
                )
                assertEquals(conflict.copy(updatedAtEpochMs = 500L), replay["c"])
                assertEquals(rejected.copy(updatedAtEpochMs = 500L), replay["r"])
                assertEquals(edit.copy(status = "uncertain", lastErrorCode = "operation_uncertain", updatedAtEpochMs = 500L), replay["b"])
                assertEquals(
                    applied.copy(status = "uncertain", lastErrorCode = "operation_uncertain", updatedAtEpochMs = 500L),
                    replay["a"],
                )
                assertEquals(notApplied.copy(updatedAtEpochMs = 500L), replay["n"])
                assertEquals(untried.copy(updatedAtEpochMs = 500L), replay["q"])
                assertEquals(cutOff.copy(lastErrorCode = null, updatedAtEpochMs = 500L), replay["k"])
                assertEquals("queued", repository.unsentWrites(BUDGET).single { it.operationId == "a" }.status)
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
    fun aDoneChangeOnlyTheOldCopyHoldsIsHeldForReviewAndItsRefreshDropped() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 5_000L }
                repository.enqueueWrite(createRequest(operationId = "done", idempotencyKey = "key-done", recordId = "txn-done"))
                val queued = assertNotNull(database.outboxDao().find("done"))
                database.outboxDao().put(queued.copy(status = "committed", updatedAtEpochMs = 2_000L))
                val budgetId = queued.budgetId

                assertEquals(emptyList(), repository.unsentWrites(budgetId))
                assertEquals(listOf("uncertain"), repository.unsentWrites(budgetId, { true }).map { it.status })
                assertEquals(0, repository.holdDoneWrites(budgetId, 2_000L) { true })
                assertEquals(1, repository.holdDoneWrites(budgetId, 1_000L) { true })
                repository.dropHeldRefresh("done")
                assertEquals("uncertain", database.outboxDao().find("done")?.status)

                database.outboxDao().put(queued.copy(attemptCount = 2))
                repository.dropHeldRefresh("done")
                assertNull(database.outboxDao().find("done"))
            } finally {
                database.closeDatabase()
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
                // A finished change is only history once a sync after it went through.
                val budgetId = assertNotNull(database.outboxDao().find("queued")).budgetId
                assertEquals(2, repository.pruneTerminalWrites(nowEpochMs))
                assertNotNull(database.outboxDao().find("expired-committed"))
                database.budgetSyncStateDao().put(BudgetSyncStateEntity(budgetId, "generation-1", null, "idle", null, cutoff, null))
                val metadata = database.outboxDao().findByRecordType("budget-mutation-metadata").single()
                database.outboxDao().put(metadata.copy(updatedAtEpochMs = cutoff - 1L))

                assertEquals(1, repository.pruneTerminalWrites(nowEpochMs))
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
                        """{"id":"txn-1","amount":1200}""",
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
    fun erasingEverythingLeavesOnlySettingsEvenInTheFile() =
        runBlocking {
            val databaseFile = File.createTempFile("tandem-erase-", ".db")
            val files = listOf("", "-wal", "-shm").map { File(databaseFile.absolutePath + it) }

            fun traces() = files.filter { it.isFile && SECRET_PAYEE in it.readBytes().decodeToString() }
            try {
                databaseFile.delete()
                val database = persistentDatabase(databaseFile.absolutePath)
                val body = """{"id":"txn-1","payee":"$SECRET_PAYEE"}"""
                LocalBudgetRepository(database) { 1L }.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction().copy(bodyJson = body)))
                val preferences = AppPreferencesStore(database)
                preferences.putValue("internal:seen", SECRET_PAYEE)
                database.draftPhotoDao().put(DraftPhotoEntity(BUDGET, "draft-1", 1L, byteArrayOf(1)))
                assertTrue(traces().isNotEmpty())

                database.eraseEverything(mapOf("theme" to "dark"))

                assertNull(database.draftPhotoDao().find(BUDGET, "draft-1"))
                assertEquals(mapOf("theme" to "dark"), preferences.read())
                assertFalse(LocalBudgetRepository(database) { 1L }.hasAnyLocalBudgetData())
                assertEquals(emptyList(), traces())
                database.closeDatabase()
                assertEquals(emptyList(), traces())
            } finally {
                files.forEach { it.delete() }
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
}
