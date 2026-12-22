package app.tandemforactual.ui.core.platform

/** What to send back to one request; after a [last] one the server closes. */
internal class LoopbackReply(
    val response: String,
    val last: Boolean,
)

/** A web server only this device can reach. It holds one port on both addresses `localhost` stands for, 127.0.0.1 and ::1. */
internal interface LoopbackServer {
    val port: Int

    /** Answers each request with [reply], which gets the request line and headers, until the last reply, [close] or cancellation. */
    suspend fun serve(reply: (String) -> LoopbackReply)

    /** Closes the port on both addresses before it returns, so that nothing can connect after a sign-in was stopped. */
    fun close()
}

/** Opens a server on a free port the system picks, or returns null when none can be had on every loopback address. */
internal expect fun openLoopbackServer(): LoopbackServer?

internal const val LOOPBACK_PORT_ATTEMPTS = 5
internal const val LOOPBACK_BACKLOG = 16

/** Browsers open spare connections, so a few wait side by side; more than this can only be another app's. */
internal const val LOOPBACK_CONNECTIONS = 16

/** How often to look for connections. Waiting inside the socket would keep it open for a moment after it's closed. */
internal const val LOOPBACK_POLL_MILLIS = 50L

/** How long one connection may take to send its request, which ends at [LOOPBACK_REQUEST_END] and fits [LOOPBACK_REQUEST_BYTES]. */
internal const val LOOPBACK_REQUEST_MILLIS = 5_000L
internal const val LOOPBACK_REQUEST_BYTES = 16_384
internal const val LOOPBACK_READ_BYTES = 4_096
internal const val LOOPBACK_REQUEST_END = "\r\n\r\n"
