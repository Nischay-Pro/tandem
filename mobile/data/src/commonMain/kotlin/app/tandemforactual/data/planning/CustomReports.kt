package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.reportRows
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

enum class ReportGrouping { CATEGORY, GROUP, PAYEE, ACCOUNT }

/** Actual's custom report balance types: what each group's figure is. */
enum class ReportBalance { PAYMENT, DEPOSIT, NET, NET_PAYMENT, NET_DEPOSIT }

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

/** Actual's custom report display options, with its defaults. */
data class ReportOptions(
    val includeCurrentInterval: Boolean = true,
    val showEmpty: Boolean = false,
    val showOffBudget: Boolean = false,
    val showHiddenCategories: Boolean = true,
    val showUncategorized: Boolean = true,
) {
    internal fun toJson(): List<Pair<String, JsonPrimitive>> =
        listOf(
            "includeCurrentInterval" to JsonPrimitive(includeCurrentInterval),
            "showEmpty" to JsonPrimitive(showEmpty),
            "showOffBudget" to JsonPrimitive(showOffBudget),
            "showHiddenCategories" to JsonPrimitive(showHiddenCategories),
            "showUncategorized" to JsonPrimitive(showUncategorized),
        )
}

private fun reportOptionsOf(body: JsonObject): ReportOptions {
    fun flag(name: String) = (body[name] as? JsonPrimitive)?.booleanOrNull
    val defaults = ReportOptions()
    return ReportOptions(
        flag("includeCurrentInterval") ?: defaults.includeCurrentInterval,
        flag("showEmpty") ?: defaults.showEmpty,
        flag("showOffBudget") ?: defaults.showOffBudget,
        flag("showHiddenCategories") ?: defaults.showHiddenCategories,
        flag("showUncategorized") ?: defaults.showUncategorized,
    )
}

/** A report the person built and named. An empty filter list means everything of that kind is included. */
data class CustomReport(
    val id: String,
    val name: String,
    val range: ReportRange = ReportRange.LAST_6_MONTHS,
    val grouping: ReportGrouping = ReportGrouping.CATEGORY,
    val balanceType: ReportBalance = ReportBalance.PAYMENT,
    val startDate: String? = null,
    val endDate: String? = null,
    val accountIds: List<String> = emptyList(),
    val categoryIds: List<String> = emptyList(),
    val payeeIds: List<String> = emptyList(),
    val interval: ReportInterval = ReportInterval.NONE,
    val options: ReportOptions = ReportOptions(),
) {
    /** Whether the period can take in the month still running, as Actual's "Last month" and "Last N months" ranges do. */
    val rollingRange: Boolean
        get() =
            when (range) {
                ReportRange.LAST_MONTH, ReportRange.LAST_3_MONTHS, ReportRange.LAST_6_MONTHS, ReportRange.LAST_12_MONTHS -> true
                else -> false
            }

    /**
     * Whether the user can change [ReportOptions.includeCurrentInterval]. Actual greys the switch out for "Last month"
     * but still counts the saved value, so the report keeps whatever was saved.
     */
    val includeCurrentEditable: Boolean
        get() = range != ReportRange.LAST_MONTH

    /**
     * The first and last day the report covers, both included, as Actual's live ranges: a month runs to its last day,
     * "Last month" and "Last N months" are the N months before this one, plus this one while
     * [ReportOptions.includeCurrentInterval], "Year to date" and "Last year" start no earlier than the budget's [firstDay],
     * and a custom period takes in the whole months, or by year the whole years, it touches.
     */
    fun dates(
        today: String,
        firstDay: String? = null,
    ): Pair<String, String> {
        val (from, to) = rangeDates(today)
        val clamps = range == ReportRange.YEAR_TO_DATE || range == ReportRange.LAST_YEAR
        return (firstDay?.takeIf { clamps && it > from && it <= to } ?: from) to to
    }

    private fun rangeDates(today: String): Pair<String, String> {
        val month = IsoText.month(today)
        val year = IsoText.year(today)

        fun monthsBack(count: Int): Pair<String, String> {
            val last = if (options.includeCurrentInterval) month else SpendingInsights.shiftMonth(month, -1)
            return "${SpendingInsights.shiftMonth(month, -count)}-01" to monthEnd(last)
        }
        return when (range) {
            ReportRange.THIS_MONTH -> "$month-01" to monthEnd(month)
            ReportRange.LAST_MONTH -> monthsBack(count = 1)
            ReportRange.LAST_3_MONTHS -> monthsBack(count = 3)
            ReportRange.LAST_6_MONTHS -> monthsBack(count = 6)
            ReportRange.LAST_12_MONTHS -> monthsBack(count = 12)
            ReportRange.YEAR_TO_DATE -> "$year-01-01" to today
            ReportRange.LAST_YEAR -> "${year - 1}-01-01" to "${year - 1}-12-31"
            ReportRange.CUSTOM -> customDates(today)
        }
    }

    /**
     * The days whose transactions count, which Actual widens to whole months, or whole years by year, so a period that
     * ends today still counts what's dated later this month.
     */
    fun countedDates(
        today: String,
        firstDay: String? = null,
    ): ClosedRange<String> {
        val (from, to) = dates(today, firstDay)
        return when {
            interval == ReportInterval.YEARLY -> "${from.take(IsoText.YEAR_LENGTH)}-01-01".."${to.take(IsoText.YEAR_LENGTH)}-12-31"
            else -> from..monthEnd(IsoText.month(to))
        }
    }

    private fun customDates(today: String): Pair<String, String> {
        val from = startDate ?: today
        val to = endDate ?: today
        val (first, last) = if (from <= to) from to to else to to from
        return if (interval == ReportInterval.YEARLY) {
            "${first.take(IsoText.YEAR_LENGTH)}-01-01" to "${last.take(IsoText.YEAR_LENGTH)}-12-31"
        } else {
            "${IsoText.month(first)}-01" to monthEnd(IsoText.month(last))
        }
    }

    /** This report split by [interval], moved to the interval's default period when Actual doesn't offer its own with it. */
    fun withInterval(interval: ReportInterval): CustomReport =
        copy(interval = interval, range = range.takeIf(interval::offers) ?: interval.defaultRange)

    fun toJson(): JsonObject =
        jsonOf(
            "name" to JsonPrimitive(name),
            "range" to JsonPrimitive(range.name),
            "grouping" to JsonPrimitive(grouping.name),
            "balanceType" to JsonPrimitive(balanceType.name),
            "startDate" to startDate.json(),
            "endDate" to endDate.json(),
            "accountIds" to JsonArray(accountIds.map(::JsonPrimitive)),
            "categoryIds" to JsonArray(categoryIds.map(::JsonPrimitive)),
            "payeeIds" to JsonArray(payeeIds.map(::JsonPrimitive)),
            "interval" to JsonPrimitive(interval.name),
            *options.toJson().toTypedArray(),
        )

    companion object {
        const val TYPE = "planning.custom_report"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = CustomReport(
            id = id,
            name = body.text("name").orEmpty(),
            range = body.choice("range", ReportRange.LAST_6_MONTHS),
            grouping = body.choice("grouping", ReportGrouping.CATEGORY),
            balanceType = body.choice("balanceType", ReportBalance.PAYMENT),
            startDate = body.text("startDate"),
            endDate = body.text("endDate"),
            accountIds = body.texts("accountIds"),
            categoryIds = body.texts("categoryIds"),
            payeeIds = body.texts("payeeIds"),
            options = reportOptionsOf(body),
        ).withInterval(body.choice("interval", ReportInterval.NONE))
    }
}

