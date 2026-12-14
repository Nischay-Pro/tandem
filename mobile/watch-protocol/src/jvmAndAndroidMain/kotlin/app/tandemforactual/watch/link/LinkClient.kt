package app.tandemforactual.watch.link

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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

    /** A connection from [transport], closed again if the time to connect runs out or the caller gives up as it opens. */
    private suspend fun open(): LinkConnection {
        var opened: LinkConnection? = null
        try {
            return withTimeoutOrNull(CONNECT_TIMEOUT_MS) { transport.open().also { opened = it } }
                ?: linkFailure(LinkFailure.TIMEOUT)
        } catch (cancelled: CancellationException) {
            closeAndThrow(opened, cancelled)
        } catch (timedOut: LinkException) {
            closeAndThrow(opened, timedOut)
        }
    }
}

/** Closes [opened], if any, then throws [error], with any failure to close added to it as suppressed. */
private fun closeAndThrow(
    opened: LinkConnection?,
    error: Throwable,
): Nothing = opened?.use { throw error } ?: throw error
