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
    entries: List<ReportEntry>,
    private val weekStart: Int,
) {
    private val from = dates.first
    private val to = dates.second
    private val balance = report.balanceType
    private val bySlot = entries.groupBy { it.slot }
    private val items = items.distinct()
    private val counted = this.items.flatMap { bySlot[it].orEmpty() }
    private val split = report.interval.counted
    private val keys = if (this.items.isEmpty()) emptyList() else ReportIntervals.between(split, from, to, weekStart)

    fun result(unconverted: Map<String, Long>): CustomReportResult {
        val all = items.mapNotNull { row(it, bySlot[it].orEmpty()) }
        val totals = perInterval(counted)
        val shown = trimmed(all, totals)
        val rows =
            if (report.grouping == ReportGrouping.INTERVAL) {
                val byKey = counted.groupBy { key(it) }
                shown.map { i -> ReportRow(keys[i], totals[i], byKey[keys[i]].orEmpty().count { balance.counts(it.deposit) }) }
            } else {
                sorted(all).map { row ->
                    row.copy(
                        intervals =
                            if (report.interval ==
                                ReportInterval.NONE
                            ) {
                                emptyList()
                            } else {
                                shown.map(row.intervals::get)
                            },
                    )
                }
            }
        val none = report.interval == ReportInterval.NONE
        return CustomReportResult(
            from,
            to,
            rows,
            if (none || keys.isEmpty()) shown.map { keys[it] to totals[it] } else months(),
            if (balance.linear) figure(counted) else totals.sum(),
            rows.sumOf { it.count },
            if (none) emptyList() else shown.map(keys::get),
            if (none) emptyList() else shown.map(totals::get),
            unconverted,
        )
    }

    private fun row(
        slot: ReportSlot,
        list: List<ReportEntry>,
    ): ReportRow? {
        val assets = list.filter { it.deposit }.sumOf { it.amountMinor }
        val debts = list.filterNot { it.deposit }.sumOf { it.amountMinor }
        val total = balance.figure(assets, debts)
        val shown = if (balance.bothSides) assets != 0L || debts != 0L || total != 0L else total != 0L
        if (!shown && !report.options.showEmpty) return null
        val count = list.count { balance.counts(it.deposit) }
        return ReportRow(slot.key, total, count, perInterval(list), slot.special, slot.tags)
    }

    /** The interval indexes left once Actual trims the intervals at either end where no row and no total has a figure. */
    private fun trimmed(
        rows: List<ReportRow>,
        totals: List<Long>,
    ): List<Int> {
        if (!report.options.trimIntervals) return keys.indices.toList()
        val series = rows.map { it.intervals } + listOf(totals)
        val first = series.mapNotNull { s -> s.indexOfFirst { it != 0L }.takeIf { it >= 0 } }.minOrNull() ?: return emptyList()
        val last = series.maxOf { s -> s.indexOfLast { it != 0L } }
        return (first..last).toList()
    }

    /** Actual's `sortData`: payments run the other way, as their figures are negative; by budget keeps Actual's order. */
    private fun sorted(rows: List<ReportRow>): List<ReportRow> {
        val descending =
            when (report.sortBy) {
                ReportSort.DESCENDING -> !balance.paymentSide
                ReportSort.ASCENDING -> balance.paymentSide
                else -> return rows
            }
        return if (descending) rows.sortedByDescending { it.totalMinor } else rows.sortedBy { it.totalMinor }
    }

    private fun months(): List<Pair<String, Long>> {
        val byMonth = counted.groupBy { IsoText.month(it.date) }
        return generateSequence(IsoText.month(from)) { SpendingInsights.shiftMonth(it, 1) }
            .takeWhile { it <= IsoText.month(to) }
            .take(MAX_MONTHS)
            .map { it to figure(byMonth[it].orEmpty()) }
            .toList()
    }

    private fun key(entry: ReportEntry) = ReportIntervals.keyOf(split, entry.date, weekStart)

    private fun perInterval(list: List<ReportEntry>): List<Long> {
        val byKey = list.groupBy(::key)
        return keys.map { figure(byKey[it].orEmpty()) }
    }

    private fun figure(list: List<ReportEntry>): Long =
        balance.figure(list.filter { it.deposit }.sumOf { it.amountMinor }, list.filterNot { it.deposit }.sumOf { it.amountMinor })

    private companion object {
        const val MAX_MONTHS = 240
    }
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

private fun ReportBalance.counts(deposit: Boolean): Boolean =
    when (this) {
        ReportBalance.PAYMENT -> !deposit
        ReportBalance.DEPOSIT -> deposit
        else -> true
    }
