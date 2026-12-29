package app.tandemforactual.data.planning

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.TandemDatabase
import kotlinx.coroutines.sync.withLock

/**
 * Moves the planning kept under [from], a budget from before a sync reset, to [to], sealed again for it and sent again
 * by extension sync, in one transaction. What [to] already holds differently and what [fromCipher] can't open stays
 * where it is, and so do receipt photos unless [photos].
 */
suspend fun TandemDatabase.movePlanning(
    from: String,
    fromCipher: PlanningCipher,
    to: String,
    toCipher: PlanningCipher,
    photos: Boolean = true,
) = planningLock.withLock {
    withWriteTransaction { PlanningMove(planningRecordDao(), from, fromCipher, to, toCipher).run(photos) }
}

private class PlanningMove(
    private val dao: PlanningRecordDao,
    private val from: String,
    private val fromCipher: PlanningCipher,
    private val to: String,
    private val toCipher: PlanningCipher,
) {
    private val source = PlanningCells(dao, from)
    private val target = PlanningCells(dao, to)

    suspend fun run(photos: Boolean) {
        for ((recordId, rows) in dao.allMessages(from).groupBy { it.recordId }) {
            if (photos || rows.first().recordType !in PHOTO_TYPES) move(recordId, rows)
        }
        moveHistory()
        moveClock()
        if (dao.allMessages(from).isEmpty() && dao.all(from).isEmpty()) dao.deleteBudget(from)
    }

    private suspend fun move(
        recordId: String,
        rows: List<PlanningMessageEntity>,
    ) {
        val changes = rows.mapNotNull { row -> runCatching { row to fromCipher.openChange(from, row.sealed()) }.getOrNull() }
        if (changes.size < rows.size) return
        val held = dao.messagesFor(to, recordId)
        if (held.isEmpty()) {
            changes.forEach { (row, change) -> target.store(toCipher, row.timestamp, change, row.shared) }
            target.rebuild(toCipher, recordId)
        } else if (rows.first().recordType != RecentCurrencies.TYPE && !holdsTheSame(rows, held)) {
            return
        }
        rows.forEach { dao.forgetMessage(from, it.cell, it.shared) }
        dao.forgetRecord(from, recordId)
    }

    private fun holdsTheSame(
        rows: List<PlanningMessageEntity>,
        held: List<PlanningMessageEntity>,
    ): Boolean =
        listOf(true, false).all { shared ->
            source.values(fromCipher, rows.filter { it.shared == shared }) == target.values(toCipher, held.filter { it.shared == shared })
        }

    /** History goes with its record; a deleted private record has nothing but its history. */
    private suspend fun moveHistory() {
        val staying = dao.allMessages(from).mapTo(mutableSetOf()) { it.recordId }
        val taken = dao.allHistory(to).mapTo(mutableSetOf()) { it.timestamp }
        for (entry in dao.allHistory(from)) {
            val opened = fromCipher.openHistory(entry).takeIf { entry.recordId !in staying && entry.timestamp !in taken } ?: continue
            val change = PlanningChange(entry.recordType, entry.recordId, entry.field, opened.after)
            dao.insertHistory(toCipher.sealHistory(to, entry.timestamp, change, opened.before, entry.shared))
        }
    }

    private suspend fun moveClock() {
        val clock = dao.clock(from) ?: return
        if (dao.clock(to) == null) dao.saveClock(clock.copy(budgetId = to, cursor = 0))
    }
}

private val PHOTO_TYPES = setOf(ReceiptPhotos.TYPE, ReceiptPhotos.PART_TYPE)
