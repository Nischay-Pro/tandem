package app.tandemforactual.data.actual

/** A rule condition's parsed value, as Actual's `rules/condition.ts` reads it. */
internal sealed class RuleValue {
    data class Literal(
        val value: Any?,
    ) : RuleValue()

    data class Number(
        val value: Double,
    ) : RuleValue()

    data class Between(
        val low: Double,
        val high: Double,
    ) : RuleValue()

    data class DateBetween(
        val low: String,
        val high: String,
    ) : RuleValue()

    data class Date(
        val kind: String,
        val date: String,
    ) : RuleValue()

    data class Recur(
        val config: RecurConfig,
    ) : RuleValue()
}

/** Actual's `isapprox` matches a date this many days either way, and an amount within this share of it. */
private const val APPROX_DAYS = 2L
private const val APPROX_SHARE = 0.075
private const val ISO_MONTH_LENGTH = 7
private const val YEAR_LENGTH = 4

private fun num(any: Any?) = (any as? Number)?.toDouble()

internal fun RuleValue.isBetween(field: Any?): Boolean {
    if (this is RuleValue.DateBetween) {
        val day = field as? String ?: return false
        return day >= minOf(low, high) && day <= maxOf(low, high)
    }
    val between = this as RuleValue.Between
    val n = num(field) ?: return false
    return n >= minOf(between.low, between.high) && n <= maxOf(between.low, between.high)
}

internal fun RuleValue.isMatch(
    op: String,
    field: Any?,
): Boolean =
    when (this) {
        is RuleValue.Recur -> recurMatches(op == "isapprox", field)
        is RuleValue.Date -> dateMatches(op == "isapprox", field)
        is RuleValue.Number -> numberMatches(op == "isapprox", field)
        else -> field == (this as RuleValue.Literal).value
    }

private fun RuleValue.Recur.recurMatches(
    approximately: Boolean,
    field: Any?,
): Boolean {
    val day = (field as? String)?.let(Day::parse) ?: return false
    val slack = if (approximately) APPROX_DAYS else 0L
    return ActualRecurrence.occursBetween(config, day.plus(-slack), day.plus(slack))
}

private fun RuleValue.Date.dateMatches(
    approximately: Boolean,
    field: Any?,
): Boolean {
    val day = field as? String ?: return false
    if (approximately) {
        val center = Day.parse(date)
        return day >= center.plus(-APPROX_DAYS).toString() && day <= center.plus(APPROX_DAYS).toString()
    }
    return when (kind) {
        "date" -> day == date
        "month" -> day.take(ISO_MONTH_LENGTH) == date
        else -> day.take(YEAR_LENGTH) == date
    }
}

private fun RuleValue.Number.numberMatches(
    approximately: Boolean,
    field: Any?,
): Boolean {
    val n = num(field) ?: return false
    if (!approximately) return n == value
    val threshold = jsMathRound(kotlin.math.abs(value) * APPROX_SHARE)
    return n >= value - threshold && n <= value + threshold
}

internal fun RuleValue.compareWith(
    op: String,
    field: Any?,
): Boolean {
    if (field == null) return false
    val comparison =
        when (this) {
            is RuleValue.Date -> (field as String).compareTo(date)
            else -> num(field)?.compareTo((this as RuleValue.Number).value) ?: return false
        }
    return when (op) {
        "gt" -> comparison > 0
        "gte" -> comparison >= 0
        "lt" -> comparison < 0
        else -> comparison <= 0
    }
}
