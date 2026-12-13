package app.tandemforactual.data.actual

import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Actual's `isapprox` matches within this share of the amount either way. */
private const val APPROX_SHARE = 0.075
private const val ISO_DATE_LENGTH = 10
private const val ISO_MONTH_LENGTH = 7
private const val YEAR_LENGTH = 4
private val RANGED = setOf("number", "date")

/** One rule condition, compared with Actual's condition semantics. */
internal class DiagnosedCondition(
    val op: String,
    val field: String,
    val type: String,
    val value: JsonElement,
    val options: String,
) {
    val text get() = (value as? JsonPrimitive)?.contentOrNull?.let { if (type == "string") it.lowercase() else it }
    val list get() = (value as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercaseIf(type == "string") }?.toSet()
    val canonical get() = canonicalJson(JsonObject(mapOf("op" to JsonPrimitive(op), "field" to JsonPrimitive(field), "v" to norm())))
    private val textual get() = type == "string"

    private fun norm(): JsonElement {
        val normalized =
            when {
                value is JsonArray -> JsonArray(list.orEmpty().sorted().map(::JsonPrimitive))
                type == "string" -> JsonPrimitive(text)
                else -> value
            }
        return JsonObject(mapOf("value" to normalized, "options" to JsonPrimitive(options)))
    }

    private fun comparable(other: DiagnosedCondition) = field == other.field && options == other.options && type == other.type

    /** Whether every transaction this condition matches is also matched by [other]. */
    fun implies(other: DiagnosedCondition): Boolean {
        if (!comparable(other)) return false
        if (canonical == other.canonical) return true
        val inner = ConditionRange.of(this)
        val outer = ConditionRange.of(other)
        return if (inner != null && outer != null) outer.contains(inner) else type !in RANGED && impliesByValue(other)
    }

    /** Whether no transaction can match both this condition and [other]. */
    fun contradicts(other: DiagnosedCondition): Boolean {
        if (!comparable(other)) return false
        val first = ConditionRange.of(this)
        val second = ConditionRange.of(other)
        if (first != null && second != null) return !first.overlaps(second)
        return type !in RANGED && (excludes(other) || other.excludes(this))
    }

    /** Whether [inner] is part of [outer], for text conditions only. */
    private fun textIn(
        inner: String?,
        outer: String?,
    ) = textual && inner.orEmpty() in outer.orEmpty()

    /** Whether [inner] is not part of [outer], for text conditions only. */
    private fun textNotIn(
        inner: String?,
        outer: String?,
    ) = textual && inner.orEmpty() !in outer.orEmpty()

    private fun impliesByValue(b: DiagnosedCondition): Boolean =
        when (op to b.op) {
            "is" to "isNot" -> text != b.text
            "is" to "oneOf" -> text in b.list.orEmpty()
            "is" to "notOneOf" -> text !in b.list.orEmpty()
            "is" to "contains" -> textIn(b.text, text)
            "is" to "doesNotContain" -> textNotIn(b.text, text)
            "oneOf" to "oneOf" -> b.list.orEmpty().containsAll(list.orEmpty())
            "oneOf" to "isNot" -> b.text !in list.orEmpty()
            "oneOf" to "notOneOf" -> list.orEmpty().none { it in b.list.orEmpty() }
            "contains" to "contains" -> textIn(b.text, text)
            "doesNotContain" to "doesNotContain" -> textIn(text, b.text)
            "notOneOf" to "notOneOf" -> list.orEmpty().containsAll(b.list.orEmpty())
            "notOneOf" to "isNot" -> b.text in list.orEmpty()
            else -> false
        }

    private fun excludes(b: DiagnosedCondition): Boolean =
        when (op to b.op) {
            "is" to "is" -> text != b.text
            "is" to "isNot" -> text == b.text
            "is" to "oneOf" -> text !in b.list.orEmpty()
            "is" to "notOneOf" -> text in b.list.orEmpty()
            "is" to "contains" -> textNotIn(b.text, text)
            "is" to "doesNotContain" -> textIn(b.text, text)
            "oneOf" to "oneOf" -> list.orEmpty().none { it in b.list.orEmpty() }
            "oneOf" to "notOneOf" -> b.list.orEmpty().containsAll(list.orEmpty())
            "contains" to "doesNotContain" -> textIn(b.text, text)
            else -> false
        }
}

