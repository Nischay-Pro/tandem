package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class WaitingReferencesTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun namesWhatWaitingChangesWouldUse(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val queued = outboxOperation("write", "key", "entry", "queued", 0)
                val patch = """{"account":"checking","amount":-1,"subtransactions":[{"category":"gifts"}]}"""
                database.outboxDao().put(queued.copy(patchJson = patch))

                val named = repository.textsNamedByWaitingWrites(queued.budgetId).orEmpty()

                assertTrue(named.containsAll(listOf("checking", "gifts")))
                database.outboxDao().put(queued.copy(status = "rejected", patchJson = patch))
                assertEquals(emptySet(), repository.textsNamedByWaitingWrites(queued.budgetId))
                database.outboxDao().put(queued.copy(patchJson = """{"payloadJson":"{\"targetPayeeId\":\"payee-new\"}"}"""))
                assertTrue("payee-new" in repository.textsNamedByWaitingWrites(queued.budgetId).orEmpty())
                database.outboxDao().put(queued.copy(patchJson = "{"))
                assertNull(repository.textsNamedByWaitingWrites(queued.budgetId))
            } finally {
                database.close()
            }
        }
}
