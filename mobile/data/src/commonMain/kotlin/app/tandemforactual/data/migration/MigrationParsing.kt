package app.tandemforactual.data.migration

internal const val ISO_DATE_LENGTH = 10
private const val ISO_FIRST_DASH = 4
private const val ISO_SECOND_DASH = 7
private const val SLASH_DATE_PARTS = 3
private const val MIN_DATE_YEAR = 1900
private const val MAX_DATE_YEAR = 2100
private const val MONTHS_PER_YEAR = 12
private const val FEBRUARY = 2
private const val DAYS_FEB_LEAP = 29
private const val DAYS_FEB = 28
private const val DAYS_SHORT_MONTH = 30
private const val DAYS_LONG_MONTH = 31
private const val LEAP_DIV_4 = 4
private const val LEAP_DIV_100 = 100
private const val LEAP_DIV_400 = 400
private val SHORT_MONTHS = setOf(4, 6, 9, 11)

internal fun parseMigrationDate(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.length == ISO_DATE_LENGTH && trimmed[ISO_FIRST_DASH] == '-' && trimmed[ISO_SECOND_DASH] == '-') {
        val y = trimmed.substring(0, ISO_FIRST_DASH)
        val m = trimmed.substring(ISO_FIRST_DASH + 1, ISO_SECOND_DASH)
        val d = trimmed.substring(ISO_SECOND_DASH + 1, ISO_DATE_LENGTH)
        return trimmed.takeIf { isValidDateParts(y, m, d) }
    }
    val parts = trimmed.split('/')
    if (isValidSlashParts(parts)) {
        val m = parts[0].padStart(2, '0')
        val d = parts[1].padStart(2, '0')
        val y = parts[2]
        if (isValidDateParts(y, m, d)) return "$y-$m-$d"
    }
    return null
}

private fun isValidSlashParts(parts: List<String>): Boolean =
    parts.size == SLASH_DATE_PARTS && parts[0].length in 1..2 && parts[1].length in 1..2 && parts[2].length == ISO_FIRST_DASH

private fun isValidDateParts(
    year: String,
    month: String,
    day: String,
): Boolean {
    if (!year.all(Char::isDigit) || !month.all(Char::isDigit) || !day.all(Char::isDigit)) return false
    val y = year.toIntOrNull() ?: return false
    val m = month.toIntOrNull() ?: return false
    val d = day.toIntOrNull() ?: return false
    if (y !in MIN_DATE_YEAR..MAX_DATE_YEAR || m !in 1..MONTHS_PER_YEAR) return false
    return d in 1..daysInMonth(y, m)
}

private fun daysInMonth(
    year: Int,
    month: Int,
): Int =
    when {
        month == FEBRUARY -> if (isLeapYear(year)) DAYS_FEB_LEAP else DAYS_FEB
        month in SHORT_MONTHS -> DAYS_SHORT_MONTH
        else -> DAYS_LONG_MONTH
    }

private fun isLeapYear(year: Int): Boolean = (year % LEAP_DIV_4 == 0 && year % LEAP_DIV_100 != 0) || year % LEAP_DIV_400 == 0
