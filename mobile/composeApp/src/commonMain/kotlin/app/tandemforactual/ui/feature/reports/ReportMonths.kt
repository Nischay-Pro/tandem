package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.YEARS_PER_CENTURY
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.ReportMonth
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_month_short_year

internal fun reportMonthsBetween(
    startMonthId: String,
    endMonthId: String,
): List<String> {
    val start = parseReportMonth(startMonthId) ?: return emptyList()
    val end = parseReportMonth(endMonthId) ?: return emptyList()
    if (start.year * MONTHS_PER_YEAR + start.month > end.year * MONTHS_PER_YEAR + end.month) return emptyList()
    val result = mutableListOf<String>()
    var current = start
    while (current.year < end.year || (current.year == end.year && current.month <= end.month)) {
        result += reportMonthId(current)
        current = shiftReportMonth(current, 1)
    }
    return result
}

internal fun shiftReportMonthId(
    monthId: String,
    offset: Int,
): String? = parseReportMonth(monthId)?.let { reportMonthId(shiftReportMonth(it, offset)) }

internal fun reportMonthRangeLabel(
    startMonthId: String,
    endMonthId: String,
): String = "${reportMonthLabelShort(startMonthId)} – ${reportMonthLabelShort(endMonthId)}"

internal fun reportMonthLabelShort(monthId: String): String =
    parseReportMonth(monthId)?.let { formatShortMonth(it.year, it.month) } ?: monthId

/** A month's axis label, with a short year (Jan ’26) when [withYear] or in January so long ranges stay readable. */
internal fun reportMonthAxisLabel(
    monthId: String,
    withYear: Boolean = false,
): UiText =
    parseReportMonth(monthId)?.let {
        val name = formatShortMonthName(it.month)
        when {
            withYear || it.month == 1 -> {
                uiText(
                    Res.string.reports_month_short_year,
                    name,
                    (it.year % YEARS_PER_CENTURY).toString().padStart(2, '0'),
                )
            }

            else -> {
                name.asUiText()
            }
        }
    } ?: monthId.asUiText()

internal fun reportMonthId(month: ReportMonth): String =
    "${month.year.toString().padStart(YEAR_LENGTH, '0')}-${month.month.toString().padStart(2, '0')}"

internal fun shiftReportMonth(
    month: ReportMonth,
    offset: Int,
): ReportMonth {
    val index = month.year * MONTHS_PER_YEAR + month.month - 1 + offset
    return ReportMonth(index / MONTHS_PER_YEAR, index.mod(MONTHS_PER_YEAR) + 1)
}
