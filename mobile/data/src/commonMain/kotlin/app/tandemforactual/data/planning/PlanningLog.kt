package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.HybridLogicalClock
import app.tandemforactual.data.actual.MerkleTrie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** One planning write or sync step at a time, so the clock and each cell's newest message never go backwards. */
private val planningLock = Mutex()

/**
 * Runs [block] holding the lock every planning change and history read takes. It runs off the caller's dispatcher: one
 * that stops running, as a closed screen's can, would never resume the holder, and so never release the lock.
 */
internal suspend fun <T> withPlanningLock(block: suspend () -> T): T =
    withContext(Dispatchers.Default) {
        planningLock.withLock { block() }
    }

private const val MAX_HISTORY = 5_000

/** Receipt photos are attachments rather than edits, and too large to keep twice; the others are bookkeeping. */
private val UNTRACKED =
    setOf(
        ReceiptPhotos.TYPE,
        ReceiptPhotos.PART_TYPE,
        RecentCurrencies.TYPE,
        YearReviewSetting.TYPE,
        HiddenPurchase.TYPE,
        UndoneChange.TYPE,
    )

/**
 * A budget's planning messages, applied with Actual's rules: each field of each record keeps the message with the newest
 * hybrid logical clock timestamp, whatever order messages arrive in, so every device ends up with the same records.
 * Records are rebuilt from their fields' newest messages; one whose `tombstone` field is set is deleted. Each change
 * applied is also kept in the history with the value it replaced, for change history and undo.
 */
internal class PlanningLog(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val historyLimit: Int = MAX_HISTORY,
    private val now: () -> Long,
) {
    val cells = PlanningCells(dao, budgetId)

    suspend fun cursor(): Long = dao.clock(budgetId)?.cursor ?: 0

    /**
     * Turns a save or a deletion into messages for the fields that changed. A private record's fields stay on this
     * device; if other devices had it, they get a deletion. Saving a record that was deleted or private sends every field.
     */
    suspend fun write(
        cipher: PlanningCipher,
        recordType: String,
        recordId: String,
        body: JsonObject,
        deleted: Boolean,
    ) = withPlanningLock { writeLocked(cipher, recordType, recordId, body, deleted) }

    suspend fun writeLocked(
        cipher: PlanningCipher,
        recordType: String,
        recordId: String,
        body: JsonObject,
        deleted: Boolean,
        moment: Long? = null,
    ) {
        dao.replacement()?.let { replacedBy ->
            val log = PlanningLog(replacedBy, budgetId, historyLimit, now)
            return log.writeLocked(cipher, recordType, recordId, body, deleted, moment)
        }
        val rows = dao.messagesFor(budgetId, recordId)
        val shared = cells.values(cipher, rows.filter { it.shared })
        val local = cells.values(cipher, rows.filter { !it.shared })
        if ((deleted || !isPrivate(body)) && local.isNotEmpty()) dao.forgetLocalMessages(budgetId, recordId)
        val changes = fieldChanges(shared, local, body, deleted)
        if (changes.isEmpty() && local.isEmpty()) return
        send(cipher, recordType, recordId, if (deleted && changes.isEmpty()) forgottenFields(local) else changes, rows, moment)
    }

    /**
     * The millisecond for one save of [recordIds], to pass to each of its writes: history and Undo take what shares a
     * millisecond as one change.
     */
    suspend fun momentFor(recordIds: Collection<String>): Long {
        dao.replacement()?.let { return PlanningLog(it, budgetId, historyLimit, now).momentFor(recordIds) }
        val held = recordIds.flatMap { dao.messagesFor(budgetId, it) }
        return momentAfter(cells.clock().first, held)
    }

    /**
     * After the clock's last millisecond, so no two saves share one, and after every timestamp in [held], so the save wins
     * even over a clock far ahead. A clock ahead of [now], as after this device's was set back, carries on from where it
     * is, a millisecond a save.
     */
    private fun momentAfter(
        clock: HybridLogicalClock,
        held: List<PlanningMessageEntity>,
    ): Long {
        val replaced = held.maxOfOrNull { ActualTimestamp.parse(it.timestamp)?.millis ?: 0L } ?: 0L
        return maxOf(now(), maxOf(clock.timestamp.millis, replaced) + 1)
    }

    private suspend fun send(
        cipher: PlanningCipher,
        recordType: String,
        recordId: String,
        changes: List<FieldChange>,
        held: List<PlanningMessageEntity>,
        shared: Long?,
    ) {
        val (clock, saved) = cells.clock()
        val replaced = changes.mapNotNull { change -> held.firstOrNull { it.field == change.field && it.shared == change.shared } }
        val moment = shared ?: momentAfter(clock, replaced)
        val stamps =
            changes.map {
                val next = if (clock.timestamp.counter >= ActualTimestamp.MAX_COUNTER) clock.timestamp.millis + 1 else 0L
                clock.send(maxOf(moment, next)).toString()
            }
        // Saved before anything is stored, so a save cut short never lends its millisecond to the next.
        cells.saveClock(clock, saved?.cursor ?: 0)
        for ((field, timestamp) in changes.zip(stamps)) {
            val change = PlanningChange(recordType, recordId, field.field, field.value)
            if (field.stored) cells.store(cipher, timestamp, change, field.shared)
            if (recordType !in UNTRACKED) dao.insertHistory(cipher.sealHistory(budgetId, timestamp, change, field.before, field.shared))
        }
        dao.trimHistory(budgetId, historyLimit)
        cells.rebuild(cipher, recordId)
    }

    /**
     * Applies messages from the service, skipping any this key can't open or that were tampered with, then moves the
     * cursor to [cursor]. Returns how many records changed.
     */
    suspend fun receive(
        cipher: PlanningCipher,
        messages: List<SealedPlanningMessage>,
        cursor: Long,
    ): Int =
        withPlanningLock {
            val (clock, _) = cells.clock()
            val touched = linkedSetOf<String>()
            for (message in messages) {
                val change = runCatching { cipher.openChange(budgetId, message) }.getOrNull() ?: continue
                runCatching { clock.receive(checkNotNull(ActualTimestamp.parse(message.timestamp)), now()) }
                val held = dao.message(budgetId, message.cell, true)
                val before = held?.let { cells.values(cipher, listOf(it))[change.field] } ?: CrdtValue.Null
                if (dao.storeIfNewer(cells.row(message, change, shared = true, pending = false))) {
                    touched += change.recordId
                    if (change.recordType !in UNTRACKED) {
                        dao.insertHistory(cipher.sealHistory(budgetId, message.timestamp, change, before, shared = true))
                    }
                }
            }
            cells.saveClock(clock, cursor)
            dao.trimHistory(budgetId, historyLimit)
            touched.forEach { cells.rebuild(cipher, it) }
            touched.size
        }

    /** Sends every shared message again from the start of the feed, after the service lost or replaced what it held. */
    suspend fun restart() =
        withPlanningLock {
            dao.requeueMessages(budgetId)
            val (clock, _) = cells.clock()
            cells.saveClock(clock, 0)
        }

    /** The root of the Merkle trie over the shared messages, which matches the service's once both hold the same ones. */
    suspend fun hash(): Int = MerkleTrie().insertAll(dao.sharedTimestamps(budgetId).mapNotNull(ActualTimestamp::parse)).hash

    /** Re-seals every message, history entry and record under [to]; ones [from] can't open are left as they are. */
    suspend fun rekey(
        from: PlanningCipher,
        to: PlanningCipher,
    ): Unit =
        withPlanningLock {
            val replacedBy = dao.replacement()
            val log = if (replacedBy == null) this else PlanningLog(replacedBy, budgetId, historyLimit, now)
            log.rekeyLocked(from, to)
        }

    private suspend fun rekeyLocked(
        from: PlanningCipher,
        to: PlanningCipher,
    ) {
        val moved = linkedSetOf<String>()
        for (row in dao.allMessages(budgetId)) {
            val change = runCatching { from.openChange(budgetId, row.sealed()) }.getOrNull() ?: continue
            dao.forgetMessage(budgetId, row.cell, row.shared)
            cells.store(to, row.timestamp, change, row.shared, row.pending)
            moved += row.recordId
        }
        for (entry in dao.allHistory(budgetId)) {
            val opened = from.openHistory(entry) ?: continue
            val change = PlanningChange(entry.recordType, entry.recordId, entry.field, opened.after)
            dao.insertHistory(to.sealHistory(budgetId, entry.timestamp, change, opened.before, entry.shared))
        }
        moved.forEach { cells.rebuild(to, it) }
    }

    /** This device's clock as it stands, saved first so the node it stamps changes with stays the same. */
    suspend fun mark(): ActualTimestamp =
        withPlanningLock {
            val (clock, saved) = cells.clock()
            if (saved == null) cells.saveClock(clock, 0)
            clock.timestamp
        }
}

