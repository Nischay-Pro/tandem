package app.tandemforactual.data.actual

/** One cell's change, with the value it replaced when the log still holds it. */
data class FieldChange(
    val column: String,
    val before: CrdtValue?,
    val after: CrdtValue,
    val timestamp: String,
    /** When the change first wrote this cell; differs from [timestamp] when it wrote it more than once. */
    val first: String = timestamp,
)

data class RowChange(
    val dataset: String,
    val row: String,
    val fields: List<FieldChange>,
    /** The row as it is now, for naming it in the history. */
    val current: Map<String, String?> = emptyMap(),
    /** The other tables the same edit wrote this row id in, such as a new payee's mapping. */
    val alongside: Set<String> = emptySet(),
) {
    /**
     * A snapshot download has no earlier log, so a row counts as created only when the edit wrote every column an
     * insert writes and no update does, and the mapping row an insert adds. An edit of an older row writes fewer, so
     * undo reverts it instead of deleting the row.
     */
    val created get() =
        fields.all { it.before == null } &&
            INSERT_COLUMNS[dataset]?.all { column -> fields.any { it.column == column } } == true &&
            INSERT_MAPPINGS[dataset]?.let { it in alongside } != false
    val deleted get() = fields.any { it.column == "tombstone" && it.after == CrdtValue.Number(1.0) }

    /** The row was deleted and this edit brought it back, as undoing its delete does. */
    val restored get() = fields.any { it.column == "tombstone" && it.before == CrdtValue.Number(1.0) && it.after == CrdtValue.Number(0.0) }
}

/** Everything one device wrote at one moment: a single edit, import or sync from that device. */
data class ChangeSet(
    val id: String,
    val millis: Long,
    val node: String,
    val rows: List<RowChange>,
    /** Tandem extension data, such as a savings goal, rather than budget data in Actual. */
    val extension: Boolean = false,
    /** Changes to a private record, which stay on this device. */
    val local: Boolean = false,
)

data class UndoResult(
    val reverted: Int,
    /** Cells changed again after this edit, which undo leaves alone. */
    val skipped: Int,
    /** Rows deleted since this edit, which undo can't change. */
    val missing: Int = 0,
    /** Cells whose earlier value the log doesn't hold, which undo leaves as the edit wrote them. */
    val unknown: Int = 0,
    /** Cells and added rows left because taking them back would do harm. */
    val kept: Int = 0,
    /** Those of [kept] left because they would use something deleted since. */
    val gone: Int = 0,
) {
    /** The log timestamps the undo's own writes lie between: after the first, up to the second. */
    var wrote: Pair<String, String>? = null
}

private fun ActualDatabase.currentRow(
    dataset: String,
    row: String,
): Map<String, String?> {
    val table = dataset.filter { it.isLetterOrDigit() || it == '_' }
    return runCatching { first("SELECT * FROM $table WHERE id = ?", row) }.getOrNull()?.mapValues { it.value?.toString() }.orEmpty()
}

private fun fieldChange(
    writes: List<CrdtMessage>,
    before: CrdtValue?,
): FieldChange {
    val last = writes.last()
    return FieldChange(last.column, before, last.value, last.timestamp.toString(), writes.first().timestamp.toString())
}

