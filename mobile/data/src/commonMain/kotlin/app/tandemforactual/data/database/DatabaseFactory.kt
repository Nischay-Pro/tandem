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
        .fallbackToDestructiveMigration(dropAllTables = true)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()

fun TandemDatabase.closeDatabase() = close()
