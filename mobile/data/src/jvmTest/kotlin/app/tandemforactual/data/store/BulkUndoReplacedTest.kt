package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

/** Undoing a bulk action gives back the waiting edits it replaced, and never takes away an edit made on top of it. */
class BulkUndoReplacedTest : LocalBudgetRepositoryFixtures() {
    private suspend fun LocalBudgetRepository.edit(
        name: String,
        payee: String,
        action: LocalWriteAction = LocalWriteAction.UPDATE,
        key: String = "key-$name",
    ) {
        val delete = action == LocalWriteAction.DELETE
        enqueueWrite(
            updateRequest(
                operationId = "op-$name",
                idempotencyKey = key,
                action = action,
                patch = if (delete) "{}" else """{"payee":"$payee"}""",
                optimistic = if (delete) null else """{"id":"txn-1","amount":1000,"payee":"$payee"}""",
                projection = if (delete) null else LocalRecordProjection("2026-10-01", "checking", "food", payee, 1000L, null),
            ),
        )
    }

    private suspend fun LocalBudgetRepository.waitingPayees(): List<String> =
        readPendingWrites(BUDGET).filter { it.status == "queued" }.map { it.patchJson }

    @Test
    fun anEditTheBulkActionReplacedComesBackAfterUndo() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("earlier", "own-payee")
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                assertEquals(listOf("""{"payee":"bulk-payee"}"""), repository.waitingPayees())

                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(BulkGroupUndo(undone = 1, sent = 0), result)
                assertEquals(listOf("""{"payee":"own-payee"}"""), repository.waitingPayees())
                assertEquals(BulkGroupUndo(undone = 0, sent = 0), repository.discardBulkGroup(BUDGET, "g1", pageSize = 10))
                assertEquals(listOf("""{"payee":"own-payee"}"""), repository.waitingPayees())
            } finally {
                database.close()
            }
        }

    @Test
    fun theCurrentWriteOfAReplacedEditIsItsReplacement() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("earlier", "own-payee")
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))

                assertEquals("queued", repository.findCurrentWrite("op-earlier")?.status)
                assertEquals("op-bulk", repository.findCurrentWrite("op-earlier")?.operationId)
                assertEquals("op-bulk", repository.findCurrentWrite("op-bulk")?.operationId)
                assertEquals(null, repository.findCurrentWrite("op-missing"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aBulkDeleteThatReplacedAnEditGivesTheEditBack() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("earlier", "own-payee")
                repository.edit("bulk", "", LocalWriteAction.DELETE, bulkIdempotencyKey("g1", "op-bulk"))

                repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(listOf("""{"payee":"own-payee"}"""), repository.waitingPayees())
            } finally {
                database.close()
            }
        }

    @Test
    fun anEditMadeOnTopOfABulkWriteStaysAndIsCountedAsKept() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                repository.edit("later", "later-payee")

                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(BulkGroupUndo(undone = 0, sent = 0, kept = 1), result)
                assertEquals(listOf("""{"payee":"later-payee"}"""), repository.waitingPayees())
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteMadeOnTopOfABulkWriteStaysToo() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                repository.edit("later", "", LocalWriteAction.DELETE)

                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(1, result.kept)
                assertEquals(listOf("{}"), repository.waitingPayees())
            } finally {
                database.close()
            }
        }

    @Test
    fun aWriteThatTurnedUncertainIsRefusedAndCountsAsSent() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find("op-bulk")).copy(status = "uncertain"))

                assertFailsWith<InvalidLocalWriteException> { repository.discardWrite("op-bulk", onlyUnsent = true) }
                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(BulkGroupUndo(undone = 0, sent = 1), result)
                assertEquals("uncertain", repository.findWrite("op-bulk")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun anEditBlockedByAConflictCannotComeBackAndIsCountedOnItsOwn() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("earlier", "own-payee")
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                val outbox = database.outboxDao()
                outbox.insert(
                    checkNotNull(
                        outbox.find("op-earlier"),
                    ).copy(operationId = "op-blocker", idempotencyKey = "key-blocker", status = "conflict"),
                )

                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(BulkGroupUndo(undone = 1, sent = 0, notRestored = 1), result)
                assertEquals("superseded", repository.findWrite("op-earlier")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun anEditOnARecordThatChangedInActualCannotComeBackEither() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("earlier", "own-payee")
                repository.edit("bulk", "bulk-payee", key = bulkIdempotencyKey("g1", "op-bulk"))
                val records = database.budgetRecordDao()
                records.put(checkNotNull(records.find(BUDGET, "transaction", "txn-1")).copy(remoteRevision = "revision-2"))

                val result = repository.discardBulkGroup(BUDGET, "g1", pageSize = 10)

                assertEquals(BulkGroupUndo(undone = 1, sent = 0, notRestored = 1), result)
                assertEquals("superseded", repository.findWrite("op-earlier")?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun twoEditsOfOneBulkActionOnARowAreMergedInPlaceWithNothingReplaced() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("first", "first-payee", key = bulkIdempotencyKey("g1", "op-first"))
                repository.edit("second", "second-payee", key = bulkIdempotencyKey("g1", "op-second"))

                assertEquals(listOf("""{"payee":"second-payee"}"""), repository.waitingPayees())
                assertEquals(emptyList(), repository.budgetWrites(BUDGET).filter { it.status == "superseded" })
            } finally {
                database.close()
            }
        }

    @Test
    fun aLaterBulkActionOverARowTakesItOverFromTheEarlierOne() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.edit("first", "first-payee", key = bulkIdempotencyKey("g1", "op-first"))
                repository.edit("second", "second-payee", key = bulkIdempotencyKey("g2", "op-second"))

                assertEquals(BulkGroupUndo(undone = 0, sent = 0), repository.discardBulkGroup(BUDGET, "g1", pageSize = 10))
                repository.discardBulkGroup(BUDGET, "g2", pageSize = 10)

                assertEquals(listOf("""{"payee":"first-payee"}"""), repository.waitingPayees())
            } finally {
                database.close()
            }
        }
}
