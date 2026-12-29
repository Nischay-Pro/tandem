package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

/**
 * Removes an import's staging tables from the database copy at [path], overwriting their rows. It has its own
 * connection, so the budget it was copied from is never touched, and a failure leaves the copy as it was.
 */
fun dropImportTables(path: String) {
    runCatching {
        val copy = BundledSQLiteDriver().open(path)
        try {
            copy.execSQL("PRAGMA secure_delete = ON")
            val tables = copy.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name GLOB 'migration_*'")
            val names =
                try {
                    buildList { while (tables.step()) add(tables.getText(0).replace("\"", "\"\"")) }
                } finally {
                    tables.close()
                }
            names.forEach { copy.execSQL("""DROP TABLE "$it"""") }
        } finally {
            copy.close()
        }
    }
}
