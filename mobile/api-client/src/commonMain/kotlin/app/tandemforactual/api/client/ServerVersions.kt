package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the signed-in server reports about itself: Actual's version and, when it runs one, the Tandem gateway's. */
data class ServerVersions(
    val actual: String?,
    val gateway: String?,
    val gatewayBuildDate: String? = null,
)

/**
 * The versions Actual and the Tandem gateway report, read from the signed-in server only. A newly reported Actual
 * version also switches the template rules, so updating Actual takes effect without signing in again.
 */
suspend fun TandemApiClient.readServerVersions(): ServerVersions? {
    val url = currentServerUrl?.takeIf { isAuthenticated } ?: return null
    return fetchServerVersions(serverHttp, url).also { requireServer().rememberActualVersion(it.actual) }
}

internal suspend fun fetchServerVersions(
    http: HttpClient,
    serverUrl: String,
): ServerVersions {
    val gateway = jsonAt(http, "${serverUrl.trimEnd('/')}/extension/v1/capabilities")
    return ServerVersions(
        actual = fetchActualVersion(http, serverUrl),
        gateway = gateway?.text("version"),
        gatewayBuildDate = gateway?.text("buildDate"),
    )
}

/** The Actual version the server reports at `/info`, or null when it can't say. */
internal suspend fun fetchActualVersion(
    http: HttpClient,
    serverUrl: String,
): String? = jsonAt(http, "${serverUrl.trimEnd('/')}/info")?.get("build")?.text("version")

private fun JsonElement.text(name: String): String? =
    ((this as? JsonObject)?.get(name) as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.content

internal suspend fun jsonAt(
    http: HttpClient,
    url: String,
): JsonObject? =
    try {
        val response = http.get(url)
        if (response.status.isSuccess()) Json.parseToJsonElement(response.bodyAsText()) as? JsonObject else null
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
