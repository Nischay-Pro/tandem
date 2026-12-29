package app.tandemforactual.data.actual

import java.io.File
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

private const val START = 1_795_254_060_000L
private const val NEWER_ON_SERVER = 500

/** A budget downloaded as a file whose log the server also holds, plus a few newer messages only the server has. */
class FirstSyncCostTest {
    private fun message(
        index: Int,
        millis: Long,
    ) = CrdtMessage(ActualTimestamp(millis, index % 2, "b41921fa0ca00e7f"), "payees", "p$index", "name", CrdtValue.Text("Payee $index"))

    private fun envelope(message: CrdtMessage) =
        MessageEnvelope(
            message.timestamp.toString(),
            false,
            SyncProtocol.encode(ActualMessage(message.dataset, message.row, message.column, message.value.serialize())),
        )

    private fun seconds(block: () -> Unit): Double {
        val started = System.nanoTime()
        block()
        return (System.nanoTime() - started) / NANOS
    }

    private fun report(text: String) = File(System.getProperty("user.home"), ".cache/tandem/firstsync-stats.txt").appendText(text)

    private fun measure(total: Int) {
        val local = (0 until total).map { message(it, START + it / 2) }
        val newer = (0 until NEWER_ON_SERVER).map { message(total + it, START + 6L * DAY + it) }
        val envelopes = (local + newer).map(::envelope)
        val server = FakeActualServer(envelopes)
        val store = crdtDb()
        try {
            store.db.execute("CREATE INDEX messages_crdt_search ON messages_crdt(dataset, row, column, timestamp)")
            val clock = store.loadClock()
            store.apply(local, clock, false)
            val now = START + 6L * DAY + HOUR
            val threads = ManagementFactory.getThreadMXBean()
            val cpuBefore = threads.currentThreadCpuTime
            val wall = seconds { runBlocking { ActualSyncEngine(store, server, "group", "file", null) { now }.fullSync(clock, null) } }
            val cpu = (threads.currentThreadCpuTime - cpuBefore) / NANOS
            val text = StringBuilder("SYNC total=$total wallSeconds=$wall cpuSeconds=$cpu requests=${server.calls.size} ")
            text.append("sentMB=${server.sentBytes / MB} receivedMB=${server.receivedBytes / MB}\n")
            server.calls.forEachIndexed { i, c -> text.append("  #$i since=${c.since} sent=${c.sent} received=${c.received}\n") }
            report(text.toString())
            assertEquals(total + NEWER_ON_SERVER, server.timestamps.size)

            val decode =
                seconds {
                    envelopes.forEach {
                        val decoded = SyncProtocol.decodeMessage(it.content)
                        CrdtValue.deserialize(decoded.value)
                        ActualTimestamp.parse(it.timestamp)
                    }
                }
            val lookups =
                seconds {
                    local.forEach {
                        store.db.query(
                            "SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp >= ?",
                            it.dataset,
                            it.row,
                            it.column,
                            it.timestamp.toString(),
                        )
                    }
                }
            val batched = seconds { envelopes.map { it.timestamp }.chunked(CHUNK).forEach { store.loggedAmong(it) } }
            val merkle = seconds { MerkleTrie().insertAll(local.map { it.timestamp }) }
            report(
                "PARTS total=$total decodeSeconds=$decode perMessageLookupSeconds=$lookups batchedLookupSeconds=$batched merkleSeconds=$merkle\n",
            )
        } finally {
            store.db.close()
        }
    }

    @Test
    fun twentyThousandMessages() = measure(20_000)

    @Test
    fun oneHundredThousandMessages() = measure(100_000)

    /** The real 51k budget's size; slow, so it runs only by hand with TANDEM_FIRST_SYNC_470K set. */
    @Test
    fun fourHundredSeventyThousandMessages() {
        if (System.getenv("TANDEM_FIRST_SYNC_470K") != null) measure(470_000)
    }

    private companion object {
        const val DAY = 86_400_000L
        const val HOUR = 3_600_000L
        const val MB = 1_000_000L
        const val NANOS = 1_000_000_000.0
        const val CHUNK = 2_000
    }
}
