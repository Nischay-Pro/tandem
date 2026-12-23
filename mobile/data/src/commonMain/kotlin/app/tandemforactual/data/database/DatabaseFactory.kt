package app.tandemforactual.data.database

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

fun openTandemDatabase(
    builder: RoomDatabase.Builder<TandemDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver(),
): TandemDatabase =
    builder
        .setDriver(driver)
        .addMigrations(KEEP_OUTBOX_14_TO_15)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

fun TandemDatabase.closeDatabase() = close()
