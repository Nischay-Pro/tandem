package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val MEGABYTE = 1024.0 * 1024.0
private const val MESSAGES_PER_TRANSACTION = 9
private const val START = 1_795_000_000_000L

/** The reply of a server whose budget file is empty and whose whole content is in the message log, as a body file. */
internal fun firstSyncBody(
    transactions: Int,
    encrypted: Boolean,
    directory: File,
): File {
    val cipher = FirstSyncCipher()
    var counter = 0L
    val timestamps = ArrayList<ActualTimestamp>()
    val envelopes = ArrayList<MessageEnvelope>(transactions * MESSAGES_PER_TRANSACTION)

    fun add(
        row: String,
        column: String,
        value: CrdtValue,
    ) {
        val timestamp = ActualTimestamp(START + counter / 50, (counter % 50).toInt(), "0123456789abcdef")
        counter++
        timestamps += timestamp
        val binary = SyncProtocol.encode(ActualMessage("transactions", row, column, value.serialize()))
        envelopes +=
            if (encrypted) {
                MessageEnvelope(timestamp.toString(), true, SyncProtocol.encode(cipher.encrypt(binary)))
            } else {
                MessageEnvelope(timestamp.toString(), false, binary)
            }
    }
    repeat(transactions) {
        val row = "t%08d".format(it)
        add(row, "id", CrdtValue.Text(row))
        add(row, "acct", CrdtValue.Text("account-1"))
        add(row, "amount", CrdtValue.Number(-(it % 9000) - 1.0))
        add(row, "date", CrdtValue.Number(20_200_101.0 + it % 1000))
        add(row, "description", CrdtValue.Text("payee-1"))
        add(row, "category", CrdtValue.Text("category-1"))
        add(row, "notes", CrdtValue.Text("note $it"))
        add(row, "cleared", CrdtValue.Number((it % 2).toDouble()))
        add(row, "sort_order", CrdtValue.Number(1_795_254_959_069.0 - it))
    }
    val merkle =
        MerkleTrie()
            .insertAll(timestamps)
            .prune()
            .toJson()
            .toString()
    return File.createTempFile("first-sync", ".bin", directory).also { it.writeBytes(SyncProtocol.encode(SyncResponse(envelopes, merkle))) }
}

internal class FirstSyncCipher : ActualMessageCipher {
    override val keyId = "key-1"

    override fun encrypt(plaintext: ByteArray) =
        EncryptedData(
            byteArrayOf(1),
            byteArrayOf(2),
            plaintext
                .map {
                    (it.toInt() xor 0x5a).toByte()
                }.toByteArray(),
        )

    override fun decrypt(data: EncryptedData) = data.data.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
}

/** Replays [firstSyncBody] into a budget and prints how many cells it wrote and the largest heap it used. */
object FirstSyncMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val body = File(args[0])
        val encrypted = args[1].toBoolean()
        val entries = ZipArchive.read(File("../data/src/jvmTest/resources/actual/parity-envelope/budget.zip").readBytes())
        val file = File.createTempFile("first-sync-db", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        db.execute("DELETE FROM messages_crdt")
        db.execute("DELETE FROM messages_clock")
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val runtime = Runtime.getRuntime()
        var peak = 0L
        val sampler =
            thread(isDaemon = true) {
                while (true) {
                    peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
                    Thread.sleep(2)
                }
            }
        val cipher = if (encrypted) FirstSyncCipher() else null
        val transport =
            ActualSyncTransport {
                SyncProtocol.decodeResponseFile(
                    body.copyTo(File.createTempFile("first-sync-reply", ".bin", body.parentFile), overwrite = true).path,
                )
            }
        val started = System.nanoTime()
        val received =
            runBlocking {
                ActualSyncEngine(store, transport, "group", "file", cipher, now = { START + 1_000_000 }).fullSync(clock, null).received
            }
        val rows = db.first("SELECT count(*) AS n FROM transactions")?.get("n")
        println(
            "received=$received rows=$rows peakMb=${"%.0f".format(
                peak / MEGABYTE,
            )} seconds=${(System.nanoTime() - started) / 1_000_000_000}",
        )
        file.delete()
        System.exit(0)
    }
}

/** A first sync of 459,000 messages, the log of 51,000 transactions, runs in a heap smaller than the log itself. */
class FirstSyncGuardTest {
    private fun run(
        body: File,
        encrypted: Boolean,
        directory: File,
    ): Pair<Int, String> {
        val printed = directory.resolve("printed-$encrypted.log")
        val process =
            ProcessBuilder(
                File(System.getProperty("java.home"), "bin/java").path,
                "-Xmx${HEAP_MEGABYTES}m",
                "-Xmn16m",
                "-XX:+UseSerialGC",
                "--enable-native-access=ALL-UNNAMED",
                "-Djava.io.tmpdir=${directory.path}",
                "-cp",
                System.getProperty("java.class.path"),
                FirstSyncMain::class.java.name,
                body.path,
                encrypted.toString(),
            ).redirectErrorStream(true).redirectOutput(printed).start()
        val finished = process.waitFor(CHILD_MINUTES, TimeUnit.MINUTES)
        if (!finished) process.destroyForcibly()
        val output = printed.readText()
        check(finished) { "The child did not finish in $CHILD_MINUTES minutes: ${output.takeLast(CHILD_TAIL)}" }
        return process.exitValue() to
            (
                output.lines().lastOrNull { it.contains("peakMb") } ?: output
                    .trim()
                    .lines()
                    .takeLast(6)
                    .joinToString("\n")
            )
    }

    @Test
    fun aFirstSyncOfTheWholeLogFitsASmallHeapPlainAndEncrypted() {
        val directory =
            createTempDirectory(
                File("${System.getProperty("user.home")}/.cache/tandem").also(File::mkdirs).toPath(),
                "first-sync",
            ).toFile()
        try {
            listOf(false, true).forEach { encrypted ->
                val (code, last) = run(firstSyncBody(TRANSACTIONS, encrypted, directory), encrypted, directory)
                println("DBG FIRST SYNC encrypted=$encrypted: $last")
                assertEquals(0, code, last)
                assertTrue(last.contains("received=${TRANSACTIONS * MESSAGES_PER_TRANSACTION}"), last)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private companion object {
        const val TRANSACTIONS = 51_000
        const val HEAP_MEGABYTES = 96
        const val CHILD_MINUTES = 10L
        const val CHILD_TAIL = 2_000
    }
}
