package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class WriteOrderTest : LocalBudgetRepositoryFixtures() {
    private fun orders() = listOf(listOf("z-op", "a-op"), listOf("a-op", "z-op"))

    @Test
    fun writesQueuedInTheSameMillisecondSendInTheOrderTheyWereQueued() =
        runBlocking {
            for (ids in orders()) {
                val database = newDatabase()
                try {
                    ids.forEachIndexed { index, id ->
                        database.outboxDao().insert(outboxOperation(id, "key-$id", "txn-$index", "queued", 0))
                    }
                    val repository = LocalBudgetRepository(database) { 100L }

                    assertEquals(ids.first(), repository.claimNextWrite(BUDGET)?.operationId)
                } finally {
                    database.close()
                }
            }
        }

    @Test
    fun theWritesOfOneRecordKeepTheirQueueOrderWhateverTheirIdsAre() =
        runBlocking {
            for (ids in orders()) {
                val database = newDatabase()
                try {
                    ids.forEach { id ->
                        database.outboxDao().insert(outboxOperation(id, "key-$id", "txn-1", "superseded", 0))
                    }
                    val repository = LocalBudgetRepository(database) { 100L }

                    assertEquals(ids, repository.readPendingWritesFor(BUDGET, "transaction", listOf("txn-1")).map { it.operationId })
                    assertEquals(ids, database.outboxDao().findPending(BUDGET).map { it.operationId })
                } finally {
                    database.close()
                }
            }
        }

    @Test
    fun theNewestWaitingWriteOfARecordIsTheLastOneQueued() =
        runBlocking {
            for (ids in orders()) {
                val database = newDatabase()
                try {
                    val outbox = database.outboxDao()
                    outbox.insert(outboxOperation(ids[0], "key-${ids[0]}", "txn-1", "uncertain", 1))
                    outbox.insert(outboxOperation(ids[1], "key-${ids[1]}", "txn-1", "conflict", 1))

                    assertEquals(ids[1], outbox.findNewestUnresolvedForRecord(BUDGET, "transaction", "txn-1")?.operationId)
                    assertEquals(ids[0], outbox.findBlockingForRecord(BUDGET, "transaction", "txn-1")?.operationId)
                } finally {
                    database.close()
                }
            }
        }
}
