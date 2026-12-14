package app.tandemforactual.watch.link

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The watch's end of the link. Every call opens its own connection and closes it when done. A typed-code pairing runs
 * its J-PAKE arithmetic on [pakeContext].
 */
class LinkClient(
    private val transport: LinkTransport,
    private val entropy: LinkEntropy,
    private val versions: VersionRange,
    pakeContext: CoroutineContext = Dispatchers.Default,
) {
    private val environment = PairingEnvironment(entropy, pakeContext)

    /**
     * Pairs with a phone that has pairing open. [show] puts up what the user gives the phone: by [method], the text to
     * draw as a QR code or the code to type.
     */
    suspend fun pair(
        method: PairingMethod,
        show: (String) -> Unit,
    ): LinkCredentials = open().use { PlainChannel(it).watchPairing(environment, versions, method, show) }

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
