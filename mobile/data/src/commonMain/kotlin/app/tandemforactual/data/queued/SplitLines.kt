package app.tandemforactual.data.queued

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The split this part belongs to, or null for any other transaction. */
internal fun JsonObject.splitId(): String? = text(PARENT_ID_FIELD)

/**
 * This transaction once a change made from [before] to [after] applies on it: the fields the change moved, and for a
 * split each line the change moved, while lines it left alone keep what this holds and lines it never knew stay.
 */
internal fun JsonObject.withChange(
    before: JsonObject,
    after: JsonObject,
): JsonObject {
    val patched = patchedBy(before, after.filterKeys { it != SUBTRANSACTIONS_FIELD })
    val held = objects(SUBTRANSACTIONS_FIELD).associateBy { it.text(ID_FIELD) }
    val was = before.objects(SUBTRANSACTIONS_FIELD).associateBy { it.text(ID_FIELD) }
    val changed = after.objects(SUBTRANSACTIONS_FIELD)
    if (held.isEmpty() && was.isEmpty() && changed.isEmpty()) return patched
    val known = changed.mapTo(HashSet()) { it.text(ID_FIELD) } + was.keys
    val lines =
        changed.mapNotNull { line ->
            val old = was[line.text(ID_FIELD)] ?: return@mapNotNull line
            held[line.text(ID_FIELD)]?.patchedBy(old, line)
        } + held.filterKeys { it !in known }.values
    return JsonObject(patched + (SUBTRANSACTIONS_FIELD to JsonArray(lines)))
}

/** This with the fields a change moved from [before] to [after], those it left out of [after] cleared. */
private fun JsonObject.patchedBy(
    before: JsonObject,
    after: Map<String, JsonElement>,
): JsonObject = JsonObject(this + after.filter { (field, value) -> before[field] != value } - (before.keys - after.keys))

/**
 * This split once its part [id] changes from [before] to [after]: the line takes what the change moved, is added when
 * the split has no such line yet, and is left out when [after] is null. It stays a split once no lines are left.
 */
internal fun JsonObject.withPartChange(
    id: String,
    before: JsonObject?,
    after: JsonObject?,
): JsonObject {
    val lines = objects(SUBTRANSACTIONS_FIELD)
    val existing = lines.firstOrNull { it.text(ID_FIELD) == id }
    val all =
        when {
            after == null -> {
                lines.filter { it !== existing }
            }

            existing == null -> {
                lines + JsonObject(mapOf(ID_FIELD to JsonPrimitive(id)) + after.lineFigures())
            }

            else -> {
                val moved = after.lineFigures().filter { (field, value) -> before?.get(field) != value }
                lines.map { if (it === existing) JsonObject(it + moved) else it }
            }
        }
    return JsonObject(this + listOf(SUBTRANSACTIONS_FIELD to JsonArray(all), IS_PARENT_FIELD to JsonPrimitive(true)))
}

private fun JsonObject.lineFigures(): Map<String, JsonElement> =
    filterKeys {
        it == CATEGORY_FIELD || it == AMOUNT_FIELD ||
            it == PAYEE_FIELD
    }
