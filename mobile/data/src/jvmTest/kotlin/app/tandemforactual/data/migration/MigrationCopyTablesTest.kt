package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MigrationCopyTablesTest {
    @Test
    fun onlyTheImportsTablesLeaveTheCopyAndTheirRowsAreOverwritten() {
        val file = createTempFile(suffix = ".sqlite").toFile()
        try {
            val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
            db.execute("CREATE TABLE payees (name TEXT)")
            db.execute("CREATE TABLE migration_staging (payee TEXT)")
            db.execute("""CREATE TABLE "migration_odd""name" (payee TEXT)""")
            db.execute("INSERT INTO migration_staging VALUES ('Northwind Payroll')")
            db.close()

            dropImportTables(file.path)

            val after = ActualDatabase(BundledSQLiteDriver().open(file.path))
            val tables = after.query("SELECT name FROM sqlite_master WHERE type = 'table'").map { it["name"] }
            after.close()
            assertEquals(listOf<Any?>("payees"), tables)
            assertFalse("Northwind Payroll" in file.readBytes().decodeToString())
        } finally {
            file.delete()
        }
    }

    @Test
    fun aFileThatIsNotADatabaseIsLeftAsItWas() {
        val file = createTempFile(suffix = ".sqlite").toFile()
        try {
            val bytes = "not a database".repeat(100).encodeToByteArray()
            file.writeBytes(bytes)
            dropImportTables(file.path)
            assertContentEquals(bytes, file.readBytes())
        } finally {
            file.delete()
        }
    }
}
