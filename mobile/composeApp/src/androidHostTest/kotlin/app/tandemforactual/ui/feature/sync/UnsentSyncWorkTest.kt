package app.tandemforactual.ui.feature.sync

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.forgetServerReachability
import app.tandemforactual.ui.core.state.canSendUnsentWork
import app.tandemforactual.ui.core.state.unsentWorkRetryDelayMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnsentSyncWorkTest {
    @Test
    fun queuedAndUncertainEditsKeepRetryingButConflictsWaitForThePerson() {
        assertTrue(work(waiting = listOf(operation("queued"))).hasUnsentWork)
        assertTrue(work(review = listOf(operation("uncertain"))).hasUnsentWork)
        assertFalse(work(review = listOf(operation("conflict"), operation("rejected"))).hasUnsentWork)
        assertFalse(work().hasUnsentWork)
    }

    @Test
    fun retriesBackOffFromTwoSecondsToFiveMinutes() {
        assertEquals(2_000L, unsentWorkRetryDelayMillis(0))
        assertEquals(4_000L, unsentWorkRetryDelayMillis(1))
        assertEquals(128_000L, unsentWorkRetryDelayMillis(6))
        assertEquals(300_000L, unsentWorkRetryDelayMillis(8))
        assertEquals(300_000L, unsentWorkRetryDelayMillis(Int.MAX_VALUE))
        assertEquals(2_000L, unsentWorkRetryDelayMillis(-1))
    }

    @Test
    fun unsentWorkIsSentWhateverTheSyncOnOpenSetting() {
        assertTrue(canSend())
        assertTrue(canSend(needsPassword = true, hasPassword = true))
        assertFalse(canSend(signedIn = false))
        assertFalse(canSend(budgetId = ""))
        assertFalse(canSend(readOnly = true))
        assertFalse(canSend(needsPassword = true))
    }

    private fun canSend(
        signedIn: Boolean = true,
        budgetId: String = "budget",
        readOnly: Boolean = false,
        needsPassword: Boolean = false,
        hasPassword: Boolean = false,
    ) = canSendUnsentWork(signedIn, budgetId, readOnly, needsPassword, hasPassword)

    @Test
    fun serverIsUnreachableOnlyAfterAFailedAttempt() {
        val session = TandemMobileSession(TandemApiClient(), null, { 100L })
        assertFalse(session.isServerReachable)
        assertFalse(session.serverUnreachable)
        session.isServerReachable = false
        assertTrue(session.serverUnreachable)
        session.isServerReachable = true
        assertFalse(session.serverUnreachable)
        session.isServerReachable = false
        session.forgetServerReachability()
        assertFalse(session.serverUnreachable)
        assertFalse(session.serverReachabilityKnown)
    }

    private fun work(
        waiting: List<OutboxOperationEntity> = emptyList(),
        review: List<OutboxOperationEntity> = emptyList(),
    ) = SyncCenterWork(review, waiting, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

    private fun operation(status: String) =
        OutboxOperationEntity(
            operationId = status,
            idempotencyKey = status,
            budgetId = "budget",
            recordType = "transaction",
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
}
