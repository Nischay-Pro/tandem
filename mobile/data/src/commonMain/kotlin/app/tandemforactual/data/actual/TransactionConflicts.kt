package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val STRUCTURE = listOf("transferId", "isParent", "isChild", "parentId")

internal fun createMismatches(
    existing: JsonObject,
    input: Map<String, Any?>,
    rulesSetCategory: Boolean,
): List<String> =
    listOf("account", "amount", "date", "payee", "category", "notes", "cleared")
        .filter { it != "payee" || input["payee_name"] == null }
        .filter { it != "category" || !rulesSetCategory }
        .filter { !same(it, existing.value(it), input[it]) }

/** The patch fields that still apply on top of [latest], and the fields edited on both sides. */
internal fun mergeEditFields(
    patch: Map<String, Any?>,
    base: JsonObject,
    latest: JsonObject,
): Pair<LinkedHashMap<String, Any?>, List<String>> {
    val applicable = LinkedHashMap<String, Any?>()
    val conflicts = mutableListOf<String>()
    for (field in EDIT_FIELDS.filter { it in patch && !same(it, patch[it], base.value(it)) }) {
        when {
            same(field, latest.value(field), base.value(field)) -> applicable[field] = patch[field]
            !same(field, latest.value(field), patch[field]) -> conflicts += field
        }
    }
    val categoryEdited =
        "category" in patch &&
            !same("category", patch["category"], base.value("category")) &&
            !same("category", patch["category"], latest.value("category"))
    if (base.value("isParent") == true && categoryEdited) conflicts += "category"
    return applicable to conflicts
}

internal fun sameStructure(
    base: JsonObject,
    remote: JsonObject,
): Boolean = STRUCTURE.all { base.value(it) == remote.value(it) } && base.splitLineIds().sorted() == remote.splitLineIds().sorted()

internal fun structuredConflicts(
    base: JsonObject,
    remote: JsonObject,
): List<String> {
    val fields =
        STRUCTURE.filter {
            if (it == "transferId" || it == "parentId") {
                base.value(it) != null || remote.value(it) != null
            } else {
                base.value(it) == true || remote.value(it) == true
            }
        }
    val split = base.splitLineIds().isNotEmpty() || remote.splitLineIds().isNotEmpty()
    return if (split) fields + "subtransactions" else fields
}

internal fun splitLines(transaction: JsonObject): List<List<Any?>> =
    (transaction["subtransactions"] as? JsonArray).orEmpty().map { line ->
        val fields = line as JsonObject
        listOf("id", "amount", "category", "notes").map { fields.value(it) }
    }

internal fun JsonObject.splitLineIds(): List<String> =
    (this["subtransactions"] as? JsonArray)?.map { ((it as JsonObject)["id"] as JsonPrimitive).content }.orEmpty()

internal fun same(
    field: String,
    left: Any?,
    right: Any?,
): Boolean {
    fun normal(value: Any?): Any? =
        when {
            field == "notes" && value == "" -> null
            value is Int -> value.toLong()
            else -> value
        }
    return normal(left) == normal(right)
}
