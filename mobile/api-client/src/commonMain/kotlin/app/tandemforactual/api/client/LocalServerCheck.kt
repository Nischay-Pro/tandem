package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Whether [candidate] answers Actual's sign-in-free questions exactly as [serverUrl] does, checked before the session
 * token goes to it.
 */
internal suspend fun answersLikeServer(
    http: HttpClient,
    serverUrl: String,
    candidate: String,
): Boolean =
    coroutineScope {
        val expected = async { publicAnswers(http, serverUrl) }
        val answers = publicAnswers(http, candidate)
        answers != null && answers == expected.await()
    }

private suspend fun publicAnswers(
    http: HttpClient,
    url: String,
): List<JsonElement?>? {
    val base = url.trimEnd('/')
    val bootstrap = jsonAt(http, "$base/account/needs-bootstrap")?.get("data") as? JsonObject ?: return null
    return listOf(
        bootstrap,
        jsonAt(http, "$base/account/login-methods")?.get("methods"),
        jsonAt(http, "$base/info")?.get("build"),
    )
}
