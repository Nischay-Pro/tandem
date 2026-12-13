package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BudgetSyncReadTest : BudgetSyncCoordinatorFixtures() {
    @Test
    fun initialSnapshotThenPagedFeedAppliesUpsertsAndDeletions() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction(), transaction("txn-2"))))
                val coordinator = BudgetSyncCoordinator(repository, remote)

                val first = coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                assertTrue(first.fullSnapshotApplied)
                assertEquals("1", repository.readSyncState(BUDGET)?.cursor)

                remote.changeHandler = { _, generation, cursor, through, _ ->
                    when {
                        cursor == "1" && through == null -> {
                            changePage(
                                generation = generation,
                                current = "3",
                                through = "3",
                                next = "2",
                                hasMore = true,
                                changes = listOf(BudgetChange.Upsert(transaction(revision = "revision-2", amount = 1200L))),
                            )
                        }

                        cursor == "2" && through == "3" -> {
                            changePage(
                                generation = generation,
                                current = "3",
                                through = "3",
                                next = "3",
                                hasMore = false,
                                changes = listOf(BudgetChange.Delete(BUDGET, "transaction", "txn-2", "revision-2")),
                            )
                        }

                        else -> {
                            error("Unexpected feed cursor $cursor/$through")
                        }
                    }
                }

                val result = coordinator.synchronize(BUDGET, encryptionPassword = "budget-secret", sendQueuedWrites = false)

                assertFalse(result.fullSnapshotApplied)
                assertEquals(2, result.changePagesApplied)
                assertEquals(2, result.changesApplied)
                assertEquals("3", repository.readSyncState(BUDGET)?.cursor)
                assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", "txn-1")?.remoteRevision)
                assertTrue(repository.findRecord(BUDGET, "transaction", "txn-2")?.remoteDeleted == true)
                assertEquals(listOf("1", "2"), remote.changeRequests.map { it.cursor })
                assertEquals(listOf(null, "3"), remote.changeRequests.map { it.throughCursor })
                assertEquals(listOf("budget-secret", "budget-secret"), remote.changeRequests.map { it.encryptionPassword })
            } finally {
                database.close()
            }
        }

    @Test
    fun aReadOnlySyncDownloadsButSendsNothingUntilUnlocked(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                var reason: ReadOnlyReason? = null
                val repository = LocalBudgetRepository(database, writeLock = WriteLock { reason }) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                repository.enqueueWrite(updateRequest())
                reason = ReadOnlyReason.LOCKED

                val locked = coordinator.synchronize(BUDGET)

                assertEquals(0, locked.writesCommitted)
                assertTrue(remote.submittedOperations.isEmpty())
                assertEquals("queued", repository.readPendingWrites(BUDGET).single().status)
                reason = null
                coordinator.synchronize(BUDGET)
                assertEquals(1, remote.submittedOperations.size)
            } finally {
                database.close()
            }
        }

    @Test
    fun synchronizePrunesExpiredTerminalHistoryAndPreservesUncertainWrites() =
        runBlocking {
            val database = newDatabase()
            try {
                val nowEpochMs = 20_000_000_000L
                val repository = LocalBudgetRepository(database) { nowEpochMs }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction(), transaction("txn-2"))))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)

                val committed = repository.enqueueWrite(updateRequest(operationId = "old-committed", idempotencyKey = "old-key"))
                val uncertain =
                    repository.enqueueWrite(
                        updateRequest(
                            operationId = "uncertain-write",
                            idempotencyKey = "uncertain-key",
                            recordId = "txn-2",
                        ),
                    )
                val oldTimestamp = nowEpochMs - TERMINAL_OUTBOX_RETENTION_MILLIS - 1L
                database.outboxDao().put(committed.operation.copy(status = "committed", updatedAtEpochMs = oldTimestamp))
                database.outboxDao().put(uncertain.operation.copy(status = "uncertain", updatedAtEpochMs = oldTimestamp))

                coordinator.synchronize(BUDGET, sendQueuedWrites = false)

                assertNull(database.outboxDao().find(committed.operation.operationId))
                assertEquals("uncertain", database.outboxDao().find(uncertain.operation.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun snapshotPagesAreStagedIndividuallyAndAppliedTogether() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val records = listOf(transaction("txn-1"), transaction("txn-2"))
                val remote = FakeBudgetSyncRemote(snapshot(records = records))
                val requests = mutableListOf<String?>()
                remote.snapshotPageHandler = { budgetId, generation, cursor, afterType, afterId, _, _ ->
                    requests += afterId
                    val current = if (afterId == null) records.first() else records.last()
                    RemoteBudgetSnapshotPage(
                        budgetId = budgetId,
                        generation = generation ?: GENERATION,
                        cursor = cursor ?: "2",
                        records = listOf(current),
                        hasMore = afterId == null,
                        resetRequired = false,
                        nextAfterType = if (afterId == null) current.recordType else null,
                        nextAfterId = if (afterId == null) current.recordId else null,
                        displaySettings = null,
                    )
                }

                val result = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)

                assertTrue(result.fullSnapshotApplied)
                assertEquals(listOf(null, "txn-1"), requests)
                assertEquals(listOf("txn-1", "txn-2"), repository.findRecords(BUDGET, "transaction").map { it.recordId })
                assertEquals(BudgetSyncStatus.READY.name, repository.readSyncState(BUDGET)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun snapshotPageValidationMatchesPostgresUtf8OrderingForUnicodeIds() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val ids = listOf("B", "a", "a-b", "ab", "\uE000", "😄")
                val records = ids.map(::transaction)
                val remote = FakeBudgetSyncRemote(snapshot(records = records))
                remote.snapshotPageHandler = { budgetId, generation, cursor, _, _, _, _ ->
                    RemoteBudgetSnapshotPage(
                        budgetId = budgetId,
                        generation = generation ?: GENERATION,
                        cursor = cursor ?: ids.size.toString(),
                        records = records,
                        hasMore = false,
                        resetRequired = false,
                        nextAfterType = null,
                        nextAfterId = null,
                    )
                }

                val result = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)

                assertTrue(result.fullSnapshotApplied)
                assertEquals(ids.size, repository.findRecords(BUDGET, "transaction").size)
            } finally {
                database.close()
            }
        }

    @Test
    fun twoLocalDevicesApplyTheSameSharedChangeFeed() =
        runBlocking {
            val firstDatabase = newDatabase()
            val secondDatabase = newDatabase()
            try {
                val firstRepository = LocalBudgetRepository(firstDatabase) { 100L }
                val secondRepository = LocalBudgetRepository(secondDatabase) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val firstDevice = BudgetSyncCoordinator(firstRepository, remote)
                val secondDevice = BudgetSyncCoordinator(secondRepository, remote)
                firstDevice.synchronize(BUDGET, sendQueuedWrites = false)
                secondDevice.synchronize(BUDGET, sendQueuedWrites = false)
                remote.changeHandler = { _, generation, cursor, _, _ ->
                    if (cursor == "1") {
                        changePage(
                            generation = generation,
                            current = "2",
                            through = "2",
                            next = "2",
                            changes = listOf(BudgetChange.Upsert(transaction(revision = "revision-2", amount = 1300L))),
                        )
                    } else {
                        changePage(generation, cursor, cursor, cursor)
                    }
                }

                firstDevice.synchronize(BUDGET, sendQueuedWrites = false)
                secondDevice.synchronize(BUDGET, sendQueuedWrites = false)

                assertEquals("revision-2", firstRepository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
                assertEquals("revision-2", secondRepository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
                assertEquals("2", firstRepository.readSyncState(BUDGET)?.cursor)
                assertEquals("2", secondRepository.readSyncState(BUDGET)?.cursor)
            } finally {
                firstDatabase.close()
                secondDatabase.close()
            }
        }

    @Test
    fun generationResetReplacesRemoteBaselineAndKeepsQueuedDraft() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize(BUDGET, sendQueuedWrites = false)
                val request = updateRequest()
                repository.enqueueWrite(request)
                remote.changeHandler = { _, _, _, _, _ ->
                    changePage(
                        generation = GENERATION_2,
                        current = "5",
                        through = "5",
                        next = "5",
                        resetRequired = true,
                    )
                }
                remote.snapshotResponse =
                    snapshot(GENERATION_2, "5", listOf(transaction(generation = GENERATION_2, revision = "revision-2")))

                val result = coordinator.synchronize(BUDGET, sendQueuedWrites = false)

                assertTrue(result.fullSnapshotApplied)
                assertEquals(GENERATION_2, repository.readSyncState(BUDGET)?.generation)
                assertEquals("revision-2", repository.findRecord(BUDGET, "transaction", TXN)?.remoteRevision)
                assertEquals(request.optimisticJson, repository.findRecord(BUDGET, "transaction", TXN)?.localJson)
                assertEquals(request.operationId, repository.readPendingWrites(BUDGET).single().operationId)
            } finally {
                database.close()
            }
        }

    @Test
    fun malformedSnapshotAndRemoteFailureMarkSyncFailedWithSafeCodes() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                val coordinator = BudgetSyncCoordinator(repository, remote)
                remote.snapshotResponse = remote.snapshotResponse.copy(budgetId = "other-budget")

                val malformed = runCatching { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }.exceptionOrNull()

                assertTrue(malformed is BudgetSyncProtocolException)
                assertEquals("invalid-sync-response", repository.readSyncState(BUDGET)?.lastErrorCode)

                remote.snapshotHandler = { _, _ -> throw IllegalStateException("private service details") }
                val unavailable = runCatching { coordinator.synchronize(BUDGET, sendQueuedWrites = false) }.exceptionOrNull()

                assertTrue(unavailable is IllegalStateException)
                assertEquals("sync-request-failed", repository.readSyncState(BUDGET)?.lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun snapshotRejectsMalformedPageBoundariesAndCheckpoints() =
        runBlocking {
            fun page(
                budgetId: String = BUDGET,
                generation: String = GENERATION,
                cursor: String = "1",
                records: List<RemoteBudgetRecord> = emptyList(),
                hasMore: Boolean = false,
                resetRequired: Boolean = false,
                nextAfterType: String? = null,
                nextAfterId: String? = null,
            ) = RemoteBudgetSnapshotPage(
                budgetId = budgetId,
                generation = generation,
                cursor = cursor,
                records = records,
                hasMore = hasMore,
                resetRequired = resetRequired,
                nextAfterType = nextAfterType,
                nextAfterId = nextAfterId,
            )

            suspend fun expectProtocolFailure(
                handler: suspend (String, String?, String?, String?, String?, Int, String?) -> RemoteBudgetSnapshotPage,
            ) {
                val database = newDatabase()
                try {
                    val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                    remote.snapshotPageHandler = handler

                    val error =
                        runCatching {
                            BudgetSyncCoordinator(LocalBudgetRepository(database) { 100L }, remote)
                                .synchronize(BUDGET, sendQueuedWrites = false)
                        }.exceptionOrNull()

                    assertTrue(error is BudgetSyncProtocolException)
                } finally {
                    database.close()
                }
            }

            expectProtocolFailure { _, _, _, afterType, _, _, _ ->
                if (afterType == null) {
                    page(records = listOf(transaction()), hasMore = true, nextAfterType = "transaction", nextAfterId = TXN)
                } else {
                    page(budgetId = "other-budget")
                }
            }
            expectProtocolFailure { _, _, _, afterType, _, _, _ ->
                if (afterType == null) {
                    page(records = listOf(transaction()), hasMore = true, nextAfterType = "transaction", nextAfterId = TXN)
                } else {
                    page(resetRequired = true)
                }
            }
            expectProtocolFailure {
                _,
                _,
                _,
                _,
                _,
                _,
                _,
                ->
                page(records = listOf(transaction("z"), transaction("a")))
            }
            expectProtocolFailure { _, _, _, _, _, _, _ ->
                page(records = listOf(transaction()), nextAfterType = "transaction", nextAfterId = TXN)
            }
            expectProtocolFailure { _, _, _, afterType, _, _, _ ->
                if (afterType == null) {
                    page(records = listOf(transaction()), hasMore = true, nextAfterType = "category", nextAfterId = TXN)
                } else {
                    page()
                }
            }
            expectProtocolFailure { _, _, _, _, _, _, _ ->
                page(generation = "invalid generation", cursor = "01")
            }
        }

    @Test
    fun snapshotsRetryStaleCheckpointsAndStopAfterThreeAttempts() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = emptyList()))
                var attempts = 0
                remote.snapshotHandler = { _, _ ->
                    attempts += 1
                    val expected = repository.readSyncCheckpoint(BUDGET)
                    val localCursor = ((expected?.cursor?.toLongOrNull() ?: 0L) + 1L).toString()
                    repository.applyFullSnapshot(BUDGET, GENERATION, localCursor, expected, listOf(transaction()))
                    snapshot(GENERATION_2, (localCursor.toLong() + 1L).toString(), listOf(transaction(generation = GENERATION_2)))
                }

                val error =
                    runCatching {
                        BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)
                    }.exceptionOrNull()

                assertTrue(error is BudgetSyncProtocolException)
                assertEquals(3, attempts)
                assertEquals("invalid-sync-response", repository.readSyncState(BUDGET)?.lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun changeFeedRejectsBadPagesAndFallsBackWhenTheLocalCursorMovesDuringFetch() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val remote = FakeBudgetSyncRemote(snapshot(records = listOf(transaction())))
                BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)

                suspend fun resetCursor() {
                    repository.applyFullSnapshot(
                        BUDGET,
                        GENERATION,
                        "1",
                        repository.readSyncCheckpoint(BUDGET),
                        listOf(transaction()),
                    )
                }

                suspend fun expectRejectedPage(handler: suspend (String, String, String, String?, String?) -> RemoteBudgetChangePage) {
                    remote.changeHandler = handler
                    val error =
                        runCatching {
                            BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)
                        }.exceptionOrNull()
                    assertTrue(error is BudgetSyncProtocolException)
                    resetCursor()
                }

                expectRejectedPage { _, generation, cursor, _, _ ->
                    changePage(generation, cursor, "2", "2").copy(budgetId = "other-budget")
                }
                expectRejectedPage { _, generation, cursor, _, _ -> changePage(generation, "x", "2", "2") }
                expectRejectedPage { _, generation, _, _, _ -> changePage(generation, "2", "2", "0") }
                expectRejectedPage { _, generation, _, _, _ -> changePage(generation, "0", "2", "2") }
                expectRejectedPage { _, generation, cursor, _, _ ->
                    changePage(generation, "2", "2", cursor, hasMore = true)
                }
                expectRejectedPage { _, generation, _, _, _ -> changePage(generation, "2", "2", "1") }

                remote.changeHandler = { _, generation, cursor, through, _ ->
                    if (through == null) {
                        changePage(generation, "2", "2", "2", hasMore = true)
                    } else {
                        changePage(generation, "3", "3", "3")
                    }
                }
                val changedHighWater =
                    runCatching {
                        BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)
                    }.exceptionOrNull()
                assertTrue(changedHighWater is BudgetSyncProtocolException)
                resetCursor()

                remote.changeHandler = { _, generation, _, _, _ -> changePage(generation, "10", "10", "10") }
                val longCursor = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)
                assertEquals("10", repository.readSyncState(BUDGET)?.cursor)
                assertEquals(1, longCursor.changePagesApplied)

                remote.changeHandler = { _, generation, cursor, _, _ ->
                    repository.applyChangePage(
                        BudgetChangePage(BUDGET, generation, cursor, "11", emptyList()),
                    )
                    changePage(generation, "11", "11", "11")
                }
                remote.snapshotResponse = snapshot(GENERATION_2, "12", listOf(transaction(generation = GENERATION_2)))

                val recovered = BudgetSyncCoordinator(repository, remote).synchronize(BUDGET, sendQueuedWrites = false)

                assertTrue(recovered.fullSnapshotApplied)
                assertEquals(GENERATION_2, repository.readSyncState(BUDGET)?.generation)
            } finally {
                database.close()
            }
        }
}