/** The rows Actual adds to a category or group report for money that has no category row of its own. */
enum class ReportSpecialRow { UNCATEGORIZED, TRANSFERS, OFF_BUDGET, UNCATEGORIZED_AND_OFF_BUDGET }

/**
 * One row in a report: the category, group, payee or account id, or for one of Actual's own rows its [special] kind
 * with no key. [totalMinor] is the row's figure for the report's balance type, signed as Actual shows it, so payments
 * are negative; [count] is how many transactions went into it, and [intervals] its figure in each of the result's
 * [CustomReportResult.intervals].
 */
data class ReportRow(
    val key: String?,
    val totalMinor: Long,
    val count: Int,
    val intervals: List<Long> = emptyList(),
    val special: ReportSpecialRow? = null,
)

data class CustomReportResult(
    val from: String,
    val to: String,
    val rows: List<ReportRow>,
    /** The figure for every month in the range, oldest first, including months with nothing in them. */
    val months: List<Pair<String, Long>>,
    val totalMinor: Long,
    val count: Int,
    /** The interval keys the report is split into, oldest first; empty without an interval. */
    val intervals: List<String>,
    /** The report's figure in each of [intervals]. */
    val intervalTotals: List<Long>,
    /** Amounts in the range left out for want of an exchange rate, by currency. */
    val unconverted: Map<String, Long>,
)

object CustomReports {
    /**
     * Runs [report] over the budget's [transactions] as Actual's custom reports count them, reading each row from
     * [book] in the budget's currency, with the rules of the server's [release].
     */
    fun run(
        report: CustomReport,
        transactions: List<SearchableBudgetTransaction>,
        book: CountingBook,
        currency: CountingCurrency,
        today: String,
        release: ActualRelease,
    ): CustomReportResult {
        val firstDay =
            transactions
                .mapNotNull { tx -> tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) }
                .minOrNull()
        val (from, to) = report.dates(today, firstDay)
        val counted = report.countedDates(today, firstDay)
        val candidates = transactions.mapNotNull { tx -> reportDate(report, tx, counted)?.let { tx.recordId to (tx to it) } }.toMap()
        val reported = book.reportRows(candidates.keys, currency)
        val rules = ReportRowRules(report, book, release)
        val entries =
            reported.rows.mapNotNull { row ->
                val (tx, date) = candidates.getValue(row.transaction.id)
                rules.entry(row, tx, date)
            }
        return ReportTally(report, from, to, rules.items(), entries).result(reported.unconverted)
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

    private fun List<String>.matches(id: String?) = isEmpty() || id in this
}

private fun monthEnd(monthId: String): String = Day.parse("${SpendingInsights.shiftMonth(monthId, 1)}-01").plus(-1L).toString()

private inline fun <reified T : Enum<T>> JsonObject.choice(
    name: String,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == text(name) } ?: default

private fun JsonObject.texts(name: String): List<String> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
