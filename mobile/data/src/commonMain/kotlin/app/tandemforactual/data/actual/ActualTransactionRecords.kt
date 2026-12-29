package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class ActualTransactionRecords(
    private val db: ActualDatabase,
    private val batch: Int = BATCH,
) {
    private val ids = TandemTransactionIds(db)
    private val newestSortOrderFirst =
        compareByDescending<Row> {
            (it["sort_order"] as Number?)?.toDouble() ?: 0.0
        }.thenBy { it["id"] as String }

    fun all(): List<ActualRecord> = buildList { streamTo(::add) }

    /** Every transaction record, a split's parts right after it, read [BATCH] parents at a time so none is held longer than its turn. */
    fun streamTo(action: (ActualRecord) -> Unit) {
        var after: String? = null
        while (true) {
            val parents = if (after == null) db.query(FIRST_PARENTS, batch) else db.query(NEXT_PARENTS, after, batch)
            if (parents.isEmpty()) return
            val children = children(parents)
            parents.forEach { parent ->
                val split = children[parent["id"] as String].orEmpty().sortedWith(newestSortOrderFirst).map(::body)
                action(toRecord(body(parent, split)))
                split.forEach { action(toRecord(it)) }
            }
            if (parents.size < batch) return
            after = parents.last()["id"] as String
        }
    }

    private fun children(parents: List<Row>): Map<String?, List<Row>> {
        val ids =
            db.query(
                "SELECT id FROM transactions WHERE parent_id IN (${marks(parents.size)})",
                *parents.map { it["id"] }.toTypedArray(),
            )
        if (ids.isEmpty()) return emptyMap()
        return db
            .query("SELECT * FROM v_transactions WHERE id IN (${marks(ids.size)})", *ids.map { it["id"] }.toTypedArray())
            .filter { truthy(it["is_child"]) }
            .groupBy { it["parent_id"] as String? }
    }

    private fun marks(count: Int) = List(count) { "?" }.joinToString(",")

    fun record(id: String): ActualRecord? = byId(id)?.let(::toRecord)

    fun byId(id: String): JsonObject? {
        val row = db.first("SELECT * FROM v_transactions WHERE id = ?", ids.rowId(id)) ?: return null
        // The view computes parent_id, so filtering it by parent_id reads every transaction; children() uses the table's index.
        val lines = if (truthy(row["is_parent"])) children(listOf(row)).values.flatten() else emptyList()
        return body(row, lines.sortedWith(newestSortOrderFirst).map { body(it) })
    }

    internal fun toRecord(body: JsonObject): ActualRecord =
        ActualRecord("transaction", body.stringField("id"), body, Sha256.hex(stringifyJson(body)))

    internal fun body(
        row: Row,
        subtransactions: List<JsonObject> = emptyList(),
    ): JsonObject =
        jsonObjectOf(
            "id" to JsonPrimitive(row["id"] as String),
            "account" to jsonString(row["account"]),
            "amount" to jsonNumber(row["amount"]),
            "date" to JsonPrimitive(ActualMonths.dateString((row["date"] as Number).toLong())),
            "payee" to jsonString(row["payee"]),
            "category" to jsonString(row["category"]),
            "notes" to jsonString((row["notes"] as String?)?.takeIf { it.isNotEmpty() }),
            "cleared" to jsonBool(row["cleared"]),
            "reconciled" to jsonBool(row["reconciled"]),
            "importedId" to jsonString(row["imported_id"]),
            "importedPayee" to jsonString(row["imported_payee"]),
            "startingBalance" to jsonBool(row["starting_balance_flag"]),
            "schedule" to jsonString(row["schedule"]),
            "transferId" to jsonString(row["transfer_id"]),
            "isParent" to jsonBool(row["is_parent"]),
            "isChild" to jsonBool(row["is_child"]),
            "parentId" to jsonString(row["parent_id"]),
            TRANSACTION_SORT_ORDER_FIELD to jsonNumber(row["sort_order"]),
            "subtransactions" to JsonArray(subtransactions),
        )
}

private const val BATCH = 1000
internal const val FIRST_PARENTS = "SELECT * FROM v_transactions WHERE COALESCE(is_child, 0) = 0 ORDER BY id LIMIT ?"
internal const val NEXT_PARENTS = "SELECT * FROM v_transactions WHERE COALESCE(is_child, 0) = 0 AND id > ? ORDER BY id LIMIT ?"
