package app.tandemforactual.data.actual

/**
 * What earlier versions of Tandem put before a UUID in the `imported_id` of the transactions they added, which kept
 * Actual's file import from matching them. That UUID is now the new row's own id, and `imported_id` stays empty.
 */
const val TANDEM_ID_PREFIX = "tandem:"

private val TRANSACTION_UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)

internal fun isNewTransactionId(id: String): Boolean = TRANSACTION_UUID.matches(id.removePrefix(TANDEM_ID_PREFIX))

/** Finds and clears the ids earlier versions of Tandem left in `imported_id`. */
class TandemTransactionIds(
    private val db: ActualDatabase,
) {
    /** The row [id] names, which for a transaction that was never added is the one adding it creates. */
    fun rowId(id: String): String = if (id.startsWith(TANDEM_ID_PREFIX)) addedRow(id) ?: id.removePrefix(TANDEM_ID_PREFIX) else id

    /**
     * The row each of [tandemIds] was added as, leaving out those not in the budget. The change log still names a row
     * whose id was cleared here or on another device.
     */
    fun rows(tandemIds: Collection<String>): Map<String, String> =
        buildMap {
            tandemIds.forEach { id -> (addedRow(id) ?: ownRow(id.removePrefix(TANDEM_ID_PREFIX)))?.let { put(id, it) } }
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

    /** The transactions still holding an id from an earlier version. */
    fun uncleared(): List<String> =
        db
            .query("SELECT id FROM transactions WHERE tombstone = 0 AND financial_id LIKE '$TANDEM_ID_PREFIX%' ORDER BY id")
            .map { it["id"] as String }
}

/** Empties the `imported_id` of [rows] and nothing else, as one change. */
fun ActualWriter.clearImportedIds(rows: List<String>) = batch { rows.forEach { update("transactions", it, mapOf("financial_id" to null)) } }
