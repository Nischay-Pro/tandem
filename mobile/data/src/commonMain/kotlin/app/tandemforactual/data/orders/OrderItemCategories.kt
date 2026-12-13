package app.tandemforactual.data.orders

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private val leadingQuantity = Regex("""^\d+ × """)

/** An item's name for remembering its category: lowercase letters and digits, without a leading quantity. */
fun orderItemKey(name: String): String =
    name
        .replace(leadingQuantity, "")
        .lowercase()
        .filter(Char::isLetterOrDigit)
        .take(MAX_ITEM_KEY)

/**
 * The category for an item: the one the person chose for it before, else the first rule on notes that matches its
 * name and sets a category, else [fallback], such as the category the payee usually gets.
 */
fun suggestItemCategory(
    name: String,
    learned: Map<String, String>,
    rules: List<JsonObject>,
    fallback: String?,
): String? = learned[orderItemKey(name)] ?: rules.firstNotNullOfOrNull { notesRuleCategory(it, name) } ?: fallback

/** The category a rule sets when all its conditions are on notes and [notes] meets them, else null. */
internal fun notesRuleCategory(
    rule: JsonObject,
    notes: String,
): String? {
    if ((rule["tombstone"] as? JsonPrimitive)?.booleanOrNull == true) return null
    val conditions = (rule["conditions"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    if (conditions.isEmpty() || conditions.any { it.stringValue("field") != "notes" }) return null
    val results = conditions.map { conditionMatches(it, notes.lowercase()) }
    val met = if (rule.stringValue("conditionsOp") == "or") results.any { it } else results.all { it }
    if (!met) return null
    return (rule["actions"] as? JsonArray)
        .orEmpty()
        .filterIsInstance<JsonObject>()
        .firstOrNull { it.stringValue("field") == "category" && it.stringValue("op") == "set" }
        ?.stringValue("value")
}

private fun conditionMatches(
    condition: JsonObject,
    notes: String,
): Boolean {
    val value = condition.stringValue("value")?.lowercase()
    return when (condition.stringValue("op")) {
        "is" -> value == notes
        "contains" -> !value.isNullOrEmpty() && value in notes
        "doesNotContain" -> !value.isNullOrEmpty() && value !in notes
        "oneOf" -> (condition["value"] as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.contentOrNull?.lowercase() == notes }
        "matches" -> value != null && runCatching { Regex(value).containsMatchIn(notes) }.getOrDefault(false)
        else -> false
    }
}

/** The text in [name], or null when it holds anything else. */
internal fun JsonObject.stringValue(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private const val MAX_ITEM_KEY = 60
