package app.tandemforactual.data.planning

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun jsonOf(vararg pairs: Pair<String, JsonElement>) = JsonObject(pairs.filter { it.second != JsonNull }.toMap())

internal fun String?.json(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

internal fun Number?.json(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

internal fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.long(name: String) = (this[name] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.int(name: String) = this[name]?.jsonPrimitive?.intOrNull
