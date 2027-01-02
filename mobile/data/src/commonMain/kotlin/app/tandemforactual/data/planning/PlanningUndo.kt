package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.UndoResult

private const val SCAN_PER_SET = 40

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
        withPlanningLock {
            val stamp = ActualTimestamp.parse(changeId) ?: return@withPlanningLock UndoResult(0, 0)
            val from = ActualTimestamp(stamp.millis, 0, "").toString()
            val until = ActualTimestamp(stamp.millis + 1, 0, "").toString()
            revert(cipher, dao.historyBetween(budgetId, from, until).filter { ActualTimestamp.parse(it.timestamp)?.node == stamp.node })
        }

    /** Undoes every change this device made after [mark], such as one save, as a whole. */
    suspend fun undoSince(
        cipher: PlanningCipher,
        mark: String,
    ): UndoResult =
        withPlanningLock {
            val node =
                cells
                    .clock()
                    .first.timestamp.node
            revert(cipher, dao.historyAfter(budgetId, mark).filter { ActualTimestamp.parse(it.timestamp)?.node == node })
        }

    /**
     * Writes back the values [entries] replaced as new changes with fresh timestamps, so an undo syncs like any edit and
     * the history keeps both. A field changed again since is left as it is, as Actual's undo does, and a record deleted
     * since stays deleted unless the change being undone is that deletion. A private record's messages are forgotten when
     * it is deleted, so undoing its deletion restores it from the history alone.
     */
    private suspend fun revert(
        cipher: PlanningCipher,
        entries: List<PlanningHistoryEntity>,
    ): UndoResult {
        var result = UndoResult(0, 0)
        val undone = entries.mapNotNull(cipher::openHistory).groupBy { it.entry.recordId }
        val moment = log.momentFor(undone.keys)
        for ((recordId, written) in undone) {
            val rows = dao.messagesFor(budgetId, recordId)
            val now = cells.values(cipher, rows.filter { !it.shared }.ifEmpty { rows })
            if (!isLive(now) && written.none { it.entry.field == TOMBSTONE }) {
                result = result.copy(missing = result.missing + 1)
                continue
            }
            val restore = linkedMapOf<String, CrdtValue>()
            val groups = written.groupBy { it.entry.field to it.entry.shared }.values
            val forgotten = written.any { it.entry.field == TOMBSTONE && !it.entry.shared } && rows.none { !it.shared }
            val kept = groups.filter { writes -> forgotten || writes.last().entry.isNewestIn(rows) }
            kept.forEach { writes -> restore[writes.last().entry.field] = writes.first().before }
            result = result.copy(reverted = result.reverted + kept.size, skipped = result.skipped + groups.size - kept.size)
            if (restore.isNotEmpty()) write(cipher, written.first().entry.recordType, recordId, now + restore, moment)
        }
        return result
    }

    private fun PlanningHistoryEntity.isNewestIn(rows: List<PlanningMessageEntity>) =
        rows.any { it.field == field && it.shared == shared && it.timestamp == timestamp }

    private suspend fun write(
        cipher: PlanningCipher,
        recordType: String,
        recordId: String,
        fields: Map<String, CrdtValue>,
        moment: Long,
    ) {
        val body = cells.recordBody(fields)
        val tombstone = fields[TOMBSTONE]
        val deleted = body.isEmpty() || tombstone == CrdtValue.Null || tombstone == CrdtValue.Number(1.0)
        log.writeLocked(cipher, recordType, recordId, body, deleted, moment)
    }
}
