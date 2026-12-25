package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal class EngineRule(
    val id: String,
    val stage: String?,
    private val conditionsOp: String?,
    private val conditions: List<EngineCondition>,
    val actions: List<EngineAction>,
) {
    fun matches(transaction: Map<String, Any?>): Boolean =
        when {
            conditions.isEmpty() -> false
            conditionsOp == "or" -> conditions.any { it.matches(transaction) }
            else -> conditions.all { it.matches(transaction) }
        }

    private fun score(): Int {
        val initial = conditions.sumOf { OP_SCORES[it.op] ?: 0 }
        val exact = conditions.all { it.op in setOf("is", "isNot", "isapprox", "oneOf", "notOneOf") }
        return if (exact) initial * 2 else initial
    }

    companion object {
        private val OP_SCORES =
            mapOf(
                "is" to 10,
                "isNot" to 10,
                "oneOf" to 9,
                "notOneOf" to 9,
                "isapprox" to 5,
                "isbetween" to 5,
                "gt" to 1,
                "gte" to 1,
                "lt" to 1,
                "lte" to 1,
            )

        fun parse(
            json: JsonObject,
            shortMonths: ShortMonths?,
        ): EngineRule =
            EngineRule(
                id = json.value("id") as String,
                stage = json.value("stage") as String?,
                conditionsOp = json.value("conditionsOp") as String?,
                conditions = json.getValue("conditions").jsonArray.map { EngineCondition.parse(it.jsonObject, shortMonths) },
                actions =
                    json.getValue("actions").jsonArray.map {
                        val a = it.jsonObject
                        EngineAction(a.value("op") as String, a.value("field") as String?, scalar(a["value"]), a["options"] as? JsonObject)
                    },
            )

        /** The order `runRules` applies [rules] in: by stage, then by how specific their conditions are. */
        fun rank(rules: List<EngineRule>): List<EngineRule> {
            fun sort(list: List<EngineRule>) = list.sortedWith(compareBy<EngineRule> { it.score() }.thenBy { it.id })
            return sort(rules.filter { it.stage == "pre" }) + sort(rules.filter { it.stage != "pre" && it.stage != "post" }) +
                sort(rules.filter { it.stage == "post" })
        }

        fun conditionsOnly(json: JsonObject): EngineRule = parse(JsonObject(json + ("actions" to JsonArray(emptyList()))), null)
    }
}
