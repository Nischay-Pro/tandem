package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.flow.SPEND_WINDOW
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportMatch
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.UnsupportedFormulaException

/** Which way an Age of Money card's line last moved: by more than two days either way, or not. */
enum class AgeOfMoneyTrend {
    UP,
    DOWN,
    STABLE,
}

/** One point on an Age of Money card's line: its period (`yyyy-MM` for months, else the period's first day) and age in days. */
data class AgeOfMoneyCardPoint(
    val period: String,
    val days: Int,
)

/**
 * An Age of Money card worked out as Actual's card does. [points] is null when the card uses a filter Tandem can't apply.
 * [days] is null when nothing in the card's months was paid from recorded income. [incomplete] is true when some spending
 * had no income left to come from. [missingRates] are the currencies whose amounts are left out for want of a rate.
 */
data class AgeOfMoneyCardData(
    val startMonth: String,
    val endMonth: String,
    val granularity: AgeOfMoneyGranularity,
    val points: List<AgeOfMoneyCardPoint>?,
    val days: Int?,
    val trend: AgeOfMoneyTrend,
    val incomplete: Boolean,
    val missingRates: Set<String>,
)

/**
 * An Age of Money card over this budget. Money in fills buckets oldest first and each payment takes from the oldest
 * bucket left; its age is the days since the last bucket it took from. The value is the average age of the last 10
 * payments, rounded, and each point on the line is that average up to the end of its period.
 */
fun ageOfMoneyCard(
    meta: DashboardReportMeta,
    budget: FormulaBudget,
    currencies: SummaryCurrencies,
): AgeOfMoneyCardData {
    val (start, end) = dashboardMonths(meta.timeFrame, budget, lastMonthsTimeFrame(budget))
    val match: ReportMatch =
        try {
            ReportConditions.matcher(meta.conditions, meta.conditionsOp)
        } catch (_: UnsupportedFormulaException) {
            return AgeOfMoneyCardData(start, end, meta.granularity, null, null, AgeOfMoneyTrend.STABLE, false, emptySet())
        }
    val transfers = AgeOfMoneyTransfers(budget, meta)
    val last = minOf(lastDayOfMonth(end), budget.today)
    val missingRates = LinkedHashSet<String>()
    val flows =
        budget.transactions
            .filter { it.date <= last && it.amount != 0L && it.accountOffBudget != true }
            .filter { match(it) && transfers.counts(it) }
            .mapNotNull { row ->
                val currency = row.account?.let(currencies.accountCurrencies::get)
                val amount = currencies.currency.convert(row.amount, currency, row.date)
                if (amount == null) missingRates += currency.orEmpty()
                amount?.let { AgeFlow(row.date, it) }
            }
    val spent = spentAges(flows.filter { it.amount > 0L }, flows.filter { it.amount < 0L })
    val shown = spent.ages.filter { it.date >= "$start-01" }
    val points = agePoints(shown, start, end, meta.granularity, budget.today)
    return AgeOfMoneyCardData(
        start,
        end,
        meta.granularity,
        points,
        shown.takeIf { it.isNotEmpty() }?.let { ages -> averageAge(ages.map { it.days }) },
        ageTrend(points),
        spent.incomplete,
        missingRates,
    )
}

private class AgeFlow(
    val date: String,
    val amount: Long,
)

private class SpentAge(
    val date: String,
    val days: Int,
)

private class SpentAges(
    val ages: List<SpentAge>,
    val incomplete: Boolean,
)

private class AgeBucket(
    val day: Long,
    var left: Long,
)

