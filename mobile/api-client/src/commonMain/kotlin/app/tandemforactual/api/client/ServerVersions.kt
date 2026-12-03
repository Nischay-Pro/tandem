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
import kotlinx.serialization.json.jsonObject

/** What the signed-in server reports about itself: Actual's version and, when it runs one, the Tandem gateway's. */
data class ServerVersions(
    val actual: String?,
    val gateway: String?,
)

internal suspend fun fetchServerVersions(
    http: HttpClient,
    serverUrl: String,
): ServerVersions {
    val base = serverUrl.trimEnd('/')
    return ServerVersions(
        actual = versionAt(http, "$base/info") { it["build"]?.jsonObject?.get("version") },
        gateway = versionAt(http, "$base/extension/v1/capabilities") { it["version"] },
    )
}

private suspend fun versionAt(
    http: HttpClient,
    url: String,
    pick: (JsonObject) -> JsonElement?,
): String? =
    try {
        val response = http.get(url)
        if (response.status.isSuccess()) {
            (pick(Json.parseToJsonElement(response.bodyAsText()).jsonObject) as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
        } else {
            null
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
