package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SetAsideCopy
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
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

    private fun signedOut() = TandemApiClient(budgetFiles = files)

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
            assertTrue(arrived > 1)
            assertEquals(1, phone.unsent())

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
            assertTrue(signedOut().deviceCopyChanges("group", null).exact)
            checkNotNull(files.open("group")).apply { execute("ALTER TABLE tandem_direct_sync DROP COLUMN confirmed") }.close()

            assertFalse(signedOut().deviceCopyChanges("group", null).exact)
            assertTrue(signedOut().unsent() >= waiting)
            val updated = signedIn()
            assertTrue(updated.unsent() >= waiting)
            assertFalse(updated.deviceCopyChanges("group", null).exact)
            updated.budget("group").closeNow()

            val restarted = signedIn()
            assertTrue(restarted.unsent() >= waiting)
            assertEquals(0, restarted.unsentBudgetChanges("group", null, sendFirst = true))
            assertTrue(restarted.deviceCopyChanges("group", null).exact)
        }

    @Test
    fun aClosedCopyIsCountedWithoutASignInOrTheServer(): Unit =
        runBlocking {
            val phone = signedIn()
            val waiting = phone.leaveOneWaiting()
            assertEquals(DeviceCopyChanges(waiting, exact = true), phone.deviceCopyChanges("group", null))
            phone.budget("group").closeNow()

            assertEquals(DeviceCopyChanges(waiting, exact = true), signedOut().deviceCopyChanges("group", null))
        }

    @Test
    fun queuedEditsTheCopyNeverAppliedAreNamed(): Unit =
        runBlocking {
            val queued = setOf("applied", "waiting")
            assertEquals(queued, signedOut().deviceCopyChanges("group", null, queued).notApplied)
            files.install("group", ByteArray(0)).close()
            assertEquals(queued, signedOut().deviceCopyChanges("group", null, queued).notApplied)
            files.directory.resolve("group.sqlite").delete()

            val phone = signedIn()
            server.failUploads = true
            phone.edit("group", once = createdId("applied")) { it.createPayee("Bakery") }
            assertEquals(DeviceCopyChanges(1, true, setOf("waiting")), phone.deviceCopyChanges("group", null, queued))
            phone.budget("group").closeNow()
            val restarted = signedIn()
            assertEquals(DeviceCopyChanges(1, true, setOf("waiting")), restarted.deviceCopyChanges("group", null, queued))

            server.failUploads = false
            assertEquals(0, restarted.unsentBudgetChanges("group", null, sendFirst = true))
        }

    @Test
    fun noCopyAndAnUnfinishedDownloadHoldNothing(): Unit =
        runBlocking {
            val nothing = DeviceCopyChanges(0, exact = true)
            assertEquals(nothing, signedOut().deviceCopyChanges("group", null))
            assertEquals(nothing, TandemApiClient().deviceCopyChanges("group", null))
            files.install("group", ByteArray(0)).close()
            assertEquals(nothing, signedOut().deviceCopyChanges("group", null))
        }

    @Test
    fun aDamagedCopyIsNeverCountedAsHoldingNothing(): Unit =
        runBlocking {
            files.directory.resolve("group.sqlite").writeBytes(ByteArray(4_096) { 1 })
            val client = signedOut()
            assertFails { client.deviceCopyChanges("group", null) }
        }

    @Test
    fun aCopyThatLostItsOwnIdCantTell(): Unit =
        runBlocking {
            val phone = signedIn()
            phone.leaveOneWaiting()
            phone.budget("group").closeNow()
            checkNotNull(files.open("group")).apply { execute("DELETE FROM messages_clock") }.close()
            assertFailsWith<TandemApiException> { signedOut().deviceCopyChanges("group", null) }
        }

    @Test
    fun aSealedCopyIsCountedOnlyWithItsPassword(): Unit =
        runBlocking {
            val sealed = SealingBudgetFiles()
            val phone = TandemApiClient(http = server.http, budgetFiles = sealed, today = { "2026-11-21" })
            phone.signInWithPassword("https://budget.example", "test", "Phone")
            phone.createBudgetPayee("locked", "Sent", "secret")
            server.failUploads = true
            phone.createBudgetPayee("locked", "Waiting", "secret")
            val waiting = phone.deviceCopyChanges("locked", null)
            assertTrue(waiting.count > 0)
            phone.budget("locked").closeNow()

            val restarted = TandemApiClient(budgetFiles = sealed)
            val locked = assertFailsWith<TandemApiException> { restarted.deviceCopyChanges("locked", null) }
            assertEquals("budget_password_required", locked.errorCode)
            assertEquals(waiting, restarted.deviceCopyChanges("locked", "secret"))
        }

    @Test
    fun aCopySetAsideMayHoldChangesOnlyWhenSomeWereNeverSent(): Unit =
        runBlocking {
            assertFalse(signedOut().setAsideCopyMayHoldChanges("group"))
            assertFalse(TandemApiClient().setAsideCopyMayHoldChanges("group"))
            val phone = signedIn()
            phone.addPayee("Sent earlier")
            phone.retireBudget("group")
            assertFalse(phone.setAsideCopyMayHoldChanges("group"))

            for (old in files.directory.listFiles().orEmpty()) if ("-reset-" in old.name) old.delete()
            phone.leaveOneWaiting()
            phone.retireBudget("group")
            assertTrue(signedOut().setAsideCopyMayHoldChanges("group"))
        }

    @Test
    fun anEncryptedCopySetAsideIsReadOnlyWithTheSameKey(): Unit =
        runBlocking {
            val sealed = SealingBudgetFiles()
            val withSetAside =
                object : ActualBudgetFiles by sealed {
                    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> {
                        val copy = SetAsideCopy(sealed.sealedKeyInfo(budgetId)) { sealed.openSealed(budgetId, it!!)!! }
                        return listOf(copy)
                    }
                }
            val phone = TandemApiClient(http = server.http, budgetFiles = withSetAside, today = { "2026-11-21" })
            phone.signInWithPassword("https://budget.example", "test", "Phone")
            phone.createBudgetPayee("locked", "Sent", "secret")

            assertFalse(phone.setAsideCopyMayHoldChanges("locked"))
            assertTrue(TandemApiClient(budgetFiles = withSetAside).setAsideCopyMayHoldChanges("locked"))
        }
}
