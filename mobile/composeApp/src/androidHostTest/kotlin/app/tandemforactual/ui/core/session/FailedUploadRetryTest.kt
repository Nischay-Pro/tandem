package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.state.unsentWorkRetryDelayMillis
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A failed upload is tried again when asked or after the wait, never by the failure itself. */
@RunWith(RobolectricTestRunner::class)
internal class FailedUploadRetryTest : HeldChangeFixtures() {
    @Test
    fun tenMinutesOfFailedUploadsOfAnEncryptedBudgetAreTriedOncePerWait() = assertOneTryPerWait(true, Outage.UPLOADS)

    @Test
    fun tenMinutesOfFailedUploadsAreTriedOncePerWait() = assertOneTryPerWait(false, Outage.UPLOADS)

    @Test
    fun tenMinutesOfAServerDownBehindAProxyAreTriedOncePerWait() = assertOneTryPerWait(true, Outage.EVERYTHING)

    @Test
    fun tenMinutesWithoutAnyAnswerSendNothingOnTheirOwn() = assertOneTryPerWait(true, Outage.NO_ANSWER)

    @Test
    fun aWaitingTransactionIsSentOncePerWait() = assertSentOncePerWait(encrypted = true, restarted = false)

    @Test
    fun aWaitingUnencryptedTransactionIsSentOncePerWait() = assertSentOncePerWait(encrypted = false, restarted = false)

    @Test
    fun aWaitingTransactionIsSentOncePerWaitAfterARestart() = assertSentOncePerWait(encrypted = true, restarted = true)

    @Test
    fun aWaitingUnencryptedTransactionIsSentOncePerWaitAfterARestart() = assertSentOncePerWait(encrypted = false, restarted = true)

    @Test
    fun aMoveThatWaitedWithATransactionIsListedForReviewAndArrivesOnce() =
        assertSentOncePerWait(encrypted = true, restarted = true, withMove = true)

    @Test
    fun anUnencryptedMoveThatWaitedWithATransactionIsListedForReviewAndArrivesOnce() =
        assertSentOncePerWait(encrypted = false, restarted = true, withMove = true)

    @Test
    fun unlockingTriesAWaitingChangeAtOnce() =
        withBudget {
            cutOff(amount)
            val write = repository().readPendingWrites(BUDGET).single()
            session.stopWork()
            restart()
            server.uploadsFail = true
            withSender {
                unlock()
                settle()
                assertTried(write.operationId, write.attemptCount)
                assertQuiet()
            }
        }

    @Test
    fun syncingByHandTriesAWaitingChangeAtOnce() = assertTriedAtOnce { trySync(SEALED_COPY_PASSWORD, background = false) }

    /** What the shell does when the connection comes back: wake the queue, then sync the open budget. */
    @Test
    fun aRestoredConnectionTriesAWaitingChangeAtOnce() =
        assertTriedAtOnce {
            session.budgetQueue.retryQueuedBudgetReorders()
            trySync(SEALED_COPY_PASSWORD, background = false)
        }

    private fun assertTriedAtOnce(trigger: suspend Rig.() -> Unit) =
        withBudget {
            cutOff(amount)
            server.down = true
            withSender {
                settle()
                server.down = false
                server.uploadsFail = true
                val write = repository().readPendingWrites(BUDGET).single()
                trigger()
                settle()
                assertTried(write.operationId, write.attemptCount)
                assertQuiet()
            }
        }

    /**
     * A transaction waits while uploads fail, [withMove] a move queued before it. The copy takes the transaction once,
     * and each wait then uploads the copy once. The move never gets into the copy and is left for review.
     */
    private fun assertSentOncePerWait(
        encrypted: Boolean,
        restarted: Boolean,
        withMove: Boolean = false,
    ) = withBudget(encrypted) {
        if (withMove) cutOff(move)
        cutOff(expense)
        if (restarted) {
            session.stopWork()
            restart()
        }
        server.uploadsFail = true
        if (restarted) unlock()
        val password = SEALED_COPY_PASSWORD.takeIf { encrypted }
        withSender {
            settle()
            assertQuiet()
            val uploads = server.uploads
            val requests = server.requests
            val tries = sitOutTenMinutes(password)
            val sent = server.uploads - uploads
            assertTrue(sent in tries..tries + 1, "$sent uploads in $tries waits")
            val made = server.requests - requests
            val firstSends = if (withMove) 2 else 1
            val most = tries * REQUESTS_PER_TRANSACTION_TRY + firstSends * REQUESTS_PER_FIRST_SEND
            assertTrue(made <= most, "$made requests in $tries tries")
        }
        val left = listOfNotNull("transaction queued/1", "budget-mutation uncertain/1".takeIf { withMove })
        assertEquals(left.sorted(), states().sorted())
        if (withMove) assertMoveArrivesOnceWhenSentAgain(password)
    }

