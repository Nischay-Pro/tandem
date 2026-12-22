package app.tandemforactual.data.store

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

internal fun JsonObject.isBulkSplit() = bulkFlag("isParent") || (this["subtransactions"] as? JsonArray)?.isNotEmpty() == true

internal fun JsonObject.bulkText(field: String): String? = (this[field] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun JsonObject.bulkFlag(field: String): Boolean = (this[field] as? JsonPrimitive)?.booleanOrNull == true

internal fun JsonObject.bulkLong(field: String): Long? = (this[field] as? JsonPrimitive)?.longOrNull

internal fun JsonElement?.orJsonNull(): JsonElement = this ?: JsonNull

internal fun String?.jsonOrNull(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull
