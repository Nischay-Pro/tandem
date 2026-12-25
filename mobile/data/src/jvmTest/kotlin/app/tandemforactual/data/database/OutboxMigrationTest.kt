package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * An upgrade from schema 14 keeps every edit still waiting, and takes one this device's copy holds as applied, but not
 * one retried after an unknown answer.
 */
class OutboxMigrationTest {
    @Test
    fun upgradingFromFourteenKeepsEveryWaitingEdit() =
        runBlocking {
            val file = File.createTempFile("tandem-outbox-14-", ".db").apply { delete() }
            try {
                val created = open(file)
                created.appPreferenceDao().readAll()
                created.close()
                writeVersionFourteen(file)

                val database = open(file)
                try {
                    val outbox = database.outboxDao()
                    assertEquals(
                        listOf("op-queued", "op-uploading", "op-retried"),
                        outbox.findByRecordType("transaction").map { it.operationId },
                    )
                    assertNull(outbox.find("op-queued")?.appliedAtEpochMs)
                    assertEquals(7L, outbox.find("op-uploading")?.appliedAtEpochMs)
                    assertNull(outbox.find("op-retried")?.appliedAtEpochMs)
                    assertEquals(listOf("part"), database.budgetRecordDao().findSplitChildren("budget", "split").map { it.recordId })
                } finally {
                    database.close()
                }
            } finally {
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private fun writeVersionFourteen(file: File) {
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            listOf(
                "DROP INDEX index_budget_records_budgetId_recordType_amountMinor",
                "ALTER TABLE budget_records DROP COLUMN searchText",
                "ALTER TABLE budget_records DROP COLUMN searchTags",
                DROP_PARENT_INDEX,
                "ALTER TABLE budget_records DROP COLUMN parentId",
                "ALTER TABLE sync_outbox DROP COLUMN appliedAtEpochMs",
                row("op-queued", serverOperationId = "NULL", error = "NULL", updated = 5),
                row("op-uploading", serverOperationId = "'op-uploading'", error = "'network-error'", updated = 7),
                row("op-retried", serverOperationId = "'op-retried'", error = "NULL", updated = 9),
                "INSERT INTO budget_records (budgetId, recordType, recordId, remoteJson, localDeleted, remoteDeleted, syncGeneration) " +
                    """VALUES ('budget', 'transaction', 'part', '{"parent_id":"split"}', 0, 0, 'g')""",
                "UPDATE room_master_table SET identity_hash = '$VERSION_14_IDENTITY'",
                "PRAGMA user_version = 14",
            ).forEach(connection::execSQL)
        } finally {
            connection.close()
        }
    }

    private fun row(
        id: String,
        serverOperationId: String,
        error: String,
        updated: Long,
    ) = "INSERT INTO sync_outbox (operationId, idempotencyKey, budgetId, recordType, recordId, action, patchJson, status, " +
        "attemptCount, serverOperationId, lastErrorCode, createdAtEpochMs, updatedAtEpochMs) VALUES " +
        "('$id', 'key-$id', 'budget', 'transaction', '$id', 'CREATE', '{}', 'queued', 0, $serverOperationId, $error, $updated, $updated)"

    private companion object {
        const val VERSION_14_IDENTITY = "9e898d4ac01527df6e72b8a7cfdd1613"
        const val DROP_PARENT_INDEX = "DROP INDEX index_budget_records_budgetId_recordType_parentId"
    }
}
