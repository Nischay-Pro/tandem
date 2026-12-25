package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.transactions.BulkRun
import app.tandemforactual.ui.core.session.transactions.BulkWrite
import app.tandemforactual.ui.core.session.transactions.queueAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BulkQueueSkipTest {
    private fun request(
        id: String,
        operation: String,
        key: String,
    ) = LocalWriteRequest(
        operationId = operation,
        idempotencyKey = key,
        budgetId = "budget-1",
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.UPDATE,
        baseRevision = "revision-1",
        baseSnapshotJson = """{"id":"$id","amount":1000}""",
        patchJson = """{"amount":1200}""",
        optimisticJson = """{"id":"$id","amount":1200}""",
        createdAtEpochMs = 1_000L,
        optimisticProjection = LocalRecordProjection("2026-10-01", "checking", null, null, 1200L, null),
    )

    @Test
    fun aRowThatChangedMeanwhileIsSkippedAndCountedWhileTheRestAreQueued() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applyFullSnapshot(
                    budgetId = "budget-1",
                    generation = "generation-1",
                    cursor = "cursor-1",
                    expectedCheckpoint = null,
                    records =
                        listOf("txn-1", "txn-2").map {
                            RemoteBudgetRecord(
                                budgetId = "budget-1",
                                recordType = "transaction",
                                recordId = it,
                                revision = "revision-1",
                                bodyJson = """{"id":"$it","amount":1000}""",
                                generation = "generation-1",
                            )
                        },
                )
                repository.enqueueWrite(request("txn-1", "earlier", "earlier-key"))
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find("earlier")).copy(status = "conflict", attemptCount = 1))
                val run = BulkRun("g1")

                queueAll(
                    repository,
                    listOf(
                        BulkWrite(request("txn-1", "bulk-1", bulkIdempotencyKey("g1", "bulk-1"))),
                        BulkWrite(request("txn-2", "bulk-2", bulkIdempotencyKey("g1", "bulk-2"))),
                    ),
                    run,
                )

                assertEquals(1, run.skipped)
                assertEquals(null, repository.findWrite("bulk-1"))
                assertEquals("queued", repository.findWrite("bulk-2")?.status)
                assertEquals(setOf("earlier", "bulk-2"), repository.readPendingWrites("budget-1").map { it.operationId }.toSet())
            } finally {
                database.close()
            }
        }
}
