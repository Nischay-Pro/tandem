package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Whether a queued create holds the transaction's whole local record, as editing an unsent transaction used to leave it. */
fun isWholeRecordCreate(patch: JsonObject): Boolean = "id" in patch

/**
 * The create to send for [patch]. A whole local record keeps only the fields a create takes, and its payee text names
 * the payee when it has no payee of its own.
 */
fun createInput(patch: JsonObject): JsonObject {
    if (!isWholeRecordCreate(patch)) return patch
    val split = patch["subtransactions"] as? JsonArray
    val payeeText = patch.value("importedPayee") as String?
    return JsonObject(
        buildMap<String, JsonElement> {
            putAll(patch.filterKeys { it in CREATE_FIELDS })
            if (!split.isNullOrEmpty()) put("subtransactions", split)
            if (payeeText != null) {
                put("imported_payee", JsonPrimitive(payeeText))
                if (patch.value("payee") == null) put("payee_name", JsonPrimitive(payeeText))
            }
        },
    )
}
