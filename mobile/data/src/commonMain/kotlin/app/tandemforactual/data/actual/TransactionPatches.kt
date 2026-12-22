package app.tandemforactual.data.actual

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

internal val EDIT_FIELDS = listOf("account", "amount", "date", "payee", "category", "notes", "cleared", "reconciled", "schedule")

internal val CREATE_FIELDS = listOf("account", "amount", "date", "payee", "category", "notes", "cleared")

private val OPTIONAL_CREATE_FIELDS = setOf("subtransactions", "payee_name", "imported_payee", "reconciled", RULES_SET_CATEGORY)

private val REQUIRED_VALUES = setOf("account", "amount", "date", "cleared", "reconciled")
private val DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")

internal fun parseCreate(patch: JsonObject): Map<String, Any?> {
    val unsupported = patch.keys - CREATE_FIELDS.toSet() - OPTIONAL_CREATE_FIELDS
    if (unsupported.isNotEmpty()) invalidRequest("transaction create input contains unsupported fields: ${unsupported.joinToString()}")
    CREATE_FIELDS.forEach { if (it !in patch) invalidRequest("transaction create input is missing $it") }
    return parseFields(JsonObject(patch - "subtransactions" - RULES_SET_CATEGORY))
}

internal fun parsePatch(patch: JsonObject): Map<String, Any?> {
    if (patch.isEmpty()) invalidRequest("transaction patch must contain at least one field")
    val unsupported = patch.keys - EDIT_FIELDS.toSet()
    if (unsupported.isNotEmpty()) invalidRequest("transaction patch contains unsupported fields: ${unsupported.joinToString()}")
    return parseFields(patch)
}

internal fun parseFields(patch: JsonObject): Map<String, Any?> =
    patch.mapValues { (field, element) ->
        val primitive = element as? JsonPrimitive ?: invalidRequest("$field must be a scalar")
        if (primitive is JsonNull && field !in REQUIRED_VALUES) null else parseField(field, primitive)
    }

private fun parseField(
    field: String,
    primitive: JsonPrimitive,
): Any? =
    when (field) {
        "account" -> {
            nonEmptyString(primitive) ?: invalidRequest("account must be a non-empty string")
        }

        "amount" -> {
            primitive.takeIf { !it.isString }?.longOrNull ?: invalidRequest("amount must be an integer")
        }

        "date" -> {
            primitive.takeIf { it.isString && DATE.matches(it.content) }?.content
                ?: invalidRequest("date must use YYYY-MM-DD format")
        }

        "cleared", "reconciled" -> {
            primitive.takeIf { !it.isString }?.booleanOrNull ?: invalidRequest("$field must be a boolean")
        }

        "notes" -> {
            primitive.contentOrNull?.ifEmpty { null }
        }

        else -> {
            nonEmptyString(primitive) ?: invalidRequest("$field must be a non-empty string or null")
        }
    }

private fun nonEmptyString(primitive: JsonPrimitive): String? = primitive.takeIf { it.isString && it.content.isNotBlank() }?.content

/**
 * A split's lines, each with an amount and a category and optional notes, or null when the transaction isn't split. A
 * new split's lines may also name their own payee, as Actual's do.
 * The lines must add up to the transaction, as Actual requires, and there may be only one. An edit may name the existing lines it keeps by
 * [allowIds], and may pass no lines to turn the split back into one transaction.
 */
internal fun parseSplit(
    patch: JsonObject,
    amount: Long,
    allowIds: Boolean = false,
): List<Map<String, Any?>>? {
    val lines = patch["subtransactions"] ?: return null
    val keys = if (allowIds) setOf("id", "amount", "category", "notes") else setOf("amount", "category", "notes", "payee")
    val parsed = (lines as? JsonArray)?.map { parseSplitLine(it, keys) } ?: invalidRequest("subtransactions must be a list")
    return when {
        allowIds && parsed.isEmpty() -> parsed
        parsed.isEmpty() -> invalidRequest("a split needs at least one line")
        parsed.sumOf { it["amount"] as Long } != amount -> invalidRequest("split lines must add up to the transaction amount")
        else -> parsed
    }
}

private fun parseSplitLine(
    line: JsonElement,
    keys: Set<String>,
): Map<String, Any?> {
    val fields = line as? JsonObject ?: invalidRequest("subtransactions must be objects")
    if (!keys.containsAll(fields.keys) || "amount" !in fields) {
        invalidRequest("each subtransaction needs an amount and may have a category, notes and, when created, a payee")
    }
    return parseFields(fields)
}
