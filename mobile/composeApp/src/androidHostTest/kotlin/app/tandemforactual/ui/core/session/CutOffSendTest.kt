package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.recoverInterruptedBudgetMutations
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryBudgetMutation
import app.tandemforactual.ui.core.session.budget.sendBudgetMutationAgain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A change cut off mid-send is never made twice, even once the copy that could tell is gone. */
@RunWith(RobolectricTestRunner::class)
internal class CutOffSendTest : InterruptedSendFixtures() {
    @Test
    fun anAccountCutOffBeforeTheCopyWasLostWaitsForTheUserAndSoDoesWhatFollows() =
        withBudget {
            server.down = true
            queueAccount()
            queueAmount()
            val waiting = cutOff(saved = 1)

            loseCopy()
            sendUntil(waiting) { statuses -> statuses.first() == "uncertain" }
            refresh()

            assertEquals(listOf("uncertain", "queued"), statuses(waiting))
            assertEquals(2, accounts(), "sent once")
            assertEquals(0L, budgeted(food))

            session.conflicts.discardWrite(BUDGET, waiting.first().operationId)
            sendUntil(waiting.drop(1), locked = false) { statuses -> statuses == listOf("committed") }
            refresh()

            assertEquals(2, accounts())
            assertEquals(ASSIGNED, budgeted(food))
        }

    @Test
    fun aMoveCutOffBeforeTheCopyWasLostIsNeverMadeTwiceEvenWhenSentAgain() =
        withBudget {
            assignFood()
            server.down = true
            queueMove()
            val waiting = cutOff(saved = 1)

            loseCopy()
            sendUntil(waiting) { statuses -> statuses == listOf("uncertain") }
            refresh()
            assertEquals(MOVED, budgeted(rent))

            checkAndSendAgain(waiting.single().operationId)
            sendUntil(waiting, locked = false) { statuses -> statuses == listOf("rejected") }
            refresh()
            assertEquals(MOVED, budgeted(rent))
        }

    @Test
    fun aMoveActualNeverGotIsMadeOnceWhenSentAgain() =
        withBudget {
            assignFood()
            server.down = true
            queueMove()
            val waiting = markSending()

            restart()
            loseCopy()
            sendUntil(waiting) { statuses -> statuses == listOf("uncertain") }
            refresh()
            assertEquals(0L, budgeted(rent))

            checkAndSendAgain(waiting.single().operationId)
            sendUntil(waiting, locked = false) { statuses -> statuses == listOf("committed") }
            refresh()
            assertEquals(MOVED, budgeted(rent))
        }

    @Test
    fun aChangeCutOffBeforeItLeftIsSentOnceWithoutAskingEvenFromANewCopy() =
        withBudget {
            server.down = true
            queueAccount()
            val waiting = cutOff(saved = 0)

            sentOnceFromANewCopy(waiting)
        }

    @Test
    fun aChangeMadeOfflineIsSentOnceWithoutAskingFromANewCopy() =
        withBudget {
            server.down = true
            queueAccount()
            val waiting = repository().readPendingWrites(BUDGET)
            session.stopWork()
            restart()

            sentOnceFromANewCopy(waiting)
        }

