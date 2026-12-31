package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.ReportedRow
import app.tandemforactual.data.counting.reportRows
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.store.BudgetTag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * What a custom report's rows are; [INTERVAL] lists the report's intervals instead of groups, and [CATEGORY_GROUP] has
 * group rows with each group's categories under them, for Actual's two-ring donut.
 */
enum class ReportGrouping { CATEGORY, GROUP, CATEGORY_GROUP, PAYEE, ACCOUNT, TAG, INTERVAL }

/** Actual's custom report balance types: what each group's figure is; [BUDGETED] reads the budget's amounts. */
enum class ReportBalance { PAYMENT, DEPOSIT, NET, NET_PAYMENT, NET_DEPOSIT, BUDGETED }

/** Actual's row orders: by figure either way, by name, or as the budget lists them. */
enum class ReportSort { ASCENDING, DESCENDING, NAME, BUDGET }

/** Actual's custom report display options, with its defaults. */
data class ReportOptions(
    val includeCurrentInterval: Boolean = true,
    val showEmpty: Boolean = false,
    val showOffBudget: Boolean = false,
    val showHiddenCategories: Boolean = true,
    val showUncategorized: Boolean = true,
    val trimIntervals: Boolean = false,
) {
    internal fun toJson(): List<Pair<String, JsonPrimitive>> =
        listOf(
            "includeCurrentInterval" to JsonPrimitive(includeCurrentInterval),
            "showEmpty" to JsonPrimitive(showEmpty),
            "showOffBudget" to JsonPrimitive(showOffBudget),
            "showHiddenCategories" to JsonPrimitive(showHiddenCategories),
            "showUncategorized" to JsonPrimitive(showUncategorized),
            "trimIntervals" to JsonPrimitive(trimIntervals),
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
        flag("trimIntervals") ?: defaults.trimIntervals,
    )
}

