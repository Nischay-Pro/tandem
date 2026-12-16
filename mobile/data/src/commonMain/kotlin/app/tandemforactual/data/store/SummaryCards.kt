package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTimeFrame
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.SLIDING_WINDOW
import app.tandemforactual.data.formula.UnsupportedFormulaException
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.planning.WHOLE_BASIS_POINTS
import app.tandemforactual.data.planning.WHOLE_PERCENT
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A summary card worked out: the months its title covers and its number. [value] is in minor units, or a percentage for
 * [SummaryKind.PERCENTAGE]; it's null when the card uses a filter or type Tandem can't apply, and not finite when there's
 * nothing to divide by. [missingRates] are the currencies whose amounts are left out for want of a rate.
 */
data class SummaryCard(
    val meta: SummaryCardMeta,
    val startMonth: String,
    val endMonth: String,
    val value: Double?,
    val missingRates: Set<String>,
)

/** Each account's currency, where it isn't the budget's, and the counting module's converter for adding them up. */
data class SummaryCurrencies(
    val currency: CountingCurrency,
    val accountCurrencies: Map<String, String>,
)

/** A summary card over this budget, with Actual's summary card time range, filters and averages. */
fun summaryCard(
    meta: SummaryCardMeta,
    budget: FormulaBudget,
    currencies: SummaryCurrencies,
): SummaryCard {
    val (start, end) = summaryMonths(meta.timeFrame, budget)
    val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val first = "$start-01"
    val last = if (end == month) budget.today else ActualDates.addDays("${ActualMonths.add(end, 1)}-01", -1)
    val totals = SummaryTotals(budget, currencies, first, last)
    val value =
        try {
            meta.kind?.let { kind -> if (first > last) Double.NaN else totals.value(kind, meta) }
        } catch (_: UnsupportedFormulaException) {
            null
        }
    return SummaryCard(meta, start, end, value, totals.missingRates)
}

/** The first and last month a card covers: Actual's report time range with the summary card's defaults filled in. */
private fun summaryMonths(
    frame: JsonObject,
    budget: FormulaBudget,
): Pair<String, String> {
    val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val start = frame.field("start") ?: "$month-01"
    val end = frame.field("end") ?: budget.today
    val bounds = mapOf("start" to JsonPrimitive(start), "end" to JsonPrimitive(end))
    val range =
        when (val mode = frame.field("mode") ?: FULL_MODE) {
            FULL_MODE -> start to maxOf(month, budget.transactions.maxOfOrNull { it.date }.orEmpty())
            SLIDING_WINDOW -> ReportTimeFrame(budget.today).range(JsonObject(bounds))
            else -> ReportTimeFrame(budget.today).range(JsonObject(bounds + ("mode" to JsonPrimitive(mode))))
        }
    return range.first.take(CivilCalendar.MONTH_TEXT_LENGTH) to range.second.take(CivilCalendar.MONTH_TEXT_LENGTH)
}

private class SummaryTotals(
    private val budget: FormulaBudget,
    private val currencies: SummaryCurrencies,
    private val first: String,
    private val last: String,
) {
    val missingRates = LinkedHashSet<String>()

    fun value(
        kind: SummaryKind,
        meta: SummaryCardMeta,
    ): Double {
        val rows = matching(meta.conditions, meta.conditionsOp, allTime = false)
        val total = total(rows).toDouble()
        return when (kind) {
            SummaryKind.SUM -> total
            SummaryKind.AVERAGE_PER_TRANSACTION -> if (rows.isEmpty()) 0.0 else total / rows.size
            SummaryKind.AVERAGE_PER_MONTH -> if (rows.isEmpty()) 0.0 else total / monthsCovered()
            SummaryKind.AVERAGE_PER_YEAR -> if (rows.isEmpty()) 0.0 else total / (daysCovered() / CivilCalendar.AVERAGE_DAYS_PER_YEAR)
            SummaryKind.PERCENTAGE -> percentage(total, meta)
        }
    }

    private fun percentage(
        dividend: Double,
        meta: SummaryCardMeta,
    ): Double {
        val divisor = total(matching(meta.divisorConditions, meta.divisorConditionsOp, meta.divisorAllTime)).toDouble()
        return jsMathRound(dividend / divisor * WHOLE_BASIS_POINTS) / WHOLE_PERCENT
    }

    private fun matching(
        conditions: JsonArray,
        op: String?,
        allTime: Boolean,
    ): List<ReportTransaction> {
        val match = ReportConditions.matcher(conditions, op)
        return budget.transactions.filter { (allTime || (it.date >= first && it.date <= last)) && match(it) }
    }

    /** The rows added up by the counting module's converter, each at its own date's rate. */
    private fun total(rows: List<ReportTransaction>): Long =
        rows.groupBy { it.date }.entries.sumOf { (date, day) ->
            val money = currencies.currency.total(day.map { it.amount to it.account?.let(currencies.accountCurrencies::get) }, date)
            missingRates += money.unconverted.keys
            money.totalMinor
        }

    /** Whole months before the last one, plus the share of the last month that has passed, as Actual counts them. */
    private fun monthsCovered(): Double {
        val lastMonth = last.take(CivilCalendar.MONTH_TEXT_LENGTH)
        val before = ActualMonths.rangeInclusive(first.take(CivilCalendar.MONTH_TEXT_LENGTH), lastMonth).size - 1
        val (year, monthNumber, day) = last.split('-').map(String::toInt)
        return before + day.toDouble() / CivilCalendar.daysInMonth(year, monthNumber)
    }

    private fun daysCovered(): Double = (dayNumber(last) - dayNumber(first) + 1).toDouble()

    private fun dayNumber(date: String): Long = ActualDates.dayNumber(ActualDates.toInt(date))
}

private const val FULL_MODE = "full"
