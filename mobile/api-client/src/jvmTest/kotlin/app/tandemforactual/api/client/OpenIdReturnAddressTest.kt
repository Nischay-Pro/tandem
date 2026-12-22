package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** The answers below are what real 26.11.0, 26.12.0 and pre-release 27.1 servers gave. */
class OpenIdReturnAddressTest {
    private val url = "https://budget.example"
    private val state = "S".repeat(43)
    private val listener = "http://localhost:49152/$state"

    private val acceptedByAll = listOf(listener, "http://localhost/$state", "$url/$state", "actualbudget://localhost/$state")
    private val acceptedThrough2612 =
        listOf(
            "https://localhost:49152/$state",
            "app.tandemforactual://localhost/signin/complete/$state",
            "$url:8443/$state",
        )
    private val refusedByAll =
        listOf(
            "app.tandemforactual://signin/complete/$state",
            "app.tandemforactual://LOCALHOST/signin/$state",
            "http://127.0.0.1:49152/$state",
            "http://[::1]:49152/$state",
            "http://a.localhost:49152/$state",
            "https://localhost.example.com/$state",
            "not a url",
        )

    @Test
    fun theFakeServerJudgesReturnAddressesAsEachActualVersionDoes() {
        val asked = acceptedByAll + acceptedThrough2612 + refusedByAll

        for (version in listOf("26.11.0", "26.12.0")) {
            assertEquals(acceptedByAll + acceptedThrough2612, asked.filter { actualAcceptsReturn(version, it, url) }, version)
        }
        assertEquals(acceptedByAll, asked.filter { actualAcceptsReturn("27.1.0", it, url) })
    }

    @Test
    fun everyVersionTakesTheAddressTandemListensOn(): Unit =
        runBlocking {
            for (version in listOf("26.11.0", "26.12.0", "27.1.0")) {
                val server = FakeActualServer().apply { actualVersion = version }
                val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())

                client.startActualOpenIdSignIn(url, "Phone", "challenge", listener)

                assertEquals(listener, server.openIdReturnUrl, version)
            }
        }

    @Test
    fun aRefusedReturnAddressFailsTheSignInTheSameWayOnEveryVersion(): Unit =
        runBlocking {
            assertEquals("invalid_return_url", refusalFrom("26.12.0", "app.tandemforactual://signin/complete/$state"))
            assertEquals("invalid_return_url", refusalFrom("27.1.0", "app.tandemforactual://localhost/signin/complete/$state"))
        }

    private suspend fun refusalFrom(
        version: String,
        returnUrl: String,
    ): String {
        val server = FakeActualServer().apply { actualVersion = version }
        val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())
        val refusal = assertFailsWith<TandemApiException> { client.startActualOpenIdSignIn(url, "Phone", "challenge", returnUrl) }
        assertNull(server.openIdReturnUrl)
        return refusal.errorCode
    }
}
