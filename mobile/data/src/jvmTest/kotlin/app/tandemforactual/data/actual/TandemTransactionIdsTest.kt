package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TandemTransactionIdsTest {
    private class Budget(
        val db: ActualDatabase,
        val writer: ActualWriter,
    ) {
        val operations = ActualTransactionOperations(writer)
        val reader = ActualBudgetReader(db)
        val ids = TandemTransactionIds(db)
        val checking = db.first("SELECT id FROM accounts WHERE name = 'Checking'")!!["id"] as String
        val savings = db.first("SELECT id FROM accounts WHERE name = 'Savings'")!!["id"] as String
        val savingsPayee = db.first("SELECT id FROM payees WHERE transfer_acct = ?", savings)!!["id"] as String
        val groceries = db.first("SELECT id FROM categories WHERE name = 'Groceries'")!!["id"] as String
        val create =
            buildJsonObject {
                put("account", checking)
                put("amount", AMOUNT)
                put("date", "2026-11-21")
                put("payee", JsonNull)
                put("category", groceries)
                put("notes", JsonNull)
                put("cleared", false)
            }

        fun submit(
            id: String,
            action: String,
            patch: JsonObject,
            base: JsonObject? = null,
        ) = operations.submit(UUID.randomUUID().toString(), id, action, patch, base)

        /** A transaction as earlier versions of Tandem added it. */
        fun addEarlier(
            tandemId: String,
            reconciled: Boolean = false,
        ): String =
            ActualTransactions(writer)
                .addTransactions(
                    checking,
                    listOf(
                        mapOf(
                            "date" to "2026-11-21",
                            "amount" to AMOUNT,
                            "category" to groceries,
                            "cleared" to false,
                            "reconciled" to reconciled,
                            "imported_id" to tandemId,
                        ),
                    ),
                    runTransfers = false,
                ).single()

        fun rows(): List<Row> = db.query("SELECT * FROM transactions WHERE ABS(amount) IN (4321, 4300, 21) ORDER BY amount")

        fun importRow(
            account: String,
            amount: Long,
            bankId: String,
        ) = ActualImport(writer).reconcile(account, listOf(ImportRow("2026-11-22", amount, "Shop", importedId = bankId))).outcomes
    }

    private fun withBudget(block: Budget.() -> Unit) {
        val path = File.createTempFile("tandem-ids", ".sqlite")

        fun fixture(name: String) = checkNotNull(javaClass.getResource("/actual/parity-envelope/$name")).readBytes()
        path.writeBytes(ZipArchive.read(fixture("budget.zip")).getValue("db.sqlite"))
        val db = ActualDatabase(BundledSQLiteDriver().open(path.path))
        try {
            var now = 1_795_255_200_000L
            val store = ActualMessageStore(db)
            val clock = store.loadClock()
            store.resetNode(clock)
            val response = SyncProtocol.decodeResponse(fixture("sync-response.bin"))
            val engine =
                ActualSyncEngine(store, {
                    SyncResponse(response.messages.filter { msg -> msg.timestamp > it.since }, response.merkle)
                }, "group", "file", now = { now })
            runBlocking { engine.fullSync(clock, null) }
            Budget(db, ActualWriter(store, clock, { now++ }) { UUID.randomUUID().toString() }).block()
        } finally {
            db.close()
            path.delete()
        }
    }

    private fun uuid() = UUID.randomUUID().toString()

    @Test
    fun anAddIsItsOwnRowAndLeavesTheImportedIdEmpty() =
        withBudget {
            val plain = uuid()
            assertEquals(OperationStatus.COMMITTED, submit(plain, "create", create).status)
            assertEquals(listOf(plain to null), rows().map { it["id"] to it["financial_id"] })
            assertEquals(listOf(ImportOutcome.UPDATE), importRow(checking, AMOUNT, "bank-1"))
            assertEquals(listOf(plain to "bank-1"), rows().map { it["id"] to it["financial_id"] })
        }

    @Test
    fun bothSidesOfATransferAndEveryPartOfASplitLeaveItEmpty() =
        withBudget {
            val transfer = uuid()
            submit(transfer, "create", JsonObject(create + mapOf("payee" to JsonPrimitive(savingsPayee), "category" to JsonNull)))
            assertEquals(listOf(null, null), rows().map { it["financial_id"] })
            assertEquals(listOf(ImportOutcome.UPDATE), importRow(savings, -AMOUNT, "bank-1"))
            submit(transfer, "delete", JsonObject(emptyMap()), reader.transaction(transfer))

            val parts =
                listOf(-4_300L, -21L).map { amount ->
                    buildJsonObject {
                        put("amount", amount)
                        put("category", JsonNull)
                    }
                }
            val split = uuid()
            submit(split, "create", JsonObject(create + ("subtransactions" to JsonArray(parts))))
            val added = rows().filter { it["tombstone"] == 0L }
            assertEquals(3, added.size)
            assertEquals(setOf(null), added.map { it["financial_id"] }.toSet())
            assertEquals(listOf(ImportOutcome.UPDATE), importRow(checking, AMOUNT, "bank-2"))
        }

    @Test
    fun aResentAddNeverMakesASecondTransaction() =
        withBudget {
            val id = uuid()
            listOf(id, id, TANDEM_ID_PREFIX + id).forEach {
                assertEquals(OperationStatus.COMMITTED, submit(it, "create", create).status)
            }
            assertEquals(listOf(id to null), rows().map { it["id"] to it["financial_id"] })

            submit(id, "delete", JsonObject(emptyMap()), reader.transaction(id))
            assertEquals("deleted-remotely", submit(id, "create", create).conflictType)
            assertEquals(1, rows().size)
        }

    @Test
    fun anAddQueuedByAnEarlierVersionGoesOutWithoutItsPrefix() =
        withBudget {
            val id = uuid()
            assertEquals(OperationStatus.COMMITTED, submit(TANDEM_ID_PREFIX + id, "create", create).status)
            assertEquals(listOf(id to null), rows().map { it["id"] to it["financial_id"] })
            assertEquals(mapOf(TANDEM_ID_PREFIX + id to id), ids.rows(listOf(TANDEM_ID_PREFIX + id, TANDEM_ID_PREFIX + uuid(), "bank-1")))
        }

    @Test
    fun anEarlierIdFindsItsTransactionBeforeAndAfterItIsCleared() =
        withBudget {
            val tandemId = TANDEM_ID_PREFIX + uuid()
            val row = addEarlier(tandemId, reconciled = true)
            val bank = addEarlier("bank-9")
            val before = db.first("SELECT * FROM transactions WHERE id = ?", row)!!
            assertEquals(OperationStatus.COMMITTED, submit(tandemId, "create", create).status)
            assertEquals(row, reader.transaction(tandemId)?.value("id"))
            assertEquals(mapOf(row to tandemId), ids.uncleared())

            writer.clearImportedIds(ids.uncleared())

            assertEquals(emptyMap(), ids.uncleared())
            assertEquals(before + ("financial_id" to null), db.first("SELECT * FROM transactions WHERE id = ?", row))
            assertEquals("bank-9", db.first("SELECT financial_id FROM transactions WHERE id = ?", bank)!!["financial_id"])
            assertEquals(row, reader.transaction(tandemId)?.value("id"))
            assertEquals(mapOf(tandemId to row), ids.rows(listOf(tandemId)))
            val patch = buildJsonObject { put("notes", "later") }
            assertEquals(OperationStatus.COMMITTED, submit(tandemId, "update", patch, reader.transaction(row)).status)
            assertEquals("later", reader.transaction(row)?.value("notes"))
            assertEquals(OperationStatus.COMMITTED, submit(tandemId, "create", JsonObject(create + patch)).status)
            assertEquals(2, rows().size)
        }

    @Test
    fun onlyIdsTandemMadeAreCleared() =
        withBudget {
            val uuid = uuid()
            val banks = listOf("TANDEM:12345", "tandem:abc", "TANDEM:$uuid", "tandem:${uuid}x", "tandem:$uuid-1", uuid)
            banks.forEach { addEarlier(it) }
            val earlier = addEarlier(TANDEM_ID_PREFIX + uuid)

            assertEquals(listOf(earlier), ids.uncleared().keys.toList())
            assertEquals(emptyMap(), ids.rows(banks))
            assertEquals(listOf(true) + banks.map { false }, (listOf(TANDEM_ID_PREFIX + uuid) + banks).map(::isTandemId))
            assertEquals("tandem:abc", ids.rowId("tandem:abc"))
        }

    @Test
    fun onlyWholeHashesFromStatementImportsAreCleared() =
        withBudget {
            val hash = "tandem-import-0123456789abcdef"
            listOf("$hash-1x", "$hash-", hash, "tandem-import-1-1", "TANDEM-IMPORT-0123456789abcdef-1").forEach { addEarlier(it) }
            val row = addEarlier("$hash-12")
            assertEquals(listOf(ImportOutcome.UPDATE), importRow(checking, AMOUNT, "$hash-1x"))

            assertEquals(mapOf(row to "$hash-12"), ids.uncleared())
            assertEquals(null, bankImportedId("$hash-12"))

            writer.clearImportedIds(ids.uncleared())
            assertEquals(emptyMap(), ids.uncleared())
            assertEquals(listOf(row), db.query("SELECT id FROM tandem_file_imports").map { it["id"] })
        }

    @Test
    fun aRowStillHoldingAHashTakesTheBanksId() =
        withBudget {
            val row = addEarlier("tandem-import-0123456789abcdef-1")
            assertEquals(listOf(ImportOutcome.UPDATE), importRow(checking, AMOUNT, "fit-1"))
            assertEquals(listOf(row to "fit-1"), rows().map { it["id"] to it["financial_id"] })
        }

    @Test
    fun clearingIdsStaysOutOfTheChangeHistory() =
        withBudget {
            val row = addEarlier(TANDEM_ID_PREFIX + uuid())
            val history = ActualChangeHistory(writer)
            val added = history.recent().first()
            assertNotNull(added.rows.firstOrNull { it.row == row })

            writer.clearImportedIds(ids.uncleared())

            assertEquals(added.id, history.recent().first().id)
            assertNull(reader.transaction(row)?.value("importedId"))
        }

    private companion object {
        const val AMOUNT = -4_321L
    }
}
