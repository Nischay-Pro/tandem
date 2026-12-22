package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BudgetMutationSentBeforeTest : LocalBudgetRepositoryFixtures() {
    private val delete =
        LocalBudgetMutationOutboxItem(
            operationId = "budget-delete-1",
            budgetId = BUDGET,
            action = "DELETE_CATEGORY",
            recordId = "category-1",
            patchJson = """{"operationId":"budget-delete-1"}""",
            createdAtEpochMs = 100L,
        )

    @Test
    fun savingTheQueueKeepsWhatEarlierSendsLeftOnAChange() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.returnBudgetMutationToQueue(delete.operationId, "retry-later")

                repository.replaceBudgetMutationQueue(listOf(delete.copy(patchJson = """{"saved":true}""")), "{}")

                val saved = database.outboxDao().find(delete.operationId)
                assertEquals("queued", saved?.status)
                assertEquals(1, saved?.attemptCount)
                assertEquals("retry-later", saved?.lastErrorCode)
                assertEquals("""{"saved":true}""", saved?.patchJson)
                assertFalse(repository.cancelQueuedBudgetMutation(delete.operationId))

                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.markBudgetMutationUncertain(delete.operationId, "operation_in_progress")
                repository.retryBudgetMutationAfterReview(delete.operationId)
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")

                assertEquals(2, database.outboxDao().find(delete.operationId)?.attemptCount)
                assertFalse(repository.cancelQueuedBudgetMutation(delete.operationId))
            } finally {
                database.close()
            }
        }
}
