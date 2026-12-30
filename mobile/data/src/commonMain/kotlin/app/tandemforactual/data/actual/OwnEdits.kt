package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** An edit this device queued: its operation, what it asked to change and the entry as it was when it was made. */
class OwnEdit(
    val operationId: String,
    val patch: JsonObject,
    val base: JsonObject?,
)

/** The queued edits that wrote the transaction cells of [this], as recorded when each was applied to [db]. */
fun ChangeSet.ownOperationIds(db: ActualDatabase): List<String> =
    rows
        .filter { it.dataset == "transactions" }
        .flatMap { row -> row.fields.mapNotNull { db.writingOperation(row.row, it.timestamp) } }
        .distinct()

internal fun ActualDatabase.createOperationWrites() =
    execute(
        "CREATE TABLE IF NOT EXISTS tandem_operation_writes (row TEXT NOT NULL, last_ts TEXT NOT NULL, " +
            "after_ts TEXT NOT NULL, operation_id TEXT NOT NULL, PRIMARY KEY (row, last_ts))",
    )

/** Records that [operationId] wrote what [row] got after [after], up to the clock's present moment. */
internal fun ActualWriter.recordOperationWrites(
    operationId: String,
    row: String,
    after: ActualTimestamp,
) {
    val last = clock.clock.timestamp
    if (last == after) return
    db.execute(
        "INSERT OR REPLACE INTO tandem_operation_writes (row, last_ts, after_ts, operation_id) VALUES (?, ?, ?, ?)",
        row,
        last.toString(),
        after.toString(),
        operationId,
    )
}

/** The operation that wrote the message of [row] stamped [timestamp], unless another device or an unqueued edit did. */
private fun ActualDatabase.writingOperation(
    row: String,
    timestamp: String,
): String? {
    val write =
        first(
            "SELECT last_ts, after_ts, operation_id FROM tandem_operation_writes WHERE row = ? AND last_ts >= ? ORDER BY last_ts LIMIT 1",
            row,
            timestamp,
        ) ?: return null
    val sameDevice = ActualTimestamp.parse(write["last_ts"] as String)?.node == ActualTimestamp.parse(timestamp)?.node
    return (write["operation_id"] as String).takeIf { sameDevice && (write["after_ts"] as String) < timestamp }
}

/**
 * What this device's own edits replaced, for cells the change log has no earlier entry for, as in a downloaded entry.
 * Only the edit that wrote the message counts: it was applied only while the entry still held its base's value.
 */
internal class OwnEdits(
    edits: List<OwnEdit>,
    private val db: ActualDatabase,
) {
    private val byOperation = edits.filter { it.base != null && it.simple() }.associateBy { it.operationId }

    fun before(
        row: RowChange,
        field: FieldChange,
    ): Restore? {
        val cell = TRANSACTION_CELLS[field.column]
        if (byOperation.isEmpty() || row.dataset != "transactions" || cell == null) return null
        val operation = db.writingOperation(row.row, field.timestamp)
        val edit = operation?.let(byOperation::get)
        // Two edits shown as one change: the last one's base is a value from in between.
        if (edit == null || db.writingOperation(row.row, field.first) != operation) return null
        val base = edit.base ?: return null
        if (cell.key !in edit.patch || cell.key !in base) return null
        val asked = cell.stored(edit.patch.value(cell.key))
        val was = cell.stored(base.value(cell.key))
        return if (asked == cell.stored(field.after.plain()) && asked != was) Restore(was) else null
    }

    private fun OwnEdit.simple(): Boolean =
        "subtransactions" !in patch &&
            base?.value("isParent") != true &&
            base?.value("isChild") != true &&
            base?.value("transferId") == null &&
            base?.value("reconciled") != true

    private fun CrdtValue.plain(): Any? =
        when (this) {
            is CrdtValue.Text -> value
            is CrdtValue.Number -> value.toLong()
            else -> null
        }
}

/** One transaction column: the key Tandem's patch and base call it, and how a value looks as Actual stores it. */
private class TransactionCell(
    val key: String,
    val stored: (Any?) -> Any?,
)

private fun storedFlag(value: Any?): Any? = if (value is Boolean) (if (value) 1L else 0L) else (value as? Number)?.toLong()

private val TRANSACTION_CELLS =
    mapOf(
        "category" to TransactionCell("category") { it },
        "description" to TransactionCell("payee") { it },
        "notes" to TransactionCell("notes") { (it as? String)?.ifEmpty { null } },
        "acct" to TransactionCell("account") { it },
        "schedule" to TransactionCell("schedule") { it },
        "amount" to TransactionCell("amount") { (it as? Number)?.toLong() },
        "date" to TransactionCell("date") { (it as? String)?.filter(Char::isDigit)?.toLongOrNull() ?: (it as? Number)?.toLong() },
        "reconciled" to TransactionCell("reconciled", ::storedFlag),
        "cleared" to TransactionCell("cleared", ::storedFlag),
    )
