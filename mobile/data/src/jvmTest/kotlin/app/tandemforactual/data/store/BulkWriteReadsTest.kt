package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The narrow reads the bulk actions use: chunked by record, and paged by group. */
class BulkWriteReadsTest : LocalBudgetRepositoryFixtures() {
    private fun requests(
        count: Int,
        key: (Int) -> String,
        name: String = "op",
    ) = (0 until count).map {
        updateRequest(operationId = "$name-$it", idempotencyKey = key(it), recordId = "txn-$it")
    }

    private suspend fun LocalBudgetRepository.withTransactions(count: Int) {
        applySnapshot(BUDGET, GENERATION, "c1", (0 until count).map { transaction(recordId = "txn-$it") })
    }

    @Test
    fun theWritesOfMoreRecordsThanOneChunkHoldAreAllReadInOrder() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.withTransactions(450)
                repository.enqueueWrites(requests(450, { "key-$it" }))

                val ids = (0 until 450).map { "txn-$it" }
                val found = repository.readPendingWritesFor(BUDGET, "transaction", ids + ids.take(5))

                assertEquals(450, found.size)
                assertEquals(ids.toSet(), found.map { it.recordId }.toSet())
                assertEquals(found.map { it.operationId }, found.map { it.operationId }.sorted())
                assertTrue(repository.readPendingWritesFor(BUDGET, "transaction", emptyList()).isEmpty())
                assertTrue(repository.readPendingWritesFor(BUDGET, "payee", ids).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun aGroupIsReadInPagesAndNeverMixedWithAGroupWhoseNameStartsTheSame() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.withTransactions(7)
                val mine = requests(5, { bulkIdempotencyKey("g1", "mine-$it") }, "mine")
                val other =
                    (5 until 7).map {
                        updateRequest(
                            operationId = "other-$it",
                            idempotencyKey = bulkIdempotencyKey("g10", "other-$it"),
                            recordId = "txn-$it",
                        )
                    }
                repository.enqueueWrites(mine + other)

                val first = repository.bulkGroupWrites("g1", "", 2)
                val second = repository.bulkGroupWrites("g1", first.last().operationId, 2)
                val third = repository.bulkGroupWrites("g1", second.last().operationId, 2)

                assertEquals(listOf("mine-0", "mine-1"), first.map { it.operationId })
                assertEquals(listOf("mine-2", "mine-3"), second.map { it.operationId })
                assertEquals(listOf("mine-4"), third.map { it.operationId })
                assertEquals(listOf("other-5", "other-6"), repository.bulkGroupWrites("g10", "", 10).map { it.operationId })
                assertTrue(repository.bulkGroupWrites("g", "", 10).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun aSplitListsThePartsItHadWhenItLastSynced() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val body = """{"id":"p1","amount":-900,"subtransactions":[{"id":"c1"},{"id":"c2"},{"amount":0}]}"""
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "p1", bodyJson = body), transaction(recordId = "plain")),
                )

                assertEquals(listOf("c1", "c2"), repository.findRecord(BUDGET, "transaction", "p1")?.syncedPartIds())
                assertEquals(emptyList(), repository.findRecord(BUDGET, "transaction", "plain")?.syncedPartIds())
            } finally {
                database.close()
            }
        }
}
