package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.calendar.CivilCalendar
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Report filter conditions on amounts, dates and yes-or-no fields. */
internal object ReportValueConditions {
    /** How far from the amount `isapprox` still matches, as a share of it. */
    private const val APPROX_AMOUNT_SHARE = 0.075

    /** How many days either side of the date `isapprox` still matches. */
    private const val APPROX_DAYS = 2
    private val RECURRING_OPS = setOf("is", "isapprox")
    private val COMPARE: Map<String, (Int) -> Boolean> =
        mapOf("is" to { it == 0 }, "gt" to { it > 0 }, "gte" to { it >= 0 }, "lt" to { it < 0 }, "lte" to { it <= 0 })

    private enum class AmountSide { OUTFLOW, INFLOW, ANY }

    private enum class DateKind { DATE, MONTH, YEAR }

    fun number(
        op: String,
        value: JsonElement,
        options: JsonObject?,
    ): ReportMatch? {
        val side = amountSide(options)
        return if (op == "isbetween") {
            (value as? JsonObject)?.let { amountBetween(it, side) }
        } else {
            (value as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.let { amountTest(op, it, side) }
        }
    }

    private fun amountSide(options: JsonObject?): AmountSide {
        val outflow = (options?.get("outflow") as? JsonPrimitive)?.booleanOrNull == true
        val inflow = (options?.get("inflow") as? JsonPrimitive)?.booleanOrNull == true
        return when {
            outflow -> AmountSide.OUTFLOW
            inflow -> AmountSide.INFLOW
            else -> AmountSide.ANY
        }
    }

    private fun amountBetween(
        range: JsonObject,
        side: AmountSide,
    ): ReportMatch? {
        val first = range.number("num1") ?: return null
        val second = range.number("num2") ?: return null
        val (low, high) = listOf(first, second).sorted()
        return when (side) {
            AmountSide.OUTFLOW -> { t -> t.amount <= 0 && -t.amount >= low && -t.amount <= high }
            AmountSide.INFLOW -> { t -> t.amount >= 0 && t.amount >= low && t.amount <= high }
            AmountSide.ANY -> { t -> t.amount >= low && t.amount <= high }
        }
    }

    private fun amountTest(
        op: String,
        number: Double,
        side: AmountSide,
    ): ReportMatch {
        val test: (Double) -> Boolean =
            if (op == "isapprox") {
                val threshold = jsMathRound(abs(number) * APPROX_AMOUNT_SHARE)
                ({ it >= number - threshold && it <= number + threshold })
            } else {
                val compare = COMPARE.getValue(op)
                ({ compare(it.compareTo(number)) })
            }
        return when (side) {
            AmountSide.OUTFLOW -> { t -> t.amount < 0 && test(-t.amount.toDouble()) }
            AmountSide.INFLOW -> { t -> t.amount > 0 && test(t.amount.toDouble()) }
            AmountSide.ANY -> { t -> test(t.amount.toDouble()) }
        }
    }

    fun date(
        op: String,
        value: JsonElement,
    ): ReportMatch? {
        if (op == "isbetween") return (value as? JsonObject)?.let(::dateBetween)
        if (value is JsonObject && op in RECURRING_OPS && value["frequency"] != null) {
            throw UnsupportedFormulaException("recurring dates")
        }
        val text = (value as? JsonPrimitive)?.contentOrNull
        val kind = text?.let(::dateKind)
        return when {
            text == null || kind == null -> null

            op == "is" -> if (kind == DateKind.DATE) ({ t -> t.date == text }) else ({ t -> t.date.startsWith("$text-") })

            kind != DateKind.DATE -> null

            op == "isapprox" -> { t ->
                t.date >= ActualDates.addDays(text, -APPROX_DAYS) && t.date <= ActualDates.addDays(text, APPROX_DAYS)
            }

            else -> { t -> COMPARE.getValue(op)(t.date.compareTo(text)) }
        }
    }

    private fun dateBetween(range: JsonObject): ReportMatch? {
        val first = range.field("num1")?.takeIf(ReportConditions::isDate) ?: return null
        val second = range.field("num2")?.takeIf(ReportConditions::isDate) ?: return null
        val (low, high) = listOf(first, second).sorted()
        return { t -> t.date >= low && t.date <= high }
    }

    private fun dateKind(text: String): DateKind? =
        when {
            text.length == CivilCalendar.DATE_TEXT_LENGTH && ReportConditions.isDate(text) -> DateKind.DATE
            text.length == CivilCalendar.MONTH_TEXT_LENGTH && ReportConditions.isDate("$text-01") -> DateKind.MONTH
            text.length == CivilCalendar.YEAR_TEXT_LENGTH && ReportConditions.isDate("$text-01-01") -> DateKind.YEAR
            else -> null
        }

    fun boolean(
        field: String,
        value: JsonElement,
    ): ReportMatch? {
        val wanted = (value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null
        return { t ->
            wanted ==
                when (field) {
                    "cleared" -> t.cleared
                    "reconciled" -> t.reconciled
                    "transfer" -> t.transfer
                    else -> t.parent
                }
        }
    }

    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}
