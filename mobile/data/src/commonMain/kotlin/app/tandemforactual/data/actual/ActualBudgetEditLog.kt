package app.tandemforactual.data.actual

/** How a budget edit sent as [operationId] keeps its outcome, so a resend can return it. */
class EditOnce<T>(
    val operationId: String,
    val encode: (T) -> String,
    val decode: (String) -> T,
)

/**
 * The budget edits this device applied, by the operation id its queue sent them with. Each id is saved in the same
 * transaction as its edit, so a resend after Tandem closed mid-send returns the first outcome instead of editing again.
 */
class ActualBudgetEditLog(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db

    init {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_budget_edits (operation_id TEXT PRIMARY KEY, outcome TEXT NOT NULL)")
    }

    /** The outcome saved for [operationId], or null when no edit was applied with it. */
    fun find(operationId: String): String? =
        db.first("SELECT outcome FROM tandem_budget_edits WHERE operation_id = ?", operationId)?.get("outcome") as String?

    /**
     * Runs [edit] as one transaction, saving [once]'s operation id with its outcome; nothing is saved when it fails. With
     * [made], it also fails when the edit replaces a change another device made since then.
     */
    fun <T> applyOnce(
        once: EditOnce<T>?,
        made: EditMoment? = null,
        edit: () -> T,
    ): T =
        writer.batch {
            val loggedBefore = db.first("SELECT max(id) AS id FROM messages_crdt")?.get("id") as Long? ?: 0L
            val result = edit()
            if (made != null) {
                NewerChanges(db, writer.clock.clock.timestamp.node).requireNoneReplaced(made, loggedBefore)
            }
            if (once != null) {
                db.execute(
                    "INSERT INTO tandem_budget_edits (operation_id, outcome) VALUES (?, ?)",
                    once.operationId,
                    once.encode(result),
                )
            }
            result
        }
}

/** Which of [operationIds] this copy has applied, as a transaction write or a budget edit. */
fun ActualDatabase.appliedOperations(operationIds: Collection<String>): Set<String> {
    val tables =
        listOf("tandem_operations", "tandem_budget_edits")
            .filter { first("SELECT 1 AS found FROM sqlite_master WHERE name = ?", it) != null }
    val applied = mutableSetOf<String>()
    operationIds.chunked(LOOKUP_BATCH).forEach { ids ->
        tables.forEach { table ->
            query("SELECT operation_id FROM $table WHERE operation_id IN (${ids.joinToString { "?" }})", *ids.toTypedArray())
                .forEach { applied += it["operation_id"] as String }
        }
    }
    return applied
}

private const val LOOKUP_BATCH = 500
