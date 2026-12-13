package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.Day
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
    val intervals: List<String> = emptyList(),
    /** Every group's total in each of [intervals]. */
    val intervalTotals: List<Long> = emptyList(),
)

object CustomReports {
    private const val MAX_MONTHS = 240

    /**
     * Runs [report] over the budget's transactions. Transfers and split parents are left out, like Actual's reports; a
     * transaction in an income category, or an uncategorized deposit, is income and everything else is spending.
     */
    fun run(
        report: CustomReport,
        transactions: List<SearchableBudgetTransaction>,
        incomeCategoryIds: Set<String>,
        today: String,
    ): CustomReportResult {
        val (from, to) = report.dates(today)
        val values = transactions.mapNotNull { reportValue(report, it, from..to, incomeCategoryIds) }
        val intervals = ReportIntervals.between(report.interval, from, to)
        val slots = intervals.withIndex().associate { it.value to it.index }

        fun split(list: List<Triple<String?, String, Long>>): List<Long> {
            val sums = LongArray(intervals.size)
            list.forEach { (_, date, value) -> slots[ReportIntervals.keyOf(report.interval, date)]?.let { sums[it] += value } }
            return sums.toList()
        }
        val rows =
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
        return CustomReportResult(from, to, rows, months, values.sumOf { it.third }, values.size, intervals, split(values))
    }

    /** [tx] as its group, date and value in [report], or null when the report leaves it out. */
    private fun reportValue(
        report: CustomReport,
        tx: SearchableBudgetTransaction,
        dates: ClosedRange<String>,
        incomeCategoryIds: Set<String>,
    ): Triple<String?, String, Long>? {
        val date = tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date)
        val amount = tx.amountMinor
        if (date == null || amount == null || !includes(report, tx, date, dates)) return null
        val income = tx.categoryId?.let { it in incomeCategoryIds } ?: (amount > 0)
        return flowValue(report.flow, amount, income)?.let { Triple(groupKey(report.grouping, tx), date, it) }
    }

    private fun includes(
        report: CustomReport,
        tx: SearchableBudgetTransaction,
        date: String,
        dates: ClosedRange<String>,
    ): Boolean =
        !tx.isParent &&
            tx.transfer != true &&
            date in dates &&
            report.accountIds.matches(tx.accountId) &&
            report.categoryIds.matches(tx.categoryId) &&
            report.payeeIds.matches(tx.payeeId)

    private fun flowValue(
        flow: ReportFlow,
        amount: Long,
        income: Boolean,
    ): Long? =
        when (flow) {
            ReportFlow.SPENDING -> if (income) null else -amount
            ReportFlow.INCOME -> if (income) amount else null
            ReportFlow.NET -> amount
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
