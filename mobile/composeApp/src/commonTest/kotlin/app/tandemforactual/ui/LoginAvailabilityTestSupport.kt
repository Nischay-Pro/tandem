package app.tandemforactual.ui
import app.tandemforactual.api.client.ActualLoginMethodOption
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.loadActualLoginMethods
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_host_unreachable
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.io.IOException

internal data class LoginMethodsRequest(
    val path: String,
    val authorization: String?,
)

internal data class LoginMethodsObservation(
    val signInError: UiText?,
    val isServerReachable: Boolean,
    val actualLoginMethods: ActualLoginMethods?,
    val requests: List<LoginMethodsRequest>,
)

internal data class LoginMethodsOutcomes(
    val success: LoginMethodsObservation,
    val unreachable: LoginMethodsObservation,
    val serverError: LoginMethodsObservation,
)

internal suspend fun loginMethodsOutcomes(): LoginMethodsOutcomes {
    val requests = mutableListOf<HttpRequestData>()
    var responses: Map<String, Pair<String, HttpStatusCode>> = emptyMap()
    var offline = false
    val engine =
        MockEngine { request ->
            requests += request
            if (offline) throw IOException("offline")
            val (body, status) = responses[request.url.encodedPath] ?: ("" to HttpStatusCode.NotFound)
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
    val client = TandemApiClient(http = HttpClient(engine))

    suspend fun loadScenario(
        scenarioResponses: Map<String, Pair<String, HttpStatusCode>>,
        simulateOffline: Boolean = false,
    ): LoginMethodsObservation {
        requests.clear()
        responses = scenarioResponses
        offline = simulateOffline
        val session = TandemMobileSession(client, null, { 1_000L })
        session.loadActualLoginMethods("https://tandem.example")
        return LoginMethodsObservation(
            signInError = session.signInError,
            isServerReachable = session.isServerReachable,
            actualLoginMethods = session.actualLoginMethods,
            requests = requests.map { LoginMethodsRequest(it.url.encodedPath, it.headers[HttpHeaders.Authorization]) },
        )
    }

    val success =
        loadScenario(
            mapOf(
                "/account/needs-bootstrap" to
                    ("""{"status":"ok","data":{"bootstrapped":true,"loginMethod":"password"}}""" to HttpStatusCode.OK),
                "/account/login-methods" to
                    (
                        """{"status":"ok","methods":[{"method":"password","displayName":"Password","active":1},
                            {"method":"openid","displayName":"OpenID","active":1}]}""" to HttpStatusCode.OK
                    ),
            ),
        )
    val unreachable = loadScenario(emptyMap(), simulateOffline = true)
    val serverError =
        loadScenario(
            mapOf(
                "/account/needs-bootstrap" to ("""{"status":"error","reason":"internal-error"}""" to HttpStatusCode.ServiceUnavailable),
            ),
        )
    return LoginMethodsOutcomes(success, unreachable, serverError)
}

internal fun assertLoginMethodsOutcomes(outcomes: LoginMethodsOutcomes) {
    assertEquals(null, outcomes.success.signInError)
    assertTrue(outcomes.success.isServerReachable)
    assertEquals(
        ActualLoginMethods(
            apiKeys = true,
            bootstrapped = true,
            loginMethod = "password",
            availableLoginMethods =
                listOf(
                    ActualLoginMethodOption("password", "Password", true),
                    ActualLoginMethodOption("openid", "OpenID", true),
                ),
        ),
        outcomes.success.actualLoginMethods,
    )
    assertEquals(listOf("/account/needs-bootstrap", "/account/login-methods", "/info"), outcomes.success.requests.map { it.path })

    assertEquals(uiText(Res.string.session_api_host_unreachable, "tandem.example"), outcomes.unreachable.signInError)
    assertFalse(outcomes.unreachable.isServerReachable)
    assertNull(outcomes.unreachable.actualLoginMethods)

    assertTrue(outcomes.serverError.isServerReachable)
    assertNull(outcomes.serverError.actualLoginMethods)
    assertEquals(listOf("/account/needs-bootstrap"), outcomes.serverError.requests.map { it.path })

    assertTrue(
        listOf(outcomes.success, outcomes.unreachable, outcomes.serverError).flatMap { it.requests }.all { it.authorization == null },
        "Sign-in availability checks must not send credentials",
    )
}
