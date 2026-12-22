package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.OPEN_ID_PROOF_TTL_MILLIS
import app.tandemforactual.ui.core.platform.LoopbackReply
import app.tandemforactual.ui.core.platform.LoopbackServer
import app.tandemforactual.ui.core.platform.openLoopbackServer
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The session [token] a browser sign-in brought back, and the [state] of the sign-in it answers. */
internal class OpenIdAnswer(
    val token: String,
    val state: String,
)

/**
 * Receives the answer to a browser sign-in. Actual puts the session token itself in the address it sends the browser
 * to, and lets an app name only a web address on `localhost`. So Tandem listens there for that one request and passes
 * the browser on to a link without the token, which closes the sign-in page. Lives as long as the app's process, as the
 * screen can be rebuilt while the browser is in front.
 */
object OpenIdReturns {
    private class Waiting(
        val state: String,
        val server: LoopbackServer,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val current = MutableStateFlow<Waiting?>(null)
    private val mutableAnswer = MutableStateFlow<OpenIdAnswer?>(null)

    @Volatile private var answeredState: String? = null

    internal val answer: StateFlow<OpenIdAnswer?> = mutableAnswer

    /** Returns once no sign-in is waiting for its answer. */
    suspend fun awaitIdle() {
        current.first { it == null }
    }

    /** Starts waiting for the sign-in with [state] and returns the address to send it back to, or null without a free port. */
    internal suspend fun listen(state: String): String? {
        stop()
        return withContext(NonCancellable + Dispatchers.Default) {
            openLoopbackServer()?.let { server ->
                val waiting = Waiting(state, server)
                current.value = waiting
                scope.launch {
                    withTimeoutOrNull(OPEN_ID_PROOF_TTL_MILLIS) { server.serve { request -> reply(waiting, request) } }
                    server.close()
                    current.compareAndSet(waiting, null)
                }
                "http://localhost:${server.port}/$state"
            }
        }
    }

    private fun reply(
        waiting: Waiting,
        request: String,
    ): LoopbackReply {
        val token = openIdToken(request, waiting.server.port, waiting.state) ?: return LoopbackReply(NOT_FOUND_RESPONSE, last = false)
        answeredState = waiting.state
        if (!current.compareAndSet(waiting, null)) return LoopbackReply(NOT_FOUND_RESPONSE, last = true)
        mutableAnswer.value = OpenIdAnswer(token, waiting.state)
        return LoopbackReply(BACK_TO_TANDEM_RESPONSE, last = true)
    }

    /** Whether the sign-in with [state] is still waiting here, or its answer has come. */
    internal fun knows(state: String): Boolean = current.value?.state == state || answeredState == state

    /** Whether the answer to [state] comes within [millis], for one held up while the system had the app asleep. */
    internal suspend fun answersWithin(
        state: String,
        millis: Long,
    ): Boolean {
        withTimeoutOrNull(millis) { current.first { it?.state != state } }
        return answeredState == state
    }

    internal fun take(answer: OpenIdAnswer) {
        mutableAnswer.compareAndSet(answer, null)
    }

    internal fun stop() {
        current.getAndUpdate { null }?.server?.close()
        mutableAnswer.value = null
    }
}

/** The token in [request] when it is exactly the one Actual sends the browser to make: this port, this [state], nothing else. */
internal fun openIdToken(
    request: String,
    port: Int,
    state: String,
): String? {
    val lines = request.split("\r\n")
    if (lines.none { it.equals("Host: localhost:$port", ignoreCase = true) }) return null
    val expected = Regex("GET /${Regex.escape(state)}/openid-cb\\?token=([A-Za-z0-9_.-]{8,256}) HTTP/1\\.[01]")
    return expected.matchEntire(lines.first())?.groupValues?.get(1)
}

private const val BACK_TO_TANDEM_RESPONSE =
    "HTTP/1.1 302 Found\r\nLocation: app.tandemforactual://signin/complete\r\nCache-Control: no-store\r\n" +
        "Referrer-Policy: no-referrer\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

private const val NOT_FOUND_RESPONSE =
    "HTTP/1.1 404 Not Found\r\nCache-Control: no-store\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
