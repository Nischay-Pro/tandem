package app.tandemforactual.api.client

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import java.net.URI
import java.net.URISyntaxException

private val LEGACY_RETURN_RULE = setOf("26.11", "26.12")
private val WEB_SCHEMES = setOf("http", "https")

/** Why Actual refuses a return address: in 26.11 and 26.12, and since 27.1. */
internal const val LEGACY_INVALID_RETURN = "Invalid redirect URL"
internal const val INVALID_RETURN = "invalid-return-url"

/**
 * Whether Actual [version] at [serverUrl] sends a browser sign-in back to [returnUrl]. Through 26.12 the host name must
 * be the server's own or exactly `localhost`, whatever the scheme and port. Since 27.1 it must be the server's own
 * address, or `localhost` over plain HTTP or with the scheme of Actual's own app.
 */
internal fun actualAcceptsReturn(
    version: String,
    returnUrl: String,
    serverUrl: String,
): Boolean {
    val address =
        try {
            URI(returnUrl)
        } catch (_: URISyntaxException) {
            return false
        }
    val server = URI(serverUrl)
    val host = if (address.scheme in WEB_SCHEMES) address.host?.lowercase() else address.host
    if (version.substringBeforeLast('.') in LEGACY_RETURN_RULE) return host == server.host || host == "localhost"
    val ownAddress = host == server.host && address.port == server.port && address.scheme in setOf(server.scheme, "https")
    return ownAddress || (host == "localhost" && address.scheme in setOf("http", "actualbudget"))
}

internal fun returnUrlIn(loginBody: String): String? = Regex(""""returnUrl":"([^"]+)"""").find(loginBody)?.groupValues?.get(1)

internal fun FakeActualServer.respondOpenIdLogin(
    scope: MockRequestHandleScope,
    loginBody: String,
    serverUrl: String,
): HttpResponseData {
    val returnUrl = returnUrlIn(loginBody)
    if (returnUrl == null || !actualAcceptsReturn(actualVersion, returnUrl, serverUrl)) {
        val reason = if (actualVersion.substringBeforeLast('.') in LEGACY_RETURN_RULE) LEGACY_INVALID_RETURN else INVALID_RETURN
        return scope.respond("""{"status":"error","reason":"$reason"}""", HttpStatusCode.BadRequest)
    }
    openIdReturnUrl = returnUrl
    return scope.respond("""{"status":"ok","data":{"returnUrl":"https://idp.example/authorize"}}""")
}
