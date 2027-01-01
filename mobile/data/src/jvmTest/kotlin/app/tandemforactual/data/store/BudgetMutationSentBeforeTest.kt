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

    @Test
    fun onlyARefusalAfterAnUnsureResendSaysActualMayHaveIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")
                repository.markSentAgainUnsure(delete.operationId)
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.returnBudgetMutationToQueue(delete.operationId, "retry-later", keepsCutOffMark = true)
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.markBudgetMutationRejected(delete.operationId, "operation-rejected")

                assertEquals(delete.operationId, database.outboxDao().find(delete.operationId)?.serverOperationId)
                // Only a waiting change can be marked.
                repository.markSentAgainUnsure(delete.operationId)
                assertEquals("operation-rejected", database.outboxDao().find(delete.operationId)?.lastErrorCode)
            } finally {
                database.close()
            }
        }

    @Test
    fun aChangeActualHasIsSettledWhateverStateItWaitsIn() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")

                repository.completeConfirmedWrite(delete.operationId)
                repository.completeConfirmedWrite("never-stored")

                assertEquals("committed", database.outboxDao().find(delete.operationId)?.status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aCutOffSendKeepsWhenItWentUntilItIsKnownNotToHaveLeft() =
        runBlocking {
            val database = newDatabase()
            try {
                var clock = 200L
                val repository = LocalBudgetRepository(database) { clock }

                suspend fun stored() = database.outboxDao().find(delete.operationId)?.run { lastErrorCode to updatedAtEpochMs }
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                clock = 300L
                assertEquals(1, repository.recoverInterruptedBudgetMutations())
                assertEquals("process-restarted-during-send" to 200L, stored())

                repository.retryBudgetMutationAfterReview(delete.operationId, savedOnDevice = true)
                repository.replaceBudgetMutationQueue(listOf(delete), "{}")
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                assertEquals("process-restarted-during-send" to 200L, stored())
                assertEquals(0, repository.recoverInterruptedBudgetMutations { true })
                assertEquals("process-restarted-during-send" to 200L, stored())

                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.returnBudgetMutationToQueue(delete.operationId, "retry-later", keepsCutOffMark = true)
                assertEquals("process-restarted-during-send" to 200L, stored())

                clock = 400L
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                assertEquals(0, repository.recoverInterruptedBudgetMutations { false })
                assertEquals("send-not-applied" to 400L, stored())

                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.returnBudgetMutationToQueue(delete.operationId, "retry-later", keepsCutOffMark = true)
                assertEquals("retry-later" to 400L, stored())

                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.markBudgetMutationUncertain(delete.operationId, "operation_uncertain")
                repository.retryBudgetMutationAfterReview(delete.operationId)
                assertEquals(null to 400L, stored())
            } finally {
                database.close()
            }
        }
}
