package app.tandemforactual.data.store

import app.tandemforactual.data.database.TandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TransactionIdAdoptionTest : LocalBudgetRepositoryFixtures() {
    private fun withRepository(block: suspend (LocalBudgetRepository, TandemDatabase) -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                block(LocalBudgetRepository(database) { 100L }, database)
            } finally {
                database.close()
            }
        }

    private fun bodyField(
        json: String?,
        field: String,
    ) = (Json.parseToJsonElement(checkNotNull(json)).jsonObject[field] as JsonPrimitive).content

    @Test
    fun asksNothingWhenEveryChangeHasItsTransactionsId() =
        withRepository { repository, _ ->
            repository.enqueueWrite(createRequest())
            repository.adoptTransactionIds(BUDGET) { error("nothing to ask about") }
            assertEquals(listOf("txn-local"), repository.readPendingWrites(BUDGET).map { it.recordId })
        }

    @Test
    fun anUnsentSplitMovesWithItsPartsAndCanStillBeRemoved() =
        withRepository { repository, database ->
            val optimistic =
                """{"id":"$NEW","amount":-1000,"isParent":true,"subtransactions":[{"amount":-600},{"amount":-400}]}"""
            repository.enqueueWrite(createRequest(recordId = NEW, optimistic = optimistic, amountMinor = -1_000L))

            repository.adoptTransactionIds(BUDGET) { asked ->
                assertEquals(setOf(NEW), asked)
                mapOf(NEW to "new")
            }

            val queued = repository.readPendingWrites(BUDGET).single()
            assertEquals("new", queued.recordId)
            assertEquals("new", bodyField(queued.optimisticJson, "id"))
            assertNull(repository.findRecord(BUDGET, "transaction", NEW))
            assertEquals("new", bodyField(repository.findRecord(BUDGET, "transaction", "new")?.localJson, "id"))
            val parts = database.budgetRecordDao().findSplitChildren(BUDGET, "new").sortedBy { it.recordId }
            assertEquals(listOf("new:split:0", "new:split:1"), parts.map { it.recordId })
            assertEquals(parts.map { it.recordId }, parts.map { bodyField(it.localJson, "id") })
            assertEquals(listOf("new", "new"), parts.map { it.parentId })

            repository.discardWrite(queued.operationId)
            assertEquals(0L, repository.countVisibleRecords(BUDGET, "transaction"))
        }

    @Test
    fun anUnsentEditFollowsATransactionThisDeviceAlreadyHasUnderItsOwnId() =
        withRepository { repository, database ->
            repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction(OLD), transaction(DONE)))
            repository.enqueueWrite(updateRequest(recordId = OLD))
            repository.applySnapshot(BUDGET, GENERATION, "c2", listOf(transaction("row"), transaction("done")))
            database.outboxDao().put(outboxOperation("op-2", "key-2", DONE, "committed", 1))

            repository.adoptTransactionIds(BUDGET) { mapOf(OLD to "row", DONE to "done") }

            val shown = repository.findRecord(BUDGET, "transaction", "row")
            assertEquals("row", bodyField(shown?.localJson, "id"))
            assertEquals("1200", bodyField(shown?.localJson, "amount"))
            assertEquals("""{"id":"row","amount":1000}""", shown?.remoteJson)
            assertNull(repository.findRecord(BUDGET, "transaction", OLD)?.localJson)
            assertNull(repository.findRecord(BUDGET, "transaction", "done")?.localJson)
            assertEquals(2L, repository.countVisibleRecords(BUDGET, "transaction"))
        }

    private companion object {
        const val NEW = "tandem:00000000-0000-4000-8000-000000000001"
        const val OLD = "tandem:00000000-0000-4000-8000-000000000002"
        const val DONE = "tandem:00000000-0000-4000-8000-000000000003"
    }
}
