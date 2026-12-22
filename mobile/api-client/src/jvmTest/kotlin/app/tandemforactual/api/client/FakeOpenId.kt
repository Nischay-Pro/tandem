package app.tandemforactual.api.client

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import java.net.URI
import java.net.URISyntaxException

/** Why Actual 26.11 and 26.12 refuse a sign-in whose return address they don't accept. */
internal const val INVALID_RETURN = "Invalid redirect URL"

/**
 * Actual's rule for the address a browser sign-in returns to, the same in 26.11 and 26.12: its host name must be the
 * server's own or exactly `localhost`. Scheme, port and path are free, and only web addresses ignore the host's case.
 */
internal fun actualAcceptsReturn(
    returnUrl: String,
    serverHost: String,
): Boolean {
    val address =
        try {
            URI(returnUrl)
        } catch (_: URISyntaxException) {
            return false
        }
    val host = if (address.scheme in setOf("http", "https")) address.host?.lowercase() else address.host
    return host == serverHost || host == "localhost"
}

internal fun returnUrlIn(loginBody: String): String? = Regex(""""returnUrl":"([^"]+)"""").find(loginBody)?.groupValues?.get(1)

internal fun FakeActualServer.respondOpenIdLogin(
    scope: MockRequestHandleScope,
    loginBody: String,
    serverHost: String,
): HttpResponseData {
    val returnUrl = returnUrlIn(loginBody)
    if (returnUrl == null || !actualAcceptsReturn(returnUrl, serverHost)) {
        return scope.respond("""{"status":"error","reason":"$INVALID_RETURN"}""", HttpStatusCode.BadRequest)
    }
    openIdReturnUrl = returnUrl
    return scope.respond("""{"status":"ok","data":{"returnUrl":"https://idp.example/authorize"}}""")
}
