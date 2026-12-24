package app.tandemforactual.api.client

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.actual.ProtocolException
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncRequest
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.regions.global.bank.BankProviders
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ClosedByteChannelException
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.write

class ActualServerClientTest {
    @Test
    fun performsActualAccountAndBudgetRequests() =
        runBlocking {
            val engine = MockEngine { request -> accountAndBudgetResponse(request) }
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
                assertEquals("https://identity.example/login", client.startOpenId("http://localhost:49152/state"))
                assertEquals("session", client.signIn("test-password"))
                assertTrue(client.validate())
                val files = client.listFiles()
                assertEquals("group", files.first().groupId)
                assertTrue(files.last().deleted)
                assertEquals("file", client.fileInfo("file").fileId)
                val downloaded = File.createTempFile("download", ".zip")
                client.download("file", downloaded.path)
                assertContentEquals(byteArrayOf(1, 2), downloaded.readBytes())
                downloaded.delete()
                assertEquals(ActualKeyInfo("key", "salt", "test"), client.keyInfo("file"))
                assertEquals("{}", client.sync(SyncRequest(emptyList(), "file", "group", "", "since")).merkle)
            }
        }

    private fun replyFiles() =
        SystemFileSystem
            .list(SystemTemporaryDirectory)
            .map { it.name }
            .filter { it.startsWith(SYNC_REPLY_PREFIX) }
            .toSet()

    @Test
    fun aSyncReplyAKilledProcessLeftBehindIsSweptAway() {
        val left = Path(SystemTemporaryDirectory, "${SYNC_REPLY_PREFIX}left-behind")
        SystemFileSystem.sink(left).buffered().use { it.write(byteArrayOf(1)) }

        sweepSyncReplies()

        assertFalse(SystemFileSystem.exists(left))
        assertTrue(replyFiles().isEmpty())
        newSyncReplyPath()
    }

    @Test
    fun aSyncReplyIsKeptInAFileUntilItIsReleased() =
        runBlocking {
            val body = SyncProtocol.encode(SyncResponse(emptyList(), """{"hash":7}"""))
            HttpClient(MockEngine { respond(body) }).use { http ->
                val client = ActualServerClient(http, "https://budget.example").also { it.token = "session" }
                val before = replyFiles()

                val response = client.sync(SyncRequest(emptyList(), "file", "group", "", "since"))

                assertEquals("""{"hash":7}""", response.merkle)
                assertEquals(1, (replyFiles() - before).size)
                response.release()
                assertEquals(before, replyFiles())
            }
        }

    @Test
    fun aSyncReplyThatCannotBeReadLeavesNoFile() =
        runBlocking {
            HttpClient(MockEngine { respond(byteArrayOf(0x0B)) }).use { http ->
                val client = ActualServerClient(http, "https://budget.example").also { it.token = "session" }
                val before = replyFiles()

                assertFailsWith<ProtocolException> { client.sync(SyncRequest(emptyList(), "file", "group", "", "since")) }

                assertEquals(before, replyFiles())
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
    fun reportsActualFailures() =
        runBlocking {
            var reply = "{}"
            var status = HttpStatusCode.OK
            HttpClient(
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/account/needs-bootstrap" -> respond("""{"data":{"bootstrapped":false,"loginMethod":"openid"}}""")
                        "/account/login-methods" -> respond("""{"methods":[{"method":"openid","active":1}]}""")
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
                    assertEquals(
                        reason,
                        assertFailsWith<ActualServerException> {
                            client.download("file", tempArchive())
                        }.reason,
                    )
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

                assertFailsWith<CancellationException> { client.download("file", tempArchive()) }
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
                assertEquals("server-unavailable", client.failure(503) { throw IllegalStateException("body already read") }.reason)
            }
        }

    @Test
    fun reportsLoginMethodDiscoveryServerFailures(): Unit =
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

private fun tempArchive(): String = File.createTempFile("download", ".zip").also { it.deleteOnExit() }.path

private fun MockRequestHandleScope.accountAndBudgetResponse(request: HttpRequestData): HttpResponseData {
    val path = request.url.encodedPath
    if (path.startsWith("/actual/sync/") || path.endsWith("/validate")) {
        assertEquals("session", request.headers["x-actual-token"])
    }
    return if (path.startsWith("/actual/account/")) accountResponse(path, request) else syncResponse(path, request)
}

private fun MockRequestHandleScope.accountResponse(
    path: String,
    request: HttpRequestData,
): HttpResponseData =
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
                assertEquals("http://localhost:49152/state", returnUrlIn(body))
                respond("""{"data":{"returnUrl":"https://identity.example/login"}}""")
            } else {
                assertTrue("test-password" in body)
                respond("""{"data":{"token":"session"}}""")
            }
        }

        "/actual/account/validate" -> {
            respond("""{"status":"ok"}""")
        }

        else -> {
            error("Unexpected request to $path")
        }
    }

private fun MockRequestHandleScope.syncResponse(
    path: String,
    request: HttpRequestData,
): HttpResponseData =
    when (path) {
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