/** Reads Actual's change log (`messages_crdt`) as a history of edits, and reverts an edit by writing the earlier values. */
class ActualChangeHistory(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db

    fun recent(limit: Int = 50): List<ChangeSet> {
        val scan = limit * SCAN_PER_SET
        val rows =
            db.query(
                "SELECT timestamp, dataset, row, column, value FROM messages_crdt WHERE $NOT_AN_ID_CLEARED ORDER BY timestamp DESC LIMIT ?",
                scan,
            )
        val oldest = (rows.lastOrNull()?.get("timestamp") as String?)?.let { ActualTimestamp.parse(it) }
        val rest =
            if (rows.size < scan || oldest == null) {
                emptyList()
            } else {
                db.query(
                    "SELECT timestamp, dataset, row, column, value FROM messages_crdt WHERE timestamp >= ? AND timestamp < ? AND $NOT_AN_ID_CLEARED ORDER BY timestamp DESC",
                    ActualTimestamp.since(isoMillis(oldest.millis)),
                    oldest.toString(),
                )
            }
        val messages =
            (rows + rest).mapNotNull { row ->
                ActualTimestamp.parse(row["timestamp"] as String)?.let { timestamp ->
                    CrdtMessage(
                        timestamp,
                        row["dataset"] as String,
                        row["row"] as String,
                        row["column"] as String,
                        CrdtValue.deserialize(row["value"] as String),
                    )
                }
            }
        val groups = messages.groupBy { it.timestamp.millis to it.timestamp.node }.values.toList()
        return groups.take(limit).map { group ->
            val ordered = group.sortedBy { it.timestamp }
            val tablesByRow = ordered.groupBy({ it.row }, { it.dataset })
            ChangeSet(
                id = ordered.first().timestamp.toString(),
                millis = ordered.first().timestamp.millis,
                node = ordered.first().timestamp.node,
                rows =
                    ordered
                        .groupBy { it.dataset to it.row }
                        .map { (key, cells) ->
                            RowChange(
                                key.first,
                                key.second,
                                cells.groupBy { it.column }.values.map { fieldChange(it, valueBefore(it.first())) },
                                db.currentRow(key.first, key.second),
                                tablesByRow.getValue(key.second).toSet() - key.first,
                            )
                        },
            )
        }
    }

    /** Writes back each changed cell's earlier value; a created row is deleted instead. */
    fun undo(
        set: ChangeSet,
        own: List<OwnEdit> = emptyList(),
        waiting: Set<String>? = emptySet(),
    ): UndoResult {
        val ownEdits = OwnEdits(own, db)
        val transactions = set.rows.filter { it.dataset == "transactions" }
        if (transactions.any { losesValue(it, "transferred_id", ownEdits) }) {
            throw ActualEditException("This change linked or unlinked a transfer that undo can’t restore. Edit the transaction instead.")
        }
        if (transactions.size > 1 && transactions.any { losesValue(it, "amount", ownEdits) }) {
            throw ActualEditException("Undo can’t tell what some of these amounts were before this change. Edit the transaction instead.")
        }
        var result = UndoResult(0, 0)
        val before = writer.clock.clock.timestamp
        writer.batch {
            val rows = set.rows.filter { it.dataset !in MAPPING_TABLES }
            val changed = rows.filter { !it.created && !deletedSince(it) }.associateWith { befores(it, ownEdits) }
            val plan = db.withoutHarm(set, changed, waiting)
            rows.forEach { row ->
                val undone =
                    if (row.created) {
                        undoCreated(row, plan)
                    } else {
                        plan.befores[row]?.let { undoFields(row, it, plan) } ?: UndoResult(0, 0, 1)
                    }
                result =
                    UndoResult(
                        result.reverted + undone.reverted,
                        result.skipped + undone.skipped,
                        result.missing + undone.missing,
                        result.unknown + undone.unknown,
                        result.kept + undone.kept,
                        result.gone + undone.gone,
                    )
            }
            result = result.withStopped(writer.stopEmptySplits(set.rows), plan.befores)
            TandemFileImports(db).remove(transactions.map { it.row } - plan.kept)
        }
        result.wrote = before.toString() to
            writer.clock.clock.timestamp
                .toString()
        return result
    }

    /** Deletes a row the edit created, unless something deleted it since or deleting it would do harm. */
    private fun undoCreated(
        row: RowChange,
        plan: UndoPlan,
    ): UndoResult {
        if (latest(row.dataset, row.row, "tombstone")?.second == CrdtValue.Number(1.0)) return UndoResult(0, 1)
        if (row.row in plan.kept) {
            val kept = if (row.row in plan.reported) 1 else 0
            val deleted = (plan.gone[row] ?: 0) > 0 || row.row in plan.deletedAccount
            return UndoResult(0, 0, kept = kept, gone = if (deleted) kept else 0)
        }
        writer.update(row.dataset, row.row, mapOf("tombstone" to 1L))
        return UndoResult(1, 0)
    }

    /** What each field not changed again since goes back to, or null when that can't be told. */
    private fun befores(
        row: RowChange,
        own: OwnEdits,
    ): Befores =
        row.fields
            .filter { latest(row.dataset, row.row, it.column)?.first == it.timestamp }
            .associate { it.column to (earlierValue(row, it) ?: splitValueBefore(row, it) ?: own.before(row, it)) }

    /** Writes back each known earlier value; for a transaction, the others are reported as kept or not known. */
    private fun undoFields(
        row: RowChange,
        befores: Befores,
        plan: UndoPlan,
    ): UndoResult {
        val kept = plan.left[row] ?: 0
        val fields = befores.mapNotNull { (column, before) -> before?.let { column to it.value } }.toMap()
        val unknown = if (row.dataset == "transactions") befores.size - fields.size - kept else 0
        writer.update(row.dataset, row.row, fields)
        val skipped = row.fields.size - fields.size - unknown - kept
        return UndoResult(fields.size, skipped, unknown = unknown, kept = kept, gone = plan.gone[row] ?: 0)
    }

    private fun deletedSince(row: RowChange): Boolean =
        row.fields.none { it.column == "tombstone" } && latest(row.dataset, row.row, "tombstone")?.second == CrdtValue.Number(1.0)

    /**
     * Whether undo would have to leave [column] as this edit wrote it, because the log doesn't say what it was. For amounts
     * one edit changed together, putting back only some leaves a split or transfer that doesn't add up.
     */
    private fun losesValue(
        row: RowChange,
        column: String,
        own: OwnEdits,
    ): Boolean =
        !row.created &&
            row.fields.any {
                it.column == column &&
                    earlierValue(row, it) == null &&
                    own.before(row, it) == null &&
                    latest(row.dataset, row.row, it.column)?.first == it.timestamp
            }

    /**
     * The value to restore [field] to, or null when it can't be told. A cell with no earlier log entry goes back to
     * what it is before anything is written: not deleted, no budget amount or note, and empty for a column a row starts
     * without, such as a transaction's category, when the log still holds the row's earlier writes.
     */
    private fun earlierValue(
        row: RowChange,
        field: FieldChange,
    ): Restore? =
        when (val before = field.before) {
            null -> {
                when {
                    field.column == "tombstone" -> Restore(0L)
                    row.dataset in BLANK_TABLES && field.column in BLANK_VALUES -> Restore(BLANK_VALUES.getValue(field.column))
                    db.startsEmpty(row, field) -> Restore(null)
                    else -> null
                }
            }

            is CrdtValue.Unknown -> {
                null
            }

            else -> {
                Restore(before.raw())
            }
        }

    private fun latest(
        dataset: String,
        row: String,
        column: String,
    ): Pair<String, CrdtValue>? =
        db
            .first(
                "SELECT timestamp, value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? ORDER BY timestamp DESC LIMIT 1",
                dataset,
                row,
                column,
            )?.let { it["timestamp"] as String to CrdtValue.deserialize(it["value"] as String) }

    private fun valueBefore(message: CrdtMessage): CrdtValue? =
        db
            .first(
                "SELECT value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp < ? ORDER BY timestamp DESC LIMIT 1",
                message.dataset,
                message.row,
                message.column,
                message.timestamp.toString(),
            )?.let { CrdtValue.deserialize(it["value"] as String) }

    private fun CrdtValue.raw(): Any? =
        when (this) {
            is CrdtValue.Number -> if (value == kotlin.math.floor(value)) value.toLong() else value
            is CrdtValue.Text -> value
            else -> null
        }

    private companion object {
        const val SCAN_PER_SET = 40

        /** Emptying `imported_id` changes nothing people see, and one pass over a budget can write thousands of these. */
        const val NOT_AN_ID_CLEARED = "NOT (dataset = 'transactions' AND column = 'financial_id' AND value = '0:')"
    }
}

