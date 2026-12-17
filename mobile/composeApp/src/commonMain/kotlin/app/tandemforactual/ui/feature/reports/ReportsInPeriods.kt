package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.CustomReports
import app.tandemforactual.data.planning.ReportExtras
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
 * Runs [report] over [counting]'s rows by the server [release]'s custom report rules and [extras], with months starting
 * on the budget's chosen day, reporting the real first and last day it covers; a report between two fixed dates, or
 * counted in days or weeks, keeps its calendar days.
 */
internal fun runInPeriods(
    report: CustomReport,
    transactions: List<SearchableBudgetTransaction>,
    counting: AppCounting,
    today: String,
    release: ActualRelease,
    extras: ReportExtras = ReportExtras(),
): CustomReportResult {
    val start =
        counting.monthStart.takeIf { report.range != ReportRange.CUSTOM && !report.interval.byDay && !report.range.shortPeriod }
            ?: return CustomReports.run(report, transactions, counting.book, counting.currency, today, release, extras)
    val periodToday = start.periodDate(today)
    val result = CustomReports.run(report, start.inPeriods(transactions), counting.book, counting.currency, periodToday, release, extras)
    val to =
        when (result.to) {
            periodToday -> today
            else -> ActualDates.addDays(start.startOf(SpendingInsights.shiftMonth(monthIdOf(result.to), 1)), -1)
        }
    return result.copy(from = start.startOf(monthIdOf(result.from)), to = to)
}

internal fun CustomReport.customDatesValid() = range != ReportRange.CUSTOM || (startDate.isIsoDate() && endDate.isIsoDate())
