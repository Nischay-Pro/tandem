package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

class ServerBudgetEncryptionTest {
    @Test
    fun theServerSaysHowItEncryptsTheBudgetNow(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            assertEquals("sign_in_required", assertFailsWith<TandemApiException> { client.serverEncryption("group") }.errorCode)
            client.signInWithPassword("https://budget.example", "test", "Phone")

            assertEquals(ServerBudgetEncryption.OFF, client.serverEncryption("group"))
            assertEquals(ServerBudgetEncryption.OTHER_KEY, client.serverEncryption("locked"))

            client.budget("locked", "secret")
            assertEquals(ServerBudgetEncryption.THIS_KEY, client.serverEncryption("locked"))

            server.files = server.files.replace("\"encryptKeyId\":\"key\"", "\"encryptKeyId\":\"newer\"")
            assertEquals(ServerBudgetEncryption.OTHER_KEY, client.serverEncryption("locked"))

            server.files = server.files.replace(",\"encryptKeyId\":\"newer\"", "")
            assertEquals(ServerBudgetEncryption.OFF, client.serverEncryption("locked"))
        }
}
