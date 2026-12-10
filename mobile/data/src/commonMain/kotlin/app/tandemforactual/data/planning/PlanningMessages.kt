package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualMessage
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.SyncProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/** A planning message as extension sync stores it: its timestamp and cell in the clear, everything else sealed. */
class SealedPlanningMessage(
    val timestamp: String,
    val cell: String,
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

/** One field of one planning record set to a value, as in Actual's own sync messages. */
data class PlanningChange(
    val recordType: String,
    val recordId: String,
    val field: String,
    val value: CrdtValue,
)

class TamperedPlanningMessageException : IllegalStateException("A planning message doesn't match what it claims to change.")

/** The field that marks a record deleted, as Actual's `tombstone` column does. */
internal const val TOMBSTONE = "tombstone"

/** Seals [change] for its cell, binding the budget, [timestamp] and cell as associated data. */
internal fun PlanningCipher.sealChange(
    budgetId: String,
    timestamp: String,
    change: PlanningChange,
): SealedPlanningMessage {
    val cell = cell(budgetId, change.recordType, change.recordId, change.field)
    val plaintext = SyncProtocol.encode(ActualMessage(change.recordType, change.recordId, change.field, change.value.serialize()))
    val (iv, sealed) = seal(plaintext, PlanningCipher.messageIdentity(budgetId, timestamp, cell))
    return SealedPlanningMessage(timestamp, cell, iv, sealed)
}

/**
 * Opens a message, refusing one whose ciphertext was changed, that was sealed for another budget, timestamp or cell, or
 * whose contents belong to a different cell than the one it was filed under.
 */
internal fun PlanningCipher.openChange(
    budgetId: String,
    message: SealedPlanningMessage,
): PlanningChange {
    if (ActualTimestamp.parse(message.timestamp)?.toString() != message.timestamp) throw TamperedPlanningMessageException()
    val plaintext = open(message.iv, message.ciphertext, PlanningCipher.messageIdentity(budgetId, message.timestamp, message.cell))
    val decoded = SyncProtocol.decodeMessage(plaintext)
    if (cell(budgetId, decoded.dataset, decoded.row, decoded.column) != message.cell) throw TamperedPlanningMessageException()
    return PlanningChange(decoded.dataset, decoded.row, decoded.column, CrdtValue.deserialize(decoded.value))
}

/** A record body's field as a message value: its JSON text, or null when it is absent. */
internal fun fieldValue(element: JsonElement?): CrdtValue =
    when (element) {
        null, JsonNull -> CrdtValue.Null
        else -> CrdtValue.Text(element.toString())
    }

/** The JSON a message value sets its field to, or null when the field is cleared or unreadable. */
internal fun fieldJson(value: CrdtValue): JsonElement? =
    (value as? CrdtValue.Text)?.let { runCatching { Json.parseToJsonElement(it.value) }.getOrNull() }
