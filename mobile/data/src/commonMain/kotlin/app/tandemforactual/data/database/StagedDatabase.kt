package app.tandemforactual.data.database

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import app.tandemforactual.data.actual.ActualDatabase
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

private const val SQLITE_HEADER = "SQLite format 3\u0000"

/** Refuses a staged file that isn't a readable SQLite database, before a copy it would replace is touched. */
fun checkStagedDatabase(
    path: String,
    driver: SQLiteDriver,
) {
    val file = Path(path)
    val size = (SystemFileSystem.metadataOrNull(file) ?: refuse("The downloaded Actual database is missing.")).size
    if (size == 0L) return
    val header = SystemFileSystem.source(file).buffered().use { it.readByteArray(minOf(size, SQLITE_HEADER.length.toLong()).toInt()) }
    if (header.decodeToString() != SQLITE_HEADER) refuse("The downloaded file isn't an Actual database.")
    var db: ActualDatabase? = null
    try {
        db = ActualDatabase(driver.open(path))
        db.first("SELECT count(*) AS tables FROM sqlite_master")
    } catch (error: SQLiteException) {
        refuse("The downloaded file isn't an Actual database.", error)
    } finally {
        db?.close()
    }
}

private fun refuse(
    message: String,
    cause: Throwable? = null,
): Nothing = throw BrokenDownloadException(message, cause)

/** The staged file isn't an Actual database: a damaged or incomplete download, not a problem with this device's storage. */
class BrokenDownloadException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)
