package app.tandemforactual.data.planning

import kotlin.test.Test

/** Reports over [OPTION_TRANSACTIONS] on 2026-12-17 with weeks from Monday, each figure as Actual's own code gives it. */
class CustomReportPeriodsTest {
    @Test
    fun periodsMatchActualsLiveRanges() = PERIOD_CASES.forEach(ReportCase::check)

    @Test
    fun customDatesSnapToEachInterval() = CUSTOM_DATE_CASES.forEach(ReportCase::check)
}
