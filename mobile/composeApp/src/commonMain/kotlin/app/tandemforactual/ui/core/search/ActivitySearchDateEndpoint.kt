package app.tandemforactual.ui.core.search

import app.tandemforactual.ui.core.format.IsoCalendar.MAX_DAYS_PER_MONTH
import app.tandemforactual.ui.core.format.IsoCalendar.MONTHS_PER_YEAR

private val activitySearchMonthNames =
    listOf(
        listOf("january", "jan"),
        listOf("february", "feb"),
        listOf("march", "mar"),
        listOf("april", "apr"),
        listOf("may"),
        listOf("june", "jun"),
        listOf("july", "jul"),
        listOf("august", "aug"),
        listOf("september", "sep", "sept"),
        listOf("october", "oct"),
        listOf("november", "nov"),
        listOf("december", "dec"),
    )

internal data class ActivitySearchDateEndpoint(
    val year: Int?,
    val month: Int,
    val day: Int?,
)

private class EndpointPattern(
    val regex: Regex,
    val read: (MatchResult) -> ActivitySearchDateEndpoint?,
)

private val endpointPatterns =
    listOf(
        EndpointPattern(Regex("""^(\d{4})[-/.](\d{1,2})(?:[-/.](\d{1,2}))?$"""), ::isoEndpoint),
        EndpointPattern(Regex("""^(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2}|\d{4})$"""), ::numericDateEndpoint),
        EndpointPattern(Regex("""^(\d{1,2})[/.\-](\d{4})$"""), ::numericMonthEndpoint),
        EndpointPattern(Regex("""^(\d{1,2})/(\d{1,2})$"""), ::numericDayMonthEndpoint),
        EndpointPattern(Regex("""^([a-zA-Z]+)\.?\s+(\d{4})$"""), ::monthYearEndpoint),
        EndpointPattern(Regex("""^([a-zA-Z]+)\.?\s+(\d{1,2})(?:,?\s+(\d{4}))?$""")) { match ->
            namedDayEndpoint(monthName = match.groupValues[1], dayText = match.groupValues[2], yearText = match.groupValues[3])
        },
        EndpointPattern(Regex("""^(\d{1,2})\s+([a-zA-Z]+)\.?(?:,?\s+(\d{4}))?$""")) { match ->
            namedDayEndpoint(monthName = match.groupValues[2], dayText = match.groupValues[1], yearText = match.groupValues[3])
        },
    )

internal fun parseActivitySearchDateEndpoint(value: String): ActivitySearchDateEndpoint? {
    val trimmed = value.trim().trimEnd('.', ',')
    for (pattern in endpointPatterns) {
        val match = pattern.regex.matchEntire(trimmed)
        if (match != null) return pattern.read(match)
    }
    return parseMonthName(trimmed)?.let { ActivitySearchDateEndpoint(null, it, null) }
}

private fun isoEndpoint(match: MatchResult): ActivitySearchDateEndpoint? {
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    val day = match.groupValues[3].takeIf(String::isNotEmpty)?.toIntOrNull()
    if (month !in 1..MONTHS_PER_YEAR) return null
    if (day != null && validIsoDate(year, month, day) == null) return null
    return ActivitySearchDateEndpoint(year, month, day)
}

private fun numericDateEndpoint(match: MatchResult): ActivitySearchDateEndpoint? {
    val first = match.groupValues[1].toIntOrNull() ?: return null
    val second = match.groupValues[2].toIntOrNull() ?: return null
    val rawYear = match.groupValues[3].toIntOrNull() ?: return null
    val year = if (match.groupValues[3].length == 2) 2000 + rawYear else rawYear
    val monthFirst = ActivitySearchDateEndpoint(year, first, second)
    val dayFirst = ActivitySearchDateEndpoint(year, second, first)
    return when {
        match.value.contains('.') && validIsoDate(year, second, first) != null -> dayFirst
        validIsoDate(year, first, second) != null -> monthFirst
        else -> dayFirst.takeIf { validIsoDate(year, second, first) != null }
    }
}

private fun numericMonthEndpoint(match: MatchResult): ActivitySearchDateEndpoint? {
    val month = match.groupValues[1].toIntOrNull() ?: return null
    val year = match.groupValues[2].toIntOrNull() ?: return null
    return ActivitySearchDateEndpoint(year, month, null).takeIf { month in 1..MONTHS_PER_YEAR && year > 0 }
}

private fun numericDayMonthEndpoint(match: MatchResult): ActivitySearchDateEndpoint? {
    val month = match.groupValues[1].toIntOrNull() ?: return null
    val day = match.groupValues[2].toIntOrNull() ?: return null
    return ActivitySearchDateEndpoint(null, month, day).takeIf { month in 1..MONTHS_PER_YEAR && day in 1..MAX_DAYS_PER_MONTH }
}

private fun monthYearEndpoint(match: MatchResult): ActivitySearchDateEndpoint? {
    val month = parseMonthName(match.groupValues[1]) ?: return null
    val year = match.groupValues[2].toIntOrNull() ?: return null
    return ActivitySearchDateEndpoint(year, month, null).takeIf { year > 0 }
}

private fun namedDayEndpoint(
    monthName: String,
    dayText: String,
    yearText: String,
): ActivitySearchDateEndpoint? {
    val month = parseMonthName(monthName) ?: return null
    val day = dayText.toIntOrNull() ?: return null
    val year = yearText.takeIf(String::isNotEmpty)?.toIntOrNull()
    if (day !in 1..MAX_DAYS_PER_MONTH || (year != null && validIsoDate(year, month, day) == null)) return null
    return ActivitySearchDateEndpoint(year, month, day)
}

private fun parseMonthName(value: String): Int? =
    activitySearchMonthNames.indexOfFirst { value.trimEnd('.').lowercase() in it }.takeIf { it >= 0 }?.plus(1)
