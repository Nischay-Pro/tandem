package app.tandemforactual.watch.link

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Something every open session hears about. */
internal sealed interface ServerEvent {
    object SummaryChanged : ServerEvent

    class Unlinked(
        val linkId: String,
    ) : ServerEvent
}

/** The phone's end of the link: pairs new watches, authenticates linked ones and hands their requests to [handler]. */
class LinkServer(
    private val handler: LinkServerHandler,
    private val keys: LinkKeyStore,
    private val entropy: LinkEntropy,
    private val versions: VersionRange,
) {
    private val events =
        MutableSharedFlow<ServerEvent>(extraBufferCapacity = SERVER_EVENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val pairing = MutableStateFlow<PairingWindow?>(null)

    /** Serves every connection [connections] hands over, each in its own coroutine. */
    suspend fun accept(connections: ReceiveChannel<LinkConnection>): Unit =
        coroutineScope {
            for (connection in connections) launch { serve(connection) }
        }

    /** Serves one connection until it ends, returning why, or null when it ended cleanly after pairing or unlinking. */
    suspend fun serve(connection: LinkConnection): LinkFailure? =
        connection.use {
            try {
                route(PlainChannel(it))
                null
            } catch (e: LinkException) {
                e.failure
            }
        }

    /** Lets one new watch pair until it links, the window closes or [MAX_PAIRING_ATTEMPTS] attempts fail. */
    fun openPairing(approve: suspend (String) -> Boolean): PairingWindow = PairingWindow(approve).also { pairing.value = it }

    /** Pushes the current summary to every subscribed watch whose copy is out of date. */
    fun summaryChanged() {
        events.tryEmit(ServerEvent.SummaryChanged)
    }

    /** Tells a connected watch that the phone forgot [linkId], after the caller deleted its key. */
    fun unlinked(linkId: String) {
        events.tryEmit(ServerEvent.Unlinked(linkId))
    }

    private suspend fun route(channel: PlainChannel) {
        when (val first = timed(HANDSHAKE_TIMEOUT_MS) { channel.expect { it } }) {
            is PairHello -> pair(channel, first)
            is Hello -> session(channel, first)
            else -> linkFailure(LinkFailure.MALFORMED)
        }
    }

    private suspend fun pair(
        channel: PlainChannel,
        hello: PairHello,
    ) {
        val version = negotiate(channel, hello.versions.toVersionRange())
        val window =
            pairing.value?.takeIf { it.status.value == PairingStatus.WAITING && it.attempt.tryLock() }
                ?: reject(channel, ErrorCode.BUSY)
        try {
            val credentials =
                try {
                    phonePairing(channel, hello, version, entropy, window.approve)
                } catch (e: LinkException) {
                    window.failed()
                    throw e
                }
            keys.store(credentials)
            window.linked()
        } finally {
            window.attempt.unlock()
        }
    }

    private suspend fun session(
        channel: PlainChannel,
        hello: Hello,
    ) {
        val version = negotiate(channel, hello.versions.toVersionRange())
        val key = keys.key(hello.linkId) ?: reject(channel, ErrorCode.UNKNOWN_LINK)
        val secure = phoneHandshake(channel, hello, version, key, entropy)
        ServerSession(secure, hello.linkId, handler, events).run()
    }

    private suspend fun negotiate(
        channel: PlainChannel,
        watch: VersionRange,
    ): Int = commonVersion(watch, versions) ?: reject(channel, versionError(watch, versions))

    private suspend fun reject(
        channel: PlainChannel,
        code: ErrorCode,
    ): Nothing {
        channel.send(LinkError(code))
        linkFailure(code.failure)
    }
}
