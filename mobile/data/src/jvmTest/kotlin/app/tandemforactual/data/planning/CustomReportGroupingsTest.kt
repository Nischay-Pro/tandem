package app.tandemforactual.data.planning

import kotlin.test.Test

/** Reports over [OPTION_TRANSACTIONS] on 2026-12-17 with weeks from Monday, each figure as Actual's own code gives it. */
class CustomReportGroupingsTest {
    @Test
    fun groupsByTagAndInterval() = TAG_AND_INTERVAL_CASES.forEach(ReportCase::check)

    @Test
    fun groupsAccountsGroupsAndPayees() = GROUPING_CASES.forEach(ReportCase::check)

    @Test
    fun sortsAsActualDoes() = SORT_CASES.forEach(ReportCase::check)
}
