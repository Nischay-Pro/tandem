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
