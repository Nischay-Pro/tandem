package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.database.OutboxOperationEntity
import kotlin.test.Test
import kotlin.test.assertEquals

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

    private fun scheduleAction(
        id: String,
        status: String,
        scheduleId: String = "schedule-1",
        createdAtEpochMs: Long,
    ) = OutboxOperationEntity(
        operationId = id,
        idempotencyKey = id,
        budgetId = "budget-1",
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
