package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class ActualTransactionRecords(
    private val db: ActualDatabase,
) {
    private val ids = TandemTransactionIds(db)
    private val transferPayees by lazy {
        db.query("SELECT id FROM payees WHERE transfer_acct IS NOT NULL AND tombstone = 0").mapTo(mutableSetOf()) { it["id"] as String }
    }
    private val newestSortOrderFirst =
        compareByDescending<Row> {
            (it["sort_order"] as Number?)?.toDouble() ?: 0.0
        }.thenBy { it["id"] as String }

    fun all(): List<ActualRecord> {
        val rows = db.query("SELECT * FROM v_transactions")
        val children = rows.filter { truthy(it["is_child"]) }.groupBy { it["parent_id"] as String? }
        val records = mutableListOf<ActualRecord>()
        rows.filter { !truthy(it["is_child"]) }.sortedBy { it["id"] as String }.forEach { parent ->
            val split = children[parent["id"] as String].orEmpty().sortedWith(newestSortOrderFirst).map(::body)
            records += toRecord(body(parent, split))
            split.forEach { records += toRecord(it) }
        }
        return records
    }

    fun record(id: String): ActualRecord? = byId(id)?.let(::toRecord)

    fun byId(id: String): JsonObject? {
        val row = db.first("SELECT * FROM v_transactions WHERE id = ?", ids.rowId(id)) ?: return null
        val children =
            db
                .query("SELECT * FROM v_transactions WHERE is_child = 1 AND parent_id = ?", row["id"])
                .sortedWith(newestSortOrderFirst)
                .map { body(it) }
        return body(row, if (truthy(row["is_parent"])) children else emptyList())
    }

    private fun toRecord(body: JsonObject): ActualRecord =
        ActualRecord("transaction", body.stringField("id"), body, Sha256.hex(stringifyJson(body)))

    private fun body(
        row: Row,
        subtransactions: List<JsonObject> = emptyList(),
    ): JsonObject {
        val fields = fields(row, subtransactions)
        return if (row["transfer_id"] == null &&
            row["payee"] in transferPayees
        ) {
            JsonObject(fields + ("isTransfer" to JsonPrimitive(true)))
        } else {
            fields
        }
    }

    private fun fields(
        row: Row,
        subtransactions: List<JsonObject>,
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
