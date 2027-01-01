package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val ISO_DATE_LENGTH = 10
private const val ISO_MONTH_LENGTH = 7

private val TEXT_TESTS = setOf("contains", "doesNotContain", "oneOf", "notOneOf", "hasTags", "hasAnyTag", HAS_NONE_OF_TAGS, "matches")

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
        return listedWithoutGroup(actual, transaction) || (!excludedByDirection(actual) && test(normalized(actual), transaction))
    }

    /** Actual's editor lists an account in no group as "not one of" any groups, though running the rule skips it. */
    private fun listedWithoutGroup(
        actual: Any?,
        transaction: Map<String, Any?>,
    ) = actual == null && op == "notOneOf" && field == ACCOUNT_GROUP_FIELD &&
        transaction[EDITOR_LIST_FIELD] == true && (literal as List<*>).isNotEmpty()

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
    ): Boolean {
        // Actual's editor list, from 27.1, also reads the note of the split a part belongs to.
        val split = (transaction[SPLIT_NOTE_FIELD] as String?)?.lowercase()?.takeIf { field == "notes" }
        return when (op) {
            "is", "isapprox" -> value.isMatch(op, actual) || matchesSplit(split)
            "isNot" -> actual != literal
            "isbetween" -> value.isBetween(actual)
            "gt", "gte", "lt", "lte" -> value.compareWith(op, actual)
            "onBudget", "offBudget" -> onBudget(transaction)
            in TEXT_TESTS -> actual != null && textMatches(actual, listOfNotNull(jsString(actual), split))
            else -> false
        }
    }

    /** An empty note is only ever the part's own. */
    private fun matchesSplit(split: String?) = split != null && literal.toString().isNotEmpty() && value.isMatch(op, split)

    private fun textMatches(
        actual: Any,
        texts: List<String>,
    ): Boolean =
        when (op) {
            "contains" -> texts.any { literal.toString() in it }
            "doesNotContain" -> texts.none { literal.toString() in it }
            "oneOf" -> actual in (literal as List<*>)
            "notOneOf" -> actual !in (literal as List<*>)
            "hasTags" -> tagMatches(texts).all { it }
            "hasAnyTag" -> tagMatches(texts).any { it }
            HAS_NONE_OF_TAGS -> tagMatches(texts).let { found -> found.isNotEmpty() && found.none { it } }
            else -> runCatching { Regex(literal as String).let { texts.any(it::containsMatchIn) } }.getOrDefault(false)
        }

    private fun tagMatches(texts: List<String>): List<Boolean> =
        extractTagsForFilter(literal as String).map { tag ->
            val pattern = Regex("(?<!#)${Regex.escape(tag.lowercase())}$TAG_END")
            texts.any(pattern::containsMatchIn)
        }

    private fun onBudget(transaction: Map<String, Any?>): Boolean {
        val account = transaction["_account"] as? Map<*, *> ?: return false
        return (account["offbudget"] as Number?)?.toLong() == if (op == "onBudget") 0L else 1L
    }

    companion object {
        /** A condition read with [shortMonths] for its recurring dates, or with their own mark when null. */
        fun parse(
            json: JsonObject,
            shortMonths: ShortMonths?,
        ): EngineCondition {
            val type = json.value("type") as String
            val op = json.value("op") as String
            return EngineCondition(
                op,
                json.value("field") as String,
                type,
                parseValue(type, op, json["value"], shortMonths),
                json["options"] as? JsonObject,
            )
        }

        private fun parseValue(
            type: String,
            op: String,
            raw: JsonElement?,
            shortMonths: ShortMonths?,
        ): RuleValue =
            when (type) {
                "string" -> stringValue(op, raw)
                "number" -> numberValue(op, raw)
                "date" -> dateValue(op, raw, shortMonths)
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

                "hasTags", "hasAnyTag", HAS_NONE_OF_TAGS -> {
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
            shortMonths: ShortMonths?,
        ): RuleValue =
            when {
                op == "isbetween" -> {
                    val range = raw as JsonObject
                    RuleValue.DateBetween(range.value("num1") as String, range.value("num2") as String)
                }

                raw is JsonObject -> {
                    RuleValue.Recur(RecurConfig.parse(raw, shortMonths ?: ShortMonths.markedIn(raw)))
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