    /** The server recovers: the timed retry sends the transaction, and the person sends the move again from review. */
    private suspend fun Rig.assertMoveArrivesOnceWhenSentAgain(password: String?) {
        assertCopy(CopyEdit.NOT_SAVED, repository().readPendingWrites(BUDGET).filter { it.recordType == "budget-mutation" })
        server.uploadsFail = false
        withSender {
            session.budgetQueue.retryQueuedBudgetReorders()
            trySync(password, background = true)
            settle()
        }
        assertEquals(listOf("budget-mutation uncertain/1"), states())
        assertEquals(move.before.copy(expenses = 1), seen())
        askAgainWhereUnsure()
        assertEquals(emptyList(), states())
        assertEquals(move.after.copy(expenses = 1), seen())
    }

    private suspend fun Rig.states() = repository().readPendingWrites(BUDGET).map { "${it.recordType} ${it.status}/${it.attemptCount}" }

    /** Goes through the waits of ten minutes without sitting them out, doing what the timed retry does after each. */
    private suspend fun Rig.sitOutTenMinutes(password: String?): Int {
        var waited = 0L
        var tries = 0
        while (waited + unsentWorkRetryDelayMillis(tries) <= TEN_MINUTES) {
            waited += unsentWorkRetryDelayMillis(tries)
            tries += 1
            session.budgetQueue.retryQueuedBudgetReorders()
            trySync(password, background = true)
            settle()
            assertQuiet()
        }
        return tries
    }

    /**
     * The move is sent while uploads fail, which leaves its refresh waiting; that is then retried through ten minutes of
     * waits.
     */
    private fun assertOneTryPerWait(
        encrypted: Boolean,
        outage: Outage,
    ) = withBudget(encrypted) {
        move.prepare(this)
        server.uploadsFail = true
        move.queue(this)
        withSender {
            val refresh = waitingRefresh()
            outage.start(server)
            settle()
            assertQuiet()
            val requests = server.requests
            val counted = attempts(refresh)
            val tries = sitOutTenMinutes(SEALED_COPY_PASSWORD.takeIf { encrypted })
            val made = server.requests - requests
            assertTrue(made <= (tries + 1) * REQUESTS_PER_REFRESH_TRY, "$made requests in $tries tries")
            val again = attempts(refresh) - counted
            val expected = if (outage.countsTries) tries..tries + 1 else 0..0
            assertTrue(again in expected, "$again retries in $tries waits")
        }
    }

    /** The refresh left behind once the move is saved in the copy. */
    private suspend fun Rig.waitingRefresh(): String {
        val refresh =
            withTimeoutOrNull(WAIT_MILLIS) {
                while (session.budgetQueue.budgetReorderQueue.moves
                        .none { it.refreshOnly }
                ) {
                    settle()
                }
                session.budgetQueue.budgetReorderQueue.moves
                    .single { it.refreshOnly }
                    .operationId
            }
        return assertNotNull(refresh, "no refresh waiting: ${repository().readPendingWrites(BUDGET)}")
    }

    private suspend fun Rig.attempts(operationId: String) = checkNotNull(repository().findWrite(operationId)).attemptCount

    private suspend fun Rig.withSender(block: suspend Rig.() -> Unit) =
        coroutineScope {
            val sender = launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() }
            try {
                block()
            } finally {
                sender.cancelAndJoin()
            }
        }

    private suspend fun Rig.assertTried(
        operationId: String,
        before: Int,
    ) {
        val write = checkNotNull(repository().findWrite(operationId))
        assertTrue(write.attemptCount > before || write.status == "committed", "${write.status} after ${write.attemptCount} tries")
    }

    private suspend fun Rig.assertQuiet() {
        val sent = server.requests
        settle()
        assertEquals(sent, server.requests, "kept sending")
    }

    private suspend fun Rig.trySync(
        password: String?,
        background: Boolean,
    ) {
        try {
            session.synchronize(BUDGET, password, background = background)
        } catch (_: BudgetSyncRemoteException) {
            // A waiting entry can't go out yet.
        }
    }

    private suspend fun settle() =
        repeat(SETTLE_STEPS) {
            Snapshot.sendApplyNotifications()
            delay(SETTLE_STEP_MILLIS)
        }
}

private const val TEN_MINUTES = 600_000L
private const val SETTLE_STEPS = 20
private const val SETTLE_STEP_MILLIS = 100L

/**
 * The most one wait may ask of the server, for a move's waiting refresh and for a waiting transaction, whose first send
 * asks for more, once.
 */
private const val REQUESTS_PER_REFRESH_TRY = 4
private const val REQUESTS_PER_TRANSACTION_TRY = 2
private const val REQUESTS_PER_FIRST_SEND = 6

private enum class Outage(
    val start: EncryptedActualServer.() -> Unit,
    val countsTries: Boolean = true,
) {
    UPLOADS({ uploadsFail = true }),
    EVERYTHING({
        gatewayStatus = HttpStatusCode.ServiceUnavailable
        gateway = true
    }),
    NO_ANSWER({ down = true }, countsTries = false),
}
