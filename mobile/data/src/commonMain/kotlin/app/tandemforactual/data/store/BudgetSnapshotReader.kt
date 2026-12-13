package app.tandemforactual.data.store

private const val MAX_SNAPSHOT_ATTEMPTS = 3
private const val SNAPSHOT_PAGE_SIZE = 2_000
private const val BYTE_MASK = 0xff

/** Reads the server's full snapshot page by page and swaps it in for the local budget in one step. */
internal class BudgetSnapshotReader(
    private val repository: LocalBudgetRepository,
    private val remote: BudgetSyncRemote,
) {
    /** The snapshot's generation once applied; throws when the local checkpoint keeps changing underneath it. */
    suspend fun apply(
        budgetId: String,
        encryptionPassword: String?,
    ): String {
        repeat(MAX_SNAPSHOT_ATTEMPTS) {
            val generation = tryApply(budgetId, encryptionPassword)
            if (generation != null) return generation
        }
        throw BudgetSyncProtocolException("Snapshot could not be applied because the local checkpoint kept changing")
    }

    /** One pass over the snapshot; null when the server reset it or the local checkpoint moved meanwhile. */
    private suspend fun tryApply(
        budgetId: String,
        encryptionPassword: String?,
    ): String? {
        val expectedCheckpoint = repository.readSyncCheckpoint(budgetId)
        val first = readPage(budgetId, null, null, null, null, encryptionPassword)
        if (first.budgetId != budgetId) {
            throw BudgetSyncProtocolException("Snapshot belongs to a different budget")
        }
        if (first.resetRequired) return null
        validateSnapshotCheckpoint(first.generation, first.cursor)
        repository.beginPagedSnapshot(budgetId, first.generation, first.cursor, expectedCheckpoint)
        return stagePages(budgetId, first, encryptionPassword)
    }

    private suspend fun stagePages(
        budgetId: String,
        first: RemoteBudgetSnapshotPage,
        encryptionPassword: String?,
    ): String? {
        val generation = first.generation
        val cursor = first.cursor
        var page = first
        var displaySettings = first.displaySettings
        var previous: Pair<String?, String?> = null to null
        while (true) {
            if (page.budgetId != budgetId) {
                throw BudgetSyncProtocolException("Snapshot page belongs to a different budget")
            }
            if (page.resetRequired || page.generation != generation || page.cursor != cursor) return null
            if (displaySettings == null) displaySettings = page.displaySettings
            val pagePrevious = validateSnapshotPageOrder(page.records, generation, previous)
            repository.stageSnapshotPage(budgetId, generation, cursor, page.records)
            previous = pagePrevious
            if (!page.hasMore) return finish(budgetId, page, displaySettings)
            val (nextType, nextId) = requireSnapshotContinuation(page, previous)
            page = readPage(budgetId, generation, cursor, nextType, nextId, encryptionPassword)
        }
    }

    private suspend fun finish(
        budgetId: String,
        last: RemoteBudgetSnapshotPage,
        displaySettings: BudgetDisplaySettings?,
    ): String? {
        if (last.nextAfterType != null || last.nextAfterId != null) {
            throw BudgetSyncProtocolException("Final snapshot page contains a continuation key")
        }
        return when (repository.finishPagedSnapshot(budgetId, last.generation, last.cursor, displaySettings)) {
            FullSnapshotResult.APPLIED -> last.generation
            FullSnapshotResult.STALE_CHECKPOINT -> null
        }
    }

    private suspend fun readPage(
        budgetId: String,
        generation: String?,
        cursor: String?,
        afterType: String?,
        afterId: String?,
        encryptionPassword: String?,
    ): RemoteBudgetSnapshotPage =
        remote.readSnapshotPage(
            budgetId = budgetId,
            generation = generation,
            cursor = cursor,
            afterType = afterType,
            afterId = afterId,
            limit = SNAPSHOT_PAGE_SIZE,
            encryptionPassword = encryptionPassword,
        )
}

/** Checks [records] continue strictly after the previous page's last key, and returns this page's last key. */
private fun validateSnapshotPageOrder(
    records: List<RemoteBudgetRecord>,
    generation: String,
    previous: Pair<String?, String?>,
): Pair<String?, String?> {
    var (pagePreviousType, pagePreviousId) = previous
    for (record in records) {
        val outOfOrder =
            pagePreviousType != null &&
                compareSnapshotRecordKeys(record.recordType, record.recordId, pagePreviousType, pagePreviousId.orEmpty()) <= 0
        if (record.generation != generation || outOfOrder) {
            throw BudgetSyncProtocolException("Snapshot page records are out of order")
        }
        pagePreviousType = record.recordType
        pagePreviousId = record.recordId
    }
    return pagePreviousType to pagePreviousId
}

private fun requireSnapshotContinuation(
    page: RemoteBudgetSnapshotPage,
    previous: Pair<String?, String?>,
): Pair<String, String> {
    val nextType = page.nextAfterType
    val nextId = page.nextAfterId
    val continuesFromLastRecord = page.records.isNotEmpty() && previous == (nextType to nextId)
    if (nextType == null || nextId.isNullOrBlank() || !continuesFromLastRecord) {
        throw BudgetSyncProtocolException("Snapshot page continuation is invalid")
    }
    return nextType to nextId
}

private fun validateSnapshotCheckpoint(
    generation: String,
    cursor: String,
) {
    if (!generation.matches(Regex("^[A-Za-z0-9._:-]{1,100}$")) || !cursor.isDecimalCursor()) {
        throw BudgetSyncProtocolException("Snapshot contains an invalid checkpoint")
    }
}

private fun compareSnapshotRecordKeys(
    type: String,
    id: String,
    otherType: String,
    otherId: String,
): Int {
    val typeOrder = compareUtf8Binary(type, otherType)
    return if (typeOrder != 0) typeOrder else compareUtf8Binary(id, otherId)
}

private fun compareUtf8Binary(
    left: String,
    right: String,
): Int {
    val leftBytes = left.encodeToByteArray()
    val rightBytes = right.encodeToByteArray()
    for (index in 0 until minOf(leftBytes.size, rightBytes.size)) {
        val difference = (leftBytes[index].toInt() and BYTE_MASK) - (rightBytes[index].toInt() and BYTE_MASK)
        if (difference != 0) return difference
    }
    return leftBytes.size.compareTo(rightBytes.size)
}
