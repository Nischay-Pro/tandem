package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val ISO_DATE_LENGTH = 10
private const val ISO_MONTH_LENGTH = 7

/** One rule condition as Actual's `rules/condition.ts` evaluates it against a transaction in public field names. */
internal class EngineCondition(
    val op: String,
    private val field: String,
    private val type: String,
    private val value: RuleValue,
    private val options: JsonObject?,
) {
    private val literal get() = (value as RuleValue.Literal).value

    fun matches(transaction: Map<String, Any?>): Boolean {
        if (type != "string" && !transaction.containsKey(field)) return false
        val actual = transaction[field]
        return !excludedByDirection(actual) && test(normalized(actual), transaction)
    }

    private fun flag(name: String) = (options?.get(name) as? JsonPrimitive)?.contentOrNull == "true"

    /** An outflow-only condition skips money in, and an inflow-only one skips money out. */
    private fun excludedByDirection(actual: Any?): Boolean {
        if (type != "number" || options == null || actual !is Number) return false
        val number = actual.toDouble()
        return if (flag("outflow")) number > 0 else flag("inflow") && number < 0
    }

    private fun normalized(actual: Any?): Any? =
        when {
            type == "string" -> (actual ?: "").let { if (it is String) it.lowercase() else it }
            type == "number" && options != null && actual is Number && flag("outflow") -> -actual.toDouble()
            else -> actual
        }

    private fun test(
        actual: Any?,
        transaction: Map<String, Any?>,
    ): Boolean =
        when (op) {
            "is", "isapprox" -> value.isMatch(op, actual)
            "isNot" -> actual != literal
            "isbetween" -> value.isBetween(actual)
            "gt", "gte", "lt", "lte" -> value.compareWith(op, actual)
            "onBudget", "offBudget" -> onBudget(transaction)
            "contains", "doesNotContain", "oneOf", "notOneOf", "hasTags", "hasAnyTag", "matches" -> actual != null && textMatches(actual)
            else -> false
        }

    /** The text and list operators; `matches` is the last of them. */
    private fun textMatches(actual: Any): Boolean =
        when (op) {
            "contains" -> literal.toString() in jsString(actual)
            "doesNotContain" -> literal.toString() !in jsString(actual)
            "oneOf" -> actual in (literal as List<*>)
            "notOneOf" -> actual !in (literal as List<*>)
            "hasTags" -> tagMatches(actual).all { it }
            "hasAnyTag" -> tagMatches(actual).any { it }
            else -> runCatching { Regex(literal as String).containsMatchIn(jsString(actual)) }.getOrDefault(false)
        }

    private fun tagMatches(actual: Any): List<Boolean> =
        extractTags(literal as String).map { tag ->
            Regex("(?<!#)${Regex.escape(tag.lowercase())}([\\s#]|$)").containsMatchIn(jsString(actual))
        }

    private fun onBudget(transaction: Map<String, Any?>): Boolean {
        val account = transaction["_account"] as? Map<*, *> ?: return false
        return (account["offbudget"] as Number?)?.toLong() == if (op == "onBudget") 0L else 1L
    }

    companion object {
        fun parse(json: JsonObject): EngineCondition {
            val type = json.value("type") as String
            val op = json.value("op") as String
            return EngineCondition(
                op,
                json.value("field") as String,
                type,
                parseValue(type, op, json["value"]),
                json["options"] as? JsonObject,
            )
        }

        private fun parseValue(
            type: String,
            op: String,
            raw: JsonElement?,
        ): RuleValue =
            when (type) {
                "string" -> stringValue(op, raw)
                "number" -> numberValue(op, raw)
                "date" -> dateValue(op, raw)
                else -> RuleValue.Literal(scalar(raw).let { if (it is JsonArray) it.map(::scalar) else it })
            }

        private fun stringValue(
            op: String,
            raw: JsonElement?,
        ): RuleValue =
            when (op) {
                "oneOf", "notOneOf" -> {
                    RuleValue.Literal(
                        (raw as JsonArray).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)?.lowercase() },
                    )
                }

                "hasTags", "hasAnyTag" -> {
                    RuleValue.Literal((raw as JsonPrimitive).content)
                }

                else -> {
                    RuleValue.Literal((raw as? JsonPrimitive)?.contentOrNull?.lowercase())
                }
            }

        private fun numberValue(
            op: String,
            raw: JsonElement?,
        ): RuleValue {
            if (op != "isbetween") return RuleValue.Number((raw as JsonPrimitive).content.toDouble())
            val range = raw as JsonObject
            return RuleValue.Between((range.value("num1") as Number).toDouble(), (range.value("num2") as Number).toDouble())
        }

        private fun dateValue(
            op: String,
            raw: JsonElement?,
        ): RuleValue =
            when {
                op == "isbetween" -> {
                    val range = raw as JsonObject
                    RuleValue.DateBetween(range.value("num1") as String, range.value("num2") as String)
                }

                raw is JsonObject -> {
                    RuleValue.Recur(RecurConfig.parse(raw))
                }

                else -> {
                    val text = (raw as JsonPrimitive).content
                    val kind =
                        when (text.length) {
                            ISO_DATE_LENGTH -> "date"
                            ISO_MONTH_LENGTH -> "month"
                            else -> "year"
                        }
                    RuleValue.Date(kind, text)
                }
            }
    }
}

private fun jsString(value: Any?): String =
    when (value) {
        is Double -> formatNumber(value)
        else -> value.toString()
    }

private fun extractTags(value: String): List<String> =
    Regex("#*([^#\\s]+)")
        .findAll(value)
        .map { "#" + it.groupValues[1] }
        .distinct()
        .toList()
