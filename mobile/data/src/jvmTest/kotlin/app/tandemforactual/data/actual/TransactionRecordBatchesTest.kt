package app.tandemforactual.data.actual

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TransactionRecordBatchesTest {
    private val fixture = editsFixture()
    private val operations = ActualTransactionOperations(fixture.edits.writer)
    private val groceries = fixture.id("categories", "Groceries")

    @Test
    fun everyBatchSizeGivesTheRecordsOfOneBigReadInTheSameOrder() {
        val first = split(-600, -400, -100)
        split(-5, -6)
        split(-70, -80, -90, -10)
        delete(first)
        val whole = legacy()

        assertTrue(whole.any { it.body.getValue("isParent").toString() == "true" })
        assertTrue(whole.size > 10)
        listOf(1, 2, 3, 1000).forEach { size ->
            val batched = ActualTransactionRecords(fixture.db, size).all()
            assertEquals(whole, batched, "batch $size")
        }
    }

    @Test
    fun pagingSearchesTheIdIndexInsteadOfScanningFromTheStart() {
        val plan = fixture.db.query("EXPLAIN QUERY PLAN $NEXT_PARENTS", "t", 10).joinToString { it["detail"] as String }

        assertTrue(plan.contains("(id>?)"), plan)
    }

    private fun legacy(): List<ActualRecord> {
        val records = ActualTransactionRecords(fixture.db)
        val rows = fixture.db.query("SELECT * FROM v_transactions")
        val children = rows.filter { truthy(it["is_child"]) }.groupBy { it["parent_id"] as String? }
        val newest = compareByDescending<Row> { (it["sort_order"] as Number?)?.toDouble() ?: 0.0 }.thenBy { it["id"] as String }
        val out = mutableListOf<ActualRecord>()
        rows.filter { !truthy(it["is_child"]) }.sortedBy { it["id"] as String }.forEach { parent ->
            val split = children[parent["id"] as String].orEmpty().sortedWith(newest).map { records.body(it) }
            out += records.toRecord(records.body(parent, split))
            split.forEach { out += records.toRecord(it) }
        }
        return out
    }

    private fun split(vararg amounts: Long): String {
        val id = UUID.randomUUID().toString()
        val patch =
            buildJsonObject {
                put("account", fixture.id("accounts", "Checking"))
                put("amount", amounts.sum())
                put("date", "2026-11-21")
                put("payee", JsonNull)
                put("category", JsonNull)
                put("notes", JsonNull)
                put("cleared", false)
                put(
                    "subtransactions",
                    JsonArray(amounts.map(::part)),
                )
            }
        operations.submit(UUID.randomUUID().toString(), id, "create", patch, null)
        return id
    }

    private fun part(amount: Long) =
        buildJsonObject {
            put("amount", amount)
            put("category", groceries)
        }

    private fun delete(id: String) {
        val base = checkNotNull(ActualBudgetReader(fixture.db).transaction(id))
        operations.submit(UUID.randomUUID().toString(), id, "delete", JsonObject(emptyMap()), base)
    }
}
