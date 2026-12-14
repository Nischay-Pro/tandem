package app.tandemforactual.watch.link

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/** Two in-memory pipes per connection: [open] is the watch's end and [incoming] hands the phone its end. */
class LoopbackTransport : LinkTransport {
    private val accepted = Channel<LinkConnection>(Channel.UNLIMITED)
    val incoming: ReceiveChannel<LinkConnection> = accepted

    override suspend fun open(): LinkConnection {
        val toPhone = LoopbackPipe()
        val toWatch = LoopbackPipe()
        accepted.send(LoopbackConnection(toPhone, toWatch))
        return LoopbackConnection(toWatch, toPhone)
    }
}

private class LoopbackPipe :
    LinkInput,
    LinkOutput {
    private val chunks = Channel<ByteArray>(Channel.UNLIMITED)
    private var pending = ByteArray(0)
    private var at = 0

    override suspend fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (at == pending.size) {
            pending = chunks.receiveCatching().getOrNull() ?: return -1
            at = 0
        }
        val count = minOf(length, pending.size - at)
        pending.copyInto(buffer, offset, at, at + count)
        at += count
        return count
    }

    override suspend fun write(bytes: ByteArray) {
        if (chunks.trySend(bytes.copyOf()).isFailure) linkFailure(LinkFailure.CLOSED)
    }

    fun close() {
        chunks.close()
    }
}

private class LoopbackConnection(
    override val input: LoopbackPipe,
    override val output: LoopbackPipe,
) : LinkConnection {
    override fun close() {
        input.close()
        output.close()
    }
}
