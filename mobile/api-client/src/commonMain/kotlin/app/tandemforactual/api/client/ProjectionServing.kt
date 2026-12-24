package app.tandemforactual.api.client

import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.RemoteBudgetRecord

internal fun ActualDirectBudget.stage() = ProjectionStage(db, groupId, cacheGeneration)

internal fun ActualDirectBudget.storedCursor(): String? {
    ensureProjectionTables()
    return db.first("SELECT value FROM tandem_prefs WHERE id = 'projectionCursor'")?.get("value") as String?
}

/** What a refresh found that the mobile cache doesn't have yet. */
internal sealed interface ProjectedChanges {
    data object Unchanged : ProjectedChanges

    /** The cache has to start over with a snapshot: it is behind, or too much changed, or the stage was not this refresh's. */
    data class Reset(
        val cursor: String,
    ) : ProjectedChanges

    data class Changes(
        val cursor: String,
        val displaySettings: BudgetDisplaySettings,
        val changes: List<BudgetChange>,
    ) : ProjectedChanges
}

/**
 * Syncs, then stages, compares with what was served, adopts and drops the stage in one hold of the budget's lock, so no
 * other refresh can replace the stage in between. The cache is behind unless its [cursor] is the one last served.
 */
internal suspend fun ActualDirectBudget.changesSince(
    today: String,
    generation: String,
    cursor: String,
    limit: Int,
): ProjectedChanges {
    syncForProjection(today)
    return locked {
        val fresh = stageProjection(today, cursor.takeIf { generation == cacheGeneration })
        when {
            fresh == null -> {
                ProjectedChanges.Unchanged
            }

            isBehind(generation, cursor, fresh.cursor) -> {
                ProjectedChanges.Reset(fresh.cursor).also { stage().drop() }
            }

            else -> {
                takeChanges(fresh, limit)?.let { ProjectedChanges.Changes(fresh.cursor, fresh.displaySettings, it) }
                    ?: ProjectedChanges.Reset(fresh.cursor)
            }
        }
    }
}

private fun ActualDirectBudget.isBehind(
    generation: String,
    cursor: String,
    fresh: String,
) = generation != cacheGeneration || storedCursor() != cursor || fresh.toLong() < (cursor.toLongOrNull() ?: Long.MAX_VALUE)

/**
 * What changed in the staged projection since it was last served, adopted and dropped in one transaction; null, with the
 * stage dropped, when more than [limit] records changed or the stage is not [projection]'s own. A missing or foreign
 * stage never counts as records having been deleted.
 */
internal suspend fun ActualDirectBudget.takeChanges(
    projection: DirectProjection,
    limit: Int,
): List<BudgetChange>? =
    locked {
        val stage = stage()
        val own = stage.owner() == projection.token
        val taken = (if (own) stage.changed(limit + 1) + stage.removed(limit + 1) else null)?.takeIf { it.size <= limit }
        db.transaction {
            if (taken != null) {
                stage.adopt()
                db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('projectionCursor', ?)", projection.cursor)
            }
            if (own) stage.drop()
        }
        if (taken != null) served = "${projection.cursor}|${projection.state}"
        taken
    }

/** Records the cache now holds the staged projection, writing only the rows whose revision changed. */
internal suspend fun ActualDirectBudget.saveServedProjection(
    cursor: String,
    state: String,
) = locked {
    ensureProjectionTables()
    db.transaction {
        stage().adopt()
        db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('projectionCursor', ?)", cursor)
    }
    served = "$cursor|$state"
}

/**
 * The page of the staged projection after the given key, or null when the stage is not [projection]'s own or lacks the
 * key. The first page marks the projection as served; the last drops the stage. All in one hold of the lock.
 */
internal suspend fun ActualDirectBudget.stagedPage(
    projection: DirectProjection,
    afterType: String?,
    afterId: String?,
    limit: Int,
    first: Boolean,
): Pair<List<RemoteBudgetRecord>, Boolean>? =
    locked {
        val stage = stage()
        if (stage.owner() != projection.token || (afterType != null && !stage.has(afterType, afterId))) {
            null
        } else {
            if (first) saveServedProjection(projection.cursor, projection.state)
            val read = stage.page(afterType, afterId, limit + 1)
            (read.take(limit) to (read.size > limit)).also { (_, more) -> if (!more) stage.drop() }
        }
    }

internal fun ActualDirectBudget.ensureProjectionTables() {
    db.execute("CREATE TABLE IF NOT EXISTS tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
    db.execute(
        "CREATE TABLE IF NOT EXISTS tandem_projection " +
            "(type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY (type, id))",
    )
}