/**
 * Whether [field] started empty: the row's earliest log entries are its creation, acct, date, amount and the defaults cleared, reconciled
 * and sort_order written in one batch (the same moment and device), and nothing for this column came before the edit. A log that lost the creation, as
 * after a reset of sync, or holds those columns only from separate later edits, proves nothing.
 */
private fun ActualDatabase.startsEmpty(
    row: RowChange,
    field: FieldChange,
): Boolean {
    if (row.dataset != "transactions" || field.column !in EMPTY_AT_START) return false
    val earliest =
        first("SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? ORDER BY timestamp LIMIT 1", row.dataset, row.row)
            ?.let { ActualTimestamp.parse(it["timestamp"] as String) } ?: return false
    if (earliest.toString() >= row.fields.minOf { it.timestamp }) return false
    return CREATION_COLUMNS.all { column ->
        query("SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ?", row.dataset, row.row, column)
            .mapNotNull { ActualTimestamp.parse(it["timestamp"] as String) }
            .any { it.millis == earliest.millis && it.node == earliest.node }
    }
}

private val CREATION_COLUMNS = listOf("acct", "date", "amount", "cleared", "reconciled", "sort_order")

/** The transaction columns a new row leaves unset. */
private val EMPTY_AT_START =
    setOf("category", "description", "notes", "imported_description", "transferred_id", "parent_id", "error", "schedule")

