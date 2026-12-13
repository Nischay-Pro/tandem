package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/** JavaScript's `Math.round`: halves round up, so 2.5 becomes 3 and -2.5 becomes -2. */
fun jsMathRound(value: Double): Double {
    if (!value.isFinite()) return value
    val floor = kotlin.math.floor(value)
    return if (value - floor >= HALF) floor + 1 else floor
}

/** A JSON number as JavaScript prints it: integral values without a fraction. */
internal fun jsonNumber(value: Any?): JsonElement =
    when (value) {
        null -> {
            JsonNull
        }

        is Long -> {
            JsonPrimitive(value)
        }

        is Double -> {
            if (value == kotlin.math.floor(value) &&
                kotlin.math.abs(value) < SAFE_INTEGER_LIMIT
            ) {
                JsonPrimitive(value.toLong())
            } else {
                JsonPrimitive(value)
            }
        }

        else -> {
            JsonPrimitive(value.toString())
        }
    }

internal fun jsonString(value: Any?): JsonElement = if (value == null) JsonNull else JsonPrimitive(value.toString())

internal fun jsonBool(value: Any?): JsonPrimitive = JsonPrimitive(truthy(value))

internal fun truthy(value: Any?): Boolean =
    when (value) {
        null -> false
        is Boolean -> value
        is Long -> value != 0L
        is Double -> value != 0.0
        is String -> value.isNotEmpty()
        else -> true
    }

/** `JSON.stringify` with object keys sorted, matching the API's `canonicalJson`. */
internal fun canonicalJson(value: JsonElement): String =
    when (value) {
        is JsonObject -> value.keys.sorted().joinToString(",", "{", "}") { quoteJson(it) + ":" + canonicalJson(value.getValue(it)) }
        is JsonArray -> value.joinToString(",", "[", "]") { canonicalJson(it) }
        else -> stringifyJson(value)
    }

/** `JSON.stringify` keeping key order. */
internal fun stringifyJson(value: JsonElement): String =
    when (value) {
        JsonNull -> {
            "null"
        }

        is JsonObject -> {
            value.entries.joinToString(",", "{", "}") { (k, v) -> quoteJson(k) + ":" + stringifyJson(v) }
        }

        is JsonArray -> {
            value.joinToString(",", "[", "]") { stringifyJson(it) }
        }

        is JsonPrimitive -> {
            when {
                value.isString -> quoteJson(value.content)
                value.booleanOrNull != null -> value.content
                else -> value.doubleOrNull?.let { jsNumberString(it, value.content) } ?: value.content
            }
        }
    }

private fun jsNumberString(
    value: Double,
    raw: String,
): String = if (raw.none { it == '.' || it == 'e' || it == 'E' }) raw else formatNumber(value)

private const val HALF = 0.5

/** `Number.MAX_SAFE_INTEGER` + 1: from here on, doubles skip whole numbers. */
private const val SAFE_INTEGER_LIMIT = 9.007199254740992E15
