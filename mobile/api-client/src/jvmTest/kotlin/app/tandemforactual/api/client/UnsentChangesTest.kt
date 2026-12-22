package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class UnsentChangesTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()
    private var reason: ReadOnlyReason? = null

    private suspend fun signedIn() =
        TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }, writeLock = WriteLock { reason }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun TandemApiClient.unsent() = unsentBudgetChanges("group", null)

    private suspend fun TandemApiClient.addPayee(name: String) = edit("group") { it.createPayee(name) }

    /** Saves a payee Actual accepts, then one it never gets, and returns how many changes the second one left waiting. */
    private suspend fun TandemApiClient.leaveOneWaiting(): Int {
        addPayee("Sent")
        assertEquals(0, unsent())
        this@UnsentChangesTest.server.failUploads = true
        addPayee("Waiting")
        this@UnsentChangesTest.server.failUploads = false
        return unsent().also { assertTrue(it > 0) }
    }

    @Test
    fun aReadOnlySyncLeavesWaitingChangesUnsentUntilTheyAreSent(): Unit =
        runBlocking {
            val phone = signedIn()
            val waiting = phone.leaveOneWaiting()
            val tablet = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            tablet.signInWithPassword("https://budget.example", "test", "Tablet")
            tablet.addPayee("From the tablet")

            reason = ReadOnlyReason.LOCKED
            phone.budget("group").sync()
            assertEquals(waiting, phone.unsent())
            phone.budget("group").closeNow()

            val restarted = signedIn()
            assertEquals(waiting, restarted.unsent())
            reason = null
            assertEquals(waiting, restarted.unsent())
            assertEquals(0, restarted.unsentBudgetChanges("group", null, sendFirst = true))
        }

    @Test
    fun aReadOnlySyncKeepsSentChangesSent(): Unit =
        runBlocking {
            val phone = signedIn()
            phone.addPayee("Sent")
            reason = ReadOnlyReason.LOCKED
            phone.budget("group").sync()
            assertEquals(0, phone.unsent())
        }

    @Test
    fun aLostReplyKeepsChangesUnsentUntilTheNextSyncConfirmsThem(): Unit =
        runBlocking {
            val phone = signedIn()
            phone.addPayee("Sent")
            val before = server.messages.size
            server.loseUploadReplies = true
            phone.addPayee("Reply lost")
            val arrived = server.messages.size - before
            assertTrue(arrived > 0)
            assertEquals(arrived, phone.unsent())

            server.loseUploadReplies = false
            assertEquals(0, phone.unsentBudgetChanges("group", null, sendFirst = true))
            assertEquals(before + arrived, server.messages.size)
        }

    @Test
    fun aCopySavedBeforeConfirmedChangesWereKeptCountsItsOwnAsUnsentUntilASync(): Unit =
        runBlocking {
            val before = signedIn()
            val waiting = before.leaveOneWaiting()
            reason = ReadOnlyReason.LOCKED
            before.budget("group").sync()
            reason = null
            before.budget("group").closeNow()
            checkNotNull(files.open("group")).apply { execute("ALTER TABLE tandem_direct_sync DROP COLUMN confirmed") }.close()

            val updated = signedIn()
            assertTrue(updated.unsent() >= waiting)
            assertFalse(updated.unsentChangesAreExact("group", null))
            updated.budget("group").closeNow()

            val restarted = signedIn()
            assertTrue(restarted.unsent() >= waiting)
            assertEquals(0, restarted.unsentBudgetChanges("group", null, sendFirst = true))
            assertTrue(restarted.unsentChangesAreExact("group", null))
        }
}