internal class Restore(
    val value: Any?,
)

/**
 * What a transaction's split columns held when the log no longer says, such as after the budget's sync was reset. An
 * edit only stops a split that was one, and a split's parts add up unless the log says otherwise. Without this, undo
 * would bring back a split's part beside a transaction that still counts the whole amount.
 */
private fun splitValueBefore(
    row: RowChange,
    field: FieldChange,
): Restore? {
    if (row.dataset != "transactions" || field.before != null || row.fields.any { it.column == "acct" }) return null
    val stoppedSplitting = field.column == "isParent" && field.after == CrdtValue.Number(0.0)
    return if (field.column == "error") Restore(null) else Restore(1L).takeIf { stoppedSplitting }
}

/**
 * Turns back into one transaction each split in [rows] the undo left without parts, or its amount would count nowhere.
 * The log can't tell a transaction that was split from a split whose lines were edited, so what is left decides.
 */
private fun ActualWriter.stopEmptySplits(rows: List<RowChange>): List<String> {
    val empty =
        rows
            .filter { row -> row.dataset == "transactions" && !row.created && row.fields.any(::mayHaveStartedSplit) }
            .mapNotNull { db.first(EMPTY_SPLIT, it.row)?.get("id") as String? }
    empty.forEach { update("transactions", it, mapOf("isParent" to 0L)) }
    return empty
}

/** Counts each split in [stopped] as reverted, taking it from the unknown or skipped count it was in. */
private fun UndoResult.withStopped(
    stopped: List<String>,
    befores: Map<RowChange, Befores>,
): UndoResult {
    val asked = befores.count { (row, columns) -> row.row in stopped && "isParent" in columns }
    return copy(reverted = reverted + stopped.size, skipped = skipped - (stopped.size - asked), unknown = unknown - asked)
}

internal fun mayHaveStartedSplit(field: FieldChange): Boolean =
    field.column == "isParent" && field.before == null && field.after == CrdtValue.Number(1.0)

private const val EMPTY_SPLIT =
    "SELECT id FROM transactions AS split WHERE id = ? AND isParent = 1 AND tombstone = 0 " +
        "AND NOT EXISTS (SELECT 1 FROM transactions WHERE parent_id = split.id AND tombstone = 0)"

private val INSERT_COLUMNS =
    mapOf(
        "transactions" to listOf("acct", "date", "amount", "sort_order", "cleared", "reconciled"),
        "payees" to listOf("name"),
        "categories" to listOf("name", "cat_group"),
        "category_groups" to listOf("name", "is_income"),
        "accounts" to listOf("name", "offbudget"),
        "rules" to listOf("conditions", "actions", "tombstone"),
        "schedules" to listOf("rule"),
        "dashboard" to listOf("type", "width", "height", "x", "y"),
        "tags" to listOf("tag"),
    )

private val INSERT_MAPPINGS = mapOf("payees" to "payee_mapping", "categories" to "category_mapping")

private val MAPPING_TABLES = setOf("payee_mapping", "category_mapping")

/** Tables without a tombstone column, whose cells go back to these values when nothing was set before. */
private val BLANK_TABLES = setOf("zero_budgets", "reflect_budgets", "zero_budget_months", "notes")

private val BLANK_VALUES = mapOf("amount" to 0L, "carryover" to 0L, "goal" to null, "long_goal" to null, "buffered" to 0L, "note" to null)
