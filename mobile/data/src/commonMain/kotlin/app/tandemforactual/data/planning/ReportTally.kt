package app.tandemforactual.data.planning

/**
 * Adds a report's entries up into its rows and totals as Actual's custom report spreadsheet does: every row's figure in
 * each interval, the empty rows left out unless shown, the empty intervals at either end trimmed when asked, and the
 * rows put in the report's order.
 */
internal class ReportTally(
    private val report: CustomReport,
    dates: Pair<String, String>,
    items: List<ReportSlot>,
    private val figures: ReportFigures,
    private val weekStart: Int,
) {
    private val from = dates.first
    private val to = dates.second
    private val balance = report.balanceType
    private val items = items.distinct()
    private val counted = ReportSums().also { sum -> this.items.forEach { slot -> figures.of(slot)?.let { sum.add(it) } } }
    private val countedByKey =
        HashMap<String, ReportSums>().also { sums ->
            this.items.forEach { slot -> figures.intervals(slot).forEach { (key, cell) -> sums.getOrPut(key, ::ReportSums).add(cell) } }
        }

    /** The interval keys the report covers, oldest first, before any trimming. */
    val keys = if (this.items.isEmpty()) emptyList() else ReportIntervals.between(report.interval, from, to, weekStart)

    fun result(unconverted: Map<String, Long>): CustomReportResult {
        val all = shownRows()
        val totals = keys.map { figure(countedByKey[it]) }
        val shown = trimmed(all.map { it.intervals } + listOf(totals))
        val rows =
            if (report.grouping == ReportGrouping.INTERVAL) {
                shown.map { i -> ReportRow(keys[i], totals[i], countedByKey[keys[i]]?.let(::count) ?: 0) }
            } else {
                sorted(all) { it.totalMinor }.map { row -> row.copy(intervals = shown.map(row.intervals::get)) }
            }
        return CustomReportResult(
            from,
            to,
            rows,
            if (balance.linear) figure(counted) else totals.sum(),
            rows.sumOf { it.count },
            shown.map(keys::get),
            shown.map(totals::get),
            unconverted,
            intervalDays = if (report.grouping == ReportGrouping.INTERVAL) intervalDays(shown) else emptyMap(),
        )
    }

    /**
     * The days each of the [shown] intervals opens on, as Actual's spreadsheet gives them: from the report's first day or
     * the interval's own, to the day before the next interval or the report's last day.
     */
    private fun intervalDays(shown: List<Int>): Map<String, Pair<String, String>> =
        shown.associate { i ->
            val start = if (i == 0) from else ReportIntervals.firstDay(keys[i])
            val end = keys.getOrNull(i + 1)?.let { ReportIntervals.addDays(ReportIntervals.firstDay(it), -1) } ?: to
            keys[i] to (start to end)
        }

    /** Every row that shows, in the budget's order, with its figure in each of [keys]. */
    fun shownRows(): List<ReportRow> = items.mapNotNull { row(it, figures.of(it)) }

    private fun row(
        slot: ReportSlot,
        sums: ReportSums?,
    ): ReportRow? {
        val assets = sums?.assets ?: 0L
        val debts = sums?.debts ?: 0L
        val total = balance.figure(assets, debts)
        val shown = if (balance.bothSides) assets != 0L || debts != 0L || total != 0L else total != 0L
        if (!shown && !report.options.showEmpty) return null
        return ReportRow(slot.key, total, sums?.let(::count) ?: 0, keys.map { figure(figures.of(slot, it)) }, slot.special, slot.tags)
    }

    private fun count(sums: ReportSums): Int =
        when (balance) {
            ReportBalance.PAYMENT -> sums.payments
            ReportBalance.DEPOSIT -> sums.deposits
            else -> sums.deposits + sums.payments
        }

    /** The interval indexes left once Actual trims the intervals at either end where none of [series] has a figure. */
    fun trimmed(series: List<List<Long>>): List<Int> {
        if (!report.options.trimIntervals) return keys.indices.toList()
        val first = series.mapNotNull { s -> s.indexOfFirst { it != 0L }.takeIf { it >= 0 } }.minOrNull() ?: return emptyList()
        val last = series.maxOf { s -> s.indexOfLast { it != 0L } }
        return (first..last).toList()
    }

    /** Actual's `sortData`: payments run the other way, as their figures are negative; by budget keeps Actual's order. */
    fun <T> sorted(
        rows: List<T>,
        figure: (T) -> Long,
    ): List<T> {
        val descending =
            when (report.sortBy) {
                ReportSort.DESCENDING -> !balance.paymentSide
                ReportSort.ASCENDING -> balance.paymentSide
                else -> return rows
            }
        return if (descending) rows.sortedByDescending(figure) else rows.sortedBy(figure)
    }

    private fun figure(sums: ReportSums?): Long = balance.figure(sums?.assets ?: 0L, sums?.debts ?: 0L)
}

/** Payment and net payment are negative figures, listed from the largest payment, as Actual sorts them. */
private val ReportBalance.paymentSide: Boolean
    get() = this == ReportBalance.PAYMENT || this == ReportBalance.NET_PAYMENT

/** Whether a row shows while either side has money, as Actual keeps net and budgeted rows that net to nothing. */
private val ReportBalance.bothSides: Boolean
    get() = this == ReportBalance.NET || this == ReportBalance.BUDGETED

/** Whether a total is the sum of its parts; net payment and net deposit are added up interval by interval instead. */
private val ReportBalance.linear: Boolean
    get() = this != ReportBalance.NET_PAYMENT && this != ReportBalance.NET_DEPOSIT

private fun ReportBalance.figure(
    assets: Long,
    debts: Long,
): Long =
    when (this) {
        ReportBalance.PAYMENT -> debts
        ReportBalance.DEPOSIT -> assets
        ReportBalance.NET, ReportBalance.BUDGETED -> assets + debts
        ReportBalance.NET_PAYMENT -> minOf(assets + debts, 0L)
        ReportBalance.NET_DEPOSIT -> maxOf(assets + debts, 0L)
    }
