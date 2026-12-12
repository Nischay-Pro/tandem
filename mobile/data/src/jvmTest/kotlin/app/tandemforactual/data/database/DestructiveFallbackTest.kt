package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class DestructiveFallbackTest {
    @Test
    fun databasesFromOtherSchemaVersionsAreWipedAndRecreated() =
        runBlocking {
            for (version in listOf(1, 2, 12, 99)) {
                val file = File.createTempFile("tandem-fallback-$version-", ".db").apply { delete() }
                try {
                    writeOldDatabase(file.path, version)

                    val database =
                        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))
                    try {
                        assertNull(database.outboxDao().find("old-edit"), "version $version")
                        database.appPreferenceDao().putAll(listOf(AppPreferenceEntity("theme", "dark")))
                        assertEquals(listOf(AppPreferenceEntity("theme", "dark")), database.appPreferenceDao().readAll())
                    } finally {
                        database.close()
                    }

                    val connection = BundledSQLiteDriver().open(file.path)
                    try {
                        assertEquals(13L, connection.longValue("PRAGMA user_version"), "version $version")
                        assertEquals(0L, connection.longValue("SELECT COUNT(*) FROM sqlite_master WHERE name = 'legacy_cache'"))
                        assertEquals(0L, connection.longValue("SELECT COUNT(*) FROM sync_outbox"))
                    } finally {
                        connection.close()
                    }
                } finally {
                    listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
                }
            }
        }

    private fun writeOldDatabase(
        path: String,
        version: Int,
    ) {
        val connection = BundledSQLiteDriver().open(path)
        try {
            listOf(
                "CREATE TABLE sync_outbox (operationId TEXT NOT NULL PRIMARY KEY, legacyColumn TEXT)",
                "INSERT INTO sync_outbox VALUES ('old-edit', 'unsynced')",
                "CREATE TABLE legacy_cache (id TEXT)",
                "CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
                "INSERT INTO room_master_table VALUES (42, 'old-identity-hash')",
                "PRAGMA user_version = $version",
            ).forEach { sql -> connection.prepare(sql).use { it.step() } }
        } finally {
            connection.close()
        }
    }

    private fun SQLiteConnection.longValue(sql: String): Long =
        prepare(sql).use { statement ->
            statement.step()
            statement.getLong(0)
        }
}
