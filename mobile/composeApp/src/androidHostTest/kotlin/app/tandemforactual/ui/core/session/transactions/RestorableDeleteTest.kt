package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.DISCARDED_BY_USER_ERROR_CODE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RestorableDeleteTest {
    private fun write(
        id: String,
        action: String,
        status: String,
        errorCode: String? = null,
    ) = OutboxOperationEntity(
        operationId = id,
        idempotencyKey = id,
        budgetId = "budget",
        recordType = "transaction",
        recordId = "t1",
        action = action,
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
        lastErrorCode = errorCode,
        createdAtEpochMs = 100L,
        updatedAtEpochMs = 100L,
    )

    @Test
    fun twoDiscardedCreatesNeverMakeTheOneThatLooksRightTheDeleteToUndo() {
        for (ids in listOf("a-op" to "z-op", "z-op" to "a-op")) {
            val writes =
                listOf(
                    write(ids.first, "CREATE", "discarded", DISCARDED_BY_USER_ERROR_CODE),
                    write(ids.second, "CREATE", "discarded", DISCARDED_BY_USER_ERROR_CODE),
                )

            assertNull(restorableDelete(writes, "budget", "t1"))
        }
    }

    @Test
    fun aQueuedDeleteIsTheOneUndoReverses() {
        val writes = listOf(write("c", "CREATE", "discarded", DISCARDED_BY_USER_ERROR_CODE), write("d", "DELETE", "queued"))

        assertEquals("d", restorableDelete(writes, "budget", "t1")?.operationId)
    }
}
