package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScheduleActionOrderingTest {
    @Test
    fun rejectedActionDoesNotBlockLaterActionsForTheSchedule() {
        val rejected = scheduleAction("rejected", status = "rejected", createdAtEpochMs = 1)
        val queued = scheduleAction("queued", status = "queued", createdAtEpochMs = 2)

        assertEquals(queued, nextQueuedScheduleAction(listOf(rejected, queued)))
    }

    @Test
    fun unresolvedEarlierActionStillBlocksLaterActionsForTheSchedule() {
        val uncertain = scheduleAction("uncertain", status = "uncertain", createdAtEpochMs = 1)
        val queued = scheduleAction("queued", status = "queued", createdAtEpochMs = 2)
        val otherSchedule = scheduleAction("other", status = "queued", scheduleId = "schedule-2", createdAtEpochMs = 3)

        assertEquals(otherSchedule, nextQueuedScheduleAction(listOf(uncertain, queued, otherSchedule)))
    }

    @Test
    fun anActionThatCantBeSentYetDoesNotHoldUpOtherBudgets() {
        val locked = scheduleAction("locked", status = "queued", createdAtEpochMs = 1, budgetId = "encrypted")
        val lockedLater =
            scheduleAction("locked-later", status = "queued", scheduleId = "schedule-2", createdAtEpochMs = 2, budgetId = "encrypted")
        val open = scheduleAction("open", status = "queued", createdAtEpochMs = 3)
        val actions = listOf(locked, lockedLater, open)

        assertEquals(locked, nextQueuedScheduleAction(actions))
        assertEquals(open, nextQueuedScheduleAction(actions) { it.budgetId == "encrypted" })
        assertNull(nextQueuedScheduleAction(actions) { true })
    }

    @Test
    fun aWaitingActionStillHoldsBackLaterActionsForTheSameSchedule() {
        val waiting = scheduleAction("waiting", status = "queued", createdAtEpochMs = 1)
        val later = scheduleAction("later", status = "queued", createdAtEpochMs = 2)

        assertNull(nextQueuedScheduleAction(listOf(waiting, later)) { it == waiting })
    }

    @Test
    fun anActionWhoseNewPayeeIsNotCreatedYetWaitsAndTheRealIdGoes() {
        val waiting = scheduleAction("waiting", status = "queued", createdAtEpochMs = 1, payeeId = LOCAL_PAYEE_ID_PREFIX + "1")
        val ready = scheduleAction("ready", status = "queued", scheduleId = "schedule-2", createdAtEpochMs = 2, payeeId = "real-payee")
        val later = scheduleAction("later", status = "queued", createdAtEpochMs = 3, payeeId = "real-payee")

        assertEquals(ready, nextScheduleActionToSend(listOf(waiting, ready, later), emptySet()) { true })
        assertNull(nextScheduleActionToSend(listOf(waiting, later), emptySet()) { true })
        assertEquals(later, nextScheduleActionToSend(listOf(later), emptySet()) { true })
    }

    private fun payload(payeeId: String) = """{"fields":{"payeeId":"$payeeId"}}"""

    @Test
    fun actionsQueuedInTheSameMillisecondKeepTheirQueueOrderWhateverTheirIds() {
        for (ids in listOf("a" to "z", "z" to "a")) {
            val first = scheduleAction(ids.first, status = "queued", createdAtEpochMs = 5)
            val second = scheduleAction(ids.second, status = "queued", createdAtEpochMs = 5)

            assertEquals(first, nextQueuedScheduleAction(listOf(first, second)))
            assertNull(nextQueuedScheduleAction(listOf(first, second)) { it == first })
        }
    }

    private fun scheduleAction(
        id: String,
        status: String,
        scheduleId: String = "schedule-1",
        createdAtEpochMs: Long,
        budgetId: String = "budget-1",
        payeeId: String? = null,
    ) = OutboxOperationEntity(
        operationId = id,
        idempotencyKey = id,
        budgetId = budgetId,
        recordType = "schedule-action",
        recordId = scheduleId,
        action = "post",
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = payeeId?.let(::payload) ?: "{}",
        optimisticJson = null,
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = createdAtEpochMs,
    )
}
