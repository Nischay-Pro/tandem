package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.snap
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.activity_search_category_group
import app.tandemforactual.ui.generated.resources.activity_search_date_between
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher

class CustomReportDrillTest {
    @Test
    fun onlyRealRecordsOpenTheirTransactions() {
        val row = ReportRow("c1", -500, 2)
        assertEquals(ReportDrill(ReportGrouping.CATEGORY, "c1"), reportDrill(ReportGrouping.CATEGORY, row))
        assertNull(reportDrill(ReportGrouping.INTERVAL, ReportRow("2026-11", -500, 2)))
        assertNull(reportDrill(ReportGrouping.TAG, ReportRow("tag-group:t1", -500, 2)))
        assertNull(reportDrill(ReportGrouping.CATEGORY, ReportRow(null, -500, 2, special = ReportSpecialRow.UNCATEGORIZED)))
    }

    @Test
    fun aSliceOpensActivityOnItsRecordAndTheReportDates() {
        val dates =
            ActivitySearchFilter(
                ActivitySearchField.DATE_RANGE,
                "2026-06-01..2026-11-30",
                uiText(Res.string.activity_search_date_between, formatLiveDate("2026-06-01"), formatLiveDate("2026-11-30")),
            )
        assertEquals(
            listOf(ActivitySearchFilter(ActivitySearchField.CATEGORY, "c1", uiText(Res.string.activity_search_category, "Food")), dates),
            customReportActivityFilters(ReportDrill(ReportGrouping.CATEGORY, "c1"), "Food", "2026-06-01", "2026-11-30"),
        )
        assertEquals(
            ActivitySearchFilter(ActivitySearchField.CATEGORY_GROUP, "g1", uiText(Res.string.activity_search_category_group, "Bills")),
            customReportActivityFilters(ReportDrill(ReportGrouping.CATEGORY_GROUP, "g1"), "Bills", "2026-06-01", "2026-11-30").first(),
        )
        assertEquals(listOf(dates), customReportActivityFilters(ReportDrill(ReportGrouping.TAG, "t"), "Trip", "2026-06-01", "2026-11-30"))
    }

    @Test
    fun aNewPickGrowsFromFlatWhileTheOldOneShrinksFromWhereItWas() {
        val pick = DonutPick(1 to 0)
        assertEquals(1f, pick.emphasis(1 to 0))
        assertEquals(0f, pick.emphasis(1 to 1))
        pick.move(1 to 2, CoroutineScope(StandardTestDispatcher()), snap())
        assertEquals(1 to 2, pick.picked)
        assertEquals(0f, pick.emphasis(1 to 2))
        assertEquals(1f, pick.emphasis(1 to 0))
        assertEquals(0f, pick.emphasis(0 to 0))
    }
}
