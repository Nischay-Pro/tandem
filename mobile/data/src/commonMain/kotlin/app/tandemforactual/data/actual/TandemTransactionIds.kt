package app.tandemforactual.data.actual

/**
 * What earlier versions of Tandem put before a UUID in the `imported_id` of the transactions they added, which kept
 * Actual's file import from matching them. That UUID is now the new row's own id, and `imported_id` stays empty.
 */
const val TANDEM_ID_PREFIX = "tandem:"

private const val HEX_DIGIT = "[0-9a-f]"

/** A UUID as both a regular expression and a SQLite GLOB. */
private val UUID_PATTERN = listOf(8, 4, 4, 4, 12).joinToString("-") { HEX_DIGIT.repeat(it) }

private val TRANSACTION_UUID = Regex(UUID_PATTERN)

/** Matches in SQLite what [isTandemId] does. GLOB minds case, so a bank's own id such as `TANDEM:1` never counts. */
internal val TANDEM_ID_GLOB = TANDEM_ID_PREFIX + UUID_PATTERN

/** Whether an earlier version of Tandem made [id]: the exact prefix and a whole UUID, and nothing a bank could send. */
fun isTandemId(id: String): Boolean = id.startsWith(TANDEM_ID_PREFIX) && TRANSACTION_UUID.matches(id.removePrefix(TANDEM_ID_PREFIX))

internal fun isNewTransactionId(id: String): Boolean = TRANSACTION_UUID.matches(id) || isTandemId(id)

/** Finds and clears the ids earlier versions of Tandem left in `imported_id`. */
class TandemTransactionIds(
    private val db: ActualDatabase,
) {
    /** The row [id] names, which for a transaction that was never added is the one adding it creates. */
    fun rowId(id: String): String = if (isTandemId(id)) addedRow(id) ?: id.removePrefix(TANDEM_ID_PREFIX) else id

    /**
     * The row each of [tandemIds] was added as, leaving out those not in the budget. The change log still names a row
     * whose id was cleared here or on another device.
     */
    fun rows(tandemIds: Collection<String>): Map<String, String> {
        val added = addedRows()
        return buildMap {
            tandemIds.filter(::isTandemId).forEach { id ->
                (added[id] ?: ownRow(id.removePrefix(TANDEM_ID_PREFIX)))?.let { put(id, it) }
            }
        }
    }

    fun ownRow(id: String): String? = db.first("SELECT id FROM transactions WHERE id = ?", id)?.get("id") as String?

    private fun addedRow(tandemId: String): String? =
        (
            db.first("SELECT id FROM transactions WHERE financial_id = ? ORDER BY tombstone LIMIT 1", tandemId)
                ?: db.first(
                    "SELECT row AS id FROM messages_crdt WHERE dataset = 'transactions' AND column = 'financial_id' AND value = ? LIMIT 1",
                    CrdtValue.Text(tandemId).serialize(),
                )
        )?.get("id") as String?

    /** Every id an earlier version added a transaction with, by that id; a live row wins over a deleted one. */
    private fun addedRows(): Map<String, String> {
        val logged =
            db.query(
                "SELECT row AS id, substr(value, 3) AS tandem_id FROM messages_crdt " +
                    "WHERE dataset = 'transactions' AND column = 'financial_id' AND value GLOB ?",
                CrdtValue.Text(TANDEM_ID_GLOB).serialize(),
            )
        val stored =
            db.query(
                "SELECT id, financial_id AS tandem_id FROM transactions WHERE financial_id GLOB ? ORDER BY tombstone DESC",
                TANDEM_ID_GLOB,
            )
        return (logged + stored).associate { it["tandem_id"] as String to it["id"] as String }
    }

    /** The transactions still holding an id an earlier version made, by row with that id. */
    fun uncleared(): Map<String, String> =
        db
            .query(
                "SELECT id, financial_id FROM transactions WHERE tombstone = 0 AND (financial_id GLOB ? OR financial_id GLOB ?) ORDER BY id",
                TANDEM_ID_GLOB,
                TANDEM_FILE_ID_GLOB,
            ).associate { it["id"] as String to it["financial_id"] as String }
            .filterValues { bankImportedId(it) == null }
}

/** Empties the `imported_id` of [rows], given with the ids an earlier version made, and nothing else, as one change. */
fun ActualWriter.clearImportedIds(rows: Map<String, String>) =
    batch {
        TandemFileImports(db).addUndated(rows.filterValues(::isTandemFileId).keys)
        rows.keys.forEach { update("transactions", it, mapOf("financial_id" to null)) }
    }
