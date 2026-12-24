package app.tandemforactual.watch.link

import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull

/** Something every open session hears about. */
internal sealed interface ServerEvent {
    object SummaryChanged : ServerEvent

    class Unlinked(
        val linkId: String,
    ) : ServerEvent
}

/**
 * The phone's end of the link: pairs new watches, authenticates linked ones and hands their requests to [handler]. A
 * typed-code pairing runs its J-PAKE arithmetic on [pakeContext].
 */
class LinkServer(
    private val handler: LinkServerHandler,
    private val keys: LinkKeyStore,
    private val entropy: LinkEntropy,
    private val versions: VersionRange,
    pakeContext: CoroutineContext = Dispatchers.Default,
) {
    private val environment = PairingEnvironment(entropy, pakeContext)
    private val events =
        MutableSharedFlow<ServerEvent>(extraBufferCapacity = SERVER_EVENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val pairing = MutableStateFlow<PairingWindow?>(null)

    /** Serves every connection [connections] hands over, up to [MAX_CONNECTIONS] at once; the rest are told the phone is busy. */
    suspend fun accept(connections: ReceiveChannel<LinkConnection>): Unit =
        supervisorScope {
            val slots = Semaphore(MAX_CONNECTIONS)
            for (connection in connections) {
                val admitted = slots.tryAcquire()
                launch {
                    try {
                        if (admitted) serve(connection) else contained(connection) { refuse(it) }
                    } finally {
                        if (admitted) slots.release()
                    }
                }
            }
        }

    /**
     * Serves one connection until it ends, returning why, or null when it ended cleanly after pairing or unlinking. A
     * failing [handler] or [keys] call ends only this connection, with [LinkFailure.PHONE_FAILED] when it threw an
     * [IllegalStateException].
     */
    suspend fun serve(connection: LinkConnection): LinkFailure? = contained(connection) { route(it) }

    /**
     * Lets one new watch pair until it links, the window closes or [MAX_PAIRING_ATTEMPTS] attempts fail. [proof] asks the
     * user for the watch's QR code or code; see [PairingWindow].
     */
    fun openPairing(proof: suspend (PairingMethod) -> String?): PairingWindow = PairingWindow(proof).also { pairing.value = it }

    /** Pushes the current summary to every subscribed watch whose copy is out of date. */
    fun summaryChanged() {
        events.tryEmit(ServerEvent.SummaryChanged)
    }

    /**
     * Tells [linkId]'s watch that the phone unlinked it, after the caller marked its key as unlinking: a connected watch
     * hears it now, any other the next time it connects. Once the watch acknowledges, [handler] forgets the key.
     */
    fun unlinked(linkId: String) {
        events.tryEmit(ServerEvent.Unlinked(linkId))
    }

    private suspend fun refuse(channel: PlainChannel) {
        timed(HANDSHAKE_TIMEOUT_MS) { channel.expect { it } }
        reject(channel, ErrorCode.BUSY)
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
        val job = currentCoroutineContext().job
        val window = pairing.value?.takeIf { it.begin(job) } ?: reject(channel, ErrorCode.BUSY)
        var kept: LinkCredentials? = null
        var linked: String? = null
        var failure: LinkFailure? = LinkFailure.CLOSED
        try {
            failure =
                failureOf {
                    channel.phonePairing(
                        hello,
                        version,
                        environment,
                        proof = { method -> window.answeredInTime(job, method) },
                        keep = { credentials ->
                            if (!window.claim(job)) linkFailure(LinkFailure.REJECTED)
                            keys.store(credentials)
                            kept = credentials
                        },
                        discard = { credentials -> keys.discard(credentials.linkId) },
                    )
                }
            if (failure == null) linked = kept?.linkId
        } finally {
            window.finish(job, linked, failure ?: LinkFailure.CLOSED)
            window.attempt.unlock()
        }
        linked?.let(handler::paired)
        failure?.let { linkFailure(it) }
    }

    private suspend fun session(
        channel: PlainChannel,
        hello: Hello,
    ) {
        val version = negotiate(channel, hello.versions.toVersionRange())
        val key = keys.key(hello.linkId) ?: reject(channel, ErrorCode.UNKNOWN_LINK)
        val secure = phoneHandshake(channel, hello, version, key, entropy)
        ServerSession(secure, hello.linkId, handler, keys, events).run()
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

/** Runs [block] on [connection] and closes it, turning any failure of this one connection into its [LinkFailure]. */
private suspend fun contained(
    connection: LinkConnection,
    block: suspend (PlainChannel) -> Unit,
): LinkFailure? = connection.use { failureOf { block(PlainChannel(it)) } }

/** Runs [block], returning why it failed, or null when it didn't. */
private suspend fun failureOf(block: suspend () -> Unit): LinkFailure? =
    try {
        block()
        null
    } catch (e: LinkException) {
        e.failure
    } catch (ignored: IOException) {
        LinkFailure.CLOSED
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: IllegalStateException) {
        LinkFailure.PHONE_FAILED
    }

/** The user's answer to [method]'s prompt if it comes while the watch still waits for it; later ones are not taken. */
private suspend fun PairingWindow.answeredInTime(
    job: Job,
    method: PairingMethod,
): String? {
    val answer = withTimeoutOrNull(PAIRING_ANSWER_TIMEOUT_MS) { Answer(proof(method)) }
    if (answer == null || (answer.text?.isNotEmpty() == true && !answered(job))) awaitCancellation()
    return answer.text
}

private class Answer(
    val text: String?,
)
