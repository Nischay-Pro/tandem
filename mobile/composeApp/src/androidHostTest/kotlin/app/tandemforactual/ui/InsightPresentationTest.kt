package app.tandemforactual.ui
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportFlow
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.wholePercent
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.feature.activity.summary
import app.tandemforactual.ui.feature.reports.group
import app.tandemforactual.ui.feature.reports.summary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_month_income
import app.tandemforactual.ui.generated.resources.reports_by_payee
import app.tandemforactual.ui.generated.resources.reports_filters
import app.tandemforactual.ui.generated.resources.reports_range_last_6_months
import kotlin.test.Test
import kotlin.test.assertEquals

class InsightPresentationTest {
    @Test
    fun describesReportsAndGroups() {
        val report = CustomReport("r", "Trips", ReportRange.LAST_6_MONTHS, ReportGrouping.PAYEE, ReportFlow.INCOME, payeeIds = listOf("p"))
        assertEquals(
            listOf(
                uiText(Res.string.reports_by_payee, uiText(Res.string.home_month_income)),
                uiText(Res.string.reports_range_last_6_months),
                pluralUiText(Res.plurals.reports_filters, 1, 1),
            ),
            report.summary(),
        )
        val fallbacks =
            RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account")
        val names = RecordNames(mapOf("c" to "Food"), mapOf("p" to "Market"), mapOf("a" to "Checking"), fallbacks)
        assertEquals("Food", names.group(ReportGrouping.CATEGORY, "c"))
        assertEquals("Uncategorized", names.group(ReportGrouping.CATEGORY, null))
        assertEquals("Uncategorized", names.category(""))
        assertEquals("Deleted category", names.category("x"))
        assertEquals("No payee", names.group(ReportGrouping.PAYEE, null))
        assertEquals("Deleted account", names.group(ReportGrouping.ACCOUNT, "x"))
        assertEquals("Deleted payee", names.group(ReportGrouping.PAYEE, "x"))
        assertEquals("No account", names.group(ReportGrouping.ACCOUNT, null))
        assertEquals("13%", wholePercent(1_250))
        assertEquals("50%", wholePercent(-5_000))
    }
}
