package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ZipArchive
import java.io.File
import kotlin.concurrent.thread

private const val TODAY = "2026-11-21"
internal const val SPLIT_EVERY = 50
private const val PAGE = 2_000
private const val SAMPLE_MILLIS = 2L
private const val NANOS_PER_MILLI = 1_000_000L
private const val MEGABYTE = 1024.0 * 1024.0

/** A copy of the parity budget with [transactions] generated ones, every 50th a split of two parts. */
internal fun largeBudgetFile(transactions: Int): File {
    val zip = File("../data/src/jvmTest/resources/actual/parity-envelope/budget.zip").readBytes()
    val file = File.createTempFile("large-budget", ".sqlite").apply { deleteOnExit() }
    file.writeBytes(ZipArchive.read(zip).getValue("db.sqlite"))
    val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
    val parents =
        "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < $transactions) " +
            "INSERT INTO transactions (id, isParent, acct, category, amount, description, notes, date, cleared, sort_order) " +
            "SELECT printf('t%08d', i), i % $SPLIT_EVERY = 0, (SELECT id FROM accounts LIMIT 1), (SELECT id FROM categories LIMIT 1), " +
            "-(i % 9000) - 1, (SELECT id FROM payees LIMIT 1), 'note ' || i, 20200101 + (i % 1000), i % 2, 1795254959069.0 - i FROM n"
    val parts =
        "WITH RECURSIVE n(i) AS (SELECT $SPLIT_EVERY UNION ALL SELECT i + $SPLIT_EVERY FROM n WHERE i + $SPLIT_EVERY <= $transactions), " +
            "p(k) AS (SELECT 1 UNION ALL SELECT 2) " +
            "INSERT INTO transactions (id, isChild, parent_id, acct, category, amount, description, date, cleared, sort_order) " +
            "SELECT printf('t%08dp%d', i, k), 1, printf('t%08d', i), (SELECT id FROM accounts LIMIT 1), " +
            "(SELECT id FROM categories LIMIT 1), CASE k WHEN 1 THEN -(i % 9000) - 1 ELSE 0 END, (SELECT id FROM payees LIMIT 1), " +
            "20200101 + (i % 1000), i % 2, 1795254959069.0 - i - k FROM n, p"
    db.execute(parents)
    db.execute(parts)
    db.close()
    return file
}

/** Runs [LargeBudgetProjectionMain] in a JVM with [heapMegabytes] of heap and returns its one line of output, or its failure. */
internal fun projectInSmallHeap(
    budget: File,
    heapMegabytes: Int,
): String {
    val java = File(System.getProperty("java.home"), "bin/java").path
    val process =
        ProcessBuilder(
            java,
            "-Xmx${heapMegabytes}m",
            "-Xmn16m",
            "-XX:+UseSerialGC",
            "--enable-native-access=ALL-UNNAMED",
            "-cp",
            System.getProperty("java.class.path"),
            "app.tandemforactual.api.client.LargeBudgetProjectionMain",
            budget.path,
        ).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    process.waitFor()
    return output.trim().lines().last()
}

/** What production does with a downloaded budget: stage its projection, then read it back page by page. */
object LargeBudgetProjectionMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val db = ActualDatabase(BundledSQLiteDriver().open(args.single()))
        val runtime = Runtime.getRuntime()
        var peak = 0L
        val sampler =
            thread(isDaemon = true) {
                while (true) {
                    peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
                    Thread.sleep(SAMPLE_MILLIS)
                }
            }
        val stage = ProjectionStage(db, "group", "generation")
        db.execute(
            "CREATE TABLE IF NOT EXISTS tandem_projection (type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY (type, id))",
        )
        val reader = ActualBudgetReader(db)
        val started = System.nanoTime()
        stage.fill("1") { sink -> reader.forEachRecord(TODAY) { sink(BudgetSyncJson.remoteRecord(it, "group", "generation")) } }
        val stagedMillis = (System.nanoTime() - started) / NANOS_PER_MILLI
        var count = 0L
        var sum = 0L
        var after: Pair<String, String>? = null
        while (true) {
            val page = stage.page(after?.first, after?.second, PAGE)
            page.filter { it.recordType == "transaction" }.forEach {
                count++
                sum += it.amountMinor ?: 0
            }
            if (page.size < PAGE) break
            after = page.last().recordType to page.last().recordId
        }
        sampler.interrupt()
        println("count=$count sum=$sum peakMb=${"%.0f".format(peak / MEGABYTE)} stageMs=$stagedMillis")
        db.close()
    }
}
