package app.tandemforactual.api.client

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncRequest
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.regions.global.bank.BankProviders
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ClosedByteChannelException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class ActualServerClientTest {
    @Test
    fun performsActualAccountAndBudgetRequests() =
        runBlocking {
            val engine =
                MockEngine { request ->
                    val path = request.url.encodedPath
                    if (path.startsWith("/actual/sync/") || path.endsWith("/validate")) {
                        assertEquals("session", request.headers["x-actual-token"])
                    }
                    when (path) {
                        "/actual/account/needs-bootstrap" -> {
                            respond("""{"data":{"bootstrapped":true}}""")
                        }

                        "/actual/account/login-methods" -> {
                            respond(
                                """{"methods":[{"method":"password","active":1},
                                   {"method":"openid","active":true,"displayName":"SSO"},{}]}""",
                            )
                        }

                        "/actual/account/login" -> {
                            val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                            if ("openid" in body) {
                                assertTrue("callback" in body)
                                respond("""{"data":{"returnUrl":"https://identity.example/login"}}""")
                            } else {
                                assertTrue("test-password" in body)
                                respond("""{"data":{"token":"session"}}""")
                            }
                        }

                        "/actual/account/validate" -> {
                            respond("""{"status":"ok"}""")
                        }

                        "/actual/sync/list-user-files" -> {
                            respond(
                                """{"data":[{"fileId":"file","groupId":"group","name":"Budget","deleted":0},
                                   {"fileId":"old","deleted":true}]}""",
                            )
                        }

                        "/actual/sync/get-user-file-info" -> {
                            assertEquals("file", request.headers["x-actual-file-id"])
                            respond("""{"data":{"groupId":"group","name":"Budget","encryptMeta":{"iv":"value"}}}""")
                        }

                        "/actual/sync/download-user-file" -> {
                            assertEquals("file", request.headers["x-actual-file-id"])
                            respond(byteArrayOf(1, 2))
                        }

                        "/actual/sync/user-get-key" -> {
                            assertTrue("file" in (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
                            respond("""{"data":{"id":"key","salt":"salt","test":"test"}}""")
                        }

                        "/actual/sync/sync" -> {
                            val sync = SyncProtocol.decodeRequest((request.body as OutgoingContent.ByteArrayContent).bytes())
                            assertEquals("file", sync.fileId)
                            respond(SyncProtocol.encode(SyncResponse(emptyList(), "{}")))
                        }

                        else -> {
                            error("Unexpected request to $path")
                        }
                    }
                }
            HttpClient(engine).use { http ->
                val client = ActualServerClient(http, "https://budget.example/actual/")
                val status = client.status()
                assertTrue(status.bootstrapped)
                assertEquals(
                    listOf(
                        ActualLoginMethod("password", true, null),
                        ActualLoginMethod("openid", true, "SSO"),
                        ActualLoginMethod("password", false, null),
                    ),
                    status.loginMethods,
                )
                assertEquals("https://identity.example/login", client.startOpenId("https://app.example/callback"))
                assertEquals("session", client.signIn("test-password"))
                assertTrue(client.validate())
                val files = client.listFiles()
                assertEquals("group", files.first().groupId)
                assertTrue(files.last().deleted)
                assertEquals("file", client.fileInfo("file").fileId)
                assertContentEquals(byteArrayOf(1, 2), client.download("file"))
                assertEquals(ActualKeyInfo("key", "salt", "test"), client.keyInfo("file"))
                assertEquals("{}", client.sync(SyncRequest(emptyList(), "file", "group", "", "since")).merkle)
            }
        }

    @Test
    fun asksTheActualServerForEachBankProvider() =
        runBlocking {
            val seen = mutableListOf<String>()
            HttpClient(
                MockEngine { request ->
                    assertEquals("file", request.headers["x-actual-file-id"])
                    seen += request.url.encodedPath + " " + (request.body as TextContent).text
                    respond("""{"status":"ok","data":{"transactions":{"all":[]}}}""")
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                client.token = "session"
                for (source in listOf("simpleFin", "pluggyai", "akahu", "enableBanking", "goCardless")) {
                    client.bankTransactions(LinkedAccount("a", "A", source, "P1", "req", "Bank", "2026-11-01"), "file")
                }
            }
            assertEquals(
                listOf(
                    """/simplefin/transactions {"accountId":"P1","startDate":"2026-11-01"}""",
                    """/pluggyai/transactions {"accountId":"P1","startDate":"2026-11-01"}""",
                    """/akahu/transactions {"accountId":"P1","startDate":"2026-11-01"}""",
                    """/enablebanking/transactions {"accountId":"P1","startDate":"2026-11-01","aspspName":"Bank"}""",
                    """/gocardless/transactions {"requisitionId":"req","accountId":"P1","startDate":"2026-11-01","includeBalance":true}""",
                ),
                seen,
            )
        }

    @Test
    fun scopesEveryProvidersStatusAndAccountsToTheBudget() =
        runBlocking {
            val seen = mutableListOf<String>()
            HttpClient(
                MockEngine { request ->
                    seen += request.url.encodedPath + " " + request.headers["x-actual-file-id"]
                    respond("""{"status":"ok","data":{"configured":true,"accounts":[]}}""")
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                client.token = "session"
                for (provider in BankProviders.all) {
                    assertEquals(BankProviderStatus(true, BankCredentialSource.SERVER), client.bankStatus(provider, "file"))
                    client.bankAccounts(provider, "file")
                }
            }
            assertEquals(BankProviders.all.size * 2, seen.size)
            assertTrue(seen.all { it.endsWith(" file") })
        }

    @Test
    fun reportsActualFailuresAndFallsBackToLegacyDiscovery() =
        runBlocking {
            var reply = "{}"
            var status = HttpStatusCode.OK
            HttpClient(
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/account/needs-bootstrap" -> respond("""{"data":{"bootstrapped":false,"loginMethod":"openid"}}""")
                        "/account/login-methods" -> respond("missing", HttpStatusCode.NotFound)
                        else -> respond(reply, status)
                    }
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                assertEquals(ActualServerStatus(false, listOf(ActualLoginMethod("openid", true, null))), client.status())
                assertEquals("unauthorized", assertFailsWith<ActualServerException> { client.listFiles() }.reason)
                assertEquals("invalid-password", assertFailsWith<ActualServerException> { client.signIn("wrong") }.reason)
                assertEquals(
                    "openid-unavailable",
                    assertFailsWith<ActualServerException> { client.startOpenId("https://app.example") }.reason,
                )
                client.token = "session"
                reply = """{"status":"error","reason":"file-has-reset"}"""
                status = HttpStatusCode.Conflict
                assertEquals("file-has-reset", assertFailsWith<ActualServerException> { client.listFiles() }.reason)
                reply = """{"data":[{}]}"""
                status = HttpStatusCode.OK
                assertEquals("invalid-response", assertFailsWith<ActualServerException> { client.listFiles() }.reason)
                reply = "not a JSON response"
                status = HttpStatusCode.OK
                assertEquals("invalid-response", assertFailsWith<ActualServerException> { client.listFiles() }.reason)
                reply = "file-has-reset"
                status = HttpStatusCode.Conflict
                assertEquals(
                    "file-has-reset",
                    assertFailsWith<ActualServerException> { client.sync(SyncRequest(emptyList(), "f", "g", "", "")) }.reason,
                )
                reply = "{}"
                for ((code, reason) in listOf(
                    HttpStatusCode.Forbidden to "unauthorized",
                    HttpStatusCode.NotFound to "not-found",
                    HttpStatusCode.BadGateway to "server-unavailable",
                    HttpStatusCode.ServiceUnavailable to "server-unavailable",
                    HttpStatusCode.TooManyRequests to "rate-limited",
                    HttpStatusCode.BadRequest to "network-failure",
                )) {
                    status = code
                    assertEquals(reason, assertFailsWith<ActualServerException> { client.download("file") }.reason)
                }
            }
        }

    @Test
    fun validateReturnsFalseForUnauthorizedHttpStatus() =
        runBlocking {
            withValidationClient("""{"status":"error","reason":"unauthorized"}""", HttpStatusCode.Unauthorized) {
                assertFalse(it.validate())
            }
        }

    @Test
    fun validateReturnsFalseForUnauthorizedSuccessBody() =
        runBlocking {
            withValidationClient("""{"status":"error","reason":"unauthorized"}""", HttpStatusCode.OK) {
                assertFalse(it.validate())
            }
        }

    @Test
    fun validatePreservesActualFailures() =
        runBlocking {
            withValidationClient("""{"status":"error","reason":"file-has-reset"}""", HttpStatusCode.Conflict) {
                assertEquals("file-has-reset", assertFailsWith<ActualServerException> { it.validate() }.reason)
            }
        }

    @Test
    fun validateReportsUnavailableServerErrors() =
        runBlocking {
            withValidationClient("{}", HttpStatusCode.ServiceUnavailable) { client ->
                val validationError =
                    assertFailsWith<TandemApiException> {
                        callActual("budget.example") { client.validate() }
                    }
                assertEquals("server_unavailable", validationError.errorCode)
                assertEquals(503, validationError.httpStatus)
            }
        }

    @Test
    fun signInRetriesOnceAfterAGatewayFailure() =
        runBlocking {
            val (token, attempts) = signInWith(HttpStatusCode.BadGateway)
            assertEquals("session", token)
            assertEquals(2, attempts)
        }

    @Test
    fun signInRetriesOnceAfterADroppedConnection() =
        runBlocking {
            val (token, attempts) = signInWith(IOException("connection reset"))
            assertEquals("session", token)
            assertEquals(2, attempts)
        }

    @Test
    fun signInReportsAServerThatStaysUnavailable() =
        runBlocking {
            var attempts = 0
            HttpClient(
                MockEngine {
                    attempts++
                    respond("", HttpStatusCode.ServiceUnavailable)
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                assertEquals("server-unavailable", assertFailsWith<ActualServerException> { client.signIn("test") }.reason)
            }
            assertEquals(2, attempts)
        }

    @Test
    fun signInDoesNotRetryAWrongPassword() =
        runBlocking {
            var attempts = 0
            val reply = """{"status":"error","reason":"invalid-password"}"""
            HttpClient(
                MockEngine {
                    attempts++
                    respond(reply, HttpStatusCode.BadRequest)
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                assertEquals("invalid-password", assertFailsWith<ActualServerException> { client.signIn("wrong") }.reason)
            }
            assertEquals(1, attempts)
        }

    @Test
    fun signInDoesNotRetryTimeouts() =
        runBlocking {
            listOf(ConnectTimeoutException("slow"), SocketTimeoutException("slow")).forEach { timeout ->
                var attempts = 0
                HttpClient(
                    MockEngine {
                        attempts++
                        throw timeout
                    },
                ).use { http ->
                    val client = ActualServerClient(http, "https://budget.example")
                    assertFailsWith<IOException> { client.signIn("test") }
                }
                assertEquals(1, attempts)
            }
        }

    private suspend fun signInWith(firstFailure: Any): Pair<String, Int> {
        var attempts = 0
        val engine =
            MockEngine {
                attempts++
                when {
                    attempts > 1 -> respond("""{"data":{"token":"session"}}""")
                    firstFailure is IOException -> throw firstFailure
                    else -> respond("<html>Bad Gateway</html>", firstFailure as HttpStatusCode)
                }
            }
        val token = HttpClient(engine).use { ActualServerClient(it, "https://budget.example").signIn("test") }
        return token to attempts
    }

    private suspend fun withValidationClient(
        reply: String,
        status: HttpStatusCode,
        block: suspend (ActualServerClient) -> Unit,
    ) {
        HttpClient(MockEngine { respond(reply, status) }).use { http ->
            val client = ActualServerClient(http, "https://budget.example")
            client.token = "session"
            block(client)
        }
    }

    @Test
    fun cancellationOfOptionalLoginMethodsRequestPropagates(): Unit =
        runBlocking {
            HttpClient(
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/account/needs-bootstrap" -> respond("""{"data":{"bootstrapped":true}}""")
                        "/account/login-methods" -> throw CancellationException("cancelled")
                        else -> error("Unexpected request to ${request.url.encodedPath}")
                    }
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                assertFailsWith<CancellationException> { client.status() }
            }
        }

    @Test
    fun cancellationWhileReadingAnErrorResponseBodyPropagates(): Unit =
        runBlocking {
            val body = ByteChannel()
            body.cancel(CancellationException("cancelled"))
            HttpClient(MockEngine { respond(body, HttpStatusCode.ServiceUnavailable) }).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                client.token = "session"

                assertFailsWith<CancellationException> { client.download("file") }
                assertFailsWith<CancellationException> {
                    client.failure(503) { throw CancellationException("cancelled while reading") }
                }
                assertFailsWith<CancellationException> {
                    client.failure(503) { throw ClosedByteChannelException(CancellationException("cancelled while reading")) }
                }
            }
        }

    @Test
    fun unreadableErrorResponseBodyFallsBackToTheStatusReason(): Unit =
        runBlocking {
            HttpClient(MockEngine { respond("unused") }).use { http ->
                val client = ActualServerClient(http, "https://budget.example")

                val failure = client.failure(503) { throw IOException("response body could not be read") }
                val closedChannelFailure =
                    client.failure(503) {
                        throw ClosedByteChannelException(IOException("response body could not be read"))
                    }

                assertEquals("server-unavailable", failure.reason)
                assertEquals(503, failure.httpStatus)
                assertEquals("server-unavailable", closedChannelFailure.reason)
                assertEquals(503, closedChannelFailure.httpStatus)
            }
        }

    @Test
    fun doesNotHideLoginMethodDiscoveryServerFailuresAsLegacyFallback(): Unit =
        runBlocking {
            HttpClient(
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/account/needs-bootstrap" -> {
                            respond("""{"data":{"bootstrapped":true}}""")
                        }

                        "/account/login-methods" -> {
                            respond(
                                """{"status":"error","reason":"server-unavailable"}""",
                                HttpStatusCode.ServiceUnavailable,
                            )
                        }

                        else -> {
                            error("Unexpected request to ${request.url.encodedPath}")
                        }
                    }
                },
            ).use { http ->
                val client = ActualServerClient(http, "https://budget.example")
                val failure = assertFailsWith<ActualServerException> { client.status() }

                assertEquals("server-unavailable", failure.reason)
                assertEquals(HttpStatusCode.ServiceUnavailable.value, failure.httpStatus)
            }
        }
}
