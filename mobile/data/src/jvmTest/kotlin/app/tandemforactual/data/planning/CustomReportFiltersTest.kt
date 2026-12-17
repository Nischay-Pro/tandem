package app.tandemforactual.data.planning

import kotlin.test.Test

/** Reports over [OPTION_TRANSACTIONS] on 2026-12-17 with weeks from Monday, each figure as Actual's own code gives it. */
class CustomReportFiltersTest {
    @Test
    fun trimsEmptyIntervalsAtEitherEnd() = TRIM_CASES.forEach(ReportCase::check)

    @Test
    fun matchesAnyOrAllFilters() = FILTER_CASES.forEach(ReportCase::check)

    @Test
    fun budgetedReadsTheBudgetsMonths() = BUDGETED_CASES.forEach(ReportCase::check)

    @Test
    fun followsTheServerRelease() = RELEASE_CASES.forEach(ReportCase::check)
}
