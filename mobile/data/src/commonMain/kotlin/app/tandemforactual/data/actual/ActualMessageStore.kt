package app.tandemforactual.data.actual

import androidx.sqlite.SQLiteException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A change to one cell, with its value decoded. */
data class CrdtMessage(
    val timestamp: ActualTimestamp,
    val dataset: String,
    val row: String,
    val column: String,
    val value: CrdtValue,
)

/** The device's clock and Merkle trie, stored in `messages_clock` exactly as Actual stores them. */
data class StoredClock(
    val clock: HybridLogicalClock,
    var merkle: MerkleTrie,
)

/** Applies CRDT messages to an Actual database with Actual's last-writer-wins rules, logging them for sync. */
class ActualMessageStore(
    val db: ActualDatabase,
) {
    private var savedRaw: String? = null
    private var savedClock: Pair<ActualTimestamp, MerkleTrie>? = null

    fun loadClock(): StoredClock {
        val (timestamp, merkle) = savedClock()
        return StoredClock(HybridLogicalClock(timestamp), merkle)
    }

    /** Catches [clock] up with what another connection to this database saved since it was loaded. */
    fun reload(clock: StoredClock) {
        val (timestamp, merkle) = savedClock()
        if (timestamp > clock.clock.timestamp) clock.clock.timestamp = timestamp
        clock.merkle = merkle
    }

    private fun savedClock(): Pair<ActualTimestamp, MerkleTrie> {
        val raw = db.first("SELECT clock FROM messages_clock WHERE id = 1")?.get("clock") as String?
        savedClock?.takeIf { raw != null && raw == savedRaw }?.let { return it }
        val parsed = raw?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val timestamp =
            parsed
                ?.get("timestamp")
                ?.jsonPrimitive
                ?.content
                ?.let(ActualTimestamp::parse)
                ?: ActualTimestamp(0, 0, makeClientId())
        val merkle = parsed?.get("merkle")?.let { MerkleTrie.fromJson(it.jsonObject) } ?: MerkleTrie()
        savedRaw = raw
        savedClock = timestamp to merkle
        return timestamp to merkle
    }

    /** Gives this device a fresh node id, as Actual does when it opens a newly downloaded budget. */
    fun resetNode(clock: StoredClock) {
        clock.clock.timestamp = clock.clock.timestamp.copy(node = makeClientId())
        saveClock(clock)
    }

    fun saveClock(clock: StoredClock) {
        val json =
            buildJsonObject {
                put("timestamp", JsonPrimitive(clock.clock.timestamp.toString()))
                put("merkle", clock.merkle.toJson())
            }.toString()
        db.execute("INSERT OR REPLACE INTO messages_clock (id, clock) VALUES (1, ?)", json)
        savedRaw = json
        savedClock = clock.clock.timestamp to clock.merkle
    }

    /**
     * Applies [messages] in one transaction. Messages already in the log are skipped, older values for a cell are logged
     * but not applied, and messages for schema this version doesn't have are kept in `messages_pending`.
     */
    fun apply(
        messages: List<CrdtMessage>,
        clock: StoredClock,
        deferUnknownSchema: Boolean,
        save: Boolean = true,
    ): List<CrdtMessage> {
        val applied = mutableListOf<CrdtMessage>()
        applyAll(messages.asSequence(), clock, deferUnknownSchema, messages.size.coerceAtLeast(1), save) { applied += it }
        return applied
    }

    /**
     * Applies [messages] in the order they arrive, [batch] at a time, in one transaction, so a budget's whole message log
     * is never in memory at once. A batch is compared with the log after the ones before it were written, which gives
     * every cell the same last writer as one sorted batch, and the Merkle trie is pruned once, at the end. Returns how many
     * cells were written, each also handed to [onApplied].
     */
    fun applyAll(
        messages: Sequence<CrdtMessage>,
        clock: StoredClock,
        deferUnknownSchema: Boolean,
        batch: Int = APPLY_BATCH,
        save: Boolean = true,
        onApplied: (CrdtMessage) -> Unit = {},
    ): Int =
        db.transaction {
            var applied = 0
            messages.chunked(batch).forEach { chunk ->
                val fresh = db.compareWithLog(chunk.distinctBy { it.timestamp.toString() }).sortedBy { it.first.timestamp.toString() }
                for ((message, old) in fresh) {
                    if (!old && applyCell(message, deferUnknownSchema)) {
                        applied++
                        onApplied(message)
                    }
                    db.execute(
                        "INSERT INTO messages_crdt (timestamp, dataset, row, column, value) VALUES (?, ?, ?, ?, ?)",
                        message.timestamp.toString(),
                        message.dataset,
                        message.row,
                        message.column,
                        message.value.serialize(),
                    )
                }
                clock.merkle = clock.merkle.insertAll(fresh.map { it.first.timestamp })
            }
            clock.merkle = clock.merkle.prune()
            if (save) saveClock(clock)
            applied
        }

    private fun applyCell(
        message: CrdtMessage,
        deferUnknownSchema: Boolean,
    ): Boolean {
        val (_, dataset, _, _, value) = message
        return when {
            dataset == "prefs" || dataset == "spreadsheet_cells" -> {
                true
            }

            isLocalOnly(dataset) -> {
                false
            }

            value !is CrdtValue.Unknown -> {
                writeCell(message, deferUnknownSchema)
            }

            deferUnknownSchema -> {
                PendingMessages(db).defer(message)
                false
            }

            else -> {
                throw ActualSchemaException("Unknown value format: ${value.raw}")
            }
        }
    }

    private fun writeCell(
        message: CrdtMessage,
        deferUnknownSchema: Boolean,
    ): Boolean =
        try {
            db.writeCell(message.dataset, message.row, message.column, message.value)
            true
        } catch (error: SQLiteException) {
            if (!deferUnknownSchema ||
                !isMissingSchema(error)
            ) {
                throw ActualSchemaException(error.message ?: "could not apply change", error)
            }
            PendingMessages(db).defer(message)
            false
        }

    /**
     * Applies messages deferred by an older version whose schema or value format is now known, as Actual does when it
     * opens a budget. Ones still unknown stay; ones SQLite keeps rejecting are dropped. Returns how many were applied.
     */
    fun replayPending(): Int = PendingMessages(db).replay()

    companion object {
        private const val APPLY_BATCH = 2_000
        private const val CLIENT_ID_LENGTH = 16
        private const val HEX_DIGITS = "0123456789abcdef"

        fun makeClientId(): String = (1..CLIENT_ID_LENGTH).joinToString("") { HEX_DIGITS.random().toString() }
    }
}

