package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.TandemTransactionIds
import app.tandemforactual.data.actual.clearImportedIds
import app.tandemforactual.data.store.reasonFor
import kotlin.uuid.Uuid

/** Builds the mobile cache projection at the same checkpoint as the completed CRDT sync. */
suspend fun ActualDirectBudget.refreshProjection(today: String) {
    checkNotNull(refreshProjection(today, null))
    locked { stage().drop() }
}

/** Syncs, then stages the projection; see [stageProjection]. */
internal suspend fun ActualDirectBudget.refreshProjection(
    today: String,
    servedCursor: String?,
): DirectProjection? {
    syncForProjection(today)
    return locked { stageProjection(today, servedCursor) }
}

internal suspend fun ActualDirectBudget.syncForProjection(today: String) {
    synchronize()
    if (writeLock.reasonFor(groupId) == null && locked { runSchedulesLocally(today) }) synchronize()
    clearTandemIds()
}

/**
 * Stages the projection of the budget as of the local clock in the budget's own database, never in memory, and marks it
 * as this refresh's. Returns null when the projection last served at [servedCursor] is still current: the clock, day and
 * Actual release all match, so nothing could have changed. Call it holding the budget's lock.
 */
internal fun ActualDirectBudget.stageProjection(
    today: String,
    servedCursor: String?,
): DirectProjection? {
    val timestamp = clock.clock.timestamp.toString()
    val state = "$timestamp|$today|${server.knownRelease}|${db.shortMonths}"
    val current = servedCursor != null && served == "$servedCursor|$state" && storedCursor() == servedCursor
    if (current) return null
    ensureProjectionTables()
    val cursor = ActualTimestamp.parse(timestamp)?.let { (it.millis * CURSOR_COUNTER_RANGE + it.counter).toString() } ?: "0"
    val token = Uuid.random().toString()
    val settings =
        stage().fill(token) { sink ->
            reader.forEachRecord(today) { sink(BudgetSyncJson.remoteRecord(it, groupId, cacheGeneration)) }
        }
    return DirectProjection(cursor, settings, state, token)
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

private const val CLEARED_IDS_BATCH = 500
private const val CURSOR_COUNTER_RANGE = 65_536
