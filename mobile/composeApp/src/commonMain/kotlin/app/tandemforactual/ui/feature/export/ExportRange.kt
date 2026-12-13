package app.tandemforactual.ui.feature.export

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.export_range_all
import app.tandemforactual.ui.generated.resources.export_range_year
import app.tandemforactual.ui.generated.resources.module_month_summary
import app.tandemforactual.ui.generated.resources.report_range_last_year
import org.jetbrains.compose.resources.StringResource

internal enum class ExportRange(
    val label: StringResource,
) {
    MONTH(Res.string.module_month_summary),
    YEAR(Res.string.export_range_year),
    LAST_YEAR(Res.string.report_range_last_year),
    ALL(Res.string.export_range_all),
}

/** The first and last day [range] covers, counted from [today] rather than the month open in Budget. */
internal fun exportRangeDates(
    range: ExportRange,
    today: String,
): Pair<String, String> {
    val month = today.take(7)
    val year = today.take(4).toInt()
    return when (range) {
        ExportRange.MONTH -> {
            "$month-01" to
                ActualDates.addDays("$month-01", DAYS_INTO_NEXT_MONTH).take(MONTH_LENGTH).let { ActualDates.addDays("$it-01", -1) }
        }

        ExportRange.YEAR -> {
            "$year-01-01" to "$year-12-31"
        }

        ExportRange.LAST_YEAR -> {
            "${year - 1}-01-01" to "${year - 1}-12-31"
        }

        ExportRange.ALL -> {
            "1900-01-01" to "2999-12-31"
        }
    }
}

internal fun exportFileName(
    budgetName: String,
    range: ExportRange,
    today: String,
): String {
    val period =
        when (range) {
            ExportRange.MONTH -> today.take(7)
            ExportRange.YEAR -> today.take(4)
            ExportRange.LAST_YEAR -> (today.take(4).toInt() - 1).toString()
            ExportRange.ALL -> "all"
        }
    return "${exportFileStem(budgetName)}-$period.csv"
}

private fun exportFileStem(budgetName: String): String =
    budgetName
        .replace(Regex("[^A-Za-z0-9]+"), "-")
        .trim('-')
        .lowercase()
        .ifBlank { "budget" }

private const val DAYS_INTO_NEXT_MONTH = 40
