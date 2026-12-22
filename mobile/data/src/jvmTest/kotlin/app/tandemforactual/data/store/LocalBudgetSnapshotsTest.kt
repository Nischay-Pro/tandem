package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalBudgetSnapshotsTest : LocalBudgetRepositoryFixtures() {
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
                        firstDayOfWeekIdx = 1,
                        upcomingLength = "2-week",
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
                        optimistic = """{"id":"txn-1","amount":1200}""",
                        projection = localProjection,
                    )
                repository.enqueueWrite(localWrite)

                val updatedRemote =
                    transaction(
                        revision = "revision-2",
                        bodyJson = """{"id":"txn-1","amount":1500}""",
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
                        bodyJson = """{"id":"txn-1","amount":1100}""",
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
                assertEquals("""{"id":"txn-1","amount":1200}""", deletedRemote.localJson)

                val create =
                    updateRequest(
                        operationId = "create-1",
                        idempotencyKey = "create-key",
                        recordId = "txn-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshot = null,
                        patch = "{\"amount\":2500}",
                        optimistic = """{"id":"txn-local","amount":2500}""",
                    )
                repository.enqueueWrite(create)
                repository.applySnapshot(BUDGET, "restored-generation", "c3", emptyList())

                val pendingCreate = repository.readPendingWrites(BUDGET).single { it.operationId == "create-1" }
                val localCreate = assertNotNull(repository.findRecord(BUDGET, "transaction", "txn-local"))
                assertEquals(
                    listOf("txn-local", "txn-1"),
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
}
