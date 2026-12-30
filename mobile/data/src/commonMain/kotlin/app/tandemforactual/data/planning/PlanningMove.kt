package app.tandemforactual.data.planning

import androidx.room3.withWriteTransaction
import kotlinx.coroutines.sync.withLock

/**
 * Moves the planning at [from], a budget from before a sync reset, to [to], sealed again and sent again by extension
 * sync. What [to] already holds differently and what [from] can't open stays, and so does a receipt photo whose
 * transaction isn't among [knownTransactions]. The two databases may differ and share no transaction, so [to] is written
 * and read back before anything is forgotten: dying in between leaves both, and running again adds nothing.
 */
suspend fun movePlanning(
    from: PlanningPlace,
    to: PlanningPlace,
    knownTransactions: suspend (Set<String>) -> Set<String>,
) = planningLock.withLock {
    // Checked inside the lock, as the target can have been replaced since it was chosen.
    to.database.planningRecordDao().requireNotReplaced()
    PlanningMove(from, to).run(knownTransactions)
}

private class PlanningMove(
    private val from: PlanningPlace,
    private val to: PlanningPlace,
) {
    private val sourceDao = from.database.planningRecordDao()
    private val targetDao = to.database.planningRecordDao()
    private val source = PlanningCells(sourceDao, from.budgetId)
    private val target = PlanningCells(targetDao, to.budgetId)

    suspend fun run(knownTransactions: suspend (Set<String>) -> Set<String>) {
        val messages = sourceDao.allMessages(from.budgetId)
        val photos = messages.filter { it.recordType in PHOTO_TYPES }.mapTo(mutableSetOf()) { it.transactionKey() }
        val found = if (photos.isEmpty()) emptySet() else knownTransactions(photos)
        val movable = messages.filter { it.recordType !in PHOTO_TYPES || it.transactionKey() in found }.groupBy { it.recordId }
        val history = sourceDao.allHistory(from.budgetId)
        val clock = sourceDao.clock(from.budgetId)
        val copied =
            to.database.withWriteTransaction {
                val copied = movable.filter { (recordId, rows) -> copy(recordId, rows) }
                val staying = messages.mapTo(mutableSetOf()) { it.recordId } - copied.keys
                copyHistory(history.filterNot { it.recordId in staying })
                clock?.let { if (targetDao.clock(to.budgetId) == null) targetDao.saveClock(it.copy(budgetId = to.budgetId, cursor = 0)) }
                copied
            }
        forget(copied.filter { (recordId, rows) -> arrived(recordId, rows) })
    }

    private suspend fun copy(
        recordId: String,
        rows: List<PlanningMessageEntity>,
    ): Boolean {
        val changes = rows.mapNotNull { row -> runCatching { row to from.cipher.openChange(from.budgetId, row.sealed()) }.getOrNull() }
        if (changes.size < rows.size) return false
        if (targetDao.messagesFor(to.budgetId, recordId).isNotEmpty()) return arrived(recordId, rows)
        changes.forEach { (row, change) -> target.store(to.cipher, row.timestamp, change, row.shared) }
        target.rebuild(to.cipher, recordId)
        return true
    }

    /** Whether [to] holds the record as [rows] have it, or as recently used currencies, newer there. */
    private suspend fun arrived(
        recordId: String,
        rows: List<PlanningMessageEntity>,
    ): Boolean {
        val held = targetDao.messagesFor(to.budgetId, recordId)
        if (held.isEmpty() || rows.first().recordType == RecentCurrencies.TYPE) return held.isNotEmpty()
        return listOf(true, false).all { shared ->
            source.values(from.cipher, rows.filter { it.shared == shared }) ==
                target.values(to.cipher, held.filter { it.shared == shared })
        }
    }

    /** History goes with its record; a deleted private record has nothing but its history. */
    private suspend fun copyHistory(entries: List<PlanningHistoryEntity>) {
        val taken = targetDao.allHistory(to.budgetId).mapTo(mutableSetOf()) { it.timestamp }
        for (entry in entries) {
            val opened = from.cipher.openHistory(entry).takeIf { entry.timestamp !in taken } ?: continue
            val change = PlanningChange(entry.recordType, entry.recordId, entry.field, opened.after)
            targetDao.insertHistory(to.cipher.sealHistory(to.budgetId, entry.timestamp, change, opened.before, entry.shared))
        }
    }

    /** Drops what arrived, unless it changed at the source meanwhile. */
    private suspend fun forget(records: Map<String, List<PlanningMessageEntity>>) =
        from.database.withWriteTransaction {
            for ((recordId, rows) in records) {
                if (sourceDao.messagesFor(from.budgetId, recordId).versions() != rows.versions()) continue
                rows.forEach { sourceDao.forgetMessage(from.budgetId, it.cell, it.shared) }
                sourceDao.forgetRecord(from.budgetId, recordId)
            }
            if (sourceDao.allMessages(from.budgetId).isEmpty()) sourceDao.deleteBudgetHoldingLock(from.budgetId)
        }

    /** What each row says, as rows themselves compare their sealed bytes by identity. */
    private fun List<PlanningMessageEntity>.versions() = mapTo(mutableSetOf()) { Triple(it.cell, it.shared, it.timestamp) }

    /** The transaction a receipt photo, or one of its parts, is kept with. */
    private fun PlanningMessageEntity.transactionKey() =
        if (recordType == ReceiptPhotos.PART_TYPE) recordId.substringBeforeLast('.').substringBeforeLast('.') else recordId
}

internal val PHOTO_TYPES = setOf(ReceiptPhotos.TYPE, ReceiptPhotos.PART_TYPE)
