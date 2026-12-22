package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.READ_ONLY_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.serverReasonFor
import app.tandemforactual.ui.core.CACHE_OWNER_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Signing out never turns a change that was waiting its turn into one Tandem gives up on. */
@RunWith(RobolectricTestRunner::class)
class SignOutWhileSendingTest {
    @Test
    fun aScheduleChangeWaitingItsTurnStaysQueuedWhenItsOwnerSignsOut() =
        runBlocking {
            val database = newDatabase()
            var refusals = 0
            val files =
                ClosedBudgetFiles {
                    val hidden = runBlocking { PreferenceWriteLock(database).serverReasonFor("budget-1") } != null
                    if (hidden) refusals += 1
                    if (hidden) TandemApiException(READ_ONLY_ERROR, HttpStatus.FORBIDDEN) else TandemApiException(NETWORK_ERROR_CODE)
                }
            val rig = rigWithScheduleDelete(database, files)
            val busy = CompletableDeferred<Unit>()
            val running = launch(start = CoroutineStart.UNDISPATCHED) { rig.session.apiClient.withExclusiveSession { busy.await() } }
            val sender = launch(Dispatchers.Default) { rig.session.schedules.processQueuedScheduleActions() }
            rig.awaitStatus(SENDING_STATUS)
            delay(SETTLE_MILLIS)

            val signOut = launch(Dispatchers.Default) { rig.session.forgetDevice() }
            delay(SETTLE_MILLIS)
            assertEquals(ownerOf(ANA), rig.activeOwner(), "the owner stays until what is being sent has ended")
            busy.complete(Unit)
            running.join()
            signOut.join()

            rig.awaitStatus(QUEUED_STATUS)
            sender.cancelAndJoin()
            assertEquals(0, refusals)
            assertEquals(1, rig.session.hiddenSignOuts)
            assertTrue(rig.signIn(ANA))
            assertEquals(listOf("budget-1"), rig.shownBudgets())
            assertEquals(QUEUED_STATUS, rig.repository.findWrite(OPERATION)?.status)
        }

    @Test
    fun aScheduleChangeRefusedAsReadOnlyStaysQueued() =
        runBlocking {
            val opened = CompletableDeferred<Unit>()
            val files =
                ClosedBudgetFiles {
                    opened.complete(Unit)
                    TandemApiException(READ_ONLY_ERROR, HttpStatus.FORBIDDEN)
                }
            val rig = rigWithScheduleDelete(newDatabase(), files)
            val sender = launch(Dispatchers.Default) { rig.session.schedules.processQueuedScheduleActions() }

            withTimeout(WAIT_MILLIS) { opened.await() }

            rig.awaitStatus(QUEUED_STATUS)
            sender.cancelAndJoin()
        }

    @Test
    fun aChangeThatGetsItsTurnAfterASignOutIsHeld() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
            val busy = CompletableDeferred<Unit>()
            val running = launch(start = CoroutineStart.UNDISPATCHED) { rig.session.apiClient.withExclusiveSession { busy.await() } }
            var sent = false
            val change =
                async(Dispatchers.Default) {
                    assertFailsWith<TandemApiException> { rig.session.sendAsOwner("budget-1") { sent = true } }.errorCode
                }
            delay(SETTLE_MILLIS)

            rig.session.authenticatedDevice = null
            busy.complete(Unit)

            assertEquals(IDENTITY_MISMATCH_ERROR_CODE, change.await())
            assertFalse(sent)
            running.join()
        }

    private suspend fun rigWithScheduleDelete(
        database: TandemDatabase,
        files: ClosedBudgetFiles,
    ): PeopleRig {
        val rig = PeopleRig(database, budgetFiles = files)
        rig.signIn(ANA)
        rig.saveBudget(ownerOf(ANA), withPendingWrite = false)
        database.outboxDao().put(
            pendingTransactionWrite(action = DELETE_ACTION).copy(
                recordType = SCHEDULE_ACTION_RECORD,
                recordId = "schedule-1",
                patchJson = buildJsonObject { put(CACHE_OWNER_FIELD, ownerOf(ANA)) }.toString(),
            ),
        )
        return rig
    }

    private suspend fun PeopleRig.awaitStatus(status: String) =
        withTimeout(WAIT_MILLIS) { while (repository.findWrite(OPERATION)?.status != status) delay(10) }

    private companion object {
        const val OPERATION = "operation-1"
        const val SETTLE_MILLIS = 300L
        const val WAIT_MILLIS = 5_000L
    }
}
