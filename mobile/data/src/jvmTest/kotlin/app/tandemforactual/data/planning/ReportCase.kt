package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import kotlin.test.assertEquals

/** One report over [OPTION_TRANSACTIONS] on 2026-12-17 with weeks from Monday, and the figures Actual's own code gives it. */
internal data class ReportCase(
    val title: String,
    val report: CustomReport,
    val expected: List<String>,
    val release: ActualRelease,
)

private val extras = ReportExtras(OPTION_TAGS, ReportBudgets.of(OPTION_MONTHS), 1)
private val names =
    mapOf(
        "food" to "Food",
        "rent" to "Rent",
        "gifts" to "Gifts",
        "games" to "Games",
        "salary" to "Salary",
        "starting" to "Starting Balances",
        "misc" to "Misc",
        "travel" to "travel",
        "bills" to "Bills",
        "fun" to "Fun",
        "income" to "Income",
        "extra" to "Extra",
        "market" to "Market",
        "cafe" to "Cafe",
        "landlord" to "Landlord",
        "employer" to "Employer",
        "friend" to "Friend",
        "opening" to "Starting Balance",
        "to-savings" to "Savings",
        "to-checking" to "Checking",
        "to-brokerage" to "Brokerage",
    )
private val accounts = mapOf("checking" to "Checking", "card" to "Card", "savings" to "Savings", "brokerage" to "Brokerage")

private fun name(
    report: CustomReport,
    row: ReportRow,
): String =
    when {
        row.special == ReportSpecialRow.UNCATEGORIZED -> "Uncategorized"
        row.special == ReportSpecialRow.TRANSFERS -> "Transfers"
        row.special == ReportSpecialRow.OFF_BUDGET -> "Off budget"
        row.special == ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "Uncategorized & Off budget"
        row.special == ReportSpecialRow.UNTAGGED -> "Untagged"
        report.grouping == ReportGrouping.TAG -> row.tags.joinToString(" + ") { "#$it" }
        report.grouping == ReportGrouping.ACCOUNT -> accounts.getValue(row.key.orEmpty())
        else -> names.getValue(row.key.orEmpty())
    }

private fun key(row: ReportRow): String =
    when (row.special) {
        null, ReportSpecialRow.UNTAGGED -> row.key.orEmpty()
        ReportSpecialRow.UNCATEGORIZED -> "other"
        ReportSpecialRow.TRANSFERS -> "transfer"
        ReportSpecialRow.OFF_BUDGET -> "off_budget"
        ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET -> "all"
    }

private fun sparse(values: List<Long>) = values.withIndex().filter { it.value != 0L }.map { "${it.index}=${it.value}" }

/** Runs this case's report through Tandem and compares every row and figure with the one Actual gives. */
internal fun ReportCase.check() {
    val result =
        CustomReports
            .run(report, OPTION_TRANSACTIONS, optionBook(), CountingCurrency("USD", emptyList()), "2026-12-17", release, extras)
            .sortedForReport(report) { name(report, it) }
    val timed = report.interval != ReportInterval.NONE
    val intervals = if (timed) result.intervalTotals else result.months.map { it.second }
    val rows =
        result.rows.map { row ->
            if (report.grouping == ReportGrouping.INTERVAL) {
                "${row.totalMinor}"
            } else {
                (listOf(key(row), "${row.totalMinor}") + if (timed) sparse(row.intervals) else emptyList()).joinToString(" ")
            }
        }
    val actual =
        listOf("${result.from}..${result.to} ${result.totalMinor}") + rows +
            (listOf("${intervals.size} intervals") + sparse(intervals)).joinToString(" ")
    assertEquals(expected, actual, title)
}
