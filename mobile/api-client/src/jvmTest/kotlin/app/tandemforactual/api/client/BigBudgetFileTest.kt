package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ZipArchive
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A budget of 120 MB and more unzipped goes download, unzip and install in a process that has 96 MB of heap. */
class BigBudgetFileTest {
    private val directory: File =
        System.getenv("TANDEM_BIG_TEST_DIR")?.let { createTempDirectory(File(it).also(File::mkdirs).toPath(), "big").toFile() }
            ?: createTempDirectory("big").toFile()

    private fun bigBudgetZip(): File {
        val database = directory.resolve("db.sqlite")
        val fixture = ZipArchive.read(File("../data/src/jvmTest/resources/actual/parity-envelope/budget.zip").readBytes())
        database.writeBytes(fixture.getValue("db.sqlite"))
        val db = ActualDatabase(BundledSQLiteDriver().open(database.path))
        db.execute("CREATE TABLE tandem_padding (id INTEGER PRIMARY KEY, v BLOB)")
        db.execute(
            "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < $ROWS) " +
                "INSERT INTO tandem_padding SELECT i, randomblob(300) || zeroblob(700) FROM n",
        )
        db.close()
        val zip = directory.resolve("budget.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            out.putNextEntry(ZipEntry("db.sqlite"))
            database.inputStream().use { it.copyTo(out) }
            out.closeEntry()
            out.putNextEntry(ZipEntry("metadata.json"))
            out.write(fixture.getValue("metadata.json"))
            out.closeEntry()
        }
        return zip
    }

    @Test
    fun aBudgetBiggerThanTheHeapIsDownloadedUnpackedAndInstalled() {
        try {
            runChild(bigBudgetZip())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun runChild(zip: File) {
        assertTrue(directory.resolve("db.sqlite").length() > 120L shl 20, "the budget is over 120 MB unzipped")
        val process =
            ProcessBuilder(
                File(System.getProperty("java.home"), "bin/java").path,
                "-Xmx96m",
                "-Djava.io.tmpdir=${directory.path}",
                "-cp",
                System.getProperty("java.class.path"),
                BigBudgetChain::class.java.name,
                zip.path,
            ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(10, TimeUnit.MINUTES), output)
        assertEquals(0, process.exitValue(), output)
    }

    private companion object {
        const val ROWS = 125_000
    }
}
