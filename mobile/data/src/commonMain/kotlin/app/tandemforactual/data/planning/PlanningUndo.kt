package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.UndoResult
import kotlinx.coroutines.sync.withLock

private const val SCAN_PER_SET = 40

/** A budget's planning change history, and undo that writes the earlier values back through [log] as new changes. */
internal class PlanningUndo(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val log: PlanningLog,
) {
    private val cells = log.cells

    /** The newest [limit] changes, grouped as each device made them, newest first. */
    suspend fun history(
        cipher: PlanningCipher,
        limit: Int,
    ): List<ChangeSet> {
        val changes = dao.recentHistory(budgetId, limit * SCAN_PER_SET).mapNotNull(cipher::openHistory)
        val current =
            changes.map { it.entry.recordId }.distinct().associateWith { recordId ->
                dao
                    .find(budgetId, recordId)
                    ?.let { record -> runCatching { cells.openRecord(cipher, record) }.getOrNull() }
                    ?.asText()
                    .orEmpty()
            }
        return changeSets(changes, limit, current)
    }

    /** Undoes the change set [changeId] names: what one device wrote at one moment. */
    suspend fun undo(
        cipher: PlanningCipher,
        changeId: String,
    ): UndoResult =
        planningLock.withLock {
            val stamp = ActualTimestamp.parse(changeId) ?: return@withLock UndoResult(0, 0)
            val from = ActualTimestamp(stamp.millis, 0, "").toString()
            val until = ActualTimestamp(stamp.millis + 1, 0, "").toString()
            revert(cipher, dao.historyBetween(budgetId, from, until).filter { ActualTimestamp.parse(it.timestamp)?.node == stamp.node })
        }

    /** Undoes every change this device made after [mark], such as one save, as a whole. */
    suspend fun undoSince(
        cipher: PlanningCipher,
        mark: String,
    ): UndoResult =
        planningLock.withLock {
            val node =
                cells
                    .clock()
                    .first.timestamp.node
            revert(cipher, dao.historyAfter(budgetId, mark).filter { ActualTimestamp.parse(it.timestamp)?.node == node })
        }

    /**
     * Writes back the values [entries] replaced as new changes with fresh timestamps, so an undo syncs like any edit and
     * the history keeps both. A field changed again since is left as it is, as Actual's undo does.
     */
    private suspend fun revert(
        cipher: PlanningCipher,
        entries: List<PlanningHistoryEntity>,
    ): UndoResult {
        var reverted = 0
        var skipped = 0
        for ((recordId, written) in entries.mapNotNull(cipher::openHistory).groupBy { it.entry.recordId }) {
            val rows = dao.messagesFor(budgetId, recordId)
            val restore = linkedMapOf<String, CrdtValue>()
            for (writes in written.groupBy { it.entry.field to it.entry.shared }.values) {
                val last = writes.last().entry
                if (rows.any { it.field == last.field && it.shared == last.shared && it.timestamp == last.timestamp }) {
                    restore[last.field] = writes.first().before
                    reverted++
                } else {
                    skipped++
                }
            }
            if (restore.isEmpty()) continue
            val fields = cells.values(cipher, rows.filter { !it.shared }.ifEmpty { rows }) + restore
            val body = cells.recordBody(fields)
            val tombstone = fields[TOMBSTONE]
            val deleted = body.isEmpty() || tombstone == CrdtValue.Null || tombstone == CrdtValue.Number(1.0)
            log.writeLocked(cipher, written.first().entry.recordType, recordId, body, deleted)
        }
        return UndoResult(reverted, skipped)
    }
}