private fun spentAges(
    income: List<AgeFlow>,
    expenses: List<AgeFlow>,
): SpentAges {
    val buckets = income.sortedBy { it.date }.map { AgeBucket(dayNumber(it.date), it.amount) }
    var index = 0
    var incomplete = false
    val ages = mutableListOf<SpentAge>()
    expenses.sortedBy { it.date }.forEach { expense ->
        var owed = -expense.amount
        var from: Long? = null
        while (owed > 0L && index < buckets.size) {
            val bucket = buckets[index]
            val taken = minOf(bucket.left, owed)
            bucket.left -= taken
            owed -= taken
            from = bucket.day
            if (bucket.left == 0L) index++
        }
        incomplete = incomplete || owed > 0L
        from?.let { ages += SpentAge(expense.date, maxOf(0L, dayNumber(expense.date) - it).toInt()) }
    }
    return SpentAges(ages, incomplete)
}

private fun agePoints(
    ages: List<SpentAge>,
    start: String,
    end: String,
    granularity: AgeOfMoneyGranularity,
    today: String,
): List<AgeOfMoneyCardPoint> {
    val monthEnd = lastDayOfMonth(end)
    val last = if (granularity == AgeOfMoneyGranularity.MONTHLY) monthEnd else minOf(monthEnd, today)
    val byPeriod = ages.groupBy({ periodOf(it.date, granularity) }, { it.days })
    val sofar = mutableListOf<Int>()
    return periods("$start-01", last, granularity).mapNotNull { period ->
        sofar += byPeriod[period].orEmpty()
        sofar.takeIf { it.isNotEmpty() }?.let { AgeOfMoneyCardPoint(period, averageAge(it)) }
    }
}

private fun periods(
    first: String,
    last: String,
    granularity: AgeOfMoneyGranularity,
): List<String> =
    when (granularity) {
        AgeOfMoneyGranularity.MONTHLY -> {
            ActualMonths.rangeInclusive(first.take(CivilCalendar.MONTH_TEXT_LENGTH), last.take(CivilCalendar.MONTH_TEXT_LENGTH))
        }

        AgeOfMoneyGranularity.WEEKLY -> {
            generateSequence(mondayOf(first)) { ActualDates.addDays(it, CivilCalendar.DAYS_PER_WEEK) }.takeWhile { it <= last }.toList()
        }

        AgeOfMoneyGranularity.DAILY -> {
            generateSequence(first) { ActualDates.addDays(it, 1) }.takeWhile { it <= last }.toList()
        }
    }

private fun periodOf(
    date: String,
    granularity: AgeOfMoneyGranularity,
): String =
    when (granularity) {
        AgeOfMoneyGranularity.MONTHLY -> date.take(CivilCalendar.MONTH_TEXT_LENGTH)
        AgeOfMoneyGranularity.WEEKLY -> mondayOf(date)
        AgeOfMoneyGranularity.DAILY -> date
    }

private fun averageAge(ages: List<Int>): Int = ages.takeLast(SPEND_WINDOW).let { jsMathRound(it.sum().toDouble() / it.size).toInt() }

private fun ageTrend(points: List<AgeOfMoneyCardPoint>): AgeOfMoneyTrend {
    if (points.size < 2) return AgeOfMoneyTrend.STABLE
    val change = points.last().days - points[points.lastIndex - 1].days
    return when {
        change > STABLE_DAYS -> AgeOfMoneyTrend.UP
        change < -STABLE_DAYS -> AgeOfMoneyTrend.DOWN
        else -> AgeOfMoneyTrend.STABLE
    }
}

/** The Monday on or before [date], as Actual's weekly periods start. */
private fun mondayOf(date: String): String =
    ActualDates.addDays(date, -(dayNumber(date) + EPOCH_DAYS_AFTER_MONDAY).mod(CivilCalendar.DAYS_PER_WEEK))

private fun dayNumber(date: String): Long = ActualDates.dayNumber(ActualDates.toInt(date))

/** 1970-01-01, day zero, was a Thursday: three days after a Monday. */
private const val EPOCH_DAYS_AFTER_MONDAY = 3

/** The line counts as steady while it moves by this many days or fewer. */
private const val STABLE_DAYS = 2
