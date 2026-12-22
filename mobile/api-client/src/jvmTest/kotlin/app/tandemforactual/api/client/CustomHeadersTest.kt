package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking

class CustomHeadersTest {
    @Test
    fun customHeadersGoWithEveryRequestToTheServer() =
        runBlocking {
            val seen = mutableListOf<String?>()
            val engine =
                MockEngine { request ->
                    seen += request.headers["CF-Access-Client-Id"]
                    when (request.url.encodedPath) {
                        "/account/needs-bootstrap" -> respond("""{"data":{"bootstrapped":true}}""")
                        else -> respond("""{"methods":[{"method":"password","active":1}]}""")
                    }
                }
            val client = TandemApiClient(http = HttpClient(engine))
            client.readActualLoginMethods("https://budget.example")
            client.customHeaders = mapOf("CF-Access-Client-Id" to "proxy-id")
            client.customHeaders = mapOf("CF-Access-Client-Id" to "proxy-id")
            client.readActualLoginMethods("https://budget.example")
            client.customHeaders = emptyMap()
            client.readActualLoginMethods("https://budget.example")
            val perCheck = 3
            assertEquals(List(perCheck) { null } + List(perCheck) { "proxy-id" } + List(perCheck) { null }, seen)
        }

    @Test
    fun changedHeadersReachTheSignedInServerAndRetireTheOldClient(): Unit =
        runBlocking {
            val seen = mutableListOf<String?>()
            val engine =
                MockEngine { request ->
                    seen += request.headers["X-Proxy"]
                    when (request.url.encodedPath) {
                        "/sync/list-user-files" -> respond("""{"status":"ok","data":[]}""")
                        "/account/login-methods" -> respond("""{"methods":[{"method":"password","active":1}]}""")
                        else -> respond("""{"status":"ok","data":{"permission":"ADMIN"}}""")
                    }
                }
            val client = TandemApiClient(http = HttpClient(engine))
            client.customHeaders = mapOf("X-Proxy" to "old")
            client.signInWithToken("https://budget.example", "token")
            val old = client.serverHttp
            client.customHeaders = mapOf("X-Proxy" to "new")
            assertFalse(old.isActive)
            assertTrue(client.canManageServerBankCredentials())
            assertEquals("new", seen.last())
            val current = client.serverHttp
            client.close()
            assertFalse(current.isActive)
        }

    @Test
    fun theDefaultHttpClientIsBuiltOnFirstUseAndClosedWithTheClient() {
        val client = TandemApiClient()
        val http = client.serverHttp
        assertSame(http, client.serverHttp)
        client.close()
        assertFalse(http.isActive)
    }

    @Test
    fun noHeadersKeepTheSameClient() {
        val http = HttpClient(MockEngine { respond("") })
        assertSame(http, http.withHeaders(emptyMap()))
    }
}
