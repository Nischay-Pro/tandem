package app.tandemforactual.api.client

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessage
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.MessageEnvelope
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.observeRecentRecords
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.observeSearchableTransactions
import app.tandemforactual.data.store.observeTransactionCount
import app.tandemforactual.data.store.observeUncategorizedTransactions
import java.io.File
import java.lang.management.ManagementFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.management.ObjectName
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val MEGABYTE = 1024.0 * 1024.0
private const val MESSAGES_PER_TRANSACTION = 9
private const val CLOCK_START = 1_795_000_000_000L
private const val SAMPLE_MILLIS = 2L
private const val DESCRIBE_AT_MEGABYTES = 90
private const val STACK_ROWS = 14
private const val HISTOGRAM_ROWS = 8
private const val HISTOGRAM_HEADER = 2
private const val CHILD_MINUTES = 10L
private const val CHILD_TAIL = 2_000
private const val FULL_GC_ROWS = 6
private const val ERROR_LINES = 8
private val SHOWN_WORDS = listOf("peakMb", "Error", "Exception")
private const val SETTLE_MILLIS = 60_000L
private const val POLL_MILLIS = 20L
private const val EXPECTED_OBSERVERS = 11

/** The record types the session observes, spelled as the app stores them. */
private val OBSERVED = listOf("account", "account-group", "schedule", "rule", "payee", "category", "category-group")

/** Where the big files of the chain test go: a folder of the test run's choosing, never the shared temporary folder. */
internal fun wholeChainDirectory(): File =
    File(System.getenv("TANDEM_BIG_TEST_DIR") ?: "${System.getProperty("user.home")}/.cache/tandem/whole-chain")
        .also(File::mkdirs)
        .let {
            kotlin.io.path
                .createTempDirectory(it.toPath(), "chain")
                .toFile()
        }

/**
 * What a server holds for a budget with [transactions] transactions in its file and as many more only in the message
 * log: the zipped file, and the reply to the first sync, which carries the whole log.
 */
internal fun wholeChainFiles(
    transactions: Int,
    logTransactions: Int,
    directory: File,
): Pair<File, File> {
    val budget = largeBudgetFile(transactions)
    ActualDatabase(BundledSQLiteDriver().open(budget.path)).also {
        it.execute("DELETE FROM messages_crdt")
        it.execute("DELETE FROM messages_clock")
        it.close()
    }
    val fixture = ZipArchive.read(File("../data/src/jvmTest/resources/actual/parity-envelope/budget.zip").readBytes())
    val zip = directory.resolve("budget.zip")
    ZipOutputStream(zip.outputStream().buffered()).use { out ->
        out.putNextEntry(ZipEntry("db.sqlite"))
        budget.inputStream().use { it.copyTo(out) }
        out.closeEntry()
        out.putNextEntry(ZipEntry("metadata.json"))
        out.write(fixture.getValue("metadata.json"))
        out.closeEntry()
    }
    budget.delete()
    return zip to directory.resolve("sync-reply.bin").also { logReply(logTransactions, it) }
}

private const val RESPONSE_MESSAGES_TAG = 0x0A
private const val RESPONSE_MERKLE_TAG = 0x12
private const val VARINT_MORE = 0x80
private const val VARINT_BITS = 0x7F
private const val BATCH_TRANSACTIONS = 1_000

private fun java.io.OutputStream.field(
    tag: Int,
    bytes: ByteArray,
) {
    write(tag)
    var length = bytes.size
    while (length >= VARINT_MORE) {
        write(length and VARINT_BITS or VARINT_MORE)
        length = length ushr VARINT_BITS_SHIFT
    }
    write(length)
    write(bytes)
}

private const val VARINT_BITS_SHIFT = 7

/** Writes the reply to the first sync, a log of [transactions] transactions, to [file] as it generates it, so none of it is held. */
private fun logReply(
    transactions: Int,
    file: File,
) {
    var count = 0L
    var merkle = MerkleTrie()
    file.outputStream().buffered().use { out ->
        (0 until transactions).chunked(BATCH_TRANSACTIONS).forEach { batch ->
            val timestamps = ArrayList<ActualTimestamp>(batch.size * MESSAGES_PER_TRANSACTION)

            fun add(
                row: String,
                column: String,
                value: CrdtValue,
            ) {
                val timestamp = ActualTimestamp(CLOCK_START + count / 50, (count % 50).toInt(), "0123456789abcdef")
                count += 1
                timestamps += timestamp
                val message = ActualMessage("transactions", row, column, value.serialize())
                val envelope = MessageEnvelope(timestamp.toString(), false, SyncProtocol.encode(message))
                out.field(RESPONSE_MESSAGES_TAG, SyncProtocol.encode(envelope))
            }
            batch.forEach {
                val row = "n%08d".format(it)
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
            merkle = merkle.insertAll(timestamps)
        }
        val finished = merkle.prune().toJson().toString()
        out.field(RESPONSE_MERKLE_TAG, finished.toByteArray())
    }
}

/** Runs [WholeChainMain] with [heapMegabytes] of heap; its exit code and what it printed, with the full collections of its GC log. */
internal fun runWholeChain(
    zip: File,
    reply: File,
    heapMegabytes: Int,
    directory: File,
): Pair<Int, String> {
    val gcLog = directory.resolve("gc-$heapMegabytes.log")
    val printed = directory.resolve("output-$heapMegabytes.log")
    val process =
        ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path,
            "-Xmx${heapMegabytes}m",
            "-Xmn16m",
            "-XX:+UseSerialGC",
            "-Xlog:gc:file=${gcLog.path}",
            "--enable-native-access=ALL-UNNAMED",
            "-Djava.io.tmpdir=${directory.path}",
            "-cp",
            System.getProperty("java.class.path"),
            WholeChainMain::class.java.name,
            zip.path,
            reply.path,
        ).redirectErrorStream(true).redirectOutput(printed).start()
    val finished = process.waitFor(CHILD_MINUTES, TimeUnit.MINUTES)
    if (!finished) process.destroyForcibly().waitFor()
    val output = printed.readText()
    check(finished) { "No end after $CHILD_MINUTES minutes: ${output.takeLast(CHILD_TAIL)}" }
    val fullCollections =
        gcLog
            .takeIf(File::exists)
            ?.readLines()
            .orEmpty()
            .filter { "Pause Full" in it }
            .takeLast(FULL_GC_ROWS)
    val shown =
        output.lines().filter { line ->
            line.startsWith("PHASE") || line.startsWith("HIST") || SHOWN_WORDS.any { it in line }
        }
    val rows = shown.ifEmpty { output.trim().lines().takeLast(ERROR_LINES) }
    return process.exitValue() to (rows + fullCollections.map { "GC $it" }).joinToString(" | ")
}

