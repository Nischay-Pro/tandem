package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.counting.rowsOf
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.CustomReports
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.state.AppCounting

/** The report being edited: the saved one, else the one just named and still on its way to the list, else a new one. */
internal fun customReportDraft(
    selectedId: String,
    saved: CustomReport?,
    justSaved: CustomReport?,
): CustomReport = saved ?: justSaved?.takeIf { it.id == selectedId } ?: CustomReport("", "")

/**
 * Runs [report] as [counting] counts it, with months starting on the budget's chosen day, reporting the real first and
 * last day it covers; a report between two fixed dates keeps the real dates.
 */
internal fun runInPeriods(
    report: CustomReport,
    transactions: List<SearchableBudgetTransaction>,
    counting: AppCounting,
    today: String,
): CustomReportResult {
    val counted = { ids: Set<String> -> counting.book.rowsOf(ids, counting.currency, counting.options) }
    val start =
        counting.monthStart.takeIf { report.range != ReportRange.CUSTOM }
            ?: return CustomReports.run(report, transactions, counted, today)
    val periodToday = start.periodDate(today)
    val result = CustomReports.run(report, start.inPeriods(transactions), counted, periodToday)
    val to =
        when (result.to) {
            periodToday -> today
            else -> ActualDates.addDays(start.startOf(SpendingInsights.shiftMonth(monthIdOf(result.to), 1)), -1)
        }
    return result.copy(from = start.startOf(monthIdOf(result.from)), to = to)
}

internal fun CustomReport.customDatesValid() = range != ReportRange.CUSTOM || (startDate.isIsoDate() && endDate.isIsoDate())
