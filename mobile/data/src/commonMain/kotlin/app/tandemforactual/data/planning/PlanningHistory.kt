package app.tandemforactual.data.planning

import androidx.room3.Entity
import androidx.room3.Index
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * One planning change this device made or took in, as Actual's `messages_crdt` keeps one: the field's new value and
 * the value it replaced, sealed with the budget's planning key. Undo and change history read these.
 */
@Entity(
    tableName = "planning_history",
    primaryKeys = ["budgetId", "timestamp"],
    indices = [Index("budgetId", "recordId")],
)
data class PlanningHistoryEntity(
    val budgetId: String,
    val timestamp: String,
    val shared: Boolean,
    val recordType: String,
    val recordId: String,
    val field: String,
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

/** A budget's recent planning changes, and the node this device stamps its own with. */
data class PlanningHistory(
    val node: String,
    val changes: List<ChangeSet>,
)

/** A planning record with changes extension sync hasn't stored yet. [record] is null once the record is deleted. */
data class PendingPlanningChange(
    val recordType: String,
    val recordId: String,
    val fields: List<String>,
    val record: JsonObject?,
)

internal class HistoryChange(
    val entry: PlanningHistoryEntity,
    val before: CrdtValue,
    val after: CrdtValue,
)

private fun historyIdentity(entry: PlanningHistoryEntity) =
    with(entry) { "tandem-planning-history/v1|$budgetId|$timestamp|$shared|$recordType|$recordId|$field" }

internal fun PlanningCipher.sealHistory(
    budgetId: String,
    timestamp: String,
    change: PlanningChange,
    before: CrdtValue,
    shared: Boolean,
): PlanningHistoryEntity {
    val blank =
        PlanningHistoryEntity(budgetId, timestamp, shared, change.recordType, change.recordId, change.field, ByteArray(0), ByteArray(0))
    val plaintext = JsonArray(listOf(JsonPrimitive(before.serialize()), JsonPrimitive(change.value.serialize()))).toString()
    val (iv, sealed) = seal(plaintext.encodeToByteArray(), historyIdentity(blank))
    return blank.copy(iv = iv, ciphertext = sealed)
}

/** The change [entry] holds, or null when this key can't open it. */
internal fun PlanningCipher.openHistory(entry: PlanningHistoryEntity): HistoryChange? =
    runCatching {
        val values = Json.parseToJsonElement(open(entry.iv, entry.ciphertext, historyIdentity(entry)).decodeToString()).jsonArray
        HistoryChange(
            entry,
            CrdtValue.deserialize(values[0].jsonPrimitive.content),
            CrdtValue.deserialize(values[1].jsonPrimitive.content),
        )
    }.getOrNull()

/**
 * Groups changes into what one device wrote at one moment, as Actual's change history does, newest first. Each field
 * shows the value before the group's first change and after its last.
 */
internal fun changeSets(
    changes: List<HistoryChange>,
    limit: Int,
    current: Map<String, Map<String, String?>>,
): List<ChangeSet> =
    changes
        .groupBy { change -> ActualTimestamp.parse(change.entry.timestamp)?.let { it.millis to it.node } }
        .values
        .take(limit)
        .map { group ->
            val ordered = group.sortedBy { it.entry.timestamp }
            val first = ActualTimestamp.parse(ordered.first().entry.timestamp) ?: ActualTimestamp.zero
            ChangeSet(
                id = first.toString(),
                millis = first.millis,
                node = first.node,
                rows =
                    ordered.groupBy { it.entry.recordId }.map { (recordId, cells) ->
                        RowChange(
                            cells.first().entry.recordType,
                            recordId,
                            cells.groupBy { it.entry.field }.values.map { writes ->
                                FieldChange(
                                    writes.first().entry.field,
                                    writes.first().before,
                                    writes.last().after,
                                    writes.last().entry.timestamp,
                                )
                            },
                            current[recordId].orEmpty(),
                        )
                    },
                extension = true,
                local = group.none { it.entry.shared },
            )
        }

/** A record body's fields as text, for naming the record in the history. */
internal fun JsonObject.asText(): Map<String, String?> = mapValues { it.value.text() }

private fun JsonElement.text() = (this as? JsonPrimitive)?.contentOrNull ?: toString()
