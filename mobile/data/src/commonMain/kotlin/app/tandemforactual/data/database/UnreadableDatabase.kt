package app.tandemforactual.data.database

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/** The oldest version [TANDEM_MIGRATIONS] leads from. */
const val OLDEST_UPGRADABLE_SCHEMA = 12

/** Why this version of the app can't open a database file that is on the device. */
enum class DatabaseProblem { TOO_OLD, TOO_NEW }

/** What keeps the database at [path] from opening, or null when nothing does or there is none. Changes nothing in it. */
fun databaseProblem(
    path: String,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): DatabaseProblem? {
    if (!SystemFileSystem.exists(Path(path))) return null
    val version =
        try {
            driver.firstValue(path, "PRAGMA user_version").toInt()
        } catch (_: Exception) {
            // A file that can't be read now says nothing about its version.
            return null
        }
    return when {
        version > SCHEMA_VERSION -> DatabaseProblem.TOO_NEW
        version in 1..<OLDEST_UPGRADABLE_SCHEMA -> DatabaseProblem.TOO_OLD
        else -> null
    }
}

/** Renames the database at [path], so that a new one takes its place while everything in it is kept. */
fun keepDatabaseAside(
    path: String,
    driver: SQLiteDriver = BundledSQLiteDriver(),
) {
    // Leaving write-ahead logging folds the log into the file, so one rename moves all of it.
    driver.firstValue(path, "PRAGMA journal_mode = DELETE")
    val kept = generateSequence(1, Int::inc).map { Path("$path.kept-$it") }.first { !SystemFileSystem.exists(it) }
    SystemFileSystem.atomicMove(Path(path), kept)
}

private fun SQLiteDriver.firstValue(
    path: String,
    sql: String,
): String {
    val connection = open(path)
    try {
        val statement = connection.prepare(sql)
        try {
            statement.step()
            return statement.getText(0)
        } finally {
            statement.close()
        }
    } finally {
        connection.close()
    }
}
