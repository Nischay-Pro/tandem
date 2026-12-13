package app.tandemforactual.data.store

internal data class SyncPass(
    val fullSnapshotApplied: Boolean = false,
    val changePagesApplied: Int = 0,
    val changesApplied: Int = 0,
    val generation: String,
    val snapshotNeeded: Boolean = false,
)

/** Brings the local budget up to the server: through the change feed from the last checkpoint, else a full snapshot. */
internal class BudgetSyncReader(
    private val repository: LocalBudgetRepository,
    private val remote: BudgetSyncRemote,
) {
    private val snapshots = BudgetSnapshotReader(repository, remote)

    suspend fun refresh(
        budgetId: String,
        encryptionPassword: String?,
    ): SyncPass {
        val state = repository.readSyncState(budgetId)
        val generation = state?.generation?.takeIf { it.isNotBlank() }
        val checkpointCursor = state?.cursor
        val feed =
            if (generation == null || checkpointCursor == null || state.status == BudgetSyncStatus.NEEDS_FULL_SYNC.name) {
                null
            } else {
                readChangeFeed(budgetId, generation, checkpointCursor, encryptionPassword)
            }
        if (feed != null && !feed.snapshotNeeded) return feed
        return SyncPass(
            fullSnapshotApplied = true,
            changePagesApplied = feed?.changePagesApplied ?: 0,
            changesApplied = feed?.changesApplied ?: 0,
            generation = snapshots.apply(budgetId, encryptionPassword),
        )
    }

    private suspend fun readChangeFeed(
        budgetId: String,
        generation: String,
        checkpointCursor: String,
        encryptionPassword: String?,
    ): SyncPass {
        var cursor: String = checkpointCursor
        var throughCursor: String? = null
        var pageCount = 0
        var changeCount = 0
        var snapshotNeeded: Boolean
        do {
            val page = remote.readChanges(budgetId, generation, cursor, throughCursor, encryptionPassword)
            snapshotNeeded = page.resetRequired || page.generation != generation || !applyPage(page, budgetId, cursor, throughCursor)
            if (!snapshotNeeded) {
                if (throughCursor == null) throughCursor = page.throughCursor
                pageCount += 1
                changeCount += page.changes.size
                cursor = page.nextCursor
            }
        } while (!snapshotNeeded && page.hasMore)
        return SyncPass(
            changePagesApplied = pageCount,
            changesApplied = changeCount,
            generation = generation,
            snapshotNeeded = snapshotNeeded,
        )
    }

    /** Applies one change page; false when the device needs a full snapshot instead. */
    private suspend fun applyPage(
        page: RemoteBudgetChangePage,
        budgetId: String,
        cursor: String,
        expectedThroughCursor: String?,
    ): Boolean {
        changePageProblem(page, budgetId, cursor, expectedThroughCursor)?.let { throw BudgetSyncProtocolException(it) }
        val result =
            repository.applyChangePage(
                BudgetChangePage(
                    budgetId = budgetId,
                    generation = page.generation,
                    fromCursor = cursor,
                    nextCursor = page.nextCursor,
                    changes = page.changes,
                    displaySettings = page.displaySettings,
                ),
            )
        return result != ChangePageResult.NEEDS_FULL_SYNC
    }
}

private fun changePageProblem(
    page: RemoteBudgetChangePage,
    budgetId: String,
    cursor: String,
    expectedThroughCursor: String?,
): String? =
    when {
        page.budgetId != budgetId -> {
            "Change page belongs to a different budget"
        }

        !page.hasDecimalCursors(cursor) -> {
            "Change page contains an invalid cursor"
        }

        page.cursorsInconsistent(cursor) -> {
            "Change page cursors are inconsistent"
        }

        expectedThroughCursor != null && page.throughCursor != expectedThroughCursor -> {
            "A paginated change feed changed its high-water cursor"
        }

        !page.hasMore && page.nextCursor != page.throughCursor -> {
            "Final change page did not reach its high-water cursor"
        }

        page.hasMore && page.nextCursor == cursor -> {
            "Change page made no cursor progress"
        }

        else -> {
            null
        }
    }

private fun RemoteBudgetChangePage.hasDecimalCursors(cursor: String): Boolean =
    listOf(currentCursor, throughCursor, nextCursor, cursor).all { it.isDecimalCursor() }

private fun RemoteBudgetChangePage.cursorsInconsistent(cursor: String): Boolean =
    nextCursor.compareDecimalCursors(cursor) < 0 ||
        nextCursor.compareDecimalCursors(throughCursor) > 0 ||
        currentCursor.compareDecimalCursors(throughCursor) < 0

private fun String.compareDecimalCursors(other: String): Int {
    if (length != other.length) return length.compareTo(other.length)
    return compareTo(other)
}

internal fun String.isDecimalCursor() =
    isNotEmpty() &&
        all { it in '0'..'9' } &&
        (this == "0" || first() != '0')
