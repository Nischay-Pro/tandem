package app.tandemforactual.data.store

import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A new grocery shop through the outbox's real steps: counted while this device's copy holds it, even once its answer
 * is unknown, and never once it's retried after an unknown answer, as Actual may already have it.
 */
class WaitingWriteLifecycleTest {
    @Test
    fun aShopThisDeviceHoldsKeepsCountingWhenItsResendGoesUnknown() =
        lifecycle { repository ->
            repository.enqueueWrite(shop())
            repository.claimNextWrite(BUDGET)
            repository.returnWriteToQueue(OPERATION, "network-error", appliedLocally = true)
            assertEquals(SPENT, repository.waitingActivityTotal(BUDGET))

            repository.claimNextWrite(BUDGET)
            repository.markWriteUncertain(OPERATION, "network-error")
            assertEquals(SPENT, repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun aShopRetriedOfflineAfterAnUnknownAnswerIsNeverCountedTwice() =
        lifecycle { repository ->
            repository.enqueueWrite(shop())
            repository.claimNextWrite(BUDGET)
            repository.markWriteUncertain(OPERATION, "network-error")
            repository.retryUncertainWrite(OPERATION)
            assertEquals(WaitingActivity(emptyMap()), repository.waitingActivityTotal(BUDGET))

            repository.claimNextWrite(BUDGET)
            repository.markWriteCommitted(OPERATION, storedRecord("transaction", "w-food", JSON))
            assertEquals(WaitingActivity(emptyMap()), repository.waitingActivityTotal(BUDGET))
        }

    @Test
    fun aShopActualTakesCountsUntilTheMonthsHaveIt() =
        lifecycle { repository ->
            repository.enqueueWrite(shop())
            repository.claimNextWrite(BUDGET)
            repository.markWriteCommitted(OPERATION, storedRecord("transaction", "w-food", JSON))
            assertEquals(SPENT, repository.waitingActivityTotal(BUDGET))
        }

    private fun lifecycle(block: suspend (LocalBudgetRepository) -> Unit) {
        var clock = 1L
        withStoredBudget(listOf(storedRecord("account", "checking", """{"id":"checking","name":"Checking"}""")), { clock }) { repository ->
            clock = 5L
            block(repository)
        }
    }

    private fun shop() =
        LocalWriteRequest(
            operationId = OPERATION,
            idempotencyKey = "key-w-food",
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = "w-food",
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = JSON,
            optimisticJson = JSON,
            createdAtEpochMs = 5L,
            optimisticProjection = LocalRecordProjection("2026-11-20", "checking", "food", null, -12_000L, null),
        )

    private companion object {
        const val BUDGET = "budget"
        const val OPERATION = "op-w-food"
        const val JSON = """{"id":"w-food","date":"2026-11-20","account":"checking","category":"food","amount":-12000}"""
        val SPENT = WaitingActivity(mapOf("2026-11" to mapOf("food" to -12_000L)))
    }
}
