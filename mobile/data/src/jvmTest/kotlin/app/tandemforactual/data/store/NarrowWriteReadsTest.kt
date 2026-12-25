package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The narrow reads that replaced reading the whole queue: a wrong answer would lose or double a change. */
class NarrowWriteReadsTest : LocalBudgetRepositoryFixtures() {
    private val projection = LocalRecordProjection("2026-10-01", "checking", "food", "market", 1200L, null)

    private suspend fun LocalBudgetRepository.queue(
        name: String,
        recordId: String,
        payee: String,
        key: String = "key-$name",
    ) {
        enqueueWrite(
            updateRequest(
                operationId = "op-$name",
                idempotencyKey = key,
                recordId = recordId,
                patch = """{"payee":"$payee"}""",
                optimistic = """{"id":"$recordId","amount":1200,"payee":"$payee"}""",
                projection = projection.copy(payeeId = payee),
            ),
        )
    }

    private suspend fun LocalBudgetRepository.setStatus(
        operationId: String,
        status: String,
    ) {
        val outbox = database.outboxDao()
        outbox.put(checkNotNull(outbox.find(operationId)).copy(status = status))
    }

    @Test
    fun aPayeeRemapKeepsLongerIdsAndSentWritesAsTheyWere() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                repository.queue("queued", "txn-a", "temporary-payee")
                repository.queue("longer", "txn-b", "temporary-payee-2")
                repository.queue("sent", "txn-c", "temporary-payee")
                repository.setStatus("op-sent", "sending")

                assertEquals(1, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))

                assertEquals("""{"payee":"actual-payee"}""", repository.findWrite("op-queued")?.patchJson)
                assertEquals("""{"payee":"temporary-payee-2"}""", repository.findWrite("op-longer")?.patchJson)
                assertEquals("""{"payee":"temporary-payee"}""", repository.findWrite("op-sent")?.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun theUnsentCheckSeesEveryWaitingStatusOfThatBudgetOnly() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                assertFalse(repository.hasUnsentWrites(BUDGET))

                repository.queue("one", "txn-1", "market")
                assertTrue(repository.hasUnsentWrites(BUDGET))
                assertFalse(repository.hasUnsentWrites("budget-2"))
                listOf("sending", "uncertain", "conflict", "rejected").forEach {
                    repository.setStatus("op-one", it)
                    assertTrue(repository.hasUnsentWrites(BUDGET), it)
                }
                repository.setStatus("op-one", "discarded")
                assertFalse(repository.hasUnsentWrites(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun writeCountsFollowTheStatusAndTheBudget() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                repository.queue("a", "txn-a", "market")
                repository.queue("b", "txn-b", "market")
                repository.queue("c", "txn-c", "market")
                repository.setStatus("op-c", "uncertain")

                assertEquals(2, repository.countWrites(BUDGET, "queued"))
                assertEquals(1, repository.countWrites(BUDGET, "uncertain"))
                assertEquals(2, repository.countWrites(BUDGET, listOf("transaction"), "queued"))
                assertEquals(0, repository.countWrites(BUDGET, listOf("schedule-action"), "queued"))
                assertEquals(0, repository.countWrites("budget-2", "queued"))
                assertEquals(2, repository.heldWriteCount(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingABulkGroupTakesBackLocalWritesAndCountsOnlyTheSentOnes() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c", "d").map { transaction(recordId = "txn-$it") })
                listOf("a", "b", "c", "d").forEach { repository.queue(it, "txn-$it", "market", bulkIdempotencyKey("g1", "op-$it")) }
                repository.setStatus("op-c", "sending")
                repository.discardWrite("op-d")

                val sentPages = mutableListOf<List<String>>()
                val result =
                    repository.discardBulkGroup(BUDGET, "g1", pageSize = 2, onSent = { page ->
                        sentPages +=
                            page.map { it.operationId }
                    })

                assertEquals(BulkGroupUndo(undone = 2, sent = 1), result)
                assertEquals(listOf(listOf("op-c")), sentPages)
                assertEquals("discarded", repository.findWrite("op-a")?.status)
                assertEquals("discarded", repository.findWrite("op-b")?.status)
                assertEquals("sending", repository.findWrite("op-c")?.status)
                assertEquals(0, repository.waitingBulkGroups(BUDGET, 10).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun aWaitingBulkGroupIsListedOnceWithItsWriteCount() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                repository.queue("a", "txn-a", "market", bulkIdempotencyKey("g1", "op-a"))
                repository.queue("b", "txn-b", "market", bulkIdempotencyKey("g1", "op-b"))
                repository.queue("c", "txn-c", "market")

                val groups = repository.waitingBulkGroups(BUDGET, 10)

                assertEquals(listOf("g1"), groups.map { it.groupId })
                assertEquals(2, groups.single().writes)
            } finally {
                database.close()
            }
        }

    @Test
    fun aWriteThatStopsBeingDiscardableMidUndoCountsAsSent() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                listOf("a", "b", "c").forEach { repository.queue(it, "txn-$it", "market", bulkIdempotencyKey("g1", "op-$it")) }

                val result =
                    repository.discardBulkGroup(BUDGET, "g1", pageSize = 10, discard = {
                        when (it) {
                            "op-a" -> throw InvalidLocalWriteException("sent meanwhile")
                            "op-b" -> throw NoSuchElementException("gone")
                            else -> repository.discardWrite(it)
                        }
                    })

                assertEquals(BulkGroupUndo(undone = 1, sent = 2), result)
            } finally {
                database.close()
            }
        }

    @Test
    fun theNewestWritesComeFirstAndStopAtTheLimit() =
        runBlocking {
            val database = newDatabase()
            try {
                var clock = 100L
                val repository = LocalBudgetRepository(database) { clock }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                listOf("a", "b", "c").forEach {
                    clock += 10
                    repository.queue(it, "txn-$it", "market")
                    repository.setStatus("op-$it", "queued")
                }

                assertEquals(listOf("op-c", "op-b"), repository.newestWrites(BUDGET, "transaction", 2).map { it.operationId })
            } finally {
                database.close()
            }
        }

    @Test
    fun everyWaitingWriteOfAKindIsVisitedAcrossPages() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("a", "b", "c").map { transaction(recordId = "txn-$it") })
                listOf("a", "b", "c").forEach { repository.queue(it, "txn-$it", "market") }
                val seen = mutableListOf<String>()

                repository.forEachPendingWrite(BUDGET, "transaction") { seen += it.operationId }

                assertEquals(listOf("op-a", "op-b", "op-c"), seen)
                assertTrue(seen.isNotEmpty())
            } finally {
                database.close()
            }
        }
}