/** The numbers or `yyyyMMdd` dates between [low] and [high], each end left out when open. */
internal class ConditionRange(
    private val low: Double,
    private val lowOpen: Boolean,
    private val high: Double,
    private val highOpen: Boolean,
) {
    fun overlaps(other: ConditionRange): Boolean {
        val start = maxOf(low, other.low)
        val end = minOf(high, other.high)
        val startOpen = (low == start && lowOpen) || (other.low == start && other.lowOpen)
        val endOpen = (high == end && highOpen) || (other.high == end && other.highOpen)
        return start < end || (start == end && !startOpen && !endOpen)
    }

    fun contains(inner: ConditionRange): Boolean {
        val lowOk = low < inner.low || (low == inner.low && (!lowOpen || inner.lowOpen))
        val highOk = high > inner.high || (high == inner.high && (!highOpen || inner.highOpen))
        return lowOk && highOk
    }

    companion object {
        /** The values a number or calendar-date [condition] allows, or null when it isn't a plain range. */
        fun of(condition: DiagnosedCondition): ConditionRange? {
            val at = { point(condition.type, condition.value) }
            return when (condition.op) {
                "isbetween" -> between(condition)
                "is" -> if (condition.type == "date") dateRange(condition.text) else at()?.let { ConditionRange(it, false, it, false) }
                "isapprox" -> if (condition.type == "number") at()?.let(::approximately) else null
                "gt", "gte", "lt", "lte" -> at()?.let { bound(condition.op, it) }
                else -> null
            }
        }

        private fun bound(
            op: String,
            at: Double,
        ): ConditionRange {
            val inf = Double.POSITIVE_INFINITY
            return when (op) {
                "gt" -> ConditionRange(at, true, inf, true)
                "gte" -> ConditionRange(at, false, inf, true)
                "lt" -> ConditionRange(-inf, true, at, true)
                else -> ConditionRange(-inf, true, at, false)
            }
        }

        private fun between(condition: DiagnosedCondition): ConditionRange? {
            val bounds = condition.value as? JsonObject
            val x = point(condition.type, bounds?.get("num1"))
            val y = point(condition.type, bounds?.get("num2"))
            return if (x != null && y != null) ConditionRange(minOf(x, y), false, maxOf(x, y), false) else null
        }

        private fun approximately(amount: Double): ConditionRange {
            val tolerance = jsMathRound(abs(amount) * APPROX_SHARE)
            return ConditionRange(amount - tolerance, false, amount + tolerance, false)
        }

        private fun point(
            type: String,
            value: JsonElement?,
        ): Double? {
            val primitive = value as? JsonPrimitive ?: return null
            return when (type) {
                "number" -> primitive.contentOrNull?.toDoubleOrNull()
                "date" -> primitive.contentOrNull?.takeIf { it.length == ISO_DATE_LENGTH }?.let { ActualDates.toInt(it).toDouble() }
                else -> null
            }
        }

        private fun dateRange(text: String?): ConditionRange? =
            when (text?.length) {
                ISO_DATE_LENGTH -> ActualDates.toInt(text).toDouble().let { ConditionRange(it, false, it, false) }
                ISO_MONTH_LENGTH -> days(text, text)
                YEAR_LENGTH -> days("$text-01", "$text-12")
                else -> null
            }

        /** Every day from the first of [firstMonth] to day 31 of [lastMonth], both `YYYY-MM`. */
        private fun days(
            firstMonth: String,
            lastMonth: String,
        ) = ConditionRange(ActualMonths.firstDay(firstMonth).toDouble(), false, ActualMonths.lastDay(lastMonth).toDouble(), false)
    }
}

internal fun String.lowercaseIf(condition: Boolean) = if (condition) lowercase() else this
