package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.SpendingInsights

/**
 * The months a budget question covers, oldest first and never past the current month. [months] are the periods whose
 * spending counts; [budgetMonths] are the Actual budget months their budgeted figures come from.
 */
sealed interface QuestionPeriod {
    val months: List<String>
    val budgetMonths: List<String>

    /** One period; the current one keeps Actual's current month, [budgetMonth], for its budgeted figures. */
    data class Month(
        val month: String,
        val current: Boolean,
        val budgetMonth: String = month,
    ) : QuestionPeriod {
        override val months = listOf(month)
        override val budgetMonths = listOf(budgetMonth)
    }

    /** The last few periods, paired in order with as many Actual months ending at the current one, as this month is. */
    data class Recent(
        override val months: List<String>,
        override val budgetMonths: List<String>,
    ) : QuestionPeriod

    /** A year's periods; when the period holding today began in another year, this year is that period alone. */
    data class Year(
        val year: Int,
        val current: Boolean,
        override val months: List<String>,
        override val budgetMonths: List<String> = months,
    ) : QuestionPeriod
}

/**
 * The period in a question: `this`, `last`, `YYYY-MM`, `last-N` (the N months ending this month), `year` (this year so
 * far), `last-year` or `YYYY`. Anything else, or a time still to come, means this month. This month is the period
 * holding [todayIso] under [monthStart]; `last` and `last-N` count back from it.
 */
fun questionPeriod(
    text: String?,
    todayIso: String,
    monthStart: MonthStart,
): QuestionPeriod {
    val current = todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val period = monthStart.monthOf(todayIso)
    val year = current.take(CivilCalendar.YEAR_TEXT_LENGTH).toInt()
    val words =
        text
            ?.trim()
            ?.lowercase()
            ?.replace(' ', '-')
            .orEmpty()
    val recent =
        RECENT
            .matchEntire(words)
            ?.groupValues
            ?.get(1)
            ?.toInt()
    return when {
        words == "last" -> QuestionPeriod.Month(SpendingInsights.shiftMonth(period, -1), current = false)
        MONTH.matches(words) && words < current -> QuestionPeriod.Month(words, current = false)
        recent != null && recent in 2..MAX_RECENT_MONTHS -> recentPeriod(period, current, recent)
        words == "year" || words == "this-year" -> yearPeriod(year, current, period)
        words == "last-year" -> yearPeriod(year - 1, current, period)
        YEAR.matches(words) && words.toInt() <= year -> yearPeriod(words.toInt(), current, period)
        else -> currentQuestionMonth(todayIso, monthStart)
    }
}

/** This month in a question: the period holding [todayIso] under [monthStart], with Actual's current month for its budget. */
fun currentQuestionMonth(
    todayIso: String,
    monthStart: MonthStart,
): QuestionPeriod.Month =
    QuestionPeriod.Month(monthStart.monthOf(todayIso), current = true, budgetMonth = todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH))

/** [period] itself when it is one month, otherwise its last month, which is this month unless it ended before it. */
fun lastQuestionMonth(
    period: QuestionPeriod,
    todayIso: String,
    monthStart: MonthStart,
): QuestionPeriod.Month {
    val current = currentQuestionMonth(todayIso, monthStart)
    val last = period.months.last()
    return when {
        period is QuestionPeriod.Month -> period
        last < current.month -> QuestionPeriod.Month(last, current = false)
        else -> current
    }
}

/** The [count] months just before [month], oldest first. */
fun monthsBefore(
    month: String,
    count: Int,
): List<String> = (count downTo 1).map { SpendingInsights.shiftMonth(month, -it) }

private fun recentPeriod(
    period: String,
    current: String,
    count: Int,
): QuestionPeriod.Recent = QuestionPeriod.Recent(monthsBefore(period, count - 1) + period, monthsBefore(current, count - 1) + current)

private fun yearPeriod(
    year: Int,
    current: String,
    period: String,
): QuestionPeriod.Year {
    val thisYear = year == current.take(CivilCalendar.YEAR_TEXT_LENGTH).toInt()
    val last = if (thisYear) current.substringAfter('-').toInt() else CivilCalendar.MONTHS_PER_YEAR
    val months = (1..last).map { "$year-${it.toString().padStart(2, '0')}" }
    return if (thisYear && !period.startsWith("$year-")) {
        QuestionPeriod.Year(year, current = true, listOf(period), budgetMonths = listOf(current))
    } else {
        QuestionPeriod.Year(year, thisYear, months)
    }
}

private val MONTH = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private val YEAR = Regex("^[0-9]{4}$")
private val RECENT = Regex("^last-([0-9]{1,2})(-months?)?$")
private const val MAX_RECENT_MONTHS = 24
