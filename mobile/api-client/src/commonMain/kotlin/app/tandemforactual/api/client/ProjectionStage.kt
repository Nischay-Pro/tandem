package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.Row
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetRecordDisplayMetadata
import app.tandemforactual.data.store.RemoteBudgetRecord

/**
 * The projection of one budget as rows of the Actual database itself, so a snapshot of any size is written, paged and
 * compared with what was last served by SQLite and never held in memory.
 */
internal class ProjectionStage(
    private val db: ActualDatabase,
    private val budgetId: String,
    private val generation: String,
) {
    /** The token of the refresh that filled the stage completely, or null when there is no complete stage. */
    fun owner(): String? {
        ensurePrefs()
        if (db.first("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'tandem_stage'") == null) return null
        return db.first("SELECT value FROM tandem_prefs WHERE id = 'stageOwner'")?.get("value") as String?
    }

    /**
     * Replaces the stage with the records [produce] hands to its sink, written in batches, and marks it as belonging to the
     * refresh with the token [owner]; returns what [produce] returns.
     */
    fun <T> fill(
        owner: String,
        produce: ((RemoteBudgetRecord) -> Unit) -> T,
    ): T {
        drop()
        db.execute(CREATE)
        val batch = ArrayList<RemoteBudgetRecord>(BATCH)
        val flush = {
            db.transaction { batch.forEach(::insert) }
            batch.clear()
        }
        return produce { record ->
            batch += record
            if (batch.size == BATCH) flush()
        }.also {
            flush()
            db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('stageOwner', ?)", owner)
        }
    }

    fun drop() {
        ensurePrefs()
        db.transaction {
            db.execute("DROP TABLE IF EXISTS tandem_stage")
            db.execute("DELETE FROM tandem_prefs WHERE id = 'stageOwner'")
        }
    }

    /** Whether the stage holds the record with this key. */
    fun has(
        type: String,
        id: String?,
    ): Boolean = db.first("SELECT 1 FROM tandem_stage WHERE type = ? AND id = ?", type, id) != null

    /** The next [limit] records after the given key, in the order the cache checks pages in. */
    fun page(
        afterType: String?,
        afterId: String?,
        limit: Int,
    ): List<RemoteBudgetRecord> =
        (if (afterType == null) db.query(FIRST_PAGE, limit) else db.query(NEXT_PAGE, afterType, afterId, limit)).map(::record)

    /** Records whose revision differs from the one last served, up to [limit]. */
    fun changed(limit: Int): List<BudgetChange> = db.query(CHANGED, limit).map { BudgetChange.Upsert(record(it)) }

    /** Records last served that the stage no longer has, up to [limit]. */
    fun removed(limit: Int): List<BudgetChange> =
        db.query(REMOVED, limit).map {
            BudgetChange.Delete(budgetId, it["type"] as String, it["id"] as String, it["revision"] as String)
        }

    /** Makes the served revisions equal to the stage's, touching only the rows that differ. */
    fun adopt() {
        db.execute(
            "DELETE FROM tandem_projection WHERE NOT EXISTS (SELECT 1 FROM tandem_stage s WHERE s.type = tandem_projection.type AND s.id = tandem_projection.id)",
        )
        db.execute(
            "INSERT OR REPLACE INTO tandem_projection (type, id, revision) SELECT s.type, s.id, s.revision FROM tandem_stage s " +
                "LEFT JOIN tandem_projection p ON p.type = s.type AND p.id = s.id WHERE p.revision IS NULL OR p.revision != s.revision",
        )
    }

    private fun ensurePrefs() = db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")

    private fun insert(record: RemoteBudgetRecord) =
        db.execute(
            INSERT,
            record.recordType,
            record.recordId,
            record.revision,
            record.bodyJson,
            record.recordDate,
            record.accountId,
            record.categoryId,
            record.payeeId,
            record.amountMinor,
            record.budgetMonth,
            record.displayMetadata?.displayName,
            record.displayMetadata?.notes,
        )

    private fun record(row: Row) =
        RemoteBudgetRecord(
            budgetId = budgetId,
            recordType = row["type"] as String,
            recordId = row["id"] as String,
            revision = row["revision"] as String,
            bodyJson = row["body"] as String,
            generation = generation,
            recordDate = row["record_date"] as String?,
            accountId = row["account_id"] as String?,
            categoryId = row["category_id"] as String?,
            payeeId = row["payee_id"] as String?,
            amountMinor = row["amount_minor"] as Long?,
            budgetMonth = row["budget_month"] as String?,
            displayMetadata = BudgetRecordDisplayMetadata(row["display_name"] as String?, row["display_notes"] as String?),
        )
}

private const val BATCH = 1_000
private const val CREATE =
    "CREATE TABLE tandem_stage (type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, body TEXT NOT NULL, " +
        "record_date TEXT, account_id TEXT, category_id TEXT, payee_id TEXT, amount_minor INTEGER, budget_month TEXT, " +
        "display_name TEXT, display_notes TEXT, PRIMARY KEY (type, id)) WITHOUT ROWID"
private const val INSERT =
    "INSERT INTO tandem_stage (type, id, revision, body, record_date, account_id, category_id, payee_id, amount_minor, " +
        "budget_month, display_name, display_notes) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
private const val FIRST_PAGE = "SELECT * FROM tandem_stage ORDER BY type, id LIMIT ?"
private const val NEXT_PAGE = "SELECT * FROM tandem_stage WHERE (type, id) > (?, ?) ORDER BY type, id LIMIT ?"
private const val CHANGED =
    "SELECT s.* FROM tandem_stage s LEFT JOIN tandem_projection p ON p.type = s.type AND p.id = s.id " +
        "WHERE p.revision IS NULL OR p.revision != s.revision ORDER BY s.type, s.id LIMIT ?"
private const val REMOVED =
    "SELECT p.type, p.id, p.revision FROM tandem_projection p LEFT JOIN tandem_stage s ON s.type = p.type AND s.id = p.id " +
        "WHERE s.id IS NULL ORDER BY p.type, p.id LIMIT ?"
