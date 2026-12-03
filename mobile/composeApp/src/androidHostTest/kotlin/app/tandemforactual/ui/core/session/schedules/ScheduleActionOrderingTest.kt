package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.database.OutboxOperationEntity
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

    private fun scheduleAction(
        id: String,
        status: String,
        scheduleId: String = "schedule-1",
        createdAtEpochMs: Long,
        budgetId: String = "budget-1",
    ) = OutboxOperationEntity(
        operationId = id,
        idempotencyKey = id,
        budgetId = budgetId,
        recordType = "schedule-action",
        recordId = scheduleId,
        action = "post",
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = "{}",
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
