package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.counting.CountedRow
import app.tandemforactual.data.counting.CountedRows
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.counting.uncategorizedOutflow
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ReportGrouping { CATEGORY, PAYEE, ACCOUNT }

/** Which money a report adds up: outflows, inflows, or what's left once both are counted. */
enum class ReportFlow { SPENDING, INCOME, NET }

enum class ReportRange {
    THIS_MONTH,
    LAST_MONTH,
    LAST_3_MONTHS,
    LAST_6_MONTHS,
    LAST_12_MONTHS,
    YEAR_TO_DATE,
    LAST_YEAR,
    CUSTOM,
}

/** A report the person built and named. An empty filter list means everything of that kind is included. */
data class CustomReport(
    val id: String,
    val name: String,
    val range: ReportRange = ReportRange.LAST_3_MONTHS,
    val grouping: ReportGrouping = ReportGrouping.CATEGORY,
    val flow: ReportFlow = ReportFlow.SPENDING,
    val startDate: String? = null,
    val endDate: String? = null,
    val accountIds: List<String> = emptyList(),
    val categoryIds: List<String> = emptyList(),
    val payeeIds: List<String> = emptyList(),
    val interval: ReportInterval = ReportInterval.NONE,
) {
    /** The first and last day the report covers, both included. */
    fun dates(today: String): Pair<String, String> {
        val month = IsoText.month(today)
        val year = IsoText.year(today)

        fun monthsBack(count: Int) = "${SpendingInsights.shiftMonth(month, 1 - count)}-01" to today
        return when (range) {
            ReportRange.THIS_MONTH -> {
                monthsBack(1)
            }

            ReportRange.LAST_MONTH -> {
                SpendingInsights.shiftMonth(month, -1).let { "$it-01" to monthEnd(it) }
            }

            ReportRange.LAST_3_MONTHS -> {
                monthsBack(count = 3)
            }

            ReportRange.LAST_6_MONTHS -> {
                monthsBack(count = 6)
            }

            ReportRange.LAST_12_MONTHS -> {
                monthsBack(count = 12)
            }

            ReportRange.YEAR_TO_DATE -> {
                "$year-01-01" to today
            }

            ReportRange.LAST_YEAR -> {
                "${year - 1}-01-01" to "${year - 1}-12-31"
            }

            ReportRange.CUSTOM -> {
                val from = startDate ?: today
                val to = endDate ?: today
                if (from <= to) from to to else to to from
            }
        }
    }

    fun toJson(): JsonObject =
        jsonOf(
            "name" to JsonPrimitive(name),
            "range" to JsonPrimitive(range.name),
            "grouping" to JsonPrimitive(grouping.name),
            "flow" to JsonPrimitive(flow.name),
            "startDate" to startDate.json(),
            "endDate" to endDate.json(),
            "accountIds" to JsonArray(accountIds.map(::JsonPrimitive)),
            "categoryIds" to JsonArray(categoryIds.map(::JsonPrimitive)),
            "payeeIds" to JsonArray(payeeIds.map(::JsonPrimitive)),
            "interval" to JsonPrimitive(interval.name),
        )

    companion object {
        const val TYPE = "planning.custom_report"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = CustomReport(
            id = id,
            name = body.text("name").orEmpty(),
            range = ReportRange.entries.firstOrNull { it.name == body.text("range") } ?: ReportRange.LAST_3_MONTHS,
            grouping = ReportGrouping.entries.firstOrNull { it.name == body.text("grouping") } ?: ReportGrouping.CATEGORY,
            flow = ReportFlow.entries.firstOrNull { it.name == body.text("flow") } ?: ReportFlow.SPENDING,
            startDate = body.text("startDate"),
            endDate = body.text("endDate"),
            accountIds = body.texts("accountIds"),
            categoryIds = body.texts("categoryIds"),
            payeeIds = body.texts("payeeIds"),
            interval = ReportInterval.entries.firstOrNull { it.name == body.text("interval") } ?: ReportInterval.NONE,
        )
    }
}

/**
 * One group in a report: the category, payee or account id (null when the transaction has none), its total and count,
 * and its total in each of the result's [CustomReportResult.intervals].
 */
data class ReportRow(
    val key: String?,
    val totalMinor: Long,
    val count: Int,
    val intervals: List<Long> = emptyList(),
)

