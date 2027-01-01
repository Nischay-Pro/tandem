package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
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
     * The move is sent while uploads fail, which leaves its refresh waiting; that is then retried through ten minutes of
     * waits without sitting them out, doing what the timed retry does after each.
     */
    private fun assertOneTryPerWait(
        encrypted: Boolean,
        outage: Outage,
    ) = withBudget(encrypted) {
        move.prepare(this)
        server.uploadsFail = true
        move.queue(this)
        val password = SEALED_COPY_PASSWORD.takeIf { encrypted }
        var waited = 0L
        var tries = 0
        withSender {
            val refresh = waitingRefresh()
            outage.start(server)
            settle()
            assertQuiet()
            val requests = server.requests
            val attempts = attempts(refresh)
            while (waited + unsentWorkRetryDelayMillis(tries) <= TEN_MINUTES) {
                waited += unsentWorkRetryDelayMillis(tries)
                tries += 1
                session.budgetQueue.retryQueuedBudgetReorders()
                trySync(password, background = true)
                settle()
                assertQuiet()
            }
            val made = server.requests - requests
            assertTrue(made <= tries * REQUESTS_PER_TRY, "$made requests in $tries tries")
            val again = attempts(refresh) - attempts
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

/** One sync and one send each for a move and an entry, with what each reads first. */
private const val REQUESTS_PER_TRY = 12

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
