package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.regions.us.bank.simplefin.SimpleFin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ApiKeySignInTest {
    private val url = "https://budget.example"

    @Test
    fun anApiKeyOpensItsBudgetsAndBankSyncButNotServerChanges(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { actualVersion = ActualRelease.entries.last().firstVersion }
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())
            assertTrue(client.readActualLoginMethods(url).apiKeys)
            assertTrue(client.signInWithToken(url, "  $API_KEY\n").budgetIds.isNotEmpty())
            val accounts = client.bankProviderAccounts(SimpleFin, "group").accounts!!
            assertEquals("SF-9", accounts.first().id)
            val refused =
                assertFailsWith<TandemApiException> { client.saveSimpleFinToken("group", "token", BankCredentialSource.BUDGET) }
            assertEquals("api_key_not_allowed", refused.errorCode)
            assertTrue(server.secrets.isEmpty())
        }

    @Test
    fun theSignInScreenOffersAKeyOnlyWhenTheServersActualTakesOne(): Unit =
        runBlocking {
            ActualRelease.entries.forEach { release ->
                val server = FakeActualServer().apply { actualVersion = release.firstVersion }
                val methods = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles()).readActualLoginMethods(url)
                assertEquals(release.legacy?.apiKeys != false, methods.apiKeys, release.name)
            }
        }
}
