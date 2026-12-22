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

/** Finds the changes from other devices that an edit made earlier is about to replace. */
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

    /** Fails when a message logged after [loggedBefore] replaces a different value another device wrote since [made]. */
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
                .first(
                    "SELECT value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp > ? " +
                        "AND id > ? AND id <= ? AND substr(timestamp, -length(?)) != ? ORDER BY timestamp DESC LIMIT 1",
                    mine.dataset,
                    mine.row,
                    mine.column,
                    since,
                    made.seenThrough,
                    loggedBefore,
                    node,
                    node,
                )?.get("value") as String?
        return theirs != null && !keeps(mine, theirs, since)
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

    private companion object {
        const val NO_NODE = "0000000000000000"

        /** A schedule's next date follows from its rule, and every Actual client moves it on by itself. */
        val DERIVED_DATASETS = setOf("schedules_next_date")

        /** Orders are merged with the live one before they're saved, and goals only repeat what templates worked out. */
        val DERIVED_COLUMNS = setOf("sort_order", "goal", "long_goal")
    }
}
