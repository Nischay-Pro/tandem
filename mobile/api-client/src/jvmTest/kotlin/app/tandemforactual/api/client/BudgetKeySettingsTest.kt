package app.tandemforactual.api.client

import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.OpenedBackup
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Budgets whose key was made with settings saved in its test message, as Actual 27.1 makes them. */
class BudgetKeySettingsTest {
    private val date = "2026-11-21"

    private suspend fun signedIn(
        server: FakeActualServer,
        files: ActualBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { date }).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    private suspend fun TandemApiClient.payees(
        budgetId: String,
        password: String,
    ) = budget(budgetId, password)
        .snapshot(date)
        .records
        .filter { it.type == "payee" }
        .map { it.body["name"] }

    private suspend fun TandemApiClient.openFailure(
        budgetId: String,
        password: String?,
    ) = assertFailsWith<TandemApiException> { budget(budgetId, password) }.errorCode

    @Test
    fun aBudgetWithSavedSettingsOpensReopensAndRestores(): Unit =
        runBlocking {
            for (files in listOf(SealingBudgetFiles(), TempBudgetFiles())) {
                val server = FakeActualServer(keyIterations = NEW_ITERATIONS)
                val client = signedIn(server, files)
                assertEquals("budget_password_required", client.openFailure("locked", null))
                assertEquals("budget_password_incorrect", client.openFailure("locked", "nope"))
                client.createBudgetPayee("locked", "Sealed", "secret")
                assertContentEquals(server.budgetKey.secret, client.budgetSecret("locked"))
                client.budget("locked").closeNow()

                val reopened = signedIn(server, files)
                assertEquals("budget_password_incorrect", reopened.openFailure("locked", "nope"))
                assertTrue(JsonPrimitive("Sealed") in reopened.payees("locked", "secret"))
                assertEquals(1, server.downloads.get(), "the saved copy opens without another download")

                val file = reopened.budgetBackup("locked", "secret", "Locked", null, null)
                val backup = BackupArchive.open(file, null) as OpenedBackup.Contents
                val restored = reopened.restoreBudgetAsNew(backup.database!!, null, "Restored", "secret")
                val registered = Json.parseToJsonElement(server.createdKeys.single()).jsonObject
                assertEquals(JsonPrimitive(server.keyTest), registered["testContent"], "the key keeps the settings it was made with")
                assertTrue(JsonPrimitive("Sealed") in reopened.payees(restored.budgetId, "secret"))
            }
        }

    @Test
    fun aKeyTandemCantReadAsksForAnUpdateInsteadOfBlamingThePassword(): Unit =
        runBlocking {
            val server = FakeActualServer(keyIterations = NEW_ITERATIONS)
            val files = SealingBudgetFiles()
            val good = server.keyTest
            val broken =
                listOf(
                    good.replace("pbkdf2-sha512", "argon2id"),
                    good.replace("$NEW_ITERATIONS", "2000000000"),
                    good.replace("$NEW_ITERATIONS", "1"),
                    "not json",
                )
            for (test in broken) {
                server.keyTest = test
                val client = signedIn(server, files)
                assertEquals(BUDGET_KEY_UNSUPPORTED_ERROR, client.openFailure("locked", "secret"), test)
                assertEquals(BUDGET_KEY_UNSUPPORTED_ERROR, client.openFailure("locked", null), test)
            }
            assertEquals(0, server.downloads.get())

            server.keyTest = good
            assertTrue(signedIn(server, files).payees("locked", "secret").isNotEmpty())
        }

    @Test
    fun strippingTheSettingsNeverOpensOrUploadsWithAWeakerKey(): Unit =
        runBlocking {
            val server = FakeActualServer(keyIterations = NEW_ITERATIONS)
            server.keyTest = server.keyTest.replace(Regex(""","kdf":\{[^}]*\}"""), "")
            assertEquals("budget_password_incorrect", signedIn(server, SealingBudgetFiles()).openFailure("locked", "secret"))
            assertEquals(0, server.downloads.get())
        }

    @Test
    fun aNewKeyOnTheServerLeavesTheOldCopyAndItsUnsentChangesReadable(): Unit =
        runBlocking {
            val files = SealingBudgetFiles()
            val before = FakeActualServer()
            val client = signedIn(before, files)
            client.createBudgetPayee("locked", "Sent", "secret")
            before.failUploads = true
            client.createBudgetPayee("locked", "Unsent", "secret")
            val unsent = client.unsentBudgetChanges("locked", "secret")
            assertTrue(unsent > 0)
            client.budget("locked").closeNow()

            val after = FakeActualServer(budgetPassword = "new secret", keyIterations = NEW_ITERATIONS)
            after.lockedGroupId = "rekeyed"
            after.files = after.files.replace(""""locked"""", """"rekeyed"""")
            after.syncFailure = "file-has-reset"
            val again = signedIn(after, files)
            assertEquals(unsent, again.unsentBudgetChanges("locked", "secret", sendFirst = true))
            val oldCopy = again.budget("locked")
            val failure = assertFailsWith<TandemApiException> { again.call { oldCopy.sync() } }
            assertEquals("file_has_reset", failure.errorCode)

            after.syncFailure = null
            assertEquals("budget_password_incorrect", again.openFailure("rekeyed", "secret"))
            assertTrue(again.payees("rekeyed", "new secret").isNotEmpty())
            assertTrue(JsonPrimitive("Unsent") in again.payees("locked", "secret"))
        }

    private companion object {
        const val NEW_ITERATIONS = 220_000
    }
}
