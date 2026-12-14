package app.tandemforactual.watch.link

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The watch's end of the link. Every call opens its own connection and closes it when done. */
class LinkClient(
    private val transport: LinkTransport,
    private val entropy: LinkEntropy,
    private val versions: VersionRange,
) {
    /** Pairs with a phone that has pairing open; [confirm] shows the code and returns whether the user saw it on the phone too. */
    suspend fun pair(confirm: suspend (String) -> Boolean): LinkCredentials =
        open().use { watchPairing(PlainChannel(it), entropy, versions, confirm) }

    /** Runs [block] in an authenticated session; a link failure ends it with [LinkException]. */
    suspend fun <T> connect(
        credentials: LinkCredentials,
        block: suspend LinkSession.() -> T,
    ): T =
        open().use { connection ->
            val channel = timed(HANDSHAKE_TIMEOUT_MS) { watchHandshake(PlainChannel(connection), credentials, entropy, versions) }
            coroutineScope {
                val session = LinkSession(channel)
                val reader = launch { session.read() }
                try {
                    session.block()
                } finally {
                    reader.cancel()
                }
            }
        }

    private suspend fun open(): LinkConnection = timed(CONNECT_TIMEOUT_MS) { transport.open() }
}
