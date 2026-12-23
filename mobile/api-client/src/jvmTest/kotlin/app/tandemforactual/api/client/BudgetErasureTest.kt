package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createPayee
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.Timeout

class BudgetErasureTest {
    /** A test that hangs fails here, with where it's stuck, instead of holding up the whole run. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    private suspend fun signedIn() =
        TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun TandemApiClient.addPayee(name: String) = edit("group") { it.createPayee(name) }

    private fun saved(): List<String> {
        val names = files.directory.list()
        return names.orEmpty().toList()
    }

    private fun eraseAll() = saved().all { files.directory.resolve(it).delete() }

    @Test
    fun nothingOpenedBeforeAnEraseCanBeUsedOrDownloadedAgain(): Unit =
        runBlocking {
            val app = signedIn()
            val background = signedIn()
            app.addPayee("App")
            val stillOpen = background.budget("group")

            assertTrue(app.eraseBudgetFiles(::eraseAll))

            assertFailsWith<ActualServerException> { stillOpen.unsentChanges() }
            assertFails { background.addPayee("Too late") }
            background.closeBudgets()
            assertEquals("sign_in_required", assertFailsWith<TandemApiException> { background.budget("group") }.errorCode)
            assertEquals(emptyList(), saved())

            app.signInWithPassword("https://budget.example", "test", "Phone")
            app.addPayee("After signing in again")
            assertTrue(saved().isNotEmpty())
            background.close()
        }

    @Test
    fun aStrayCopyIsSafeToDeleteOnceEverythingWasSent(): Unit =
        runBlocking {
            val phone = signedIn()
            phone.addPayee("Sent")
            phone.budget("group").closeNow()
            assertFalse(TandemApiClient(budgetFiles = files).strayCopyMayHoldChanges("group"))
            forgetConfirmations()
            assertFalse(TandemApiClient(budgetFiles = files).strayCopyMayHoldChanges("group"))

            val again = signedIn()
            server.failUploads = true
            again.addPayee("Waiting")
            again.budget("group").closeNow()
            forgetConfirmations()
            assertTrue(TandemApiClient(budgetFiles = files).strayCopyMayHoldChanges("group"))
        }

    /** Leaves the copy as a version that didn't keep confirmations saved it. */
    private fun forgetConfirmations() =
        checkNotNull(files.open("group")).run {
            execute("UPDATE tandem_direct_sync SET confirmed = NULL")
            close()
        }
}
