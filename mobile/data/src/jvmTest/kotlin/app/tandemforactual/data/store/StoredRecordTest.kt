package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class StoredRecordTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aStoredRecordIsStillReadOnceActualDeletedIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                assertEquals(false, repository.observeStoredRecord(BUDGET, "transaction", "txn-1").first()?.remoteDeleted)

                repository.applySnapshot(BUDGET, GENERATION, "c2", emptyList())

                assertEquals(true, repository.observeStoredRecord(BUDGET, "transaction", "txn-1").first()?.remoteDeleted)
                assertNull(repository.observeRecord(BUDGET, "transaction", "txn-1").first())
                assertNull(repository.observeStoredRecord(BUDGET, "transaction", "missing").first())
            } finally {
                database.close()
            }
        }
}
