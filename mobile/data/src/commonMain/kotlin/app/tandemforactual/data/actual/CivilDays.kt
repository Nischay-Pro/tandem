package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar

private const val DAYS_FROM_YEAR_ZERO_TO_1970 = 719_468L
private const val YEARS_PER_ERA = 400L
private const val DAYS_PER_ERA = 146_097L
private const val DAYS_PER_YEAR = 365L
private const val YEARS_PER_LEAP = 4L
private const val YEARS_PER_CENTURY = 100L
private const val DAYS_PER_FOUR_YEARS = 1460L
private const val DAYS_PER_CENTURY = 36_524L
private const val LAST_DAY_OF_ERA = 146_096L
private const val MARCH = 3L
private const val MONTHS_FROM_MARCH_TO_JANUARY = 10L
private const val MONTHS_PER_YEAR = 12L
private const val DAYS_PER_FIVE_MONTHS = 153L
private const val FIVE_MONTHS = 5L

internal fun daysInMonth(
    year: Long,
    month: Long,
): Long = CivilCalendar.daysInMonth(year.toInt(), month.toInt()).toLong()

/** Howard Hinnant's `days_from_civil`: days since 1970-01-01, counting years from March so leap days come last. */
internal fun daysFromCivil(
    year: Long,
    month: Long,
    day: Long,
): Long {
    val y = if (month < MARCH) year - 1 else year
    val era = y.floorDiv(YEARS_PER_ERA)
    val yoe = y - era * YEARS_PER_ERA
    val monthFromMarch = if (month >= MARCH) month - MARCH else month + MONTHS_PER_YEAR - MARCH
    val doy = (DAYS_PER_FIVE_MONTHS * monthFromMarch + 2) / FIVE_MONTHS + day - 1
    val doe = yoe * DAYS_PER_YEAR + yoe / YEARS_PER_LEAP - yoe / YEARS_PER_CENTURY + doy
    return era * DAYS_PER_ERA + doe - DAYS_FROM_YEAR_ZERO_TO_1970
}

/** Howard Hinnant's `civil_from_days`: the year, month and day [days] after 1970-01-01. */
internal fun civilFromDays(days: Long): Triple<Long, Long, Long> {
    val z = days + DAYS_FROM_YEAR_ZERO_TO_1970
    val era = z.floorDiv(DAYS_PER_ERA)
    val doe = z - era * DAYS_PER_ERA
    val yoe = (doe - doe / DAYS_PER_FOUR_YEARS + doe / DAYS_PER_CENTURY - doe / LAST_DAY_OF_ERA) / DAYS_PER_YEAR
    val doy = doe - (DAYS_PER_YEAR * yoe + yoe / YEARS_PER_LEAP - yoe / YEARS_PER_CENTURY)
    val mp = (FIVE_MONTHS * doy + 2) / DAYS_PER_FIVE_MONTHS
    val day = doy - (DAYS_PER_FIVE_MONTHS * mp + 2) / FIVE_MONTHS + 1
    val month = if (mp < MONTHS_FROM_MARCH_TO_JANUARY) mp + MARCH else mp + MARCH - MONTHS_PER_YEAR
    val year = yoe + era * YEARS_PER_ERA
    return Triple(if (month < MARCH) year + 1 else year, month, day)
}
