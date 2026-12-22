package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchCodec
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * One authenticated watch: answers its requests, pushes summaries once it subscribes, and drops it when idle. A watch
 * the phone unlinked is told so and answered nothing more; [handler] forgets its key once the watch acknowledges.
 */
internal class ServerSession(
    private val channel: SecureChannel,
    private val linkId: String,
    private val handler: LinkServerHandler,
    private val keys: LinkKeyStore,
    private val events: SharedFlow<ServerEvent>,
) {
    @Volatile private var subscription = 0

    @Volatile private var lastTag: ByteArray? = null

    private val goodbye = AtomicBoolean(false)

    suspend fun run() {
        coroutineScope {
            val listener = launch(start = CoroutineStart.UNDISPATCHED) { events.collect(::onEvent) }
            try {
                if (keys.unlinking(linkId)) unlinkedByPhone() else handler.connected(linkId)
                do {
                    val envelope = timed(if (subscription == 0) IDLE_TIMEOUT_MS else SUBSCRIBED_IDLE_TIMEOUT_MS) { channel.receive() }
                    val more = envelope.message?.let { if (goodbye.get()) it != Unlink else dispatch(envelope.id, it) } ?: true
                } while (more)
            } finally {
                listener.cancel()
            }
        }
        if (goodbye.get()) {
            handler.unlink(linkId)
            linkFailure(LinkFailure.UNLINKED)
        }
    }

    private suspend fun dispatch(
        id: Int,
        message: LinkMessage,
    ): Boolean {
        when (message) {
            is SummaryRequest -> answer(id, message.since)
            is QuickAdd -> quickAdd(id, message)
            is Subscribe -> subscribe(id, message.since)
            Ping -> channel.send(id, Pong)
            Unlink -> unlink(id)
            else -> Unit
        }
        return message != Unlink
    }

    /** Adds [add] unless the phone unlinked this watch meanwhile, which the watch is then told instead. */
    private suspend fun quickAdd(
        id: Int,
        add: QuickAdd,
    ) {
        if (keys.unlinking(linkId)) unlinkedByPhone() else channel.send(id, QuickAddResult(handler.quickAdd(add.entry)))
    }

    private suspend fun answer(
        id: Int,
        since: ByteArray?,
    ) {
        val now = current()
        if (now == null) {
            channel.send(id, NotModified)
            return
        }
        lastTag = now.tag
        channel.send(id, if (since != null && now.tag.sameAs(since)) NotModified else now)
    }

    private suspend fun subscribe(
        id: Int,
        since: ByteArray?,
    ) {
        subscription = id
        answer(id, since)
    }

    private suspend fun unlink(id: Int) {
        handler.unlink(linkId)
        channel.send(id, Unlink)
    }

    private suspend fun onEvent(event: ServerEvent) {
        when (event) {
            ServerEvent.SummaryChanged -> push()
            is ServerEvent.Unlinked -> if (event.linkId == linkId) unlinkedByPhone()
        }
    }

    private suspend fun push() {
        val id = subscription
        if (id == 0 || goodbye.get()) return
        val now = current() ?: return
        if (lastTag?.sameAs(now.tag) == true) return
        lastTag = now.tag
        channel.send(id, now)
    }

    private suspend fun unlinkedByPhone() {
        if (goodbye.compareAndSet(false, true)) channel.send(0, Unlink)
    }

    private suspend fun current(): Summary? {
        val shown = handler.summary() as? SummaryAnswer.Show ?: return null
        val summary = shown.summary?.let(WatchCodec::fitted)
        return Summary(summary, summaryTag(summary?.let(WatchCodec::encode)))
    }
}

internal fun summaryTag(encoded: ByteArray?): ByteArray = sha256(SUMMARY_TAG_LABEL.encodeToByteArray() + (encoded ?: ByteArray(0)))
