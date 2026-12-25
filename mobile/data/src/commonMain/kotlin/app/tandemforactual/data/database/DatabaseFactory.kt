package app.tandemforactual.data.database

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

fun openTandemDatabase(
    builder: RoomDatabase.Builder<TandemDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): TandemDatabase =
    builder
        .setDriver(OverwritingDriver(driver))
        .addMigrations(KEEP_OUTBOX_14_TO_15, INDEX_SPLIT_PARTS_15_TO_16, ADD_DRAFT_PHOTOS_16_TO_17)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

fun TandemDatabase.closeDatabase() = close()

/** Has SQLite overwrite what it deletes, so a removed budget can't be read from the file any more. */
private class OverwritingDriver(
    private val driver: SQLiteDriver,
) : SQLiteDriver by driver {
    override fun open(fileName: String): SQLiteConnection = driver.open(fileName).also { it.execSQL("PRAGMA secure_delete = ON") }
}
