package app.tandemforactual.data.actual

import androidx.sqlite.SQLiteException

/** Changes kept in `messages_pending` because this version doesn't know their table, column or value format yet. */
internal class PendingMessages(
    private val db: ActualDatabase,
) {
    private data class PendingCell(
        val dataset: String,
        val row: String,
        val column: String,
        val value: String,
    )

    private enum class Replay { APPLIED, NEWER_VERSION, FAILED }

    fun defer(message: CrdtMessage) {
        db.execute(PENDING_MESSAGES_TABLE_SQL)
        db.execute(
            """
            INSERT INTO messages_pending (timestamp, dataset, row, column, value) VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(dataset, row, column) DO UPDATE SET timestamp = excluded.timestamp, value = excluded.value
            WHERE excluded.timestamp > messages_pending.timestamp
            """.trimIndent(),
            message.timestamp.toString(),
            message.dataset,
            message.row,
            message.column,
            message.value.serialize(),
        )
    }

    /** Applies what's now known, keeps what's still unknown and drops what SQLite keeps rejecting; returns how many applied. */
    fun replay(): Int =
        db.transaction {
            db.execute(PENDING_MESSAGES_TABLE_SQL)
            db.execute(
                """
                DELETE FROM messages_pending WHERE EXISTS (SELECT 1 FROM messages_crdt c WHERE c.dataset = messages_pending.dataset
                  AND c.row = messages_pending.row AND c.column = messages_pending.column AND c.timestamp > messages_pending.timestamp)
                """.trimIndent(),
            )
            var waiting =
                db.query("SELECT dataset, row, column, value FROM messages_pending ORDER BY timestamp").map {
                    PendingCell(it["dataset"] as String, it["row"] as String, it["column"] as String, it["value"] as String)
                }
            var applied = 0
            while (waiting.isNotEmpty()) {
                val outcomes = waiting.map { it to replayOne(it) }
                applied += outcomes.count { it.second == Replay.APPLIED }
                val failed = outcomes.filter { it.second == Replay.FAILED }.map { it.first }
                val stuck = failed.size == waiting.size
                if (stuck) failed.forEach { it.forget() }
                waiting = if (stuck) emptyList() else failed
            }
            applied
        }

    private fun replayOne(cell: PendingCell): Replay {
        val value = CrdtValue.deserialize(cell.value)
        return when {
            isLocalOnly(cell.dataset) -> Replay.FAILED
            value is CrdtValue.Unknown -> Replay.NEWER_VERSION
            else -> write(cell, value)
        }
    }

    private fun write(
        cell: PendingCell,
        value: CrdtValue,
    ): Replay {
        val outcome =
            try {
                db.writeCell(cell.dataset, cell.row, cell.column, value)
                Replay.APPLIED
            } catch (error: SQLiteException) {
                failure(error)
            }
        if (outcome == Replay.APPLIED) cell.forget()
        return outcome
    }

    private fun failure(error: Exception): Replay =
        when {
            isMissingSchema(error) -> Replay.NEWER_VERSION
            DETERMINISTIC_SQLITE_ERROR.containsMatchIn(error.message.orEmpty()) -> Replay.FAILED
            else -> throw error
        }

    private fun PendingCell.forget() =
        db.execute("DELETE FROM messages_pending WHERE dataset = ? AND row = ? AND column = ?", dataset, row, column)

    private companion object {
        const val PENDING_MESSAGES_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS messages_pending (dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, " +
                "timestamp TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY (dataset, row, column))"
    }
}

private val DETERMINISTIC_SQLITE_ERROR =
    Regex(
        "constraint failed|datatype mismatch|cannot store|generated column|string or blob too big|syntax error",
        RegexOption.IGNORE_CASE,
    )

private val LOCAL_ONLY_TABLES = setOf("kvcache", "kvcache_key", "db_version", "schedules_json_paths")
private val LOCAL_ONLY_PREFIXES = listOf("messages_", "tandem_", "sqlite_", "v_", "__")

/** Tables holding this device's own sync, key and cache state, which no synced change may write. */
internal fun isLocalOnly(dataset: String): Boolean {
    val name = dataset.lowercase()
    return name in LOCAL_ONLY_TABLES || LOCAL_ONLY_PREFIXES.any(name::startsWith)
}

internal fun isMissingSchema(error: Exception): Boolean {
    val text = error.message.orEmpty()
    return "no such table" in text || "no such column" in text || "has no column named" in text
}

/** Sets one cell of [dataset], adding its row when it isn't there yet. */
internal fun ActualDatabase.writeCell(
    dataset: String,
    row: String,
    column: String,
    value: CrdtValue,
) {
    val bound: Any? = (value as? CrdtValue.Number)?.value ?: (value as? CrdtValue.Text)?.value
    val exists = first("SELECT 1 AS found FROM ${quoteIdentifier(dataset)} WHERE id = ?", row) != null
    if (exists) {
        execute("UPDATE ${quoteIdentifier(dataset)} SET ${quoteIdentifier(column)} = ? WHERE id = ?", bound, row)
    } else {
        execute("INSERT INTO ${quoteIdentifier(dataset)} (id, ${quoteIdentifier(column)}) VALUES (?, ?)", row, bound)
    }
}

private fun quoteIdentifier(identifier: String): String = "\"" + identifier.replace("\"", "\"\"") + "\""