/** The next [limit] messages with a stored timestamp after [since], oldest first, each with its stored timestamp as written. */
fun ActualMessageStore.messagePage(
    since: String,
    limit: Int,
): List<Pair<String, CrdtMessage>> =
    db
        .query(
            "SELECT timestamp, dataset, row, column, value FROM messages_crdt WHERE timestamp > ? ORDER BY timestamp LIMIT ?",
            since,
            limit,
        ).map {
            (it["timestamp"] as String) to
                CrdtMessage(
                    checkNotNull(ActualTimestamp.parse(it["timestamp"] as String)),
                    it["dataset"] as String,
                    it["row"] as String,
                    it["column"] as String,
                    CrdtValue.deserialize(it["value"] as String),
                )
        }

/** How many messages the log holds with a timestamp after [since]. */
fun ActualMessageStore.countAfter(since: String): Int =
    (db.query("SELECT count(*) AS n FROM messages_crdt WHERE timestamp > ?", since).single().getValue("n") as Long).toInt()

/**
 * The dataset, row and column the log holds under each of [timestamps] it has, found a few hundred at a time so no statement
 * binds more than SQLite allows.
 */
fun ActualMessageStore.loggedAmong(timestamps: List<String>): Map<String, Triple<String, String, String>> =
    timestamps
        .chunked(LOOKUP_BATCH)
        .flatMap { batch ->
            db
                .query(
                    "SELECT timestamp, dataset, row, column FROM messages_crdt WHERE timestamp IN (${batch.joinToString(",") { "?" }})",
                    *batch.toTypedArray(),
                ).map { it["timestamp"] as String to Triple(it["dataset"] as String, it["row"] as String, it["column"] as String) }
        }.toMap()

private const val LOOKUP_BATCH = 500

/** The newest row of the message log, in the order messages were saved here rather than by their timestamps. */
internal fun ActualDatabase.lastLogged(): Long = first("SELECT max(id) AS id FROM messages_crdt")?.get("id") as Long? ?: 0L

/** The id this copy signs its own messages with, or null when it can't be read, so they can't be told from others'. */
fun ActualDatabase.savedNode(): String? {
    val clock = first("SELECT clock FROM messages_clock WHERE id = 1")?.get("clock") as String? ?: return null
    val saved = runCatching { Json.parseToJsonElement(clock).jsonObject.getValue("timestamp") }.getOrNull() as? JsonPrimitive
    return saved?.content?.let(ActualTimestamp::parse)?.node
}

/** How many edits the device [node] saved here after row [logged]; the messages written in one millisecond are one edit. */
fun ActualDatabase.loggedAfter(
    logged: Long,
    node: String,
): Int =
    query(
        "SELECT count(DISTINCT substr(timestamp, 1, $ISO_LENGTH)) AS n FROM messages_crdt " +
            "WHERE id > ?1 AND substr(timestamp, -length(?2)) = ?2",
        logged,
        node,
    ).single()
        .getValue("n")
        .let { (it as Long).toInt() }

private const val ISO_LENGTH = 24

class ActualSchemaException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

private fun ActualDatabase.compareWithLog(messages: List<CrdtMessage>): List<Pair<CrdtMessage, Boolean>> =
    messages.mapNotNull { message ->
        val logged =
            query(
                "SELECT timestamp FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp >= ?",
                message.dataset,
                message.row,
                message.column,
                message.timestamp.toString(),
            ).map { it["timestamp"] as String }
        val ts = message.timestamp.toString()
        when {
            logged.isEmpty() -> message to false
            ts in logged -> null
            else -> message to logged.any { it > ts }
        }
    }