/**
 * A report the person built and named. An empty filter list means everything of that kind is included; with
 * [matchAny] a transaction needs to match only one of the filters set, as Actual's "any" conditions. [tagIds] are the
 * tags a by-tag report lists, every visible tag when empty.
 */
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
    val interval: ReportInterval = ReportInterval.MONTHLY,
    val options: ReportOptions = ReportOptions(),
    val sortBy: ReportSort = ReportSort.DESCENDING,
    val tagIds: List<String> = emptyList(),
    val matchAny: Boolean = false,
    val mode: ReportMode = ReportMode.TOTAL,
    val graph: ReportGraph = ReportGraph.BAR,
    val showTrendLines: Boolean = false,
) {
    /**
     * Whether the user can change [ReportOptions.includeCurrentInterval]. Actual greys the switch out for every other
     * period, yet "Last month" still counts the saved value.
     */
    val includeCurrentEditable: Boolean get() = range.includeCurrentEditable

    /**
     * The first and last day the report covers, both included, as Actual's live ranges give them from [today] and the
     * budget's [firstDay] and [lastDay] with weeks starting on [weekStart]; a custom period takes in the whole days,
     * weeks, months, quarters or years it touches by the report's interval.
     */
    fun dates(
        today: String,
        firstDay: String? = null,
        lastDay: String? = null,
        weekStart: Int = SUNDAY,
        release: ActualRelease = ActualRelease.newest,
    ): Pair<String, String> =
        if (range == ReportRange.CUSTOM) {
            customDates(today, weekStart)
        } else {
            liveDates(range, ReportCalendar(today, firstDay, lastDay, weekStart), options.includeCurrentInterval, release)
        }

    /**
     * The days whose transactions count between [dates], which Actual widens to whole months, or whole years by year,
     * so a period that ends today still counts what's dated later this month; by day or week it reads the days alone.
     */
    internal fun countedDates(dates: Pair<String, String>): ClosedRange<String> {
        val (from, to) = dates
        return when {
            interval == ReportInterval.YEARLY -> "${from.take(IsoText.YEAR_LENGTH)}-01-01".."${to.take(IsoText.YEAR_LENGTH)}-12-31"
            interval.byDay -> from..to
            else -> "${IsoText.month(from)}-01"..monthEnd(IsoText.month(to))
        }
    }

    private fun customDates(
        today: String,
        weekStart: Int,
    ): Pair<String, String> {
        val from = startDate ?: today
        val to = endDate ?: today
        val (first, last) = if (from <= to) from to to else to to from
        return when (interval) {
            ReportInterval.DAILY -> {
                first to last
            }

            ReportInterval.WEEKLY -> {
                ReportIntervals.weekOf(first, weekStart) to ReportIntervals.weekEnd(last, weekStart)
            }

            ReportInterval.QUARTERLY -> {
                "${ReportIntervals.quarterStart(IsoText.month(first))}-01" to monthEnd(ReportIntervals.quarterEnd(IsoText.month(last)))
            }

            ReportInterval.YEARLY -> {
                "${first.take(IsoText.YEAR_LENGTH)}-01-01" to "${last.take(IsoText.YEAR_LENGTH)}-12-31"
            }

            else -> {
                "${IsoText.month(first)}-01" to monthEnd(IsoText.month(last))
            }
        }
    }

    /** This report split by [interval], moved to the interval's default period when Actual doesn't offer its own with it. */
    fun withInterval(interval: ReportInterval): CustomReport =
        copy(interval = interval, range = range.takeIf(interval::offers) ?: interval.defaultRange)

    /**
     * This report figuring [balance]. Actual's "Budgeted" groups by category or group alone and splits by month, quarter
     * or year, so choosing it moves the report off whatever else it used. Its account and payee filters stay, unused
     * while Budgeted reads only categories, as Actual keeps them for when another balance type comes back.
     */
    fun withBalance(balance: ReportBalance): CustomReport {
        if (balance != ReportBalance.BUDGETED) return copy(balanceType = balance)
        val grouping = grouping.takeIf(balance::offers) ?: ReportGrouping.CATEGORY
        val split = if (interval.byDay) withInterval(ReportInterval.MONTHLY) else this
        return split.copy(balanceType = balance, grouping = grouping)
    }

    /**
     * Whether a server on [release] can run this report: Actual before 26.12 has no quarterly split and fails to load a
     * quarterly report, so Tandem shows no figures for one either.
     */
    fun runsOn(release: ActualRelease): Boolean = interval.offeredOn(release)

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
            "sortBy" to JsonPrimitive(sortBy.name),
            "tagIds" to JsonArray(tagIds.map(::JsonPrimitive)),
            "conditionsOp" to JsonPrimitive(if (matchAny) "or" else "and"),
            "mode" to JsonPrimitive(mode.wire),
            "graphType" to JsonPrimitive(graph.wire),
            "showTrendLines" to JsonPrimitive(showTrendLines),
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
            sortBy = body.choice("sortBy", ReportSort.DESCENDING),
            tagIds = body.texts("tagIds"),
            matchAny = body.text("conditionsOp") == "or",
            mode = ReportMode.entries.firstOrNull { it.wire == body.text("mode") } ?: ReportMode.TOTAL,
            graph = ReportGraph.entries.firstOrNull { it.wire == body.text("graphType") } ?: ReportGraph.BAR,
            showTrendLines = (body["showTrendLines"] as? JsonPrimitive)?.booleanOrNull == true,
        ).withInterval(body.choice("interval", ReportInterval.MONTHLY)).let { it.withBalance(it.balanceType) }
    }
}

/** Whether Actual offers [grouping] with this balance type: "Budgeted" has no payee, account or tag rows. */
fun ReportBalance.offers(grouping: ReportGrouping): Boolean =
    this != ReportBalance.BUDGETED || grouping !in setOf(ReportGrouping.PAYEE, ReportGrouping.ACCOUNT, ReportGrouping.TAG)

/** Whether Actual offers [interval] with this balance type: "Budgeted" has no daily or weekly split. */
fun ReportBalance.offers(interval: ReportInterval): Boolean = this != ReportBalance.BUDGETED || !interval.byDay

/** The rows Actual adds for money that has no row of its own: by category or group, and the untagged money by tag. */
enum class ReportSpecialRow { UNCATEGORIZED, TRANSFERS, OFF_BUDGET, UNCATEGORIZED_AND_OFF_BUDGET, UNTAGGED }

/**
 * One row in a report: the category, group, payee, account, tag set or interval key, or for one of Actual's own rows
 * its [special] kind with no key. [totalMinor] is the row's figure for the report's balance type, signed as Actual shows
 * it, so payments are negative; [count] is how many transactions went into it, [intervals] its figure in each of the
 * result's [CustomReportResult.intervals], and [tags] the names of a by-tag row's tags, in Actual's order.
 */
data class ReportRow(
    val key: String?,
    val totalMinor: Long,
    val count: Int,
    val intervals: List<Long> = emptyList(),
    val special: ReportSpecialRow? = null,
    val tags: List<String> = emptyList(),
)

data class CustomReportResult(
    val from: String,
    val to: String,
    val rows: List<ReportRow>,
    val totalMinor: Long,
    val count: Int,
    /** The interval keys the report is split into, oldest first. */
    val intervals: List<String>,
    /** The report's figure in each of [intervals]. */
    val intervalTotals: List<Long>,
    /** Amounts in the range left out for want of an exchange rate, by currency. */
    val unconverted: Map<String, Long>,
    /** By category, and by category and group, the groups with their categories under them, as Actual's table and donut show them. */
    val groups: ReportGroups? = null,
    val hidden: ReportHidden = ReportHidden(),
    /** By interval, the first and last day each interval row opens on, by its key. */
    val intervalDays: Map<String, Pair<String, String>> = emptyMap(),
    /** By tag, the names of the report's tags, so a row's transactions are the ones using its tags and none of the others. */
    val tagScope: List<String> = emptyList(),
)

/**
 * What opening a report's transactions leaves out, as Actual's drill-down does when the report hides them: the
 * categories hidden by their own flag, and the off-budget accounts.
 */
data class ReportHidden(
    val categoryIds: List<String> = emptyList(),
    val accountIds: List<String> = emptyList(),
)

private fun reportHidden(
    options: ReportOptions,
    book: CountingBook,
) = ReportHidden(
    if (options.showHiddenCategories) {
        emptyList()
    } else {
        book.categories.values
            .filter { it.ownHidden }
            .map { it.id }
    },
    if (options.showOffBudget) {
        emptyList()
    } else {
        book.accounts.values
            .filter { it.offBudget }
            .map { it.id }
    },
)

/**
 * What a report reads besides transactions: the budget's [tags], its months' [budgets] and order, and the first day of
 * the week, 0 for Sunday as Actual's setting.
 */
