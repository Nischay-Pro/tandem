package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.HybridLogicalClock
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.UndoResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** One planning write or sync step at a time, so the clock and each cell's newest message never go backwards. */
private val planningLock = Mutex()

private const val MAX_HISTORY = 5_000

private const val SCAN_PER_SET = 40

/** Receipt photos are attachments rather than edits, and too large to keep twice; recent currencies are bookkeeping. */
private val UNTRACKED = setOf(ReceiptPhotos.TYPE, ReceiptPhotos.PART_TYPE, RecentCurrencies.TYPE)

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
    private suspend fun clock(): Pair<HybridLogicalClock, PlanningClockEntity?> {
        val saved = dao.clock(budgetId)
        val timestamp = saved?.timestamp?.let(ActualTimestamp::parse) ?: ActualTimestamp(0, 0, ActualMessageStore.makeClientId())
        return HybridLogicalClock(timestamp) to saved
    }

    private suspend fun save(
        clock: HybridLogicalClock,
        cursor: Long,
    ) = dao.saveClock(PlanningClockEntity(budgetId, clock.timestamp.toString(), cursor))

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
    ) = planningLock.withLock { writeLocked(cipher, recordType, recordId, body, deleted) }

    private suspend fun writeLocked(
        cipher: PlanningCipher,
        recordType: String,
        recordId: String,
        body: JsonObject,
        deleted: Boolean,
    ) {
        val rows = dao.messagesFor(budgetId, recordId)
        val shared = values(cipher, rows.filter { it.shared })
        val local = values(cipher, rows.filter { !it.shared })
        val fields = body.mapValues { fieldValue(it.value) }.filterValues { it != CrdtValue.Null }
        val keepPrivate = !deleted && isPrivate(body)
        val sharedTarget =
            when {
                deleted || keepPrivate -> mapOf(TOMBSTONE to CrdtValue.Number(1.0)).takeIf { isLive(shared) }
                else -> fields + (TOMBSTONE to CrdtValue.Number(0.0))
            }
        if (!keepPrivate && local.isNotEmpty()) dao.forgetLocalMessages(budgetId, recordId)
        val changes =
            sharedTarget?.let { diff(shared, it) }.orEmpty().map { true to it } +
                (if (keepPrivate) diff(local, fields) else emptyList()).map { false to it }
        if (changes.isEmpty() && local.isEmpty()) return
        val (clock, saved) = clock()
        val at = now()
        for ((isShared, field) in changes) {
            val timestamp = clock.send(at).toString()
            val change = PlanningChange(recordType, recordId, field.first, field.second)
            val before = (if (isShared) shared else local)[field.first] ?: CrdtValue.Null
            store(cipher, timestamp, change, isShared)
            if (recordType !in UNTRACKED) dao.insertHistory(cipher.sealHistory(budgetId, timestamp, change, before, isShared))
        }
        save(clock, saved?.cursor ?: 0)
        dao.trimHistory(budgetId, historyLimit)
        rebuild(cipher, recordId)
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
        planningLock.withLock {
            val (clock, _) = clock()
            val touched = linkedSetOf<String>()
            for (message in messages) {
                val change = runCatching { cipher.openChange(budgetId, message) }.getOrNull() ?: continue
                runCatching { clock.receive(checkNotNull(ActualTimestamp.parse(message.timestamp)), now()) }
                val held = dao.message(budgetId, message.cell, true)
                val before = held?.let { values(cipher, listOf(it))[change.field] } ?: CrdtValue.Null
                if (dao.storeIfNewer(row(message, change, shared = true, pending = false))) {
                    touched += change.recordId
                    if (change.recordType !in UNTRACKED) {
                        dao.insertHistory(cipher.sealHistory(budgetId, message.timestamp, change, before, shared = true))
                    }
                }
            }
            save(clock, cursor)
            dao.trimHistory(budgetId, historyLimit)
            touched.forEach { rebuild(cipher, it) }
            touched.size
        }

    /** Sends every shared message again from the start of the feed, after the service lost or replaced what it held. */
    suspend fun restart() =
        planningLock.withLock {
            dao.requeueMessages(budgetId)
            val (clock, _) = clock()
            save(clock, 0)
        }

    /** The root of the Merkle trie over the shared messages, which matches the service's once both hold the same ones. */
    suspend fun hash(): Int = MerkleTrie().insertAll(dao.sharedTimestamps(budgetId).mapNotNull(ActualTimestamp::parse)).hash

    /** Re-seals every message, history entry and record under [to]; ones [from] can't open are left as they are. */
    suspend fun rekey(
        from: PlanningCipher,
        to: PlanningCipher,
    ) = planningLock.withLock {
        val moved = linkedSetOf<String>()
        for (row in dao.allMessages(budgetId)) {
            val change = runCatching { from.openChange(budgetId, row.sealed()) }.getOrNull() ?: continue
            dao.forgetMessage(budgetId, row.cell, row.shared)
            store(to, row.timestamp, change, row.shared, row.pending)
            moved += row.recordId
        }
        for (entry in dao.allHistory(budgetId)) {
            val opened = from.openHistory(entry) ?: continue
            val change = PlanningChange(entry.recordType, entry.recordId, entry.field, opened.after)
            dao.insertHistory(to.sealHistory(budgetId, entry.timestamp, change, opened.before, entry.shared))
        }
        moved.forEach { rebuild(to, it) }
    }

    /** This device's clock as it stands, saved first so the node it stamps changes with stays the same. */
    suspend fun mark(): ActualTimestamp =
        planningLock.withLock {
            val (clock, saved) = clock()
            if (saved == null) save(clock, 0)
            clock.timestamp
        }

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
                    ?.let { record -> runCatching { openRecord(cipher, record) }.getOrNull() }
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
            val node = clock().first.timestamp.node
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
        for ((recordId, cells) in entries.mapNotNull(cipher::openHistory).groupBy { it.entry.recordId }) {
            val rows = dao.messagesFor(budgetId, recordId)
            val restore = linkedMapOf<String, CrdtValue>()
            for (writes in cells.groupBy { it.entry.field to it.entry.shared }.values) {
                val last = writes.last().entry
                if (rows.any { it.field == last.field && it.shared == last.shared && it.timestamp == last.timestamp }) {
                    restore[last.field] = writes.first().before
                    reverted++
                } else {
                    skipped++
                }
            }
            if (restore.isEmpty()) continue
            val fields = values(cipher, rows.filter { !it.shared }.ifEmpty { rows }) + restore
            val body = recordBody(fields)
            val tombstone = fields[TOMBSTONE]
            val deleted = body.isEmpty() || tombstone == CrdtValue.Null || tombstone == CrdtValue.Number(1.0)
            writeLocked(cipher, cells.first().entry.recordType, recordId, body, deleted)
        }
        return UndoResult(reverted, skipped)
    }

    private fun openRecord(
        cipher: PlanningCipher,
        record: PlanningRecordEntity,
    ): JsonObject {
        val identity = PlanningCipher.recordIdentity(budgetId, record.recordId, record.recordType)
        return Json.parseToJsonElement(cipher.open(record.iv, record.ciphertext, identity).decodeToString()).jsonObject
    }

    private suspend fun store(
        cipher: PlanningCipher,
        timestamp: String,
        change: PlanningChange,
        shared: Boolean,
        pending: Boolean = shared,
    ) {
        dao.storeIfNewer(row(cipher.sealChange(budgetId, timestamp, change), change, shared, pending))
    }

    private fun row(
        message: SealedPlanningMessage,
        change: PlanningChange,
        shared: Boolean,
        pending: Boolean,
    ) = PlanningMessageEntity(
        budgetId,
        message.cell,
        shared,
        message.timestamp,
        change.recordType,
        change.recordId,
        change.field,
        message.iv,
        message.ciphertext,
        pending,
    )

    /** Rebuilds one record from its fields' newest messages: the private ones when it has them, else the shared ones. */
    private suspend fun rebuild(
        cipher: PlanningCipher,
        recordId: String,
    ) {
        val rows = dao.messagesFor(budgetId, recordId)
        val source = rows.filter { !it.shared }.ifEmpty { rows }
        val first =
            source.firstOrNull() ?: run {
                dao.forgetRecord(budgetId, recordId)
                return
            }
        val fields = values(cipher, source)
        val body = recordBody(fields)
        val updatedAt = source.maxOf { ActualTimestamp.parse(it.timestamp)?.millis ?: 0L }
        val identity = PlanningCipher.recordIdentity(budgetId, recordId, first.recordType)
        val (iv, sealed) = cipher.seal(body.toString().encodeToByteArray(), identity)
        dao.upsert(PlanningRecordEntity(budgetId, recordId, first.recordType, updatedAt, !isLive(fields), iv, sealed))
    }

    private fun recordBody(fields: Map<String, CrdtValue>) =
        JsonObject(
            fields
                .filterKeys { it != TOMBSTONE }
                .mapNotNull { (field, value) ->
                    fieldJson(value)?.let { field to it }
                }.toMap(),
        )

    private fun values(
        cipher: PlanningCipher,
        rows: List<PlanningMessageEntity>,
    ): Map<String, CrdtValue> =
        rows
            .mapNotNull { row -> runCatching { cipher.openChange(budgetId, row.sealed()) }.getOrNull()?.let { row.field to it.value } }
            .toMap()

    /** Messages that move [current] to [target]: fields set to a different value, and fields [target] leaves out cleared. */
    private fun diff(
        current: Map<String, CrdtValue>,
        target: Map<String, CrdtValue>,
    ): List<Pair<String, CrdtValue>> =
        (current.keys + target.keys).mapNotNull { field ->
            val wanted = target[field] ?: CrdtValue.Null
            (field to wanted).takeIf { (current[field] ?: CrdtValue.Null) != wanted }
        }

    private fun isLive(fields: Map<String, CrdtValue>) = fields.isNotEmpty() && fields[TOMBSTONE] != CrdtValue.Number(1.0)
}
