package app.tandemforactual.api.client

import app.tandemforactual.data.database.ActualBudgetFiles
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BudgetUnlockTest {
    private val server = FakeActualServer()

    private suspend fun signedIn(files: ActualBudgetFiles) =
        TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun TandemApiClient.openFailure(password: String?) =
        assertFailsWith<TandemApiException> { budget("locked", password) }.errorCode

    @Test
    fun anOpenBudgetStillChecksThePasswordItsGiven(): Unit =
        runBlocking {
            val client = signedIn(SealingBudgetFiles())
            val open = client.budget("locked", "secret")
            assertEquals("budget_password_incorrect", client.openFailure("nope"))
            assertFailsWith<TandemApiException> { client.createBudgetPayee("locked", "Never", "nope") }
            assertEquals(false, client.opensDeviceCopy("locked", "nope"))
            assertEquals(open, client.budget("locked", "secret"))
            assertEquals(open, client.budget("locked"), "a wrong password doesn't replace the one that was checked")
        }

    @Test
    fun aPasswordIsCheckedAgainstTheDeviceCopyWithoutTheServer(): Unit =
        runBlocking {
            for (files in listOf(SealingBudgetFiles(), TempBudgetFiles())) {
                signedIn(files).apply { budget("locked", "secret") }.budget("locked").closeNow()
                signedIn(files).budget("group").closeNow()
                val copy = files.copyOfLocked()
                val offline = TandemApiClient(http = server.http, budgetFiles = files)

                assertEquals(false, offline.opensDeviceCopy("locked", "nope"))
                assertContentEquals(copy, files.copyOfLocked())
                assertEquals(true, offline.opensDeviceCopy("locked", "secret"))
                assertNull(offline.opensDeviceCopy("group", "secret"))
                assertNull(offline.opensDeviceCopy("missing", "secret"))
            }
            assertNull(TandemApiClient().opensDeviceCopy("locked", "secret"))
        }

    @Test
    fun aPasswordCanBeCheckedAgainstTheServersKey(): Unit =
        runBlocking {
            val client = signedIn(TempBudgetFiles())
            assertEquals(false, client.opensServerCopy("locked", "nope"))
            assertEquals(true, client.opensServerCopy("locked", "secret"))
            assertNull(client.opensServerCopy("group", "secret"), "it isn't encrypted")
            assertNull(client.opensServerCopy("missing", "secret"))
            assertEquals(0, server.downloads.get())
            server.unreachableHosts += "budget.example"
            val offline = assertFailsWith<TandemApiException> { client.opensServerCopy("locked", "secret") }
            assertEquals("address_unreachable", offline.errorCode)
        }

    @Test
    fun aKeyTandemCantReadIsNotCalledAWrongPassword(): Unit =
        runBlocking {
            val files = TempBudgetFiles()
            val budget = signedIn(files).budget("locked", "secret")
            budget.db.execute("UPDATE tandem_prefs SET value = 'broken' WHERE id = 'keyTest'")
            budget.closeNow()

            val error = assertFailsWith<TandemApiException> { signedIn(files).opensDeviceCopy("locked", "secret") }

            assertEquals(BUDGET_KEY_UNSUPPORTED_ERROR, error.errorCode)
        }

    @Test
    fun lockingClosesTheCopyAndForgetsItsKeyAndPassword(): Unit =
        runBlocking {
            val client = signedIn(SealingBudgetFiles())
            val open = client.budget("locked", "secret")
            client.lockBudget("locked") { false }
            assertNotNull(client.budgetSecret("locked"), "it was unlocked again meanwhile")

            client.lockBudget("locked") { true }

            assertNull(client.budgetSecret("locked"))
            assertFalse("locked" in client.budgetsOpenWithKey.value)
            assertFailsWith<Exception> { open.unsentChanges() }
            assertEquals("budget_password_required", client.openFailure(null))
            assertEquals("budget_password_incorrect", client.openFailure("nope"))
            assertTrue(client.budget("locked", "secret") !== open)
        }

    private fun ActualBudgetFiles.copyOfLocked(): ByteArray =
        when (this) {
            is SealingBudgetFiles -> directory.resolve("locked.sealed")
            else -> (this as TempBudgetFiles).directory.resolve("locked.sqlite")
        }.readBytes()
}
