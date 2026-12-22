package app.tandemforactual.data.actual

/** What earlier versions of Tandem put before a hash and a number in the `imported_id` of rows read from a file. */
const val TANDEM_FILE_ID_PREFIX = "tandem-import-"

private val FILE_ID_HASH = "[0-9a-f]".repeat(16)

private val FILE_ID = Regex("$TANDEM_FILE_ID_PREFIX$FILE_ID_HASH-[0-9]+")

/** Narrows a query to ids [isTandemFileId] then checks whole, since GLOB can't ask for only digits to the end. */
internal val TANDEM_FILE_ID_GLOB = "$TANDEM_FILE_ID_PREFIX$FILE_ID_HASH-[0-9]*"

/** Whether an earlier version of Tandem made [id] for a row read from a file, so Actual can't match it to the bank's. */
fun isTandemFileId(id: String): Boolean = FILE_ID.matches(id)

/** The `imported_id` a bank or a file gave, or null when there is none or an earlier version of Tandem made it. */
fun bankImportedId(importedId: String?): String? = importedId?.takeUnless { isTandemId(it) || isTandemFileId(it) }

/** Picks the rows in `tandem_file_imports` in a query. */
internal const val READ_FROM_A_FILE = "IN (SELECT id FROM tandem_file_imports)"

/** A transaction read from, or matched to, a row of a file, with the date, amount and payee the file gave it. */
data class FileRow(
    val id: String,
    val date: String,
    val amount: Long,
    val payee: String?,
)

/**
 * Which transactions this device read from a file. Without an id of the bank's they look like ones entered by hand in
 * Actual's data, and one matched to a row keeps its own date and payee and can be corrected, so Tandem keeps what the file said beside its own
 * settings and never syncs it.
 */
internal class TandemFileImports(
    private val db: ActualDatabase,
) {
    init {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_file_imports (id TEXT PRIMARY KEY, date TEXT, amount INTEGER, payee TEXT)")
    }

    fun add(rows: List<FileRow>) =
        rows.forEach {
            db.execute(
                "INSERT OR REPLACE INTO tandem_file_imports (id, date, amount, payee) VALUES (?, ?, ?, ?)",
                it.id,
                it.date,
                it.amount,
                it.payee,
            )
        }

    /** Adds transactions an earlier version read from a file, without what the file said. */
    fun addUndated(ids: Collection<String>) = ids.forEach { db.execute("INSERT OR IGNORE INTO tandem_file_imports (id) VALUES (?)", it) }

    /** Forgets transactions whose import was undone, so their rows can be read again. */
    fun remove(ids: Collection<String>) = ids.forEach { db.execute("DELETE FROM tandem_file_imports WHERE id = ?", it) }

    /** Follows a change to whether the account's files are read with their signs reversed. */
    fun reverseAmounts(ids: Collection<String>) =
        ids.forEach { db.execute("UPDATE tandem_file_imports SET amount = -amount WHERE id = ?", it) }
}
