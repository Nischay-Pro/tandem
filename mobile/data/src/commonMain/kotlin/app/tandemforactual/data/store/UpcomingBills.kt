package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.calendar.CivilCalendar

/**
 * The last day of the upcoming bills window that starts on [todayIso]: the day before the same date next month, or
 * next month's last day when that month is too short to have the date.
 */
fun upcomingBillsThrough(todayIso: String): String {
    val year = todayIso.take(CivilCalendar.YEAR_TEXT_LENGTH).toInt()
    val month = todayIso.substring(CivilCalendar.YEAR_TEXT_LENGTH + 1, CivilCalendar.MONTH_TEXT_LENGTH).toInt()
    val day = todayIso.substring(CivilCalendar.MONTH_TEXT_LENGTH + 1).toInt()
    val nextYear = if (month == CivilCalendar.MONTHS_PER_YEAR) year + 1 else year
    val nextMonth = month % CivilCalendar.MONTHS_PER_YEAR + 1
    val lastDay = CivilCalendar.daysInMonth(nextYear, nextMonth)
    val sameDate = ActualDates.fromInt(CivilCalendar.dateInt(nextYear, nextMonth, minOf(day, lastDay)))
    return if (day > lastDay) sameDate else ActualDates.addDays(sameDate, -1)
}

/** The bills every surface shows: open schedules taking money out, due from [todayIso] through [upcomingBillsThrough]. */
suspend fun upcomingBills(
    repository: LocalBudgetRepository,
    budgetId: String,
    todayIso: String,
): List<DueSchedule> = dueBills(repository, budgetId, todayIso, upcomingBillsThrough(todayIso))
