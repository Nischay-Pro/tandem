package app.tandemforactual.watch.link

import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Unencrypted envelopes, for pairing and the handshake. */
internal class PlainChannel(
    val connection: LinkConnection,
) {
    val reader = FrameReader(connection.input)

    private var inbox: Channel<LinkMessage>? = null
    private val hungUp = CompletableDeferred<IOException>()

    suspend fun send(message: LinkMessage) = connection.output.writeFrame(encodeEnvelope(0, message))

    /** The next message this side knows, as [pick] casts it; an error from the peer or anything else ends the link. */
    suspend fun <T : LinkMessage> expect(pick: (LinkMessage) -> T?): T {
        val message = inbox?.receive() ?: next()
        if (message is LinkError) linkFailure(message.code.failure)
        return pick(message) ?: linkFailure(LinkFailure.MALFORMED)
    }

    /**
     * Reads every message from now on, on [context] but outside its job so finishing never waits for it, ahead of
     * [expect], so [whileOpen] notices the peer hanging up; cancel it when done. More than [READ_AHEAD_MESSAGES] unread
     * messages end the link.
     */
    fun readAhead(context: CoroutineContext): Job {
        val messages = Channel<LinkMessage>(READ_AHEAD_MESSAGES)
        inbox = messages
        return CoroutineScope(context + Job()).launch {
            try {
                while (true) if (messages.trySend(next()).isFailure) linkFailure(LinkFailure.MALFORMED)
            } catch (failed: IOException) {
                messages.close(failed)
                hungUp.complete(failed)
            }
        }
    }

    /** [block]'s result, or the failure that ended [readAhead] when the peer hangs up first. */
    suspend fun <T> whileOpen(block: suspend () -> T): T =
        coroutineScope {
            val answer = async { block() }
            select<T> {
                answer.onAwait { it }
                hungUp.onAwait { throw it }
            }
        }

    private suspend fun next(): LinkMessage {
        var message: LinkMessage? = null
        while (message == null) {
            message = decodeEnvelope(reader.read()).message
        }
        return message
    }
}

/** AES-GCM envelopes after the handshake, with a per-direction key and a nonce of direction and sequence number. */
internal class SecureChannel(
    private val plain: PlainChannel,
    private val sendKey: ByteArray,
    private val receiveKey: ByteArray,
    private val sendDirection: Int,
) {
    private val receiveDirection = if (sendDirection == WATCH_TO_PHONE) PHONE_TO_WATCH else WATCH_TO_PHONE
    private val sendLock = Mutex()
    private var sent = 0L
    private var received = 0L

    suspend fun send(
        id: Int,
        message: LinkMessage,
    ) = sendLock.withLock {
        plain.connection.output.writeFrame(seal(sendKey, gcmNonce(sendDirection, sent++), encodeEnvelope(id, message)))
    }

    suspend fun receive(): Envelope = decodeEnvelope(open(receiveKey, gcmNonce(receiveDirection, received++), plain.reader.read()))
}

internal fun gcmNonce(
    direction: Int,
    sequence: Long,
): ByteArray = intBytes(direction) + longBytes(sequence)

/** [block]'s result, or a [LinkFailure.TIMEOUT] once [timeoutMs] passes. */
internal suspend fun <T : Any> timed(
    timeoutMs: Long,
    block: suspend CoroutineScope.() -> T,
): T = withTimeoutOrNull(timeoutMs, block) ?: linkFailure(LinkFailure.TIMEOUT)
