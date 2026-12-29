package app.tandemforactual.data.actual

import java.util.TreeMap

/** Answers sync requests the way an Actual server does: the reply holds what it had after `since` before the request's own messages. */
internal class FakeActualServer(
    initial: List<MessageEnvelope> = emptyList(),
) : ActualSyncTransport {
    class Call(
        val since: String,
        val sent: Int,
        val sentBytes: Long,
        val received: Int,
        val receivedBytes: Long,
    )

    private val stored = TreeMap<String, MessageEnvelope>()
    private var merkle = MerkleTrie()
    val calls = mutableListOf<Call>()

    /** Runs before request number `index` is read, as another device writing to the server in between two requests. */
    var otherDevices: (index: Int) -> List<MessageEnvelope> = { emptyList() }

    /** Requests the server handles whose reply never reaches the phone. */
    var lostReplies: Set<Int> = emptySet()

    /** Requests that never reach the server. */
    var lostRequests: Set<Int> = emptySet()

    var requests = 0
        private set

    init {
        insert(initial)
    }

    val timestamps: Set<String> get() = stored.keys

    val sentBytes get() = calls.sumOf { it.sentBytes }
    val receivedBytes get() = calls.sumOf { it.receivedBytes }

    private fun insert(messages: List<MessageEnvelope>) {
        val fresh = messages.filter { stored.putIfAbsent(it.timestamp, it) == null }
        merkle = merkle.insertAll(fresh.map { checkNotNull(ActualTimestamp.parse(it.timestamp)) }).prune()
    }

    override suspend fun sync(request: SyncRequest): SyncResponse {
        val index = requests++
        insert(otherDevices(index))
        check(index !in lostRequests) { "The connection was lost before request $index" }
        val reply = stored.tailMap(request.since, false).values.toList()
        insert(request.messages)
        calls += Call(request.since, request.messages.size, request.messages.sumOf(::size), reply.size, reply.sumOf(::size))
        check(index !in lostReplies) { "The connection was lost after request $index" }
        return SyncResponse(reply, merkle.toJson().toString())
    }

    private fun size(envelope: MessageEnvelope): Long = (envelope.content.size + envelope.timestamp.length + ENVELOPE_BYTES).toLong()

    private companion object {
        const val ENVELOPE_BYTES = 16
    }
}
