package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.DATE_PARTS
import app.tandemforactual.ui.core.DAYS_PER_COMMON_YEAR
import app.tandemforactual.ui.core.DAYS_PER_ERA
import app.tandemforactual.ui.core.LEAP_CENTURY_EVERY
import app.tandemforactual.ui.core.LEAP_YEAR_EVERY
import app.tandemforactual.ui.core.MAX_DAYS_PER_MONTH
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.YEARS_PER_CENTURY
import app.tandemforactual.ui.core.YEAR_LENGTH

private const val FEBRUARY = 2
private const val APRIL = 4
private const val JUNE = 6
private const val SEPTEMBER = 9
private const val NOVEMBER = 11
private const val FEBRUARY_DAYS = 28
private const val LEAP_FEBRUARY_DAYS = 29
private const val SHORT_MONTH_DAYS = 30

internal fun parseIsoDate(value: String): Triple<Int, Int, Int>? {
    val parts = value.split('-')
    if (parts.size != DATE_PARTS) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    return Triple(year, month, day).takeIf { year > 0 && month in 1..MONTHS_PER_YEAR && day in 1..daysInMonth(year, month) }
}

/** The calendar day before an ISO date, or null when [value] isn't one. */
internal fun previousIsoDate(value: String): String? {
    val (year, month, day) = parseIsoDate(value) ?: return null
    return when {
        day > 1 -> transactionIsoDate(year, month, day - 1)
        month > 1 -> transactionIsoDate(year, month - 1, daysInMonth(year, month - 1))
        year > 1 -> transactionIsoDate(year - 1, MONTHS_PER_YEAR, MAX_DAYS_PER_MONTH)
        else -> null
    }
}

/** The calendar day after an ISO date, or null when [value] isn't one. */
internal fun nextIsoDate(value: String): String? {
    val (year, month, day) = parseIsoDate(value) ?: return null
    return when {
        day < daysInMonth(year, month) -> transactionIsoDate(year, month, day + 1)
        month < MONTHS_PER_YEAR -> transactionIsoDate(year, month + 1, 1)
        else -> transactionIsoDate(year + 1, 1, 1)
    }
}

internal fun daysInMonth(
    year: Int,
    month: Int,
): Int =
    when (month) {
        FEBRUARY -> if (isLeapYear(year)) LEAP_FEBRUARY_DAYS else FEBRUARY_DAYS
        APRIL, JUNE, SEPTEMBER, NOVEMBER -> SHORT_MONTH_DAYS
        else -> MAX_DAYS_PER_MONTH
    }

/** Days since 0000-03-01 in the proleptic Gregorian calendar. */
internal fun civilDayNumber(
    year: Int,
    month: Int,
    day: Int,
): Long {
    val adjustedYear = if (month <= FEBRUARY) year - 1 else year
    val era = (if (adjustedYear >= 0) adjustedYear else adjustedYear - (LEAP_CENTURY_EVERY - 1)) / LEAP_CENTURY_EVERY
    val yearOfEra = adjustedYear - era * LEAP_CENTURY_EVERY
    val dayOfYear = (153 * (month + (if (month > FEBRUARY) -3 else 9)) + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * DAYS_PER_COMMON_YEAR + yearOfEra / LEAP_YEAR_EVERY - yearOfEra / YEARS_PER_CENTURY + dayOfYear
    return era.toLong() * DAYS_PER_ERA + dayOfEra
}

private fun isLeapYear(year: Int): Boolean =
    year % LEAP_YEAR_EVERY == 0 && (year % YEARS_PER_CENTURY != 0 || year % LEAP_CENTURY_EVERY == 0)

internal fun transactionIsoDate(
    year: Int,
    month: Int,
    day: Int,
): String = "${year.toString().padStart(YEAR_LENGTH, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

internal fun displayTransactionDate(value: String): String =
    parseIsoDate(value)?.let { (year, month, day) -> formatDate(CalendarDate(year, month, day)) } ?: value

internal fun monthIdOf(isoDate: String): String = isoDate.take(MONTH_LENGTH)

internal fun yearOf(isoDate: String): String = isoDate.take(YEAR_LENGTH)
