package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportMatch
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * One account's balance at the end of a forecast day, as Actual's forecast returns it, with the scheduled payments it
 * counted that day, each as the key the card counts it by.
 */
internal class ForecastDataPoint(
    val date: String,
    val account: String,
    val balance: Long,
    val scheduled: List<String>,
)

/**
 * The days a forecast runs over (`buildForecastDateContext`): every day from [startDate] to [endDate], with scheduled
 * payments from today on, or from [startDate] when the whole range is past.
 */
internal class ForecastWindow(
    val startDate: String,
    val endDate: String,
    today: String,
) {
    val days: List<String> = forecastDays(startDate, endDate)
    val firstScheduled = if (endDate < today) startDate else maxOf(startDate, today)
}

/** Every day from [first] to [last], both included. */
internal fun forecastDays(
    first: String,
    last: String,
): List<String> {
    val end = Day.parse(last)
    return generateSequence(Day.parse(first)) { it.plus(1) }.takeWhile { it <= end }.map(Day::toString).toList()
}

/**
 * `projectForecastData`: each account's balance each day, starting from its transactions before the forecast and adding
 * the transactions and the scheduled payments of each day. [transactions] are the ones the card's filters keep, and
 * [match] keeps the scheduled payments the same way.
 */
internal fun projectForecast(
    accounts: List<ForecastAccount>,
    transactions: List<ReportTransaction>,
    occurrences: List<ForecastOccurrence>,
    match: ReportMatch,
    window: ForecastWindow,
    keyByOccurrence: Boolean,
): List<ForecastDataPoint> {
    val ids = accounts.mapTo(HashSet()) { it.id }
    val scheduled =
        occurrences
            .filter {
                it.transaction.date in window.firstScheduled..window.endDate && it.transaction.account in ids &&
                    match(
                        it.transaction,
                    )
            }.groupBy { it.transaction.account.orEmpty() }
    val posted = transactions.groupBy { it.account.orEmpty() }
    return accounts
        .flatMap { account ->
            val rows = posted[account.id].orEmpty()
            val byDay = rows.filter { it.date in window.startDate..window.endDate }.groupBy({ it.date }, { it.amount })
            val payments = scheduled[account.id].orEmpty().groupBy { it.transaction.date }
            var running = rows.filter { it.date < window.startDate }.sumOf { it.amount }
            window.days.map { day ->
                val today = payments[day].orEmpty()
                running += byDay[day].orEmpty().sum() + today.sumOf { it.transaction.amount }
                val keys = today.map { "${if (keyByOccurrence) it.occurrenceDate else day}:${it.scheduleId}" }
                ForecastDataPoint(day, account.id, running, keys)
            }
        }.sortedBy { it.date }
}

/**
 * `projectTrackingBudgetForecast`: from [balance], each month of the forecast adds its budgeted income and takes away its
 * budgeted expenses, as the month's last day.
 */
internal fun trackingForecast(
    balance: Long,
    window: ForecastWindow,
    budget: FormulaBudget,
): List<ForecastDataPoint> {
    val records = budget.monthRecords.associateBy { it.field("month") }
    var running = balance
    return ActualMonths
        .rangeInclusive(window.startDate.take(CivilCalendar.MONTH_TEXT_LENGTH), window.endDate.take(CivilCalendar.MONTH_TEXT_LENGTH))
        .map { month ->
            val record = records[month]
            val income =
                (record?.get("categoryGroups") as? JsonArray)
                    .orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .filter { it.flag("is_income") == true }
                    .sumOf { it.minor("budgeted") }
            running += income - (record?.minor("totalBudgeted") ?: 0L)
            ForecastDataPoint(lastDayOfMonth(month), TRACKING_BUDGET_ACCOUNT, running, emptyList())
        }
}

private fun JsonObject.minor(key: String): Long = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong() ?: 0L

private const val TRACKING_BUDGET_ACCOUNT = "tracking-budget"
