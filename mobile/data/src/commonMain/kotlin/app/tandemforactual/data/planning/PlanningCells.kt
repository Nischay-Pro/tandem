package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.HybridLogicalClock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** One budget's planning clock and its sealed per-field messages, and the records rebuilt from them. */
internal class PlanningCells(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
) {
    suspend fun clock(): Pair<HybridLogicalClock, PlanningClockEntity?> {
        val saved = dao.clock(budgetId)
        val timestamp = saved?.timestamp?.let(ActualTimestamp::parse) ?: ActualTimestamp(0, 0, ActualMessageStore.makeClientId())
        return HybridLogicalClock(timestamp) to saved
    }

    suspend fun saveClock(
        clock: HybridLogicalClock,
        cursor: Long,
    ) = dao.saveClock(PlanningClockEntity(budgetId, clock.timestamp.toString(), cursor))

    fun openRecord(
        cipher: PlanningCipher,
        record: PlanningRecordEntity,
    ): JsonObject {
        val identity = PlanningCipher.recordIdentity(budgetId, record.recordId, record.recordType)
        return Json.parseToJsonElement(cipher.open(record.iv, record.ciphertext, identity).decodeToString()).jsonObject
    }

    suspend fun store(
        cipher: PlanningCipher,
        timestamp: String,
        change: PlanningChange,
        shared: Boolean,
        pending: Boolean = shared,
    ) {
        dao.storeIfNewer(row(cipher.sealChange(budgetId, timestamp, change), change, shared, pending))
    }

    fun row(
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
    suspend fun rebuild(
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

    fun recordBody(fields: Map<String, CrdtValue>) =
        JsonObject(
            fields
                .filterKeys { it != TOMBSTONE }
                .mapNotNull { (field, value) ->
                    fieldJson(value)?.let { field to it }
                }.toMap(),
        )

    fun values(
        cipher: PlanningCipher,
        rows: List<PlanningMessageEntity>,
    ): Map<String, CrdtValue> =
        rows
            .mapNotNull { row -> runCatching { cipher.openChange(budgetId, row.sealed()) }.getOrNull()?.let { row.field to it.value } }
            .toMap()
}

/** Messages that move [current] to [target]: fields set to a different value, and fields [target] leaves out cleared. */
internal fun diff(
    current: Map<String, CrdtValue>,
    target: Map<String, CrdtValue>,
): List<Pair<String, CrdtValue>> =
    (current.keys + target.keys).mapNotNull { field ->
        val wanted = target[field] ?: CrdtValue.Null
        (field to wanted).takeIf { (current[field] ?: CrdtValue.Null) != wanted }
    }

internal fun isLive(fields: Map<String, CrdtValue>) = fields.isNotEmpty() && fields[TOMBSTONE] != CrdtValue.Number(1.0)
