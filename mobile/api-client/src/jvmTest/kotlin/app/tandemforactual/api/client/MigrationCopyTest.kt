package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.migration.MigrationStagingStore
import app.tandemforactual.data.migration.dropImportTables
import app.tandemforactual.data.migration.streamingCsvReaderOf
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking

private const val IMPORT_TABLES = "SELECT name FROM sqlite_master WHERE name GLOB 'migration_*'"

/** Six hundred transfers, so the import takes more than one page. */
private fun transfers(): ByteArray {
    val sent = (1..600).map { "Joint Checking,11/07/2026,Transfer : Rainy Day,,,$it.00,0" }
    val received = (1..600).map { "Rainy Day,11/07/2026,Transfer : Joint Checking,,,0,$it.00" }
    return register(*(sent + received).toTypedArray())
}

/** What else reaches a budget's file while an import is using it. */
class MigrationCopyTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    private fun <T> opened(
        bytes: ByteArray,
        block: (ActualDatabase) -> T,
    ): T {
        val file = File.createTempFile("backup", ".sqlite").apply { writeBytes(bytes) }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        return try {
            block(db)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun openingTheBudgetAgainDuringAnImportLeavesItWhole(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            var opens = 0

            val result =
                client.importMigrationToBudget("group", null, MigrationSource.YNAB, transfers()) {
                    runBlocking { migrationClient(server, files).budget("group", null) }
                    opens++
                }

            assertEquals(1200, result.transactionsImported)
            assertEquals(3, opens)
            val db = client.budget("group", null).db
            assertEquals(FIXTURE_LINKED + 1200, db.query(LINKED_ROWS).size)
            assertEquals(FIXTURE_HALF_LINKED, db.query(HALF_LINKED_ROWS).size)
        }

    @Test
    fun aBackupMadeDuringAnImportHoldsNoImportTables(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val budget = client.budget("group", null)
            val copies = mutableListOf<ByteArray>()

            val result =
                client.importMigrationToBudget("group", null, MigrationSource.YNAB, transfers()) {
                    runBlocking { copies += budget.snapshot(files, "group") }
                }

            assertEquals(1200, result.transactionsImported)
            assertEquals(3, copies.size)
            copies.forEach { copy -> opened(copy) { assertEquals(0, it.query(IMPORT_TABLES).size) } }
        }

    @Test
    fun aCopyThatCannotBeCleanedIsLeftAsItIs() {
        val file = File.createTempFile("backup", ".sqlite").apply { writeText("not a database") }

        dropImportTables(file.path)

        assertEquals("not a database", file.readText())
        file.delete()
    }

    @Test
    fun aBackupAfterACrashedImportHoldsNoneOfItsRows(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val budget = client.budget("group", null)
            MigrationStagingStore(budget.db).stageCsv(
                streamingCsvReaderOf(
                    register("Checking,11/07/2026,Quillfeather Traders,,,5.00,0").decodeToString(),
                ),
                MigrationSource.YNAB,
            )

            val copy = budget.snapshot(files, "group")

            opened(copy) { assertEquals(0, it.query(IMPORT_TABLES).size) }
            assertFalse(copy.decodeToString().contains("Quillfeather"))
            assertEquals(1, budget.db.query("SELECT seq FROM migration_staging").size)
        }
}
