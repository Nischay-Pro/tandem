package app.tandemforactual.ui
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.ReportRow
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.wholePercent
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.feature.activity.summary
import app.tandemforactual.ui.feature.reports.ReportFilterKind
import app.tandemforactual.ui.feature.reports.ReportNames
import app.tandemforactual.ui.feature.reports.summary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_balance_deposit
import app.tandemforactual.ui.generated.resources.reports_by_payee
import app.tandemforactual.ui.generated.resources.reports_filters
import app.tandemforactual.ui.generated.resources.reports_range_last_6_months
import kotlin.test.Test
import kotlin.test.assertEquals

class InsightPresentationTest {
    @Test
    fun describesReportsAndGroups() {
        val report =
            CustomReport("r", "Trips", ReportRange.LAST_6_MONTHS, ReportGrouping.PAYEE, ReportBalance.DEPOSIT, payeeIds = listOf("p"))
        assertEquals(
            listOf(
                uiText(Res.string.reports_by_payee, uiText(Res.string.reports_balance_deposit)),
                uiText(Res.string.reports_range_last_6_months),
                pluralUiText(Res.plurals.reports_filters, 1, 1),
            ),
            report.summary(),
        )
        val custom = CustomReport("c", "Spring", ReportRange.CUSTOM, startDate = "2026-03-15", endDate = "2026-05-10")
        assertEquals("${formatLiveDate("2026-03-01")} – ${formatLiveDate("2026-05-31")}".asUiText(), custom.summary()[1])
        val fallbacks =
            RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account")
        val names =
            ReportNames(
                RecordNames(mapOf("c" to "Food"), mapOf("p" to "Market"), mapOf("a" to "Checking"), fallbacks),
                mapOf("g" to "Bills"),
                mapOf(ReportSpecialRow.TRANSFERS to "Transfers"),
            )
        assertEquals("Food", names.group(ReportGrouping.CATEGORY, "c"))
        assertEquals("Uncategorized", names.group(ReportGrouping.CATEGORY, null))
        assertEquals("Uncategorized", names.records.category(""))
        assertEquals("Deleted category", names.records.category("x"))
        assertEquals("Bills", names.group(ReportGrouping.GROUP, "g"))
        assertEquals("Deleted category", names.group(ReportGrouping.GROUP, null))
        assertEquals("Transfers", names.row(ReportGrouping.CATEGORY, ReportRow(null, 0, 0, special = ReportSpecialRow.TRANSFERS)))
        assertEquals("Market", names.row(ReportGrouping.PAYEE, ReportRow("p", 0, 0)))
        assertEquals("No payee", names.group(ReportGrouping.PAYEE, null))
        assertEquals("Deleted account", names.group(ReportGrouping.ACCOUNT, "x"))
        assertEquals("Deleted payee", names.group(ReportGrouping.PAYEE, "x"))
        assertEquals("No account", names.group(ReportGrouping.ACCOUNT, null))
        val tagged =
            ReportNames(names.records, emptyMap(), mapOf(ReportSpecialRow.UNTAGGED to "Untagged"), mapOf("t2" to "trip", "t1" to "Bills"))
        assertEquals("#trip + #Bills", tagged.row(ReportGrouping.TAG, ReportRow("tag-group:t2:t1", 0, 0, tags = listOf("trip", "Bills"))))
        assertEquals("Untagged", tagged.row(ReportGrouping.TAG, ReportRow("tag-group:untagged", 0, 0, special = ReportSpecialRow.UNTAGGED)))
        assertEquals("2026-11", tagged.row(ReportGrouping.INTERVAL, ReportRow("2026-11", 0, 0)))
        assertEquals("", tagged.group(ReportGrouping.TAG, null))
        assertEquals(listOf("t1" to "#Bills", "t2" to "#trip"), tagged.options(ReportFilterKind.TAGS))
        assertEquals(listOf("a" to "Checking"), tagged.options(ReportFilterKind.ACCOUNTS))
        assertEquals(
            listOf("#trip", "#gone", "Food", "Market", "Checking"),
            listOf(
                tagged.picked(ReportFilterKind.TAGS, "t2"),
                tagged.picked(ReportFilterKind.TAGS, "gone"),
                tagged.picked(ReportFilterKind.CATEGORIES, "c"),
                tagged.picked(ReportFilterKind.PAYEES, "p"),
                tagged.picked(ReportFilterKind.ACCOUNTS, "a"),
            ),
        )
        val budgeted = CustomReport("b", "B", grouping = ReportGrouping.TAG, balanceType = ReportBalance.BUDGETED)
        assertEquals(listOf(ReportFilterKind.CATEGORIES, ReportFilterKind.TAGS), ReportFilterKind.entries.filter { it.offered(budgeted) })
        assertEquals(listOf("t1"), ReportFilterKind.TAGS.selected(ReportFilterKind.TAGS.apply(budgeted, listOf("t1"))))
        assertEquals("13%", wholePercent(1_250))
        assertEquals("50%", wholePercent(-5_000))
    }
}
