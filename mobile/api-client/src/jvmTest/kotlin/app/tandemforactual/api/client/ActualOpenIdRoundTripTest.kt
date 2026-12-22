package app.tandemforactual.api.client

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient as BrowserClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Runs only with ACTUAL_OPENID_TEST_URLS set: turns OpenID on at each fresh Actual server listed and signs in through it. */
class ActualOpenIdRoundTripTest {
    private val servers =
        System
            .getenv("ACTUAL_OPENID_TEST_URLS")
            ?.split(' ')
            .orEmpty()
    private val password = System.getenv("ACTUAL_TEST_PASSWORD") ?: "demo-password"
    private val state = "S".repeat(43)
    private val browser = BrowserClient.newHttpClient()

    @Test
    fun signsInThroughTheBrowserAndComesBackToTandem(): Unit =
        runBlocking {
            if (servers.isEmpty()) return@runBlocking
            val provider = startProvider()
            try {
                servers.forEach { signsInAt(it, "http://127.0.0.1:${provider.address.port}") }
            } finally {
                provider.stop(0)
            }
        }

    private suspend fun signsInAt(
        url: String,
        provider: String,
    ) {
        val admin = ActualServerClient(HttpClient(Java), url)
        val adminToken = admin.signIn(password)
        post("$url/openid/enable", openIdSetup(url, provider), adminToken)
        val refusal = assertFailsWith<ActualServerException>(url) { admin.startOpenId("app.tandemforactual://signin/complete/$state") }
        assertEquals(INVALID_RETURN, refusal.reason, url)

        val client = TandemApiClient(allowInsecurePrivateNetwork = true, http = HttpClient(Java), budgetFiles = TempBudgetFiles())
        val noOwner = assertFailsWith<TandemApiException>(url) { client.startActualOpenIdSignIn(url, "Test", "challenge", state) }
        assertEquals("invalid_credentials", noOwner.errorCode, url)
        signInTheOwner(url)

        val callback = visit(client.startActualOpenIdSignIn(url, "Test", "challenge", state))
        val returned = visit(callback)
        val answer = "$OPEN_ID_RETURN/$state/openid-cb?token="
        assertTrue(returned.startsWith(answer), url)
        client.signInWithToken(url, returned.removePrefix(answer))
        assertTrue(client.isAuthenticated, url)
        assertEquals("", visit(callback), "$url used a sign-in twice")
    }

    /** Actual wants the server password from the first person to sign in with OpenID, who becomes its owner. */
    private fun signInTheOwner(url: String) {
        val login =
            buildJsonObject {
                put("loginMethod", "openid")
                put("returnUrl", url)
                put("password", password)
            }
        val page = checkNotNull(returnUrlIn(post("$url/account/login", login)))
        assertTrue("token=" in visit(visit(page)), url)
    }

    private fun post(
        url: String,
        body: JsonObject,
        token: String? = null,
    ): String {
        val request =
            HttpRequest
                .newBuilder(URI(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        if (token != null) request.header("x-actual-token", token)
        val response = browser.send(request.build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode(), "$url: ${response.body()}")
        return response.body()
    }

    /** Opens a page as a browser would and returns where it redirects, or nothing when it stays. */
    private fun visit(url: String): String =
        browser
            .send(HttpRequest.newBuilder(URI(url)).build(), HttpResponse.BodyHandlers.discarding())
            .headers()
            .firstValue("location")
            .orElse("")
}

private fun openIdSetup(
    url: String,
    provider: String,
) = buildJsonObject {
    putJsonObject("openId") {
        putJsonObject("issuer") {
            put("name", "test")
            put("authorization_endpoint", "$provider/authorize")
            put("token_endpoint", "$provider/token")
            put("userinfo_endpoint", "$provider/userinfo")
        }
        put("client_id", "actual")
        put("client_secret", "test-only")
        put("server_hostname", url)
        put("authMethod", "oauth2")
    }
}

/** A provider that signs everyone in as Ana without asking. */
private fun startProvider(): HttpServer =
    HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
        createContext("/authorize") { exchange ->
            val asked =
                exchange.requestURI.query
                    .split('&')
                    .associate { it.substringBefore('=') to it.substringAfter('=') }
            exchange.responseHeaders.add("Location", "${asked["redirect_uri"]}?code=code&state=${asked["state"]}")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        createContext("/token") { it.answer("""{"access_token":"access","token_type":"Bearer"}""") }
        createContext("/userinfo") { it.answer("""{"sub":"ana","preferred_username":"ana"}""") }
        start()
    }

private fun HttpExchange.answer(json: String) {
    val body = json.encodeToByteArray()
    responseHeaders.add("Content-Type", "application/json")
    sendResponseHeaders(200, body.size.toLong())
    responseBody.use { it.write(body) }
}
