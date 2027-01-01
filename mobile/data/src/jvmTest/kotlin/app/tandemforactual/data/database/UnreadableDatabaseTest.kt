package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class UnreadableDatabaseTest {
    @Test
    fun aDatabaseWithNoWayUpFailsToOpenAndKeepsEverything() =
        inFolder { folder ->
            // 99 is a newer app's, the others are older than any migration.
            for (version in listOf(1, 10, 11, 99)) {
                val file = File(folder, "v$version.db")
                writeOtherDatabase(file, version)

                val database = open(file)
                try {
                    assertFailsWith<IllegalStateException>("version $version") { database.appPreferenceDao().readAll() }
                } finally {
                    database.close()
                }

                assertEquals(listOf("unsent"), notes(file), "version $version")
                assertEquals(version.toString(), value(file, "PRAGMA user_version"), "version $version")
            }
        }

    @Test
    fun onlyAnOlderOrNewerFileThanTheMigrationsReachIsAProblem() =
        inFolder { folder ->
            val expected =
                mapOf(
                    0 to null,
                    1 to DatabaseProblem.TOO_OLD,
                    OLDEST_UPGRADABLE_SCHEMA - 1 to DatabaseProblem.TOO_OLD,
                    OLDEST_UPGRADABLE_SCHEMA to null,
                    SCHEMA_VERSION to null,
                    SCHEMA_VERSION + 1 to DatabaseProblem.TOO_NEW,
                )
            expected.forEach { (version, problem) ->
                val file = File(folder, "v$version.db")
                writeOtherDatabase(file, version)
                assertEquals(problem, databaseProblem(file.path), "version $version")
            }
            assertNull(databaseProblem(File(folder, "missing.db").path))
            assertEquals(false, File(folder, "missing.db").exists())
            val garbage = File(folder, "garbage.db").apply { writeText("not a database, though long enough to be read as one".repeat(20)) }
            assertNull(databaseProblem(garbage.path))
        }

    @Test
    fun aDatabaseKeptAsideIsWholeAndANewOneTakesItsPlace() =
        inFolder { folder ->
            val file = File(folder, "tandem.db")
            writeOtherDatabase(file, 11)
            val earlier = File(folder, "tandem.db.kept-1").apply { writeText("kept before") }

            keepDatabaseAside(file.path)

            val kept = File(folder, "tandem.db.kept-2")
            assertEquals(listOf("unsent"), notes(kept))
            assertContentEquals("kept before".encodeToByteArray(), earlier.readBytes())
            assertEquals(false, file.exists())
            assertNull(databaseProblem(file.path))
            val database = open(file)
            try {
                assertEquals(emptyList(), database.appPreferenceDao().readAll())
            } finally {
                database.close()
            }
        }

    @Test
    fun writesStillInTheLogMoveWithTheFile() =
        inFolder { folder ->
            val live = File(folder, "live.db")
            val file = File(folder, "tandem.db")
            val connection = BundledSQLiteDriver().open(live.path)
            try {
                connection.execSQL("PRAGMA journal_mode = WAL")
                connection.execSQL("CREATE TABLE notes (text TEXT)")
                connection.execSQL("INSERT INTO notes VALUES ('unsent')")
                // As a process that was killed leaves them: the row is only in the log.
                listOf("", "-wal").forEach { File(live.path + it).copyTo(File(file.path + it)) }
            } finally {
                connection.close()
            }

            keepDatabaseAside(file.path)

            assertEquals(listOf("unsent"), notes(File(folder, "tandem.db.kept-1")))
            assertEquals(false, File(file.path + "-wal").exists())
        }

    private fun inFolder(block: suspend (File) -> Unit) =
        runBlocking {
            val folder = createTempDirectory("tandem-unreadable-").toFile()
            try {
                block(folder)
            } finally {
                folder.deleteRecursively()
            }
        }

    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private fun writeOtherDatabase(
        file: File,
        version: Int,
    ) {
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            listOf(
                "CREATE TABLE notes (text TEXT)",
                "INSERT INTO notes VALUES ('unsent')",
                "PRAGMA user_version = $version",
            ).forEach(connection::execSQL)
        } finally {
            connection.close()
        }
    }

    private fun notes(file: File) = listOf(value(file, "SELECT text FROM notes"))

    private fun value(
        file: File,
        sql: String,
    ): String {
        val connection = BundledSQLiteDriver().open(file.path)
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
}
