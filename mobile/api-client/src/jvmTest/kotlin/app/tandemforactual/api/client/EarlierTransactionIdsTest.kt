package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What earlier versions of Tandem left behind: `tandem:` ids in the budget, and in changes still waiting to be sent. */
class EarlierTransactionIdsTest {
    private suspend fun signedIn(
        server: FakeActualServer,
        lock: () -> ReadOnlyReason? = { null },
    ): TandemApiClient =
        TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY }, writeLock = WriteLock { lock() }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun ActualDirectBudget.checking() =
        snapshot(TODAY).records.first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }.id

    private suspend fun ActualDirectBudget.transactions(): Map<String, JsonObject> =
        snapshot(TODAY).records.filter { it.type == "transaction" }.associate { it.id to it.body }

    private suspend fun ActualDirectBudget.addWithImportedIds(importedIds: List<String>): List<String> {
        val account = checking()
        val rows =
            importedIds.map {
                mapOf("date" to TODAY, "amount" to -250L, "imported_id" to it, "cleared" to true, "reconciled" to true, "notes" to "kept")
            }
        return locked { ActualTransactions(writer).addTransactions(account, rows, runTransfers = false) }.also { sync() }
    }

    private suspend fun ActualDirectBudget.earlierIds() =
        locked { db.query("SELECT id FROM transactions WHERE financial_id GLOB 'tandem:*'").size }

    private fun tandemId() = "tandem:${UUID.randomUUID()}"

    @Test
    fun aSyncEmptiesEveryEarlierIdOnceAndNothingElse(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val phone = signedIn(server)
            val budget = phone.budget("group").also { it.refreshProjection(TODAY) }
            val tandemIds = List(500) { tandemId() }
            val rows = budget.addWithImportedIds(tandemIds)
            val fromFile = budget.addWithImportedIds(listOf("tandem-import-0123456789abcdef-1"))
            val bank = budget.addWithImportedIds(listOf("bank-1")).single()
            val before = budget.transactions()

            budget.refreshProjection(TODAY)

            val emptied = (rows + fromFile).associateWith { JsonObject(before.getValue(it) + ("importedId" to JsonNull)) }
            val after = budget.transactions()
            assertEquals(0, budget.earlierIds())
            assertEquals(before + emptied, after)
            assertEquals(JsonPrimitive("bank-1"), after.getValue(bank)["importedId"])
            assertEquals(tandemIds.zip(rows).toMap(), phone.addedTransactionIds("group", tandemIds.toSet() + tandemId()))

            val sent = server.messages.size
            budget.refreshProjection(TODAY)
            assertEquals(sent, server.messages.size)
            val tablet = signedIn(server)
            tablet.budget("group").refreshProjection(TODAY)
            assertEquals(after, tablet.budget("group").transactions())
            phone.close()
            tablet.close()
        }

    @Test
    fun aReadOnlyBudgetKeepsItsEarlierIds(): Unit =
        runBlocking {
            val server = FakeActualServer()
            var reason: ReadOnlyReason? = null
            val phone = signedIn(server) { reason }
            val budget = phone.budget("group").also { it.refreshProjection(TODAY) }
            budget.addWithImportedIds(listOf(tandemId()))
            reason = ReadOnlyReason.LOCKED
            val sent = server.messages.size

            budget.refreshProjection(TODAY)
            assertEquals(1, budget.earlierIds())
            assertEquals(sent, server.messages.size)

            reason = null
            budget.refreshProjection(TODAY)
            assertEquals(0, budget.earlierIds())
            phone.close()
        }

    @Test
    fun changesAnEarlierVersionQueuedReachTheirTransactions(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val phone = signedIn(server)
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(phone))
                val budget = phone.budget("group")
                coordinator.synchronize("group")
                val earlier = tandemId()
                val row = budget.addWithImportedIds(listOf(earlier)).single()
                coordinator.synchronize("group")
                val added = tandemId()
                repository.enqueueWrite(create(added, budget.checking()))
                val synced = assertNotNull(repository.findRecord("group", "transaction", row))
                val edit = edit(row, assertNotNull(synced.remoteRevision), assertNotNull(synced.remoteJson))
                val queued = repository.enqueueWrite(edit).operation
                cache.outboxDao().put(queued.copy(recordId = earlier))

                val result = coordinator.synchronize("group")

                assertEquals(2, result.writesCommitted)
                assertEquals(emptyList(), repository.readPendingWrites("group"))
                val transactions = budget.transactions()
                assertEquals(JsonPrimitive("edited"), transactions.getValue(row)["notes"])
                val newRow = added.removePrefix("tandem:")
                assertEquals(JsonNull, transactions.getValue(newRow)["importedId"])
                assertNull(repository.findRecord("group", "transaction", added))
                assertNull(repository.findRecord("group", "transaction", newRow)?.localJson)
                assertEquals(0, budget.earlierIds())
            } finally {
                cache.closeDatabase()
                phone.close()
            }
        }

    private fun create(
        id: String,
        account: String,
    ) = request(
        id,
        LocalWriteAction.CREATE,
        """{"account":"$account","amount":-300,"date":"$TODAY","payee":null,"category":null,"notes":"new","cleared":false}""",
    )

    private fun edit(
        id: String,
        revision: String,
        base: String,
    ) = request(id, LocalWriteAction.UPDATE, """{"notes":"edited"}""", revision, base)

    private fun request(
        id: String,
        action: LocalWriteAction,
        patch: String,
        revision: String? = null,
        base: String? = null,
    ) = LocalWriteRequest(
        operationId = UUID.randomUUID().toString(),
        idempotencyKey = UUID.randomUUID().toString(),
        budgetId = "group",
        recordType = "transaction",
        recordId = id,
        action = action,
        baseRevision = revision,
        baseSnapshotJson = base,
        patchJson = patch,
        optimisticJson = """{"id":"$id","amount":-300}""",
        createdAtEpochMs = 1L,
        optimisticProjection = LocalRecordProjection(TODAY, null, null, null, -300, null),
    )

    private companion object {
        const val TODAY = "2026-11-21"
    }
}
