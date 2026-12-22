package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class OpenIdReturnAddressTest {
    private val state = "S".repeat(43)

    @Test
    fun theFakeServerJudgesReturnAddressesAsActualDoes() {
        val accepted =
            listOf(
                "app.tandemforactual://localhost/signin/complete/$state",
                "app.tandemforactual://localhost:8123/signin/$state",
                "http://localhost:49152/$state",
                "http://LOCALHOST:49152/$state",
                "https://localhost/$state",
                "https://budget.example/$state",
            )
        val refused =
            listOf(
                "app.tandemforactual://signin/complete/$state",
                "app.tandemforactual:/signin/complete/$state",
                "app.tandemforactual://LOCALHOST/signin/$state",
                "http://127.0.0.1:49152/$state",
                "http://[::1]:49152/$state",
                "http://a.localhost:49152/$state",
                "https://localhost.example.com/$state",
                "not a url",
            )

        assertEquals(accepted, (accepted + refused).filter { actualAcceptsReturn(it, "budget.example") })
    }

    @Test
    fun browserSignInAsksForAReturnActualAccepts(): Unit =
        runBlocking {
            for (version in listOf("26.11.0", "26.12.0")) {
                val server = FakeActualServer().apply { actualVersion = version }
                val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())

                client.startActualOpenIdSignIn("https://budget.example", "Phone", "challenge", state)

                assertEquals("$OPEN_ID_RETURN/$state", server.openIdReturnUrl)
            }
        }

    @Test
    fun aReturnActualRefusesFailsTheSignIn(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = ActualServerClient(server.http, "https://budget.example")

            val refusal = assertFailsWith<ActualServerException> { client.startOpenId("app.tandemforactual://signin/complete/$state") }

            assertEquals(INVALID_RETURN, refusal.reason)
            assertNull(server.openIdReturnUrl)
        }
}
