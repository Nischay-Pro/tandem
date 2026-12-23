package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class LocalCreatedRecordsEditTest : LocalBudgetRepositoryFixtures() {
    private val types = listOf("transaction", "payee", "category", "account", "schedule", "rule")

    @Test
    fun recordsCreatedOfflineCanBeEditedAndThenDeletedBeforeTheSync() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                for (type in types) {
                    val id = "$type-local"
                    val first = createRequest("$type-op-1", "$type-key-1", id, """{"id":"$id","name":"one","amount":1200}""")
                    repository.enqueueWrite(first.copy(recordType = type))
                    val edit = createRequest("$type-op-2", "$type-key-2", id, """{"id":"$id","name":"two","amount":1500}""")
                    val edited = repository.enqueueWrite(edit.copy(recordType = type))

                    assertEquals("""{"id":"$id","name":"two","amount":1500}""", repository.findRecord(BUDGET, type, id)?.localJson)
                    repository.discardWrite(edited.operation.operationId)
                    assertNull(repository.findRecord(BUDGET, type, id)?.localJson)
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun aSplitCreatedOfflineCanBeEditedBeforeTheSync() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val body =
                    """{"id":"txn-local","is_parent":true,"subtransactions":[{"id":"line-1","amount":700},{"id":"line-2","amount":500}]}"""
                repository.enqueueWrite(createRequest(optimistic = body))
                val edited = body.replace("700", "800").replace("500", "400")
                val queued = repository.enqueueWrite(createRequest("create-op-2", "create-key-2", optimistic = edited))

                assertEquals(edited, repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)
                repository.discardWrite(queued.operation.operationId)
                assertNull(repository.findRecord(BUDGET, "transaction", "txn-local")?.localJson)
            } finally {
                database.close()
            }
        }
}