data class ReportExtras(
    val tags: List<BudgetTag> = emptyList(),
    val budgets: ReportBudgets = ReportBudgets(),
    val weekStart: Int = SUNDAY,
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
        extras: ReportExtras = ReportExtras(),
    ): CustomReportResult {
        val days = transactions.mapNotNull { tx -> tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) }
        val (from, to) = report.dates(today, days.minOrNull(), days.maxOrNull(), extras.weekStart, release)
        val counted = report.countedDates(from to to)
        val candidates = HashMap<String, ReportCandidate>()
        transactions.forEach { tx ->
            reportDate(report, tx, counted)?.let { date ->
                candidates[tx.recordId] =
                    ReportCandidate(tx, date, candidates[tx.recordId]?.position ?: candidates.size)
            }
        }
        val reported = if (report.balanceType == ReportBalance.BUDGETED) null else book.reportRows(candidates.keys, currency)
        val ordered = reported?.rows?.sortedWith(queryOrder(candidates))
        val shapes =
            when (report.grouping) {
                ReportGrouping.CATEGORY -> {
                    listOf(report.copy(grouping = ReportGrouping.GROUP), report)
                }

                ReportGrouping.CATEGORY_GROUP -> {
                    listOf(
                        report.copy(grouping = ReportGrouping.GROUP),
                        report.copy(grouping = ReportGrouping.CATEGORY),
                        report,
                    )
                }

                else -> {
                    listOf(report)
                }
            }
        val tallies = tallied(shapes, ordered, candidates, ReportContext(book, release, extras, from, to))
        val tally = tallies.last()
        val groups = if (tallies.size > 1) reportGroups(tallies[0], tallies[1]) { book.categories[it]?.groupId } else null
        return tally.result(reported?.unconverted.orEmpty()).copy(
            groups = groups,
            hidden = reportHidden(report.options, book),
            tagScope = if (report.grouping == ReportGrouping.TAG) ReportTagBuckets(extras.tags, report.tagIds).names else emptyList(),
        )
    }

    /** One tally for each of [shapes], all added up in a single pass over the [ordered] rows, or over the budget's amounts. */
    private fun tallied(
        shapes: List<CustomReport>,
        ordered: List<ReportedRow>?,
        candidates: Map<String, ReportCandidate>,
        context: ReportContext,
    ): List<ReportTally> {
        val rules = shapes.map { ReportRowRules(it, context.book, context.release, context.extras) }
        val figures = shapes.map { ReportFigures(it.interval, context.extras.weekStart) }
        if (ordered == null) {
            rules.forEachIndexed { index, shape -> shape.budgetEntries(context.from, context.to).forEach(figures[index]::add) }
        } else {
            ordered.forEach { row ->
                val candidate = candidates.getValue(row.transaction.id)
                rules.forEachIndexed { index, shape -> shape.entry(row, candidate.tx, candidate.date)?.let(figures[index]::add) }
            }
        }
        return shapes.mapIndexed { index, shape ->
            ReportTally(
                shape,
                context.from to context.to,
                rules[index].items(figures[index].slots),
                figures[index],
                context.extras.weekStart,
            )
        }
    }

    /**
     * The order Actual's query returns rows in, which decides the order a by-tag report meets its buckets: deposits
     * first, then the transactions table's own order, newest first, starting balances last on a day, then by each
     * row's [position] in the transactions, which keeps Actual's sort order within a day.
     */
    private fun queryOrder(candidates: Map<String, ReportCandidate>): Comparator<ReportedRow> =
        compareBy<ReportedRow> { it.transaction.amountMinor < 0 }
            .thenByDescending { it.transaction.date }
            .thenBy { it.transaction.startingBalance }
            .thenBy { candidates.getValue(it.transaction.id).position }

    /** [tx]'s date when the report's dates and filters take it in. */
    private fun reportDate(
        report: CustomReport,
        tx: SearchableBudgetTransaction,
        dates: ClosedRange<String>,
    ): String? {
        val date = tx.recordDate?.takeIf { it.length >= IsoText.DATE_LENGTH }?.let(IsoText::date) ?: return null
        val filters =
            listOf(report.accountIds to tx.accountId, report.categoryIds to tx.categoryId, report.payeeIds to tx.payeeId)
                .filter { it.first.isNotEmpty() }
                .map { (ids, id) -> id in ids }
        val matched = filters.isEmpty() || if (report.matchAny) filters.any { it } else filters.all { it }
        return date.takeIf { date in dates && matched }
    }
}

/** What a report's rows are read against: the budget, the server's release, the extras and the report's first and last day. */
private class ReportContext(
    val book: CountingBook,
    val release: ActualRelease,
    val extras: ReportExtras,
    val from: String,
    val to: String,
)

/** A transaction the report takes in, with its date and its place among those taken in. */
private class ReportCandidate(
    val tx: SearchableBudgetTransaction,
    val date: String,
    val position: Int,
)

/**
 * Orders names as JavaScript's `localeCompare` does in English for plain text: letters before case, then lower case
 * first.
 */
fun reportNameCompare(
    a: String,
    b: String,
): Int = a.lowercase().compareTo(b.lowercase()).takeIf { it != 0 } ?: b.compareTo(a)

/**
 * [result] with its rows, and its groups with their categories, in name order when [report] sorts by name, naming each
 * row with [nameOf] as a row of the grouping it's passed: the report's own, or a group or category of its groups.
 */
fun CustomReportResult.sortedForReport(
    report: CustomReport,
    nameOf: (ReportGrouping, ReportRow) -> String,
): CustomReportResult {
    if (report.sortBy != ReportSort.NAME || report.grouping == ReportGrouping.INTERVAL) return this

    fun byName(grouping: ReportGrouping) = Comparator<ReportRow> { a, b -> reportNameCompare(nameOf(grouping, a), nameOf(grouping, b)) }
    val categories = byName(ReportGrouping.CATEGORY)
    return copy(
        rows = rows.sortedWith(byName(report.grouping)),
        groups =
            groups?.let { all ->
                all.copy(
                    groups =
                        all.groups
                            .sortedWith(compareBy(byName(ReportGrouping.GROUP)) { it.row })
                            .map { it.copy(categories = it.categories.sortedWith(categories)) },
                )
            },
    )
}

private inline fun <reified T : Enum<T>> JsonObject.choice(
    name: String,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == text(name) } ?: default

private fun JsonObject.texts(name: String): List<String> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
