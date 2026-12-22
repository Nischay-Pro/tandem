package app.tandemforactual.data.counting

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.planning.IsoText
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.SpendingInsights

/** The days a flow is counted over, both ends included. [soFar] is true when the period isn't over and stops at today. */
data class CountingWindow(
    val from: String,
    val through: String,
    val soFar: Boolean,
) {
    fun contains(date: String): Boolean = IsoText.date(date).let { it >= from && it <= through }
}

/** [monthId]'s period under [monthStart], cut at [today] while it's still running; past periods are whole. */
fun countingWindow(
    monthId: String,
    monthStart: MonthStart,
    today: String,
): CountingWindow = countingRange(monthStart.startOf(monthId), periodEnd(monthId, monthStart), today)

/** The last day of [monthId]'s period under [monthStart]. */
fun periodEnd(
    monthId: String,
    monthStart: MonthStart,
): String = Day.parse(monthStart.startOf(SpendingInsights.shiftMonth(monthId, 1))).plus(-1L).toString()

/** Where today sits in its spending period: [day] counted from the period's first day as 1, of [length] days. */
data class SpendingDays(
    val day: Int,
    val length: Int,
) {
    /** The days left in the period, today included. */
    val left: Int get() = length - day + 1
}

/**
 * The spending days behind every per-day, days-left and pace figure: the current budget month counts the period holding
 * [today] under [monthStart], which for a custom start can end before or after the calendar month does.
 */
fun spendingDays(
    today: String,
    monthStart: MonthStart,
): SpendingDays {
    val period = monthStart.monthOf(today)
    val start = Day.parse(monthStart.startOf(period)).epoch
    val end = Day.parse(periodEnd(period, monthStart)).epoch
    return SpendingDays((Day.parse(today).epoch - start + 1).toInt(), (end - start + 1).toInt())
}

/** [spendingDays] for Actual's budget month [budgetMonthId], or null unless it is the current one, which alone has figures a day. */
fun spendingDaysIn(
    budgetMonthId: String,
    today: String,
    monthStart: MonthStart,
): SpendingDays? = if (budgetMonthId == IsoText.month(today)) spendingDays(today, monthStart) else null

/** The days left in [monthId]'s period seen from [today], today included; none once the period is over. */
fun daysToGo(
    monthId: String,
    monthStart: MonthStart,
    today: String,
): Int = (Day.parse(periodEnd(monthId, monthStart)).epoch - Day.parse(today).epoch + 1).coerceAtLeast(0L).toInt()

/** The days from [from] through [through], cut at [today] when it falls before [through]. */
fun countingRange(
    from: String,
    through: String,
    today: String,
): CountingWindow = if (today < through) CountingWindow(from, today, soFar = true) else CountingWindow(from, through, soFar = false)
