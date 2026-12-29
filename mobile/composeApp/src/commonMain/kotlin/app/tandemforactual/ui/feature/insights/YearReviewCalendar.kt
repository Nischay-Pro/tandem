package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.format.daysInMonth

internal fun availableReviewYears(
    monthIds: List<String>,
    currentYear: Int,
    includeCurrent: Boolean,
): List<Int> {
    val recorded = monthIds.mapNotNull { it.take(4).toIntOrNull() }.filter { it in 1..currentYear }.distinct()
    val previous = recorded.filter { it < currentYear }
    val current = if (includeCurrent) listOf(currentYear) else emptyList()
    return (previous + current).distinct().sortedDescending()
}

internal fun daysUntilDecemberFirst(today: String): Int {
    val year = today.take(4).toIntOrNull() ?: return DAYS_UNTIL_DECEMBER_FIRST
    val month = today.substring(5, 7).toIntOrNull()?.coerceIn(1, MONTHS_IN_YEAR) ?: 1
    val day = today.substring(8, 10).toIntOrNull()?.coerceIn(1, daysInMonth(year, month)) ?: 1
    val currentDay = dayOfYear(year, month, day)
    val thisDecemberFirst = dayOfYear(year, DECEMBER, 1)
    return if (currentDay < thisDecemberFirst) {
        thisDecemberFirst - currentDay
    } else {
        daysInYear(year) - currentDay + dayOfYear(year + 1, DECEMBER, 1)
    }
}

private fun dayOfYear(
    year: Int,
    month: Int,
    day: Int,
): Int = (1 until month).sumOf { daysInMonth(year, it) } + day

private fun daysInYear(year: Int): Int = if (isLeapYear(year)) LEAP_YEAR_DAYS else COMMON_YEAR_DAYS

private fun isLeapYear(year: Int): Boolean = year % LEAP_CYCLE == 0 && (year % CENTURY_CYCLE != 0 || year % FOUR_CENTURY_CYCLE == 0)

private const val DECEMBER = 12
private const val MONTHS_IN_YEAR = 12
private const val LEAP_YEAR_DAYS = 366
private const val COMMON_YEAR_DAYS = 365
private const val LEAP_CYCLE = 4
private const val CENTURY_CYCLE = 100
private const val FOUR_CENTURY_CYCLE = 400
private const val DAYS_UNTIL_DECEMBER_FIRST = 334
