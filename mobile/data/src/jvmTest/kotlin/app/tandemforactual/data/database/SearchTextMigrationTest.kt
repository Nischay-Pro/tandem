package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.data.store.ActivitySearchText
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.searchActivityPage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** An upgrade from schema 16 keeps every row and every edit still waiting, and the first search fills in the folded notes. */
class SearchTextMigrationTest {
    @Test
    fun upgradingFromSixteenKeepsWaitingEditsAndFillsTheSearchColumnsOnTheFirstSearch() =
        runBlocking {
            val file = File.createTempFile("tandem-search-16-", ".db").apply { delete() }
            try {
                val created = open(file)
                created.appPreferenceDao().readAll()
                created.close()
                writeVersionSixteen(file)

                val database = open(file)
                try {
                    val repository = LocalBudgetRepository(database) { 100L }
                    val spec = ActivitySearchSpec(text = ActivitySearchText("cafe"))
                    val page = repository.searchActivityPage("budget", spec, older = true, wanted = 10)
                    assertEquals(listOf("cafe-row"), page.rows.map { it.recordId })
                    assertEquals("Café du Monde #Treat", page.rows.single().notes)
                    assertEquals("cafe du monde #treat", page.rows.single().searchText)
                    assertEquals("\u001FTreat\u001F", page.rows.single().searchTags)
                    assertEquals(listOf("op-1"), database.outboxDao().findByRecordType("transaction").map { it.operationId })
                } finally {
                    database.close()
                }
            } finally {
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private fun writeVersionSixteen(file: File) {
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            listOf(
                "DROP TABLE draft_photos",
                "DROP INDEX index_budget_records_budgetId_recordType_amountMinor",
                "ALTER TABLE budget_records DROP COLUMN searchText",
                "ALTER TABLE budget_records DROP COLUMN searchTags",
                "INSERT INTO budget_records (budgetId, recordType, recordId, remoteJson, localDeleted, remoteDeleted, syncGeneration, " +
                    "recordDate, amountMinor, notes) VALUES ('budget', 'transaction', 'cafe-row', '{}', 0, 0, 'g', '2026-10-01', -450, " +
                    "'Café du Monde #Treat')",
                "INSERT INTO sync_outbox (operationId, idempotencyKey, budgetId, recordType, recordId, action, patchJson, status, " +
                    "attemptCount, createdAtEpochMs, updatedAtEpochMs) VALUES ('op-1', 'key-1', 'budget', 'transaction', " +
                    "'cafe-row', 'UPDATE', '{}', 'queued', 0, 1, 1)",
                "UPDATE room_master_table SET identity_hash = '$VERSION_16_IDENTITY'",
                "PRAGMA user_version = 16",
            ).forEach(connection::execSQL)
        } finally {
            connection.close()
        }
    }

    private companion object {
        const val VERSION_16_IDENTITY = "b0094c44f63a1a6d503857e91d5a12d3"
    }
}
