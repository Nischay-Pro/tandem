package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.HybridLogicalClock
import app.tandemforactual.data.actual.MerkleTrie
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/** One planning write or sync step at a time, so the clock and each cell's newest message never go backwards. */
private val planningLock = Mutex()

/**
 * A budget's planning messages, applied with Actual's rules: each field of each record keeps the message with the newest
 * hybrid logical clock timestamp, whatever order messages arrive in, so every device ends up with the same records.
 * Records are rebuilt from their fields' newest messages; one whose `tombstone` field is set is deleted.
 */
internal class PlanningLog(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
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
    ) = planningLock.withLock {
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
        if (changes.isEmpty() && local.isEmpty()) return@withLock
        val (clock, saved) = clock()
        for ((isShared, field) in changes) {
            store(cipher, clock.send(now()).toString(), PlanningChange(recordType, recordId, field.first, field.second), isShared)
        }
        save(clock, saved?.cursor ?: 0)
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
                val row = row(message, change, shared = true, pending = false)
                if (dao.storeIfNewer(row)) touched += change.recordId
            }
            save(clock, cursor)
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

    /** Re-seals every message and record under [to]; ones [from] can't open are left as they are. */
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
        moved.forEach { rebuild(to, it) }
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
        val body =
            JsonObject(
                fields
                    .filterKeys { it != TOMBSTONE }
                    .mapNotNull { (field, value) ->
                        fieldJson(value)?.let { field to it }
                    }.toMap(),
            )
        val updatedAt = source.maxOf { ActualTimestamp.parse(it.timestamp)?.millis ?: 0L }
        val identity = PlanningCipher.recordIdentity(budgetId, recordId, first.recordType)
        val (iv, sealed) = cipher.seal(body.toString().encodeToByteArray(), identity)
        dao.upsert(PlanningRecordEntity(budgetId, recordId, first.recordType, updatedAt, !isLive(fields), iv, sealed))
    }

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
