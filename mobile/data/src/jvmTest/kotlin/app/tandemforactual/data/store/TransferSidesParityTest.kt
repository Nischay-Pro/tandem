package app.tandemforactual.data.store

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualSyncEngine
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.ZipArchive
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** The other side Tandem shows for a waiting transfer is the one Actual's own transfer bookkeeping creates and edits. */
class TransferSidesParityTest : LocalBudgetRepositoryFixtures() {
    private class Port(
        val db: ActualDatabase,
        val operations: ActualTransactionOperations,
    ) {
        val reader = ActualBudgetReader(db)

        fun account(name: String) = db.first("SELECT id FROM accounts WHERE name = ?", name)?.get("id") as String

        fun payeeOf(account: String) = db.first("SELECT id FROM payees WHERE transfer_acct = ?", account)?.get("id") as String

        fun submit(
            id: String,
            action: String,
            patch: JsonObject,
            base: JsonObject? = null,
        ) = assertEquals(OperationStatus.COMMITTED, operations.submit(UUID.randomUUID().toString(), id, action, patch, base).status)
    }

    private fun withPort(block: Port.() -> Unit) {
        val path = File.createTempFile("transfer-sides", ".sqlite")

        fun fixture(name: String) = checkNotNull(javaClass.getResource("/actual/parity-envelope/$name")).readBytes()
        path.writeBytes(ZipArchive.read(fixture("budget.zip")).getValue("db.sqlite"))
        val db = ActualDatabase(BundledSQLiteDriver().open(path.path))
        try {
            val now = { 1_795_255_200_000L }
            val store = ActualMessageStore(db)
            val clock = store.loadClock()
            store.resetNode(clock)
            val response = SyncProtocol.decodeResponse(fixture("sync-response.bin"))
            val engine =
                ActualSyncEngine(store, {
                    SyncResponse(response.messages.filter { msg -> msg.timestamp > it.since }, response.merkle)
                }, "group", "file", now = now)
            runBlocking { engine.fullSync(clock, null) }
            Port(db, ActualTransactionOperations(ActualWriter(store, clock, now) { UUID.randomUUID().toString() })).block()
        } finally {
            db.close()
            path.delete()
        }
    }

    private fun seen(body: JsonObject?): Map<String, Any?> =
        listOf("account", "amount", "payee", "date", "notes", "cleared", "category").associateWith { key ->
            (body?.get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { it.longOrNull ?: it.content }
        }

    private fun Port.records(): List<RemoteBudgetRecord> {
        val accounts = db.query("SELECT id, offbudget FROM accounts WHERE tombstone = 0")
        val payees = db.query("SELECT id, transfer_acct FROM payees WHERE tombstone = 0 AND transfer_acct IS NOT NULL")
        return accounts.map {
            listRecord("account", it["id"] as String, """{"id":"${it["id"]}","offbudget":${(it["offbudget"] as Number).toInt() == 1}}""")
        } +
            payees.map { listRecord("payee", it["id"] as String, """{"id":"${it["id"]}","transfer_acct":"${it["transfer_acct"]}"}""") }
    }

    private fun listRecord(
        type: String,
        id: String,
        json: String,
    ) = RemoteBudgetRecord(BUDGET, type, id, "revision-1", json, GENERATION)

    private fun request(
        action: LocalWriteAction,
        id: String,
        optimistic: JsonObject?,
        base: JsonObject?,
    ) = LocalWriteRequest(
        operationId = "op-$action-$id",
        idempotencyKey = "key-$action-$id",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        action = action,
        baseRevision = base?.let { "revision-1" },
        baseSnapshotJson = base?.toString() ?: if (action == LocalWriteAction.DELETE) "{}" else null,
        patchJson = optimistic?.toString() ?: "{}",
        optimisticJson = optimistic?.toString(),
        optimisticProjection = optimistic?.toProjection(),
        createdAtEpochMs = 100L,
    )

    private fun synced(
        body: JsonObject,
        id: String,
    ) = RemoteBudgetRecord(BUDGET, "transaction", id, "revision-1", body.toString(), GENERATION)

    private fun body(
        id: String,
        account: String,
        payee: String,
        category: String?,
        amount: Long = -1234,
    ) = buildJsonObject {
        put("id", id)
        put("account", account)
        put("amount", amount)
        put("date", "2026-11-21")
        put("payee", payee)
        put("category", category)
        put("notes", "rent")
        put("cleared", true)
    }

    @Test
    fun aNewTransferGetsTheOtherSideActualCreatesOnBudgetAndOffBudget() {
        withPort {
            for (target in listOf("Savings", "Brokerage")) {
                val checking = account("Checking")
                val id = UUID.randomUUID().toString()
                val groceries = db.first("SELECT id FROM categories WHERE name = 'Groceries'")?.get("id") as String
                val onBudget = target == "Savings"
                val own = body(id, checking, payeeOf(account(target)), if (onBudget) null else groceries)
                submit(id, "create", JsonObject(own - "id"))
                val partnerId = (reader.transaction(id)?.get("transferId") as JsonPrimitive).content
                val expected = seen(reader.transaction(partnerId))

                runBlocking {
                    val database = newDatabase()
                    try {
                        val repository = LocalBudgetRepository(database) { 100L }
                        repository.applyFullSnapshot(BUDGET, GENERATION, "c1", null, records())
                        repository.enqueueWrite(request(LocalWriteAction.CREATE, id, own, null))

                        val side = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", "$id-transfer"))
                        assertEquals(expected, seen(Json.parseToJsonElement(checkNotNull(side.localJson)).jsonObject))
                    } finally {
                        database.close()
                    }
                }
            }
        }
    }

    @Test
    fun editingAndDeletingATransferChangesTheOtherSideAsActualDoes() {
        withPort {
            val checking = account("Checking")
            val savings = account("Savings")
            val id = UUID.randomUUID().toString()
            val own = body(id, checking, payeeOf(savings), null)
            submit(id, "create", JsonObject(own - "id"))
            val ownBase = checkNotNull(reader.transaction(id))
            val partnerId = (ownBase["transferId"] as JsonPrimitive).content
            val partnerBase = checkNotNull(reader.transaction(partnerId))

            val brokerage = account("Brokerage")
            val patch =
                buildJsonObject {
                    put("amount", -7000)
                    put("payee", payeeOf(brokerage))
                    put("notes", "moved")
                }
            submit(id, "update", patch, ownBase)
            val expected = seen(reader.transaction(partnerId))

            runBlocking {
                val database = newDatabase()
                try {
                    val repository = LocalBudgetRepository(database) { 100L }
                    repository.applyFullSnapshot(
                        BUDGET,
                        GENERATION,
                        "c1",
                        null,
                        records() + synced(ownBase, id) + synced(partnerBase, partnerId),
                    )
                    repository.enqueueWrite(request(LocalWriteAction.UPDATE, id, JsonObject(ownBase + patch), ownBase))

                    val side = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", partnerId))
                    assertEquals(expected, seen(Json.parseToJsonElement(checkNotNull(side.localJson)).jsonObject))
                    assertEquals(partnerBase["date"], Json.parseToJsonElement(checkNotNull(side.localJson)).jsonObject["date"])

                    repository.enqueueWrite(request(LocalWriteAction.DELETE, id, null, ownBase))
                    assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", partnerId)).localDeleted)
                } finally {
                    database.close()
                }
            }
            submit(id, "delete", JsonObject(emptyMap()), reader.transaction(id))
            assertNull(reader.transaction(partnerId))
        }
    }
}
