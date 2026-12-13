package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.planning.SpendingInsights

/** The months a budget question covers, oldest first and never past the current month. */
sealed interface QuestionPeriod {
    val months: List<String>

    data class Month(
        val month: String,
        val current: Boolean,
    ) : QuestionPeriod {
        override val months = listOf(month)
    }

    data class Recent(
        override val months: List<String>,
    ) : QuestionPeriod

    data class Year(
        val year: Int,
        val current: Boolean,
        override val months: List<String>,
    ) : QuestionPeriod
}

/**
 * The period in a question: `this`, `last`, `YYYY-MM`, `last-N` (the N months ending this month), `year` (this year so
 * far), `last-year` or `YYYY`. Anything else, or a time still to come, means this month.
 */
fun questionPeriod(
    text: String?,
    todayIso: String,
): QuestionPeriod {
    val current = todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH)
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
        words == "last" -> QuestionPeriod.Month(SpendingInsights.shiftMonth(current, -1), current = false)
        MONTH.matches(words) && words < current -> QuestionPeriod.Month(words, current = false)
        recent != null && recent in 2..MAX_RECENT_MONTHS -> QuestionPeriod.Recent(monthsBefore(current, recent - 1) + current)
        words == "year" || words == "this-year" -> yearPeriod(year, current)
        words == "last-year" -> yearPeriod(year - 1, current)
        YEAR.matches(words) && words.toInt() <= year -> yearPeriod(words.toInt(), current)
        else -> QuestionPeriod.Month(current, current = true)
    }
}

/** The [count] months just before [month], oldest first. */
fun monthsBefore(
    month: String,
    count: Int,
): List<String> = (count downTo 1).map { SpendingInsights.shiftMonth(month, -it) }

private fun yearPeriod(
    year: Int,
    current: String,
): QuestionPeriod.Year {
    val thisYear = year == current.take(CivilCalendar.YEAR_TEXT_LENGTH).toInt()
    val last = if (thisYear) current.substringAfter('-').toInt() else CivilCalendar.MONTHS_PER_YEAR
    return QuestionPeriod.Year(year, thisYear, (1..last).map { "$year-${it.toString().padStart(2, '0')}" })
}

private val MONTH = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private val YEAR = Regex("^[0-9]{4}$")
private val RECENT = Regex("^last-([0-9]{1,2})(-months?)?$")
private const val MAX_RECENT_MONTHS = 24
