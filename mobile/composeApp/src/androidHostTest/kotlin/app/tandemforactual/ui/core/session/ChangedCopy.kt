package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SetAsideCopy

/**
 * A device copy of `budget-1` with [changes] of its own that Actual may lack. No sync has confirmed anything unless
 * [exact], as after an update, and a copy that isn't [readable] fails to open.
 */
internal class ChangedCopy(
    var changes: Int = 2,
    private val exact: Boolean = true,
    private val readable: Boolean = true,
    private val setAside: Boolean = false,
    /** Whether the changes were saved at separate moments, so each counts; those of one moment are one. */
    private val apart: Boolean = false,
    /** Queued edits the copy has already applied. */
    private val applied: Set<String> = emptySet(),
) : ActualBudgetFiles {
    val removed = mutableListOf<String>()
    val retired = mutableListOf<String>()
    val opened = mutableListOf<String>()

    override fun open(budgetId: String): ActualDatabase? {
        check(readable) { "The copy can't be read" }
        opened += budgetId
        return if (budgetId != "budget-1" || budgetId in removed) null else database(budgetId)
    }

    /** With [setAside], an earlier copy that holds a change of its own. */
    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> {
        val copy = SetAsideCopy(keyInfo = null) { database(budgetId, SET_ASIDE_CHANGES) }
        return if (setAside && budgetId == "budget-1") listOf(copy) else emptyList()
    }

    private fun database(
        budgetId: String,
        changes: Int = this.changes,
    ) = ActualDatabase(AndroidSQLiteDriver().open(":memory:")).also { db ->
        db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
        db.execute("CREATE TABLE tandem_budget_edits (operation_id TEXT PRIMARY KEY, outcome TEXT NOT NULL)")
        applied.forEach { db.execute("INSERT INTO tandem_budget_edits (operation_id, outcome) VALUES (?, '')", it) }
        db.execute("INSERT INTO messages_clock (id, clock) VALUES (1, ?)", """{"timestamp":"${stamp(0)}","merkle":{}}""")
        db.execute(
            "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, " +
                "dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, value BLOB NOT NULL)",
        )
        repeat(changes) { change ->
            db.execute("INSERT INTO messages_crdt VALUES (NULL, ?, 'payees', 'payee-1', 'name', 'S:Shop')", stamp(change + 1))
        }
        db.execute(
            "CREATE TABLE tandem_direct_sync " +
                "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT, confirmed INTEGER)",
        )
        db.execute("INSERT INTO tandem_direct_sync VALUES (1, 'file-1', ?, NULL, ?)", budgetId, if (exact) 0L else null)
    }

    private fun stamp(counter: Int) = "2026-11-12T00:00:00.00${if (apart) counter else 0}Z-000$counter-0123456789abcdef"

    override fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase = error("Nothing is downloaded")

    override fun remove(budgetId: String) {
        removed += budgetId
    }

    override fun snapshot(
        budgetId: String,
        write: (path: String) -> Unit,
    ): ByteArray = ByteArray(0)

    override fun retire(
        budgetId: String,
        label: String,
    ) {
        retired += budgetId
    }

    private companion object {
        const val SET_ASIDE_CHANGES = 1
    }
}
