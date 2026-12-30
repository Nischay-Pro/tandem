package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class OwnTransactionEditsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun onlyTheNamedEditIsReadWithTheEntryAsItWasBefore() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-applied",
                        idempotencyKey = "key-applied",
                        baseSnapshot = """{"id":"txn-1","category":null,"notes":"Weekly shop"}""",
                        patch = """{"category":"groceries"}""",
                    ),
                )
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find("op-applied")).copy(status = "committed"))
                repository.enqueueWrite(updateRequest(operationId = "op-later", idempotencyKey = "key-later"))

                val edits = repository.ownTransactionEdits(BUDGET, listOf("op-applied", "op-unknown"))

                assertEquals(listOf("op-applied"), edits.map { it.operationId })
                assertEquals("""{"category":"groceries"}""", edits.single().patch.toString())
                assertEquals("""{"id":"txn-1","category":null,"notes":"Weekly shop"}""", edits.single().base.toString())
            } finally {
                database.close()
            }
        }

    @Test
    fun manyNamedEditsAreReadAPageAtATime() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val ids = (1..900).map { "txn-$it" }
                repository.applySnapshot(BUDGET, GENERATION, "c1", ids.map { transaction(recordId = it) })
                ids.forEach { id ->
                    repository.enqueueWrite(
                        updateRequest(operationId = "op-$id", idempotencyKey = "key-$id", recordId = id, baseSnapshot = """{"id":"$id"}"""),
                    )
                }

                val asked = ids.take(450).map { "op-$it" }
                val edits = repository.ownTransactionEdits(BUDGET, asked)

                assertEquals(asked.toSet(), edits.map { it.operationId }.toSet())
                assertEquals(emptyList(), repository.ownTransactionEdits(BUDGET, emptyList()))
                assertEquals(emptyList(), repository.ownTransactionEdits("other-budget", asked))
            } finally {
                database.close()
            }
        }
}
