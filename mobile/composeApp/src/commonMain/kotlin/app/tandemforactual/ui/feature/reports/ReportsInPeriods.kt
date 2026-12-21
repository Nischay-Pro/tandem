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
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_custom_enter_dates
import app.tandemforactual.ui.generated.resources.reports_custom_quarterly_needs_newer_actual
import org.jetbrains.compose.resources.StringResource

/** The report being edited: the saved one, else the one just named and still on its way to the list, else a new one. */
internal fun customReportDraft(
    selectedId: String,
    saved: CustomReport?,
    justSaved: CustomReport?,
): CustomReport = saved ?: justSaved?.takeIf { it.id == selectedId } ?: CustomReport("", "")

/**
 * Runs [report] over [counting]'s rows by the server [release]'s custom report rules and [extras], with months starting
 * on the budget's chosen day, reporting the real first and last day it covers and each interval opens on; a report
 * between two fixed dates, or counted in days or weeks, keeps its calendar days.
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

    fun real(days: Pair<String, String>): Pair<String, String> =
        start.startOf(monthIdOf(days.first)) to
            (
                today.takeIf { days.second == result.to && days.second == periodToday }
                    ?: ActualDates.addDays(start.startOf(SpendingInsights.shiftMonth(monthIdOf(days.second), 1)), -1)
            )
    val (from, to) = real(result.from to result.to)
    return result.copy(from = from, to = to, intervalDays = result.intervalDays.mapValues { real(it.value) })
}

/** Why [this] report can't run yet: a server on [release] without its interval, or [customValid] dates still missing. */
internal fun CustomReport.notice(
    customValid: Boolean,
    release: ActualRelease,
): StringResource? =
    when {
        !runsOn(release) -> Res.string.reports_custom_quarterly_needs_newer_actual
        !customValid -> Res.string.reports_custom_enter_dates
        else -> null
    }

internal fun CustomReport.customDatesValid() = range != ReportRange.CUSTOM || (startDate.isIsoDate() && endDate.isIsoDate())
