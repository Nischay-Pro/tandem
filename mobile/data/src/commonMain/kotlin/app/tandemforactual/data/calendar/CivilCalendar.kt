package app.tandemforactual.data.calendar

/** Month lengths, leap years and date text in the proleptic Gregorian calendar. */
internal object CivilCalendar {
    const val MONTHS_PER_YEAR = 12

    /** Length of a `yyyy` year. */
    const val YEAR_TEXT_LENGTH = 4

    /** Length of a `yyyy-MM` month. */
    const val MONTH_TEXT_LENGTH = 7

    /** Length of a `yyyy-MM-dd` date. */
    const val DATE_TEXT_LENGTH = 10

    private const val FEBRUARY = 2
    private const val APRIL = 4
    private const val JUNE = 6
    private const val SEPTEMBER = 9
    private const val NOVEMBER = 11
    private const val FEBRUARY_DAYS = 28
    private const val LEAP_FEBRUARY_DAYS = 29
    private const val SHORT_MONTH_DAYS = 30
    private const val LONG_MONTH_DAYS = 31
    private const val LEAP_YEAR_EVERY = 4
    private const val CENTURY_YEARS = 100
    private const val LEAP_CENTURY_EVERY = 400
    private const val DATE_INT_YEAR = 10_000L
    private const val DATE_INT_MONTH = 100L

    fun isLeapYear(year: Int): Boolean = year % LEAP_YEAR_EVERY == 0 && (year % CENTURY_YEARS != 0 || year % LEAP_CENTURY_EVERY == 0)

    fun daysInMonth(
        year: Int,
        month: Int,
    ): Int =
        when (month) {
            FEBRUARY -> if (isLeapYear(year)) LEAP_FEBRUARY_DAYS else FEBRUARY_DAYS
            APRIL, JUNE, SEPTEMBER, NOVEMBER -> SHORT_MONTH_DAYS
            else -> LONG_MONTH_DAYS
        }

    /** Whether [day] of [month] in [year] is a real calendar day. */
    fun isDate(
        year: Int,
        month: Int,
        day: Int,
    ): Boolean = month in 1..MONTHS_PER_YEAR && day in 1..daysInMonth(year, month)

    /** The date as Actual's `yyyyMMdd` integer. */
    fun dateInt(
        year: Int,
        month: Int,
        day: Int,
    ): Long = year * DATE_INT_YEAR + month * DATE_INT_MONTH + day
}
