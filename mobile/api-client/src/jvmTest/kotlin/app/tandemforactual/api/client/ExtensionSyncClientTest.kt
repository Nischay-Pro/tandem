package app.tandemforactual.api.client

import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.planning.PlanningStartOverRefusal
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ExtensionSyncClientTest {
    private val json = headersOf("Content-Type", "application/json")

    @Test
    fun speaksTheExtensionSyncContract(): Unit =
        runBlocking {
            val seen = mutableListOf<String>()
            var keyStored = false
            val sent = mutableListOf<String>()
            val http =
                HttpClient(
                    MockEngine { request ->
                        seen +=
                            "${request.method.value} ${request.url.encodedPath}${request.url.encodedQuery.takeIf {
                                it.isNotEmpty()
                            }?.let { "?$it" }.orEmpty()} ${request.headers["x-actual-token"]}"
                        val body = (request.body as? TextContent)?.text.orEmpty()
                        when {
                            request.url.encodedPath.endsWith("/key") && request.method == HttpMethod.Get -> {
                                if (keyStored) {
                                    respond("""{"keyId":"k","wrappedKey":"AQI=","wrapSalt":"Aw==","keyCheck":"BA=="}""", headers = json)
                                } else {
                                    respond("", HttpStatusCode.NotFound)
                                }
                            }

                            request.url.encodedPath.endsWith("/key") -> {
                                if ("\"expectedKeyId\":null" in body && !keyStored) {
                                    keyStored = true
                                    respond("""{"status":"stored"}""", headers = json)
                                } else {
                                    respond("""{"error":{"code":"key_conflict","message":"x"}}""", HttpStatusCode.Conflict, json)
                                }
                            }

                            request.url.encodedPath.endsWith("/messages") && request.method == HttpMethod.Get -> {
                                respond(
                                    """{"messages":[{"timestamp":"t1","cell":"c1","iv":"AQ==","ciphertext":"Ag==","seq":7}],"cursor":7,"hasMore":true,"hash":-5}""",
                                    headers = json,
                                )
                            }

                            request.url.encodedPath.endsWith("/messages") && "\"cell\":\"full\"" in body -> {
                                respond(
                                    """{"error":{"code":"quota_exceeded","message":"x"}}""",
                                    HttpStatusCode.PayloadTooLarge,
                                    json,
                                )
                            }

                            request.url.encodedPath.endsWith("/messages") -> {
                                sent += body
                                respond("""{"stored":1,"hash":3}""", headers = json)
                            }

                            else -> {
                                respond("""{"error":{"code":"budget_forbidden","message":"x"}}""", HttpStatusCode.Forbidden, json)
                            }
                        }
                    },
                )
            var token: String? = "session"
            val client = ExtensionSyncClient({ http }, "https://actual.example/", "b1") { token }
            assertNull(client.key())
            val key = WrappedPlanningKey("k", byteArrayOf(1, 2), byteArrayOf(3), byteArrayOf(4))
            assertTrue(client.putKey(key, null))
            assertFalse(client.putKey(key, null))
            assertEquals(key, client.key())
            val page = client.messages(3)
            assertEquals(7, page.cursor)
            assertTrue(page.hasMore)
            assertEquals(-5, page.hash)
            val received = page.messages.single()
            assertEquals("t1", received.timestamp)
            assertEquals("c1", received.cell)
            assertContentEquals(byteArrayOf(1), received.iv)
            assertContentEquals(byteArrayOf(2), received.ciphertext)
            assertTrue("GET /extension/v1/budgets/b1/messages?after=3&limit=200 session" in seen)
            client.send(listOf(SealedPlanningMessage("t2", "c2", byteArrayOf(1), byteArrayOf(2))))
            assertEquals("""{"messages":[{"timestamp":"t2","cell":"c2","iv":"AQ==","ciphertext":"Ag=="}]}""", sent.single())
            val full =
                assertFailsWith<ExtensionSyncException> {
                    client.send(listOf(SealedPlanningMessage("t3", "full", byteArrayOf(1), byteArrayOf(2))))
                }
            assertEquals(413, full.status)
            assertEquals("quota_exceeded", full.code)
            assertFalse(client.putKey(key, "other"))
            token = null
            assertEquals("sign_in_required", assertFailsWith<TandemApiException> { client.messages(0) }.errorCode)
        }

    @Test
    fun startsPlanningOverOrSaysTheServerIsTooOld(): Unit =
        runBlocking {
            var answer: Pair<HttpStatusCode, String> = HttpStatusCode.OK to """{"status":"reset"}"""
            val seen = mutableListOf<String>()
            val http =
                HttpClient(
                    MockEngine { request ->
                        seen += "${request.method.value} ${request.url.encodedPath} ${(request.body as? TextContent)?.text}"
                        respond(answer.second, answer.first, json)
                    },
                )
            val client = ExtensionSyncClient({ http }, "https://a", "b1") { "session" }
            val key = WrappedPlanningKey("k2", byteArrayOf(1, 2), byteArrayOf(3), byteArrayOf(4))
            assertNull(client.resetKey(key, "k1"))
            assertEquals(
                """POST /extension/v1/budgets/b1/key/reset {"keyId":"k2","wrappedKey":"AQI=","wrapSalt":"Aw==","keyCheck":"BA==","expectedKeyId":"k1"}""",
                seen.single(),
            )
            answer = HttpStatusCode.Conflict to """{"error":{"code":"key_conflict","message":"x"},"currentKeyId":"k9"}"""
            val refused = checkNotNull(client.resetKey(key, "k1"))
            assertEquals(PlanningStartOverRefusal.CHANGED, refused.reason)
            assertEquals("k9", refused.sharedKeyId)
            answer = HttpStatusCode.Conflict to """{"error":{"code":"key_conflict","message":"x"}}"""
            assertNull(client.resetKey(key, "k1")?.sharedKeyId)
            answer = HttpStatusCode.Conflict to "<html>proxy</html>"
            assertEquals(PlanningStartOverRefusal.CHANGED, client.resetKey(key, "k1")?.reason)
            answer = HttpStatusCode.NotFound to """{"error":{"code":"not_found","message":"x"}}"""
            assertFailsWith<PlanningResetUnsupportedException> { client.resetKey(key, null) }
            answer = HttpStatusCode.NotFound to "<html>proxy</html>"
            assertEquals(404, assertFailsWith<ExtensionSyncException> { client.resetKey(key, null) }.status)
            answer = HttpStatusCode.Forbidden to """{"error":{"code":"budget_forbidden","message":"x"}}"""
            assertEquals("budget_forbidden", assertFailsWith<ExtensionSyncException> { client.resetKey(key, null) }.code)
            val sent = seen.size
            client.dropOtherKeys()
            assertEquals(sent, seen.size)
        }

    @Test
    fun encodesIdsAndReportsUnreachableOrGarbledReplies(): Unit =
        runBlocking {
            val paths = mutableListOf<String>()
            var offline = false
            val http =
                HttpClient(
                    MockEngine { request ->
                        paths += request.url.encodedPath
                        if (offline) throw kotlinx.io.IOException("offline")
                        respond("<html>proxy</html>", HttpStatusCode.Conflict)
                    },
                )
            val client = ExtensionSyncClient({ http }, "https://a", "b/1") { "session" }
            assertEquals(409, assertFailsWith<ExtensionSyncException> { client.messages(0) }.status)
            assertEquals("/extension/v1/budgets/b%2F1/messages", paths.single())
            val garbled =
                HttpClient(
                    MockEngine { request ->
                        if (request.url.encodedPath.endsWith("/key")) {
                            respond("<html>proxy</html>", HttpStatusCode.BadGateway)
                        } else {
                            respond("""{"status":"down"}""", HttpStatusCode.ServiceUnavailable, json)
                        }
                    },
                )
            val behindProxy = ExtensionSyncClient({ garbled }, "https://a", "b") { "session" }
            assertNull(assertFailsWith<ExtensionSyncException> { behindProxy.key() }.code)
            assertNull(assertFailsWith<ExtensionSyncException> { behindProxy.messages(0) }.code)
            offline = true
            assertNull(assertFailsWith<ExtensionSyncException> { client.key() }.status)
        }

    @Test
    fun detectsWhetherTheServerRunsExtensionSync(): Unit =
        runBlocking {
            fun server(
                status: HttpStatusCode,
                body: String,
            ) = HttpClient(MockEngine { respond(body, status, headersOf("Content-Type", "application/json")) })
            val none = ExtensionCapabilities(planningMessages = false, budgetBytes = null, planningKeyReset = false)
            assertEquals(
                ExtensionCapabilities(planningMessages = true, budgetBytes = 2_147_483_648, planningKeyReset = true),
                ExtensionSyncClient.capabilities(
                    server(
                        HttpStatusCode.OK,
                        """{"apiVersion":1,"features":["planning-messages","planning-key-reset"],"budgetQuota":{"messages":500000,"bytes":2147483648}}""",
                    ),
                    "https://a",
                ),
            )
            assertEquals(
                ExtensionCapabilities(planningMessages = true, budgetBytes = null, planningKeyReset = false),
                ExtensionSyncClient.capabilities(
                    server(HttpStatusCode.OK, """{"apiVersion":1,"features":["planning-messages"]}"""),
                    "https://a",
                ),
            )
            assertEquals(
                ExtensionCapabilities(planningMessages = true, budgetBytes = null, planningKeyReset = false),
                ExtensionSyncClient.capabilities(
                    server(HttpStatusCode.OK, """{"features":["planning-messages"],"budgetQuota":{"bytes":"lots"}}"""),
                    "https://a",
                ),
            )
            assertEquals(none, ExtensionSyncClient.capabilities(server(HttpStatusCode.OK, """{"apiVersion":1}"""), "https://a"))
            assertEquals(
                none,
                ExtensionSyncClient.capabilities(server(HttpStatusCode.OK, """{"features":["planning-records"]}"""), "https://a"),
            )
            assertEquals(none, ExtensionSyncClient.capabilities(server(HttpStatusCode.NotFound, "Not found"), "https://a"))
            assertEquals(none, ExtensionSyncClient.capabilities(server(HttpStatusCode.OK, "not json"), "https://a"))
            assertNull(ExtensionSyncClient.capabilities(server(HttpStatusCode.ServiceUnavailable, ""), "https://a"))
            assertNull(ExtensionSyncClient.capabilities(server(HttpStatusCode.TooManyRequests, ""), "https://a"))
            assertNull(ExtensionSyncClient.capabilities(server(HttpStatusCode.RequestTimeout, ""), "https://a"))
            assertNull(ExtensionSyncClient.capabilities(HttpClient(MockEngine { throw kotlinx.io.IOException("offline") }), "https://a"))
        }
}
