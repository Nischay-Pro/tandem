package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ownTransactionEdits
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** An edit queued on the device, sent, and undone from the change history of a downloaded entry. */
class OwnEditUndoRoundTripTest {
    @Test
    fun undoingASentEditRestoresWhatTheDownloadedEntryHeld(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                client.signInWithPassword("https://budget.example", "test", "Phone")
                val budget = client.budget("group").also { it.sync() }
                val entries =
                    budget
                        .snapshot(TODAY)
                        .records
                        .filter { it.type == "transaction" && it.body.isPlain() }
                        .take(2)
                assertEquals(2, entries.size)
                val (entry, renamed) = entries
                val temporaryId = "tandem:${UUID.randomUUID()}"
                budget.db.execute("UPDATE transactions SET financial_id = ? WHERE id = ?", temporaryId, renamed.id)
                val repository = LocalBudgetRepository(cache) { 1_000L }

                listOf(entry.id to entry.body, temporaryId to renamed.body).forEach { (recordId, base) ->
                    val write = write(recordId, base, JsonObject(mapOf("notes" to JsonPrimitive("Farmers market"))))
                    cache.outboxDao().put(write)
                    budget.submit(write)
                    val latest = client.budgetChangeHistory("group", null).changes.first()

                    val result = client.undoBudgetChange("group", latest.id, null) { repository.ownTransactionEdits("group", it) }

                    assertEquals(1, result.reverted)
                }

                val after = budget.snapshot(TODAY).records.associateBy { it.id }
                entries.forEach { assertEquals(it.body["notes"], after.getValue(it.id).body["notes"]) }
            } finally {
                cache.closeDatabase()
                client.close()
            }
        }

    @Test
    fun anUndoWhoseUploadFailsStillCountsAsDone(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                client.signInWithPassword("https://budget.example", "test", "Phone")
                val budget = client.budget("group").also { it.sync() }
                val entry = budget.snapshot(TODAY).records.first { it.type == "transaction" && it.body.isPlain() }
                val repository = LocalBudgetRepository(cache) { 1_000L }
                val write = write(entry.id, entry.body, JsonObject(mapOf("notes" to JsonPrimitive("Farmers market"))))
                cache.outboxDao().put(write)
                budget.submit(write)
                val latest = client.budgetChangeHistory("group", null).changes.first()
                server.uploadFailure = """{"status":"error","reason":"internal-error"}"""

                val result = client.undoBudgetChange("group", latest.id, null) { repository.ownTransactionEdits("group", it) }

                assertEquals(1, result.reverted)
            } finally {
                cache.closeDatabase()
                client.close()
            }
        }

    private fun JsonObject.isPlain() =
        this["isParent"] != JsonPrimitive(true) &&
            this["isChild"] != JsonPrimitive(true) &&
            this["reconciled"] != JsonPrimitive(true) &&
            (this["transferId"] ?: JsonNull) == JsonNull

    private fun write(
        recordId: String,
        base: JsonObject,
        patch: JsonObject,
    ) = OutboxOperationEntity(
        operationId = UUID.randomUUID().toString(),
        idempotencyKey = UUID.randomUUID().toString(),
        budgetId = "group",
        recordType = "transaction",
        recordId = recordId,
        action = "UPDATE",
        baseRevision = "revision",
        baseSnapshotJson = base.toString(),
        patchJson = patch.toString(),
        optimisticJson = null,
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = "sending",
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    private companion object {
        const val TODAY = "2026-11-21"
    }
}
