package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchSummary
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

/** What the phone said about the watch's copy of the summary. */
sealed interface SummaryReply {
    /** The copy whose tag the watch sent is still current. */
    object Unchanged : SummaryReply

    /** A newer [summary], or null when the phone has none; send [tag] with the next request. */
    class Changed(
        val summary: WatchSummary?,
        val tag: ByteArray,
    ) : SummaryReply
}

/** An authenticated session from the watch; requests may run at once and each waits for its own answer. */
class LinkSession internal constructor(
    private val channel: SecureChannel,
) {
    private val ids = AtomicInteger()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<LinkMessage>>()
    private val pushes = Channel<SummaryReply>(Channel.CONFLATED)

    @Volatile private var subscription = 0

    /** The phone's summary, or [SummaryReply.Unchanged] when [since] is the tag of the current one. */
    suspend fun summary(since: ByteArray?): SummaryReply = reply(request(ids.incrementAndGet(), SummaryRequest(since), SUMMARY_TIMEOUT_MS))

    suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult =
        (request(ids.incrementAndGet(), QuickAdd(entry), QUICK_ADD_TIMEOUT_MS) as? QuickAddResult)?.result
            ?: linkFailure(LinkFailure.MALFORMED)

    /** The current summary, then each change the phone pushes, pinging the phone so a dead link ends the flow. */
    fun subscribe(since: ByteArray?): Flow<SummaryReply> =
        channelFlow {
            val id = ids.incrementAndGet()
            subscription = id
            send(reply(request(id, Subscribe(since), SUMMARY_TIMEOUT_MS)))
            launch { keepAlive() }
            for (push in pushes) send(push)
        }

    /** Asks the phone to forget this watch; the caller then deletes its credentials. */
    suspend fun unlink() {
        request(ids.incrementAndGet(), Unlink, UNLINK_TIMEOUT_MS)
    }

    internal suspend fun read() {
        do {
            val envelope = channel.receive()
            if (envelope.message is Unlink && !pending.containsKey(envelope.id)) unlinkedByPhone()
        } while (handle(envelope))
    }

    /** Acknowledges the phone's unlink, so the phone forgets this watch only once it surely heard. */
    private suspend fun unlinkedByPhone(): Nothing {
        channel.send(0, Unlink)
        linkFailure(LinkFailure.UNLINKED)
    }

    private fun handle(envelope: Envelope): Boolean {
        val message = envelope.message ?: return true
        val waiting = pending.remove(envelope.id)
        when {
            waiting != null -> waiting.complete(message)
            message is Summary && envelope.id == subscription -> pushes.trySend(reply(message))
        }
        return waiting == null || message !is Unlink
    }

    private suspend fun request(
        id: Int,
        message: LinkMessage,
        timeoutMs: Long,
    ): LinkMessage {
        val answer = CompletableDeferred<LinkMessage>()
        pending[id] = answer
        try {
            channel.send(id, message)
            return timed(timeoutMs) { answer.await() }
        } finally {
            pending.remove(id)
        }
    }

    private suspend fun keepAlive(): Nothing {
        while (true) {
            delay(PING_INTERVAL_MS)
            request(ids.incrementAndGet(), Ping, PONG_TIMEOUT_MS)
        }
    }

    private fun reply(message: LinkMessage): SummaryReply =
        when (message) {
            is Summary -> SummaryReply.Changed(message.summary, message.tag)
            NotModified -> SummaryReply.Unchanged
            else -> linkFailure(LinkFailure.MALFORMED)
        }
}
