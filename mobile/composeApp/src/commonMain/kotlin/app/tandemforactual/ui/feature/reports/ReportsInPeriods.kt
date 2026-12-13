package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.CustomReports
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.format.monthIdOf

/** The report being edited: the saved one, else the one just named and still on its way to the list, else a new one. */
internal fun customReportDraft(
    selectedId: String,
    saved: CustomReport?,
    justSaved: CustomReport?,
): CustomReport = saved ?: justSaved?.takeIf { it.id == selectedId } ?: CustomReport("", "")

/**
 * Runs [report] with months starting on the chosen day, reporting the real first and last day it covers; a report
 * between two fixed dates keeps the real dates.
 */
internal fun runInPeriods(
    report: CustomReport,
    transactions: List<SearchableBudgetTransaction>,
    incomeCategoryIds: Set<String>,
    today: String,
    monthStart: MonthStart,
): CustomReportResult {
    val start =
        monthStart.takeIf { report.range != ReportRange.CUSTOM } ?: return CustomReports.run(report, transactions, incomeCategoryIds, today)
    val periodToday = start.periodDate(today)
    val result = CustomReports.run(report, start.inPeriods(transactions), incomeCategoryIds, periodToday)
    val to =
        when (result.to) {
            periodToday -> today
            else -> ActualDates.addDays(start.startOf(SpendingInsights.shiftMonth(monthIdOf(result.to), 1)), -1)
        }
    return result.copy(from = start.startOf(monthIdOf(result.from)), to = to)
}

internal fun CustomReport.customDatesValid() = range != ReportRange.CUSTOM || (startDate.isIsoDate() && endDate.isIsoDate())
