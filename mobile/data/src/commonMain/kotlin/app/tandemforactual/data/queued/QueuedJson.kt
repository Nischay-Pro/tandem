package app.tandemforactual.data.queued

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

internal fun parseObject(json: String?): JsonObject? =
    json?.let {
        try {
            Json.parseToJsonElement(it) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
    }

internal fun BudgetRecordEntity.monthBody(): JsonObject? = parseObject(localJson ?: remoteJson)

internal fun JsonObject.raw(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.text(name: String): String? = raw(name)?.takeIf { it.isNotBlank() }

internal fun JsonObject.long(name: String): Long? =
    (this[name] as? JsonPrimitive)?.let {
        it.longOrNull ?: it.contentOrNull?.toLongOrNull()
    }

internal fun JsonObject.flag(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.objects(field: String): List<JsonObject> = (this[field] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
