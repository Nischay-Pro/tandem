package app.tandemforactual.api.client

import app.tandemforactual.data.actual.TandemTransactionIds
import app.tandemforactual.data.actual.clearImportedIds
import app.tandemforactual.data.store.RemoteBudgetSnapshot
import app.tandemforactual.data.store.reasonFor

/** Builds the mobile cache projection at the same checkpoint as the completed CRDT sync. */
suspend fun ActualDirectBudget.refreshProjection(today: String): RemoteBudgetSnapshot =
    checkNotNull(refreshProjection(today, null)).snapshot

/**
 * Syncs, then projects the budget as of the local clock. Returns null when the projection last served at
 * [servedCursor] is still current: the clock, day and Actual release all match, so nothing could have changed.
 */
internal suspend fun ActualDirectBudget.refreshProjection(
    today: String,
    servedCursor: String?,
): DirectProjection? {
    synchronize()
    if (writeLock.reasonFor(groupId) == null && locked { runSchedulesLocally(today) }) synchronize()
    clearTandemIds()
    return locked {
        val timestamp = clock.clock.timestamp.toString()
        val state = "$timestamp|$today|${server.knownRelease}"
        val current = servedCursor != null && served == "$servedCursor|$state" && storedCursor() == servedCursor
        if (current) {
            null
        } else {
            DirectProjection(BudgetSyncJson.projectDirectSnapshot(reader.read(today), groupId, cacheGeneration, timestamp), state)
        }
    }
}

/**
 * Empties the `imported_id` earlier versions of Tandem filled, so Actual's file import matches those transactions
 * instead of adding them again. Each batch uploads before the next, and every pass finds only what is left, so an
 * interrupted one carries on and two devices doing it at once write the same thing.
 */
private suspend fun ActualDirectBudget.clearTandemIds() {
    for (batch in locked { TandemTransactionIds(db).uncleared() }.entries.chunked(CLEARED_IDS_BATCH)) {
        if (!clearImportedIds(batch.associate { it.toPair() })) return
        synchronize()
    }
}

/** False while the budget is read-only, when nothing is written. */
private suspend fun ActualDirectBudget.clearImportedIds(rows: Map<String, String>): Boolean =
    locked { (writeLock.reasonFor(groupId) == null).also { if (it) writer.clearImportedIds(rows) } }

suspend fun ActualDirectBudget.snapshot(today: String) = locked { reader.read(today) }

private fun ActualDirectBudget.storedCursor(): String? {
    ensureProjectionTables()
    return db.first("SELECT value FROM tandem_prefs WHERE id = 'projectionCursor'")?.get("value") as String?
}

/** The revisions last served to the mobile cache, so a refresh can send only what changed. */
internal suspend fun ActualDirectBudget.servedProjection(): Pair<String?, Map<Pair<String, String>, String>> =
    locked {
        storedCursor() to
            servedRows()
    }

private fun ActualDirectBudget.servedRows(): Map<Pair<String, String>, String> =
    db.query("SELECT type, id, revision FROM tandem_projection").associate {
        (it["type"] as String to it["id"] as String) to
            it["revision"] as String
    }

/** Records what the cache now holds, writing only the rows whose revision changed. */
internal suspend fun ActualDirectBudget.saveServedProjection(
    cursor: String,
    state: String,
    records: Map<Pair<String, String>, String>,
) = locked {
    ensureProjectionTables()
    val previous = servedRows()
    db.transaction {
        previous.keys.filter { it !in records }.forEach { (type, id) ->
            db.execute("DELETE FROM tandem_projection WHERE type = ? AND id = ?", type, id)
        }
        records.filter { (key, revision) -> previous[key] != revision }.forEach { (key, revision) ->
            db.execute(
                "INSERT OR REPLACE INTO tandem_projection (type, id, revision) VALUES (?, ?, ?)",
                key.first,
                key.second,
                revision,
            )
        }
        db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('projectionCursor', ?)", cursor)
    }
    served = "$cursor|$state"
}

private fun ActualDirectBudget.ensureProjectionTables() {
    db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
    db.execute(
        "CREATE TABLE IF NOT EXISTS tandem_projection " +
            "(type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY (type, id))",
    )
}

private const val CLEARED_IDS_BATCH = 500