data class CustomReportResult(
    val from: String,
    val to: String,
    val rows: List<ReportRow>,
    /** The total for every month in the range, oldest first, including months with nothing in them. */
    val months: List<Pair<String, Long>>,
    val totalMinor: Long,
    val count: Int,
    /** The interval keys the report is split into, oldest first; empty without an interval. */
    val intervals: List<String>,
    /** Every group's total in each of [intervals]. */
    val intervalTotals: List<Long>,
    /** Payments in the range with no category, which are never spending and so left out of a spending or net report. */
    val uncategorized: UncategorizedOutflow,
    /** Amounts in the range left out for want of an exchange rate, by currency. */
    val unconverted: Map<String, Long>,
)

object CustomReports {
    private const val MAX_MONTHS = 240

    /**
     * Runs [report] over the budget's [transactions], each counted as [counted] counts the rows it's given by id: spending
     * and income follow Actual's budget sheet, so off-budget accounts, transfers between on-budget accounts and split
     * parents never count, and a payment with no category is reported apart instead of as spending.
     */
    fun run(
        report: CustomReport,
        transactions: List<SearchableBudgetTransaction>,
        counted: (Set<String>) -> CountedRows,
        today: String,
    ): CustomReportResult {
        val (from, to) = report.dates(today)
        val candidates =
            transactions.mapNotNull { tx -> reportDate(report, tx, from..to)?.let { tx.recordId to (tx to it) } }.toMap()
        val rows = counted(candidates.keys)
        val values =
            rows.rows.mapNotNull { row ->
                val (tx, date) = candidates[row.transaction.id] ?: return@mapNotNull null
                flowValue(report.flow, row)?.let { Triple(groupKey(report.grouping, tx), date, it) }
            }
        val intervals = ReportIntervals.between(report.interval, from, to)
        val slots = intervals.withIndex().associate { it.value to it.index }

        fun split(list: List<Triple<String?, String, Long>>): List<Long> {
            val sums = LongArray(intervals.size)
            list.forEach { (_, date, value) -> slots[ReportIntervals.keyOf(report.interval, date)]?.let { sums[it] += value } }
            return sums.toList()
        }
        val groups =
            values
                .groupBy { it.first }
                .map { (key, list) -> ReportRow(key, list.sumOf { it.third }, list.size, split(list)) }
                .sortedWith(compareByDescending<ReportRow> { it.totalMinor }.thenBy { it.key.orEmpty() })
        val byMonth = values.groupBy { IsoText.month(it.second) }.mapValues { (_, list) -> list.sumOf { it.third } }
        val months =
            generateSequence(IsoText.month(from)) { SpendingInsights.shiftMonth(it, 1) }
                .takeWhile { it <= IsoText.month(to) }
                .take(MAX_MONTHS)
                .map { it to (byMonth[it] ?: 0) }
                .toList()
        val uncategorized = if (report.flow == ReportFlow.INCOME) UncategorizedOutflow(0, 0) else rows.uncategorizedOutflow()
        return CustomReportResult(
            from,
            to,
            groups,
            months,
            values.sumOf { it.third },
            values.size,
            intervals,
            split(values),
            uncategorized,
            rows.unconverted,
        )
    }

    /** [tx]'s date when the report's dates and filters take it in. */
    private fun reportDate(
        report: CustomReport,
        tx: SearchableBudgetTransaction,
        dates: ClosedRange<String>,
    ): String? {
        val date = tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) ?: return null
        val included =
            date in dates &&
                report.accountIds.matches(tx.accountId) &&
                report.categoryIds.matches(tx.categoryId) &&
                report.payeeIds.matches(tx.payeeId)
        return date.takeIf { included }
    }

    private fun flowValue(
        flow: ReportFlow,
        row: CountedRow,
    ): Long? =
        when (row.kind) {
            FlowKind.SPENDING -> {
                when (flow) {
                    ReportFlow.SPENDING -> -row.amountMinor
                    ReportFlow.INCOME -> null
                    ReportFlow.NET -> row.amountMinor
                }
            }

            FlowKind.INCOME, FlowKind.UNCATEGORIZED_IN -> {
                row.amountMinor.takeUnless { flow == ReportFlow.SPENDING }
            }

            FlowKind.UNCATEGORIZED_OUT -> {
                null
            }
        }

    private fun groupKey(
        grouping: ReportGrouping,
        tx: SearchableBudgetTransaction,
    ): String? =
        when (grouping) {
            ReportGrouping.CATEGORY -> tx.categoryId
            ReportGrouping.PAYEE -> tx.payeeId
            ReportGrouping.ACCOUNT -> tx.accountId
        }

    private fun List<String>.matches(id: String?) = isEmpty() || id in this
}

private fun monthEnd(monthId: String): String = Day.parse("${SpendingInsights.shiftMonth(monthId, 1)}-01").plus(-1L).toString()

private fun JsonObject.texts(name: String): List<String> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
