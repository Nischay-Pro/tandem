package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRange
import kotlin.test.Test
import kotlin.test.assertEquals

class CustomReportTagsHintTest {
    private fun result(tagScope: List<String>) =
        CustomReportResult("2026-01-01", "2026-12-31", emptyList(), 0L, 0, emptyList(), emptyList(), emptyMap(), tagScope = tagScope)

    private val byTag = CustomReport("r", "Trips", ReportRange.ALL_TIME, ReportGrouping.TAG)

    @Test
    fun aByTagReportWithoutSavedVisibleTagsSaysSo() {
        assertEquals(true, byTag.needsSavedTagsHint(result(emptyList())))
        assertEquals(false, byTag.needsSavedTagsHint(result(listOf("trip"))))
        assertEquals(false, byTag.copy(grouping = ReportGrouping.CATEGORY).needsSavedTagsHint(result(emptyList())))
    }
}
