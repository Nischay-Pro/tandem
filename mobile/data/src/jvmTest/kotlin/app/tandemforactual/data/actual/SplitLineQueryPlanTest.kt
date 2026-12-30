package app.tandemforactual.data.actual

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Looking for a split's lines must not read every transaction: the views compute parent_id, so no index covers it there. */
class SplitLineQueryPlanTest {
    private class Recording(
        private val connection: SQLiteConnection,
        private val statements: MutableSet<String>,
    ) : SQLiteConnection {
        override fun prepare(sql: String): SQLiteStatement = connection.prepare(sql).also { statements += sql }

        override fun inTransaction() = connection.inTransaction()

        override fun close() = connection.close()
    }

    private val statements = LinkedHashSet<String>()
    private val fixture = editsFixture(wrap = { Recording(it, statements) })
    private val writer = fixture.edits.writer
    private val operations = ActualTransactionOperations(writer)
    private val transactions = ActualTransactions(writer)
    private val reader = ActualBudgetReader(fixture.db)
    private val groceries = fixture.id("categories", "Groceries")
    private val checking = fixture.id("accounts", "Checking")

    @Test
    fun everyWayOfFindingASplitsLinesGoesThroughAnIndex() {
        val edited = split(-30_100, -20_200)
        CategoryLearning(writer).apply {
            categoriesBefore(edited)
            learnFromSave(edited, JsonObject(emptyMap()), emptyMap())
        }
        submit(edited, "update", buildJsonObject { put("date", "2026-11-20") })
        submit(lines(edited).first(), "delete", JsonObject(emptyMap()))
        val imported = split(-54_000, -321)
        ActualImport(writer).reconcile(
            checking,
            listOf(ImportRow(date = "2026-11-22", amount = -54_321, payeeName = "Market")),
            updateDates = true,
        )
        transactions.batchUpdate(deleted = listOf(imported))

        val searches = statements.filter { it.startsWith("SELECT") && "v_transactions" in it && "parent_id" in it }
        listOf("amount", "id, payee", "id, category", "id FROM v_transactions_internal", "id FROM v_transactions")
            .map { if ("FROM" in it) "SELECT $it " else "SELECT $it FROM " }
            .forEach { start -> assertTrue(searches.any { it.startsWith(start) }, "nothing ran like $start") }
        val scans =
            searches.filter { sql ->
                fixture.db
                    .query("EXPLAIN QUERY PLAN $sql")
                    .map { it["detail"] as String }
                    .any { (it.startsWith("SCAN _") || it.startsWith("SEARCH _ ")) && "(id=?)" !in it }
            }
        assertEquals(emptyList(), scans)
    }

    @Test
    fun theIndexedSearchFindsTheSameRowsAsTheViewsOwnColumn() {
        val kept = split(-30_100, -20_200)
        val gone = split(-4_300, -1_200)
        // What other clients and older versions have left behind.
        stray("plain-with-a-parent", parent = kept, isChild = 0)
        stray("line-of-unknown-kind", parent = kept, isChild = 1, isParent = null)
        stray("$kept/c1", parent = kept, isChild = 1)
        stray("line-without-parent", parent = null, isChild = 1)
        stray("deleted-line", parent = kept, isChild = 1, tombstone = 1)
        fixture.db.execute("UPDATE transactions SET tombstone = 1 WHERE id = ?", gone)

        listOf("v_transactions", "v_transactions_internal").forEach { view ->
            listOf(kept, gone, "$kept/c1", "line-without-parent").forEach { id ->
                assertEquals(found(view, "parent_id = ?", id), found(view, linesOf(1), id), "lines of $id in $view")
                assertEquals(
                    found(view, "id = ? OR parent_id = ?", id, id),
                    found(view, WITH_ITS_LINES, id, id, id),
                    "$id and its lines in $view",
                )
            }
            assertEquals(found(view, "parent_id IN (?, ?)", kept, gone), found(view, linesOf(2), kept, gone), view)
        }
        assertTrue("$kept/c1" in found("v_transactions", linesOf(1), kept))
    }

    private fun found(
        view: String,
        where: String,
        vararg ids: String,
    ): Set<String> {
        val rows = fixture.db.query("SELECT id FROM $view WHERE $where", *ids)
        return rows.map { it["id"] as String }.toSet()
    }

    private fun stray(
        id: String,
        parent: String?,
        isChild: Int,
        isParent: Int? = 0,
        tombstone: Int = 0,
    ) = fixture.db.execute(
        "INSERT INTO transactions (id, parent_id, isChild, isParent, tombstone, acct, amount, date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        id,
        parent,
        isChild,
        isParent,
        tombstone,
        checking,
        -100,
        20261121,
    )

    private fun lines(parent: String) =
        fixture.db.query("SELECT id FROM transactions WHERE parent_id = ? AND tombstone = 0", parent).map { it["id"] as String }

    private fun submit(
        id: String,
        action: String,
        patch: JsonObject,
    ) {
        val outcome = operations.submit(UUID.randomUUID().toString(), id, action, patch, checkNotNull(reader.transaction(id)))
        assertEquals(OperationStatus.COMMITTED, outcome.status, outcome.toString())
    }

    private fun split(vararg amounts: Long): String {
        val id = "tandem:${UUID.randomUUID()}"
        val patch =
            buildJsonObject {
                put("account", checking)
                put("amount", amounts.sum())
                put("date", "2026-11-21")
                put("payee", JsonNull)
                put("category", JsonNull)
                put("notes", JsonNull)
                put("cleared", false)
                put("subtransactions", JsonArray(amounts.map(::part)))
            }
        operations.submit(UUID.randomUUID().toString(), id, "create", patch, null)
        return checkNotNull(reader.transaction(id)).getValue("id").let { (it as JsonPrimitive).content }
    }

    private fun part(amount: Long) =
        buildJsonObject {
            put("amount", amount)
            put("category", groceries)
        }
}
