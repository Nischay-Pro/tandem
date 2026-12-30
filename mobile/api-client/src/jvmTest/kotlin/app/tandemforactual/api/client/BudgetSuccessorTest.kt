package app.tandemforactual.api.client

import app.tandemforactual.data.database.ActualBudgetFiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class BudgetSuccessorTest {
    @Test
    fun aResetBudgetIsFoundUnderItsNewSyncGroup(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            assertNull(client.successorOf("group"))
            client.budget("group")
            assertNull(client.successorOf("group"))

            server.files = server.files.replace(""""groupId":"group"""", """"groupId":"reset","encryptKeyId":"key"""")
            val found = BudgetCatalogItem("reset", "Direct", true)
            assertEquals(found, client.successorOf("group"))
            client.budget("group").closeNow()
            assertEquals(found, signedIn(server, files).successorOf("group"))

            server.files = server.files.replace(""""groupId":"reset",""", "")
            assertNull(signedIn(server, files).successorOf("group"))
        }

    @Test
    fun anEncryptedCopyThatIsClosedCantSayWhichFileItHolds(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = SealingBudgetFiles()
            val client = signedIn(server, files)
            client.budget("locked", "secret")
            client.budget("locked", "secret").closeNow()

            assertNull(signedIn(server, files).successorOf("locked"))
        }

    private suspend fun signedIn(
        server: FakeActualServer,
        files: ActualBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
        .also { it.signInWithPassword("https://budget.example", "test", "Phone") }
}
