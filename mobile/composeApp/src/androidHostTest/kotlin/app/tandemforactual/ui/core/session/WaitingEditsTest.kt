package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.sync.syncCenterWork
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WaitingEditsTest {
    private fun move(
        operationId: String,
        kind: BudgetReorderKind = BudgetReorderKind.DELETE_CATEGORY,
    ) = QueuedBudgetReorder(
        budgetId = "budget-1",
        scopeId = "scope",
        kind = kind,
        itemId = "category-1",
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        operationId = operationId,
    )

    private fun write(
        status: String,
        budgetId: String = "budget-1",
        recordType: String = "transaction",
    ) = OutboxOperationEntity(
        operationId = "$status-$budgetId-$recordType",
        idempotencyKey = status,
        budgetId = budgetId,
        recordType = recordType,
        recordId = "record-$status",
        action = "UPDATE",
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
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    @Test
    fun everyScreenCountsTheSameEditsTheSyncCenterDoes() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState().enqueue(move("delete"))
        session.pendingWrites =
            listOf(
                write(QUEUED_STATUS),
                write(SENDING_STATUS, recordType = SCHEDULE_ACTION_RECORD),
                write(QUEUED_STATUS, budgetId = "budget-2"),
                write(UNCERTAIN_STATUS),
                write(CONFLICT_STATUS, recordType = SCHEDULE_ACTION_RECORD),
            )

        val work = syncCenterWork(state, session)

        assertEquals(3, work.waitingCount)
        assertEquals(work.waitingCount, session.waitingEditCount("budget-1"))
        assertEquals(work.waitingCount + work.attentionCount, session.pendingEditCount("budget-1"))
        assertEquals(1, session.waitingEditCount("budget-2"))
    }

    @Test
    fun whatOnlyTheCopyHoldsCountsAsWaiting() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.unsentInCopy = mapOf("budget-1" to 2)

        val work = syncCenterWork(state, session)

        assertEquals(2, work.waitingCount)
        assertEquals(true, work.hasUnsentWork)
        assertEquals(2, session.waitingEditCount("budget-1"))
        assertEquals(0, session.waitingEditCount("budget-2"))
    }

    @Test
    fun queuedEditsTheCopyDoesNotHoldAreAddedToItsOwn() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val queued = write(QUEUED_STATUS)
        session.pendingWrites = listOf(queued)
        session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState().enqueue(move("delete"))
        session.unsentInCopy = mapOf("budget-1" to 2)
        assertEquals(2, session.waitingEditCount("budget-1"))

        session.notInCopy = mapOf("budget-1" to setOf(queued.operationId))
        assertEquals(3, session.waitingEditCount("budget-1"))

        session.notInCopy = mapOf("budget-1" to setOf(queued.operationId, "delete"))
        assertEquals(4, session.waitingEditCount("budget-1"))
    }

    @Test
    fun anEditTheCopyAlreadyAppliedIsNotCountedTwice() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.pendingWrites = listOf(write(SENDING_STATUS))
        session.unsentInCopy = mapOf("budget-1" to 1)

        assertEquals(1, syncCenterWork(state, session).waitingCount)

        session.pendingWrites = listOf(write(UNCERTAIN_STATUS))

        assertEquals(1, syncCenterWork(state, session).waitingCount)
        assertEquals(2, session.pendingEditCount("budget-1"))

        session.unsentInCopy = mapOf("budget-1" to 3)

        assertEquals(2, syncCenterWork(state, session).waitingCount)
    }

    @Test
    fun aScheduleChangeWithAnUnknownOutcomeIsStillUnsentWork() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.pendingWrites = listOf(write(UNCERTAIN_STATUS, recordType = SCHEDULE_ACTION_RECORD))

        val work = syncCenterWork(state, session)

        assertEquals(0, work.waitingCount)
        assertEquals(true, work.hasUnsentWork)
    }

    @Test
    fun extensionRecordsAreAddedWhenGivenAndNoneCountWhileExtensionSyncIsOff() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }

        assertEquals(0, session.openExtensionRecords())
        assertEquals(0, syncCenterWork(state, session).waitingCount)
        assertEquals(0, session.waitingEditCount("budget-1"))
        assertEquals(2, session.waitingEditCount("budget-1", extensionRecords = 2))
    }

    @Test
    fun budgetChangesNeedingReviewAreNotWaitingButAreUnsent() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState().enqueue(move("held")).enqueue(move("sending"))
        session.pendingWrites = listOf(write(UNCERTAIN_STATUS, recordType = BUDGET_MUTATION_RECORD).copy(operationId = "held"))

        val work = syncCenterWork(state, session)

        assertEquals(1, work.waitingCount)
        assertEquals(1, work.attentionCount)
        assertEquals(work.waitingCount, session.waitingEditCount("budget-1"))
        assertEquals(work.waitingCount + work.attentionCount, session.pendingEditCount("budget-1"))
    }

    @Test
    fun aWaitingPayeeOrAccountWriteIsNotCountedAsASentRecordType() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.pendingWrites = listOf(write(QUEUED_STATUS, recordType = PAYEE_RECORD), write(QUEUED_STATUS, recordType = ACCOUNT_RECORD))

        assertEquals(0, syncCenterWork(state, session).waitingCount)
        assertEquals(0, session.waitingEditCount("budget-1"))
        assertEquals(0, session.pendingEditCount("budget-1"))
    }

    @Test
    fun aBudgetWithNothingWaitingCountsNothing() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })

        assertEquals(0, session.waitingEditCount("budget-1"))
        assertEquals(0, session.pendingEditCount("budget-1"))
    }

    @Test
    fun aWaitingBudgetAmountIsCountedNextToTheTransactionsAndReviewsAreCountedApart() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.budgetQueue.budgetReorderQueueState =
            BudgetReorderQueueState().enqueue(move("amount", BudgetReorderKind.SET_CATEGORY_AMOUNT)).enqueue(move("held"))
        session.pendingWrites =
            listOf(
                write(QUEUED_STATUS),
                write(SENDING_STATUS),
                write(CONFLICT_STATUS, recordType = SCHEDULE_ACTION_RECORD),
                write(UNCERTAIN_STATUS, recordType = BUDGET_MUTATION_RECORD).copy(operationId = "held"),
                write(CONFLICT_STATUS, budgetId = "budget-2"),
            )

        assertEquals(3, session.waitingEditCount("budget-1"))
        assertEquals(2, session.reviewEditCount("budget-1"))
        assertEquals(1, session.reviewEditCount("budget-2"))
        assertEquals(syncCenterWork(state, session).attentionCount, session.reviewEditCount("budget-1"))
    }
}
