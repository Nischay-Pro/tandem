package app.tandemforactual.data.counting

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

internal fun JsonObject?.isStartingBalance(): Boolean = this?.text("name").equals(STARTING_BALANCE_PAYEE, ignoreCase = true)

internal fun JsonObject.text(key: String): String? = text(listOf(key))

internal fun JsonObject.text(keys: List<String>): String? = keys.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.contentOrNull }

internal fun JsonObject.truthy(key: String): Boolean = truthy(listOf(key))

internal fun JsonObject.truthy(keys: List<String>): Boolean {
    val value = keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull } } ?: return false
    return value.booleanOrNull ?: value.doubleOrNull?.let { it != 0.0 } ?: false
}
