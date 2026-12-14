package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Whether [candidate], asked without custom headers or the session token, answers Actual's sign-in-free questions
 * exactly as the server at [serverUrl] does now, or as it last did when it can't be reached.
 */
internal suspend fun TandemApiClient.answersLikeServer(
    serverUrl: String,
    candidate: String,
    liveTimeoutMillis: Long = LIVE_SERVER_CHECK_MILLIS,
): Boolean =
    coroutineScope {
        val saved = savedServerAnswers
        val live = async { publicAnswers(serverHttp, serverUrl)?.also { if (currentServerUrl == serverUrl) savedServerAnswers = it } }
        val answers = publicAnswers(plainHttp, candidate)
        val expected =
            if (saved != null) {
                withTimeoutOrNull(liveTimeoutMillis) { live.await() } ?: run {
                    live.cancel()
                    saved
                }
            } else {
                live.await()
            }
        answers != null && answers == expected
    }

private const val LIVE_SERVER_CHECK_MILLIS = 1_500L

private suspend fun publicAnswers(
    http: HttpClient,
    url: String,
): JsonArray? {
    val base = url.trimEnd('/')
    val bootstrap = jsonAt(http, "$base/account/needs-bootstrap")?.get("data") as? JsonObject ?: return null
    return JsonArray(
        listOf(
            bootstrap,
            jsonAt(http, "$base/account/login-methods")?.get("methods") ?: JsonNull,
            jsonAt(http, "$base/info")?.get("build") ?: JsonNull,
        ),
    )
}
