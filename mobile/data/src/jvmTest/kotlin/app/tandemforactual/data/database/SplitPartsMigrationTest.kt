package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** An upgrade from schema 15 reads which split each stored part belongs to from its body, and keeps everything else. */
class SplitPartsMigrationTest {
    @Test
    fun upgradingFromFifteenFindsEveryPartOfASplit() =
        runBlocking {
            val file = File.createTempFile("tandem-parts-15-", ".db").apply { delete() }
            try {
                val created = open(file)
                created.appPreferenceDao().readAll()
                created.close()
                writeVersionFifteen(file)

                val database = open(file)
                try {
                    val dao = database.budgetRecordDao()
                    assertEquals(
                        listOf("camel", "gone", "local", "snake", "split/prefixed"),
                        dao.findSplitChildren("budget", "split").map { it.recordId }.sorted(),
                    )
                    assertEquals(listOf("broken/prefixed"), dao.findSplitChildren("budget", "broken").map { it.recordId })
                    assertEquals(emptyList(), dao.findSplitChildren("budget", ""))
                    assertEquals(emptyList(), dao.findSplitChildren("budget", "  "))
                } finally {
                    database.close()
                }
            } finally {
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private fun writeVersionFifteen(file: File) {
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            listOf(
                "DROP INDEX index_budget_records_budgetId_recordType_amountMinor",
                "ALTER TABLE budget_records DROP COLUMN searchText",
                "ALTER TABLE budget_records DROP COLUMN searchTags",
                "DROP INDEX index_budget_records_budgetId_recordType_parentId",
                "ALTER TABLE budget_records DROP COLUMN parentId",
                row("snake", remote = """{"id":"snake","parent_id":"split"}"""),
                row("camel", remote = """{"id":"camel","parentId":"split"}"""),
                row("local", remote = """{"id":"local","parent_id":"other"}""", local = """{"id":"local","parentId":"split"}"""),
                row("plain", remote = """{"id":"plain","parent_id":null}"""),
                row("blank", remote = """{"id":"blank","parent_id":""}"""),
                row("split", remote = """{"id":"split","is_parent":true}"""),
                row("invalid", remote = "not json"),
                row("split/prefixed", remote = """{"id":"split/prefixed"}"""),
                row("broken/prefixed", remote = "not json"),
                row("spaced", remote = """{"id":"spaced","parent_id":"  "}"""),
                row("gone", remote = """{"id":"gone","parent_id":"split"}""", deleted = true),
                "INSERT INTO budget_records (budgetId, recordType, recordId, remoteJson, localDeleted, remoteDeleted, " +
                    """syncGeneration) VALUES ('budget', 'payee', 'a/b', '{"parent_id":"split"}', 0, 0, 'g')""",
                "UPDATE room_master_table SET identity_hash = '$VERSION_15_IDENTITY'",
                "PRAGMA user_version = 15",
            ).forEach(connection::execSQL)
        } finally {
            connection.close()
        }
    }

    private fun row(
        id: String,
        remote: String,
        local: String? = null,
        deleted: Boolean = false,
    ) = "INSERT INTO budget_records (budgetId, recordType, recordId, remoteJson, localJson, localDeleted, remoteDeleted, " +
        "syncGeneration) VALUES ('budget', 'transaction', '$id', '$remote', ${local?.let {
            "'$it'"
        } ?: "NULL"}, 0, ${if (deleted) 1 else 0}, 'g')"

    private companion object {
        const val VERSION_15_IDENTITY = "5177cb38d3d9bfe1195013fbd4af14ca"
    }
}
