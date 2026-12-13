package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun budgetRecord(
    type: String,
    body: JsonObject,
    id: String = body.stringField("id"),
): ActualRecord = ActualRecord(type, id, body, Sha256.hex(canonicalJson(body)))

internal fun jsonObjectOf(vararg fields: Pair<String, JsonElement>): JsonObject = JsonObject(linkedMapOf(*fields))

internal fun withNote(
    fields: Map<String, JsonElement>,
    note: String?,
): JsonObject = JsonObject(if (note == null) fields else fields + ("note" to JsonPrimitive(note)))

internal fun jsonFallback(value: Any?): JsonElement =
    when (value) {
        is String -> runCatching { Json.parseToJsonElement(value) }.getOrElse { JsonPrimitive(value) }
        else -> jsonNumber(value)
    }

internal fun JsonObject.stringField(key: String): String = (getValue(key) as JsonPrimitive).content