    @Test
    fun lockingWhileTheCopyIsCheckedSendsNothingAndTheSenderGoesOnAfterUnlocking() =
        withBudget {
            server.down = true
            queueAccount()
            queueAmount()
            val waiting = cutOff(saved = 1)
            val (account, amount) = waiting
            loseCopy()
            unlock()
            // The unlock's own sync must end before the server stops answering, or it keeps the sync lock.
            settle { session.lastSyncSummary != null }
            refresh()
            coroutineScope {
                // An edit the server doesn't answer keeps the copy busy, so the check has to wait for it.
                val network = CompletableDeferred<Unit>()
                server.held = network
                val busy =
                    launch(Dispatchers.Default) {
                        api.setBudgetCategoryAmount(BUDGET, rent, month, MOVED, SEALED_COPY_PASSWORD, "busy")
                    }
                delay(REACHES_THE_COPY_MILLIS)
                val sender = launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() }
                awaitStatus(account, "sending")
                delay(REACHES_THE_COPY_MILLIS)

                session.unbindEncryptedBudgetDatabase()
                server.held = null
                network.complete(Unit)
                busy.join()
                delay(REACHES_THE_COPY_MILLIS)
                val left = LocalBudgetRepository(vault) { 0L }.findWrite(account.operationId)
                assertEquals("sending" to "process-restarted-during-send", left?.run { status to lastErrorCode })

                reopenVault()
                unlock()
                awaitStatus(account, "uncertain")
                session.conflicts.discardWrite(BUDGET, account.operationId)
                awaitStatus(amount, "committed")
                sender.cancelAndJoin()
            }
        }

    @Test
    fun downloadingAgainHoldsACutOffChangeOnlyWhenItMayHaveLeft() =
        withBudget {
            server.down = true
            queueAccount()
            queueAmount()
            val waiting = cutOff(saved = 0)
            val (account, amount) = waiting.map { it.operationId }
            server.down = false
            unlock()
            session.stopWork()
            assertTrue(repository().beginBudgetMutation(amount))
            api.setBudgetCategoryAmount(BUDGET, food, month, ASSIGNED, SEALED_COPY_PASSWORD, amount)
            assertEquals(0, repository().recoverInterruptedBudgetMutations { true })

            val kept = session.editsToReplay(BUDGET, SEALED_COPY_PASSWORD, inActual = false).associateBy { it.operationId }

            assertEquals("queued" to "send-not-applied", kept.getValue(account).run { status to lastErrorCode })
            assertEquals("uncertain", kept.getValue(amount).status)
        }

    /** Left sending by a closed app, then recovered by a start that finds the server out of reach. */
    private suspend fun Rig.cutOff(saved: Int): List<OutboxOperationEntity> {
        val waiting = markSending()
        server.down = false
        saveInCopy(waiting.take(saved))
        server.down = true
        restart()
        unlock()
        session.budgetQueue.restoreBudgetReorderQueue()
        session.stopWork()
        restart()
        return waiting
    }

    private suspend fun Rig.assignFood() {
        api.setBudgetCategoryAmount(BUDGET, food, month, ASSIGNED, SEALED_COPY_PASSWORD, "assigned")
        refresh()
    }

    /** Check in Actual, which can't tell and sends nothing, then Send again. */
    private suspend fun Rig.checkAndSendAgain(id: String) {
        session.budgetQueue.reviewedOperationIds += id
        session.budgetQueue.retryBudgetMutation(id)
        settle { id in session.budgetQueue.cannotTellOperationIds }
        assertEquals("uncertain", repository().findWrite(id)?.status)
        session.budgetQueue.sendBudgetMutationAgain(id)
    }

    private fun Rig.loseCopy() {
        files.unreadable = true
        server.down = false
    }

    private suspend fun Rig.sentOnceFromANewCopy(waiting: List<OutboxOperationEntity>) {
        loseCopy()
        sendUntil(waiting) { statuses -> statuses == listOf("committed") }
        refresh()
        assertEquals(2, accounts())
    }

    private suspend fun Rig.awaitStatus(
        write: OutboxOperationEntity,
        status: String,
    ) = assertNotNull(
        withTimeoutOrNull(WAIT_MILLIS) {
            while (repository().findWrite(write.operationId)?.status != status) {
                Snapshot.sendApplyNotifications()
                delay(20)
            }
        },
    )

    private suspend fun Rig.refresh() {
        session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
        session.loadLocalRecords(BUDGET)
    }

    private suspend fun Rig.accounts() = repository().findRecords(BUDGET, "account").count { !it.remoteDeleted }

    private suspend fun settle(done: () -> Boolean) =
        assertNotNull(
            withTimeoutOrNull(WAIT_MILLIS) {
                while (!done()) {
                    Snapshot.sendApplyNotifications()
                    delay(100)
                }
            },
        )

    private companion object {
        const val REACHES_THE_COPY_MILLIS = 500L
    }
}
