package app.tandemforactual.data.actual

/** The timestamp of the last write to a cell in Actual's change log, or null when the log has none. */
internal fun ActualDatabase.lastWriteTo(
    dataset: String,
    row: String,
    column: String,
): String? =
    first(
        "SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? ORDER BY timestamp DESC LIMIT 1",
        dataset,
        row,
        column,
    )?.get("timestamp") as String?

/** The value a cell held as of [timestamp] by the log's order, or null when the log has no write to it by then. */
internal fun ActualDatabase.loggedValueAt(
    dataset: String,
    row: String,
    column: String,
    timestamp: String,
): CrdtValue? =
    (
        first(
            "SELECT value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp <= ? ORDER BY timestamp DESC LIMIT 1",
            dataset,
            row,
            column,
            timestamp,
        )?.get("value") as String?
    )?.let(CrdtValue::deserialize)

/**
 * Whether a cell took in a write stamped at or before [timestamp] after the log entry [logId] was stored: a change
 * from another device that was made earlier but arrived later.
 */
internal fun ActualDatabase.tookLateWrite(
    dataset: String,
    row: String,
    column: String,
    timestamp: String,
    logId: Long,
): Boolean =
    first(
        "SELECT 1 FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp <= ? AND id > ? LIMIT 1",
        dataset,
        row,
        column,
        timestamp,
        logId,
    ) != null
