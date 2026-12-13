package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** One rule as the diagnostics see it, with the checks that need no other rule. */
internal class DiagnosedRule(
    val id: String,
    val stage: String,
    val or: Boolean,
    val conditions: List<DiagnosedCondition>,
    val actions: List<JsonObject>,
    val scheduled: Boolean,
    val json: JsonObject,
) {
    val sets get() = actions.filter(::isPlainSet).map { it.value("field") as String }
    val conditionKeys get() = conditions.map { it.canonical }.sorted()
    val actionKeys get() = actions.map(::canonicalJson).sorted()
    val signature get() = listOf(stage, or.toString(), conditionKeys.toString(), actionKeys.toString()).joinToString("|")

    /** Whether no transaction can meet every condition. */
    val neverMatches
        get() =
            !or &&
                conditions.indices.any { i ->
                    (i + 1 until conditions.size).any { j -> conditions[i].contradicts(conditions[j]) }
                }

    fun missing(known: Map<String, Set<String>>): List<RuleFinding> {
        fun broken(
            field: String?,
            op: String?,
            value: JsonElement?,
        ): Boolean {
            val ids =
                when (op) {
                    "is", "isNot", "set" -> listOf(value)
                    "oneOf", "notOneOf" -> (value as? JsonArray).orEmpty()
                    else -> emptyList()
                }.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            return known[field]?.let { set -> ids.any { it !in set } } == true
        }
        val inConditions = conditions.filter { broken(it.field, it.op, it.value) }.map { it.field }
        val inActions = actions.filter { broken(it.value("field") as String?, it.value("op") as String?, it["value"]) }
        val fields = (inConditions + inActions.map { it.value("field") as String }).distinct().sorted()
        if (fields.isEmpty()) return emptyList()
        val severity = if (inActions.isEmpty()) RuleSeverity.WARNING else RuleSeverity.PROBLEM
        return listOf(RuleFinding(RuleFindingKind.MISSING_REFERENCE, severity, id, fields = fields))
    }

    fun contradictions(): List<RuleFinding> {
        if (!neverMatches) return emptyList()
        val fields =
            conditions
                .map { it.field }
                .distinct()
                .sorted()
        return listOf(RuleFinding(RuleFindingKind.CONTRADICTORY, RuleSeverity.PROBLEM, id, fields = fields))
    }

    fun empties(): List<RuleFinding> {
        if (conditions.isEmpty()) return listOf(RuleFinding(RuleFindingKind.NO_CONDITIONS, RuleSeverity.WARNING, id))
        if (actions.isEmpty()) return listOf(RuleFinding(RuleFindingKind.NO_ACTIONS, RuleSeverity.WARNING, id))
        val noOps = actions.filterIndexed(::noOp)
        if (noOps.isEmpty()) return emptyList()
        val severity = if (noOps.size == actions.size) RuleSeverity.WARNING else RuleSeverity.SUGGESTION
        val fields = noOps.map { it.value("field") as String }.distinct().sorted()
        return listOf(RuleFinding(RuleFindingKind.NO_OP_ACTIONS, severity, id, fields = fields))
    }

    private fun noOp(
        index: Int,
        action: JsonObject,
    ): Boolean {
        val op = action.value("op")
        if (op == "prepend-notes" || op == "append-notes") return (action.value("value") as? String).isNullOrEmpty()
        if (!isPlainSet(action)) return false
        val field = action.value("field")
        val replaced = actions.drop(index + 1).any { isPlainSet(it) && it.value("field") == field }
        val matched = !or && conditions.any { it.op == "is" && it.field == field && it.value == action["value"] }
        return replaced || matched
    }

    /** Whether every transaction this rule matches is also matched by [other]. */
    fun implies(other: DiagnosedRule): Boolean {
        fun covers(c: DiagnosedCondition) = if (other.or) other.conditions.any { c.implies(it) } else other.conditions.all { c.implies(it) }
        return if (or) {
            conditions.all(::covers)
        } else if (other.or) {
            other.conditions.any { o -> conditions.any { it.implies(o) } }
        } else {
            other.conditions.all { o -> conditions.any { it.implies(o) } }
        }
    }

    companion object {
        fun parse(
            json: JsonObject,
            scheduled: Boolean,
        ): DiagnosedRule {
            val conditions =
                json.getValue("conditions").jsonArray.map {
                    val c = it.jsonObject
                    DiagnosedCondition(
                        c.value("op") as String,
                        c.value("field") as String,
                        c.value("type") as String,
                        c["value"] ?: JsonNull,
                        canonicalJson(c["options"] ?: JsonNull),
                    )
                }
            return DiagnosedRule(
                json.value("id") as String,
                json.value("stage") as String? ?: "default",
                json.value("conditionsOp") == "or" && conditions.size > 1,
                conditions,
                json.getValue("actions").jsonArray.map { it.jsonObject },
                scheduled,
                json,
            )
        }
    }
}

internal fun isPlainSet(action: JsonObject): Boolean {
    val options = action["options"] as? JsonObject
    val split = (options?.get("splitIndex") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
    return action.value("op") == "set" && split == 0 && options?.get("formula") == null && options?.get("template") == null
}
