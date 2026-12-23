package app.tandemforactual.data.actual

/** The error code of an edit rolled back because another device changed the same thing after the edit was made. */
const val CHANGED_ON_ANOTHER_DEVICE = "changed_on_another_device"

/** When an edit was made: by the device's clock, and the last row of the message log the copy held by then. */
class EditMoment(
    val epochMillis: Long,
    val seenThrough: Long,
)

/**
 * When messages reached this device's copy. Another device's clock can run ahead, so a change can be stamped later than
 * an edit made with that change already on screen.
 */
class MessageArrivals(
    private val db: ActualDatabase,
) {
    init {
        db.execute("CREATE TABLE IF NOT EXISTS tandem_arrivals (logged INTEGER PRIMARY KEY, at INTEGER NOT NULL)")
    }

    /** Records that every message now in the log was here by [epochMillis]. */
    fun note(epochMillis: Long) {
        val last = db.first("SELECT max(id) AS id FROM messages_crdt")?.get("id") ?: return
        db.execute("INSERT OR IGNORE INTO tandem_arrivals (logged, at) VALUES (?, ?)", last, epochMillis)
    }

    fun momentOf(epochMillis: Long): EditMoment {
        val seen = db.first("SELECT max(logged) AS id FROM tandem_arrivals WHERE at <= ?", epochMillis)?.get("id")
        return EditMoment(epochMillis, seen as Long? ?: 0L)
    }
}

/** Finds the changes from other devices that an edit made earlier is about to replace, or to delete with their row. */
internal class NewerChanges(
    private val db: ActualDatabase,
    private val node: String,
) {
    private class Cell(
        val dataset: String,
        val row: String,
        val column: String,
        val value: String,
    )

    private class Change(
        val column: String,
        val value: String,
        val timestamp: String,
    )

    /**
     * Fails when a message logged after [loggedBefore] replaces a different value another device wrote since [made], or
     * deletes a row it changed.
     */
    fun requireNoneReplaced(
        made: EditMoment,
        loggedBefore: Long,
    ) {
        if (written(loggedBefore).any { replacesNewer(it, made, loggedBefore) }) {
            throw ActualEditException("Another device changed this after the edit was made", CHANGED_ON_ANOTHER_DEVICE)
        }
    }

    private fun written(loggedBefore: Long): List<Cell> =
        db
            .query(
                "SELECT dataset, row, column, value, max(id) AS id FROM messages_crdt WHERE id > ? GROUP BY dataset, row, column",
                loggedBefore,
            ).map { Cell(it["dataset"] as String, it["row"] as String, it["column"] as String, it["value"] as String) }
            .filterNot { it.dataset in DERIVED_DATASETS || it.column in DERIVED_COLUMNS }

    private fun replacesNewer(
        mine: Cell,
        made: EditMoment,
        loggedBefore: Long,
    ): Boolean {
        val since = ActualTimestamp(made.epochMillis, 0, NO_NODE).toString()
        val theirs =
            db
                .query(
                    "SELECT column, value, timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND timestamp > ? " +
                        "AND id > ? AND id <= ? AND substr(timestamp, -length(?)) != ? ORDER BY timestamp DESC",
                    mine.dataset,
                    mine.row,
                    since,
                    made.seenThrough,
                    loggedBefore,
                    node,
                    node,
                ).map { Change(it["column"] as String, it["value"] as String, it["timestamp"] as String) }
        if (mine.column == TOMBSTONE && mine.value == DELETED) {
            return theirs
                .distinctBy { it.column }
                .any { it.column !in ROW_COLUMNS_ANYONE_WRITES && !alreadyReplaced(mine, it, loggedBefore) }
        }
        val latest = theirs.firstOrNull { it.column == mine.column }
        return latest != null && !keeps(mine, latest.value, since) && !alreadyReplaced(mine, latest, loggedBefore)
    }

    /** Whether this device wrote another value over [theirs] since, which only happens once the person chose that. */
    private fun alreadyReplaced(
        mine: Cell,
        theirs: Change,
        loggedBefore: Long,
    ): Boolean {
        if (mine.dataset == "notes") return false
        val last =
            db.first(
                "SELECT value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp > ? AND id <= ? " +
                    "ORDER BY timestamp DESC LIMIT 1",
                mine.dataset,
                mine.row,
                theirs.column,
                theirs.timestamp,
                loggedBefore,
            )
        return last != null && last["value"] != theirs.value
    }

    private fun keeps(
        mine: Cell,
        theirs: String,
        since: String,
    ): Boolean =
        when {
            mine.value == theirs -> {
                true
            }

            mine.dataset == "notes" -> {
                val before = db.loggedValueAt(mine.dataset, mine.row, mine.column, since)?.serialize()
                keepsNoteLines(lines(before), lines(theirs), lines(mine.value))
            }

            else -> {
                false
            }
        }

    /** Moving money adds a line to the month's note, or takes its own line out again, and leaves the others alone. */
    private fun keepsNoteLines(
        before: List<String>,
        theirs: List<String>,
        mine: List<String>,
    ): Boolean = mine.containsAll(theirs - before.toSet()) && mine.none { it in before && it !in theirs }

    private fun lines(value: String?): List<String> = text(value).split("\n").filter { it.isNotEmpty() }

    private fun text(value: String?): String = value?.let { (CrdtValue.deserialize(it) as? CrdtValue.Text)?.value }.orEmpty()
}

private const val NO_NODE = "0000000000000000"
private const val TOMBSTONE = "tombstone"
private const val DELETED = "N:1"

/** A schedule's next date follows from its rule, and every Actual client moves it on by itself. */
private val DERIVED_DATASETS = setOf("schedules_next_date")

/** Orders are merged with the live one before they're saved, goals only repeat what templates worked out, and a bank sync writes balances. */
private val DERIVED_COLUMNS =
    setOf(
        "sort_order",
        "goal",
        "long_goal",
        "balance_current",
        "balance_available",
        "balance_limit",
        "last_sync",
        "bank_sync_status",
    )

/** What Actual writes to a row by itself, or for its neighbours, so it's no reason to keep a row being deleted. */
private val ROW_COLUMNS_ANYONE_WRITES = DERIVED_COLUMNS + setOf(TOMBSTONE, "goal_def", "cleanup_def", "template_settings", "completed")
