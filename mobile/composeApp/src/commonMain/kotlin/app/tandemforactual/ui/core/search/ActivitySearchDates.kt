package app.tandemforactual.ui.core.search

import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.IsoCalendar.DATE_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_START
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatMonthName
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_date
import app.tandemforactual.ui.generated.resources.activity_search_date_any_year
import app.tandemforactual.ui.generated.resources.activity_search_date_day_any_year

private val ISO_DATE_PREFIX = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
private val NUMERIC_DATE_PREFIX = Regex("""^(\d{1,2})/(\d{1,2})/(\d{2}|\d{4})$""")
private val DATE_RANGE_SEPARATOR = Regex("""(?i)\s+(?:to|through|thru|until|and)\s+|\s+-\s+|\s*[–—]\s*|\s*\.\.\s*""")

internal data class ActivitySearchDateQuery(
    val startInclusive: String? = null,
    val endInclusive: String? = null,
    val monthOfYear: Int? = null,
    val monthDay: String? = null,
    val label: UiText,
) {
    fun matches(dateIso: String): Boolean {
        if (monthOfYear != null) return monthOf(dateIso) == monthOfYear
        if (monthDay != null) return dateIso.substringOrNull(MONTH_START, DATE_LENGTH) == monthDay
        return (startInclusive == null || dateIso >= startInclusive) && (endInclusive == null || dateIso <= endInclusive)
    }
}

internal fun parseActivitySearchDatePrefixes(value: String): List<String> {
    val trimmed = stripActivitySearchDatePrefix(value)
    val iso = ISO_DATE_PREFIX.matchEntire(trimmed)
    if (iso != null) {
        val year = iso.groupValues[1].toIntOrNull() ?: return emptyList()
        val month = iso.groupValues[2].toIntOrNull() ?: return emptyList()
        val day = iso.groupValues[3].toIntOrNull() ?: return emptyList()
        return validIsoDate(year, month, day)?.let(::listOf) ?: emptyList()
    }

    val numeric = NUMERIC_DATE_PREFIX.matchEntire(trimmed) ?: return emptyList()
    val month = numeric.groupValues[1].toIntOrNull() ?: return emptyList()
    val day = numeric.groupValues[2].toIntOrNull() ?: return emptyList()
    val rawYear = numeric.groupValues[3].toIntOrNull() ?: return emptyList()
    val year = if (numeric.groupValues[3].length == 2) 2000 + rawYear else rawYear
    return validIsoDate(year, month, day)?.let(::listOf) ?: emptyList()
}

internal fun hasExplicitActivitySearchDatePrefix(value: String): Boolean = Regex("(?i)^date\\s*:").containsMatchIn(value.trim())

internal fun stripActivitySearchDatePrefix(value: String): String = value.trim().replace(Regex("(?i)^date\\s*:\\s*"), "").trim()

internal fun parseActivitySearchDateQuery(value: String): ActivitySearchDateQuery? {
    var expression = stripActivitySearchDatePrefix(value)
    expression = expression.replace(Regex("(?i)^from\\s+"), "").replace(Regex("(?i)^between\\s+"), "")

    val rangeParts =
        DATE_RANGE_SEPARATOR
            .split(expression, limit = 2)
            .map(String::trim)
    return if (rangeParts.size == 2) {
        rangeDateQuery(rangeParts[0], rangeParts[1])
    } else {
        parseActivitySearchDateEndpoint(expression)?.let(::singleDateQuery)
    }
}

private fun rangeDateQuery(
    firstText: String,
    secondText: String,
): ActivitySearchDateQuery? {
    val first = parseActivitySearchDateEndpoint(firstText) ?: return null
    val second = parseActivitySearchDateEndpoint(secondText) ?: return null
    val year = first.year ?: second.year ?: return null
    val crossesYearEnd = (first.year == null || second.year == null) && first.month > second.month
    val firstYear = first.year ?: if (crossesYearEnd) year - 1 else year
    val secondYear = second.year ?: if (crossesYearEnd) year + 1 else year
    val start = endpointStart(first, firstYear) ?: return null
    val end = endpointEnd(second, secondYear) ?: return null
    if (start > end) return null
    return ActivitySearchDateQuery(
        startInclusive = start,
        endInclusive = end,
        label = uiText(Res.string.activity_search_date, dateRangeLabel(start, end)),
    )
}

private fun singleDateQuery(endpoint: ActivitySearchDateEndpoint): ActivitySearchDateQuery? {
    val year = endpoint.year ?: return yearlessDateQuery(endpoint)
    val start = endpointStart(endpoint, year) ?: return null
    val end = endpointEnd(endpoint, year) ?: return null
    val date = if (endpoint.day == null) formatMonth(year, endpoint.month) else dateRangeLabel(start, end)
    return ActivitySearchDateQuery(startInclusive = start, endInclusive = end, label = uiText(Res.string.activity_search_date, date))
}

private fun yearlessDateQuery(endpoint: ActivitySearchDateEndpoint): ActivitySearchDateQuery =
    when {
        endpoint.day == null -> {
            ActivitySearchDateQuery(
                monthOfYear = endpoint.month,
                label = uiText(Res.string.activity_search_date_any_year, formatMonthName(endpoint.month)),
            )
        }

        else -> {
            ActivitySearchDateQuery(
                monthDay = "${endpoint.month.toString().padStart(2, '0')}-${endpoint.day.toString().padStart(2, '0')}",
                label = uiText(Res.string.activity_search_date_day_any_year, endpoint.day, formatMonthName(endpoint.month)),
            )
        }
    }

private fun endpointStart(
    endpoint: ActivitySearchDateEndpoint,
    year: Int,
): String? =
    if (endpoint.day == null) {
        validIsoDate(year, endpoint.month, 1)
    } else {
        validIsoDate(year, endpoint.month, endpoint.day)
    }

private fun endpointEnd(
    endpoint: ActivitySearchDateEndpoint,
    year: Int,
): String? =
    if (endpoint.day != null) {
        validIsoDate(year, endpoint.month, endpoint.day)
    } else {
        validIsoDate(year, endpoint.month, daysInSearchMonth(year, endpoint.month))
    }

private fun dateRangeLabel(
    start: String,
    end: String,
): String {
    fun display(value: String): String {
        val (year, month, day) = value.split('-').map(String::toInt)
        return formatDate(CalendarDate(year, month, day))
    }
    return if (start == end) display(start) else "${display(start)} – ${display(end)}"
}