private class FieldChange(
    val shared: Boolean,
    val field: String,
    val value: CrdtValue,
    val before: CrdtValue,
    val stored: Boolean = true,
)

/**
 * A deleted private record's messages are forgotten rather than sent, so its deletion goes only into the history, as
 * each field cleared and the record deleted, for change history to show and undo to restore.
 */
private fun forgottenFields(local: Map<String, CrdtValue>): List<FieldChange> =
    local.map { (field, value) -> FieldChange(false, field, CrdtValue.Null, value, stored = false) } +
        FieldChange(false, TOMBSTONE, CrdtValue.Number(1.0), CrdtValue.Number(0.0), stored = false)

/**
 * The messages that turn a record's [shared] and private [local] fields into [body]. A private record's fields stay
 * private, and other devices get a deletion if they had it; a deletion also clears the shared copy.
 */
private fun fieldChanges(
    shared: Map<String, CrdtValue>,
    local: Map<String, CrdtValue>,
    body: JsonObject,
    deleted: Boolean,
): List<FieldChange> {
    val fields = body.mapValues { fieldValue(it.value) }.filterValues { it != CrdtValue.Null }
    val keepPrivate = !deleted && isPrivate(body)
    val sharedTarget =
        when {
            deleted || keepPrivate -> mapOf(TOMBSTONE to CrdtValue.Number(1.0)).takeIf { isLive(shared) }
            else -> fields + (TOMBSTONE to CrdtValue.Number(0.0))
        }
    val sharedChanges = sharedTarget?.let { changesTo(shared, it, shared = true) }.orEmpty()
    val localChanges = if (keepPrivate) changesTo(local, fields, shared = false) else emptyList()
    return sharedChanges + localChanges
}

private fun changesTo(
    current: Map<String, CrdtValue>,
    target: Map<String, CrdtValue>,
    shared: Boolean,
): List<FieldChange> = diff(current, target).map { (field, value) -> FieldChange(shared, field, value, current[field] ?: CrdtValue.Null) }
