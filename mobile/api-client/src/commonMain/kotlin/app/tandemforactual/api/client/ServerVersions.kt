package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the signed-in server reports about itself: Actual's version and, when it runs one, the Tandem gateway's.
 * [gatewayAbsent] means the server answered that it runs none, rather than failing to answer.
 */
data class ServerVersions(
    val actual: String?,
    val gateway: String?,
    val gatewayBuildDate: String? = null,
    val gatewayAbsent: Boolean = false,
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
    val gateway = answerAt(http, "${serverUrl.trimEnd('/')}/extension/v1/capabilities")
    val version = gateway.json?.text("version")
    return ServerVersions(
        actual = fetchActualVersion(http, serverUrl),
        gateway = version,
        gatewayBuildDate = gateway.json?.text("buildDate"),
        gatewayAbsent = version == null && gateway.definitive,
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
): JsonObject? = answerAt(http, url).json

/** A JSON object answered at a URL, and whether the server definitely answered: a success or a 404, not a failure that may pass. */
internal class JsonAnswer(
    val json: JsonObject?,
    val definitive: Boolean,
)

internal suspend fun answerAt(
    http: HttpClient,
    url: String,
): JsonAnswer =
    try {
        val response = http.get(url)
        val success = response.status.isSuccess()
        JsonAnswer(if (success) jsonObject(response.bodyAsText()) else null, success || response.status == HttpStatusCode.NotFound)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        JsonAnswer(null, false)
    }

private fun jsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