/**
 * A first download as the app runs it: the file from the server is unzipped and installed, the first sync replays the
 * message log, the projection is paged into Room and the observers a session starts read it all, in one small heap.
 */
object WholeChainMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val runtime = Runtime.getRuntime()
        var peak = 0L
        thread(isDaemon = true) {
            var described = false
            while (true) {
                val used = runtime.totalMemory() - runtime.freeMemory()
                peak = maxOf(peak, used)
                if (!described && used > DESCRIBE_AT_MEGABYTES * MEGABYTE) {
                    described = true
                    phase("over $DESCRIBE_AT_MEGABYTES MB")
                    Thread
                        .getAllStackTraces()
                        .values
                        .filter { trace ->
                            trace.any { it.className.startsWith("app.tandem") }
                        }.forEach { trace ->
                            println(
                                "HIST STACK " +
                                    trace
                                        .take(
                                            STACK_ROWS,
                                        ).joinToString(
                                            " < ",
                                        ) { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" },
                            )
                        }
                }
                Thread.sleep(SAMPLE_MILLIS)
            }
        }
        val server =
            FakeActualServer().apply {
                downloadFile = File(args[0])
                syncReplyFile = File(args[1])
            }
        val rows =
            runBlocking {
                val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
                client.signInWithPassword("https://budget.example", "test", "Phone")
                val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val seen = Observed()
                val observers = launch(Dispatchers.IO) { observe(repository, seen) }
                val budget = client.budget("group")
                phase("download, unzip, install")
                budget.synchronize()
                phase("log replay")
                BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(client)).synchronize("group")
                phase("projection and Room")
                val stored = repository.countVisibleRecords("group", "transaction")
                withTimeout(SETTLE_MILLIS) { while (!seen.caughtUp(stored.toInt())) delay(POLL_MILLIS) }
                phase("observers settled")
                observers.cancel()
                stored
            }
        println("transactions=$rows peakMb=${"%.0f".format(peak / MEGABYTE)}")
        exitProcess(0)
    }

    /** Prints what is live at the end of a phase: a full collection, then the largest classes. */
    private fun phase(name: String) {
        val histogram =
            ManagementFactory.getPlatformMBeanServer().invoke(
                ObjectName("com.sun.management:type=DiagnosticCommand"),
                "gcClassHistogram",
                arrayOf<Any>(emptyArray<String>()),
                arrayOf("[Ljava.lang.String;"),
            ) as String
        val runtime = Runtime.getRuntime()
        val live = (runtime.totalMemory() - runtime.freeMemory()) / MEGABYTE
        println("PHASE $name uptimeMs=${ManagementFactory.getRuntimeMXBean().uptime} liveMb=${"%.0f".format(live)}")
        histogram
            .lines()
            .drop(HISTOGRAM_HEADER)
            .take(HISTOGRAM_ROWS)
            .forEach { println("HIST   $it") }
    }

    /** What each observer has delivered: that it emitted at all, and how many transactions the full list carried last. */
    private class Observed {
        val emitted: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val searchable = AtomicInteger(-1)

        fun caughtUp(transactions: Int): Boolean = emitted.size == EXPECTED_OBSERVERS && searchable.get() == transactions
    }

    private suspend fun observe(
        repository: LocalBudgetRepository,
        seen: Observed,
    ) = coroutineScope {
        launch { repository.observeRecentRecords("group", "transaction", 50).collect { seen.emitted += "recent" } }
        launch { repository.observeUncategorizedTransactions("group").collect { seen.emitted += "uncategorized" } }
        launch { repository.observeTransactionCount("group").collect { seen.emitted += "count" } }
        launch {
            repository.observeSearchableTransactions("group").collect {
                seen.emitted += "searchable"
                seen.searchable.set(it.size)
            }
        }
        OBSERVED.forEach { type -> launch { repository.observeRecords("group", type).collect { seen.emitted += type } } }
    }
}
